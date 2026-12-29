package com.terrawatch.reports;

import java.time.LocalDate;

/**
 * One site in one month.
 * @param incidentsInHeat incidents that happened at or above the site's alert level
 */
record SiteReport(long siteId, String siteName, LocalDate month, int knownHours, int hotHours, Double hottestC,
		int alerts, int confirmed, int unconfirmed, Double avgMinutesToConfirm, int incidents, int incidentsInHeat,
		int lostDays) {
}
