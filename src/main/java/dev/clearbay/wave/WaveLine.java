package dev.clearbay.wave;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "wave_lines")
public class WaveLine {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false)
	private UUID tenantId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "wave_id", nullable = false)
	private Wave wave;

	@Column(nullable = false)
	private String sku;

	@Column(nullable = false)
	private int quantity;

	@Column(name = "supplier_code", nullable = false)
	private String supplierCode;

	public UUID getId() {
		return id;
	}

	public String getSku() {
		return sku;
	}

	public int getQuantity() {
		return quantity;
	}

	public String getSupplierCode() {
		return supplierCode;
	}

	public Wave getWave() {
		return wave;
	}
}
