package com.terrawatch.imports;

import java.nio.file.Path;
import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("terrawatch.inbox")
record InboxProperties(boolean enabled, @NotNull Path path, @NotNull Duration settleTime) {
}
