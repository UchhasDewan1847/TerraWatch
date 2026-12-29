package com.terrawatch.hazards;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface EarthquakeRepository extends JpaRepository<Earthquake, Long>, JpaSpecificationExecutor<Earthquake> {

	List<Earthquake> findAllBySourceIdIn(Collection<String> sourceIds);

}
