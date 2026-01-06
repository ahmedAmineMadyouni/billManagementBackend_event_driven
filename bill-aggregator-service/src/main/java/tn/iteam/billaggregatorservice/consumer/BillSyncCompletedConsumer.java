package tn.iteam.billaggregatorservice.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.kafka.core.KafkaTemplate;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.billaggregatorservice.repositories.BillRepository;
import tn.iteam.billaggregatorservice.service.BillAggregatorService;
import tn.iteam.billaggregatorservice.service.SyncCoordinatorService;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.BillSyncCompletedEvent;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
/**
 * Kafka consumer for bill-sync-completed-events
 * Updates bill_aggregator_db with synced bills from Bill Sync Worker
 */
@Component
@Slf4j
public class BillSyncCompletedConsumer {

    private static final String AUDIT_TOPIC = "audit-events";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final BillRepository billRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final SyncCoordinatorService syncCoordinatorService;
    private final BillAggregatorService billAggregatorService;

    public BillSyncCompletedConsumer(
            BillRepository billRepository,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper, SyncCoordinatorService syncCoordinatorService, BillAggregatorService billAggregatorService) {
        this.billRepository = billRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.syncCoordinatorService = syncCoordinatorService;
        this.billAggregatorService = billAggregatorService;
    }

    /**
     * Consume bill-sync-completed events and update bill_aggregator_db
     */
    @KafkaListener(
            topics = "${kafka.topics.bill-sync-completed:bill-sync-completed-events}",
            groupId = "${spring.application.name}-sync-group",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeBillSyncCompletedEvent(
            @Payload BillSyncCompletedEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment) {

        log.info("=== Bill Sync Completed Event Received ===");
        log.info("Key: {}, Partition: {}, Offset: {}", key, partition, offset);
        log.info("Client: {}, Provider: {}, Bills: {}",
                event.getClientId(), event.getProvider(), event.getBillsSynced());

        try {
            // Log event for ELK
            int off =  Integer.valueOf(Long.valueOf(offset).intValue());
            logEventForELK(event, partition, off);

            int created = 0;
            int updated = 0;

            // Process each synced bill
            for (BillSyncCompletedEvent.SyncedBillData syncedBill : event.getBills()) {
                try {
                    boolean isNew = saveBillToAggregatorDb(event.getClientId(), syncedBill);
                    if (isNew) {
                        created++;
                    } else {
                        updated++;
                    }
                } catch (Exception e) {
                    log.error("[BILL-AGGREGATOR] Error saving bill: {}",
                            syncedBill.getExternalBillId(), e);
                }
            }

            // Notify SyncCoordinatorService about completion
            syncCoordinatorService.markSyncCompleted(
                    event.getClientId(),
                    event.getProvider(),
                    event.getBillsSynced()
            );

            // Invalidate cache
            billAggregatorService.refreshCache(event.getClientId());

            // Publish audit event
            publishAuditEvent(
                    event.getClientId(),
                    event.getProvider(),
                    created,
                    updated
            );

            // Acknowledge message
            if (acknowledgment != null) {
                acknowledgment.acknowledge();
            }

            log.info("[BILL-AGGREGATOR] Processed sync event - Created: {}, Updated: {}",
                    created, updated);

        } catch (Exception e) {
            log.error("[BILL-AGGREGATOR] Error processing bill sync event", e);
            throw new RuntimeException("Bill sync event processing failed", e);
        }
    }

    /**
     * Save or update bill in bill_aggregator_db
     * Returns true if new bill was created, false if updated
     */
    private boolean saveBillToAggregatorDb(Long clientId, BillSyncCompletedEvent.SyncedBillData syncedBill) {
        // Check if bill already exists (by external ID + provider)
        Optional<Bill> existingBill = billRepository
                .findByRefBillAndProvider(
                        parseRefBill(syncedBill.getExternalBillId()),
                        syncedBill.getProvider()
                );

        Bill bill;
        boolean isNew = false;

        if (existingBill.isPresent()) {
            // Update existing bill
            bill = existingBill.get();
            log.debug("[BILL-AGGREGATOR] Updating existing bill: {}", syncedBill.getExternalBillId());
        } else {
            // Create new bill
            bill = new Bill();
            bill.setClientId(clientId);
            bill.setProvider(syncedBill.getProvider());
            isNew = true;
            log.debug("[BILL-AGGREGATOR] Creating new bill: {}", syncedBill.getExternalBillId());
        }

        // Map synced bill data to Bill entity
        bill.setRefBill(parseRefBill(syncedBill.getExternalBillId()));
        bill.setDescription(syncedBill.getDescription() != null ? syncedBill.getDescription() : syncedBill.getProvider()+ " Bill");
        bill.setMontant(syncedBill.getAmount());
        bill.setCurrency(syncedBill.getCurrency() != null ? syncedBill.getCurrency() : "MAD");
        bill.setType(mapProviderToBillType(syncedBill.getBillType() != null ? syncedBill.getBillType() : syncedBill.getProvider()));
        bill.setStatus(mapStatusToBillStatus(syncedBill.getStatus()));

        if (syncedBill.getDueDate() != null) {
            try {
                bill.setDueDate(LocalDate.parse(syncedBill.getDueDate(), DATE_FORMATTER));
            } catch (Exception e) {
                log.warn("Failed to parse due date: {}", syncedBill.getDueDate());
            }
        }

        if (syncedBill.getIssueDate() != null) {
            try {
                bill.setIssueDate(LocalDate.parse(syncedBill.getIssueDate(), DATE_FORMATTER));
            } catch (Exception e) {
                log.warn("Failed to parse issue date: {}", syncedBill.getIssueDate());
            }
        }

        // Store raw provider data
        if (syncedBill.getRawProviderData() != null) {
            bill.setRawResponse(syncedBill.getRawProviderData());
        }

        // Store consumption details if available
        if (syncedBill.getConsumptionDetails() != null) {
            bill.setStandardizedData(syncedBill.getConsumptionDetails());
        }

        billRepository.save(bill);

        log.debug("[BILL-AGGREGATOR] Saved bill to bill_aggregator_db: {}", bill.getRefBill());

        return isNew;
    }

    private Long parseRefBill(String externalBillId) {
        try {
            // Try to parse as number
            return Long.parseLong(externalBillId.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            // Use hash code as fallback
            return (long) externalBillId.hashCode();
        }
    }

    /**
     * Map provider name to BillType
     */
    private BillType mapProviderToBillType(String provider) {
        return switch (provider.toUpperCase()) {
            case "WATER" -> BillType.WATER;
            case "ELECTRICITY" -> BillType.ELECTRICITY;
            case "CITY" -> BillType.CITY;
            case "NETFLIX" -> BillType.NETFLIX;
            case "GYM" -> BillType.GYM;
            case "GAS" -> BillType.GAZ;
            case "AMANDES" -> BillType.FINES;
            case "INTERNET" -> BillType.INTERNET;
            case "PHONE" -> BillType.PHONE;
            default -> BillType.OTHER;
        };
    }

    /**
     * Map status string to BillStatus enum
     */
    private BillStatus mapStatusToBillStatus(String status) {
        if (status == null) {
            return BillStatus.PENDING;
        }
        return switch (status.toUpperCase()) {
            case "PAID" -> BillStatus.PAID;
            case "PENDING", "UNPAID" -> BillStatus.PENDING;
            case "OVERDUE" -> BillStatus.OVERDUE;
            case "CANCELLED" -> BillStatus.CANCELLED;
            default -> BillStatus.PENDING;
        };
    }

    /**
     * Publish audit event
     */
    private void publishAuditEvent(Long clientId, String provider, int created, int updated) {
        try {
            AuditEvent audit = AuditEvent.builder()
                    .action("BILLS_AGGREGATED")
                    .username(String.valueOf(clientId))
                    .timestamp(LocalDateTime.now())
                    .details(String.format("Aggregated bills from %s: %d created, %d updated",
                            provider, created, updated))
                    .serviceName("bill-aggregator-service")
                    .build();

            kafkaTemplate.send(AUDIT_TOPIC, String.valueOf(clientId), audit);

            log.debug("[BILL-AGGREGATOR] Published audit event");
        } catch (Exception e) {
            log.error("[BILL-AGGREGATOR] Failed to publish audit event", e);
        }
    }

    /**
     * Log event for ELK
     */
    private void logEventForELK(BillSyncCompletedEvent event, int partition, int offset) {
        try {
            log.info("BILL_SYNC_COMPLETED_EVENT: {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "BILL_SYNC_COMPLETED_EVENT_CONSUMED",
                            "clientId", event.getClientId(),
                            "provider", event.getProvider(),
                            "billsSynced", event.getBillsSynced(),
                            "kafkaPartition", partition,
                            "kafkaOffset", offset,
                            "timestamp", event.getTimestamp()
                    )));
        } catch (Exception e) {
            log.warn("Failed to log event as JSON", e);
        }
    }
}
