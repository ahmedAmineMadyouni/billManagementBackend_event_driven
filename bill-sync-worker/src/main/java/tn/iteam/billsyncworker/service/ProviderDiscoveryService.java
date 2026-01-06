package tn.iteam.billsyncworker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tn.iteam.billsyncworker.adapter.IBillAdapter;
import tn.iteam.common.events.ProviderDiscoveryEvent;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProviderDiscoveryService {

    private static final String PROVIDER_DISCOVERY_TOPIC = "provider-discovery-events";

    private final List<IBillAdapter> adapters;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${spring.application.name:bill-sync-worker}")
    private String serviceName;

    @Value("${server.port:8088}")
    private int servicePort;

    public ProviderDiscoveryService(List<IBillAdapter> adapters, KafkaTemplate<String, Object> kafkaTemplate, ObjectMapper objectMapper) {
        this.adapters = adapters;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Discover and publish available providers on startup
     */
    @Scheduled(fixedDelay = 30000, initialDelay = 10000) // Every 30 seconds, start after 10s
    public void discoverAndPublishProviders() {
        log.info("[PROVIDER-DISCOVERY] Scanning for available providers...");

        List<ProviderDiscoveryEvent.ProviderData> availableProviders = discoverAvailableProviders();

        if (!availableProviders.isEmpty()) {
            publishProviderDiscoveryEvent(availableProviders);
            log.info("[PROVIDER-DISCOVERY] Published {} available providers", availableProviders.size());
        } else {
            log.warn("[PROVIDER-DISCOVERY] No providers available");
        }
    }

    /**
     * Manually trigger provider discovery
     */
    public void triggerProviderDiscovery() {
        discoverAndPublishProviders();
    }

    /**
     * Discover available providers by checking adapter health
     */
    private List<ProviderDiscoveryEvent.ProviderData> discoverAvailableProviders() {
        return adapters.stream()
                .map(this::checkAdapterHealth)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * Check adapter health and create ProviderData
     */
    private ProviderDiscoveryEvent.ProviderData checkAdapterHealth(IBillAdapter adapter) {
        try {
            boolean isAvailable = adapter.isAvailable();

            // Get adapter configuration from properties or defaults
            Map<String, Object> config = getAdapterConfig(adapter);

            return ProviderDiscoveryEvent.ProviderData.builder()
                    .providerName(adapter.getProviderName())
                    .displayName(getDisplayName(adapter.getProviderName()))
                    .providerType(adapter.getBillType().name())
                    .available(isAvailable)
                    .healthCheckUrl(getHealthCheckUrl(adapter.getProviderName()))
                    .config(config)
                    .serviceName(serviceName)
                    .servicePort(servicePort)
                    .lastDiscovered(LocalDateTime.now())
                    .lastHealthy(isAvailable ? LocalDateTime.now() : null)
                    .build();

        } catch (Exception e) {
            log.error("[PROVIDER-DISCOVERY] Error checking health for adapter: {}",
                    adapter.getProviderName(), e);
            return null;
        }
    }

    /**
     * Publish provider discovery event to Kafka
     */
    private void publishProviderDiscoveryEvent(List<ProviderDiscoveryEvent.ProviderData> providers) {
        try {
            ProviderDiscoveryEvent event = ProviderDiscoveryEvent.builder()
                    .eventType("PROVIDERS_DISCOVERED")
                    .serviceName(serviceName)
                    .serviceInstance(serviceName + ":" + servicePort)
                    .providers(providers)
                    .timestamp(LocalDateTime.now())
                    .build();

            kafkaTemplate.send(PROVIDER_DISCOVERY_TOPIC, serviceName, event);
            log.debug("[PROVIDER-DISCOVERY] Published discovery event for {} providers", providers.size());

        } catch (Exception e) {
            log.error("[PROVIDER-DISCOVERY] Failed to publish discovery event", e);
        }
    }

    // Helper methods
    private String getDisplayName(String providerName) {
        Map<String, String> displayNames = Map.of(
                "WATER", "SONEDE (Water)",
                "ELECTRICITY", "STEG (Electricity)",
                "NETFLIX", "Netflix",
                "CITY", "Municipality",
                "GAS", "Gaz Provider",
                "INTERNET", "Internet Service",
                "PHONE", "Telecom Provider"
        );
        return displayNames.getOrDefault(providerName.toUpperCase(), providerName);
    }

    private String getHealthCheckUrl(String providerName) {
        Map<String, String> healthUrls = Map.of(
                "WATER", "http://localhost:9001/health",
                "ELECTRICITY", "http://localhost:9002/health",
                "NETFLIX", "http://localhost:9003/health",
                "CITY", "http://localhost:9004/health",
                "GAS", "http://localhost:9005/health"
        );
        return healthUrls.getOrDefault(providerName.toUpperCase(), null);
    }

    private Map<String, Object> getAdapterConfig(IBillAdapter adapter) {
        Map<String, Object> config = new HashMap<>();

        // Common configuration
        config.put("identifierType", getIdentifierType(adapter.getBillType()));
        config.put("identifierPattern", getIdentifierPattern(adapter.getBillType()));
        config.put("requiresAuth", requiresAuthentication(adapter.getProviderName()));
        config.put("syncFrequency", "MANUAL");
        config.put("adapterClass", adapter.getClass().getSimpleName());
        config.put("billType", adapter.getBillType().name());

        return config;
    }

    private String getIdentifierType(tn.iteam.common.model.BillType billType) {
        return switch (billType) {
            case WATER -> "CIN";
            case ELECTRICITY -> "CONTRACT_NUMBER";
            case NETFLIX -> "EMAIL";
            case CITY -> "TAX_ID";
            case GAZ -> "CONTRACT_NUMBER";
            case INTERNET -> "ACCOUNT_NUMBER";
            case PHONE -> "PHONE_NUMBER";
            default -> "CUSTOM";
        };
    }

    private String getIdentifierPattern(tn.iteam.common.model.BillType billType) {
        return switch (billType) {
            case WATER -> "\\d{8}";
            case ELECTRICITY -> "\\d{9}";
            case NETFLIX -> "^[A-Za-z0-9+_.-]+@(.+)$";
            case CITY -> "\\d{10}";
            default -> ".*";
        };
    }

    private boolean requiresAuthentication(String providerName) {
        return providerName.equalsIgnoreCase("NETFLIX") ||
                providerName.equalsIgnoreCase("INTERNET") ||
                providerName.equalsIgnoreCase("PHONE");
    }

    /**
     * Get all discovered providers
     */
    public List<ProviderDiscoveryEvent.ProviderData> getDiscoveredProviders() {
        return discoverAvailableProviders();
    }

    /**
     * Get provider by name
     */
    public Optional<ProviderDiscoveryEvent.ProviderData> getProvider(String name) {
        return discoverAvailableProviders().stream()
                .filter(p -> p.getProviderName().equalsIgnoreCase(name))
                .findFirst();
    }
}
