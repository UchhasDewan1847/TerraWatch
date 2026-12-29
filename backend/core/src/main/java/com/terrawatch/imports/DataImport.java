package com.terrawatch.imports;

import java.time.Instant;

/**
 * One uploaded file.
 * @param alreadyThere rows left out because an earlier import or person added them
 * @param rejected rows with a mistake
 */
record DataImport(long id, long companyId, ImportType type, String fileName, Instant createdAt, int added,
		int alreadyThere, int rejected) {
}
