package com.terrawatch.alerts;

import java.util.List;

import com.terrawatch.messages.HeatLevel;
import com.terrawatch.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alerts")
class AlertController {

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "openedAt", "id");

	private final AlertAccess access;

	AlertController(AlertAccess access) {
		this.access = access;
	}

	@GetMapping
	PagedModel<AlertResponse> list(CurrentUser user, @RequestParam(defaultValue = "true") boolean active,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return new PagedModel<>(this.access.findAll(user, active, PageRequest.of(page, size, NEWEST_FIRST)));
	}

	@GetMapping("/{id}/events")
	List<AlertResponse.Event> events(CurrentUser user, @PathVariable long id) {
		return this.access.findEvents(user, id);
	}

	@PostMapping("/{id}/acknowledge")
	AlertResponse acknowledge(CurrentUser user, @PathVariable long id,
			@Valid @RequestBody AcknowledgeRequest request) {
		return this.access.acknowledge(user, id, request.level());
	}

	/**
	 * @param level the level the person saw on screen, so nobody confirms an old picture
	 */
	record AcknowledgeRequest(@NotNull HeatLevel level) {
	}

}
