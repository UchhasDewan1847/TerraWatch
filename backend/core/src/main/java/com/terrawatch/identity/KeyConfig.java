package com.terrawatch.identity;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.terrawatch.security.TokenClaims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.util.StringUtils;

/**
 * The key pair for access tokens. Only this service has the private key, so only this
 * service can create tokens. The others check them with the public key, and a break-in
 * there would not let anyone pretend to be somebody else.
 */
@Configuration
class KeyConfig {

	private static final Logger log = LoggerFactory.getLogger(KeyConfig.class);

	private static final int MIN_BITS = 2048;

	@Bean
	RSAKey tokenKey(AuthProperties properties) throws GeneralSecurityException, JOSEException {
		RSAPrivateCrtKey key = StringUtils.hasText(properties.privateKey()) ? read(properties.privateKey()) : create();
		RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA")
			.generatePublic(new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
		// The id comes from the key itself, so others notice when the key was replaced
		return new RSAKey.Builder(publicKey).privateKey(key).keyIDFromThumbprint().build();
	}

	/** Reads the usual text form, with or without its first and last line. */
	private static RSAPrivateCrtKey read(String text) throws GeneralSecurityException {
		byte[] bytes = Base64.getMimeDecoder().decode(text.replaceAll("-----[A-Z ]+-----", ""));
		RSAPrivateCrtKey key = (RSAPrivateCrtKey) KeyFactory.getInstance("RSA")
			.generatePrivate(new PKCS8EncodedKeySpec(bytes));
		BigInteger modulus = key.getModulus();
		if (modulus.bitLength() < MIN_BITS) {
			throw new IllegalStateException("terrawatch.auth.private-key must have at least " + MIN_BITS + " bits");
		}
		return key;
	}

	private static RSAPrivateCrtKey create() throws GeneralSecurityException {
		log.warn("No JWT_PRIVATE_KEY is set, so a new one is used after every start. Set it on a server.");
		KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(MIN_BITS);
		return (RSAPrivateCrtKey) generator.generateKeyPair().getPrivate();
	}

	@Bean
	JwtEncoder jwtEncoder(RSAKey tokenKey) {
		return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(tokenKey)));
	}

	@Bean
	JwtDecoder jwtDecoder(RSAKey tokenKey) throws JOSEException {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(tokenKey.toRSAPublicKey())
			.signatureAlgorithm(SignatureAlgorithm.RS256)
			.build();
		decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TokenClaims.ISSUER));
		return decoder;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

}
