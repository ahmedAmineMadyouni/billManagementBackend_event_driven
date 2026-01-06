package tn.iteam.billsyncworker.adapter;

import tn.iteam.common.dto.UnifiedBillDTO;
import tn.iteam.common.model.BillType;

import java.util.List;

/**
 * Common interface for all external bill provider adapters
 */
public interface IBillAdapter {

    /**
     * Fetch bills from external provider
     * @param clientIdentifier Provider-specific client identifier
     * @return List of unified bills
     */
    List<UnifiedBillDTO> fetchBills(String clientIdentifier);

    BillType getBillType();

    /**
     * Get provider name
     */
    String getProviderName();

    /**
     * Check if adapter is available
     */
    boolean isAvailable();

    /**
     * Validate client identifier
     */
    default boolean validateClientIdentifier(String identifier) {
        return identifier != null && !identifier.trim().isEmpty();
    }
}
