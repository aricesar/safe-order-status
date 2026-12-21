package dev.arischolze.orders;

/** A decision only: this class does not dispatch, persist or log orders. */
public final class FulfillmentPolicy {
    private FulfillmentPolicy() {}

    public enum Action { ALLOW_SHIPMENT, HOLD, REVIEW }

    public record Decision(Action action, String rawStatus) {}

    public static Decision decide(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return new Decision(Action.REVIEW, rawStatus);
        }
        return new Decision(switch (rawStatus) {
            case "PAID" -> Action.ALLOW_SHIPMENT;
            case "PENDING", "CANCELLED" -> Action.HOLD;
            default -> Action.REVIEW;
        }, rawStatus);
    }
}
