package com.terrawatch.sites;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;

import com.terrawatch.messages.HeatLevel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record SiteRequest(@NotBlank @Size(max = 100) String name,
		@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
		@NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude, @NotBlank String timezone,
		@NotNull HeatLevel alertLevel, @NotNull @Size(max = 10) List<@NotNull Long> contactIds) {

	@AssertTrue(message = "timezone must be a region such as Asia/Dhaka")
	boolean isTimezoneKnown() {
		return this.timezone == null || ZoneId.getAvailableZoneIds().contains(this.timezone);
	}

	@AssertTrue(message = "alertLevel must be CAUTION or higher")
	boolean isAlertLevelUseful() {
		return this.alertLevel != HeatLevel.LOW;
	}

	@AssertTrue(message = "a person can only be listed once as a contact")
	boolean isContactListUnique() {
		return this.contactIds == null || new HashSet<>(this.contactIds).size() == this.contactIds.size();
	}

}
