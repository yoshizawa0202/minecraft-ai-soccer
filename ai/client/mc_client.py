"""PoC REST client for Milestone 0 (Python <-> Minecraft communication check).

Talks to the embedded HTTP server exposed by the aisoccer Fabric mod. See:
- minecraft-mod/src/main/java/com/aisoccer/mod/poc/PocHttpServer.java
- docs/05_communication_specification.md (3章 REST API, PoC subset)
"""
from __future__ import annotations

from dataclasses import dataclass
from typing import Optional

import requests

DEFAULT_BASE_URL = "http://127.0.0.1:25566"
DEFAULT_PLAYER_ID = "test-entity"


class McClientError(RuntimeError):
    """Raised when the Minecraft REST API returns an error response."""


@dataclass
class GameState:
    tick: Optional[int]
    position: Optional[list]
    velocity: Optional[list]
    is_moving: Optional[bool]
    raw: dict


class MinecraftClient:
    """Thin wrapper around the Milestone 0 PoC REST API."""

    def __init__(self, base_url: str = DEFAULT_BASE_URL, player_id: str = DEFAULT_PLAYER_ID,
                 timeout: float = 5.0):
        self.base_url = base_url.rstrip("/")
        self.player_id = player_id
        self.timeout = timeout

    def health(self) -> dict:
        resp = requests.get(f"{self.base_url}/api/v1/health", timeout=self.timeout)
        resp.raise_for_status()
        return resp.json()

    def get_state(self) -> GameState:
        resp = requests.get(
            f"{self.base_url}/api/v1/match/state",
            params={"player_id": self.player_id},
            timeout=self.timeout,
        )
        if resp.status_code != 200:
            raise McClientError(f"GET state failed: {resp.status_code} {resp.text}")
        data = resp.json()
        self_state = data.get("self", {})
        return GameState(
            tick=data.get("tick"),
            position=self_state.get("position"),
            velocity=self_state.get("velocity"),
            is_moving=self_state.get("is_moving"),
            raw=data,
        )

    def send_action(self, action_type: str, params: Optional[dict] = None) -> dict:
        payload = {"player_id": self.player_id, "type": action_type, "params": params or {}}
        resp = requests.post(
            f"{self.base_url}/api/v1/player/action",
            json=payload,
            timeout=self.timeout,
        )
        if resp.status_code != 202:
            raise McClientError(f"POST action failed: {resp.status_code} {resp.text}")
        return resp.json()

    def move_to(self, x: float, z: float) -> dict:
        return self.send_action("MOVE_TO", {"target": [x, z]})

    def stop(self) -> dict:
        return self.send_action("STOP")
