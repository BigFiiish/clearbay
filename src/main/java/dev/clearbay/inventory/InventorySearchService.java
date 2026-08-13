package dev.clearbay.inventory;

import dev.clearbay.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventorySearchService {

	private static final Logger log = LoggerFactory.getLogger(InventorySearchService.class);

	private final InventoryRepository inventory;
	private final MeterRegistry meters;
	private final ConcurrentHashMap<UUID, AtomicLong> cacheVersions = new ConcurrentHashMap<>();

	public InventorySearchService(InventoryRepository inventory, MeterRegistry meters) {
		this.inventory = inventory;
		this.meters = meters;
	}

	@Transactional(readOnly = true)
	@Cacheable(cacheNames = "inventorySearch", key = "#root.target.cacheKey(#sku, #location)")
	public SearchResult search(String sku, String location) {
		UUID tenantId = TenantContext.require();
		long started = System.nanoTime();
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
		long durationNs = System.nanoTime() - started;
		meters.timer("clearbay.inventory.search").record(durationNs, TimeUnit.NANOSECONDS);
		log.info("inventory search sku={} location={} count={} durationMs={}",
				sku, location, rows.size(), TimeUnit.NANOSECONDS.toMillis(durationNs));
		return new SearchResult(tenantId, rows.size(), rows);
	}

	public String cacheKey(String sku, String location) {
		UUID tenantId = TenantContext.require();
		long version = cacheVersions.computeIfAbsent(tenantId, id -> new AtomicLong(0)).get();
		return tenantId + ":" + version + ":" + nullToEmpty(sku) + ":" + nullToEmpty(location);
	}

	public void evictCurrentTenant() {
		UUID tenantId = TenantContext.require();
		long version = cacheVersions.computeIfAbsent(tenantId, id -> new AtomicLong(0)).incrementAndGet();
		log.info("inventory cache bumped version={}", version);
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}

	public record InventoryRow(String sku, String location, int quantity, int available, String supplier) {
	}

	public record SearchResult(UUID tenantId, int count, List<InventoryRow> items) {
	}
}
