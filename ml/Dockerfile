FROM alpine:3 AS model
RUN apk add --no-cache curl
COPY download-model.sh /
RUN /download-model.sh /models

FROM python:3.13-slim AS packages
COPY --from=ghcr.io/astral-sh/uv:0.14 /uv /bin/uv
WORKDIR /srv
COPY pyproject.toml uv.lock ./
# Here the Python of the image is the right one
RUN uv sync --frozen --no-dev --no-cache --python-preference only-system

FROM python:3.13-slim
RUN useradd --system app
WORKDIR /srv
COPY --from=packages /srv/.venv .venv
COPY --from=model /models models
COPY app app
USER app
ENV PATH=/srv/.venv/bin:$PATH OMP_NUM_THREADS=2 MALLOC_ARENA_MAX=2 PYTHONDONTWRITEBYTECODE=1
EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
