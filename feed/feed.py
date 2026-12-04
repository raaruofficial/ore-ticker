#!/usr/bin/env python3
"""ORE Round Ticker — read-only feed.

Republishes the ORE poller's own outputs as JSON for the ticker app.
READ-ONLY by construction: this process only ever *reads* files under
~/workspace/ore-poller/ (rounds_v4.jsonl, miners_v4.jsonl, deploys/,
state/watermark.json, state/motherlode_alert.json). It never writes,
moves, or modifies anything there. Its own cache lives in ./state/
beside this file.

The live (in-progress) round comes from the same on-chain read the
poller already does: the ORE Board account + the current Round account
via public RPC (layout offsets copied from ore-poller's ore_rpc.py,
which is the estate's verified parser of record). If the RPC read
fails, /v1/round serves live=null and the settled data still flows —
the feed degrades honestly, never invents a round.

Endpoints:
  GET /health
  GET /v1/meta
  GET /v1/round            live board round + latest settled round
  GET /v1/motherlodes      latest alert + full history (newest first)
  GET /v1/wallet/<address> per-wallet rounds + deploy events

Run:  python3 feed.py [--host 127.0.0.1] [--port 8791]
      python3 feed.py --emit DIR   (one-shot static JSON snapshot)
"""

import argparse
import base64
import hashlib
import json
import os
import struct
import sys
import threading
import time
import urllib.request
from collections import deque
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.path.dirname(os.path.abspath(__file__))
POLLER = os.path.expanduser("~/workspace/ore-poller")
ROUNDS_FILE = os.path.join(POLLER, "data", "rounds_v4.jsonl")
MINERS_FILE = os.path.join(POLLER, "data", "miners_v4.jsonl")
DEPLOYS_DIR = os.path.join(POLLER, "data", "deploys")
WATERMARK_FILE = os.path.join(POLLER, "state", "watermark.json")
ALERT_FILE = os.path.join(POLLER, "state", "motherlode_alert.json")
STATE_DIR = os.path.join(HERE, "state")
ML_CACHE = os.path.join(STATE_DIR, "motherlodes_cache.json")

RPC_URL = os.environ.get("ORE_RPC_URL", "https://api.mainnet-beta.solana.com")
PROGRAM_ID = "oreV3EG1i9BEgiAJ8b177Z2S2rMarzak4NMv1kULvWv"
BOARD_ADDR = "BrcSxdp1nXFzou1YyDnQJcPNBNHgoypZmTsyKBSLLXzi"
ORE_RAW_PER_ORE = 100_000_000_000  # 1 ORE = 1e11 raw (verified: round 496499
                                   # motherlode_raw 2420000000000 == 24.2 ORE)
LAMPORTS_PER_SOL = 1_000_000_000
SLOT_SECONDS = 0.4  # nominal Solana slot time; countdown is labelled an estimate

FEED_VERSION = "1.0.0"

# --------------------------------------------------------------------------
# base58 (small codec; alphabet of record)
# --------------------------------------------------------------------------

_B58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
_B58_IDX = {c: i for i, c in enumerate(_B58)}


