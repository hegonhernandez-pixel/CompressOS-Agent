#!/usr/bin/env python3
"""
Compresso Voice Remote — Receptor local WiFi (Linux Mint / Linux / Windows 10 & 11)
Puerto por defecto: 8899
Seguridad: Lista blanca estricta de comandos (sin ejecución arbitraria) y token opcional.
"""

import argparse
import ctypes
import json
import os
import platform
import shutil
import subprocess
import time
import urllib.parse
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ALLOWED_COMMANDS = {
    "next",
    "previous",
    "volume_up",
    "volume_down",
    "pause",
    "play",
    "toggle",
    "mute",
    "fullscreen",
    "theater_mode",
    "captions",
    "next_playlist",
    "prev_playlist",
    "speed_up",
    "speed_down",
    "like_video",
    "seek_forward",
    "seek_backward",
    "scroll_down",
    "scroll_up",
    "browser_back",
    "reload_page",
    "close_tab",
    "open_youtube",
    "open_facebook",
    "search",
}

IS_WINDOWS = platform.system().lower() == "windows"
IS_LINUX = platform.system().lower() == "linux"


# --- Windows Win32 SendInput helpers (zero external dependencies) ---
if IS_WINDOWS:
    user32 = ctypes.windll.user32
    INPUT_KEYBOARD = 1
    KEYEVENTF_KEYUP = 0x0002
    VK_SHIFT = 0x10
    VK_CONTROL = 0x11
    VK_MENU = 0x12
    VK_SPACE = 0x20
    VK_LEFT = 0x25
    VK_UP = 0x26
    VK_RIGHT = 0x27
    VK_DOWN = 0x28
    VK_VOLUME_MUTE = 0xAD
    VK_VOLUME_DOWN = 0xAE
    VK_VOLUME_UP = 0xAF
    VK_MEDIA_NEXT_TRACK = 0xB0
    VK_MEDIA_PREV_TRACK = 0xB1
    VK_MEDIA_PLAY_PAUSE = 0xB3

    class KEYBDINPUT(ctypes.Structure):
        _fields_ = [
            ("wVk", ctypes.c_ushort),
            ("wScan", ctypes.c_ushort),
            ("dwFlags", ctypes.c_ulong),
            ("time", ctypes.c_ulong),
            ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong)),
        ]

    class INPUT(ctypes.Structure):
        class _I(ctypes.Union):
            _fields_ = [("ki", KEYBDINPUT)]

        _anonymous_ = ("_i",)
        _fields_ = [("type", ctypes.c_ulong), ("_i", _I)]

    def win_press_combo(*vk_codes: int) -> None:
        inputs = []
        for vk in vk_codes:
            inputs.append(INPUT(type=INPUT_KEYBOARD, ki=KEYBDINPUT(wVk=vk, dwFlags=0)))
        for vk in reversed(vk_codes):
            inputs.append(
                INPUT(type=INPUT_KEYBOARD, ki=KEYBDINPUT(wVk=vk, dwFlags=KEYEVENTF_KEYUP))
            )
        arr = (INPUT * len(inputs))(*inputs)
        user32.SendInput(len(inputs), arr, ctypes.sizeof(INPUT))


