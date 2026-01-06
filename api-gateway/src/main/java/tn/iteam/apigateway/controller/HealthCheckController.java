package tn.iteam.apigateway.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/gateway")
public class HealthCheckController {

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health(){
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", LocalDate.now());
        health.put("service", "api-gateway");
        return ResponseEntity.ok(health);
    }

    @GetMapping("/info")
    public ResponseEntity<Map<String, String>> info(){
        Map<String, String> info = new HashMap<>();
        info.put("name", "Bill Management API Gateway");
        info.put("version", "1.0.0");
        info.put("description", "Central API Gateway for Bills Management Microservices");
        return ResponseEntity.ok(info);
    }
}
