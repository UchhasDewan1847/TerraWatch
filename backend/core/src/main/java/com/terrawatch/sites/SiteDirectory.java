package com.terrawatch.sites;

import java.util.List;
import java.util.Optional;

import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.Role;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask about sites. */
@Service
@Transactional(readOnly = true)
public class SiteDirectory {

	private final SiteRepository sites;

	SiteDirectory(SiteRepository sites) {
		this.sites = sites;
	}

	/** Every site of every company. Only for background jobs, never for a user's request. */
	public List<SiteInfo> findAll() {
		return this.sites.findAllByOrderById().stream().map(Site::toInfo).toList();
	}

	public Optional<SiteInfo> find(long id) {
		return this.sites.findById(id).map(Site::toInfo);
	}

	public Optional<SiteInfo> findByName(long companyId, String name) {
		return this.sites.findByCompanyIdAndNameIgnoreCase(companyId, name).map(Site::toInfo);
	}

	/** Supervisors see the sites they are a contact for. Everyone else sees them all. */
	public List<SiteInfo> findVisible(CurrentUser user) {
		return visibleTo(user).stream().map(Site::toInfo).toList();
	}

	/** Finds a site only if this user may see it. */
	public Optional<SiteInfo> findVisible(CurrentUser user, long id) {
		return visibleTo(user, id).map(Site::toInfo);
	}

	List<Site> visibleTo(CurrentUser user) {
		return (user.role() == Role.SUPERVISOR) ? this.sites.findAllForContact(user.companyId(), user.id())
				: this.sites.findAllByCompanyIdOrderByName(user.companyId());
	}

	Optional<Site> visibleTo(CurrentUser user, long id) {
		return this.sites.findByIdAndCompanyId(id, user.companyId())
			.filter((site) -> user.role() != Role.SUPERVISOR || site.getContactIds().contains(user.id()));
	}

}
