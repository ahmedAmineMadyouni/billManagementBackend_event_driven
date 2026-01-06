package tn.iteam.billsyncworker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BillSyncWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(BillSyncWorkerApplication.class, args);
        System.out.println("Bill Sync Worker Application Started Successfully");
    }

}