def dispatch_linux_command(cmd: str, target_platform: str, query: str) -> str:
    has_xdotool = shutil.which("xdotool") is not None
    has_playerctl = shutil.which("playerctl") is not None
    has_pactl = shutil.which("pactl") is not None

    def xdo_key(key_combo: str) -> None:
        if has_xdotool:
            subprocess.run(["xdotool", "key", "--clearmodifiers", key_combo], check=False)

    if cmd == "next":
        if target_platform == "facebook":
            # Facebook Watch / Reels: Down arrow or J advances to next video
            xdo_key("Down")
        elif target_platform == "youtube":
            xdo_key("shift+n")
        else:
            if has_xdotool:
                xdo_key("shift+n")
                xdo_key("Down")
            elif has_playerctl:
                subprocess.run(["playerctl", "next"], check=False)
        return "linux:next"

    if cmd == "previous":
        if target_platform == "facebook":
            xdo_key("Up")
        elif target_platform == "youtube":
            xdo_key("shift+p")
        else:
            if has_xdotool:
                xdo_key("shift+p")
                xdo_key("Up")
            elif has_playerctl:
                subprocess.run(["playerctl", "previous"], check=False)
        return "linux:previous"

    if cmd == "next_playlist":
        xdo_key("shift+n")
        return "linux:next_playlist"

    if cmd == "prev_playlist":
        xdo_key("shift+p")
        return "linux:prev_playlist"

    if cmd in ("pause", "play", "toggle"):
        if has_xdotool:
            xdo_key("k" if target_platform == "youtube" else "space")
        elif has_playerctl:
            action = "play-pause" if cmd == "toggle" else cmd
            subprocess.run(["playerctl", action], check=False)
        return f"linux:{cmd}"

    if cmd == "volume_up":
        if has_pactl:
            subprocess.run(["pactl", "set-sink-volume", "@DEFAULT_SINK@", "+5%"], check=False)
        else:
            xdo_key("XF86AudioRaiseVolume")
        return "linux:volume_up"

    if cmd == "volume_down":
        if has_pactl:
            subprocess.run(["pactl", "set-sink-volume", "@DEFAULT_SINK@", "-5%"], check=False)
        else:
            xdo_key("XF86AudioLowerVolume")
        return "linux:volume_down"

    if cmd == "mute":
        if has_pactl:
            subprocess.run(["pactl", "set-sink-mute", "@DEFAULT_SINK@", "toggle"], check=False)
        else:
            xdo_key("m")
        return "linux:mute"

    if cmd == "fullscreen":
        xdo_key("f")
        return "linux:fullscreen"

    if cmd == "theater_mode":
        xdo_key("t")
        return "linux:theater_mode"

    if cmd == "captions":
        xdo_key("c")
        return "linux:captions"

    if cmd == "speed_up":
        xdo_key("shift+period")
        return "linux:speed_up"

    if cmd == "speed_down":
        xdo_key("shift+comma")
        return "linux:speed_down"

    if cmd == "like_video":
        xdo_key("l")
        return "linux:like_video"

    if cmd == "scroll_down":
        xdo_key("Down")
        return "linux:scroll_down"

    if cmd == "scroll_up":
        xdo_key("Up")
        return "linux:scroll_up"

    if cmd == "seek_forward":
        xdo_key("Right")
        return "linux:seek_forward"

    if cmd == "seek_backward":
        xdo_key("Left")
        return "linux:seek_backward"

    if cmd == "browser_back":
        xdo_key("alt+Left")
        return "linux:browser_back"

    if cmd == "reload_page":
        xdo_key("ctrl+r")
        return "linux:reload_page"

    if cmd == "close_tab":
        xdo_key("ctrl+w")
        return "linux:close_tab"

    if cmd == "open_youtube":
        webbrowser.open("https://www.youtube.com")
        return "linux:open_youtube"

    if cmd == "open_facebook":
        webbrowser.open("https://www.facebook.com/watch")
        return "linux:open_facebook"

    if cmd == "search" and query:
        encoded = urllib.parse.quote_plus(query)
        if target_platform == "facebook":
            webbrowser.open(f"https://www.facebook.com/search/videos/?q={encoded}")
        else:
            webbrowser.open(f"https://www.youtube.com/results?search_query={encoded}")
        return "linux:search"

    return "linux:noop"


