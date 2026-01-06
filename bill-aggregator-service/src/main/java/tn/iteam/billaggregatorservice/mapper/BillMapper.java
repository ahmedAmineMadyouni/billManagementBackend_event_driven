package tn.iteam.billaggregatorservice.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.common.dto.BillDTO;
import tn.iteam.common.dto.UnifiedBillDTO;

import java.util.HashMap;
import java.util.Map;

/**
 * Mapper for converting between Bill entity and BillDTO
 */
/**
 * Enhanced mapper with UnifiedBillDTO support
 */
@Component
@Slf4j
public class BillMapper {

    private final ObjectMapper objectMapper;

    public BillMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Convert UnifiedBillDTO to BillDTO
     */
    public BillDTO unifiedToDTO(UnifiedBillDTO unified, Long clientId) {
        if (unified == null) {
            return null;
        }

        BillDTO dto = new BillDTO();
        dto.setRefBill(generateRefBill(unified));
        dto.setDescription(unified.getDescription());
        dto.setMontant(unified.getAmount());
        dto.setType(unified.getBillType());
        dto.setStatus(unified.getStatus());
        dto.setProvider(unified.getProviderName());
        dto.setCurrency(unified.getCurrency());
        dto.setDueDate(unified.getDueDate());
        dto.setIssueDate(unified.getIssueDate());
        dto.setClientId(clientId);
        dto.setClientName(unified.getClientName());

        // Store provider-specific data as JSON
        dto.setStandardizedData(serializeToJson(unified.getProviderSpecificData()));

        // Store consumption details if available
        if (unified.getConsumptionDetails() != null) {
            Map<String, Object> consumptionMap = new HashMap<>();
            consumptionMap.put("currentReading", unified.getConsumptionDetails().getCurrentReading());
            consumptionMap.put("previousReading", unified.getConsumptionDetails().getPreviousReading());
            consumptionMap.put("consumption", unified.getConsumptionDetails().getConsumption());
            consumptionMap.put("unit", unified.getConsumptionDetails().getUnit());
            consumptionMap.put("meterNumber", unified.getConsumptionDetails().getMeterNumber());
            consumptionMap.put("billingPeriod", unified.getConsumptionDetails().getBillingPeriod());
            dto.setRawResponse(serializeToJson(consumptionMap));
        }

        return dto;
    }

    /**
     * Convert Bill entity to BillDTO
     */
    public BillDTO toDTO(Bill bill) {
        if (bill == null) {
            return null;
        }

        BillDTO dto = new BillDTO();
        dto.setIdBill(bill.getIdBill());
        dto.setRefBill(bill.getRefBill());
        dto.setDescription(bill.getDescription());
        dto.setMontant(bill.getMontant());
        dto.setType(bill.getType());
        dto.setStatus(bill.getStatus());
        dto.setProvider(bill.getProvider());
        dto.setCurrency(bill.getCurrency());
        dto.setDueDate(bill.getDueDate());
        dto.setIssueDate(bill.getIssueDate());
        dto.setRawResponse(bill.getRawResponse());
        dto.setStandardizedData(bill.getStandardizedData());
        dto.setCreatedAt(bill.getCreatedAt());
        dto.setUpdatedAt(bill.getUpdatedAt());

        // Set client info
//        if (bill.getClient() != null) {
//            dto.setClientId(bill.getClient().getIdUtilisateur());
//            dto.setClientName(bill.getClient().getNom() + " " + bill.getClient().getPrenom());
//        }
        if (bill.getClientId() != null) {
            dto.setClientId(bill.getClientId());
        }

        return dto;
    }

    /**
     * Convert BillDTO to Bill entity
     */
    public Bill toEntity(BillDTO dto) {
        if (dto == null) {
            return null;
        }

        Bill bill = new Bill();
        bill.setIdBill(dto.getIdBill());
        bill.setRefBill(dto.getRefBill());
        bill.setDescription(dto.getDescription());
        bill.setMontant(dto.getMontant());
        bill.setType(dto.getType());
        bill.setStatus(dto.getStatus());
        bill.setProvider(dto.getProvider());
        bill.setCurrency(dto.getCurrency());
        bill.setDueDate(dto.getDueDate());
        bill.setIssueDate(dto.getIssueDate());
        bill.setRawResponse(dto.getRawResponse());
        bill.setStandardizedData(dto.getStandardizedData());
        bill.setClientId(dto.getClientId());

        return bill;
    }

    /**
     * Generate reference bill number from unified bill
     */
    private Long generateRefBill(UnifiedBillDTO unified) {
        // Use provider bill ID hash or generate unique ID
        if (unified.getProviderBillId() != null) {
            return (long) Math.abs(unified.getProviderBillId().hashCode());
        }
        return System.currentTimeMillis();
    }

    /**
     * Serialize object to JSON string
     */
    private String serializeToJson(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.error("Error serializing to JSON", e);
            return null;
        }
    }

    /**
     * Update existing Bill entity from BillDTO
     */
    public void updateEntityFromDTO(BillDTO dto, Bill bill) {
        if (dto == null || bill == null) {
            return;
        }

        if (dto.getDescription() != null) {
            bill.setDescription(dto.getDescription());
        }
        if (dto.getMontant() != null) {
            bill.setMontant(dto.getMontant());
        }
        if (dto.getStatus() != null) {
            bill.setStatus(dto.getStatus());
        }
        if (dto.getDueDate() != null) {
            bill.setDueDate(dto.getDueDate());
        }
    }
}
