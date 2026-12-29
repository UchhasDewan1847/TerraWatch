package com.terrawatch.alerts;

import java.time.Instant;

import com.terrawatch.identity.UserSummary;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/** One step in an alert's history. Only ever added, never changed. */
@Entity
class AlertEvent {

	enum Type {

		OPENED, LEVEL_RAISED, NOTIFIED, ESCALATED, NOBODY_LEFT, ACKNOWLEDGED, CLOSED

	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Alert alert;

	@Enumerated(EnumType.STRING)
	private Type type;

	private Long userId;

	private String userName;

	private Instant createdAt;

	protected AlertEvent() {
		// required by JPA
	}

	AlertEvent(Alert alert, Type type, UserSummary user, Instant createdAt) {
		this.alert = alert;
		this.type = type;
		this.userId = (user != null) ? user.id() : null;
		this.userName = (user != null) ? user.fullName() : null;
		this.createdAt = createdAt;
	}

	Type getType() {
		return this.type;
	}

	Long getUserId() {
		return this.userId;
	}

	String getUserName() {
		return this.userName;
	}

	Instant getCreatedAt() {
		return this.createdAt;
	}

}
