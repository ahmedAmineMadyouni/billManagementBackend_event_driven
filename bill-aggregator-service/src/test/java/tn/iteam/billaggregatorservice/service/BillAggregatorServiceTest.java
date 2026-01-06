package tn.iteam.billaggregatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.kafka.core.KafkaTemplate;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.common.dto.BillDTO;
import tn.iteam.billaggregatorservice.mapper.BillMapper;
import tn.iteam.billaggregatorservice.repositories.BillRepository;
import tn.iteam.billaggregatorservice.service.impl.BillAggregatorServiceImpl;
import tn.iteam.common.dto.ClientInfo;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for BillAggregatorService
 * Focus on cache hit/miss scenarios
 */

@ExtendWith(MockitoExtension.class)
public class BillAggregatorServiceTest {
    @Mock
    private BillRepository billRepository;

    @Mock
    private BillMapper billMapper;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    @Mock
    private SyncCoordinatorService syncCoordinatorService;

    @Mock
    private AdapterAggregatorService adapterAggregatorService;

    @Mock
    private ClientProviderService clientProviderService;

    @InjectMocks
    private BillAggregatorServiceImpl billAggregatorService;

    @Mock
    private ObjectMapper objectMapper;

    private Long clientId;
    private List<Bill> mockBills;
    private List<BillDTO> mockBillDTOs;

    @BeforeEach
    void setUp() {
        clientId = 1L;

        // Setup mock bills
        mockBills = createMockBills();
        mockBillDTOs = createMockBillDTOs();

        // Setup Redis ValueOperations
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // Setup SyncCoordinatorService mock
        when(syncCoordinatorService.getSyncStatus(anyLong(), anyString()))
                .thenReturn(Map.of("status", "COMPLETED"));

        // Setup AdapterAggregatorService mock
        when(adapterAggregatorService.getAvailableProviders())
                .thenReturn(Arrays.asList("WATER", "ELECTRICITY", "NETFLIX"));
    }
    /**
     * Test: Cache MISS - Should fetch from database and cache the result
     */
    @Test
    void testGetBillsByClientId_CacheMiss() {
        // Arrange
        String cacheKey = "bills:client:" + clientId;

        // Simulate cache miss
        when(valueOperations.get(cacheKey)).thenReturn(null);

        // Mock database response
        when(billRepository.findByClientIdUtilisateur(clientId)).thenReturn(mockBills);

        // Mock mapper
        for (int i = 0; i < mockBills.size(); i++) {
            when(billMapper.toDTO(mockBills.get(i))).thenReturn(mockBillDTOs.get(i));
        }

        // Act
        List<BillDTO> result = billAggregatorService.getBillsByClientId(clientId);

        // Assert
        assertNotNull(result);
        assertEquals(mockBillDTOs.size(), result.size());

        // Verify cache was checked
        verify(valueOperations, times(1)).get(cacheKey);

        // Verify database was queried
        verify(billRepository, times(1)).findByClientIdUtilisateur(clientId);

        // Verify result was cached
        verify(valueOperations, times(1)).set(eq(cacheKey), any(), anyLong(), any());

        System.out.println("✓ Cache MISS test passed - Data fetched from DB and cached");
    }

    /**
     * Test: Cache HIT - Should return cached data without database query
     */
    @Test
    void testGetBillsByClientId_CacheHit() {
        // Arrange
        String cacheKey = "bills:client:" + clientId;

        // Simulate cache hit
        when(valueOperations.get(cacheKey)).thenReturn(mockBillDTOs);
        when(objectMapper.convertValue(any(), any(com.fasterxml.jackson.core.type.TypeReference.class)))
                .thenReturn(mockBillDTOs);

        // Act
        List<BillDTO> result = billAggregatorService.getBillsByClientId(clientId);

        // Assert
        assertNotNull(result);
        assertEquals(mockBillDTOs.size(), result.size());

        // Verify cache was checked
        verify(valueOperations, times(1)).get(cacheKey);

        // Verify database was NOT queried (cache hit)
        verify(billRepository, never()).findByClientIdUtilisateur(clientId);

        // Verify nothing was re-cached
        verify(valueOperations, never()).set(any(), any(), anyLong(), any());

        System.out.println("✓ Cache HIT test passed - Data returned from cache without DB query");
    }

    /**
     * Test: Cache refresh - Should invalidate cache and fetch fresh data
     */
    @Test
    void testRefreshCache() {
        // Arrange
        String cacheKey = "bills:client:" + clientId;

        when(billRepository.findByClientIdUtilisateur(clientId)).thenReturn(mockBills);
        for (int i = 0; i < mockBills.size(); i++) {
            when(billMapper.toDTO(mockBills.get(i))).thenReturn(mockBillDTOs.get(i));
        }

        // Act
        billAggregatorService.refreshCache(clientId);

        // Assert
        // Verify cache was deleted
        verify(redisTemplate, times(1)).delete(cacheKey);

        // Verify fresh data was fetched from DB
        verify(billRepository, times(1)).findByClientIdUtilisateur(clientId);

        // Verify fresh data was cached
        verify(valueOperations, times(1)).set(eq(cacheKey), any(), anyLong(), any());

        System.out.println("✓ Cache REFRESH test passed - Cache invalidated and refreshed");
    }

