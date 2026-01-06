package tn.iteam.retryhandlerworker.dao;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Retry Log Entity
 * Tracks retry attempts
 */
@Entity
@Table(name = "retry_logs")
@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RetryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "retry_queue_id")
    private Long retryQueueId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(name = "retry_attempt", nullable = false)
    private Integer retryAttempt;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "duration_ms")
    private Long durationMs;

    @CreationTimestamp
    @Column(name = "retry_timestamp", nullable = false)
    private LocalDateTime retryTimestamp;
}
