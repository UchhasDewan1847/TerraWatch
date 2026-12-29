package com.terrawatch.alerts;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.terrawatch.identity.UserDirectory;
import com.terrawatch.identity.UserSummary;
import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.AlertNotification;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.messages.LiveUpdates;
import com.terrawatch.outbox.Outbox;
import com.terrawatch.risk.HeatRiskUpdated;
import com.terrawatch.risk.RiskPeriod;
import com.terrawatch.sites.SiteDeleted;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteInfo;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The rules that open, escalate and close alerts. */
@Service
class AlertService {

	private final AlertRepository alerts;

	private final SiteDirectory sites;

	private final UserDirectory users;

	private final Outbox outbox;

	private final LiveUpdates live;

	private final WorkSafeProperties properties;

	private final Clock clock;

	AlertService(AlertRepository alerts, SiteDirectory sites, UserDirectory users, Outbox outbox,
			LiveUpdates live, WorkSafeProperties properties, Clock clock) {
		this.alerts = alerts;
		this.sites = sites;
		this.users = users;
		this.outbox = outbox;
		this.live = live;
		this.properties = properties;
		this.clock = clock;
	}

	/** Runs in the same transaction that saved the forecast. */
	@EventListener
	@Transactional
	public void onRiskUpdated(HeatRiskUpdated update) {
		Instant now = this.clock.instant();
		Optional<Alert> active = this.alerts.findActiveForUpdate(update.site().id());
		if (active.isPresent()) {
			Alert alert = active.get();
			announce(alert);
			Optional<RiskPeriod> current = update.periods().stream().filter(alert::overlaps).findFirst();
			if (current.isPresent()) {
				AlertFacts before = alert.toFacts();
				boolean raised = alert.update(current.get(), now);
				if (!alert.toFacts().equals(before)) {
					this.outbox.add(Events.ALERT_CHANGED, alert.toFacts());
				}
				// A contact may have been added after everyone else had been told
				boolean newContact = alert.isWaitingForContacts() && nextContact(alert, update.site()).isPresent();
				if (raised || newContact) {
					notifyNext(alert, update.site(), now);
				}
				return;
			}
			alert.close(CloseReason.RISK_PASSED, now);
			// Save now, because only one active alert per site is allowed
			this.alerts.flush();
		}
		update.periods()
			.stream()
			.filter((period) -> !period.startsAt().isAfter(now.plus(this.properties.leadTime())))
			.findFirst()
			.ifPresent((period) -> open(update.site(), period, now));
	}

	private void open(SiteInfo site, RiskPeriod period, Instant now) {
		Alert alert = this.alerts.save(new Alert(site, period, now));
		announce(alert);
		this.outbox.add(Events.ALERT_CHANGED, alert.toFacts());
		notifyNext(alert, site, now);
	}

	@Transactional
	void escalate(long id) {
		Instant now = this.clock.instant();
		// Check again now that the row is locked: someone may just have confirmed
		this.alerts.findForUpdate(id)
			.filter((alert) -> alert.isEscalationDue(now))
			.ifPresent((alert) -> this.sites.find(alert.getSiteId()).ifPresent((site) -> {
				notifyNext(alert, site, now);
				announce(alert);
			}));
	}

	@Transactional
	void closeIfEnded(long id) {
		Instant now = this.clock.instant();
		this.alerts.findForUpdate(id)
			.filter((alert) -> alert.isActive() && !alert.getEndsAt().isAfter(now))
			.ifPresent((alert) -> {
				alert.close((alert.getState() == AlertState.ACKNOWLEDGED) ? CloseReason.CONFIRMED
						: CloseReason.UNCONFIRMED, now);
				announce(alert);
			});
	}

	@EventListener
	@Transactional
	public void onSiteDeleted(SiteDeleted event) {
		this.alerts.findActiveForUpdate(event.siteId())
			.ifPresent((alert) -> {
				alert.close(CloseReason.SITE_DELETED, this.clock.instant());
				announce(alert);
			});
	}

	/** Confirms an alert, or explains why that is not possible. */
	@Transactional
	AcknowledgeResult acknowledge(long id, UserSummary user, HeatLevel seenLevel) {
		Alert alert = this.alerts.findForUpdate(id).orElseThrow();
		if (!alert.isActive()) {
			return new AcknowledgeResult(alert, "This alert has already closed");
		}
		if (!seenLevel.isAtLeast(alert.getLevel())) {
			return new AcknowledgeResult(alert,
					"The risk has risen to %s. Please look again".formatted(alert.getLevel().label().toLowerCase()));
		}
		if (alert.getState() == AlertState.ACKNOWLEDGED) {
			boolean sameUser = alert.getAcknowledgedBy() == user.id();
			return new AcknowledgeResult(alert,
					sameUser ? null : "Already confirmed by " + alert.getAcknowledgedByName());
		}
		alert.acknowledge(user, this.clock.instant());
		announce(alert);
		return new AcknowledgeResult(alert, null);
	}

	/**
	 * Tells open screens to load their alerts again. It says nothing about the alert
	 * itself, so the API stays the only place that decides who may see what.
	 */
	private void announce(Alert alert) {
		this.live.send(AlertTopic.of(alert.getCompanyId()), Map.of("changed", true));
	}

	private void notifyNext(Alert alert, SiteInfo site, Instant now) {
		Optional<UserSummary> next = nextContact(alert, site);
		if (next.isEmpty()) {
			alert.nobodyLeft(now);
			return;
		}
		UserSummary user = next.get();
		alert.notified(user, this.properties.escalateAfter(), now);
		this.outbox.add(Events.ALERT_NOTIFICATION,
				new AlertNotification(alert.getId(), user.fullName(), user.email(),
						alert.getState() == AlertState.ESCALATED, alert.getSiteName(), alert.getTimezone(),
						alert.getLevel(), alert.getPeakHeatIndexC(), alert.getStartsAt(), alert.getEndsAt()));
	}

	/** The first contact, in the site's order, who has not been told yet. */
	private Optional<UserSummary> nextContact(Alert alert, SiteInfo site) {
		Set<Long> alreadyTold = alert.notifiedUserIds();
		return site.contactIds()
			.stream()
			.filter((userId) -> !alreadyTold.contains(userId))
			.flatMap((userId) -> this.users.findInCompany(site.companyId(), List.of(userId)).stream())
			.findFirst();
	}

	/**
	 * @param problem why the alert was not confirmed, or null if it was
	 */
	record AcknowledgeResult(Alert alert, String problem) {
	}

}
