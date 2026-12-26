package ma.emsi.ebankservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.config.location=optional:classpath:/smoke-test.properties",
        "spring.cloud.config.enabled=false",
        "spring.cloud.config.import-check.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:ebank-smoke-test",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.sql.init.mode=always",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:1/certs",
        "spring.cloud.openfeign.client.config.customer-service.url=http://localhost:1",
        "bank.require-accounts=false",
        "bank.demo=false",
        "bank.relay.enabled=false"
})
class EbankServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