def b58decode(s):
    n = 0
    for ch in s:
        n = n * 58 + _B58_IDX[ch]
    pad = len(s) - len(s.lstrip("1"))
    body = n.to_bytes((n.bit_length() + 7) // 8, "big") if n else b""
    return b"\x00" * pad + body


def b58encode(b):
    n = int.from_bytes(b, "big")
    out = ""
    while n:
        n, r = divmod(n, 58)
        out = _B58[r] + out
    pad = len(b) - len(b.lstrip(b"\x00"))
    return "1" * pad + out


# --------------------------------------------------------------------------
# Solana PDA derivation (pure python; sha256 + ed25519 on-curve check)
# --------------------------------------------------------------------------

_ED_P = 2 ** 255 - 19
_ED_D = (-121665 * pow(121666, _ED_P - 2, _ED_P)) % _ED_P


def _is_on_curve(b):
    y = int.from_bytes(b, "little") & ((1 << 255) - 1)
    if y >= _ED_P:
        return False
    y2 = (y * y) % _ED_P
    x2 = ((y2 - 1) * pow((_ED_D * y2 + 1) % _ED_P, _ED_P - 2, _ED_P)) % _ED_P
    if x2 == 0:
        return (b[31] >> 7) == 0
    return pow(x2, (_ED_P - 1) // 2, _ED_P) == 1


def find_program_address(seeds, program_id_b58):
    program_id = b58decode(program_id_b58)
    for nonce in range(255, -1, -1):
        h = hashlib.sha256()
        for s in seeds:
            h.update(s)
        h.update(bytes([nonce]))
        h.update(program_id)
        h.update(b"ProgramDerivedAddress")
        digest = h.digest()
        if not _is_on_curve(digest):
            return b58encode(digest)
    raise ValueError("no viable PDA bump")


def round_address(round_id):
    return find_program_address([b"round", round_id.to_bytes(8, "little")], PROGRAM_ID)


# --------------------------------------------------------------------------
# RPC (urllib, public endpoint by default — the same read the poller does)
# --------------------------------------------------------------------------


def rpc_call(method, params, timeout=15):
    body = json.dumps({"jsonrpc": "2.0", "id": 1, "method": method,
                       "params": params}).encode()
    req = urllib.request.Request(RPC_URL, data=body,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        out = json.loads(resp.read())
    if "error" in out:
        raise RuntimeError(f"rpc error: {out['error']}")
    return out["result"]


def get_account_bytes(address):
    res = rpc_call("getAccountInfo", [address, {"encoding": "base64"}])
    value = res.get("value")
    if value is None:
        return None
    return base64.b64decode(value["data"][0])


def parse_board(data):
    """Offsets per ore-poller/ore_rpc.py parse_board (verified parser)."""
    if data is None or len(data) != 40 or data[0] != 105:
        raise ValueError("bad board account")
    round_id, start_slot, end_slot, ema = struct.unpack_from("<4Q", data, 8)
    return {"round_id": round_id, "start_slot": start_slot,
            "end_slot": end_slot, "production_cost_ema": ema}


def parse_round_live(data, expected_id):
    """Field offsets per ore-poller/ore_rpc.py parse_round. For the live
    round we read the raw fields only — the settled-round consistency
    gates in the poller's parser do not apply mid-round."""
    if data is None or len(data) != 952 or data[0] != 109:
        raise ValueError("bad round account")
    rid, = struct.unpack_from("<Q", data, 8)
    if rid != expected_id:
        raise ValueError(f"round id mismatch {rid} != {expected_id}")
    deployed = list(struct.unpack_from("<25Q", data, 16))
    miners = list(struct.unpack_from("<25Q", data, 416))
    expires_at, = struct.unpack_from("<Q", data, 648)
    return {"deployed_lamports": deployed, "miners_per_tile": miners,
            "expires_at_slot": expires_at}


_live_cache = {"at": 0.0, "value": None}


def fetch_live_round():
    now = time.time()
    if now - _live_cache["at"] < 5 and _live_cache["value"] is not None:
        return _live_cache["value"]
    try:
        board = parse_board(get_account_bytes(BOARD_ADDR))
        slot = rpc_call("getSlot", [])
        raw = get_account_bytes(round_address(board["round_id"]))
        fields = parse_round_live(raw, board["round_id"])
        slots_left = max(0, board["end_slot"] - slot)
        total_lamports = sum(fields["deployed_lamports"])
        value = {
            "round": board["round_id"],
            "start_slot": board["start_slot"],
            "end_slot": board["end_slot"],
            "current_slot": slot,
            "slots_remaining": slots_left,
            "countdown_seconds_est": round(slots_left * SLOT_SECONDS, 1),
            "countdown_basis": "slots_remaining x 0.4s nominal slot time (estimate)",
            "deployed_lamports": fields["deployed_lamports"],
            "miners_per_tile": fields["miners_per_tile"],
            "total_deployed_sol": round(total_lamports / LAMPORTS_PER_SOL, 9),
            "expires_at_slot": fields["expires_at_slot"],
            "source": "ORE Board + Round accounts via public RPC (same read the poller does)",
        }
    except Exception as exc:  # degrade honestly: no live round, settled still served
        value = {"unavailable": True, "reason": f"{type(exc).__name__}: {exc}"}
    _live_cache.update(at=now, value=value)
    return value


# --------------------------------------------------------------------------
# Poller file readers (READ-ONLY)
# --------------------------------------------------------------------------


def read_json_file(path):
    try:
        with open(path, "r") as f:
            return json.load(f)
    except Exception:
        return None


def tail_jsonl(path, n):
    """Last n parsed rows of a jsonl file, oldest first."""
    try:
        size = os.path.getsize(path)
    except OSError:
        return []
    rows = []
    with open(path, "rb") as f:
        block = 1 << 16
        data = b""
        pos = size
        while pos > 0 and data.count(b"\n") <= n:
            step = min(block, pos)
            pos -= step
            f.seek(pos)
            data = f.read(step) + data
            block *= 2
    for line in data.split(b"\n"):
        line = line.strip()
        if line:
            try:
                rows.append(json.loads(line))
            except Exception:
                pass
    return rows[-n:]


def latest_settled_round():
    rows = tail_jsonl(ROUNDS_FILE, 1)
    return rows[0] if rows else None


def freshness():
    wm = read_json_file(WATERMARK_FILE) or {}
    return {"watermark_round": wm.get("last_round"),
            "watermark_updated_at": wm.get("updated_at")}


def settled_payload(row):
    if row is None:
        return None
    return {
        "round": row["round"],
        "winner_tile": row["winner"],
        "no_entropy": row["no_entropy"],
        "deployed_lamports": row["deployed_lamports"],
        "miners_per_tile": row["miners_per_tile"],
        "total_deployed_sol": row["total_deployed_sol"],
        "total_miners": row["total_miners"],
        "motherlode_ore": (row["motherlode_raw"] / ORE_RAW_PER_ORE)
        if row.get("motherlode_raw") else 0,
        "top_miner": row["top_miner"],
        "total_returned_sol": row["total_returned_sol_lamports"] / LAMPORTS_PER_SOL,
        "expires_at_slot": row["expires_at_slot"],
        "collected_at": row["collected_at"],
    }


# --------------------------------------------------------------------------
# Motherlode history — incremental scan of rounds_v4.jsonl, cached on disk
# (cache lives in the ticker workspace, never in the poller tree)
# --------------------------------------------------------------------------


class MotherlodeIndex:
    def __init__(self):
        self.lock = threading.Lock()
        self.history = []          # newest last internally; served reversed
        self.offset = 0
        self.ready = False
        self._load_cache()

    def _load_cache(self):
        try:
            with open(ML_CACHE) as f:
                cache = json.load(f)
            if cache.get("rounds_size") == os.path.getsize(ROUNDS_FILE) or True:
                self.history = cache.get("history", [])
                self.offset = cache.get("offset", 0)
        except Exception:
            self.history, self.offset = [], 0
        # If the rounds file shrank (rotation), restart the scan.
        try:
            if self.offset > os.path.getsize(ROUNDS_FILE):
                self.history, self.offset = [], 0
        except OSError:
            pass

    def _save_cache(self):
        os.makedirs(STATE_DIR, exist_ok=True)
        tmp = ML_CACHE + ".tmp"
        with open(tmp, "w") as f:
            json.dump({"offset": self.offset, "history": self.history[-500:]}, f)
        os.replace(tmp, ML_CACHE)
        self.history = self.history[-500:]

    def refresh(self):
        try:
            size = os.path.getsize(ROUNDS_FILE)
        except OSError:
            return
        if size == self.offset and self.ready:
            return
        new = []
        with open(ROUNDS_FILE, "rb") as f:
            f.seek(self.offset)
            chunk = f.read()
        # Only consume up to the last complete line.
        last_nl = chunk.rfind(b"\n")
        if last_nl < 0:
            return
        consumed = chunk[: last_nl + 1]
        for line in consumed.split(b"\n"):
            line = line.strip()
            if not line:
                continue
            try:
                row = json.loads(line)
            except Exception:
                continue
            if row.get("motherlode_raw"):
                new.append({
                    "round": row["round"],
                    "motherlode_ore": row["motherlode_raw"] / ORE_RAW_PER_ORE,
                    "winner_tile": row["winner"],
                    "total_miners": row["total_miners"],
                    "total_deployed_sol": row["total_deployed_sol"],
                    "collected_at": row["collected_at"],
                })
        with self.lock:
            seen = {m["round"] for m in self.history}
            for m in new:
                if m["round"] not in seen:
                    self.history.append(m)
            self.history.sort(key=lambda m: m["round"])
            self.offset += len(consumed)
            self.ready = True
            self._save_cache()

    def payload(self):
        self.refresh()
        with self.lock:
            hist = list(reversed(self.history))
        return {"latest_alert": read_json_file(ALERT_FILE),
                "history": hist[:200],
                "history_count": len(hist),
                "index_ready": self.ready}


# --------------------------------------------------------------------------
# Wallet index — incremental tail of miners_v4.jsonl (416 MB corpus;
# scanned once, then tailed by byte offset). Per wallet we keep the most
# recent rounds (totals + tiles covered) and the lifetime figure from the
# wallet's newest census row.
# --------------------------------------------------------------------------

WALLET_ROUNDS_KEPT = 60


class WalletIndex:
    def __init__(self):
        self.lock = threading.Lock()
        self.wallets = {}   # addr -> {"rounds": deque, "lifetime": int, "seen": int}
        self.offset = 0
        self.ready = False
        self.rows_indexed = 0

    def refresh(self, max_bytes=None):
        try:
            size = os.path.getsize(MINERS_FILE)
        except OSError:
            return
        if size < self.offset:  # rotation safety
            with self.lock:
                self.wallets, self.offset, self.rows_indexed = {}, 0, 0
        if size == self.offset:
            self.ready = True
            return
        with open(MINERS_FILE, "rb") as f:
            f.seek(self.offset)
            chunk = f.read(max_bytes) if max_bytes else f.read()
        last_nl = chunk.rfind(b"\n")
        if last_nl < 0:
            return
        consumed = chunk[: last_nl + 1]
        batch = {}
        count = 0
        for line in consumed.split(b"\n"):
            line = line.strip()
            if not line:
                continue
            try:
                row = json.loads(line)
            except Exception:
                continue
            addr = row.get("authority")
            if not addr:
                continue
            dep = row.get("deployed_lamports") or []
            entry = batch.setdefault(addr, {"rounds": [], "lifetime": 0, "seen": 0})
            entry["rounds"].append({
                "round": row.get("round", row.get("round_id")),
                "total_deployed_sol": sum(dep) / LAMPORTS_PER_SOL,
                "tiles_covered": [i for i, v in enumerate(dep) if v],
                "deployed_lamports": dep,
                "rewards_ore": (row.get("rewards_ore_raw") or 0) / ORE_RAW_PER_ORE,
                "rewards_sol": (row.get("rewards_sol_lamports") or 0) / LAMPORTS_PER_SOL,
                "collected_at": row.get("collected_at"),
            })
            entry["lifetime"] = row.get("lifetime_deployed_lamports") or entry["lifetime"]
            entry["seen"] += 1
            count += 1
        with self.lock:
            for addr, entry in batch.items():
                w = self.wallets.get(addr)
                if w is None:
                    w = {"rounds": deque(maxlen=WALLET_ROUNDS_KEPT),
                         "lifetime": 0, "seen": 0}
                    self.wallets[addr] = w
                for r in entry["rounds"]:
                    w["rounds"].append(r)
                w["lifetime"] = entry["lifetime"] or w["lifetime"]
                w["seen"] += entry["seen"]
            self.offset += len(consumed)
            self.rows_indexed += count
            if self.offset >= size:
                self.ready = True

    def lookup(self, addr):
        self.refresh()
        with self.lock:
            w = self.wallets.get(addr)
            if w is None:
                return None
            rounds = list(reversed(w["rounds"]))
            lifetime = w["lifetime"]
            seen = w["seen"]
        return {"address": addr,
                "lifetime_deployed_sol": lifetime / LAMPORTS_PER_SOL,
                "rounds_in_index": seen,
                "recent_rounds": rounds,
                "index_ready": self.ready}


def wallet_deploy_events(addr, rounds, max_rounds=15, cap=100):
    """Per-deploy events for the wallet's most recent rounds, read from
    the poller's per-round deploys/ files (read-only)."""
    events = []
    for r in rounds[:max_rounds]:
        path = os.path.join(DEPLOYS_DIR, f"{r['round']}.jsonl")
        try:
            with open(path) as f:
                for line in f:
                    try:
                        ev = json.loads(line)
                    except Exception:
                        continue
                    if ev.get("wallet") == addr:
                        events.append({
                            "round": ev["round"],
                            "amount_sol": ev["amount_sol"],
                            "squares": ev["squares"],
                            "block_time": ev["block_time"],
                            "signature": ev["sig"],
                            "strategy": ev.get("strategy"),
                        })
                        if len(events) >= cap:
                            return events
        except OSError:
            continue
    return events


# --------------------------------------------------------------------------
# Payload builders
# --------------------------------------------------------------------------

ML_INDEX = MotherlodeIndex()
WALLET_INDEX = WalletIndex()


def now_iso():
    return datetime.now(timezone.utc).isoformat()


def payload_meta():
    return {"feed": "ore-round-ticker", "feed_version": FEED_VERSION,
            "generated_at": now_iso(), "freshness": freshness(),
            "sources": {
                "settled_rounds": "ore-poller data/rounds_v4.jsonl (read-only)",
                "motherlode_latest": "ore-poller state/motherlode_alert.json (read-only)",
                "wallet_history": "ore-poller data/miners_v4.jsonl + data/deploys/ (read-only)",
                "live_round": "ORE Board + Round accounts via public RPC",
            }}


def payload_round():
    live = fetch_live_round()
    return {"meta": payload_meta(),
            "live": None if live.get("unavailable") else live,
            "live_unavailable_reason": live.get("reason") if live.get("unavailable") else None,
            "settled": settled_payload(latest_settled_round())}


def payload_motherlodes():
    return {"meta": payload_meta(), **ML_INDEX.payload()}


def payload_wallet(addr):
    got = WALLET_INDEX.lookup(addr)
    if got is None:
        return None
    got["deploy_events"] = wallet_deploy_events(addr, got["recent_rounds"])
    got["meta"] = payload_meta()
    got["coverage_note"] = (
        "recent_rounds: the wallet's most recent census rounds (kept: "
        f"{WALLET_ROUNDS_KEPT}); deploy_events: per-deploy records for its "
        "15 most recent rounds, from the poller's deploys/ files.")
    return got


# --------------------------------------------------------------------------
# HTTP service
# --------------------------------------------------------------------------


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):  # quiet
        pass

    def _send(self, code, obj):
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = self.path.split("?")[0].rstrip("/") or "/"
        try:
            if path == "/health":
                self._send(200, {"ok": True, "feed_version": FEED_VERSION,
                                 "freshness": freshness()})
            elif path == "/v1/meta":
                self._send(200, payload_meta())
            elif path == "/v1/round":
                self._send(200, payload_round())
            elif path == "/v1/motherlodes":
                self._send(200, payload_motherlodes())
            elif path.startswith("/v1/wallet/"):
                addr = path[len("/v1/wallet/"):]
                got = payload_wallet(addr)
                if got is None:
                    self._send(404, {"error": "wallet_not_in_census",
                                     "address": addr,
                                     "index_ready": WALLET_INDEX.ready,
                                     "note": "No census rows for this wallet yet. "
                                             "The wallet index may still be scanning."})
                else:
                    self._send(200, got)
            else:
                self._send(404, {"error": "not_found", "path": path})
        except BrokenPipeError:
            pass
        except Exception as exc:
            self._send(500, {"error": f"{type(exc).__name__}: {exc}"})


def background_indexing():
    # Motherlode history first (46 MB), then the miners census (416 MB)
    # in slices so the process stays responsive while it warms up.
    ML_INDEX.refresh()
    while True:
        before = WALLET_INDEX.offset
        WALLET_INDEX.refresh(max_bytes=32 << 20)
        if WALLET_INDEX.ready:
            break
        if WALLET_INDEX.offset == before:
            time.sleep(1)
    while True:  # steady state: tail both files
        time.sleep(10)
        ML_INDEX.refresh()
        WALLET_INDEX.refresh()


def emit_static(outdir):
    os.makedirs(outdir, exist_ok=True)
    ML_INDEX.refresh()
    files = {"meta.json": payload_meta(),
             "round.json": payload_round(),
             "motherlodes.json": payload_motherlodes()}
    for name, obj in files.items():
        with open(os.path.join(outdir, name), "w") as f:
            json.dump(obj, f, indent=1)
    print(f"emitted {', '.join(files)} -> {outdir}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=8791)
    ap.add_argument("--emit", metavar="DIR")
    args = ap.parse_args()
    if args.emit:
        emit_static(args.emit)
        return
    threading.Thread(target=background_indexing, daemon=True).start()
    srv = ThreadingHTTPServer((args.host, args.port), Handler)
    print(f"ore-ticker feed v{FEED_VERSION} on http://{args.host}:{args.port} "
          f"(poller source: {POLLER}, read-only)", flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
