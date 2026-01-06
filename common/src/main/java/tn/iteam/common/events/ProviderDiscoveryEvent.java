package tn.iteam.common.events;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProviderDiscoveryEvent {

    private String eventType; // PROVIDERS_DISCOVERED, PROVIDER_UNAVAILABLE
    private String serviceName; // bill-sync-worker
    private String serviceInstance; // bill-sync-worker:8088
    private List<ProviderData> providers;
    private LocalDateTime timestamp;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProviderData {
        private String providerName; // WATER, ELECTRICITY, etc.
        private String displayName; // SONEDE (Water)
        private String providerType; // WATER, ELECTRICITY, etc.
        private boolean available;
        private String healthCheckUrl;
        private Map<String, Object> config;
        private String serviceName;
        private Integer servicePort;
        private LocalDateTime lastDiscovered;
        private LocalDateTime lastHealthy;
    }
}
