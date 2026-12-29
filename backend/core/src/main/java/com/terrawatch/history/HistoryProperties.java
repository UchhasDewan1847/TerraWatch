package com.terrawatch.history;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param retryDelay doubles after every failed try
 */
@Validated
@ConfigurationProperties("terrawatch.history")
record HistoryProperties(@NotNull URI url, @NotNull Duration retryDelay) {
}
