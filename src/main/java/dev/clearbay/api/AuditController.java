package dev.clearbay.api;

import dev.clearbay.audit.AuditService;
import dev.clearbay.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

	private final AuditService audit;

	public AuditController(AuditService audit) {
		this.audit = audit;
	}

	@GetMapping
	public Map<String, Object> recent(@RequestParam(defaultValue = "12") int limit) {
		List<AuditService.AuditView> items = audit.recent(TenantContext.require(), limit);
		return Map.of("count", items.size(), "items", items);
	}
}
