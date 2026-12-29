package com.terrawatch.security;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param internalKey proves that a request comes from one of our own services
 * @param publicPaths what works without signing in, such as "GET /api/v1/earthquakes/**"
 */
@Validated
@ConfigurationProperties("terrawatch.security")
public record ServiceSecurityProperties(@NotNull @Size(min = 16) String internalKey, @NotNull List<String> publicPaths) {

	public static final String INTERNAL_KEY_HEADER = "X-Internal-Key";

	/** The records of Java print everything, and this one holds a secret. */
	@Override
	public String toString() {
		return "ServiceSecurityProperties[publicPaths=" + this.publicPaths + "]";
	}

}
