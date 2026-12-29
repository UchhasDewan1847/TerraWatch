package com.terrawatch.jobs;

import java.util.List;

import com.terrawatch.audit.Audited;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For platform admins only, see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/jobs")
class JobAdminController {

	private final JobRunner jobs;

	JobAdminController(JobRunner jobs) {
		this.jobs = jobs;
	}

	@GetMapping
	List<JobRun> recent() {
		return this.jobs.findRecent();
	}

	@PostMapping("/{id}/restart")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Audited(action = "JOB_RESTARTED", target = "#result.id()")
	JobStarted restart(@PathVariable long id) {
		return new JobStarted(this.jobs.restart(id));
	}

}
