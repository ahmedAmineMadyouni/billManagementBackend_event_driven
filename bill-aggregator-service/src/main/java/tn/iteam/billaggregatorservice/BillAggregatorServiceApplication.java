package tn.iteam.billaggregatorservice;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Arrays;

@SpringBootApplication
@EnableCaching
@EnableDiscoveryClient
@EnableAsync
@EnableScheduling
@EnableFeignClients
@ComponentScan(basePackages = {"tn.iteam.billaggregatorservice","tn.iteam.common"})
public class BillAggregatorServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(BillAggregatorServiceApplication.class, args);
        System.out.println("Bill Aggregator Service Application Started successfully");
    }

    @Bean
    public CommandLineRunner envData(Environment environment) {
        return args -> {
            System.out.println("BILLAgregator SERVICES : " + Arrays.toString(environment.getActiveProfiles()));
            String port = environment.getProperty("server.port");
            System.out.println("**** Bill Aggregator Service  Started on port " + port);
        };
    }

}
