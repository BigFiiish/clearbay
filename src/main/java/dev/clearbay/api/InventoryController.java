package dev.clearbay.api;

import dev.clearbay.inventory.InventorySearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

	private final InventorySearchService search;

	public InventoryController(InventorySearchService search) {
		this.search = search;
	}

	@GetMapping
	public InventorySearchService.SearchResult search(
			@RequestParam(required = false) String sku,
			@RequestParam(required = false) String location) {
		return search.search(sku, location);
	}
}
