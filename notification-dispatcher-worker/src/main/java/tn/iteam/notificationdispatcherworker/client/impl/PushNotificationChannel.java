package tn.iteam.notificationdispatcherworker.client.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import tn.iteam.common.dto.NotificationResult;
import tn.iteam.notificationdispatcherworker.client.INotificationChannel;

import java.util.HashMap;
import java.util.Map;

/**
 * Push notification channel
 * Calls external push service provider (Firebase, OneSignal, etc.)
 */
@Component
@Slf4j
public class PushNotificationChannel implements INotificationChannel {

    private static final String CHANNEL_NAME = "PUSH";
    private static final String PROVIDER_NAME = "FirebasePush";

    @Value("${notification.provider.push.url:http://localhost:9022/api/notifications/push}")
    private String pushProviderUrl;

    @Value("${notification.provider.push.apiKey:demo-push-key-11111}")
    private String apiKey;

    @Value("${notification.provider.push.enabled:false}")
    private boolean enabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public PushNotificationChannel(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public NotificationResult send(Long clientId, String message, String type) {
        log.info("[PUSH-CHANNEL] Sending push notification to client: {}", clientId);
        try {
            // Build request
            Map<String, Object> request = new HashMap<>();
            request.put("clientId", clientId);
            request.put("deviceToken", getClientDeviceToken(clientId)); // Fetch from user service
            request.put("title", buildTitle(type));
            request.put("body", message);
            request.put("type", type);
            request.put("data", Map.of(
                    "notificationType", type,
                    "clientId", clientId
            ));

            // Set headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

            // Call external push provider
            ResponseEntity<String> response = restTemplate.postForEntity(
                    pushProviderUrl,
                    entity,
                    String.class
            );

            // Parse response
            NotificationResult result = parseProviderResponse(response.getBody());

            log.info("[PUSH-CHANNEL] Push notification sent successfully - MessageID: {}",
                    result.getMessageId());

            return result;
        } catch (Exception e) {
            log.error("[PUSH-CHANNEL] Error sending push notification", e);

            return NotificationResult.builder()
                    .success(false)
                    .channel(CHANNEL_NAME)
                    .providerName(PROVIDER_NAME)
                    .errorMessage(e.getMessage())
                    .retriable(true)
                    .build();
        }
    }

    /**
     * Parse provider response
     */
    private NotificationResult parseProviderResponse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);

            return NotificationResult.builder()
                    .success(root.path("status").asText().equalsIgnoreCase("SUCCESS"))
                    .channel(CHANNEL_NAME)
                    .providerName(PROVIDER_NAME)
                    .messageId(root.path("messageId").asText())
                    .errorMessage(root.has("error") ? root.path("error").asText() : null)
                    .retriable(root.path("retriable").asBoolean(true))
                    .build();

        } catch (Exception e) {
            log.error("[PUSH-CHANNEL] Error parsing response", e);
            return NotificationResult.builder()
                    .success(false)
                    .channel(CHANNEL_NAME)
                    .errorMessage("Failed to parse provider response")
                    .retriable(false)
                    .build();
        }
    }

    /**
     * Build notification title based on type
     */
    private String buildTitle(String type) {
        return switch (type.toUpperCase()) {
            case "PAYMENT_SUCCESS" -> "Payment Successful";
            case "PAYMENT_FAILED" -> "Payment Failed";
            case "BILL_DUE" -> "Bill Due";
            case "BILL_OVERDUE" -> "Bill Overdue";
            default -> "Notification";
        };
    }

    /**
     * Get client device token (mock - fetch from user service in production)
     */
    private String getClientDeviceToken(Long clientId) {
        // TODO: Call user-management-service to get device token
        return "device_token_" + clientId;
    }

    @Override
    public String getChannelName() {
        return CHANNEL_NAME;
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }
}
