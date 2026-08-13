package dev.clearbay.api;

import dev.clearbay.security.TokenService;
import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

	private final TokenService tokens;

	public AuthController(TokenService tokens) {
		this.tokens = tokens;
	}

	@PostMapping(value = "/oauth/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
	public TokenResponse form(
			@RequestParam("grant_type") String grantType,
			@RequestParam("client_id") String clientId,
			@RequestParam("client_secret") String clientSecret) {
		return json(new TokenRequest(grantType, clientId, clientSecret));
	}

	@PostMapping(value = "/oauth/token", consumes = MediaType.APPLICATION_JSON_VALUE)
	public TokenResponse json(@RequestBody TokenRequest request) {
		if (!"client_credentials".equals(request.grant_type())) {
			throw new TokenService.InvalidClientException();
		}
		String token = tokens.issue(request.client_id(), request.client_secret());
		return new TokenResponse("Bearer", token, Duration.ofHours(1).toSeconds());
	}

	public record TokenRequest(String grant_type, String client_id, String client_secret) {
	}

	public record TokenResponse(String token_type, String access_token, long expires_in) {
	}
}
