package dev.clearbay.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

public final class Roles {

	public static final String OPS = "OPS";
	public static final String READ = "READ";
	public static final String ROLE_OPS = "ROLE_OPS";

	private Roles() {
	}

	public static boolean hasOps(Authentication authentication) {
		if (authentication == null) {
			return false;
		}
		return authentication.getAuthorities().stream()
				.map(GrantedAuthority::getAuthority)
				.anyMatch(ROLE_OPS::equals);
	}
}
