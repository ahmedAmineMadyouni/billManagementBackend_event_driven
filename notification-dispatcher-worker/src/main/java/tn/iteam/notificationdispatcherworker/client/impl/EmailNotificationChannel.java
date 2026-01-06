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
 * Email notification channel
 * Calls external email service provider
 */
@Component
@Slf4j
public class EmailNotificationChannel implements INotificationChannel {

    private static final String CHANNEL_NAME = "EMAIL";
    private static final String PROVIDER_NAME = "SendGrid"; // or "SMTP", "AWS SES"

    @Value("${notification.provider.email.url:http://localhost:9020/api/notifications/email}")
    private String emailProviderUrl;

    @Value("${notification.provider.email.apiKey:demo-email-key-12345}")
    private String apiKey;

    @Value("${notification.provider.email.enabled:true}")
    private boolean enabled;

    @Value("${notification.provider.email.from:noreply@billmanagement.tn}")
    private String fromEmail;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public EmailNotificationChannel(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }


    @Override
    public NotificationResult send(Long clientId, String message, String type) {
        log.info("[EMAIL-CHANNEL] Sending email notification to client: {}", clientId);

        try {
            // Build request
            Map<String, Object> request = new HashMap<>();
            request.put("clientId", clientId);
            request.put("to", getClientEmail(clientId)); // In production, fetch from user service
            request.put("from", fromEmail);
            request.put("subject", buildSubject(type));
            request.put("body", message);
            request.put("type", type);

            // Set headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

            // Call external email provider
            ResponseEntity<String> response = restTemplate.postForEntity(
                    emailProviderUrl,
                    entity,
                    String.class
            );

            // Parse response
            NotificationResult result = parseProviderResponse(response.getBody());

            log.info("[EMAIL-CHANNEL] Email sent successfully - MessageID: {}",
                    result.getMessageId());

            return result;

        } catch (Exception e) {
            log.error("[EMAIL-CHANNEL] Error sending email", e);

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
            log.error("[EMAIL-CHANNEL] Error parsing response", e);
            return NotificationResult.builder()
                    .success(false)
                    .channel(CHANNEL_NAME)
                    .errorMessage("Failed to parse provider response")
                    .retriable(false)
                    .build();
        }
    }

    /**
     * Build email subject based on notification type
     */
    private String buildSubject(String type) {
        return switch (type.toUpperCase()) {
            case "PAYMENT_SUCCESS" -> "Payment Confirmation";
            case "PAYMENT_FAILED" -> "Payment Failed";
            case "BILL_DUE" -> "Bill Due Reminder";
            case "BILL_OVERDUE" -> "Overdue Bill Notice";
            case "CLIENT_CREATED" -> "Welcome to Bill Management";
            case "SECURITY_ALERT" -> "Security Alert";
            default -> "Notification from Bill Management";
        };
    }

    /**
     * Get client email (mock - in production, fetch from user service)
     */
    private String getClientEmail(Long clientId) {
        // TODO: Call user-management-service to get client email
        return "client" + clientId + "@example.com";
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
