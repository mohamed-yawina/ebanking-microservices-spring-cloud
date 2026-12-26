package ma.emsi.creditservice.config;

import ma.emsi.creditservice.clients.CustomerRestClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableFeignClients(clients = CustomerRestClient.class)
public class CreditCustomerClientConfig {
}
