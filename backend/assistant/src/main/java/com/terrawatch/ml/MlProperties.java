package com.terrawatch.ml;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("terrawatch.ml")
record MlProperties(@NotNull URI url, @NotNull Duration timeout) {
}
