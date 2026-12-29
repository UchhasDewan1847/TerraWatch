package com.terrawatch.history;

import java.time.Clock;
import java.time.LocalDate;

import com.terrawatch.audit.Audited;
import com.terrawatch.jobs.JobStarted;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** For platform admins only, see SecurityConfig. */
@RestController
class HistoryAdminController {

	private static final LocalDate EARLIEST = LocalDate.of(2015, 1, 1);

	private final HistoryLoads loads;

	private final Clock clock;

	HistoryAdminController(HistoryLoads loads, Clock clock) {
		this.loads = loads;
		this.clock = clock;
	}

	@PostMapping("/api/v1/admin/history-loads")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Audited(action = "HISTORY_LOAD_STARTED", target = "#result.id()")
	JobStarted load(@Valid @RequestBody LoadRequest request) {
		LocalDate yesterday = LocalDate.now(this.clock).minusDays(1);
		LocalDate to = (request.to() != null) ? request.to() : yesterday;
		if (request.from().isBefore(EARLIEST) || to.isAfter(yesterday) || request.from().isAfter(to)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Choose days from " + EARLIEST + " to " + yesterday);
		}
		return new JobStarted(this.loads.start(request.from(), to));
	}

	/**
	 * @param to empty means yesterday
	 */
	record LoadRequest(@NotNull LocalDate from, LocalDate to) {
	}

}
