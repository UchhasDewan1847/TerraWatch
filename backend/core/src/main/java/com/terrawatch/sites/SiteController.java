package com.terrawatch.sites;

import java.util.List;

import com.terrawatch.security.CurrentUser;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sites")
class SiteController {

	private static final String CAN_MANAGE = "hasAnyRole('SAFETY_MANAGER', 'COMPANY_ADMIN')";

	private final SiteService service;

	SiteController(SiteService service) {
		this.service = service;
	}

	@GetMapping
	List<SiteResponse> list(CurrentUser user) {
		return this.service.findAll(user);
	}

	@GetMapping("/{id}")
	SiteResponse get(CurrentUser user, @PathVariable long id) {
		return this.service.find(user, id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize(CAN_MANAGE)
	SiteResponse create(CurrentUser user, @Valid @RequestBody SiteRequest request) {
		return this.service.create(user, request);
	}

	@PutMapping("/{id}")
	@PreAuthorize(CAN_MANAGE)
	SiteResponse update(CurrentUser user, @PathVariable long id, @Valid @RequestBody SiteRequest request) {
		return this.service.update(user, id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize(CAN_MANAGE)
	void delete(CurrentUser user, @PathVariable long id) {
		this.service.delete(user, id);
	}

}