def dispatch_windows_command(cmd: str, target_platform: str, query: str) -> str:
    if not IS_WINDOWS:
        return "unsupported"

    if cmd == "next":
        if target_platform == "facebook":
            win_press_combo(VK_DOWN)
        elif target_platform == "youtube":
            win_press_combo(VK_SHIFT, ord("N"))
        else:
            win_press_combo(VK_SHIFT, ord("N"))
            time.sleep(0.05)
            win_press_combo(VK_DOWN)
        return "win:next"

    if cmd == "previous":
        if target_platform == "facebook":
            win_press_combo(VK_UP)
        elif target_platform == "youtube":
            win_press_combo(VK_SHIFT, ord("P"))
        else:
            win_press_combo(VK_SHIFT, ord("P"))
            time.sleep(0.05)
            win_press_combo(VK_UP)
        return "win:previous"

    if cmd == "next_playlist":
        win_press_combo(VK_SHIFT, ord("N"))
        return "win:next_playlist"

    if cmd == "prev_playlist":
        win_press_combo(VK_SHIFT, ord("P"))
        return "win:prev_playlist"

    if cmd in ("pause", "play", "toggle"):
        win_press_combo(ord("K") if target_platform == "youtube" else VK_SPACE)
        return f"win:{cmd}"

    if cmd == "volume_up":
        win_press_combo(VK_VOLUME_UP)
        return "win:volume_up"

    if cmd == "volume_down":
        win_press_combo(VK_VOLUME_DOWN)
        return "win:volume_down"

    if cmd == "mute":
        win_press_combo(VK_VOLUME_MUTE)
        return "win:mute"

    if cmd == "fullscreen":
        win_press_combo(ord("F"))
        return "win:fullscreen"

    if cmd == "theater_mode":
        win_press_combo(ord("T"))
        return "win:theater_mode"

    if cmd == "captions":
        win_press_combo(ord("C"))
        return "win:captions"

    if cmd == "speed_up":
        win_press_combo(VK_SHIFT, 0xBE)  # '>'
        return "win:speed_up"

    if cmd == "speed_down":
        win_press_combo(VK_SHIFT, 0xBC)  # '<'
        return "win:speed_down"

    if cmd == "like_video":
        win_press_combo(ord("L"))
        return "win:like_video"

    if cmd == "scroll_down":
        win_press_combo(VK_DOWN)
        return "win:scroll_down"

    if cmd == "scroll_up":
        win_press_combo(VK_UP)
        return "win:scroll_up"

    if cmd == "seek_forward":
        win_press_combo(VK_RIGHT)
        return "win:seek_forward"

    if cmd == "seek_backward":
        win_press_combo(VK_LEFT)
        return "win:seek_backward"

    if cmd == "browser_back":
        win_press_combo(VK_MENU, VK_LEFT)
        return "win:browser_back"

    if cmd == "reload_page":
        win_press_combo(VK_CONTROL, ord("R"))
        return "win:reload_page"

    if cmd == "close_tab":
        win_press_combo(VK_CONTROL, ord("W"))
        return "win:close_tab"

    if cmd == "open_youtube":
        webbrowser.open("https://www.youtube.com")
        return "win:open_youtube"

    if cmd == "open_facebook":
        webbrowser.open("https://www.facebook.com/watch")
        return "win:open_facebook"

    if cmd == "search" and query:
        encoded = urllib.parse.quote_plus(query)
        if target_platform == "facebook":
            webbrowser.open(f"https://www.facebook.com/search/videos/?q={encoded}")
        else:
            webbrowser.open(f"https://www.youtube.com/results?search_query={encoded}")
        return "win:search"

    return "win:noop"


def execute_safe_command(cmd: str, target_platform: str, query: str) -> str:
    if cmd not in ALLOWED_COMMANDS:
        raise ValueError(f"Comando no permitido: {cmd}")
    if IS_WINDOWS:
        return dispatch_windows_command(cmd, target_platform, query)
    if IS_LINUX:
        return dispatch_linux_command(cmd, target_platform, query)
    return "unsupported_os"


