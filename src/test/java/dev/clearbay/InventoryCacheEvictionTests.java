package dev.clearbay;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:clearbay_cache;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
class InventoryCacheEvictionTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void waveReleaseBumpsTenantCacheSoAvailableQtyUpdates() throws Exception {
		String acme = token("acme-ops", "acme-secret");

		mockMvc.perform(get("/api/v1/inventory").param("sku", "WIDGET-100").header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].available").value(50));

		mockMvc.perform(post("/api/v1/waves/W-100/release").header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/v1/inventory").param("sku", "WIDGET-100").header("Authorization", "Bearer " + acme))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].quantity").value(50))
				.andExpect(jsonPath("$.items[0].available").value(45));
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
