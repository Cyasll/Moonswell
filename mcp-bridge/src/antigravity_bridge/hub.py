"""WebSocket Device Hub supporting both Direct Mode and Relay Mode (for Remote VM)."""

from __future__ import annotations

import asyncio
import logging
import ipaddress
from dataclasses import dataclass
from typing import Any, Awaitable, Callable
from urllib.parse import parse_qs, urlparse

import websockets
from websockets.asyncio.client import ClientConnection, connect as ws_connect
from websockets.asyncio.server import Server, ServerConnection, serve as ws_serve

from . import __version__
from .protocol import (
    ERR_DEVICE_DISCONNECTED,
    ERR_INVALID_REQUEST,
    ERR_METHOD_NOT_FOUND,
    ERR_PARSE,
    PROTOCOL_VERSION,
    DeviceInfo,
    RpcError,
    decode_frame,
    encode_error,
    encode_notification,
    encode_request,
    encode_result,
    now_ms,
)

logger = logging.getLogger(__name__)

RpcHandler = Callable[[dict[str, Any]], Awaitable[Any]]


class BridgeRpcException(Exception):
    def __init__(self, error: RpcError) -> None:
        super().__init__(f"[{error.code}] {error.message}")
        self.error = error


def _is_loopback(host: str | None) -> bool:
    if host == "localhost":
        return True
    try:
        return ipaddress.ip_address(host or "").is_loopback
    except ValueError:
        return False


def _check_listener(host: str, token: str) -> None:
    if not _is_loopback(host) and not token.strip():
        raise ValueError("Listening outside loopback requires an authentication token")


def _extract_token(ws: ServerConnection) -> str | None:
    req = ws.request
    if req is None:
        return None
    auth = req.headers.get("Authorization", "")
    if auth.lower().startswith("bearer "):
        return auth[7:].strip()
    parsed = urlparse(req.path)
    qs = parse_qs(parsed.query)
    tokens = qs.get("token")
    if tokens:
        return tokens[0].strip()
    return None


@dataclass
class DeviceSession:
    ws: ServerConnection | ClientConnection
    info: DeviceInfo


class DeviceHub:
    """Manages active Android Companion connections and bidirectional JSON-RPC 2.0 calls."""

    def __init__(self, auth_token: str = "") -> None:
        self.auth_token = auth_token
        self._sessions: dict[str, DeviceSession] = {}
        self._pending: dict[str, asyncio.Future[Any]] = {}
        self._server: Server | None = None
        self._local_handlers: dict[str, RpcHandler] = {
            "system.ping": self._handle_ping,
            "system.get_info": self._handle_get_info,
        }

    def register_handler(self, method: str, handler: RpcHandler) -> None:
        """Extension hook for registering custom bridge-side RPC handlers."""
        self._local_handlers[method] = handler

    @property
    def connected_devices(self) -> list[DeviceInfo]:
        return [session.info for session in self._sessions.values()]

    def get_primary_device(self, device_id: str | None = None) -> DeviceSession | None:
        if device_id:
            return self._sessions.get(device_id)
        if not self._sessions:
            return None
        return next(iter(self._sessions.values()))

    async def start_direct_server(self, host: str = "127.0.0.1", port: int = 8765) -> tuple[str, int]:
        _check_listener(host, self.auth_token)
        self._server = await ws_serve(self._handle_direct_connection, host, port)
        sockets = self._server.sockets
        bound_port = sockets[0].getsockname()[1] if sockets else port
        logger.info("Moonswell Bridge listening on ws://%s:%d/ws/device", host, bound_port)
        return host, bound_port

    async def stop(self) -> None:
        for fut in self._pending.values():
            if not fut.done():
                fut.set_exception(
                    BridgeRpcException(RpcError(ERR_DEVICE_DISCONNECTED, "Bridge shutting down"))
                )
        self._pending.clear()
        for session in list(self._sessions.values()):
            await session.ws.close()
        self._sessions.clear()
        if self._server is not None:
            self._server.close()
            await self._server.wait_closed()
            self._server = None

    async def connect_via_relay(self, relay_url: str, room: str) -> None:
        """Outbound Relay Client Mode — ideal for running inside an Antigravity Remote VM."""
        parsed = urlparse(relay_url)
        if not _is_loopback(parsed.hostname) and parsed.scheme != "wss":
            raise ValueError("A remote relay connection requires wss://")
        sep = "&" if "?" in relay_url else "?"
        url = f"{relay_url}{sep}role=bridge&room={room}"
        headers = {"Authorization": f"Bearer {self.auth_token}"} if self.auth_token else {}
        async with ws_connect(url, additional_headers=headers) as ws:
            logger.info("Connected outbound to relay room '%s'", room)
            await self._run_session_loop(ws, default_device_id=f"relay-{room}")

    async def call_device(
        self,
        method: str,
        params: dict[str, Any] | None = None,
        *,
        device_id: str | None = None,
        timeout: float = 15.0,
    ) -> Any:
        session = self.get_primary_device(device_id)
        if session is None:
            raise BridgeRpcException(RpcError(ERR_DEVICE_DISCONNECTED, "No Android Companion device connected"))

        req_id, payload = encode_request(method, params)
        loop = asyncio.get_running_loop()
        fut: asyncio.Future[Any] = loop.create_future()
        self._pending[req_id] = fut
        try:
            await session.ws.send(payload)
            return await asyncio.wait_for(fut, timeout=timeout)
        finally:
            self._pending.pop(req_id, None)

    async def notify_device(
        self,
        title: str,
        body: str,
        *,
        priority: str = "high",
        device_id: str | None = None,
    ) -> Any:
        """Send a push-style local notification to the connected Android Companion."""
        return await self.call_device(
            "notifications.notify",
            {"title": title, "body": body, "priority": priority},
            device_id=device_id,
        )

    async def _handle_direct_connection(self, ws: ServerConnection) -> None:
        if self.auth_token:
            provided = _extract_token(ws)
            if provided != self.auth_token:
                await ws.close(code=4001, reason="Unauthorized")
                return
        await self._run_session_loop(ws)

    async def _run_session_loop(
        self,
        ws: ServerConnection | ClientConnection,
        default_device_id: str = "unidentified",
    ) -> None:
        session_key = default_device_id
        try:
            async for raw in ws:
                try:
                    frame = decode_frame(raw)
                except Exception as exc:
                    await ws.send(encode_error(None, RpcError(ERR_PARSE, f"Parse error: {exc}")))
                    continue

                if "method" in frame:
                    method = frame["method"]
                    params = frame.get("params") or {}
                    req_id = frame.get("id")

                    if method == "device.hello":
                        info = DeviceInfo(
                            device_id=str(params.get("deviceId") or default_device_id),
                            device_name=str(params.get("deviceName") or "Android Device"),
                            app_version=str(params.get("appVersion") or "unknown"),
                            android_sdk=int(params.get("androidSdk") or 0),
                            protocol_version=str(params.get("protocolVersion") or PROTOCOL_VERSION),
                            capabilities=list(params.get("capabilities") or []),
                        )
                        session_key = info.device_id
                        self._sessions[session_key] = DeviceSession(ws=ws, info=info)
                        welcome = encode_notification(
                            "bridge.welcome",
                            {
                                "bridgeVersion": __version__,
                                "bridgeLanguage": "python",
                                "serverTimeMs": now_ms(),
                                "acceptedCapabilities": info.capabilities,
                            },
                        )
                        await ws.send(welcome)
                        continue

                    if req_id is not None:
                        handler = self._local_handlers.get(method)
                        if handler is None:
                            await ws.send(
                                encode_error(req_id, RpcError(ERR_METHOD_NOT_FOUND, f"Unknown method: {method}"))
                            )
                        else:
                            try:
                                result = await handler(params)
                                await ws.send(encode_result(req_id, result))
                            except BridgeRpcException as exc:
                                await ws.send(encode_error(req_id, exc.error))
                            except Exception as exc:
                                await ws.send(encode_error(req_id, RpcError(ERR_INVALID_REQUEST, str(exc))))
                elif "id" in frame:
                    req_id = str(frame["id"])
                    fut = self._pending.get(req_id)
                    if fut is not None and not fut.done():
                        if "error" in frame:
                            err = frame["error"]
                            fut.set_exception(
                                BridgeRpcException(
                                    RpcError(
                                        code=int(err.get("code", -32000)),
                                        message=str(err.get("message", "Unknown error")),
                                        data=err.get("data"),
                                    )
                                )
                            )
                        else:
                            fut.set_result(frame.get("result"))
        except websockets.ConnectionClosed:
            pass
        finally:
            existing = self._sessions.get(session_key)
            if existing is not None and existing.ws is ws:
                self._sessions.pop(session_key, None)

    async def _handle_ping(self, params: dict[str, Any]) -> dict[str, Any]:
        return {
            "pong": True,
            "receivedAtMs": now_ms(),
            "sentAtMs": params.get("sentAtMs"),
            "bridgeVersion": __version__,
        }

    async def _handle_get_info(self, _params: dict[str, Any]) -> dict[str, Any]:
        return {
            "bridgeVersion": __version__,
            "bridgeLanguage": "python",
            "protocolVersion": PROTOCOL_VERSION,
            "connectedDeviceCount": len(self._sessions),
        }