class CompressoHandler(BaseHTTPRequestHandler):
    expected_token: str = ""
    control_html_path: Path = Path(__file__).parent / "control.html"

    def _send_json(self, code: int, payload: dict) -> None:
        data = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(data)

    def _is_authorized(self, query_params: dict, body_token: str = "") -> bool:
        if not self.expected_token:
            return True
        bearer = self.headers.get("Authorization", "").removeprefix("Bearer ").strip()
        x_token = self.headers.get("X-Auth-Token", "").strip()
        q_token = (query_params.get("token") or [""])[0].strip()
        return self.expected_token in (bearer, x_token, q_token, body_token.strip())

    def do_OPTIONS(self) -> None:
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Auth-Token")
        self.end_headers()

    def do_GET(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        query_params = urllib.parse.parse_qs(parsed.query)
        path = parsed.path.rstrip("/") or "/"

        if path == "/":
            if self.control_html_path.exists():
                html = self.control_html_path.read_bytes()
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(html)))
                self.end_headers()
                self.wfile.write(html)
            else:
                self._send_json(200, {"service": "CompressoVoiceRemote", "port": self.server.server_port})
            return

        if path in ("/status", "/health"):
            self._send_json(
                200,
                {
                    "status": "ok",
                    "os": platform.system(),
                    "commands": sorted(ALLOWED_COMMANDS),
                },
            )
            return

        if path == "/routes":
            routes = [f"/{c}" for c in sorted(ALLOWED_COMMANDS)] + [
                "/cmd/{action}",
                "/youtube/{action}",
                "/facebook/{action}",
                "/command",
                "/status",
                "/routes",
            ]
            self._send_json(200, {"count": len(routes), "routes": [{"path": r} for r in routes]})
            return

        if not self._is_authorized(query_params):
            self._send_json(401, {"ok": False, "error": "Unauthorized"})
            return

        cmd = None
        explicit_platform = None
        if path.startswith("/cmd/"):
            cmd = path.removeprefix("/cmd/").strip("/")
        elif path.startswith("/youtube/"):
            cmd = path.removeprefix("/youtube/").strip("/")
            explicit_platform = "youtube"
        elif path.startswith("/facebook/"):
            cmd = path.removeprefix("/facebook/").strip("/")
            explicit_platform = "facebook"
        elif path == "/command":
            cmd = (query_params.get("c") or query_params.get("command") or [""])[0]
        else:
            candidate = path.lstrip("/")
            if candidate in ALLOWED_COMMANDS:
                cmd = candidate

        if not cmd or cmd not in ALLOWED_COMMANDS:
            self._send_json(404, {"ok": False, "error": f"Ruta o comando desconocido: {path}"})
            return

        target_platform = explicit_platform or (query_params.get("platform") or ["auto"])[0]
        q_text = (query_params.get("q") or query_params.get("query") or [""])[0]
        detail = execute_safe_command(cmd, target_platform, q_text)
        self._send_json(200, {"ok": True, "command": cmd, "platform": target_platform, "detail": detail})

    def do_POST(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        query_params = urllib.parse.parse_qs(parsed.query)
        length = int(self.headers.get("Content-Length", "0"))
        raw_body = self.rfile.read(length).decode("utf-8") if length > 0 else "{}"

        try:
            data = json.loads(raw_body) if raw_body.strip() else {}
        except json.JSONDecodeError:
            self._send_json(400, {"ok": False, "error": "JSON inválido"})
            return

        if not self._is_authorized(query_params, str(data.get("token", ""))):
            self._send_json(401, {"ok": False, "error": "Unauthorized"})
            return

        explicit_platform = None
        cmd = str(data.get("command") or data.get("action") or "").strip()
        if parsed.path.startswith("/cmd/"):
            cmd = cmd or parsed.path.removeprefix("/cmd/").strip("/")
        elif parsed.path.startswith("/youtube/"):
            cmd = cmd or parsed.path.removeprefix("/youtube/").strip("/")
            explicit_platform = "youtube"
        elif parsed.path.startswith("/facebook/"):
            cmd = cmd or parsed.path.removeprefix("/facebook/").strip("/")
            explicit_platform = "facebook"

        if cmd not in ALLOWED_COMMANDS:
            self._send_json(404, {"ok": False, "error": f"Comando no permitido: {cmd}"})
            return

        target_platform = explicit_platform or str(data.get("platform") or "auto")
        q_text = str(data.get("query") or data.get("q") or "")
        detail = execute_safe_command(cmd, target_platform, q_text)
        self._send_json(200, {"ok": True, "command": cmd, "platform": target_platform, "detail": detail})


def main() -> None:
    parser = argparse.ArgumentParser(description="Compresso Voice Remote Local Server")
    parser.add_argument("--host", default="0.0.0.0", help="IP local de escucha (0.0.0.0 para LAN)")
    parser.add_argument("--port", type=int, default=8899, help="Puerto HTTP local (por defecto 8899)")
    parser.add_argument("--token", default="", help="Token opcional de autorización")
    args = parser.parse_args()

    CompressoHandler.expected_token = args.token
    server = ThreadingHTTPServer((args.host, args.port), CompressoHandler)
    print(f"Compresso Voice Remote escuchando en http://{args.host}:{args.port} ({platform.system()})")
    print("Solo red local WiFi. No exponer directamente a Internet.")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nServidor detenido.")
        server.server_close()


if __name__ == "__main__":
    main()
