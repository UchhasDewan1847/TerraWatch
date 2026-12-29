package com.terrawatch.sites;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.terrawatch.identity.UserDirectory;
import com.terrawatch.identity.UserSummary;
import com.terrawatch.messages.HeatLevel;
import jakarta.validation.ValidationException;
import jakarta.validation.Validator;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Adds many sites at once, with the same rules as the form on the Sites page. */
@Service
public class SiteImporter {

	private final SiteRepository sites;

	private final UserDirectory users;

	private final Validator validator;

	private final ApplicationEventPublisher events;

	SiteImporter(SiteRepository sites, UserDirectory users, Validator validator, ApplicationEventPublisher events) {
		this.sites = sites;
		this.users = users;
		this.validator = validator;
		this.events = events;
	}

	/**
	 * Checks one site without saving it. Not transactional on purpose: an exception
	 * leaving a transactional method would undo the caller's work too.
	 * @throws ValidationException with a reason the user can understand
	 */
	public CheckedSite check(long companyId, String name, Double latitude, Double longitude, String timezone,
			HeatLevel alertLevel, List<String> contactEmails) {
		SiteRequest request = new SiteRequest(name, latitude, longitude, timezone, alertLevel,
				findContacts(companyId, contactEmails));
		String problems = this.validator.validate(request)
			.stream()
			.map((problem) -> problem.getMessage().startsWith("must") ? problem.getPropertyPath() + " " + problem.getMessage()
					: problem.getMessage())
			.sorted()
			.collect(Collectors.joining(", "));
		if (!problems.isEmpty()) {
			throw new ValidationException(problems);
		}
		return new CheckedSite(request);
	}

	/**
	 * Saves the sites, leaving out names that already exist.
	 * @return how many were new
	 */
	@Transactional
	public int addNew(long companyId, List<CheckedSite> checked) {
		List<Long> added = new ArrayList<>();
		for (CheckedSite site : checked) {
			if (this.sites.findByCompanyIdAndNameIgnoreCase(companyId, site.request.name().strip()).isEmpty()) {
				added.add(this.sites.save(new Site(companyId, site.request)).getId());
			}
		}
		if (!added.isEmpty()) {
			this.events.publishEvent(new SitesImported(added));
		}
		return added.size();
	}

	private List<Long> findContacts(long companyId, List<String> emails) {
		if (emails.isEmpty()) {
			return List.of();
		}
		Map<String, Long> ids = this.users.findInCompanyByEmail(companyId, emails)
			.stream()
			.collect(Collectors.toMap(UserSummary::email, UserSummary::id));
		return emails.stream().map((email) -> {
			Long id = ids.get(email.strip().toLowerCase(Locale.ROOT));
			if (id == null) {
				throw new ValidationException("nobody in your team has the email " + email);
			}
			return id;
		}).toList();
	}

	/** A site that has passed every check. Only this class can create one. */
	public static final class CheckedSite {

		private final SiteRequest request;

		private CheckedSite(SiteRequest request) {
			this.request = request;
		}

	}

}
