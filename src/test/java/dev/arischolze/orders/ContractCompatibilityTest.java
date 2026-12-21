package dev.arischolze.orders;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static dev.arischolze.orders.FulfillmentPolicy.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class ContractCompatibilityTest {
    enum LegacyStatus { PENDING, PAID, CANCELLED }
    record LegacyOrder(String id, LegacyStatus status, String shippingAddress) {}

    private static final String V2_RESPONSE = """
            {"id":"ord-42","status":"PARTIALLY_REFUNDED","shippingAddress":"42 Fixture Lane"}
            """;

    @Test
    void strictV1ClientCannotReadNewEnumValue() throws Exception {
        var legacy = new ObjectMapper();
        assertEquals(LegacyStatus.PAID,
                legacy.readValue(V2_RESPONSE.replace("PARTIALLY_REFUNDED", "PAID"),
                        LegacyOrder.class).status());
        var failure = assertThrows(InvalidFormatException.class,
                () -> legacy.readValue(V2_RESPONSE, LegacyOrder.class));
        assertEquals("PARTIALLY_REFUNDED", failure.getValue());
    }

    @Test
    void safeClientReadsTheOrderWithoutAllowingShipment() throws Exception {
        var order = PartnerOrderClient.read(V2_RESPONSE);
        var decision = FulfillmentPolicy.decide(order.status());
        assertEquals("ord-42", order.id());
        assertEquals("42 Fixture Lane", order.shippingAddress());
        assertEquals(REVIEW, decision.action());
        assertEquals("PARTIALLY_REFUNDED", decision.rawStatus());
    }

    @Test
    void paidRemainsEligibleWithAdditiveResponseFields() throws Exception {
        var order = PartnerOrderClient.read("""
                {"id":"ord-42","status":"PAID","shippingAddress":"42 Fixture Lane",
                 "paymentProvider":"synthetic-provider"}
                """);
        assertEquals(ALLOW_SHIPMENT, FulfillmentPolicy.decide(order.status()).action());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "CANCELLED"})
    void knownNonPaidStatusesStayOnHold(String status) {
        assertEquals(HOLD, FulfillmentPolicy.decide(status).action());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "paid", " PAID ", "REFUND_PENDING"})
    void ambiguousStatusesNeverAuthorizeShipment(String status) {
        assertEquals(REVIEW, FulfillmentPolicy.decide(status).action());
        assertEquals(status, FulfillmentPolicy.decide(status).rawStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"id\":\"ord-42\"}", "{\"id\":\"ord-42\",\"status\":null}"})
    void missingOrNullWireStatusRequiresReview(String response) throws Exception {
        var order = PartnerOrderClient.read(response);
        assertEquals(REVIEW, FulfillmentPolicy.decide(order.status()).action());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "false", "{}", "[]"})
    void malformedStatusIsRejectedRatherThanCoerced(String invalidJsonValue) {
        assertThrows(JsonProcessingException.class, () -> PartnerOrderClient.read(
                "{\"id\":\"ord-42\",\"status\":" + invalidJsonValue + "}"));
    }

    @Test
    void anOrderWithoutAnIdIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PartnerOrderClient.read("{\"status\":\"PAID\"}"));
    }
}
