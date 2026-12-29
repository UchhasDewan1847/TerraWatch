package com.terrawatch.identity;

import java.time.Duration;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("terrawatch.auth")
record AuthProperties(String privateKey, @NotNull Duration accessTokenTtl, @NotNull Duration refreshTokenTtl,
		boolean secureCookie, @Positive int maxAttemptsPerAccount, @Positive int maxAttemptsPerAddress, @NotNull PlatformAdmin platformAdmin) {

	record PlatformAdmin(String email, String password) {
	}

}
