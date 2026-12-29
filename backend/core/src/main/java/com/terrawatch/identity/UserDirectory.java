package com.terrawatch.identity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.terrawatch.security.CurrentUser;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask about users. */
@Service
@Transactional(readOnly = true)
public class UserDirectory {

	private final AppUserRepository users;

	UserDirectory(AppUserRepository users) {
		this.users = users;
	}

	/** Finds the given users, leaving out any who belong to another company. */
	public List<UserSummary> findInCompany(long companyId, Collection<Long> userIds) {
		return this.users.findAllByCompanyIdAndIdIn(companyId, userIds).stream().map(AppUser::toSummary).toList();
	}

	public List<UserSummary> findInCompanyByEmail(long companyId, Collection<String> emails) {
		return this.users.findAllByCompanyIdAndEmailIn(companyId, emails.stream().map(Emails::normalize).toList())
			.stream()
			.map(AppUser::toSummary)
			.toList();
	}

	public Optional<CurrentUser> findByEmail(String email) {
		return this.users.findByEmail(Emails.normalize(email))
			.map((user) -> new CurrentUser(user.getId(), user.getCompany().getId(), user.getRole()));
	}

}
