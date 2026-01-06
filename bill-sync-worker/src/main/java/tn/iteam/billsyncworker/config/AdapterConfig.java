package tn.iteam.billsyncworker.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;
import tn.iteam.billsyncworker.adapter.IBillAdapter;
import tn.iteam.billsyncworker.adapter.impl.NetflixBillAdapter;
import tn.iteam.billsyncworker.adapter.impl.SonedeBillAdapter;
import tn.iteam.billsyncworker.adapter.impl.StegBillAdapter;

import java.util.List;

@Configuration
public class AdapterConfig {

    @Bean
    public List<IBillAdapter> adapters(
            SonedeBillAdapter sonedeAdapter,
            StegBillAdapter stegAdapter,
            NetflixBillAdapter netflixAdapter) {

        return List.of(sonedeAdapter, stegAdapter, netflixAdapter);
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
