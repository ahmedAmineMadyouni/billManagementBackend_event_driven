package tn.iteam.billaggregatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.billaggregatorservice.dao.ClientProviderMapping;
import tn.iteam.billaggregatorservice.repositories.ClientProviderMappingRepository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
public class ClientProviderService {

    private final ClientProviderMappingRepository mappingRepository;
    private final ObjectMapper objectMapper;

    public ClientProviderService(
            ClientProviderMappingRepository mappingRepository,
            ObjectMapper objectMapper) {
        this.mappingRepository = mappingRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Get all client identifiers for a client
     */
    public Map<String, String> getClientIdentifiers(Long clientId) {
        List<ClientProviderMapping> mappings = mappingRepository.findActiveMappingsByClientId(clientId);

        Map<String, String> identifiers = new HashMap<>();
        for (ClientProviderMapping mapping : mappings) {
            identifiers.put(mapping.getProvider(), mapping.getAccountIdentifier());
        }

        return identifiers;
    }

    /**
     * Get client identifier for specific provider
     */
    public Optional<String> getClientIdentifier(Long clientId, String provider) {
        return mappingRepository.findByClientIdAndProvider(clientId, provider)
                .map(ClientProviderMapping::getAccountIdentifier);
    }

    /**
     * Add or update client-provider mapping
     */
    public ClientProviderMapping saveMapping(Long clientId, String provider,
                                             String accountIdentifier, String identifierType) {

        Optional<ClientProviderMapping> existing = mappingRepository
                .findByClientIdAndProvider(clientId, provider);

        ClientProviderMapping mapping;
        if (existing.isPresent()) {
            mapping = existing.get();
            mapping.setAccountIdentifier(accountIdentifier);
            mapping.setIdentifierType(identifierType);
            mapping.setActive(true);
            log.info("Updated mapping for client: {}, provider: {}", clientId, provider);
        } else {
            mapping = ClientProviderMapping.builder()
                    .clientId(clientId)
                    .provider(provider)
                    .accountIdentifier(accountIdentifier)
                    .identifierType(identifierType)
                    .active(true)
                    .build();
            log.info("Created mapping for client: {}, provider: {}", clientId, provider);
        }

        return mappingRepository.save(mapping);
    }

    /**
     * Deactivate a mapping
     */
    public void deactivateMapping(Long clientId, String provider) {
        mappingRepository.findByClientIdAndProvider(clientId, provider)
                .ifPresent(mapping -> {
                    mapping.setActive(false);
                    mappingRepository.save(mapping);
                    log.info("Deactivated mapping for client: {}, provider: {}", clientId, provider);
                });
    }

    /**
     * Update last sync time
     */
    public void updateLastSync(Long clientId, String provider) {
        mappingRepository.findByClientIdAndProvider(clientId, provider)
                .ifPresent(mapping -> {
                    mapping.setLastSyncAt(LocalDateTime.now());
                    mappingRepository.save(mapping);
                    log.debug("Updated last sync for client: {}, provider: {}", clientId, provider);
                });
    }

    /**
     * Get all active providers for a client
     */
    public List<String> getActiveProvidersForClient(Long clientId) {
        return mappingRepository.findActiveMappingsByClientId(clientId).stream()
                .map(ClientProviderMapping::getProvider)
                .collect(Collectors.toList());
    }

    /**
     * Get mappings with metadata
     */
    public List<ClientProviderMapping> getClientMappings(Long clientId) {
        return mappingRepository.findByClientId(clientId);
    }
}
