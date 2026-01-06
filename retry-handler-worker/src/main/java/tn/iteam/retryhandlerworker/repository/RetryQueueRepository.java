package tn.iteam.retryhandlerworker.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.iteam.retryhandlerworker.dao.RetryQueueEntry;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface RetryQueueRepository extends JpaRepository<RetryQueueEntry, Long> {

    List<RetryQueueEntry> findByStatusAndNextRetryAtBefore(String status, LocalDateTime time);

    int deleteByStatusInAndUpdatedAtBefore(List<String> statuses, LocalDateTime cutoffDate);
}
