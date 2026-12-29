package com.terrawatch.reports;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

import com.terrawatch.audit.Audited;
import com.terrawatch.jobs.JobStarted;
import com.terrawatch.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class ReportController {

	private static final String CAN_READ = "hasAnyRole('SAFETY_MANAGER', 'COMPANY_ADMIN')";

	private static final YearMonth EARLIEST = YearMonth.of(2000, 1);

	private final ReportRepository reports;

	private final ReportRuns runs;

	private final Clock clock;

	ReportController(ReportRepository reports, ReportRuns runs, Clock clock) {
		this.reports = reports;
		this.runs = runs;
		this.clock = clock;
	}

	/** The months that have a report, newest first. */
	@GetMapping("/api/v1/reports")
	@PreAuthorize(CAN_READ)
	List<YearMonth> months(CurrentUser user) {
		return this.reports.findMonths(user.companyId()).stream().map(YearMonth::from).toList();
	}

	@GetMapping("/api/v1/reports/{month}")
	@PreAuthorize(CAN_READ)
	ReportResponse report(CurrentUser user, @PathVariable YearMonth month) {
		OffsetDateTime calculatedAt = this.reports.findCalculatedAt(user.companyId(), month.atDay(1));
		if (calculatedAt == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no report for " + month);
		}
		return new ReportResponse(month, calculatedAt.toInstant(),
				this.reports.find(user.companyId(), month.atDay(1)));
	}

	/** For platform admins only, see SecurityConfig. */
	@PostMapping("/api/v1/admin/reports")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Audited(action = "REPORT_STARTED", target = "#result.id()")
	JobStarted start(@Valid @RequestBody StartRequest request) {
		YearMonth now = YearMonth.now(this.clock);
		YearMonth to = (request.to() != null) ? request.to() : now;
		if (request.from().isBefore(EARLIEST) || to.isAfter(now) || request.from().isAfter(to)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Choose months from " + EARLIEST + " to " + now);
		}
		return new JobStarted(this.runs.start(request.from(), to, null));
	}

	record ReportResponse(YearMonth month, Instant calculatedAt, List<SiteReport> sites) {
	}

	/**
	 * @param to empty means the current month
	 */
	record StartRequest(@NotNull YearMonth from, YearMonth to) {
	}

}
