package tn.iteam.billsyncworker.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.iteam.billsyncworker.dao.SynchronizedBill;

import java.util.Optional;

@Repository
public interface SynchronizedBillRepository extends JpaRepository<SynchronizedBill, Long> {

    Optional<SynchronizedBill> findByClientIdAndProviderAndExternalBillId(
            Long clientId,
            String provider,
            String externalBillId
    );
}
