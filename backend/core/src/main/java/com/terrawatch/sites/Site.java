package com.terrawatch.sites;

import java.util.ArrayList;
import java.util.List;

import com.terrawatch.messages.HeatLevel;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;

@Entity
class Site {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private long companyId;

	private String name;

	private double latitude;

	private double longitude;

	private String timezone;

	/** Alert when the heat reaches this level. */
	@Enumerated(EnumType.STRING)
	private HeatLevel alertLevel;

	/** Who to notify, first contact first. Ids only, because users belong to identity. */
	@ElementCollection
	@CollectionTable(name = "site_contact", joinColumns = @JoinColumn(name = "site_id"))
	@OrderColumn(name = "escalation_order")
	@Column(name = "user_id")
	private List<Long> contactIds = new ArrayList<>();

	protected Site() {
		// required by JPA
	}

	Site(long companyId, SiteRequest request) {
		this.companyId = companyId;
		apply(request);
	}

	void apply(SiteRequest request) {
		this.name = request.name().strip();
		this.latitude = request.latitude();
		this.longitude = request.longitude();
		this.timezone = request.timezone();
		this.alertLevel = request.alertLevel();
		if (!this.contactIds.equals(request.contactIds())) {
			this.contactIds.clear();
			this.contactIds.addAll(request.contactIds());
		}
	}

	SiteInfo toInfo() {
		return new SiteInfo(this.id, this.companyId, this.name, this.latitude, this.longitude, this.timezone,
				this.alertLevel, List.copyOf(this.contactIds));
	}

	Long getId() {
		return this.id;
	}

	String getName() {
		return this.name;
	}

	double getLatitude() {
		return this.latitude;
	}

	double getLongitude() {
		return this.longitude;
	}

	String getTimezone() {
		return this.timezone;
	}

	HeatLevel getAlertLevel() {
		return this.alertLevel;
	}

	List<Long> getContactIds() {
		return this.contactIds;
	}

}
