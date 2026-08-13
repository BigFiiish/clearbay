package dev.clearbay.job;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobRepository extends JpaRepository<JobRecord, UUID> {

	Optional<JobRecord> findFirstByTenantIdAndTypeAndPayloadOrderByCreatedAtDesc(
			UUID tenantId, JobRecord.Type type, String payload);

	@Query("""
			SELECT j.id FROM JobRecord j
			WHERE j.status = :pending AND j.nextAttemptAt <= :now
			""")
	List<UUID> findDueIds(@Param("pending") JobRecord.Status pending, @Param("now") Instant now);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			UPDATE JobRecord j
			SET j.status = :running, j.updatedAt = :now
			WHERE j.id = :id AND j.status = :pending AND j.nextAttemptAt <= :now
			""")
	int claim(
			@Param("id") UUID id,
			@Param("running") JobRecord.Status running,
			@Param("pending") JobRecord.Status pending,
			@Param("now") Instant now);
}
