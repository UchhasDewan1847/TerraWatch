package com.terrawatch.security;

import java.time.Instant;
import java.util.Optional;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

/** Checks access tokens that do not arrive in a normal HTTP request. */
@Service
public class AccessTokens {

	private final JwtDecoder decoder;

	AccessTokens(JwtDecoder decoder) {
		this.decoder = decoder;
	}

	/** Returns nothing if the token is false or has expired. */
	public Optional<Verified> verify(String token) {
		try {
			Jwt jwt = this.decoder.decode(token);
			return Optional.of(new Verified(TokenClaims.toCurrentUser(jwt), jwt.getExpiresAt()));
		}
		catch (JwtException ex) {
			return Optional.empty();
		}
	}

	public record Verified(CurrentUser user, Instant expiresAt) {
	}

}
