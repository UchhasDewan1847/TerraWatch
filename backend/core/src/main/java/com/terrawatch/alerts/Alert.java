package com.terrawatch.alerts;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.terrawatch.identity.UserSummary;
import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.risk.RiskPeriod;
import com.terrawatch.sites.SiteInfo;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Version;

/**
 * A heat alert for one site. The state only changes through the methods below, so an
 * alert cannot end up in an impossible state.
 */
@Entity
class Alert {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private long companyId;

	private long siteId;

	private String siteName;

	private String timezone;

	@Enumerated(EnumType.STRING)
	private AlertState state;

	@Enumerated(EnumType.STRING)
	private HeatLevel level;

	@Column(name = "peak_heat_index_c")
	private double peakHeatIndexC;

	private Instant startsAt;

	private Instant endsAt;

	private Instant openedAt;

	/** Everyone is told again when the risk rises. This is when that last began. */
	private Instant roundStartedAt;

	private Instant nextEscalationAt;

	private Long acknowledgedBy;

	private String acknowledgedByName;

	private Instant acknowledgedAt;

	@Enumerated(EnumType.STRING)
	private CloseReason closeReason;

	/** A safety net: a change based on outdated data fails instead of overwriting. */
	@Version
	private long version;

	@OneToMany(mappedBy = "alert", cascade = CascadeType.PERSIST)
	@OrderBy("id")
	private List<AlertEvent> events = new ArrayList<>();

	protected Alert() {
		// required by JPA
	}

	Alert(SiteInfo site, RiskPeriod period, Instant now) {
		this.companyId = site.companyId();
		this.siteId = site.id();
		this.siteName = site.name();
		this.timezone = site.timezone();
		this.state = AlertState.OPEN;
		this.level = period.peakLevel();
		this.peakHeatIndexC = period.peakHeatIndexC();
		this.startsAt = period.startsAt();
		this.endsAt = period.endsAt();
		this.openedAt = now;
		this.roundStartedAt = now;
		addEvent(AlertEvent.Type.OPENED, null, now);
	}

	boolean overlaps(RiskPeriod period) {
		return !period.startsAt().isAfter(this.endsAt) && !period.endsAt().isBefore(this.startsAt);
	}

	/**
	 * Takes over a newer forecast.
	 * @return true if the risk rose, which means people must be told again
	 */
	boolean update(RiskPeriod period, Instant now) {
		if (period.startsAt().isBefore(this.startsAt)) {
			this.startsAt = period.startsAt();
		}
		this.endsAt = period.endsAt();
		this.peakHeatIndexC = Math.max(this.peakHeatIndexC, period.peakHeatIndexC());
		if (this.level.isAtLeast(period.peakLevel())) {
			return false;
		}
		this.level = period.peakLevel();
		this.roundStartedAt = now;
		this.acknowledgedBy = null;
		this.acknowledgedByName = null;
		this.acknowledgedAt = null;
		this.state = AlertState.OPEN;
		addEvent(AlertEvent.Type.LEVEL_RAISED, null, now);
		return true;
	}

	/** Who has already been told since the last time the risk rose. */
	Set<Long> notifiedUserIds() {
		return this.events.stream()
			.filter((event) -> event.getType() == AlertEvent.Type.NOTIFIED
					|| event.getType() == AlertEvent.Type.ESCALATED)
			.filter((event) -> !event.getCreatedAt().isBefore(this.roundStartedAt))
			.map(AlertEvent::getUserId)
			.collect(Collectors.toSet());
	}

	void notified(UserSummary user, Duration escalateAfter, Instant now) {
		boolean first = this.state == AlertState.OPEN;
		this.state = first ? AlertState.NOTIFIED : AlertState.ESCALATED;
		this.nextEscalationAt = now.plus(escalateAfter);
		addEvent(first ? AlertEvent.Type.NOTIFIED : AlertEvent.Type.ESCALATED, user, now);
	}

	void nobodyLeft(Instant now) {
		this.nextEscalationAt = null;
		addEvent(AlertEvent.Type.NOBODY_LEFT, null, now);
	}

	void acknowledge(UserSummary user, Instant now) {
		this.state = AlertState.ACKNOWLEDGED;
		this.nextEscalationAt = null;
		this.acknowledgedBy = user.id();
		this.acknowledgedByName = user.fullName();
		this.acknowledgedAt = now;
		addEvent(AlertEvent.Type.ACKNOWLEDGED, user, now);
	}

	void close(CloseReason reason, Instant now) {
		this.state = AlertState.CLOSED;
		this.nextEscalationAt = null;
		this.closeReason = reason;
		addEvent(AlertEvent.Type.CLOSED, null, now);
	}

	boolean isEscalationDue(Instant now) {
		return this.nextEscalationAt != null && !this.nextEscalationAt.isAfter(now);
	}

	/** Nobody has confirmed, and there was nobody left to tell. */
	boolean isWaitingForContacts() {
		return isActive() && this.state != AlertState.ACKNOWLEDGED && this.nextEscalationAt == null;
	}

	boolean isActive() {
		return this.state != AlertState.CLOSED;
	}

	private void addEvent(AlertEvent.Type type, UserSummary user, Instant now) {
		this.events.add(new AlertEvent(this, type, user, now));
	}

	Long getId() {
		return this.id;
	}

	long getCompanyId() {
		return this.companyId;
	}

	long getSiteId() {
		return this.siteId;
	}

	String getSiteName() {
		return this.siteName;
	}

	String getTimezone() {
		return this.timezone;
	}

	AlertState getState() {
		return this.state;
	}

	HeatLevel getLevel() {
		return this.level;
	}

	double getPeakHeatIndexC() {
		return this.peakHeatIndexC;
	}

	Instant getStartsAt() {
		return this.startsAt;
	}

	Instant getEndsAt() {
		return this.endsAt;
	}

	Long getAcknowledgedBy() {
		return this.acknowledgedBy;
	}

	String getAcknowledgedByName() {
		return this.acknowledgedByName;
	}

	Instant getAcknowledgedAt() {
		return this.acknowledgedAt;
	}

	CloseReason getCloseReason() {
		return this.closeReason;
	}

	List<AlertEvent> getEvents() {
		return this.events;
	}

	/** What the alert says, for other services. */
	AlertFacts toFacts() {
		return new AlertFacts(this.id, this.companyId, this.level, Math.round(this.peakHeatIndexC), this.startsAt,
				this.endsAt, this.timezone);
	}

}
