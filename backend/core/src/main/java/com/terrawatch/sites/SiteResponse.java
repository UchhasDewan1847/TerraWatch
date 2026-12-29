package com.terrawatch.sites;

import java.util.List;

import com.terrawatch.identity.UserSummary;
import com.terrawatch.messages.HeatLevel;

record SiteResponse(long id, String name, double latitude, double longitude, String timezone,
		HeatLevel alertLevel, List<UserSummary> contacts) {
}
