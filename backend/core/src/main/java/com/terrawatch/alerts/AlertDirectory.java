package com.terrawatch.alerts;

import java.util.Optional;

import com.terrawatch.messages.AlertFacts;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.Role;
import com.terrawatch.sites.SiteDirectory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask about alerts. */
@Service
@Transactional(readOnly = true)
public class AlertDirectory {

	private final AlertRepository alerts;

	private final SiteDirectory sites;

	AlertDirectory(AlertRepository alerts, SiteDirectory sites) {
		this.alerts = alerts;
		this.sites = sites;
	}

	/** Finds an alert only if this user may see it. */
	public Optional<VisibleAlert> findVisible(CurrentUser user, long id) {
		return findVisibleAlert(user, id).map((alert) -> new VisibleAlert(alert.toFacts(), alert.isActive()));
	}

	Optional<Alert> findVisibleAlert(CurrentUser user, long id) {
		return this.alerts.findById(id)
			.filter((alert) -> alert.getCompanyId() == user.companyId())
			.filter((alert) -> user.role() != Role.SUPERVISOR
					|| this.sites.findVisible(user, alert.getSiteId()).isPresent());
	}

	public record VisibleAlert(AlertFacts facts, boolean active) {
	}

}
