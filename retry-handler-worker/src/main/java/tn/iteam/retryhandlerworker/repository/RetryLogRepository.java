package tn.iteam.retryhandlerworker.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.iteam.retryhandlerworker.dao.RetryLog;

@Repository
public interface RetryLogRepository extends JpaRepository<RetryLog, Long> {
}
