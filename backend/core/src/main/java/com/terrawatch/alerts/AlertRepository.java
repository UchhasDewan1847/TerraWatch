package com.terrawatch.alerts;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * Every change first locks the row. Someone confirming an alert and the job escalating it
 * then take turns, and the second always sees what the first did.
 */
interface AlertRepository extends JpaRepository<Alert, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from Alert a where a.id = :id")
	Optional<Alert> findForUpdate(long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from Alert a where a.siteId = :siteId and a.state <> AlertState.CLOSED")
	Optional<Alert> findActiveForUpdate(long siteId);

	@Query("select a.id from Alert a where a.nextEscalationAt <= :now and a.endsAt > :now")
	List<Long> findIdsToEscalate(Instant now);

	@Query("select a.id from Alert a where a.state <> AlertState.CLOSED and a.endsAt <= :now")
	List<Long> findIdsToClose(Instant now);

	Page<Alert> findAllByCompanyIdAndStateIn(long companyId, Collection<AlertState> states, Pageable pageable);

	Page<Alert> findAllByCompanyIdAndSiteIdInAndStateIn(long companyId, Collection<Long> siteIds,
			Collection<AlertState> states, Pageable pageable);

}
