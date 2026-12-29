package com.terrawatch.identity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface AppUserRepository extends JpaRepository<AppUser, Long> {

	@EntityGraph(attributePaths = "company")
	Optional<AppUser> findByEmail(String email);

	boolean existsByEmail(String email);

	List<AppUser> findAllByCompanyIdOrderByFullName(long companyId);

	List<AppUser> findAllByCompanyIdAndIdIn(long companyId, Collection<Long> ids);

	List<AppUser> findAllByCompanyIdAndEmailIn(long companyId, Collection<String> emails);

}
