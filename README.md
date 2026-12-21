# Safe order status evolution in Java

Adding an enum value to an API response can break an older client. Accepting that value blindly can be worse: a warehouse could ship an order that should be reviewed.

This small Java 17 example sends the same synthetic `PARTIALLY_REFUNDED` response through two partner clients. Jackson rejects it in the old strict-enum client. The tolerant client retains the order and the raw status; a separate fulfillment policy sends that status to review instead of authorizing shipment.

| Incoming status | Fulfillment decision |
| --- | --- |
| `PAID` | Allow shipment |
| `PENDING`, `CANCELLED` | Hold |
| `PARTIALLY_REFUNDED`, other unknown values, null or blank | Review |
| Invalid JSON or a non-string status | Reject the payload |

The sample intentionally does not trim or normalize statuses into `PAID`. A status is accepted at the API boundary without granting permission at the business boundary. The decision is a value, not a shipment side effect.

## Run the contract examples

With JDK 17+ and Maven 3.9+:

```sh
mvn test
```

Start with [ContractCompatibilityTest](src/test/java/dev/arischolze/orders/ContractCompatibilityTest.java). The test cases deserialize the whole JSON response, check whether the shipping address is still readable, and assert the resulting decision.

## Before rolling out a new status

1. Compare the old and new OpenAPI descriptions and note the new value in the changelog.
2. An AI reviewer can suggest payloads that expose assumptions. Verify those payloads with the partner's actual client version before release.
3. Route unknown statuses to a review queue with the order ID and raw status. Treat the value as untrusted text and avoid logging addresses or the full payload.

This is a standalone portfolio example. It uses fictional orders and contains no employer code or data.
