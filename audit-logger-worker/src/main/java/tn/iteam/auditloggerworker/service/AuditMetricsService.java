package tn.iteam.auditloggerworker.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import net.logstash.logback.marker.Markers;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;


/**
 * Metrics Service for ELK Integration
 * Tracks application metrics and logs them in structured format
 */
@Service
@Slf4j
public class AuditMetricsService {

    private final Counter auditEventsProcessed;
    private final Counter auditEventsFailed;
    private final Timer auditProcessingTime;
    private final MeterRegistry meterRegistry;

    public AuditMetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        // Initialize metrics
        this.auditEventsProcessed = Counter.builder("audit.events.processed")
                .description("Total number of audit events processed")
                .tag("service", "audit-logger")
                .register(meterRegistry);

        this.auditEventsFailed = Counter.builder("audit.events.failed")
                .description("Total number of failed audit events")
                .tag("service", "audit-logger")
                .register(meterRegistry);

        this.auditProcessingTime = Timer.builder("audit.processing.time")
                .description("Time taken to process audit events")
                .tag("service", "audit-logger")
                .register(meterRegistry);
    }

    /**
     * Record successful audit event processing
     */
    public void recordSuccess(String action, String username, long processingTimeMs) {
        auditEventsProcessed.increment();
        auditProcessingTime.record(processingTimeMs, TimeUnit.MILLISECONDS);

        // Log structured metrics for ELK
        Map<String, Object> metrics = new HashMap<>();
        metrics.put("metric_type", "audit_success");
        metrics.put("action", action);
        metrics.put("username", username);
        metrics.put("processing_time_ms", processingTimeMs);
        metrics.put("timestamp", System.currentTimeMillis());

        log.info(Markers.appendEntries(metrics), "Audit event processed successfully");
    }

    /**
     * Record failed audit event processing
     */
    public void recordFailure(String action, String username, String errorMessage) {
        auditEventsFailed.increment();

        // Log structured error for ELK
        Map<String, Object> errorMetrics = new HashMap<>();
        errorMetrics.put("metric_type", "audit_failure");
        errorMetrics.put("action", action);
        errorMetrics.put("username", username);
        errorMetrics.put("error_message", errorMessage);
        errorMetrics.put("timestamp", System.currentTimeMillis());

        log.error(Markers.appendEntries(errorMetrics), "Failed to process audit event");
    }

    /**
     * Record batch processing metrics
     */
    public void recordBatchProcessing(int batchSize, long totalProcessingTimeMs) {
        Map<String, Object> batchMetrics = new HashMap<>();
        batchMetrics.put("metric_type", "batch_processing");
        batchMetrics.put("batch_size", batchSize);
        batchMetrics.put("total_processing_time_ms", totalProcessingTimeMs);
        batchMetrics.put("avg_processing_time_ms", totalProcessingTimeMs / batchSize);
        batchMetrics.put("timestamp", System.currentTimeMillis());

        log.info(Markers.appendEntries(batchMetrics), "Batch audit events processed");
    }

    /**
     * Record Kafka consumer lag
     */
    public void recordConsumerLag(String topic, int partition, long lag) {
        Map<String, Object> lagMetrics = new HashMap<>();
        lagMetrics.put("metric_type", "kafka_consumer_lag");
        lagMetrics.put("topic", topic);
        lagMetrics.put("partition", partition);
        lagMetrics.put("lag", lag);
        lagMetrics.put("timestamp", System.currentTimeMillis());

        log.info(Markers.appendEntries(lagMetrics), "Kafka consumer lag recorded");

        // Also record as gauge
        meterRegistry.gauge("kafka.consumer.lag", lag);
    }

    /**
     * Record database operation metrics
     */
    public void recordDatabaseOperation(String operation, long durationMs, boolean success) {
        Map<String, Object> dbMetrics = new HashMap<>();
        dbMetrics.put("metric_type", "database_operation");
        dbMetrics.put("operation", operation);
        dbMetrics.put("duration_ms", durationMs);
        dbMetrics.put("success", success);
        dbMetrics.put("timestamp", System.currentTimeMillis());

        log.info(Markers.appendEntries(dbMetrics), "Database operation executed");

        // Record timer
        Timer.builder("database.operation.time")
                .tag("operation", operation)
                .tag("success", String.valueOf(success))
                .register(meterRegistry)
                .record(Duration.ofMillis(durationMs));
    }

    /**
     * Get current metrics summary
     */
    public Map<String, Object> getMetricsSummary() {
        Map<String, Object> summary = new HashMap<>();
        summary.put("total_processed", auditEventsProcessed.count());
        summary.put("total_failed", auditEventsFailed.count());
        summary.put("avg_processing_time_ms", auditProcessingTime.mean(TimeUnit.MILLISECONDS));
        summary.put("max_processing_time_ms", auditProcessingTime.max(TimeUnit.MILLISECONDS));

        return summary;
    }
}
