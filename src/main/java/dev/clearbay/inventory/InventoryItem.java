package dev.clearbay.inventory;

import dev.clearbay.tenant.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "inventory_items")
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class InventoryItem extends TenantEntity {

	@Column(nullable = false)
	private String sku;

	@Column(name = "location_code", nullable = false)
	private String locationCode;

	@Column(nullable = false)
	private int quantity;

	@Column(nullable = false)
	private int reserved;

	@Column(name = "supplier_code", nullable = false)
	private String supplierCode;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt = Instant.now();

	public String getSku() {
		return sku;
	}

	public void setSku(String sku) {
		this.sku = sku;
	}

	public String getLocationCode() {
		return locationCode;
	}

	public void setLocationCode(String locationCode) {
		this.locationCode = locationCode;
	}

	public int getQuantity() {
		return quantity;
	}

	public void setQuantity(int quantity) {
		this.quantity = quantity;
	}

	public int getReserved() {
		return reserved;
	}

	public void setReserved(int reserved) {
		this.reserved = reserved;
	}

	public int available() {
		return quantity - reserved;
	}

	public String getSupplierCode() {
		return supplierCode;
	}

	public void setSupplierCode(String supplierCode) {
		this.supplierCode = supplierCode;
	}
}
