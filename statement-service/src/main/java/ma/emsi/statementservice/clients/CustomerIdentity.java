package ma.emsi.statementservice.clients;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Consume only the business identifier from Customer Service's authenticated profile. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerIdentity(Long id) {
}
