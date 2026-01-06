package tn.iteam.controller;

import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.iteam.dto.PaymentDetailsResponseDTO;
import tn.iteam.dto.PaymentHistoryDTO;
import tn.iteam.dto.PaymentInitiationRequest;
import tn.iteam.dto.PaymentResponseDTO;
import tn.iteam.service.PaymentService;

/**
 * Payment REST Controller
 * Provides synchronous API for payment operations
 */
@RestController
@RequestMapping("/api/payments")
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * Initiate a new payment
     * POST /api/payments
     */
    @PostMapping
    public ResponseEntity<PaymentResponseDTO> initiatePayment(
            @Valid @RequestBody PaymentInitiationRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey) {

        log.info("[PAYMENT-API] POST /api/payments - Client: {}, Bills: {}, Method: {}",
                request.getClientId(), request.getBillIds().size(), request.getPaymentMethod());

        PaymentResponseDTO response = paymentService.initiatePayment(request, idempotencyKey);

        log.info("[PAYMENT-API] Payment initiated successfully - ID: {}", response.getPaymentId());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    /**
     * Get payment by ID
     * GET /api/payments/{paymentId}
     */
    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentDetailsResponseDTO> getPayment(
            @PathVariable Long paymentId) {

        log.info("[PAYMENT-API] GET /api/payments/{}", paymentId);

        PaymentDetailsResponseDTO payment = paymentService.getPaymentById(paymentId);

        return ResponseEntity.ok(payment);
    }

    /**
     * Get payment history for client
     * GET /api/payments?clientId=456&page=0&size=10
     */
    @GetMapping
    public ResponseEntity<PaymentHistoryDTO> getPaymentHistory(
            @RequestParam Long clientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        log.info("[PAYMENT-API] GET /api/payments?clientId={}&page={}&size={}",
                clientId, page, size);

        PaymentHistoryDTO history = paymentService.getPaymentHistory(clientId, page, size);

        log.info("[PAYMENT-API] Retrieved {} payments for client: {}",
                history.getPayments().size(), clientId);

        return ResponseEntity.ok(history);
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Payment Service is running");
    }
}
