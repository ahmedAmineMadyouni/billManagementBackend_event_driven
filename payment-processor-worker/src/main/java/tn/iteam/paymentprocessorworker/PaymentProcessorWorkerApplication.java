package tn.iteam.paymentprocessorworker;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.Environment;

import java.util.Arrays;

@SpringBootApplication
@ComponentScan(basePackages = {"tn.iteam.paymentprocessorworker", "tn.iteam.common"})
public class PaymentProcessorWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentProcessorWorkerApplication.class, args);
        System.out.println("PaymentProcessorWorkerApplication started successfully");
    }

    @Bean
    public CommandLineRunner envData(Environment environment) {
        return args -> {
            System.out.println("BILL SERVICES : " + Arrays.toString(environment.getActiveProfiles()));
            String port = environment.getProperty("server.port");
            System.out.println("**** PaymentProcessorWorkerApplication Worker Started Successfully on port " + port);
        };
    }

}
