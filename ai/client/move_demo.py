"""Milestone 0 verification script.

Confirms the completion condition in docs/03_roadmap_and_milestones.md:

    Python -> MOVE -> Minecraft上のテスト用Entityが移動

Usage (from repo root, with the aisoccer mod's Fabric server already running):
    python ai/client/move_demo.py
    python ai/client/move_demo.py --base-url http://127.0.0.1:25566 --dx 5 --dz 0

See docs/04_development_environment_setup.md section 6 for the full procedure.
"""
from __future__ import annotations

import argparse
import statistics
import sys
import time

try:
    from .mc_client import MinecraftClient, McClientError
except ImportError:  # running as a plain script, not as part of the ai.client package
    from mc_client import MinecraftClient, McClientError

import requests


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:25566")
    parser.add_argument("--player-id", default="test-entity")
    parser.add_argument("--dx", type=float, default=5.0, help="target offset on X axis")
    parser.add_argument("--dz", type=float, default=0.0, help="target offset on Z axis")
    parser.add_argument("--timeout", type=float, default=15.0, help="seconds to wait for the move to complete")
    parser.add_argument("--latency-samples", type=int, default=20,
                         help="GET+POST round-trips for the T_ai rough measurement")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    client = MinecraftClient(base_url=args.base_url, player_id=args.player_id)

    try:
        print(f"[1/4] GET /api/v1/health -> {client.health()}")

        state = client.get_state()
        print(f"[2/4] GET state: tick={state.tick} position={state.position}")
        if state.position is None:
            print("Test entity not found. Is the aisoccer mod loaded and the server started?", file=sys.stderr)
            return 1

        start_x, _, start_z = state.position
        target_x, target_z = start_x + args.dx, start_z + args.dz

        print(f"[3/4] POST MOVE_TO target=({target_x:.2f}, {target_z:.2f})")
        result = client.move_to(target_x, target_z)
        print(f"       accepted={result.get('accepted')} applied_tick={result.get('applied_tick')}")

        print("[4/4] Polling state until the entity reaches the target or timeout...")
        deadline = time.monotonic() + args.timeout
        moved = False
        last_position = state.position
        while time.monotonic() < deadline:
            time.sleep(0.5)
            state = client.get_state()
            last_position = state.position
            dist = ((state.position[0] - start_x) ** 2 + (state.position[2] - start_z) ** 2) ** 0.5
            print(f"       tick={state.tick} position={state.position} "
                  f"is_moving={state.is_moving} moved_dist={dist:.2f}")
            if dist > 0.5:
                moved = True
            if moved and state.is_moving is False:
                break

        if not moved:
            print("FAILED: entity position did not change. "
                  "See docs/04_development_environment_setup.md section 6/7.", file=sys.stderr)
            return 1

        print(f"OK: test entity moved from ({start_x:.2f}, {start_z:.2f}) to "
              f"({last_position[0]:.2f}, {last_position[2]:.2f})")

        print(f"\nMeasuring round-trip latency over {args.latency_samples} GET+POST cycles "
              f"(rough T_ai estimate, docs/03_roadmap_and_milestones.md Milestone 0)...")
        latencies_ms = []
        for _ in range(args.latency_samples):
            t0 = time.perf_counter()
            client.get_state()
            client.send_action("STOP")
            latencies_ms.append((time.perf_counter() - t0) * 1000)
        print(f"  min={min(latencies_ms):.1f}ms avg={statistics.mean(latencies_ms):.1f}ms "
              f"max={max(latencies_ms):.1f}ms (GET state + POST action, {args.latency_samples} samples)")

        return 0

    except requests.exceptions.ConnectionError as e:
        print(f"Could not connect to {args.base_url}. Is the Fabric server with the aisoccer mod running?\n{e}",
              file=sys.stderr)
        return 1
    except McClientError as e:
        print(f"Minecraft REST API returned an error: {e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