class SimpleRelayServer:
    """Minimal stateless WebSocket relay pairing `bridge` and `device` sockets by room + token.

    Enables Antigravity Remote VM bridges (outbound-only) to communicate with Android phones.
    """

    def __init__(self, auth_token: str = "") -> None:
        self.auth_token = auth_token
        self._rooms: dict[str, dict[str, ServerConnection]] = {}
        self._server: Server | None = None

    async def start(self, host: str = "127.0.0.1", port: int = 8766) -> tuple[str, int]:
        _check_listener(host, self.auth_token)
        self._server = await ws_serve(self._handle_client, host, port)
        bound_port = self._server.sockets[0].getsockname()[1] if self._server.sockets else port
        logger.info("Moonswell Relay listening on ws://%s:%d/relay", host, bound_port)
        return host, bound_port

    async def stop(self) -> None:
        for peers in list(self._rooms.values()):
            for sock in list(peers.values()):
                await sock.close()
        self._rooms.clear()
        if self._server is not None:
            self._server.close()
            await self._server.wait_closed()
            self._server = None

    async def _handle_client(self, ws: ServerConnection) -> None:
        if self.auth_token and _extract_token(ws) != self.auth_token:
            await ws.close(code=4001, reason="Unauthorized")
            return

        req = ws.request
        qs = parse_qs(urlparse(req.path if req else "").query)
        role = (qs.get("role") or [""])[0]
        room = (qs.get("room") or ["default"])[0]
        if role not in ("bridge", "device"):
            await ws.close(code=4002, reason="Missing role=bridge|device")
            return

        peers = self._rooms.setdefault(room, {})
        peers[role] = ws
        other_role = "device" if role == "bridge" else "bridge"
        try:
            async for msg in ws:
                peer = self._rooms.get(room, {}).get(other_role)
                if peer is not None:
                    await peer.send(msg)
        except websockets.ConnectionClosed:
            pass
        finally:
            if self._rooms.get(room, {}).get(role) is ws:
                self._rooms[room].pop(role, None)
            if room in self._rooms and not self._rooms[room]:
                self._rooms.pop(room, None)
