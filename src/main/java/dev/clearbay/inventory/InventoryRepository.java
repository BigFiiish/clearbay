package dev.clearbay.inventory;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository extends JpaRepository<InventoryItem, UUID> {

	@Query("""
			SELECT i FROM InventoryItem i
			WHERE i.tenantId = :tenantId
			  AND (:sku IS NULL OR i.sku LIKE :sku)
			  AND (:location IS NULL OR i.locationCode = :location)
			""")
	List<InventoryItem> search(
			@Param("tenantId") UUID tenantId,
			@Param("sku") String skuPrefix,
			@Param("location") String location);

	List<InventoryItem> findByTenantIdAndSku(UUID tenantId, String sku);
}
