package tn.iteam.billsyncworker.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.HttpComponentsMessageSender;

/**
 * SOAP Web Service Client Configuration for Tunisie Telecom
 */
@Configuration
public class SoapClientConfig {

    @Bean
    public Jaxb2Marshaller tunisieTelecomMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        // This package MUST match the package where SOAP classes are generated
        marshaller.setContextPath("tn.iteam.billsyncworker.dto.soap");
        return marshaller;
    }

    @Bean
    public WebServiceTemplate tunisieTelecomWebServiceTemplate(Jaxb2Marshaller tunisieTelecomMarshaller) {
        WebServiceTemplate webServiceTemplate = new WebServiceTemplate();
        webServiceTemplate.setMarshaller(tunisieTelecomMarshaller);
        webServiceTemplate.setUnmarshaller(tunisieTelecomMarshaller);
        webServiceTemplate.setDefaultUri("http://localhost:9000/soap/tunisie/billing");

        // Configure timeouts
        HttpComponentsMessageSender messageSender = new HttpComponentsMessageSender();
        messageSender.setReadTimeout(10000); // 15 seconds
        messageSender.setConnectionTimeout(5000); // 5 seconds
        webServiceTemplate.setMessageSender(messageSender);

        return webServiceTemplate;
    }
}
