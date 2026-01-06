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
 * SMS notification channel
 * Calls external SMS provider (Twilio, Nexmo, etc.)
 */
@Component
@Slf4j
public class SMSNotificationChannel implements INotificationChannel {

    private static final String CHANNEL_NAME = "SMS";
    private static final String PROVIDER_NAME = "TwilioSMS";

    @Value("${notification.provider.sms.url:http://localhost:9021/api/notifications/sms}")
    private String smsProviderUrl;

    @Value("${notification.provider.sms.apiKey:demo-sms-key-67890}")
    private String apiKey;

    @Value("${notification.provider.sms.enabled:false}")
    private boolean enabled;

    @Value("${notification.provider.sms.from:+21600000000}")
    private String fromNumber;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public SMSNotificationChannel(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public NotificationResult send(Long clientId, String message, String type) {
        log.info("[SMS-CHANNEL] Sending SMS notification to client: {}", clientId);

        try {
            // Build request
            Map<String, Object> request = new HashMap<>();
            request.put("clientId", clientId);
            request.put("to", getClientPhoneNumber(clientId)); // Fetch from user service
            request.put("from", fromNumber);
            request.put("message", truncateForSMS(message)); // SMS has character limit
            request.put("type", type);

            // Set headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

            // Call external SMS provider
            ResponseEntity<String> response = restTemplate.postForEntity(
                    smsProviderUrl,
                    entity,
                    String.class
            );

            // Parse response
            NotificationResult result = parseProviderResponse(response.getBody());

            log.info("[SMS-CHANNEL] SMS sent successfully - MessageID: {}",
                    result.getMessageId());

            return result;

        } catch (Exception e) {
            log.error("[SMS-CHANNEL] Error sending SMS", e);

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
            log.error("[SMS-CHANNEL] Error parsing response", e);
            return NotificationResult.builder()
                    .success(false)
                    .channel(CHANNEL_NAME)
                    .errorMessage("Failed to parse provider response")
                    .retriable(false)
                    .build();
        }
    }

    /**
     * Truncate message to fit SMS character limit (160 chars)
     */
    private String truncateForSMS(String message) {
        int maxLength = 160;
        if (message.length() <= maxLength) {
            return message;
        }
        return message.substring(0, maxLength - 3) + "...";
    }

    /**
     * Get client phone number (mock - fetch from user service in production)
     */
    private String getClientPhoneNumber(Long clientId) {
        // TODO: Call user-management-service to get client phone
        return "+216" + String.format("%08d", clientId);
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
