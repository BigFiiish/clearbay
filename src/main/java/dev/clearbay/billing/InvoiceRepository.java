package dev.clearbay.billing;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

	Optional<Invoice> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

	@Query("SELECT DISTINCT i FROM Invoice i LEFT JOIN FETCH i.lines WHERE i.tenantId = :tenantId AND i.id = :id")
	Optional<Invoice> findWithLines(@Param("tenantId") UUID tenantId, @Param("id") UUID id);
}
