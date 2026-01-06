package tn.iteam.common.config;


import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.boot.actuate.autoconfigure.metrics.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Custom Metrics Configuration for Bills Management System
 *
 * This class provides configuration for custom business metrics that can be
 * tracked and visualized in Grafana/Prometheus.
 *
 * Usage in your services:
 * 1. Inject MeterRegistry or specific metric beans
 * 2. Record business events (payments, bill syncs, etc.)
 * 3. View metrics in Grafana dashboards
 *
 * @author Bills Management Team
 */
@Configuration
public class MetricsConfig {

    /**
     * Customize MeterRegistry with common tags for all metrics
     * These tags help filter and group metrics in Prometheus/Grafana
     */
    @Bean
    public MeterRegistryCustomizer<MeterRegistry> metricsCommonTags() {
        return registry -> registry.config()
                .commonTags(
                        "platform", "bills-management",
                        "version", getApplicationVersion(),
                        "environment", getEnvironment()
                );
    }

    /**
     * Payment Processing Metrics
     * Track payment success/failure rates and processing time
     */
    @Bean
    public Counter paymentSuccessCounter(MeterRegistry registry) {
        return Counter.builder("payment.processed")
                .tag("status", "SUCCESS")
                .description("Number of successful payments processed")
                .baseUnit("payments")
                .register(registry);
    }

    @Bean
    public Counter paymentFailureCounter(MeterRegistry registry) {
        return Counter.builder("payment.processed")
                .tag("status", "FAILED")
                .description("Number of failed payments")
                .baseUnit("payments")
                .register(registry);
    }

    @Bean
    public Timer paymentProcessingTimer(MeterRegistry registry) {
        return Timer.builder("payment.processing.duration")
                .description("Time taken to process a payment")
                .tag("type", "processing")
                .publishPercentileHistogram()
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
    }

    /**
     * Bill Sync Metrics
     * Track bill synchronization from external providers
     */
    @Bean
    public Counter billSyncSuccessCounter(MeterRegistry registry) {
        return Counter.builder("bill.sync")
                .tag("status", "SUCCESS")
                .description("Number of successful bill syncs")
                .baseUnit("syncs")
                .register(registry);
    }

    @Bean
    public Counter billSyncFailureCounter(MeterRegistry registry) {
        return Counter.builder("bill.sync")
                .tag("status", "FAILED")
                .description("Number of failed bill syncs")
                .baseUnit("syncs")
                .register(registry);
    }

    @Bean
    public Timer billSyncDurationTimer(MeterRegistry registry) {
        return Timer.builder("bill.sync.duration")
                .description("Time taken to sync bills from provider")
                .tag("type", "sync")
                .publishPercentileHistogram()
                .register(registry);
    }

    /**
     * Notification Metrics
     * Track notification delivery success/failure
     */
    @Bean
    public Counter notificationSentCounter(MeterRegistry registry) {
        return Counter.builder("notification.sent")
                .tag("status", "SUCCESS")
                .description("Number of notifications sent successfully")
                .baseUnit("notifications")
                .register(registry);
    }

    @Bean
    public Counter notificationFailureCounter(MeterRegistry registry) {
        return Counter.builder("notification.sent")
                .tag("status", "FAILED")
                .description("Number of failed notifications")
                .baseUnit("notifications")
                .register(registry);
    }

    /**
     * Kafka Event Metrics
     * Track Kafka event production and consumption
     */
    @Bean
    public Counter kafkaEventPublishedCounter(MeterRegistry registry) {
        return Counter.builder("kafka.event.published")
                .description("Number of Kafka events published")
                .baseUnit("events")
                .register(registry);
    }

    @Bean
    public Counter kafkaEventConsumedCounter(MeterRegistry registry) {
        return Counter.builder("kafka.event.consumed")
                .description("Number of Kafka events consumed")
                .baseUnit("events")
                .register(registry);
    }

    @Bean
    public Counter kafkaEventFailureCounter(MeterRegistry registry) {
        return Counter.builder("kafka.event.failed")
                .description("Number of failed Kafka event processing")
                .baseUnit("events")
                .register(registry);
    }

    @Bean
    public Timer kafkaEventProcessingTimer(MeterRegistry registry) {
        return Timer.builder("kafka.event.processing.duration")
                .description("Time taken to process Kafka events")
                .publishPercentileHistogram()
                .register(registry);
    }

    /**
     * Circuit Breaker Metrics
     * Additional circuit breaker metrics beyond Resilience4j defaults
     */
    @Bean
    public Counter circuitBreakerOpenCounter(MeterRegistry registry) {
        return Counter.builder("circuit.breaker.opened")
                .description("Number of times circuit breaker opened")
                .baseUnit("events")
                .register(registry);
    }

    /**
     * User Authentication Metrics
     * Track login attempts and success rates
     */
    @Bean
    public Counter loginSuccessCounter(MeterRegistry registry) {
        return Counter.builder("auth.login")
                .tag("status", "SUCCESS")
                .description("Number of successful logins")
                .baseUnit("attempts")
                .register(registry);
    }

    @Bean
    public Counter loginFailureCounter(MeterRegistry registry) {
        return Counter.builder("auth.login")
                .tag("status", "FAILED")
                .description("Number of failed login attempts")
                .baseUnit("attempts")
                .register(registry);
    }

    /**
     * Cache Metrics
     * Track Redis cache hit/miss rates
     */
    @Bean
    public Counter cacheHitCounter(MeterRegistry registry) {
        return Counter.builder("cache.access")
                .tag("result", "HIT")
                .description("Number of cache hits")
                .baseUnit("accesses")
                .register(registry);
    }

    @Bean
    public Counter cacheMissCounter(MeterRegistry registry) {
        return Counter.builder("cache.access")
                .tag("result", "MISS")
                .description("Number of cache misses")
                .baseUnit("accesses")
                .register(registry);
    }

    /**
     * API Rate Limiting Metrics
     * Track rate limit violations
     */
    @Bean
    public Counter rateLimitExceededCounter(MeterRegistry registry) {
        return Counter.builder("api.rate.limit.exceeded")
                .description("Number of rate limit violations")
                .baseUnit("violations")
                .register(registry);
    }

    // ========================================
    // Helper Methods
    // ========================================

    private String getApplicationVersion() {
        return System.getProperty("app.version",
                System.getenv("APP_VERSION") != null ? System.getenv("APP_VERSION") : "1.0.0");
    }

    private String getEnvironment() {
        return System.getProperty("spring.profiles.active",
                System.getenv("ENVIRONMENT") != null ? System.getenv("ENVIRONMENT") : "local");
    }
}
