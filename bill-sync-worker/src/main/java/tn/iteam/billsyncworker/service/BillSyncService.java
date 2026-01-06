package tn.iteam.billsyncworker.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.billsyncworker.adapter.IBillAdapter;
import tn.iteam.billsyncworker.dao.SyncLog;
import tn.iteam.billsyncworker.dao.SynchronizedBill;
import tn.iteam.billsyncworker.dto.ProviderBillResponse;
import tn.iteam.billsyncworker.dto.SyncResultDTO;
import tn.iteam.billsyncworker.repository.SyncLogRepository;
import tn.iteam.billsyncworker.repository.SynchronizedBillRepository;
import tn.iteam.common.dto.UnifiedBillDTO;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.BillSyncCompletedEvent;
import tn.iteam.common.events.BillUpdateEvent;
import tn.iteam.common.events.RetryEvent;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Bill Synchronization Service
 * Fetches bills from external providers and persists them to bill_sync_db
 * Publishes BillSyncCompletedEvent for Bill Aggregator to consume
 */
@Service
@Slf4j
public class BillSyncService {

    private static final String AUDIT_TOPIC = "audit-events";
    private static final String RETRY_TOPIC = "retry-events";
    private static final String BILL_SYNC_COMPLETED_TOPIC = "bill-sync-completed-events";
    private static final int MAX_RETRIES = 3;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final List<IBillAdapter> providerClients;
    private final SynchronizedBillRepository billRepository;
    private final SyncLogRepository syncLogRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public BillSyncService(
            List<IBillAdapter> providerClients,
            SynchronizedBillRepository billRepository,
            SyncLogRepository syncLogRepository,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper) {
        this.providerClients = providerClients;
        this.billRepository = billRepository;
        this.syncLogRepository = syncLogRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;

        log.info("[BILL-SYNC] Initialized with {} provider clients", providerClients.size());
    }


    /**
     * Synchronize bills from external provider
     * This is called by the Kafka consumer
     */
    @Transactional
    public SyncResultDTO syncBillsForClient(Long clientId, String accountNumber, String provider) {

        log.info("[BILL-SYNC] Forwarding sync request for client: {}, provider: {}", clientId, provider);
        log.info("[BILL-SYNC] Starting bill sync for client: {}, provider: {}, account: {}",
                clientId, provider, accountNumber);


        // Validate input
        if (clientId == null) {
            throw new IllegalArgumentException("Client ID is required");
        }

        if (provider == null || provider.trim().isEmpty()) {
            throw new IllegalArgumentException("Provider is required");
        }

        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Account number is required");
        }

        long startTime = System.currentTimeMillis();
        List<SynchronizedBill> syncedBills = new ArrayList<>();
        int billsFailed = 0;
        String errorMessage = null;


