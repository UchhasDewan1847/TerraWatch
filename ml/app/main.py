"""The web API. Only the TerraWatch backend calls it, so it has no login of its own."""

from datetime import UTC, datetime, timedelta
from functools import cache
from threading import Lock
from typing import Annotated, Literal

from fastapi import FastAPI, HTTPException
from pydantic import AwareDatetime, BaseModel, Field

from app import temperature
from app.embeddings import Embedder

app = FastAPI(title="TerraWatch ML")
training = Lock()  # training uses much memory and processor time, so one at a time


class EmbedRequest(BaseModel):
    kind: Literal["query", "passage"]
    texts: Annotated[
        list[Annotated[str, Field(min_length=1, max_length=8000)]], Field(min_length=1, max_length=32)
    ]


class EmbedResponse(BaseModel):
    vectors: list[list[float]]


class TemperatureRequest(BaseModel):
    start: AwareDatetime
    values: Annotated[list[float | None], Field(max_length=15 * 366 * 24)]


class Hour(BaseModel):
    time: datetime
    temperature: float
    low: float
    high: float
    yesterday: float


class Score(BaseModel):
    """Average errors in degrees over the last year, which the scored model had not seen."""

    days: int
    model: float
    yesterday: float
    usual: float
    inside_range: float


class TemperatureResponse(BaseModel):
    hours: list[Hour]
    score: Score


@cache
def embedder() -> Embedder:
    return Embedder()


@app.get("/health")
def health() -> dict[str, str]:
    embedder()
    return {"status": "UP"}


@app.post("/embed")
def embed(request: EmbedRequest) -> EmbedResponse:
    return EmbedResponse(vectors=embedder().embed(request.texts, request.kind).tolist())


@app.post("/temperature")
def predict_temperature(request: TemperatureRequest) -> TemperatureResponse:
    start = request.start.astimezone(UTC)
    try:
        with training:
            result = temperature.predict(start, request.values)
    except temperature.NotEnoughHistory as ex:
        raise HTTPException(422, str(ex)) from ex
    first = start + timedelta(hours=len(request.values))
    return TemperatureResponse(
        hours=[
            Hour(
                time=first + timedelta(hours=i),
                temperature=round(float(result.temperature[i]), 1),
                low=round(float(result.low[i]), 1),
                high=round(float(result.high[i]), 1),
                yesterday=round(float(result.yesterday[i]), 1),
            )
            for i in range(temperature.HOURS)
        ],
        score=Score(
            days=result.test_days,
            model=round(result.model_error, 2),
            yesterday=round(result.yesterday_error, 2),
            usual=round(result.usual_error, 2),
            inside_range=round(result.inside_range, 2),
        ),
    )
