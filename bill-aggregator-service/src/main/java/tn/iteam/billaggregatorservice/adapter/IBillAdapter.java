package tn.iteam.billaggregatorservice.adapter;

import tn.iteam.common.dto.UnifiedBillDTO;
import tn.iteam.common.model.BillType;

import java.util.List;

/**
 * Common interface for all external bill provider adapters
 * Each adapter is responsible for:
 * - Calling the external provider simulator API
 * - Parsing provider-specific response format
 * - Mapping to UnifiedBillDTO
 * - Handling protocol-specific communication (REST, GraphQL, SOAP)
 */
public interface IBillAdapter {

    /**
     * Fetch bills from external provider simulator
     * @param clientIdentifier Provider-specific client identifier (CIN, contract number, etc.)
     * @return List of unified bills
     */
    List<UnifiedBillDTO> fetchBills(String clientIdentifier);

    /**
     * Get the bill type this adapter handles
     */
    BillType getBillType();

    /**
     * Get provider name (e.g., "SONEDE", "STEG", "Netflix")
     */
    String getProviderName();

    /**
     * Check if adapter is enabled and available
     */
    boolean isAvailable();

    /**
     * Validate client identifier format for this provider
     * @param identifier Client identifier
     * @return true if valid
     */
    default boolean validateClientIdentifier(String identifier) {
        return identifier != null && !identifier.trim().isEmpty();
    }
}
