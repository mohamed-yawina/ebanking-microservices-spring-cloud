package ma.emsi.ebankservice.clients;

import ma.emsi.ebankservice.models.Customer;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "customer-service", configuration = CustomerFeignConfiguration.class)
public interface CustomerRestClient {
    @GetMapping("/customers/me")
    Customer getCurrentCustomer();


    @GetMapping("/customers/{id}")
    Customer findCustomerById(
            @PathVariable("id") Long id
    );
}
