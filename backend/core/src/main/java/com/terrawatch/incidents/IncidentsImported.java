package com.terrawatch.incidents;

import java.time.Instant;

/** Published when an import has added incidents between these two moments. */
public record IncidentsImported(long companyId, Instant first, Instant last) {
}
