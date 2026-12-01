"""CLI entrypoint for Moonswell Bridge (direct server, relay server, and MCP mode)."""

from __future__ import annotations

import argparse
import asyncio
import logging
import signal
import sys

from .hub import DeviceHub, SimpleRelayServer


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="moonswell-bridge",
        description="Moonswell — Reference Python Bridge",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    serve_cmd = sub.add_parser("serve", help="Run Direct Mode WebSocket bridge server")
    serve_cmd.add_argument("--host", default="127.0.0.1")
    serve_cmd.add_argument("--port", type=int, default=8765)
    serve_cmd.add_argument("--token", default="", help="Optional shared Bearer token")

    relay_cmd = sub.add_parser("relay", help="Run lightweight stateless Relay server (for Remote VM)")
    relay_cmd.add_argument("--host", default="127.0.0.1")
    relay_cmd.add_argument("--port", type=int, default=8766)
    relay_cmd.add_argument("--token", default="", help="Optional shared Bearer token")

    join_cmd = sub.add_parser("join-relay", help="Connect Bridge outbound to a Relay (Remote VM mode)")
    join_cmd.add_argument("--relay-url", required=True, help="e.g. wss://relay.example.com/relay")
    join_cmd.add_argument("--room", default="default")
    join_cmd.add_argument("--token", default="")

    return parser


async def _wait_forever() -> None:
    stop_event = asyncio.Event()
    loop = asyncio.get_running_loop()
    for sig in (signal.SIGINT, signal.SIGTERM):
        try:
            loop.add_signal_handler(sig, stop_event.set)
        except NotImplementedError:
            pass
    await stop_event.wait()


async def _run(args: argparse.Namespace) -> None:
    if args.command == "serve":
        hub = DeviceHub(auth_token=args.token)
        host, port = await hub.start_direct_server(args.host, args.port)
        print(f"Moonswell Bridge (Direct Mode) running at ws://{host}:{port}/ws/device", flush=True)
        try:
            await _wait_forever()
        finally:
            await hub.stop()
    elif args.command == "relay":
        relay = SimpleRelayServer(auth_token=args.token)
        host, port = await relay.start(args.host, args.port)
        print(f"Moonswell Relay running at ws://{host}:{port}/relay", flush=True)
        try:
            await _wait_forever()
        finally:
            await relay.stop()
    elif args.command == "join-relay":
        hub = DeviceHub(auth_token=args.token)
        await hub.connect_via_relay(args.relay_url, args.room)


def main(argv: list[str] | None = None) -> int:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(message)s")
    args = build_parser().parse_args(argv)
    try:
        asyncio.run(_run(args))
        return 0
    except KeyboardInterrupt:
        return 0


if __name__ == "__main__":
    sys.exit(main())
