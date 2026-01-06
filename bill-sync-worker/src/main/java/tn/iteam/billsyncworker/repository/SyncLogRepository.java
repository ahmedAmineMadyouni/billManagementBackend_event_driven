package tn.iteam.billsyncworker.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.iteam.billsyncworker.dao.SyncLog;

@Repository
public interface SyncLogRepository extends JpaRepository<SyncLog, Long> {
}
