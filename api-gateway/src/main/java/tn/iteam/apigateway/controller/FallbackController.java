package tn.iteam.apigateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.iteam.common.dto.ErrorResponse;

import java.time.LocalDateTime;

/**
 * Fallback controller for when services are unavailable
 */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @GetMapping("/user-management")
    public ResponseEntity<ErrorResponse> userManagementFallback() {
        ErrorResponse error = new ErrorResponse();
        error.setTimestamp(LocalDateTime.now());
        error.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        error.setError(HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        error.setMessage("User Management Service is temporarily unavailable. Please try again later.");
        error.setPath("/fallback/user-management");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
    }

    @GetMapping("/bill-aggregator")
    public ResponseEntity<ErrorResponse> billAggregatorFallback() {
        ErrorResponse error = new ErrorResponse();
        error.setTimestamp(LocalDateTime.now());
        error.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        error.setError(HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        error.setMessage("Bill Aggregator Service is temporarily unavailable. Please try again later.");
        error.setPath("/fallback/bill-aggregator");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
    }

    @GetMapping("/notification")
    public ResponseEntity<ErrorResponse> notificationFallback() {
        ErrorResponse error = new ErrorResponse();
        error.setTimestamp(LocalDateTime.now());
        error.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        error.setError(HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        error.setMessage("Notification Service is temporarily unavailable. Please try again later.");
        error.setPath("/fallback/notification");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
    }

    @GetMapping("/audit")
    public ResponseEntity<ErrorResponse> auditFallback() {
        ErrorResponse error = new ErrorResponse();
        error.setTimestamp(LocalDateTime.now());
        error.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        error.setError(HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        error.setMessage("Audit Service is temporarily unavailable. Please try again later.");
        error.setPath("/fallback/audit");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
    }
}
