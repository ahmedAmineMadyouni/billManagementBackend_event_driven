package tn.iteam.billaggregatorservice.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BillRepository extends JpaRepository<Bill, Long> {
    List<Bill> findALLByClientId(Long clientId);

    List<Bill> findAllByClientIdAndType(Long clientId, BillType type);

    /**
     * Find all bills by client ID
     */
    @Query("SELECT b FROM Bill b WHERE b.clientId = :clientId")
    List<Bill> findByClientIdUtilisateur(@Param("clientId") Long clientId);

    /**
     * Find bills by client ID and type
     */
    @Query("SELECT b FROM Bill b WHERE b.clientId = :clientId AND b.type = :type")
    List<Bill> findByClientIdUtilisateurAndType(
            @Param("clientId") Long clientId,
            @Param("type") BillType type);

    /**
     * Find bills by client ID and status
     */
    @Query("SELECT b FROM Bill b WHERE b.clientId = :clientId AND b.status = :status")
    List<Bill> findByClientIdUtilisateurAndStatus(
            @Param("clientId") Long clientId,
            @Param("status") BillStatus status);

    /**
     * Find overdue bills
     */
    @Query("SELECT b FROM Bill b WHERE b.dueDate < :currentDate AND b.status = 'PENDING'")
    List<Bill> findOverdueBills(@Param("currentDate") LocalDate currentDate);

    /**
     * Find bills by reference number
     */
    List<Bill> findByRefBill(Long refBill);

    /**
     * Find bills by provider
     */
    List<Bill> findByProvider(String provider);

    Optional<Bill> findByRefBillAndProvider(Long refBill, String provider);

    /**
     * Count bills by client ID
     */
    @Query("SELECT COUNT(b) FROM Bill b WHERE b.clientId = :clientId")
    Long countByClientId(@Param("clientId") Long clientId);

    /**
     * Sum total amount for client
     */
    @Query("SELECT SUM(b.montant) FROM Bill b WHERE b.clientId = :clientId")
    Double sumAmountByClientId(@Param("clientId") Long clientId);
}
