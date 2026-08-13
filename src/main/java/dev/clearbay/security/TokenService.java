package dev.clearbay.security;

import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

	private final ApiClientRepository clients;
	private final PasswordEncoder passwordEncoder;
	private final JwtEncoder jwtEncoder;
	private final Duration tokenTtl;

	public TokenService(
			ApiClientRepository clients,
			PasswordEncoder passwordEncoder,
			JwtEncoder jwtEncoder,
			@Value("${clearbay.security.token-ttl:PT1H}") Duration tokenTtl) {
		this.clients = clients;
		this.passwordEncoder = passwordEncoder;
		this.jwtEncoder = jwtEncoder;
		this.tokenTtl = tokenTtl;
	}

	public String issue(String clientId, String clientSecret) {
		ApiClient client = clients.findByClientId(clientId)
				.filter(c -> passwordEncoder.matches(clientSecret, c.getSecretHash()))
				.orElseThrow(() -> new InvalidClientException());
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer("https://clearbay.dev")
				.issuedAt(now)
				.expiresAt(now.plus(tokenTtl))
				.subject(client.getClientId())
				.claim("tid", client.getTenantId().toString())
				.claim("roles", client.getRoles())
				.build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	public static class InvalidClientException extends RuntimeException {
		public InvalidClientException() {
			super("invalid_client");
		}
	}
}
