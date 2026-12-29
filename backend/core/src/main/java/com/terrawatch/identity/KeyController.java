package com.terrawatch.identity;

import java.util.Map;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Gives the public key to our other services. It is no secret. */
@RestController
class KeyController {

	private final Map<String, Object> publicKeys;

	KeyController(RSAKey tokenKey) {
		this.publicKeys = new JWKSet(tokenKey).toPublicJWKSet().toJSONObject();
	}

	@GetMapping("/internal/keys")
	Map<String, Object> keys() {
		return this.publicKeys;
	}

}
