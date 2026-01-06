package tn.iteam.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDateTime;

import java.util.UUID;



/**
 * Audit Log Created Event - For CQRS Pattern
 *
 * Published by: audit-logger-worker (WRITE side)
 * Consumed by: audit-query-service (READ side)
 *
 * This event enables the Query Service to maintain its own database
 * without direct access to the Logger's database, maintaining proper
 * microservices separation and database-per-service pattern.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class AuditLogCreatedEvent {

    /**
     * Audit log ID from the WRITE database
     * Query service may use different ID in its READ database
     */
    private Long id;

    private String action;
    private String username;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    private String details;
    private String serviceName;
    private String ipAddress;
    private String userAgent;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    /**
     * Event metadata
     */
    @Builder.Default
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime eventTimestamp = LocalDateTime.now();

    @Builder.Default
    private String eventId = java.util.UUID.randomUUID().toString();
}
