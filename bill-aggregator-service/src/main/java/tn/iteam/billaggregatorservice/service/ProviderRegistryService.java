package tn.iteam.billaggregatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;
import tn.iteam.common.events.ProviderDiscoveryEvent;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProviderRegistryService {

    private static final String PROVIDERS_REGISTRY_KEY = "providers:registry";
    private static final String PROVIDER_STATUS_KEY_PREFIX = "provider:status:";
    private static final String SERVICE_PROVIDERS_KEY_PREFIX = "service:providers:";
    private static final Duration PROVIDER_CACHE_TTL = Duration.ofHours(24);
    private static final Duration PROVIDER_STALE_THRESHOLD = Duration.ofMinutes(10);

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public ProviderRegistryService(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Consume provider discovery events from Kafka
     */
    @KafkaListener(
            topics = "${kafka.topics.provider-discovery:provider-discovery-events}",
            groupId = "${spring.application.name}-provider-registry",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeProviderDiscoveryEvent(
            @Payload ProviderDiscoveryEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {

        log.info("[PROVIDER-REGISTRY] Received discovery event from {}: {} providers",
                event.getServiceName(), event.getProviders().size());

        try {
            // Update each provider in registry
            for (ProviderDiscoveryEvent.ProviderData providerData : event.getProviders()) {
                updateProviderInRegistry(providerData, event.getServiceName());
            }

            // Update service-provider mapping
            updateServiceProviders(event.getServiceName(), event.getServiceInstance(),
                    event.getProviders());

            log.info("[PROVIDER-REGISTRY] Updated registry with {} providers from {}",
                    event.getProviders().size(), event.getServiceName());

        } catch (Exception e) {
            log.error("[PROVIDER-REGISTRY] Error processing discovery event", e);
        }
    }

    /**
     * Get all available providers
     */
    public List<ProviderInfo> getAvailableProviders() {
        List<ProviderInfo> providers = new ArrayList<>();

        // Get all provider names from registry
        Set<Object> providerNames = redisTemplate.opsForSet().members(PROVIDERS_REGISTRY_KEY);

        if (providerNames != null) {
            for (Object nameObj : providerNames) {
                String providerName = nameObj.toString();
                Optional<ProviderInfo> providerInfo = getProvider(providerName);

                if (providerInfo.isPresent() &&
                        providerInfo.get().isAvailable() &&
                        !isProviderStale(providerInfo.get())) {
                    providers.add(providerInfo.get());
                }
            }
        }

        // If no providers in registry, return default static list
        if (providers.isEmpty()) {
            providers = getDefaultProviders();
        }
        // Sort by display name
        providers.sort(Comparator.comparing(ProviderInfo::getDisplayName));

        return providers;
    }

    /**
     * Get provider by name
     */
    public Optional<ProviderInfo> getProvider(String name) {
        String providerKey = PROVIDER_STATUS_KEY_PREFIX + name.toUpperCase();
        Object providerData = redisTemplate.opsForValue().get(providerKey);

        if (providerData instanceof Map) {
            try {
                Map<String, Object> data = (Map<String, Object>) providerData;

                ProviderInfo providerInfo = ProviderInfo.builder()
                        .name((String) data.get("name"))
                        .displayName((String) data.get("displayName"))
                        .type((String) data.get("type"))
                        .available((Boolean) data.get("available"))
                        .healthCheckUrl((String) data.get("healthCheckUrl"))
                        .config((Map<String, Object>) data.get("config"))
                        .lastDiscovered(parseDateTime((String) data.get("lastDiscovered")))
                        .lastHealthy(parseDateTime((String) data.get("lastHealthy")))
                        .serviceName((String) data.get("serviceName"))
                        .servicePort(data.get("servicePort") != null ?
                                ((Number) data.get("servicePort")).intValue() : null)
                        .build();

                return Optional.of(providerInfo);
            } catch (Exception e) {
                log.warn("[PROVIDER-REGISTRY] Error parsing provider data for {}", name, e);
            }
        }

        return Optional.empty();
    }

    /**
     * Check if a provider is available
     */
    public boolean isProviderAvailable(String providerName) {
        return getProvider(providerName)
                .map(provider -> provider.isAvailable() && !isProviderStale(provider))
                .orElse(false);
    }

    /**
     * Get provider statistics
     */
    public Map<String, Object> getProviderStatistics() {
        List<ProviderInfo> allProviders = getAvailableProviders();
        List<ProviderInfo> availableProviders = allProviders.stream()
                .filter(ProviderInfo::isAvailable)
                .collect(Collectors.toList());

        // Group by service
        Map<String, Long> providersByService = allProviders.stream()
                .collect(Collectors.groupingBy(
                        p -> p.getServiceName() != null ? p.getServiceName() : "UNKNOWN",
                        Collectors.counting()
                ));

        // Group by type
        Map<String, Long> providersByType = allProviders.stream()
                .collect(Collectors.groupingBy(
                        ProviderInfo::getType,
                        Collectors.counting()
                ));

        return Map.of(
                "totalProviders", allProviders.size(),
                "availableProviders", availableProviders.size(),
                "availabilityRate", allProviders.isEmpty() ? 0 :
                        (double) availableProviders.size() / allProviders.size() * 100,
                "providersByService", providersByService,
                "providersByType", providersByType,
                "lastUpdated", LocalDateTime.now().toString()
        );
    }

    // Private helper methods
    private void updateProviderInRegistry(ProviderDiscoveryEvent.ProviderData providerData,
                                          String serviceName) {
        String providerName = providerData.getProviderName().toUpperCase();
        String providerKey = PROVIDER_STATUS_KEY_PREFIX + providerName;

        Map<String, Object> providerInfo = new HashMap<>();
        providerInfo.put("name", providerName);
        providerInfo.put("displayName", providerData.getDisplayName());
        providerInfo.put("type", providerData.getProviderType());
        providerInfo.put("available", providerData.isAvailable());
        providerInfo.put("healthCheckUrl", providerData.getHealthCheckUrl());
        providerInfo.put("config", providerData.getConfig());
        providerInfo.put("serviceName", serviceName);
        providerInfo.put("servicePort", providerData.getServicePort());
        providerInfo.put("lastDiscovered", LocalDateTime.now().toString());

        if (providerData.isAvailable()) {
            providerInfo.put("lastHealthy", LocalDateTime.now().toString());
        }

        redisTemplate.opsForValue().set(providerKey, providerInfo, PROVIDER_CACHE_TTL);

        // Add to registry set
        redisTemplate.opsForSet().add(PROVIDERS_REGISTRY_KEY, providerName);

        log.debug("[PROVIDER-REGISTRY] Updated provider in registry: {}", providerName);
    }

    private void updateServiceProviders(String serviceName, String serviceInstance,
                                        List<ProviderDiscoveryEvent.ProviderData> providers) {
        String serviceKey = SERVICE_PROVIDERS_KEY_PREFIX + serviceName;

        // Clear existing providers for this service
        redisTemplate.delete(serviceKey);

        // Add current providers
        for (ProviderDiscoveryEvent.ProviderData provider : providers) {
            redisTemplate.opsForSet().add(serviceKey, provider.getProviderName().toUpperCase());
        }

        // Store service instance info
        String serviceInstanceKey = "service:instance:" + serviceName;
        Map<String, Object> instanceInfo = Map.of(
                "instance", serviceInstance,
                "lastHeartbeat", LocalDateTime.now().toString(),
                "providerCount", providers.size()
        );
        redisTemplate.opsForValue().set(serviceInstanceKey, instanceInfo, Duration.ofMinutes(10));
    }

    private boolean isProviderStale(ProviderInfo provider) {
        if (provider.getLastDiscovered() == null) {
            return true;
        }

        Duration timeSinceDiscovery = Duration.between(
                provider.getLastDiscovered(), LocalDateTime.now());

        return timeSinceDiscovery.compareTo(PROVIDER_STALE_THRESHOLD) > 0;
    }

    private LocalDateTime parseDateTime(String dateTimeStr) {
        if (dateTimeStr == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(dateTimeStr);
        } catch (Exception e) {
            return null;
        }
    }

    private List<ProviderInfo> getDefaultProviders() {
        // Static list as fallback
        return Arrays.asList(
                ProviderInfo.builder()
                        .name("WATER")
                        .displayName("SONEDE (Water)")
                        .type("WATER")
                        .available(true)
                        .config(Map.of("identifierType", "CIN", "identifierLength", 8))
                        .build(),
                ProviderInfo.builder()
                        .name("ELECTRICITY")
                        .displayName("STEG (Electricity)")
                        .type("ELECTRICITY")
                        .available(true)
                        .config(Map.of("identifierType", "CONTRACT", "identifierLength", 9))
                        .build(),
                ProviderInfo.builder()
                        .name("NETFLIX")
                        .displayName("Netflix")
                        .type("SUBSCRIPTION")
                        .available(true)
                        .config(Map.of("identifierType", "EMAIL"))
                        .build()
        );
    }

    @Getter
    @Setter
    @ToString
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProviderInfo {
        private String name;
        private String displayName;
        private String type;
        private boolean available;
        private String healthCheckUrl;
        private Map<String, Object> config;
        private LocalDateTime lastDiscovered;
        private LocalDateTime lastHealthy;
        private String serviceName;
        private Integer servicePort;
    }
}