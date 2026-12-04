# ORE Round Ticker — feed

A small read-only JSON service between the ORE poller and the ticker
app. It republishes what the poller already writes; it collects
nothing new and writes nothing into the poller tree.

## Run

```sh
python3 feed.py                 # http://127.0.0.1:8791
python3 feed.py --port 8791 --host 0.0.0.0
python3 feed.py --emit ./static # one-shot static JSON snapshot
```

Stdlib only — no pip installs. `ORE_RPC_URL` overrides the public
Solana RPC endpoint used for the live Board/Round read.

## Endpoints

| Route | Serves |
|---|---|
| `GET /health` | liveness + poller watermark |
| `GET /v1/meta` | feed version, generation time, freshness, source list |
| `GET /v1/round` | live round (Board + Round accounts via public RPC, 5 s cache; `live: null` + reason when the read fails) and the latest settled round with the 25-tile grid |
| `GET /v1/motherlodes` | latest detection (`state/motherlode_alert.json`) + full motherlode history scanned incrementally from `rounds_v4.jsonl` |
| `GET /v1/wallet/<address>` | the wallet's census rounds (recent 60 kept), lifetime deployed, and per-deploy events from `data/deploys/`; 404 `wallet_not_in_census` when the wallet has no census rows |

## Read-only discipline

Sources (all opened read-only): `~/workspace/ore-poller/data/rounds_v4.jsonl`,
`data/miners_v4.jsonl`, `data/deploys/<round>.jsonl`,
`state/watermark.json`, `state/motherlode_alert.json`.
The feed's own cache (`state/motherlodes_cache.json`) lives here in the
ticker workspace. The miners census (416 MB) is indexed incrementally
by byte offset at startup and tailed thereafter; wallet lookups answer
`index_ready: false` honestly while the first scan is still running.

## Hosting

Localhost is the integration default. The production host is the
owner's call (scope T1: Fly per the Data API pattern, or static —
`--emit` produces the static shape; the wallet endpoint needs the live
service, so static hosting covers S1/S2 only).
