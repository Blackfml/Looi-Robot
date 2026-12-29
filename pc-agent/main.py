#!/usr/bin/env python3
"""LOOI PC Agent — entrada principal.

Uso:
    python main.py                 # bandeja + janela QR
    python main.py --no-tray       # modo console (imprime o JSON do QR)
    python main.py --print-qr      # mostra o payload de pareamento e sai
"""
from __future__ import annotations

import argparse
import json
import logging
import sys
import threading
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import config as cfgmod
from server import PcAgentServer


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="LOOI PC Agent (WebSocket+TLS local)")
    parser.add_argument("--config-dir", default=None, help="Pasta de configuração (padrão: ~/.looi-pc-agent)")
    parser.add_argument("--host", default=None, help="Endereço de escuta (padrão: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=None, help="Porta (padrão: 8765)")
    parser.add_argument("--no-tray", action="store_true", help="Não abrir bandeja/janela; imprime o pareamento no console")
    parser.add_argument("--print-qr", action="store_true", help="Imprime o JSON do QR Code e encerra")
    parser.add_argument("--verbose", action="store_true")
    return parser


def main(argv=None) -> int:
    args = build_parser().parse_args(argv)
    logging.basicConfig(level=logging.DEBUG if args.verbose else logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    log = logging.getLogger("looi.main")
    try:
        cfg = cfgmod.load_or_create(base_dir=args.config_dir, port=args.port, host=args.host)
    except Exception as exc:
        print(f"Não consegui preparar o LOOI PC Agent: {exc}", file=sys.stderr)
        print("No Windows/Linux instale as dependências: pip install -r requirements.txt", file=sys.stderr)
        return 1

    payload = cfgmod.build_pairing_payload(cfg)
    if args.print_qr:
        print(json.dumps(payload, ensure_ascii=False, indent=2))
        return 0

    server = PcAgentServer(cfg)
    worker = threading.Thread(target=server.run_forever, name="looi-pc-server", daemon=True)
    worker.start()
    time.sleep(0.2)

    print(f"LOOI PC Agent rodando em wss://{cfg.host}:{cfg.port} (TLS)")
    print(f"Config: {cfg.config_path}")
    print(f"Blacklist: {cfg.blacklist_path}")
    print(f"Pareamento: host={payload['host']} porta={payload['port']} (escaneie o QR no LOOI → PC)")

    if args.no_tray:
        try:
            while worker.is_alive():
                worker.join(1.0)
        except KeyboardInterrupt:
            print("\nEncerrando LOOI PC Agent...")
            server.shutdown()
        return 0

    try:
        from tray_app import TrayApp
        app = TrayApp(cfg, server)
        app.run()
        server.shutdown()
        return 0
    except Exception as exc:
        log.warning("Bandeja/janela indisponível (%s). Rodando em modo console.", exc)
        print("Payload de pareamento (JSON para gerar QR Code):")
        print(json.dumps(payload, ensure_ascii=False))
        try:
            while worker.is_alive():
                worker.join(1.0)
        except KeyboardInterrupt:
            print("\nEncerrando LOOI PC Agent...")
            server.shutdown()
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
