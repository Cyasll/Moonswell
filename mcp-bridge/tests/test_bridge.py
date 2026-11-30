"""End-to-end async tests for Moonswell Bridge (Direct Mode, Auth, RPC & Relay Mode)."""

from __future__ import annotations

import asyncio
import json

import pytest
import websockets

from antigravity_bridge.hub import BridgeRpcException, DeviceHub, SimpleRelayServer
from antigravity_bridge.protocol import (
    ERR_DEVICE_DISCONNECTED,
    decode_frame,
    encode_notification,
    encode_request,
    encode_result,
    now_ms,
)


@pytest.mark.parametrize("host", ["0.0.0.0", "::", "example.invalid"])
async def test_non_loopback_listener_requires_token(host: str) -> None:
    with pytest.raises(ValueError, match="authentication token"):
        await DeviceHub().start_direct_server(host, 0)
    with pytest.raises(ValueError, match="authentication token"):
        await SimpleRelayServer().start(host, 0)


async def test_remote_relay_requires_tls() -> None:
    with pytest.raises(ValueError, match="wss"):
        await DeviceHub("demo").connect_via_relay("ws://example.invalid/relay", "demo")


async def test_direct_handshake_and_bidirectional_ping() -> None:
    hub = DeviceHub(auth_token="secret-123")
    _, port = await hub.start_direct_server("127.0.0.1", 0)
    try:
        url = f"ws://127.0.0.1:{port}/ws/device"
        async with websockets.connect(
            url, additional_headers={"Authorization": "Bearer secret-123"}
        ) as device_ws:
            # 1. Device sends hello
            await device_ws.send(
                encode_notification(
                    "device.hello",
                    {
                        "protocolVersion": "1.0",
                        "deviceId": "pixel-15-test",
                        "deviceName": "Pixel 9 Pro",
                        "appVersion": "1.0.0",
                        "androidSdk": 35,
                        "capabilities": ["system.ping", "system.get_info"],
                    },
                )
            )
            welcome = decode_frame(await device_ws.recv())
            assert welcome["method"] == "bridge.welcome"
            assert welcome["params"]["bridgeLanguage"] == "python"
            assert len(hub.connected_devices) == 1
            assert hub.connected_devices[0].device_id == "pixel-15-test"

            # 2. Device pings Bridge
            req_id, ping_frame = encode_request("system.ping", {"sentAtMs": now_ms()})
            await device_ws.send(ping_frame)
            pong = decode_frame(await device_ws.recv())
            assert pong["id"] == req_id
            assert pong["result"]["pong"] is True

            # 3. Bridge calls RPC on Device
            async def device_responder() -> None:
                incoming = decode_frame(await device_ws.recv())
                assert incoming["method"] == "system.ping"
                await device_ws.send(
                    encode_result(incoming["id"], {"pong": True, "source": "android-mock"})
                )

            responder = asyncio.create_task(device_responder())
            result = await hub.call_device("system.ping", {"sentAtMs": now_ms()})
            await responder
            assert result == {"pong": True, "source": "android-mock"}
    finally:
        await hub.stop()


async def test_unauthorized_device_rejected() -> None:
    hub = DeviceHub(auth_token="top-secret")
    _, port = await hub.start_direct_server("127.0.0.1", 0)
    try:
        url = f"ws://127.0.0.1:{port}/ws/device?token=wrong"
        async with websockets.connect(url) as ws:
            with pytest.raises(websockets.ConnectionClosed):
                await ws.recv()
            assert ws.close_code == 4001
    finally:
        await hub.stop()


async def test_call_when_no_device_connected() -> None:
    hub = DeviceHub()
    with pytest.raises(BridgeRpcException) as exc_info:
        await hub.call_device("system.ping")
    assert exc_info.value.error.code == ERR_DEVICE_DISCONNECTED


async def test_relay_mode_remote_vm_to_phone() -> None:
    relay = SimpleRelayServer(auth_token="relay-tok")
    _, relay_port = await relay.start("127.0.0.1", 0)
    hub = DeviceHub(auth_token="relay-tok")
    relay_url = f"ws://127.0.0.1:{relay_port}/relay"

    bridge_task = asyncio.create_task(hub.connect_via_relay(relay_url, room="my-phone"))
    try:
        await asyncio.sleep(0.05)
        device_url = f"{relay_url}?role=device&room=my-phone&token=relay-tok"
        async with websockets.connect(device_url) as device_ws:
            await device_ws.send(
                encode_notification(
                    "device.hello",
                    {
                        "deviceId": "android-relay-1",
                        "deviceName": "Android 15 Phone",
                        "appVersion": "1.0.0",
                        "androidSdk": 35,
                        "capabilities": ["system.ping"],
                    },
                )
            )
            welcome = json.loads(await device_ws.recv())
            assert welcome["method"] == "bridge.welcome"

            req_id, ping = encode_request("system.ping", {"sentAtMs": 100})
            await device_ws.send(ping)
            pong = json.loads(await device_ws.recv())
            assert pong["id"] == req_id
            assert pong["result"]["pong"] is True
    finally:
        bridge_task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await bridge_task
        await hub.stop()
        await relay.stop()


async def test_notify_device_rpc() -> None:
    hub = DeviceHub(auth_token="notif-tok")
    _, port = await hub.start_direct_server("127.0.0.1", 0)
    try:
        url = f"ws://127.0.0.1:{port}/ws/device?token=notif-tok"
        async with websockets.connect(url) as device_ws:
            await device_ws.send(
                encode_notification(
                    "device.hello",
                    {
                        "deviceId": "pixel-15",
                        "deviceName": "Pixel",
                        "appVersion": "0.2.0",
                        "androidSdk": 35,
                        "capabilities": ["system.ping", "notifications.notify"],
                    },
                )
            )
            await device_ws.recv()  # bridge.welcome

            async def handle_notify() -> None:
                incoming = decode_frame(await device_ws.recv())
                assert incoming["method"] == "notifications.notify"
                assert incoming["params"]["title"] == "构建完成"
                assert incoming["params"]["priority"] == "high"
                await device_ws.send(
                    encode_result(incoming["id"], {"delivered": True, "notificationId": 1001})
                )

            task = asyncio.create_task(handle_notify())
            res = await hub.notify_device("构建完成", "APK 已就绪！")
            await task
            assert res == {"delivered": True, "notificationId": 1001}
    finally:
        await hub.stop()
