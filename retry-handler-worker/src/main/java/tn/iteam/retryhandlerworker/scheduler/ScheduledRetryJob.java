package tn.iteam.retryhandlerworker.scheduler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.retryhandlerworker.dao.RetryQueueEntry;
import tn.iteam.retryhandlerworker.repository.RetryQueueRepository;
import tn.iteam.retryhandlerworker.service.RetryHandlerService;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Scheduled job to process pending retries
 * Runs every minute to check for retries that are due
 */
@Component
@Slf4j
public class ScheduledRetryJob {

    private final RetryQueueRepository retryQueueRepository;
    private final RetryHandlerService retryHandlerService;

    public ScheduledRetryJob(
            RetryQueueRepository retryQueueRepository,
            RetryHandlerService retryHandlerService) {
        this.retryQueueRepository = retryQueueRepository;
        this.retryHandlerService = retryHandlerService;
    }

    /**
     * Process pending retries every minute
     */
    @Scheduled(fixedRate = 60000) // Every 60 seconds
    @Transactional
    public void processPendingRetries() {
        log.debug("[RETRY-SCHEDULER] Checking for pending retries");

        try {
            // Find pending retries that are due
            List<RetryQueueEntry> pendingRetries = retryQueueRepository
                    .findByStatusAndNextRetryAtBefore("PENDING", LocalDateTime.now());

            if (!pendingRetries.isEmpty()) {
                log.info("[RETRY-SCHEDULER] Found {} pending retries to process", pendingRetries.size());

                for (RetryQueueEntry entry : pendingRetries) {
                    try {
                        retryHandlerService.processRetry(entry);
                    } catch (Exception e) {
                        log.error("[RETRY-SCHEDULER] Error processing retry entry: {}", entry.getId(), e);
                    }
                }
            }

        } catch (Exception e) {
            log.error("[RETRY-SCHEDULER] Error in scheduled retry job", e);
        }
    }

    /**
     * Clean up old completed/failed retries every day
     */
    @Scheduled(cron = "0 0 2 * * ?") // Every day at 2 AM
    @Transactional
    public void cleanupOldRetries() {
        log.info("[RETRY-SCHEDULER] Starting cleanup of old retry entries");

        try {
            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);

            // Delete old SUCCESS and FAILED entries
            int deleted = retryQueueRepository.deleteByStatusInAndUpdatedAtBefore(
                    List.of("SUCCESS", "FAILED"),
                    cutoffDate
            );

            log.info("[RETRY-SCHEDULER] Cleaned up {} old retry entries", deleted);

        } catch (Exception e) {
            log.error("[RETRY-SCHEDULER] Error cleaning up old retries", e);
        }
    }
}
