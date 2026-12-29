package com.terrawatch.hazards;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import org.springframework.data.jpa.domain.Specification;

/** Turns search filters into database conditions. */
final class EarthquakeSpecifications {

	private static final double EARTH_RADIUS_KM = 6371.0;

	// Slightly less than the real 111.2, so the latitude band is never too narrow
	private static final double KM_PER_DEGREE = 111.0;

	private EarthquakeSpecifications() {
	}

	static Specification<Earthquake> matching(EarthquakeSearch search) {
		return (root, query, cb) -> {
			List<Predicate> conditions = new ArrayList<>();
			if (search.minMagnitude() != null) {
				conditions.add(cb.greaterThanOrEqualTo(root.get("magnitude"), search.minMagnitude()));
			}
			if (search.from() != null) {
				conditions.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), search.from()));
			}
			if (search.to() != null) {
				conditions.add(cb.lessThan(root.get("occurredAt"), search.to()));
			}
			if (search.hasArea()) {
				// A cheap check first, which can use the latitude index
				double band = search.radiusKm() / KM_PER_DEGREE;
				conditions
					.add(cb.between(root.get("latitude"), search.latitude() - band, search.latitude() + band));
				conditions.add(cb.lessThanOrEqualTo(distanceKm(root, cb, search), search.radiusKm()));
			}
			return cb.and(conditions.toArray(Predicate[]::new));
		};
	}

	/** The haversine formula: distance between two points along the Earth's surface. */
	private static Expression<Double> distanceKm(Root<Earthquake> root, CriteriaBuilder cb, EarthquakeSearch search) {
		Expression<Double> latitude = radians(cb, root.get("latitude"));
		Expression<Double> longitude = radians(cb, root.get("longitude"));
		double fromLatitude = Math.toRadians(search.latitude());
		double fromLongitude = Math.toRadians(search.longitude());

		Expression<Double> latitudePart = sinHalfSquared(cb, cb.diff(latitude, fromLatitude));
		Expression<Double> longitudePart = sinHalfSquared(cb, cb.diff(longitude, fromLongitude));
		Expression<Double> cosines = cb.prod(cb.function("cos", Double.class, latitude), Math.cos(fromLatitude));
		Expression<Double> haversine = cb.sum(latitudePart, cb.prod(cosines, longitudePart));

		// Rounding can push the value just above 1, which asin does not accept
		Expression<Double> capped = cb.function("least", Double.class, cb.literal(1.0), haversine);
		Expression<Double> angle = cb.function("asin", Double.class, cb.function("sqrt", Double.class, capped));
		return cb.prod(angle, 2 * EARTH_RADIUS_KM);
	}

	private static Expression<Double> sinHalfSquared(CriteriaBuilder cb, Expression<Double> angle) {
		Expression<Double> sine = cb.function("sin", Double.class, cb.prod(angle, 0.5));
		return cb.prod(sine, sine);
	}

	private static Expression<Double> radians(CriteriaBuilder cb, Expression<Double> degrees) {
		return cb.function("radians", Double.class, degrees);
	}

}
