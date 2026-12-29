package com.terrawatch.sites;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.terrawatch.audit.Audited;
import com.terrawatch.identity.UserDirectory;
import com.terrawatch.identity.UserSummary;
import com.terrawatch.security.CurrentUser;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class SiteService {

	private final SiteRepository sites;

	private final SiteDirectory directory;

	private final UserDirectory users;

	private final ApplicationEventPublisher events;

	SiteService(SiteRepository sites, SiteDirectory directory, UserDirectory users, ApplicationEventPublisher events) {
		this.sites = sites;
		this.directory = directory;
		this.users = users;
		this.events = events;
	}

	@Transactional(readOnly = true)
	List<SiteResponse> findAll(CurrentUser user) {
		return toResponses(user, this.directory.visibleTo(user));
	}

	@Transactional(readOnly = true)
	SiteResponse find(CurrentUser user, long id) {
		return toResponse(user, load(user, id));
	}

	@Transactional
	@Audited(action = "SITE_CREATED", target = "#result.id()")
	SiteResponse create(CurrentUser user, SiteRequest request) {
		requireContactsInCompany(user, request);
		requireUnusedName(user, request, null);
		Site site = this.sites.save(new Site(user.companyId(), request));
		this.events.publishEvent(new SiteSaved(site.getId()));
		return toResponse(user, site);
	}

	@Transactional
	@Audited(action = "SITE_UPDATED", target = "#id")
	SiteResponse update(CurrentUser user, long id, SiteRequest request) {
		Site site = load(user, id);
		requireContactsInCompany(user, request);
		requireUnusedName(user, request, id);
		site.apply(request);
		this.events.publishEvent(new SiteSaved(id));
		return toResponse(user, site);
	}

	@Transactional
	@Audited(action = "SITE_DELETED", target = "#id")
	void delete(CurrentUser user, long id) {
		this.sites.delete(load(user, id));
		this.events.publishEvent(new SiteDeleted(id));
	}

	/** Answers "not found" for other companies' sites, so it never confirms they exist. */
	private Site load(CurrentUser user, long id) {
		return this.directory.visibleTo(user, id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Site " + id + " not found"));
	}

	private void requireContactsInCompany(CurrentUser user, SiteRequest request) {
		int found = this.users.findInCompany(user.companyId(), request.contactIds()).size();
		if (found != request.contactIds().size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every contact must be a user in your company");
		}
	}

	private void requireUnusedName(CurrentUser user, SiteRequest request, Long ownId) {
		this.sites.findByCompanyIdAndNameIgnoreCase(user.companyId(), request.name().strip())
			.filter((other) -> !other.getId().equals(ownId))
			.ifPresent((other) -> {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a site with this name");
			});
	}

	private SiteResponse toResponse(CurrentUser user, Site site) {
		return toResponses(user, List.of(site)).getFirst();
	}

	/** Loads all the contacts with one query, however many sites there are. */
	private List<SiteResponse> toResponses(CurrentUser user, List<Site> found) {
		Set<Long> ids = found.stream().flatMap((site) -> site.getContactIds().stream()).collect(Collectors.toSet());
		Map<Long, UserSummary> contacts = this.users.findInCompany(user.companyId(), ids)
			.stream()
			.collect(Collectors.toMap(UserSummary::id, Function.identity()));
		return found.stream()
			.map((site) -> new SiteResponse(site.getId(), site.getName(), site.getLatitude(), site.getLongitude(),
					site.getTimezone(), site.getAlertLevel(),
					site.getContactIds().stream().map(contacts::get).filter(Objects::nonNull).toList()))
			.toList();
	}

}
