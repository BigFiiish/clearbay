package dev.clearbay.billing;

import dev.clearbay.tenant.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "pricing_rules")
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class PricingRule extends TenantEntity {

	@Column(name = "service_type", nullable = false)
	private String serviceType;

	@Column(name = "supplier_code")
	private String supplierCode;

	@Column(nullable = false)
	private String unit;

	@Column(nullable = false, precision = 12, scale = 4)
	private BigDecimal rate;

	@Column(nullable = false, length = 3)
	private String currency;

	@Column(name = "payment_terms_days", nullable = false)
	private int paymentTermsDays;

	@Column(nullable = false)
	private boolean active = true;

	public String getServiceType() {
		return serviceType;
	}

	public String getSupplierCode() {
		return supplierCode;
	}

	public String getUnit() {
		return unit;
	}

	public BigDecimal getRate() {
		return rate;
	}

	public String getCurrency() {
		return currency;
	}

	public int getPaymentTermsDays() {
		return paymentTermsDays;
	}

	public boolean isActive() {
		return active;
	}
}
