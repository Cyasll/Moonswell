"""Language-agnostic JSON-RPC 2.0 protocol helpers matching protocol/spec.md."""

from __future__ import annotations

import json
import time
import uuid
from dataclasses import dataclass, field
from typing import Any

PROTOCOL_VERSION = "1.0"

# Standard and Moonswell error codes
ERR_PARSE = -32700
ERR_INVALID_REQUEST = -32600
ERR_METHOD_NOT_FOUND = -32601
ERR_INVALID_PARAMS = -32602
ERR_PERMISSION_MISSING = -32001
ERR_SECURITY_GUARDRAIL = -32002
ERR_USER_REJECTED = -32003
ERR_DEVICE_DISCONNECTED = -32004


def now_ms() -> int:
    return int(time.time() * 1000)


def make_request_id() -> str:
    return f"req_{uuid.uuid4().hex[:12]}"


@dataclass(slots=True)
class RpcError:
    code: int
    message: str
    data: Any = None

    def to_dict(self) -> dict[str, Any]:
        payload: dict[str, Any] = {"code": self.code, "message": self.message}
        if self.data is not None:
            payload["data"] = self.data
        return payload


@dataclass(slots=True)
class DeviceInfo:
    device_id: str
    device_name: str
    app_version: str
    android_sdk: int
    protocol_version: str = PROTOCOL_VERSION
    capabilities: list[str] = field(default_factory=list)
    connected_at_ms: int = field(default_factory=now_ms)

    def to_dict(self) -> dict[str, Any]:
        return {
            "deviceId": self.device_id,
            "deviceName": self.device_name,
            "appVersion": self.app_version,
            "androidSdk": self.android_sdk,
            "protocolVersion": self.protocol_version,
            "capabilities": list(self.capabilities),
            "connectedAtMs": self.connected_at_ms,
        }


def encode_request(method: str, params: dict[str, Any] | None = None, req_id: str | None = None) -> tuple[str, str]:
    rid = req_id or make_request_id()
    frame: dict[str, Any] = {
        "jsonrpc": "2.0",
        "id": rid,
        "method": method,
    }
    if params is not None:
        frame["params"] = params
    return rid, json.dumps(frame, ensure_ascii=False)


def encode_notification(method: str, params: dict[str, Any] | None = None) -> str:
    frame: dict[str, Any] = {
        "jsonrpc": "2.0",
        "method": method,
    }
    if params is not None:
        frame["params"] = params
    return json.dumps(frame, ensure_ascii=False)


def encode_result(req_id: str | int, result: Any) -> str:
    return json.dumps(
        {
            "jsonrpc": "2.0",
            "id": req_id,
            "result": result,
        },
        ensure_ascii=False,
    )


def encode_error(req_id: str | int | None, error: RpcError) -> str:
    return json.dumps(
        {
            "jsonrpc": "2.0",
            "id": req_id,
            "error": error.to_dict(),
        },
        ensure_ascii=False,
    )


def decode_frame(raw: str | bytes) -> dict[str, Any]:
    if isinstance(raw, bytes):
        raw = raw.decode("utf-8")
    obj = json.loads(raw)
    if not isinstance(obj, dict) or obj.get("jsonrpc") != "2.0":
        raise ValueError("Invalid JSON-RPC 2.0 envelope")
    return obj
