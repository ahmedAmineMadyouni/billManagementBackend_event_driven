package tn.iteam.billaggregatorservice.adapter;

import tn.iteam.common.dto.BillDTO;

import java.util.List;

public interface ExternalBillAdapter {
    /**
     * Fetch bills from external API
     */
    List<BillDTO> fetchBills(Long clientId);

    /**
     * Get provider name
     */
    String getProviderName();

    /**
     * Check if adapter is available
     */
    boolean isAvailable();
}
