package com.terrawatch.messages;

/** Where a site is, and nothing else that would tell whose it is. */
public record SitePlace(long id, double latitude, double longitude) {
}
