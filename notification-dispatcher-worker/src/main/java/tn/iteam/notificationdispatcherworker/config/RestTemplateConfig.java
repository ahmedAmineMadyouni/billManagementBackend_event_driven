package tn.iteam.notificationdispatcherworker.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * RestTemplate configuration for external API calls
 */
@Configuration
public class RestTemplateConfig {

    /**
     * Configure RestTemplate with timeouts
     */
    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {

        // Create a JDK HttpClient with timeouts
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));

        return builder
                .requestFactory(() -> requestFactory)
                .build();
    }
}