    /**
     * Test: Fetch and aggregate from all providers
     */
    @Test
    void testFetchAndAggregateBills_AllProviders() {
        // Arrange
        // Mock the client identifiers from database
        Map<String, String> mockIdentifiers = Map.of(
                "WATER", "12345678",
                "ELECTRICITY", "987654321"
        );
        when(clientProviderService.getClientIdentifiers(clientId))
                .thenReturn(mockIdentifiers);
        // Mock the method that gets identifiers (you'll need to add this to your service)
        // For now, we'll assume it's implemented

        // Act
        List<BillDTO> result = billAggregatorService.fetchAndAggregateBills(clientId);

        // Assert
        assertNotNull(result);

        // Verify client identifiers were fetched from database
        verify(clientProviderService, times(1)).getClientIdentifiers(clientId);

        // Verify sync was triggered
        verify(adapterAggregatorService, times(1))
                .triggerSyncForAllProviders(eq(clientId), any());

        System.out.println("✓ Fetch and aggregate all providers test passed");
    }

    /**
     * Test: Fetch from specific provider
     */
    @Test
    void testFetchBillsFromProvider_SpecificProvider() {
        // Arrange
        String provider = "WATER";
        String accountNumber = "12345678";

        // Mock database response for existing mapping
        when(clientProviderService.getClientIdentifier(clientId, provider))
                .thenReturn(Optional.of(accountNumber));

        // Act
        List<BillDTO> result = billAggregatorService.fetchBillsFromProvider(
                clientId, provider, null); // null to test database lookup

        // Assert
        assertNotNull(result);

        // Verify identifier was fetched from database
        verify(clientProviderService, times(1)).getClientIdentifier(clientId, provider);

        // Verify sync was triggered for specific provider
        verify(adapterAggregatorService, times(1))
                .triggerSyncForProvider(clientId, provider, accountNumber);

        System.out.println("✓ Fetch from specific provider test passed");
    }

    @Test
    void testFetchBillsFromProvider_NewAccountNumber() {
        // Arrange
        String provider = "WATER";
        String accountNumber = "87654321"; // New account number

        // Act
        List<BillDTO> result = billAggregatorService.fetchBillsFromProvider(
                clientId, provider, accountNumber);

        // Assert
        assertNotNull(result);

        // Verify new mapping was saved
        verify(clientProviderService, times(1))
                .saveMapping(eq(clientId), eq(provider), eq(accountNumber), anyString());

        // Verify sync was triggered
        verify(adapterAggregatorService, times(1))
                .triggerSyncForProvider(clientId, provider, accountNumber);

        System.out.println("✓ Fetch with new account number test passed");
    }

    @Test
    void testFetchBillsFromProvider_NoIdentifierFound() {
        // Arrange
        String provider = "WATER";

        // Mock no identifier found in database
        when(clientProviderService.getClientIdentifier(clientId, provider))
                .thenReturn(Optional.empty());

        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> billAggregatorService.fetchBillsFromProvider(clientId, provider, null)
        );

        assertTrue(exception.getMessage().contains("No account identifier found"));

        System.out.println("✓ No identifier found exception test passed");
    }

    /**
     * Test: Empty cache and no bills in DB
     */
    @Test
    void testGetBillsByClientId_EmptyCacheAndDB() {
        // Arrange
        String cacheKey = "bills:client:" + clientId;

        when(valueOperations.get(cacheKey)).thenReturn(null);
        when(billRepository.findByClientIdUtilisateur(clientId)).thenReturn(new ArrayList<>());

        // Act
        List<BillDTO> result = billAggregatorService.getBillsByClientId(clientId);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        // Verify cache was checked
        verify(valueOperations, times(1)).get(cacheKey);

        // Verify database was queried
        verify(billRepository, times(1)).findByClientIdUtilisateur(clientId);

        // Verify nothing was cached (empty list)
        verify(valueOperations, never()).set(any(), any(), anyLong(), any());

        System.out.println("✓ Empty cache and DB test passed - Empty list returned");
    }

    // Helper methods

    private List<Bill> createMockBills() {
        List<Bill> bills = new ArrayList<>();

        ClientInfo client = new ClientInfo();
        client.setId(clientId);
        client.setNom("Doe");
        client.setPrenom("John");

        Bill bill1 = new Bill();
        bill1.setIdBill(1L);
        bill1.setRefBill(1001L);
        bill1.setDescription("Water Bill");
        bill1.setMontant(100.0);
        bill1.setType(BillType.WATER);
        bill1.setStatus(BillStatus.PENDING);
        bill1.setProvider("SONEDE");
        bill1.setClientInfo(client);
        bill1.setClientId(client.getId());

        Bill bill2 = new Bill();
        bill2.setIdBill(2L);
        bill2.setRefBill(1002L);
        bill2.setDescription("Electricity Bill");
        bill2.setMontant(200.0);
        bill2.setType(BillType.ELECTRICITY);
        bill2.setStatus(BillStatus.PENDING);
        bill2.setProvider("STEG");
        bill2.setClientInfo(client);
        bill2.setClientId(client.getId());

        bills.add(bill1);
        bills.add(bill2);

        return bills;
    }

    private List<BillDTO> createMockBillDTOs() {
        List<BillDTO> dtos = new ArrayList<>();

        BillDTO dto1 = new BillDTO();
        dto1.setIdBill(1L);
        dto1.setRefBill(1001L);
        dto1.setDescription("Water Bill");
        dto1.setMontant(100.0);
        dto1.setType(BillType.WATER);
        dto1.setStatus(BillStatus.PENDING);
        dto1.setProvider("SONEDE");
        dto1.setClientId(clientId);

        BillDTO dto2 = new BillDTO();
        dto2.setIdBill(2L);
        dto2.setRefBill(1002L);
        dto2.setDescription("Electricity Bill");
        dto2.setMontant(200.0);
        dto2.setType(BillType.ELECTRICITY);
        dto2.setStatus(BillStatus.PENDING);
        dto2.setProvider("STEG");
        dto2.setClientId(clientId);

        dtos.add(dto1);
        dtos.add(dto2);

        return dtos;
    }
}
