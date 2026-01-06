package tn.iteam.billaggregatorservice.dao;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "client_provider_mappings",
        uniqueConstraints = @UniqueConstraint(columnNames = {"client_id", "provider"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientProviderMapping {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "provider", nullable = false, length = 50)
    private String provider; // WATER, ELECTRICITY, etc.

    @Column(name = "provider_name", length = 100)
    private String providerName; // Display name

    @Column(name = "account_identifier", nullable = false, length = 100)
    private String accountIdentifier; // CIN, contract number, email, etc.

    @Column(name = "identifier_type", length = 50)
    private String identifierType; // CIN, CONTRACT, EMAIL, etc.

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "last_sync_at")
    private LocalDateTime lastSyncAt;

    @Column(columnDefinition = "TEXT")
    private String metadata; // JSON additional data

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
