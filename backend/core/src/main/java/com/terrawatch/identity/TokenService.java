package com.terrawatch.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import com.terrawatch.security.TokenClaims;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the two kinds of token. The access token is a short-lived JWT that is never
 * stored. The refresh token is a random value that works once, and only its hash is
 * stored.
 */
@Service
class TokenService {

	private final JwtEncoder encoder;

	private final RefreshTokenRepository refreshTokens;

	private final AuthProperties properties;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	TokenService(JwtEncoder encoder, RefreshTokenRepository refreshTokens, AuthProperties properties, Clock clock) {
		this.encoder = encoder;
		this.refreshTokens = refreshTokens;
		this.properties = properties;
		this.clock = clock;
	}

	String createAccessToken(AppUser user) {
		Instant now = this.clock.instant();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(TokenClaims.ISSUER)
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(now.plus(this.properties.accessTokenTtl()))
			.claim(TokenClaims.COMPANY, user.getCompany().getId())
			.claim(TokenClaims.ROLE, user.getRole().name())
			.build();
		JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
		return this.encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	@Transactional
	String createRefreshToken(AppUser user) {
		byte[] bytes = new byte[32];
		this.random.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		Instant expiresAt = this.clock.instant().plus(this.properties.refreshTokenTtl());
		this.refreshTokens.save(new RefreshToken(user, hash(token), expiresAt));
		return token;
	}

	/** Uses up a refresh token and returns its owner, or nothing if it is not valid. */
	@Transactional
	Optional<AppUser> consumeRefreshToken(String token) {
		String hash = hash(token);
		return this.refreshTokens.findByTokenHash(hash)
			.filter((found) -> this.refreshTokens.consume(hash) == 1)
			.filter((found) -> found.getExpiresAt().isAfter(this.clock.instant()))
			.map(RefreshToken::getUser);
	}

	@Scheduled(cron = "0 0 3 * * *")
	@Transactional
	void deleteExpiredTokens() {
		this.refreshTokens.deleteExpiredBefore(this.clock.instant());
	}

	// A fast hash is fine here: unlike a password, the token is long and random
	private static String hash(String token) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
