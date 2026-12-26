package ma.emsi.creditservice.services;

/** Server-side identity accepted by the internal credit API; never deserialize from HTTP. */
public sealed interface CreditActor permits CreditCustomerContext, CreditAdvisorContext {
}
