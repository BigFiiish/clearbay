package dev.clearbay.api;

import dev.clearbay.tenant.TenantContext;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MeController {

	@GetMapping("/me")
	public Map<String, Object> me(
			Authentication authentication,
			@RequestHeader(value = "X-Tenant-Id", required = false) String spoofedTenant) {
		UUID bound = TenantContext.require();
		return Map.of(
				"client", authentication.getName(),
				"tenantId", bound,
				"ignoredXTenantIdHeader", spoofedTenant == null ? "" : spoofedTenant);
	}
}
