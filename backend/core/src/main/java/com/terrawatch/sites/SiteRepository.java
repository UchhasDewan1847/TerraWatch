package com.terrawatch.sites;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Queries for users always include the company, so one company can never read another's
 * sites. Only background jobs use the others.
 */
interface SiteRepository extends JpaRepository<Site, Long> {

	@EntityGraph(attributePaths = "contactIds")
	List<Site> findAllByCompanyIdOrderByName(long companyId);

	@EntityGraph(attributePaths = "contactIds")
	@Query("select s from Site s where s.companyId = :companyId and :userId member of s.contactIds order by s.name")
	List<Site> findAllForContact(long companyId, long userId);

	@EntityGraph(attributePaths = "contactIds")
	Optional<Site> findByIdAndCompanyId(long id, long companyId);

	@EntityGraph(attributePaths = "contactIds")
	List<Site> findAllByOrderById();

	boolean existsByCompanyId(long companyId);

	@EntityGraph(attributePaths = "contactIds")
	Optional<Site> findByCompanyIdAndNameIgnoreCase(long companyId, String name);

}
