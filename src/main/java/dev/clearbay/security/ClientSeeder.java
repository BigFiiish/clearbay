package dev.clearbay.security;

import dev.clearbay.tenant.DemoTenants;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ClientSeeder implements ApplicationRunner {

	private final ApiClientRepository clients;
	private final PasswordEncoder passwordEncoder;

	public ClientSeeder(ApiClientRepository clients, PasswordEncoder passwordEncoder) {
		this.clients = clients;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		upsert("acme-ops", "acme-secret", DemoTenants.ACME, "ops");
		upsert("globex-ops", "globex-secret", DemoTenants.GLOBEX, "ops");
		upsert("acme-read", "acme-read-secret", DemoTenants.ACME, "read");
	}

	private void upsert(String clientId, String secret, java.util.UUID tenantId, String roles) {
		ApiClient client = clients.findByClientId(clientId).orElseGet(ApiClient::new);
		client.setClientId(clientId);
		client.setTenantId(tenantId);
		client.setSecretHash(passwordEncoder.encode(secret));
		client.setRoles(roles);
		clients.save(client);
	}
}
