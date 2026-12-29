package com.terrawatch.alerts;

import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("terrawatch.worksafe")
record WorkSafeProperties(@NotNull Duration leadTime, @NotNull Duration escalateAfter) {
}
