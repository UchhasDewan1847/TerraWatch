package com.terrawatch.coreapi;

import java.time.Instant;

/**
 * @param lastHour the newest hour with known weather, or nothing
 */
public record SiteWeather(long siteId, Instant lastHour) {
}
