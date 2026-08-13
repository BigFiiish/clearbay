package dev.clearbay.api;

import dev.clearbay.config.RequestIdFilter;
import dev.clearbay.tenant.TenantContext;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
		String roles = "";
		if (authentication instanceof JwtAuthenticationToken jwt) {
			String claim = jwt.getToken().getClaimAsString("roles");
			roles = claim == null ? "" : claim;
		}
		String requestId = MDC.get(RequestIdFilter.MDC_KEY);
		return Map.of(
				"client", authentication.getName(),
				"tenantId", bound,
				"roles", roles,
				"requestId", requestId == null ? "" : requestId,
				"ignoredXTenantIdHeader", spoofedTenant == null ? "" : spoofedTenant);
	}
}
