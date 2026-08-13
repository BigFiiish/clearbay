package dev.clearbay.wave;

import dev.clearbay.tenant.TenantEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "waves")
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class Wave extends TenantEntity {

	public enum Status {
		OPEN, RELEASING, RELEASED, FAILED
	}

	@Column(name = "wave_number", nullable = false)
	private String waveNumber;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status = Status.OPEN;

	@Column(name = "released_at")
	private Instant releasedAt;

	@Version
	@Column(nullable = false)
	private int version;

	@OneToMany(mappedBy = "wave", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	private List<WaveLine> lines = new ArrayList<>();

	public String getWaveNumber() {
		return waveNumber;
	}

	public Status getStatus() {
		return status;
	}

	public void setStatus(Status status) {
		this.status = status;
	}

	public Instant getReleasedAt() {
		return releasedAt;
	}

	public void setReleasedAt(Instant releasedAt) {
		this.releasedAt = releasedAt;
	}

	public List<WaveLine> getLines() {
		return lines;
	}
}
