package com.terrawatch.identity;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	@EntityGraph(attributePaths = "user.company")
	Optional<RefreshToken> findByTokenHash(String tokenHash);

	/** Returns 1 for the single caller that used the token up, and 0 for anyone later. */
	@Modifying
	@Query("delete from RefreshToken t where t.tokenHash = :tokenHash")
	int consume(String tokenHash);

	@Modifying
	@Query("delete from RefreshToken t where t.expiresAt < :time")
	int deleteExpiredBefore(Instant time);

}
