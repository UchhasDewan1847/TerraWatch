package com.terrawatch.history;

import java.time.LocalDate;

/** Published when past weather was loaded for all sites, even if some sites failed. */
public record HistoryLoaded(LocalDate from, LocalDate to) {
}
