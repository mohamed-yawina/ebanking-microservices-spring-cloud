package ma.emsi.ebankservice.security;

import ma.emsi.ebankservice.EbankServiceApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = EbankServiceApplication.class, properties = {
        "spring.config.location=optional:classpath:/ebank-security-test.properties",
        "spring.cloud.config.enabled=false",
        "spring.cloud.config.import-check.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "bank.demo=true",
        "spring.datasource.url=jdbc:h2:mem:ledger-test",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.sql.init.mode=always",
        "spring.jpa.show-sql=false"
})
@AutoConfigureMockMvc
@TestPropertySource(locations = "file:../ebanking-config-repo/ebank-service.properties")
abstract class EbankSecurityTestSupport {

    @Autowired
    protected MockMvc mvc;

    protected static void registerCustomerStub(DynamicPropertyRegistry registry, CustomerHttpStub stub) {
        registry.add("spring.cloud.openfeign.client.config.customer-service.url", stub::customerUrl);
    }
}
