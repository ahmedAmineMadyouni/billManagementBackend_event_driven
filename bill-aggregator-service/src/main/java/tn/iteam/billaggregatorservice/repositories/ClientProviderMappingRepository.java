package tn.iteam.billaggregatorservice.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.iteam.billaggregatorservice.dao.ClientProviderMapping;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClientProviderMappingRepository extends JpaRepository<ClientProviderMapping, Long> {

    List<ClientProviderMapping> findByClientIdAndActiveTrue(Long clientId);

    Optional<ClientProviderMapping> findByClientIdAndProvider(Long clientId, String provider);

    List<ClientProviderMapping> findByClientId(Long clientId);

    @Query("SELECT c FROM ClientProviderMapping c WHERE c.clientId = :clientId AND c.active = true")
    List<ClientProviderMapping> findActiveMappingsByClientId(@Param("clientId") Long clientId);

    boolean existsByClientIdAndProvider(Long clientId, String provider);
}
