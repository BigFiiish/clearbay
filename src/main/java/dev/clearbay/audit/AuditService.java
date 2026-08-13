package dev.clearbay.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

@Entity
@Table(name = "audit_logs")
class AuditLog {

	@Id
	private UUID id = UUID.randomUUID();

	@Column(name = "tenant_id", nullable = false)
	private UUID tenantId;

	@Column(nullable = false)
	private String actor;

	@Column(nullable = false)
	private String source;

	@Column(nullable = false)
	private String tool;

	@Column(name = "arguments_text", nullable = false)
	private String argumentsText;

	@Column(name = "result_text")
	private String resultText;

	@Column(nullable = false)
	private String status;

	@Column(name = "idempotency_key")
	private String idempotencyKey;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	UUID getId() {
		return id;
	}

	UUID getTenantId() {
		return tenantId;
	}

	String getActor() {
		return actor;
	}

	String getSource() {
		return source;
	}

	String getTool() {
		return tool;
	}

	String getArgumentsText() {
		return argumentsText;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

	void setTenantId(UUID tenantId) {
		this.tenantId = tenantId;
	}

	void setActor(String actor) {
		this.actor = actor;
	}

	void setSource(String source) {
		this.source = source;
	}

	void setTool(String tool) {
		this.tool = tool;
	}

	void setArgumentsText(String argumentsText) {
		this.argumentsText = argumentsText;
	}

	String getResultText() {
		return resultText;
	}

	void setResultText(String resultText) {
		this.resultText = resultText;
	}

	String getStatus() {
		return status;
	}

	void setStatus(String status) {
		this.status = status;
	}

	void setIdempotencyKey(String idempotencyKey) {
		this.idempotencyKey = idempotencyKey;
	}

	String getIdempotencyKey() {
		return idempotencyKey;
	}
}

interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

	Optional<AuditLog> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

	List<AuditLog> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, org.springframework.data.domain.Pageable pageable);
}

@Service
public class AuditService {

	private final AuditLogRepository logs;

	public AuditService(AuditLogRepository logs) {
		this.logs = logs;
	}

	public Optional<String> replay(UUID tenantId, String idempotencyKey) {
		if (idempotencyKey == null || idempotencyKey.isBlank()) {
			return Optional.empty();
		}
		return logs.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey)
				.filter(log -> "SUCCEEDED".equals(log.getStatus()))
				.map(AuditLog::getResultText);
	}

	public void record(
			UUID tenantId,
			String actor,
			String source,
			String tool,
			String arguments,
			String result,
			String status,
			String idempotencyKey) {
		AuditLog log = new AuditLog();
		log.setTenantId(tenantId);
		log.setActor(actor);
		log.setSource(source);
		log.setTool(tool);
		log.setArgumentsText(arguments);
		log.setResultText(result);
		log.setStatus(status);
		log.setIdempotencyKey(idempotencyKey);
		logs.save(log);
	}

	public List<AuditView> recent(UUID tenantId, int limit) {
		int size = Math.min(Math.max(limit, 1), 50);
		return logs.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, size)).stream()
				.map(AuditView::from)
				.toList();
	}

	public record AuditView(
			UUID id,
			String actor,
			String source,
			String tool,
			String arguments,
			String result,
			String status,
			String idempotencyKey,
			Instant createdAt) {
		static AuditView from(AuditLog log) {
			return new AuditView(
					log.getId(),
					log.getActor(),
					log.getSource(),
					log.getTool(),
					log.getArgumentsText(),
					log.getResultText(),
					log.getStatus(),
					log.getIdempotencyKey(),
					log.getCreatedAt());
		}
	}
}
