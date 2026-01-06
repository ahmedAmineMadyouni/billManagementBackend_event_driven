package tn.iteam.auditloggerworker.service;


import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.auditloggerworker.repository.AuditLogRepository;
import tn.iteam.auditloggerworker.dao.AuditLog;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.AuditLogCreatedEvent;

import java.time.LocalDateTime;
import java.util.List;


/**
 * Audit Logger Worker Service - CORRECTED for Event-Driven Architecture
 *
 * ARCHITECTURE PATTERN: CQRS (Command Query Responsibility Segregation)
 *
 * WRITE SIDE (Command):
 * - Consumes AuditEvent from audit-events topic
 * - Saves to audit_logger_db (WRITE database)
 * - Publishes AuditLogCreatedEvent to audit-log-created topic
 *
 * The Query Service (READ side) will consume AuditLogCreatedEvent
 * and save to its own audit_query_db (READ database)
 *
 * This maintains proper separation of concerns and database-per-service pattern
 */
@Service
@Slf4j
public class AuditLoggerService {

    private final AuditLogRepository auditLogRepository;
    private final AuditMetricsService metricsService;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String AUDIT_LOG_CREATED_TOPIC = "audit-log-created";


    public AuditLoggerService(AuditLogRepository auditLogRepository, AuditMetricsService metricsService, KafkaTemplate<String, Object> kafkaTemplate) {
        this.auditLogRepository = auditLogRepository;
        this.metricsService = metricsService;
        this.kafkaTemplate = kafkaTemplate;
    }


    /**
     * Kafka listener for audit events (COMMAND side)
     * Topic: audit-events
     * Group: audit-group
     *
     * Flow:
     * 1. Receive AuditEvent
     * 2. Save to audit_logger_db (WRITE database)
     * 3. Publish AuditLogCreatedEvent for Query Service
     */
    @KafkaListener(
            topics = "audit-events",
            groupId = "audit-group",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeAuditEvent(
            @Payload AuditEvent auditEvent,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment
    ) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("Received audit event from topic: {}, partition: {}, offset: {}",
                    topic, partition, offset);
            log.debug("Audit event details: action={}, username={}, service={}",
                    auditEvent.getAction(), auditEvent.getUsername(), auditEvent.getServiceName());

            // Convert AuditEvent to AuditLog entity
            AuditLog auditLog = convertToEntity(auditEvent);

            // Persist to WRITE database (audit_logger_db)
            long dbStartTime = System.currentTimeMillis();
            AuditLog savedLog = auditLogRepository.save(auditLog);
            long dbDuration = System.currentTimeMillis() - dbStartTime;

            log.info("Successfully persisted audit log with ID: {} to WRITE database",
                    savedLog.getId());

            // CQRS: Publish event to sync with Query Service (READ database)
            publishAuditLogCreatedEvent(savedLog);

            // Record metrics
            metricsService.recordDatabaseOperation("save", dbDuration, true);
            long processingTime = System.currentTimeMillis() - startTime;
            metricsService.recordSuccess(
                    auditEvent.getAction(),
                    auditEvent.getUsername(),
                    processingTime
            );

            // Manually acknowledge the message
            if (acknowledgment != null) {
                acknowledgment.acknowledge();
                log.debug("Message acknowledged for offset: {}", offset);
            }

        } catch (Exception e) {
            log.error("Error processing audit event from offset {}: {}", offset, e.getMessage(), e);

            // Record failure metrics
            metricsService.recordFailure(
                    auditEvent.getAction(),
                    auditEvent.getUsername(),
                    e.getMessage()
            );

            // Don't acknowledge on error - message will be reprocessed
            throw e;
        }
    }

    /**
     * CQRS: Publish AuditLogCreatedEvent for Query Service to consume
     *
     * This event allows the Query Service to maintain its own READ database
     * without direct database access to the Logger's WRITE database
     */
    private void publishAuditLogCreatedEvent(AuditLog auditLog) {
        try {
            AuditLogCreatedEvent event = AuditLogCreatedEvent.builder()
                    .id(auditLog.getId())
                    .action(auditLog.getAction())
                    .username(auditLog.getUsername())
                    .timestamp(auditLog.getTimestamp())
                    .details(auditLog.getDetails())
                    .serviceName(auditLog.getServiceName())
                    .ipAddress(auditLog.getIpAddress())
                    .userAgent(auditLog.getUserAgent())
                    .createdAt(auditLog.getCreatedAt())
                    .build();

            kafkaTemplate.send(AUDIT_LOG_CREATED_TOPIC, auditLog.getUsername(), event);

            log.debug("Published AuditLogCreatedEvent for ID: {} to topic: {}",
                    auditLog.getId(), AUDIT_LOG_CREATED_TOPIC);

        } catch (Exception e) {
            log.error("Failed to publish AuditLogCreatedEvent for ID: {}: {}",
                    auditLog.getId(), e.getMessage(), e);
            // Don't throw - we still saved to our database successfully
            // Query service will eventually catch up via retry or manual sync
        }
    }

    /**
     * Convert AuditEvent (from Kafka) to AuditLog (Entity)
     */
    private AuditLog convertToEntity(AuditEvent auditEvent) {
        return AuditLog.builder()
                .action(auditEvent.getAction())
                .username(auditEvent.getUsername())
                .timestamp(auditEvent.getTimestamp() != null
                        ? auditEvent.getTimestamp()
                        : LocalDateTime.now())
                .details(auditEvent.getDetails())
                .serviceName(auditEvent.getServiceName())
                .ipAddress(auditEvent.getIpAddress())
                .userAgent(auditEvent.getUserAgent())
                .build();
    }

    /**
     * Batch processing support (optional enhancement)
     * Also publishes events for each log in the batch
     */
    @KafkaListener(
            topics = "audit-events-batch",
            groupId = "audit-batch-group",
            containerFactory = "batchKafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeAuditEventsBatch(
            @Payload java.util.List<AuditEvent> auditEvents,
            Acknowledgment acknowledgment
    ) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("Received batch of {} audit events", auditEvents.size());

            // Convert all events to entities
            java.util.List<AuditLog> auditLogs = auditEvents.stream()
                    .map(this::convertToEntity)
                    .collect(java.util.stream.Collectors.toList());

            // Batch insert to WRITE database
            long dbStartTime = System.currentTimeMillis();
            java.util.List<AuditLog> savedLogs = auditLogRepository.saveAll(auditLogs);
            long dbDuration = System.currentTimeMillis() - dbStartTime;

            log.info("Successfully persisted batch of {} audit logs to WRITE database",
                    savedLogs.size());

            // CQRS: Publish events for Query Service
            savedLogs.forEach(this::publishAuditLogCreatedEvent);

            // Record metrics
            metricsService.recordDatabaseOperation("batch_save", dbDuration, true);
            long totalProcessingTime = System.currentTimeMillis() - startTime;
            metricsService.recordBatchProcessing(auditEvents.size(), totalProcessingTime);

            if (acknowledgment != null) {
                acknowledgment.acknowledge();
            }

        } catch (Exception e) {
            log.error("Error processing audit events batch: {}", e.getMessage(), e);
            throw e;
        }
    }
}
