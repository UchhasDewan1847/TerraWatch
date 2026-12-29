"""Predicts the temperature of the next 24 hours from past temperatures alone.

The model is always compared with two simple guesses. If it cannot beat them, it is not
worth its extra complexity.
"""

from dataclasses import dataclass
from datetime import datetime, timedelta

import numpy as np
from sklearn.ensemble import HistGradientBoostingRegressor

HOURS = 24
WEEK = 7 * 24
YEAR = 365 * 24
TEST_DAYS = 365
MIN_TRAINING_DAYS = 365


class NotEnoughHistory(Exception):
    pass


@dataclass
class Prediction:
    temperature: np.ndarray
    low: np.ndarray
    high: np.ndarray
    yesterday: np.ndarray
    test_days: int
    # Average error in degrees over the test days
    model_error: float
    yesterday_error: float
    usual_error: float
    inside_range: float


def predict(start: datetime, values: list[float | None]) -> Prediction:
    """Predicts the 24 hours after the last value. `start` is the time of the first value (UTC)."""
    series = _fill_short_gaps(np.array(values, dtype=float))
    times = _Times(start, len(series) + HOURS)

    # One example per day, always seen from the same hour as the real prediction.
    # Every origin is the last known hour, so an example only uses what was known then.
    last = len(series) - 1
    origins = np.arange(last, WEEK, -HOURS)[::-1]
    past = origins[origins + HOURS <= last]
    if len(past) < MIN_TRAINING_DAYS + TEST_DAYS:
        raise NotEnoughHistory(f"Needs {MIN_TRAINING_DAYS + TEST_DAYS} days, but there are {len(past)}")

    train, test = past[:-TEST_DAYS], past[-TEST_DAYS:]
    # Split the test year in two halves of alternating weeks: one sets the width of the
    # range, the other checks it. A range checked on its own data would look too good.
    actual = _targets(series, test)
    model = _fit(series, times, train)
    guess = _apply(model, series, times, test)
    known = ~np.isnan(actual) & ~np.isnan(guess)
    if known.mean() < 0.9:
        raise NotEnoughHistory("Too many hours are missing in the last year")
    errors = actual - guess
    calibrate = (np.arange(len(test)) // 7) % 2 == 0
    low, high = np.nanquantile(errors[calibrate], [0.1, 0.9], axis=0)
    checked = errors[~calibrate]
    inside = ((checked >= low) & (checked <= high))[known[~calibrate]].mean()

    yesterday = _targets(series, test - HOURS)
    usual = _usual(series, times, train, test)

    # The score belongs to the model above. For the real prediction we train again, so
    # that it also learns from the most recent year.
    final = _fit(series, times, past)
    now = np.array([last])
    temperature = _apply(final, series, times, now)[0]
    if np.isnan(temperature).any():
        raise NotEnoughHistory("The last days are incomplete")
    return Prediction(
        temperature=temperature,
        low=temperature + low,
        high=temperature + high,
        yesterday=_targets(series, now - HOURS)[0],
        test_days=len(test),
        model_error=_mean_error(actual, guess, known),
        yesterday_error=_mean_error(actual, yesterday, known),
        usual_error=_mean_error(actual, usual, known),
        inside_range=float(inside),
    )


class _Times:
    """Hour of the day and day of the year for every position in the series."""

    def __init__(self, start: datetime, count: int):
        stamps = [start + timedelta(hours=i) for i in range(count)]
        self.hour = np.array([t.hour for t in stamps])
        self.day = np.array([t.timetuple().tm_yday for t in stamps])


def _fill_short_gaps(series: np.ndarray, longest: int = 3) -> np.ndarray:
    """Draws a straight line across gaps of a few hours. Longer gaps stay unknown."""
    missing = np.isnan(series)
    if missing.all():
        raise NotEnoughHistory("There are no values")
    position = np.arange(len(series))
    filled = np.interp(position, position[~missing], series[~missing])
    result = series.copy()
    begin = None
    for i, gap in enumerate(np.append(missing, False)):
        if gap and begin is None:
            begin = i
        elif not gap and begin is not None:
            if i - begin <= longest and begin > 0 and i < len(series):
                result[begin:i] = filled[begin:i]
            begin = None
    return result


def _targets(series: np.ndarray, origins: np.ndarray) -> np.ndarray:
    """The 24 values after each origin: one row per day, one column per hour."""
    return series[origins[:, None] + np.arange(1, HOURS + 1)]


def _features(series: np.ndarray, times: _Times, origins: np.ndarray) -> np.ndarray:
    ahead = np.tile(np.arange(1, HOURS + 1), len(origins))
    origin = np.repeat(origins, HOURS)
    target = origin + ahead

    def mean(first: int, count: int) -> np.ndarray:
        window = series[origins[:, None] - first - np.arange(count)]
        return np.repeat(window.mean(axis=1), HOURS)

    hour = times.hour[target] / 24 * 2 * np.pi
    day = times.day[target] / 365.25 * 2 * np.pi
    today, before = mean(0, HOURS), mean(HOURS, HOURS)
    return np.column_stack([
        ahead,
        series[target - HOURS] - today,
        series[target - 2 * HOURS] - before,
        series[target - WEEK] - today,
        series[origin] - series[origin - HOURS],  # warmer or colder than a day ago
        today - before,
        today - mean(0, WEEK),
        today,
        np.sin(hour), np.cos(hour), np.sin(day), np.cos(day),
    ])  # fmt: skip


def _fit(series: np.ndarray, times: _Times, origins: np.ndarray) -> HistGradientBoostingRegressor:
    """Learns the difference to the same hour yesterday, which is easier than the temperature itself."""
    features = _features(series, times, origins)
    change = (_targets(series, origins) - _targets(series, origins - HOURS)).ravel()
    known = ~np.isnan(change)
    model = HistGradientBoostingRegressor(
        loss="absolute_error", max_iter=250, learning_rate=0.05, max_leaf_nodes=15, min_samples_leaf=100,
        l2_regularization=1.0, early_stopping=False, random_state=0,
    )  # fmt: skip
    return model.fit(features[known], change[known])


def _apply(model, series: np.ndarray, times: _Times, origins: np.ndarray) -> np.ndarray:
    change = model.predict(_features(series, times, origins)).reshape(-1, HOURS)
    return _targets(series, origins - HOURS) + change


def _usual(series: np.ndarray, times: _Times, train: np.ndarray, test: np.ndarray) -> np.ndarray:
    """The average for this hour and time of year, from the training years only."""
    until = train[-1] + HOURS + 1
    values, hour, day = series[:until], times.hour[:until], times.day[:until]
    table = np.full((367, HOURS), np.nan)
    for d in range(1, 367):
        distance = np.abs(day - d)
        near = np.minimum(distance, 366 - distance) <= 7
        for h in range(HOURS):
            table[d, h] = np.nanmean(values[near & (hour == h)])
    target = test[:, None] + np.arange(1, HOURS + 1)
    return table[times.day[target], times.hour[target]]


def _mean_error(actual: np.ndarray, guess: np.ndarray, known: np.ndarray) -> float:
    return float(np.nanmean(np.abs(actual - guess)[known]))
