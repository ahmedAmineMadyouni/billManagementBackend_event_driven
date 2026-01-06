package tn.iteam.billaggregatorservice.service;

import tn.iteam.common.dto.BillDTO;
import tn.iteam.common.dto.BillSummaryDTO;
import tn.iteam.common.model.BillType;

import java.util.List;

public interface BillAggregatorService {
    /**
     * Get all bills for a client (with Redis caching)
     */
    List<BillDTO> getBillsByClientId(Long clientId);

    /**
     * Get bills summary for a client
     */
    BillSummaryDTO getBillsSummary(Long clientId);

    /**
     * Get bills by client ID and type
     */
    List<BillDTO> getBillsByClientIdAndType(Long clientId, BillType billType);

    /**
     * Fetch and aggregate bills from external APIs
     */
    List<BillDTO> fetchAndAggregateBills(Long clientId);

    List<BillDTO> fetchBillsFromProvider(Long clientId, String provider, String accountNumber);

    /**
     * Refresh cache for a client
     */
    void refreshCache(Long clientId);

    /**
     * Get bill by ID
     */
    BillDTO getBillById(Long billId);

    /**
     * Update bill status
     */
    BillDTO updateBillStatus(Long billId, String status);

    /**
     * Delete bill
     */
    void deleteBill(Long billId);
}
