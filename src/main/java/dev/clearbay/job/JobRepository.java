package dev.clearbay.job;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<JobRecord, UUID> {

	Optional<JobRecord> findFirstByTenantIdAndTypeAndPayloadOrderByCreatedAtDesc(
			UUID tenantId, JobRecord.Type type, String payload);
}
