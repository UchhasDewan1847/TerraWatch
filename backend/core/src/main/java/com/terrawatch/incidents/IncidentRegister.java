package com.terrawatch.incidents;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The company's record of what went wrong at its sites. */
@Service
public class IncidentRegister {

	private final JdbcClient jdbc;

	private final ApplicationEventPublisher events;

	IncidentRegister(JdbcClient jdbc, ApplicationEventPublisher events) {
		this.jdbc = jdbc;
		this.events = events;
	}

	/**
	 * Saves the incidents, leaving out references that already exist.
	 * @return how many were new
	 */
	@Transactional
	public int addNew(long companyId, long importId, List<NewIncident> incidents) {
		int added = 0;
		for (NewIncident incident : incidents) {
			added += this.jdbc.sql("""
					insert into incident (company_id, import_id, reference, site_id, site_name, occurred_at, type,
					                      lost_days, description)
					values (?, ?, ?, ?, ?, ?, ?, ?, ?)
					on conflict (company_id, reference) do nothing
					""")
				.params(companyId, importId, incident.reference(), incident.site().id(), incident.site().name(),
						incident.occurredAt().atOffset(ZoneOffset.UTC), incident.type().name(), incident.lostDays(),
						incident.description())
				.update();
		}
		return added;
	}

	/** Lets other modules react to a finished import. */
	public void importFinished(long companyId, long importId) {
		this.jdbc.sql("select min(occurred_at) as first, max(occurred_at) as last from incident where import_id = ?")
			.param(importId)
			.query((row) -> {
				OffsetDateTime first = row.getObject("first", OffsetDateTime.class);
				if (first != null) {
					this.events.publishEvent(new IncidentsImported(companyId, first.toInstant(),
							row.getObject("last", OffsetDateTime.class).toInstant()));
				}
			});
	}

	@Transactional(readOnly = true)
	public List<IncidentInfo> findForSite(long siteId, Instant from, Instant to) {
		return this.jdbc.sql("""
				select occurred_at, type, lost_days from incident
				where site_id = ? and occurred_at >= ? and occurred_at < ? order by occurred_at
				""")
			.params(siteId, from.atOffset(ZoneOffset.UTC), to.atOffset(ZoneOffset.UTC))
			.query((row, number) -> new IncidentInfo(row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
					IncidentType.valueOf(row.getString("type")), row.getInt("lost_days")))
			.list();
	}

}
