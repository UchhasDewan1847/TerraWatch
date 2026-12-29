package com.terrawatch.ingestion;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param retryInterval how soon to try again after a problem
 */
@Validated
@ConfigurationProperties("terrawatch.weather")
record WeatherProperties(boolean enabled, @NotNull URI url, @NotNull Duration pollInterval,
		@NotNull Duration retryInterval) {
}
