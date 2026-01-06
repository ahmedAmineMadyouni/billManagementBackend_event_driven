package tn.iteam.common.dto;


import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StandardizedBillResponse {
    private ClientInfo client;
    private String billType;
    private List<BillInfo> bills;
    private Double totalUnpaid;
    private Double totalPaid;
    private String currency;
    private LocalDateTime timestamp;


    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ClientInfo {
        private String id;
        private String name;
        private String email;
        private Map<String, Object> otherDetails;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BillInfo {
        private String billId;
        private String description;
        private Double amount;
        private String dueDate;
        private String status;
        private String paymentDate;
        private Map<String, Object> additionalInfo;
    }

}
