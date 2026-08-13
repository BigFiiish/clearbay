package dev.clearbay;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClearbayApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void homepageIsPublic() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().isOk());
	}

	@Test
	void tenantTokenIgnoresSpoofedHeader() throws Exception {
		String acme = token("acme-ops", "acme-secret");
		mockMvc.perform(get("/api/v1/me")
						.header("Authorization", "Bearer " + acme)
						.header("X-Tenant-Id", "22222222-2222-2222-2222-222222222222"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tenantId").value("11111111-1111-1111-1111-111111111111"))
				.andExpect(jsonPath("$.client").value("acme-ops"))
				.andExpect(jsonPath("$.roles").value("ops"))
				.andExpect(jsonPath("$.requestId").isNotEmpty())
				.andExpect(header().exists("X-Request-Id"));
	}

	@Test
	void inventorySearchIsTenantIsolated() throws Exception {
		String acme = token("acme-ops", "acme-secret");
		String globex = token("globex-ops", "globex-secret");

		mockMvc.perform(get("/api/v1/inventory").param("sku", "WIDGET-100").header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(1))
				.andExpect(jsonPath("$.items[0].location").value("Aisle-A"))
				.andExpect(jsonPath("$.items[0].quantity").value(50));

		mockMvc.perform(get("/api/v1/inventory").param("sku", "WIDGET-100").header("Authorization", "Bearer " + globex))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(1))
				.andExpect(jsonPath("$.items[0].location").value("Aisle-Z"))
				.andExpect(jsonPath("$.items[0].quantity").value(999));
	}

	@Test
	void mcpRejectsUnknownFieldsAndReleasesWave() throws Exception {
		String acme = token("acme-ops", "acme-secret");

		mockMvc.perform(post("/mcp")
						.header("Authorization", "Bearer " + acme)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jsonrpc":"2.0","id":1,"method":"tools/list"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.tools.length()").value(3));

		mockMvc.perform(post("/mcp")
						.header("Authorization", "Bearer " + acme)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"inventory.lookup","arguments":{"sku":"WIDGET-100","hack":true}}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.error.message").exists());

		mockMvc.perform(post("/mcp")
						.header("Authorization", "Bearer " + acme)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"wave.release","arguments":{"waveNumber":"W-100"},"idempotencyKey":"wave-w100"}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").exists());

		mockMvc.perform(get("/api/v1/waves/W-100").header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("RELEASED"));
	}

	@Test
	void billingEngineIssuesInvoiceGroupedBySupplier() throws Exception {
		String acme = token("acme-ops", "acme-secret");
		MvcResult created = mockMvc.perform(post("/api/v1/invoices/generate")
						.header("Authorization", "Bearer " + acme)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"periodStart":"2026-08-01","periodEnd":"2026-08-01"}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String invoiceId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/v1/invoices/" + invoiceId).header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ISSUED"))
				.andExpect(jsonPath("$.lines[0].supplier").value("ACME-SUP"))
				.andExpect(jsonPath("$.dueDate").value("2026-08-31"));
	}

	@Test
	void retryJobSucceedsAfterTransientFailures() throws Exception {
		String acme = token("acme-ops", "acme-secret");
		MvcResult created = mockMvc.perform(post("/api/v1/jobs/retry-demo")
						.header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andReturn();
		String jobId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/v1/jobs/" + jobId).header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUCCEEDED"))
				.andExpect(jsonPath("$.attempts").value(3));
	}

	@Test
	void readRoleCanSearchButCannotWrite() throws Exception {
		String read = token("acme-read", "acme-read-secret");

		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + read))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.client").value("acme-read"))
				.andExpect(jsonPath("$.roles").value("read"))
				.andExpect(jsonPath("$.tenantId").value("11111111-1111-1111-1111-111111111111"));

		mockMvc.perform(get("/api/v1/inventory").param("sku", "WIDGET-100").header("Authorization", "Bearer " + read))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].quantity").value(50));

		mockMvc.perform(post("/mcp")
						.header("Authorization", "Bearer " + read)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"inventory.lookup","arguments":{"sku":"WIDGET-100"}}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").exists());

		mockMvc.perform(post("/api/v1/waves/W-100/release").header("Authorization", "Bearer " + read))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/v1/invoices/generate")
						.header("Authorization", "Bearer " + read)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"periodStart":"2026-08-01","periodEnd":"2026-08-01"}
								"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/mcp")
						.header("Authorization", "Bearer " + read)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"wave.release","arguments":{"waveNumber":"W-100"},"idempotencyKey":"read-denied"}}
								"""))
				.andExpect(status().isForbidden());
	}

	@Test
	void invoiceRejectsInvertedPeriod() throws Exception {
		String acme = token("acme-ops", "acme-secret");
		mockMvc.perform(post("/api/v1/invoices/generate")
						.header("Authorization", "Bearer " + acme)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"periodStart":"2026-08-10","periodEnd":"2026-08-01"}
								"""))
				.andExpect(status().isBadRequest());
	}

	@Test
	void auditLogIsReadableForCurrentTenant() throws Exception {
		String acme = token("acme-ops", "acme-secret");
		mockMvc.perform(post("/mcp")
						.header("Authorization", "Bearer " + acme)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"inventory.lookup","arguments":{"sku":"WIDGET-100","hack":true}}}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.error.message").exists());

		mockMvc.perform(get("/api/v1/audit").header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[?(@.tool=='inventory.lookup' && @.status=='REJECTED')]").isNotEmpty())
				.andExpect(jsonPath("$.items[?(@.actor=='acme-ops')]").isNotEmpty());

		String globex = token("globex-ops", "globex-secret");
		mockMvc.perform(get("/api/v1/audit").header("Authorization", "Bearer " + globex))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(0));
	}

	private String token(String clientId, String secret) throws Exception {
		MvcResult result = mockMvc.perform(post("/oauth/token")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"grant_type":"client_credentials","client_id":"%s","client_secret":"%s"}
								""".formatted(clientId, secret)))
				.andExpect(status().isOk())
				.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.access_token");
	}
}
