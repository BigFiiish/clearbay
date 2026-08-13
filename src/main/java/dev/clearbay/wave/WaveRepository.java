package dev.clearbay.wave;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WaveRepository extends JpaRepository<Wave, UUID> {

	@Query("""
			SELECT DISTINCT w FROM Wave w
			LEFT JOIN FETCH w.lines
			WHERE w.tenantId = :tenantId AND w.waveNumber = :waveNumber
			""")
	Optional<Wave> findWithLines(@Param("tenantId") UUID tenantId, @Param("waveNumber") String waveNumber);
}
