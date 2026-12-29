package com.terrawatch.sites;

import java.util.List;

import com.terrawatch.messages.HeatLevel;

/**
 * A site as other modules see it.
 * @param contactIds who to notify, first contact first
 */
public record SiteInfo(long id, long companyId, String name, double latitude, double longitude, String timezone,
		HeatLevel alertLevel, List<Long> contactIds) {
}
