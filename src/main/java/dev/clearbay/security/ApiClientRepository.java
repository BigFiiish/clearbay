package dev.clearbay.security;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiClientRepository extends JpaRepository<ApiClient, java.util.UUID> {

	Optional<ApiClient> findByClientId(String clientId);
}
