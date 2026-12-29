package com.terrawatch.sites;

import java.util.List;

/** Published once for a group of imported sites. */
public record SitesImported(List<Long> siteIds) {
}
