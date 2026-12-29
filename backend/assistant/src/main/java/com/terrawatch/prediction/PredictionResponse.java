package com.terrawatch.prediction;

import java.util.List;

import com.terrawatch.ml.TemperaturePrediction;

/**
 * @param problem why there is no prediction
 * @param test the score in the test year
 * @param real the score of the last 30 days, or nothing until the first day has passed
 */
record PredictionResponse(List<TemperaturePrediction.Hour> hours, String problem, TemperaturePrediction.Score test,
		RealScore real) {

	static final PredictionResponse NONE = new PredictionResponse(List.of(), null, null, null);

	static PredictionResponse of(PredictionRepository.Run run, RealScore real) {
		return new PredictionResponse(run.hours(), run.problem(), run.score(), real);
	}

	record RealScore(int hours, double model, double yesterday) {
	}

}
