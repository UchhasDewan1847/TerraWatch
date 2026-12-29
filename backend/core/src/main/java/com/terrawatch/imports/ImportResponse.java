package com.terrawatch.imports;

import java.time.Instant;

import com.terrawatch.jobs.JobRun;

record ImportResponse(long id, ImportType type, String fileName, Instant createdAt, JobRun.Status status, int added,
		int alreadyThere, int rejected) {
}