        try {
            // Step 1: Find adapter
            // Find the appropriate adapter for the provider
            IBillAdapter adapter = findAdapterByProvider(provider);

            // Step 2: Validate and fetch bills
            // Validate identifier format using adapter
            if (!adapter.validateClientIdentifier(accountNumber)) {
                throw new IllegalArgumentException(
                        String.format("Invalid account number format for provider %s: %s",
                                provider, maskSensitiveInfo(accountNumber)));
            }

            log.info("[BILL-SYNC] Fetching bills from {} for client identifier: {}", provider, maskSensitiveInfo(accountNumber));

            // Fetch bills using the adapter
            // Fetch bills from external provider (THIS IS WHERE WE CALL SIMULATOR)
            List<UnifiedBillDTO> fetchedBills = fetchBillsWithAdapter(adapter, accountNumber);

            // Step 3: Persist bills
            // Persist each bill to bill_sync_db
            for (UnifiedBillDTO unifiedBill : fetchedBills) {
                try {
//                    BillSyncCompletedEvent.SyncedBillData x = new BillSyncCompletedEvent.SyncedBillData();
//                    x.setClientName(unifiedBill.getClientName());
//                    x.setBillType(unifiedBill.getBillType().toString());

                    ProviderBillResponse providerBill = convertToProviderResponse(unifiedBill);
                    SynchronizedBill syncedBill = persistBill(clientId, provider, providerBill);
                    syncedBills.add(syncedBill);
                } catch (Exception e) {
                    log.error("[BILL-SYNC] Failed to persist bill: {}", unifiedBill.getProviderBillId(), e);
                    billsFailed++;
                }
            }

            log.info("[BILL-SYNC] Fetched {} bills from provider: {}", fetchedBills.size(), provider);
            // Step 4: Publish completion event
            if (!syncedBills.isEmpty()) {
                // IMPORTANT: Publish BillSyncCompletedEvent for Bill Aggregator
                publishBillSyncCompletedEvent(clientId, provider, syncedBills);
            }

            // Step 5: Log results
            // Log sync result
            logResults(clientId, provider, syncedBills, billsFailed, errorMessage, startTime);


            return buildSuccessResult(clientId, provider, syncedBills.size(), billsFailed, startTime);

        } catch (Exception e) {
            log.error("[BILL-SYNC] Sync failed for client: {}, provider: {}", clientId, provider, e);

            long duration = System.currentTimeMillis() - startTime;
            errorMessage = e.getMessage();

            // Log sync failure
            logSyncResult(clientId, provider, 0, e.getMessage(), duration);

            // Publish audit event
            publishAuditEvent(clientId, provider, 0, false);

            // Publish retry event
            publishRetryEvent(clientId, provider, accountNumber, e.getMessage());

            return buildFailureResult(clientId, provider, errorMessage, startTime);
        }
    }

    /**
     * Convert UnifiedBillDTO to ProviderBillResponse
     */
    private ProviderBillResponse convertToProviderResponse(UnifiedBillDTO unifiedBill) {
        try {
            String providerDataJson = convertProviderDataToJson(unifiedBill.getProviderSpecificData()); //objectMapper.writeValueAsString(unifiedBill.getProviderSpecificData());

            return ProviderBillResponse.builder()
                    .externalBillId(unifiedBill.getProviderBillId())
                    .accountNumber(unifiedBill.getClientIdentifier())
                    .amount(unifiedBill.getAmount())
                    .currency(unifiedBill.getCurrency())
                    .dueDate(unifiedBill.getDueDate() != null ? unifiedBill.getDueDate().atStartOfDay() : null)
                    .issueDate(unifiedBill.getIssueDate() != null ? unifiedBill.getIssueDate().atStartOfDay() : null)
                    .status(unifiedBill.getStatus().name())
                    .providerName(unifiedBill.getProviderName())
                    .providerData(providerDataJson)
                    .build();
        } catch (Exception e) {
            log.warn("[BILL-SYNC] Failed to serialize provider data", e);
            return ProviderBillResponse.fromUnifiedBillDTO(unifiedBill);
        }
    }

    /**
     * Convert provider data map to JSON string
     */
    private String convertProviderDataToJson(Map<String, Object> providerData) {
        try {
            return objectMapper.writeValueAsString(providerData);
        } catch (Exception e) {
            log.warn("Failed to convert provider data to JSON", e);
            return "{}";
        }
    }

    private IBillAdapter findAdapterByProvider(String provider) {
        return providerClients.stream()
                .filter(a -> a.getProviderName().equalsIgnoreCase(provider))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No adapter found for provider: " + provider));
    }

    private List<UnifiedBillDTO> fetchBillsWithAdapter(IBillAdapter adapter, String accountNumber) {
        if (!adapter.isAvailable()) {
            throw new IllegalStateException("Adapter for " + adapter.getProviderName() + " is not available");
        }

        log.info("[BILL-SYNC] Fetching bills from {} for account: {}",
                adapter.getProviderName(), maskSensitiveInfo(accountNumber));

        return adapter.fetchBills(accountNumber);
    }

    private void logResults(Long clientId, String provider, List<SynchronizedBill> bills,
                            int failed, String error, long startTime) {
        long duration = System.currentTimeMillis() - startTime;

        // Log to database
        logSyncResult(clientId, provider, bills.size(), error, duration);

        // Publish audit
        publishAuditEvent(clientId, provider, bills.size(), true);

        // Log to console
        log.info("[BILL-SYNC] Sync completed - Client: {}, Provider: {}, Success: {}, Failed: {}, Duration: {}ms",
                clientId, provider, bills.size(), failed, duration);
    }


    private SyncResultDTO buildSuccessResult(Long clientId, String provider,
                                             int synced, int failed, long startTime) {
        return SyncResultDTO.builder()
                .clientId(clientId)
                .provider(provider)
                .billsSynced(synced)
                .billsFailed(failed)
                .success(true)
                .errorMessage(null)
                .durationMs(System.currentTimeMillis() - startTime)
                .build();
    }

    private SyncResultDTO buildFailureResult(Long clientId, String provider,
                                             String error, long startTime) {
        return SyncResultDTO.builder()
                .clientId(clientId)
                .provider(provider)
                .billsSynced(0)
                .billsFailed(0)
                .success(false)
                .errorMessage(error)
                .durationMs(System.currentTimeMillis() - startTime)
                .build();
    }

    private String maskSensitiveInfo(String info) {
        if (info == null || info.length() < 4) return "***";
        return info.substring(0, 2) + "***" + info.substring(info.length() - 2);
    }


    /**
     * Persist bill to bill_sync_db
     */
    private SynchronizedBill persistBill(Long clientId, String provider, ProviderBillResponse providerBill) {
        // Check if bill already exists (idempotency)
        Optional<SynchronizedBill> existingBill = billRepository
                .findByClientIdAndProviderAndExternalBillId(clientId, provider, providerBill.getExternalBillId());

        SynchronizedBill bill;

        if (existingBill.isPresent()) {
            // Update existing bill
            bill = existingBill.get();
            log.debug("[BILL-SYNC] Updating existing bill: {}", bill.getExternalBillId());
        } else {
            // Create new bill
            bill = new SynchronizedBill();
            bill.setClientId(clientId);
            bill.setProvider(provider);
            bill.setExternalBillId(providerBill.getExternalBillId());
        }

        // Update bill fields
        bill.setAccountNumber(providerBill.getAccountNumber());
        bill.setAmount(providerBill.getAmount());
        bill.setCurrency(providerBill.getCurrency());
        bill.setDueDate(providerBill.getDueDate());
        bill.setIssueDate(providerBill.getIssueDate());
        bill.setSyncStatus("SUCCESS");
        bill.setSyncErrorMessage(null);
        bill.setLastSyncAt(LocalDateTime.now());
        bill.setProviderData(providerBill.getProviderData());

        SynchronizedBill saved = billRepository.save(bill);
        log.debug("[BILL-SYNC] Persisted bill to bill_sync_db: {}", saved.getExternalBillId());

        return saved;
    }

    /**
     * CRITICAL: Publish BillSyncCompletedEvent
     * Bill Aggregator will consume this and update bill_aggregator_db
     */
    private void publishBillSyncCompletedEvent(Long clientId, String provider, List<SynchronizedBill> bills) {
        try {
            // Convert SynchronizedBill to SyncedBillData (lightweight DTO)
            List<BillSyncCompletedEvent.SyncedBillData> billData = bills.stream()
                    .map(this::convertToSyncedBillData)
                    .collect(Collectors.toList());

            BillSyncCompletedEvent event = BillSyncCompletedEvent.builder()
                    .clientId(clientId)
                    .provider(provider)
                    .billsSynced(bills.size())
                    .bills(billData) // This needs to match BillSyncCompletedEvent structure
                    .timestamp(LocalDateTime.now())
                    .eventType("SYNC_COMPLETED")
                    .build();

            kafkaTemplate.send(BILL_SYNC_COMPLETED_TOPIC, String.valueOf(clientId), event);

            log.info("[BILL-SYNC] Published BillSyncCompletedEvent for client: {}, {} bills",
                    clientId, bills.size());
        } catch (Exception e) {
            log.error("[BILL-SYNC] Failed to publish BillSyncCompletedEvent", e);
        }
    }

    /**
     * Convert SynchronizedBill to enhanced DTO for event
     */
    private BillSyncCompletedEvent.SyncedBillData convertToSyncedBillData(SynchronizedBill bill) {
        try {
            // Parse provider data if available
            Map<String, Object> providerData = parseProviderData(bill.getProviderData());

            // Extract additional information from provider data
            String clientName = extractClientName(providerData);
            String billType = extractBillType(providerData, bill.getProvider());
            String consumptionDetails = extractConsumptionDetails(providerData);
            Double consumption = extractConsumptionValue(providerData);
            return BillSyncCompletedEvent.SyncedBillData.builder()
                    .externalBillId(bill.getExternalBillId())
                    .provider(bill.getProvider())
                    .accountNumber(bill.getAccountNumber())
                    .amount(bill.getAmount())
                    .currency(bill.getCurrency())
                    .dueDate(bill.getDueDate() != null ? bill.getDueDate().format(DATE_FORMATTER) : null)
                    .issueDate(bill.getIssueDate() != null ? bill.getIssueDate().format(DATE_FORMATTER) : null)
                    .status(determineStatus(bill, providerData))
                    .description(generateDescription(bill, providerData))
                    .clientName(clientName)
                    .providerName(getProviderDisplayName(bill.getProvider()))
                    .billType(billType)
                    .consumptionDetails(consumptionDetails)
                    .meterNumber(extractMeterNumber(providerData, bill.getAccountNumber()))
                    .billingPeriod(extractBillingPeriod(providerData))
                    .rawProviderData(bill.getProviderData())
                    .consumption(consumption)
                    .build();
        } catch (Exception e) {
            log.warn("[BILL-SYNC] Error converting bill to enhanced DTO: {}", e.getMessage());
            // Fallback to basic conversion
            return BillSyncCompletedEvent.SyncedBillData.builder()
                    .externalBillId(bill.getExternalBillId())
                    .provider(bill.getProvider())
                    .accountNumber(bill.getAccountNumber())
                    .amount(bill.getAmount())
                    .currency(bill.getCurrency())
                    .dueDate(bill.getDueDate() != null ? bill.getDueDate().format(DATE_FORMATTER) : null)
                    .issueDate(bill.getIssueDate() != null ? bill.getIssueDate().format(DATE_FORMATTER) : null)
                    .status("PENDING")
                    .description(bill.getProvider() + " Bill")
                    .providerName(bill.getProvider())
                    .billType(bill.getProvider())
                    .rawProviderData(bill.getProviderData())
                    .build();
        }
    }

    /**
     * Log sync result to bill_sync_db
     */
    private void logSyncResult(Long clientId, String provider, int billsSynced, String errorMessage, long duration) {
        SyncLog syncLog = SyncLog.builder()
                .clientId(clientId)
                .provider(provider)
                .syncStatus(errorMessage == null ? "SUCCESS" : "FAILED")
                .billsSynced(billsSynced)
                .errorMessage(errorMessage)
                .durationMs(duration)
                .build();

        syncLogRepository.save(syncLog);
    }

    /**
     * Publish audit event
     */
    private void publishAuditEvent(Long clientId, String provider, int billsSynced, boolean success) {
        try {
            AuditEvent audit = AuditEvent.builder()
                    .action(success ? "BILL_SYNC_SUCCESS" : "BILL_SYNC_FAILED")
                    .username(String.valueOf(clientId))
                    .timestamp(LocalDateTime.now())
                    .details(String.format("Synced %d bills from %s", billsSynced, provider))
                    .serviceName("bill-sync-worker")
                    .build();

            kafkaTemplate.send(AUDIT_TOPIC, String.valueOf(clientId), audit);

            log.debug("[BILL-SYNC] Published audit event");
        } catch (Exception e) {
            log.error("[BILL-SYNC] Failed to publish audit event", e);
        }
    }

    /**
     * Publish retry event for failed sync
     */
    private void publishRetryEvent(Long clientId, String provider, String accountNumber, String errorMessage) {
        try {
            Map<String, Object> eventData = Map.of(
                    "clientId", clientId,
                    "provider", provider,
                    "accountNumber", accountNumber != null ? accountNumber : ""
            );

            RetryEvent retryEvent = RetryEvent.builder()
                    .eventType("BILL_SYNC")
                    .originalEvent(objectMapper.writeValueAsString(eventData))
                    .errorMessage(errorMessage)
                    .retryCount(0)
                    .maxRetries(MAX_RETRIES)
                    .timestamp(LocalDateTime.now())
                    .build();

            kafkaTemplate.send(RETRY_TOPIC, String.valueOf(clientId), retryEvent);

            log.info("[BILL-SYNC] Published retry event for client: {}, provider: {}", clientId, provider);
        } catch (Exception e) {
            log.error("[BILL-SYNC] Failed to publish retry event", e);
        }
    }

    /**
     * Log sync event for ELK
     */
    public void logSyncEventForELK(Long clientId, String provider, SyncResultDTO result) {
        try {
            log.info("[BILL-SYNC-EVENT] {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "BILL_SYNC_COMPLETED",
                            "clientId", clientId,
                            "provider", provider,
                            "billsSynced", result.getBillsSynced(),
                            "billsFailed", result.getBillsFailed(),
                            "success", result.getSuccess(),
                            "durationMs", result.getDurationMs(),
                            "timestamp", LocalDateTime.now()
                    )));
        } catch (Exception e) {
            log.warn("[BILL-SYNC] Failed to log event as JSON", e);
        }
    }



    private Map<String, Object> parseProviderData(String providerDataJson) {
        if (providerDataJson == null || providerDataJson.isEmpty()) {
            return new HashMap<>();
        }

        try {
            return objectMapper.readValue(providerDataJson, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.warn("[BILL-SYNC] Failed to parse provider data JSON", e);
            return new HashMap<>();
        }
    }

    private String extractClientName(Map<String, Object> providerData) {
        // Try different field names
        String[] possibleFields = {"clientName", "customerName", "nomAbonne", "accountName", "residentName"};

        for (String field : possibleFields) {
            if (providerData.containsKey(field)) {
                Object value = providerData.get(field);
                if (value != null) {
                    return value.toString();
                }
            }
        }

        return null;
    }

    private String extractBillType(Map<String, Object> providerData, String defaultType) {
        // Extract from provider data or use default
        if (providerData.containsKey("billType")) {
            return providerData.get("billType").toString();
        }
        return defaultType;
    }

    private String extractConsumptionDetails(Map<String, Object> providerData) {
        try {
            Map<String, Object> consumption = new HashMap<>();

            // Common consumption fields
            String[] consumptionFields = {"consumption", "kwhConsumed", "consommation", "usage"};
            String[] previousReadingFields = {"previousReading", "indexPrecedent", "previousIndex"};
            String[] currentReadingFields = {"currentReading", "indexActuel", "currentIndex"};
            String[] unitFields = {"unit", "unite", "measurementUnit"};

            // Extract consumption
            for (String field : consumptionFields) {
                if (providerData.containsKey(field)) {
                    consumption.put("consumption", providerData.get(field));
                    break;
                }
            }

            // Extract readings
            for (String field : previousReadingFields) {
                if (providerData.containsKey(field)) {
                    consumption.put("previousReading", providerData.get(field));
                    break;
                }
            }

            for (String field : currentReadingFields) {
                if (providerData.containsKey(field)) {
                    consumption.put("currentReading", providerData.get(field));
                    break;
                }
            }

            // Extract unit
            for (String field : unitFields) {
                if (providerData.containsKey(field)) {
                    consumption.put("unit", providerData.get(field));
                    break;
                }
            }

            // Add billing period if available
            if (providerData.containsKey("billingPeriod")) {
                consumption.put("billingPeriod", providerData.get("billingPeriod"));
            }

            if (providerData.containsKey("periodeFacturation")) {
                consumption.put("billingPeriod", providerData.get("periodeFacturation"));
            }

            return objectMapper.writeValueAsString(consumption);

        } catch (Exception e) {
            log.warn("[BILL-SYNC] Failed to extract consumption details", e);
            return null;
        }
    }

    private Double extractConsumptionValue(Map<String, Object> providerData) {
        // Try to extract numeric consumption value
        String[] consumptionFields = {"consumption", "kwhConsumed", "consommation", "usage"};

        for (String field : consumptionFields) {
            if (providerData.containsKey(field)) {
                Object value = providerData.get(field);
                if (value instanceof Number) {
                    return ((Number) value).doubleValue();
                } else if (value instanceof String) {
                    try {
                        return Double.parseDouble((String) value);
                    } catch (NumberFormatException e) {
                        // Continue to next field
                    }
                }
            }
        }

        return null;
    }

    private String determineStatus(SynchronizedBill bill, Map<String, Object> providerData) {
        // Try to get status from provider data
        String[] statusFields = {"status", "etat", "paymentStatus", "statut"};

        for (String field : statusFields) {
            if (providerData.containsKey(field)) {
                String status = providerData.get(field).toString().toUpperCase();

                // Map to standard statuses
                if (status.contains("PAID") || status.contains("PAYEE") || status.contains("REGLEE")) {
                    return "PAID";
                } else if (status.contains("PENDING") || status.contains("UNPAID") || status.contains("IMPAYEE")) {
                    return "PENDING";
                } else if (status.contains("OVERDUE") || status.contains("LATE") || status.contains("RETARD")) {
                    return "OVERDUE";
                } else if (status.contains("CANCELLED") || status.contains("CANCEL") || status.contains("ANNULEE")) {
                    return "CANCELLED";
                }
            }
        }

        // Default
        return "PENDING";
    }

    private String generateDescription(SynchronizedBill bill, Map<String, Object> providerData) {
        // Try to get description from provider data
        if (providerData.containsKey("description")) {
            return providerData.get("description").toString();
        }

        if (providerData.containsKey("billingPeriod")) {
            return bill.getProvider() + " - " + providerData.get("billingPeriod");
        }

        if (providerData.containsKey("periodeFacturation")) {
            return bill.getProvider() + " - " + providerData.get("periodeFacturation");
        }

        // Generate default description
        return bill.getProvider() + " Bill - " +
                (bill.getIssueDate() != null ?
                        bill.getIssueDate().format(DateTimeFormatter.ofPattern("MMM yyyy")) :
                        "Current Period");
    }

    private String getProviderDisplayName(String provider) {
        Map<String, String> displayNames = Map.of(
                "WATER", "SONEDE (Water)",
                "ELECTRICITY", "STEG (Electricity)",
                "NETFLIX", "Netflix",
                "CITY", "Municipality",
                "GAS", "Gaz Provider",
                "INTERNET", "Internet Service Provider",
                "PHONE", "Telecom Provider"
        );

        return displayNames.getOrDefault(provider.toUpperCase(), provider);
    }

    private String extractMeterNumber(Map<String, Object> providerData, String defaultAccountNumber) {
        String[] meterFields = {"meterNumber", "numeroCompteur", "compteur", "meterId"};

        for (String field : meterFields) {
            if (providerData.containsKey(field)) {
                return providerData.get(field).toString();
            }
        }

        return defaultAccountNumber;
    }

    private String extractBillingPeriod(Map<String, Object> providerData) {
        String[] periodFields = {"billingPeriod", "periodeFacturation", "period", "periode"};

        for (String field : periodFields) {
            if (providerData.containsKey(field)) {
                return providerData.get(field).toString();
            }
        }

        return null;
    }
}
