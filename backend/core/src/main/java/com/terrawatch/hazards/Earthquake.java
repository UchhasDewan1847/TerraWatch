package com.terrawatch.hazards;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
class Earthquake {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, updatable = false, unique = true)
	private String sourceId;

	private Double magnitude;

	private String place;

	private Double depthKm;

	private double latitude;

	private double longitude;

	@Column(nullable = false)
	private Instant occurredAt;

	@Column(nullable = false)
	private Instant sourceUpdatedAt;

	protected Earthquake() {
		// required by JPA
	}

	Earthquake(EarthquakeReport report) {
		this.sourceId = report.sourceId();
		apply(report);
	}

	/** Copies the source's latest values onto this earthquake. */
	void apply(EarthquakeReport report) {
		this.magnitude = report.magnitude();
		this.place = report.place();
		this.depthKm = report.depthKm();
		this.latitude = report.latitude();
		this.longitude = report.longitude();
		this.occurredAt = report.occurredAt();
		this.sourceUpdatedAt = report.sourceUpdatedAt();
	}

	Long getId() {
		return this.id;
	}

	String getSourceId() {
		return this.sourceId;
	}

	Double getMagnitude() {
		return this.magnitude;
	}

	String getPlace() {
		return this.place;
	}

	Double getDepthKm() {
		return this.depthKm;
	}

	double getLatitude() {
		return this.latitude;
	}

	double getLongitude() {
		return this.longitude;
	}

	Instant getOccurredAt() {
		return this.occurredAt;
	}

	Instant getSourceUpdatedAt() {
		return this.sourceUpdatedAt;
	}

}
