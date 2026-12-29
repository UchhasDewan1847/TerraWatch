package com.terrawatch.alerts;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.terrawatch.audit.Audited;
import com.terrawatch.identity.UserDirectory;
import com.terrawatch.identity.UserSummary;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.Role;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteInfo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** What signed-in users may see and do with alerts. */
@Service
class AlertAccess {

	private static final Set<AlertState> CLOSED = EnumSet.of(AlertState.CLOSED);

	private static final Set<AlertState> ACTIVE = EnumSet.complementOf(EnumSet.of(AlertState.CLOSED));

	private final AlertRepository alerts;

	private final AlertService service;

	private final SiteDirectory sites;

	private final UserDirectory users;

	private final AlertDirectory directory;

	AlertAccess(AlertRepository alerts, AlertService service, SiteDirectory sites, UserDirectory users,
			AlertDirectory directory) {
		this.alerts = alerts;
		this.service = service;
		this.sites = sites;
		this.users = users;
		this.directory = directory;
	}

	@Transactional(readOnly = true)
	Page<AlertResponse> findAll(CurrentUser user, boolean active, Pageable pageable) {
		Set<AlertState> states = active ? ACTIVE : CLOSED;
		if (user.role() != Role.SUPERVISOR) {
			return this.alerts.findAllByCompanyIdAndStateIn(user.companyId(), states, pageable)
				.map(AlertResponse::from);
		}
		List<Long> siteIds = this.sites.findVisible(user).stream().map(SiteInfo::id).toList();
		return this.alerts.findAllByCompanyIdAndSiteIdInAndStateIn(user.companyId(), siteIds, states, pageable)
			.map(AlertResponse::from);
	}

	@Transactional(readOnly = true)
	List<AlertResponse.Event> findEvents(CurrentUser user, long id) {
		return AlertResponse.Event.from(requireVisible(user, id));
	}

	@Transactional
	@Audited(action = "ALERT_ACKNOWLEDGED", target = "#id")
	AlertResponse acknowledge(CurrentUser user, long id, HeatLevel seenLevel) {
		requireVisible(user, id);
		UserSummary person = this.users.findInCompany(user.companyId(), List.of(user.id())).getFirst();
		AlertService.AcknowledgeResult result = this.service.acknowledge(id, person, seenLevel);
		if (result.problem() != null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, result.problem());
		}
		return AlertResponse.from(result.alert());
	}

	private Alert requireVisible(CurrentUser user, long id) {
		return this.directory.findVisibleAlert(user, id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert " + id + " not found"));
	}

}
