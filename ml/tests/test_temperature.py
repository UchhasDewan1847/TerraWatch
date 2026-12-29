from datetime import UTC, datetime

import numpy as np
import pytest

from app import temperature
from app.temperature import HOURS, NotEnoughHistory, predict

START = datetime(2022, 1, 1, tzinfo=UTC)


def weather(days: int, seed: int = 0) -> np.ndarray:
    """Seasons, days and nights, and warm or cold spells that fade within a few days."""
    random = np.random.default_rng(seed)
    spell = np.zeros(days + 2)
    for i in range(1, len(spell)):
        spell[i] = 0.6 * spell[i - 1] + random.normal(0, 2)
    hours = np.arange(days * 24)
    season = 8 * np.sin(2 * np.pi * hours / (365.25 * 24))
    daily = 5 * np.sin(2 * np.pi * (hours - 9) / 24)
    return 20 + season + daily + np.interp(hours / 24, np.arange(len(spell)), spell)


def test_beats_both_simple_guesses():
    result = predict(START, weather(4 * 365).tolist())
    assert result.model_error < 0.9 * result.yesterday_error
    assert result.model_error < result.usual_error
    assert result.test_days == 365
    assert 0.7 < result.inside_range < 0.9
    assert (result.low < result.temperature).all() and (result.temperature < result.high).all()


def test_predicts_only_from_the_past():
    series = weather(800)
    origins = np.array([600 * 24, 700 * 24])
    times = temperature._Times(START, len(series) + HOURS)
    before = temperature._features(series, times, origins)[HOURS:]
    series[700 * 24 + 1 :] = 999  # everything after the second origin
    after = temperature._features(series, times, origins)[HOURS:]
    np.testing.assert_array_equal(before, after)


def test_the_test_year_does_not_influence_the_usual_temperature():
    series = weather(1200)
    times = temperature._Times(START, len(series) + HOURS)
    train, test = np.arange(200, 800) * 24, np.arange(810, 1100) * 24
    before = temperature._usual(series, times, train, test)
    series[801 * 24 + 1 :] = 999
    np.testing.assert_array_equal(before, temperature._usual(series, times, train, test))


def test_accepts_short_gaps_but_not_a_missing_last_day():
    values = weather(3 * 365).tolist()
    values[500:502] = [None, None]
    values[9000:9100] = [None] * 100
    assert not np.isnan(predict(START, values).temperature).any()

    values[-20:] = [None] * 20
    with pytest.raises(NotEnoughHistory, match="last days"):
        predict(START, values)


def test_refuses_a_short_history():
    with pytest.raises(NotEnoughHistory, match="Needs 730 days"):
        predict(START, weather(500).tolist())
