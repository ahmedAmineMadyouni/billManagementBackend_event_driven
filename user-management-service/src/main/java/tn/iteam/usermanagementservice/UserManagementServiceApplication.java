package tn.iteam.usermanagementservice;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.Environment;

import java.util.Arrays;

@SpringBootApplication
@EnableDiscoveryClient
@ComponentScan(basePackages = {"tn.iteam.usermanagementservice","tn.iteam.common"})
public class UserManagementServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserManagementServiceApplication.class, args);
        System.out.println("UserManagementServiceApplication started successfully");
    }

    @Bean
    public CommandLineRunner envData(Environment environment) {
        return args -> {
            System.out.println("BILL SERVICES : " + Arrays.toString(environment.getActiveProfiles()));
            String port = environment.getProperty("server.port");
            System.out.println("**** UserManagementServiceApplication Service Started on port " + port);
        };
    }

}
