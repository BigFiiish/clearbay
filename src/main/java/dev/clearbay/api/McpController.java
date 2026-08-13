package dev.clearbay.api;

import dev.clearbay.mcp.McpService;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class McpController {

	private final McpService mcp;

	public McpController(McpService mcp) {
		this.mcp = mcp;
	}

	@PostMapping("/mcp")
	public Map<String, Object> handle(@RequestBody McpRequest request, Authentication authentication) {
		if (request.id() == null) {
			return Map.of("jsonrpc", "2.0", "error", Map.of("code", -32600, "message", "id is required"));
		}
		Map<String, Object> body = switch (request.method()) {
			case "tools/list" -> mcp.listTools();
			case "tools/call" -> {
				Map<String, Object> params = request.params() == null ? Map.of() : request.params();
				String name = String.valueOf(params.get("name"));
				@SuppressWarnings("unchecked")
				Map<String, Object> arguments = params.get("arguments") instanceof Map<?, ?> map
						? (Map<String, Object>) map
						: Map.of();
				String idempotencyKey = params.get("idempotencyKey") == null ? null : String.valueOf(params.get("idempotencyKey"));
				yield mcp.call(name, arguments, idempotencyKey, authentication);
			}
			default -> Map.of("jsonrpc", "2.0", "error", Map.of("code", -32601, "message", "method not found"));
		};
		return withId(body, request.id());
	}

	private static Map<String, Object> withId(Map<String, Object> body, Object id) {
		java.util.HashMap<String, Object> copy = new java.util.HashMap<>(body);
		copy.put("id", id);
		return copy;
	}

	public record McpRequest(String jsonrpc, Object id, String method, Map<String, Object> params) {
	}
}
