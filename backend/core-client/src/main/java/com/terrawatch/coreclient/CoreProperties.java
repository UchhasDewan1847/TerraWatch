package com.terrawatch.coreclient;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param timeout for one answer. People wait for most of them
 */
@Validated
@ConfigurationProperties("terrawatch.core")
record CoreProperties(@NotNull URI url, @NotNull Duration timeout) {
}
