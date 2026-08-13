package dev.clearbay.inventory;

import dev.clearbay.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventorySearchService {

	private final InventoryRepository inventory;

	public InventorySearchService(InventoryRepository inventory) {
		this.inventory = inventory;
	}

	@Transactional(readOnly = true)
	@Cacheable(cacheNames = "inventorySearch", key = "#root.target.cacheKey(#sku, #location)")
	public SearchResult search(String sku, String location) {
		UUID tenantId = TenantContext.require();
		String skuPrefix = sku == null || sku.isBlank() ? null : sku + "%";
		String loc = location == null || location.isBlank() ? null : location;
		List<InventoryRow> rows = inventory.search(tenantId, skuPrefix, loc).stream()
				.map(item -> new InventoryRow(
						item.getSku(),
						item.getLocationCode(),
						item.getQuantity(),
						item.available(),
						item.getSupplierCode()))
				.toList();
		return new SearchResult(tenantId, rows.size(), rows);
	}

	public String cacheKey(String sku, String location) {
		return TenantContext.require() + ":" + nullToEmpty(sku) + ":" + nullToEmpty(location);
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}

	public record InventoryRow(String sku, String location, int quantity, int available, String supplier) {
	}

	public record SearchResult(UUID tenantId, int count, List<InventoryRow> items) {
	}
}
