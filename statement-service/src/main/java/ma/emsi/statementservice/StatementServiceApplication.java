package ma.emsi.statementservice;

import org.springframework.boot.SpringApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
@EnableFeignClients
public class StatementServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(
            StatementServiceApplication.class, args
        );
    }
}
