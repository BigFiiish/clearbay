package dev.clearbay.tenant;

import jakarta.persistence.PrePersist;

public class TenantEntityListener {

	@PrePersist
	public void onPersist(TenantEntity entity) {
		if (entity.getTenantId() == null) {
			entity.setTenantId(TenantContext.require());
		}
	}
}
