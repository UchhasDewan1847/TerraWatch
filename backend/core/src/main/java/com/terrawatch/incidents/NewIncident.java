package com.terrawatch.incidents;

import java.time.Instant;

import com.terrawatch.sites.SiteInfo;

/**
 * @param reference the number in the company's old system, which must be unique there
 * @param lostDays working days lost because of it
 */
public record NewIncident(String reference, SiteInfo site, Instant occurredAt, IncidentType type, int lostDays,
		String description) {
}
