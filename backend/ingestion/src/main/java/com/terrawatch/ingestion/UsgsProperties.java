package com.terrawatch.ingestion;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("terrawatch.usgs")
record UsgsProperties(boolean enabled, @NotNull URI url, @NotNull Duration pollInterval) {
}
