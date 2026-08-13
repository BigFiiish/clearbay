package dev.clearbay.mcp;

import dev.clearbay.audit.AuditService;
import dev.clearbay.inventory.InventorySearchService;
import dev.clearbay.job.JobService;
import dev.clearbay.security.Roles;
import dev.clearbay.tenant.TenantContext;
import dev.clearbay.wave.WaveService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class McpService {

	private final InventorySearchService inventory;
	private final WaveService waves;
	private final AuditService audit;

	public McpService(InventorySearchService inventory, WaveService waves, AuditService audit) {
		this.inventory = inventory;
		this.waves = waves;
		this.audit = audit;
	}

	public Map<String, Object> listTools() {
		return Map.of(
				"jsonrpc", "2.0",
				"result", Map.of("tools", List.of(
						tool("inventory.lookup", "Look up on-hand inventory for a SKU",
								Map.of("sku", Map.of("type", "string")), List.of("sku")),
						tool("wave.release", "Release a picking wave (idempotent write)",
								Map.of("waveNumber", Map.of("type", "string")), List.of("waveNumber")),
						tool("report.inventory_summary", "Tenant inventory counts", Map.of(), List.of()))));
	}

	@Transactional
	public Map<String, Object> call(String name, Map<String, Object> arguments, String idempotencyKey, Authentication auth) {
		Map<String, Object> args = arguments == null ? Map.of() : arguments;
		String actor = auth.getName();
		var tenantId = TenantContext.require();

		if (idempotencyKey != null && !idempotencyKey.isBlank()) {
			var replay = audit.replay(tenantId, idempotencyKey);
			if (replay.isPresent()) {
				return Map.of("jsonrpc", "2.0", "result", Map.of("replayed", true, "content", replay.get()));
			}
		}

		try {
			Object result = switch (name) {
				case "inventory.lookup" -> {
					requireKeys(args, Set.of("sku"));
					yield inventory.search(String.valueOf(args.get("sku")), null);
				}
				case "wave.release" -> {
					if (!Roles.hasOps(auth)) {
						throw new AccessDeniedException("ROLE_OPS required for writes");
					}
					requireKeys(args, Set.of("waveNumber"));
					if (idempotencyKey == null || idempotencyKey.isBlank()) {
						throw new McpException("idempotencyKey is required for writes");
					}
					yield JobService.JobView.from(waves.requestRelease(String.valueOf(args.get("waveNumber"))));
				}
				case "report.inventory_summary" -> {
					requireKeys(args, Set.of());
					var search = inventory.search(null, null);
					yield Map.of("tenantId", search.tenantId(), "locations", search.count(), "items", search.items());
				}
				default -> throw new McpException("unknown tool: " + name);
			};
			String resultText = String.valueOf(result);
			audit.record(tenantId, actor, "MCP", name, String.valueOf(args), resultText, "SUCCEEDED", idempotencyKey);
			return Map.of("jsonrpc", "2.0", "result", result);
		}
		catch (AccessDeniedException ex) {
			audit.record(tenantId, actor, "MCP", name, String.valueOf(args), ex.getMessage(), "REJECTED", idempotencyKey);
			throw ex;
		}
		catch (McpException | IllegalArgumentException ex) {
			audit.record(tenantId, actor, "MCP", name, String.valueOf(args), ex.getMessage(), "REJECTED", idempotencyKey);
			return error(-32602, ex.getMessage());
		}
		catch (RuntimeException ex) {
			audit.record(tenantId, actor, "MCP", name, String.valueOf(args), ex.getMessage(), "FAILED", idempotencyKey);
			return error(-32000, ex.getMessage());
		}
	}

	private static void requireKeys(Map<String, Object> args, Set<String> required) {
		if (!required.containsAll(args.keySet()) || !args.keySet().containsAll(required)) {
			throw new McpException("arguments must be exactly " + required + " (unknown fields rejected)");
		}
		for (String key : required) {
			if (args.get(key) == null || String.valueOf(args.get(key)).isBlank()) {
				throw new McpException("missing required argument: " + key);
			}
		}
	}

	private static Map<String, Object> tool(String name, String description, Map<String, Object> properties, List<String> required) {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", properties);
		schema.put("required", required);
		schema.put("additionalProperties", false);
		return Map.of("name", name, "description", description, "inputSchema", schema);
	}

	private static Map<String, Object> error(int code, String message) {
		return Map.of("jsonrpc", "2.0", "error", Map.of("code", code, "message", message));
	}

	public static class McpException extends RuntimeException {
		public McpException(String message) {
			super(message);
		}
	}
}
