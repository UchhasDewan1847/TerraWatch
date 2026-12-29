# TerraWatch

Live earthquakes on a map, and **WorkSafe**: heat alerts for people who work outdoors in Bangladesh and Europe. It forecasts the heat at each work site, warns the people responsible, and calls the next person if nobody confirms.

A learning project that uses the Spring family the way companies do. Warnings are calculated from public forecasts and **must not be the only protection of real workers**.

## Start it

You need Docker with 4 GB of memory.

```
docker compose up -d --build
```

Open http://localhost:8080 for the API. For the website, run `npm ci` and `npm run dev` in `frontend/`, then open http://localhost:5173. Demo account: `manager@demo.test`, password `terrawatch-demo`. All emails arrive at http://localhost:8025.

| Also | Command |
|---|---|
| Monitoring | `docker compose -f compose.yaml -f compose.monitoring.yaml up -d` |
| Two copies in Kubernetes (OrbStack) | `infra/kubernetes/local/start.sh` |
| Administration | `./terrawatch-admin` |
| Tests of one service | `cd backend && ./mvnw test -pl core -am` |

## What is where

| Folder | Content |
|---|---|
| `backend/` | Five Spring Boot services and their shared libraries |
| `frontend/` | React website |
| `ml/` | Python service: temperature prediction and text search |
| `cli/` | Spring Shell tool for administrators |
| `infra/` | Monitoring, server scripts, Kubernetes, AWS |
| `.github/` | Pipeline: test, build, deploy |
| `docs/` | One study guide per phase. Start with [the plan](docs/00-project-plan.md) |

Data: earthquakes from the [USGS](https://earthquake.usgs.gov), weather from [Open-Meteo](https://open-meteo.com), map from [OpenStreetMap](https://www.openstreetmap.org/copyright).
