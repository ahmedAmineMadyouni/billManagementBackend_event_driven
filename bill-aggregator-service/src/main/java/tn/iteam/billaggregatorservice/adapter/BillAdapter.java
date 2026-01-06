package tn.iteam.billaggregatorservice.adapter;


import tn.iteam.common.dto.StandardizedBillResponse;

import java.util.concurrent.CompletableFuture;

public interface BillAdapter {

    CompletableFuture<StandardizedBillResponse> fetchBills(String clientId);
    String getBillType();
    boolean isAvailable();
}
