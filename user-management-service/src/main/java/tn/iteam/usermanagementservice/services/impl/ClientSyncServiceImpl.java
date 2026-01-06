package tn.iteam.usermanagementservice.services.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import tn.iteam.usermanagementservice.dao.Client;
import tn.iteam.usermanagementservice.services.ClientSyncService;

import java.util.HashMap;
import java.util.Map;

/**
 * Service to sync clients with External Provider Simulator
 * When a client is created in user-management-service,
 * they must be synced to the simulator to enable bill generation
 */
@Service
@Slf4j
public class ClientSyncServiceImpl implements ClientSyncService {

    @Value("${external.simulator.url:http://localhost:9000}")
    private String simulatorUrl;

    @Value("${external.simulator.api-key:simulator-api-key-123}")
    private String apiKey;

    @Value("${external.simulator.enabled:true}")
    private boolean simulatorEnabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public ClientSyncServiceImpl(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }


    /**
     * Sync client to Provider Simulator
     * This creates a client record in the simulator's database
     * which enables bill generation for this client
     */
    @Override
    public void syncClientToSimulator(Client client) {
        if (!simulatorEnabled) {
            log.info("[CLIENT-SYNC] Simulator sync disabled - skipping sync for client: {}",
                    client.getIdUtilisateur());
            return;
        }

        try {
            log.info("[CLIENT-SYNC] Syncing client {} to Provider Simulator",
                    client.getIdUtilisateur());

            // Build sync request
            Map<String, Object> syncRequest = buildSyncRequest(client);

            // Call simulator sync endpoint
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(syncRequest, headers);

            String syncUrl = simulatorUrl + "/api/sync/client";

            ResponseEntity<Map> response = restTemplate.exchange(
                    syncUrl,
                    HttpMethod.POST,
                    request,
                    Map.class
            );

            if (response.getStatusCode().is2xxSuccessful()) {
                log.info("[CLIENT-SYNC] Successfully synced client {} to simulator",
                        client.getIdUtilisateur());

                Map<String, Object> responseBody = response.getBody();
                if (responseBody != null) {
                    log.debug("[CLIENT-SYNC] Simulator response: {}", responseBody);

                    // Log bill generation info
                    Object billsGenerated = responseBody.get("billsGenerated");
                    if (billsGenerated != null) {
                        log.info("[CLIENT-SYNC] Simulator generated {} bills for client {}",
                                billsGenerated, client.getIdUtilisateur());
                    }
                }
            } else {
                log.warn("[CLIENT-SYNC] Simulator returned status: {} for client: {}",
                        response.getStatusCode(), client.getIdUtilisateur());
            }

        } catch (Exception e) {
            // Don't fail client creation if simulator sync fails
            log.error("[CLIENT-SYNC] Failed to sync client {} to simulator: {}",
                    client.getIdUtilisateur(), e.getMessage());
            log.debug("[CLIENT-SYNC] Sync error details", e);
        }
    }

    /**
     * Update client in simulator
     */
    @Override
    public void updateClientInSimulator(Client client) {
        if (!simulatorEnabled) {
            log.info("[CLIENT-SYNC-UPDATE] Simulator sync update disabled - skipping update for client: {}",
                    client.getIdUtilisateur());
            return;
        }

        try {
            log.info("[CLIENT-SYNC] Updating client {} in Provider Simulator",
                    client.getIdUtilisateur());

            Map<String, Object> syncRequest = buildSyncRequest(client);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(syncRequest, headers);

            String syncUrl = simulatorUrl + "/api/sync/client";

            // Simulator's sync endpoint is idempotent (creates or updates)
            restTemplate.exchange(
                    syncUrl,
                    HttpMethod.POST,
                    request,
                    Map.class
            );

            log.info("[CLIENT-SYNC] Successfully updated client {} in simulator",
                    client.getIdUtilisateur());

        } catch (Exception e) {
            log.error("[CLIENT-SYNC] Failed to update client {} in simulator: {}",
                    client.getIdUtilisateur(), e.getMessage());
        }
    }

    /**
     * Check if simulator is available
     */
    @Override
    public boolean isSimulatorAvailable() {
        if (!simulatorEnabled) {
            return false;
        }

        try {
            String healthUrl = simulatorUrl + "/api/sync/health";
            ResponseEntity<String> response = restTemplate.getForEntity(healthUrl, String.class);
            return response.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            log.warn("[CLIENT-SYNC] Simulator health check failed: {}", e.getMessage());
            return false;
        }
    }


    /**
     * Build sync request matching simulator's ClientSyncRequest format
     */
    private Map<String, Object> buildSyncRequest(Client client) {
        Map<String, Object> request = new HashMap<>();

        // Primary identifier - matches simulator's Client.externalId
        request.put("externalId", client.getIdUtilisateur());

        // Client details
        request.put("name", buildFullName(client));
        request.put("email", client.getEmail());
        request.put("phone", client.getPhone());

        // Provider-specific identifiers
        Map<String, String> identifiers = new HashMap<>();

        // CIN for SONEDE (Water) - 8 digits
        if (client.getCin() != null && client.getCin().matches("\\d{8}")) {
            identifiers.put("WATER", client.getCin());
        }

        // Generate contract number for STEG (Electricity) - 9 digits
        // In real system, this would come from client registration
        String electricityContract = generateElectricityContract(client.getIdUtilisateur());
        identifiers.put("ELECTRICITY", electricityContract);

        // Email for Netflix
        if (client.getEmail() != null) {
            identifiers.put("NETFLIX", client.getEmail());
        }

        // Phone for Orange (if available)
        if (client.getPhone() != null && client.getPhone().matches("\\d{8,}")) {
            identifiers.put("ORANGE", client.getPhone());
        }

        request.put("providerIdentifiers", identifiers);

        // Additional metadata
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("registrationDate", client.getCreatedAt() != null ?
                client.getCreatedAt().toString() : null);
        metadata.put("accountStatus", "ACTIVE");
        metadata.put("source", "user-management-service");

        request.put("metadata", metadata);

        log.debug("[CLIENT-SYNC] Built sync request for client {}: {} providers",
                client.getIdUtilisateur(), identifiers.size());

        return request;
    }

    /**
     * Build full name from client data
     */
    private String buildFullName(Client client) {
        StringBuilder name = new StringBuilder();

        if (client.getNom() != null) {
            name.append(client.getNom());
        }

        if (client.getPrenom() != null) {
            if (name.length() > 0) {
                name.append(" ");
            }
            name.append(client.getPrenom());
        }

        return name.length() > 0 ? name.toString() : client.getUsername();
    }

    /**
     * Generate electricity contract number (9 digits)
     * Format: 5 + clientId (padded to 9 digits)
     */
    private String generateElectricityContract(Long clientId) {
        return String.format("5%08d", clientId % 100000000L);
    }
}
