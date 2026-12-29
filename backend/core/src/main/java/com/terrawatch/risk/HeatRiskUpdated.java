package com.terrawatch.risk;

import java.util.List;

import com.terrawatch.sites.SiteInfo;

/** Published after a new forecast. The list is empty when no risk is expected. */
public record HeatRiskUpdated(SiteInfo site, List<RiskPeriod> periods) {
}
