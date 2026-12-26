package ma.emsi.statementservice.clients;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "customer-service", configuration = CustomerFeignConfiguration.class)
public interface CustomerRestClient {
    @GetMapping("/customers/me")
    CustomerIdentity getCurrentCustomer();
}
