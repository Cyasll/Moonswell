# Moonswell Mobile Protocol Specification (v1.0)

This document describes the historical WebSocket protocol used by the [Python reference bridge](../mcp-bridge/). Android 1.0.3 release builds disable computer pairing. The [Android debug protocol](../android-app/docs/computer-link-v1.md) is a separate experiment. See [MCP Bridge plans](../TODO.md#english) for the proposed macOS and Codex integration.

## 1. Transport

Messages use UTF-8 JSON frames and JSON-RPC 2.0. Direct and relay listeners bind to loopback by default. To listen on other addresses, provide an authentication token. For remote access, terminate TLS at a trusted reverse proxy. Remote relay clients use WSS.

- **Direct mode.** The bridge hosts a WebSocket server, for example at `ws://<host>:8765/ws/device`. The Android app connects to it.
- **Relay mode.** The bridge and app both connect outbound to a stateless relay. The relay pairs the `bridge` and `device` sessions by matching their `room` and `token`. All inbound traffic goes to the relay.

## 2. Authentication and handshake

Send the token in the `Authorization: Bearer <token>` header during WebSocket upgrade. Clients that cannot set headers can use the `?token=<token>` query parameter.

As soon as the socket opens, the Android app sends a `device.hello` notification.

```json
{
  "jsonrpc": "2.0",
  "method": "device.hello",
  "params": {
    "protocolVersion": "1.0",
    "deviceId": "android-pixel-9-a1b2c3",
    "deviceName": "Pixel 9 Pro",
    "appVersion": "1.0.0",
    "androidSdk": 35,
    "capabilities": [
      "system.ping"
    ]
  }
}
```

The bridge replies with a `bridge.welcome` notification.

```json
{
  "jsonrpc": "2.0",
  "method": "bridge.welcome",
  "params": {
    "bridgeVersion": "1.0.0",
    "bridgeLanguage": "python",
    "serverTimeMs": 1764089000000,
    "acceptedCapabilities": [
      "system.ping"
    ]
  }
}
```

## 3. Tool calls

### Request

The bridge sends requests to the app. The app can also send diagnostic requests to the bridge.

```json
{
  "jsonrpc": "2.0",
  "id": "req_01JXYZ",
  "method": "system.ping",
  "params": {
    "sentAtMs": 1764089001000
  }
}
```

### Success response

```json
{
  "jsonrpc": "2.0",
  "id": "req_01JXYZ",
  "result": {
    "pong": true,
    "receivedAtMs": 1764089001012,
    "appVersion": "1.0.0"
  }
}
```

### Error response

```json
{
  "jsonrpc": "2.0",
  "id": "req_01JXYZ",
  "error": {
    "code": -32001,
    "message": "Permission not granted: READ_MEDIA_IMAGES",
    "data": {
      "requiredPermission": "android.permission.READ_MEDIA_IMAGES"
    }
  }
}
```

### Error codes

| Code | Meaning |
| :--- | :--- |
| `-32700` | Parse error (invalid JSON) |
| `-32600` | Invalid JSON-RPC request |
| `-32601` | Unknown method or capability |
| `-32602` | Invalid params |
| `-32001` | Android permission missing |
| `-32002` | A protection rule blocked the action, for example on a sensitive payment screen |
| `-32003` | The user declined the request or confirmation timed out |
| `-32004` | Target device disconnected |

## 4. Available and proposed methods

### Available in 1.0

- `system.ping` checks connectivity and round-trip latency.
- `system.get_info` returns app and Android metadata.
- `notifications.notify` posts a local Android notification, for example when a task finishes.
  - Parameters are `{"title": "string", "body": "string", "priority": "high" | "normal"}`.
  - The result is `{"delivered": true, "notificationId": 1001}`. If the app needs the `POST_NOTIFICATIONS` permission, the method returns `-32001`.

### Proposed methods

- **Sensors and device state**
  - `device.get_status`
  - `notifications.list_recent`
  - `clipboard.get` / `clipboard.set`
- **Assistant actions**
  - `apps.list` / `apps.launch`
  - `calendar.list_events` / `calendar.create_event`
  - `clock.set_alarm` / `clock.set_timer`
  - `photos.list` / `photos.read`
- **Remote accessibility**
  - `screen.get_ui_tree` / `screen.take_screenshot`
  - `input.tap` / `input.long_press` / `input.swipe` / `input.text` / `input.global_action`
