package ma.emsi.customerservice.security;

import ma.emsi.customerservice.CustomerServiceApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = CustomerServiceApplication.class, properties = {
        "spring.config.location=optional:classpath:/customer-security-test.properties",
        "spring.cloud.config.enabled=false",
        "spring.cloud.config.import-check.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.jpa.show-sql=false",
        "customer.identity.associations=1=test-owner-sub;2=test-other-sub"
})
@AutoConfigureMockMvc
@TestPropertySource(locations = "file:../ebanking-config-repo/customer-service.properties")
abstract class CustomerSecurityTestSupport {

    @Autowired
    protected MockMvc mvc;
}
