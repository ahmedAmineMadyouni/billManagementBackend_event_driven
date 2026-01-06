//package tn.iteam.billsyncworker.adapter;
//
//import tn.iteam.billsyncworker.dto.soap.Bill;
//
//import java.time.LocalDateTime;
//
///**
// * Adapter class to convert between SOAP Bill and application BillEntity
// */
//public class SoapBill {
//
//    /**
//     * Convert SOAP Bill to application BillEntity
//     */
//    public static BillEntity toEntity(Bill soapBill) {
//        BillEntity entity = new BillEntity();
//
//        entity.setExternalBillId(soapBill.getBillId());
//        entity.setAccountNumber(soapBill.getAccountNumber());
//        entity.setDescription(soapBill.getDescription());
//        entity.setAmount(soapBill.getAmount());
//        entity.setCurrency(soapBill.getCurrency());
//        entity.setStatus(mapStatus(soapBill.getStatus()));
//
//        // Convert XMLGregorianCalendar to LocalDateTime
//        if (soapBill.getIssueDate() != null) {
//            entity.setIssueDate(LocalDateTime.ofInstant(
//                    soapBill.getIssueDate().toInstant(),
//                    ZoneId.systemDefault()
//            ));
//        }
//
//        if (soapBill.getDueDate() != null) {
//            entity.setDueDate(LocalDateTime.ofInstant(
//                    soapBill.getDueDate().toInstant(),
//                    ZoneId.systemDefault()
//            ));
//        }
//
//        if (soapBill.getPaymentDate() != null) {
//            entity.setPaymentDate(LocalDateTime.ofInstant(
//                    soapBill.getPaymentDate().toInstant(),
//                    ZoneId.systemDefault()
//            ));
//        }
//
//        return entity;
//    }
//
//    /**
//     * Convert application BillEntity to SOAP Bill
//     */
//    public static Bill toSoap(BillEntity entity) {
//        Bill soapBill = new Bill();
//
//        soapBill.setBillId(entity.getExternalBillId());
//        soapBill.setAccountNumber(entity.getAccountNumber());
//        soapBill.setDescription(entity.getDescription());
//        soapBill.setAmount(entity.getAmount());
//        soapBill.setCurrency(entity.getCurrency());
//        soapBill.setStatus(entity.getStatus().name());
//
//        // Convert LocalDateTime to XMLGregorianCalendar
//        // (This requires DatatypeFactory - we'll handle it in the service)
//
//        return soapBill;
//    }
//
//    /**
//     * Map SOAP status string to application Status enum
//     */
//    private static tn.iteam.billsyncworker.entity.Status mapStatus(String soapStatus) {
//        if (soapStatus == null) {
//            return tn.iteam.billsyncworker.entity.Status.PENDING;
//        }
//
//        return switch (soapStatus.toUpperCase()) {
//            case "PAID" -> tn.iteam.billsyncworker.entity.Status.PAID;
//            case "OVERDUE" -> tn.iteam.billsyncworker.entity.Status.OVERDUE;
//            case "CANCELLED" -> tn.iteam.billsyncworker.entity.Status.CANCELLED;
//            default -> tn.iteam.billsyncworker.entity.Status.PENDING;
//        };
//    }
//}
