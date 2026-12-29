package com.terrawatch.hazards;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/earthquakes")
class EarthquakeController {

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "occurredAt", "id");

	private final EarthquakeService service;

	EarthquakeController(EarthquakeService service) {
		this.service = service;
	}

	@GetMapping
	PagedModel<EarthquakeResponse> search(@Valid @ModelAttribute EarthquakeSearch search,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return new PagedModel<>(
				this.service.search(search, PageRequest.of(page, size, NEWEST_FIRST)).map(EarthquakeResponse::from));
	}

	@GetMapping("/{id}")
	EarthquakeResponse get(@PathVariable long id) {
		return this.service.findById(id)
			.map(EarthquakeResponse::from)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Earthquake " + id + " not found"));
	}

}
