# -*- coding: utf-8 -*-
"""Сервер «Ближе, чем кажется» на этом компьютере.

Телефоны в той же сети ходят на http://<IP этого ПК>:8765
и переписываются через общие чаты.
"""

from __future__ import annotations

import hashlib
import json
import math
import secrets
import threading
import uuid
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

HOST = "0.0.0.0"
PORT = 8765
ROOT = Path(__file__).resolve().parent
STORE = ROOT / "store.json"
LOCK = threading.Lock()
DATA: dict | None = None

PRESETS = {
    "f1": {"hair": "#E6B15A", "skin": "#F6C7AE", "shirt": "#F85888", "bg": "#FFD6E8"},
    "f2": {"hair": "#3C2A2A", "skin": "#F3C6AE", "shirt": "#C45A78", "bg": "#FFE4F0"},
    "f3": {"hair": "#A84848", "skin": "#F6D0C0", "shirt": "#E07A92", "bg": "#FFF0F4"},
    "f4": {"hair": "#6B3A2A", "skin": "#F0C0A4", "shirt": "#7A4EA3", "bg": "#F3E8FF"},
    "m1": {"hair": "#2A2420", "skin": "#E0B089", "shirt": "#3E6B8A", "bg": "#E7F0FA"},
    "m2": {"hair": "#4A3428", "skin": "#D7A888", "shirt": "#2F6B4F", "bg": "#E7F6EE"},
    "m3": {"hair": "#1E1E1E", "skin": "#C99878", "shirt": "#44556A", "bg": "#EEF2F6"},
    "m4": {"hair": "#8A4B22", "skin": "#E2B896", "shirt": "#8A5A44", "bg": "#F8EDE4"},
}
PHOTOS = ROOT / "photos"
CONFIRM_CODE = "1234"
REASONS = {"spam", "insult", "fake", "other"}
REPLIES = [
    "О, привет! Ты тоже где-то рядом?",
    "Привет. Как проходит день?",
    "Звучит здорово. Расскажешь ещё?",
    "Я сейчас недалеко, пиши.",
]


def now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def hash_pw(password: str, salt: str) -> str:
    return hashlib.sha256(f"{salt}:{password}".encode()).hexdigest()


def haversine(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    radius = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dphi / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * radius * math.asin(math.sqrt(a))


def look_svg(look: dict) -> str:
    hair = look.get("hair", "#E6B15A")
    skin = look.get("skin", "#F3C3A8")
    shirt = look.get("shirt", "#1F6F78")
    bg = look.get("bg", "#FFD6E8")
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">
  <rect width="200" height="200" fill="{bg}"/>
  <circle cx="100" cy="168" r="70" fill="{shirt}"/>
  <circle cx="100" cy="78" r="46" fill="{hair}"/>
  <circle cx="100" cy="96" r="38" fill="{skin}"/>
  <circle cx="86" cy="96" r="4" fill="#3A2428"/>
  <circle cx="114" cy="96" r="4" fill="#3A2428"/>
</svg>'''


def presets(email: str) -> dict:
    options = [
        {"hair": "#E6B15A", "shirt": "#F85888", "bg": "#FFD6E8", "skin": "#F6C7AE"},
        {"hair": "#3C2A2A", "shirt": "#7A4EA3", "bg": "#F3E8FF", "skin": "#F3C6AE"},
        {"hair": "#A84848", "shirt": "#E07A92", "bg": "#FFF0F4", "skin": "#F6D0C0"},
        {"hair": "#2A2420", "shirt": "#3E6B8A", "bg": "#E7F0FA", "skin": "#E0B089"},
        {"hair": "#C47A2A", "shirt": "#2F6B4F", "bg": "#E7F6EE", "skin": "#F0C2A6"},
    ]
    return options[hashlib.sha256(email.encode()).digest()[0] % len(options)]


def seed() -> dict:
    people = [
        ("550e8400-e29b-41d4-a716-446655440000", "Джолин", 21, "Наполовину ангел — лучший в мире!", 55.796, 37.622),
        ("550e8400-e29b-41d4-a716-446655440001", "Алиса", 23, "Люблю утренний кофе и длинные прогулки.", 55.820, 37.600),
        ("550e8400-e29b-41d4-a716-446655440002", "Марат", 24, "Бегаю в парке и ищу компанию на настолки.", 55.760, 37.680),
        ("550e8400-e29b-41d4-a716-446655440003", "Софья", 20, "Рисую, слушаю инди и опаздываю красиво.", 55.730, 37.590),
        ("550e8400-e29b-41d4-a716-446655440004", "Лев", 27, "Готовлю пасту и спорю про кино.", 55.700, 37.710),
    ]
    users = []
    for uid, name, age, bio, lat, lon in people:
        users.append({
            "user_id": uid,
            "email": None,
            "password_hash": None,
            "salt": None,
            "name": name,
            "age": age,
            "bio": bio,
            "is_online": True,
            "is_seed": True,
            "lat": lat,
            "lon": lon,
            "look": presets(name),
        })
    salt = "demo-salt"
    users.append({
        "user_id": "a1b2c3d4-e5f6-4789-a012-3456789abcde",
        "email": "demo@mail.ru",
        "password_hash": hash_pw("123456", salt),
        "salt": salt,
        "name": "Алекс",
        "age": 22,
        "bio": "Ищу, с кем выпить кофе после пар.",
        "is_online": True,
            "is_seed": False,
            "lat": None,
            "lon": None,
            "has_location": False,
            "look": presets("demo@mail.ru"),
    })
    return {
        "users": users,
        "sessions": {},
        "chats": [{
            "chat_id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
            "members": ["a1b2c3d4-e5f6-4789-a012-3456789abcde", "550e8400-e29b-41d4-a716-446655440000"],
            "messages": [{
                "message_id": 1045,
                "sender_id": "550e8400-e29b-41d4-a716-446655440000",
                "text": "Привет!",
                "timestamp": "2023-10-25T14:30:00Z",
                "is_read": False,
            }],
        }],
        "blocks": [],
        "reports": [],
        "pending": {},
        "next_message_id": 1046,
    }


def db() -> dict:
    global DATA
    if DATA is None:
        DATA = json.loads(STORE.read_text(encoding="utf-8")) if STORE.exists() else seed()
        save()
    return DATA


def save() -> None:
    STORE.write_text(json.dumps(DATA, ensure_ascii=False, indent=2), encoding="utf-8")


def find_user(data: dict, user_id: str) -> dict | None:
    return next((user for user in data["users"] if user["user_id"] == user_id), None)


def blocked_ids(data: dict, user_id: str) -> set[str]:
    hidden = set()
    for row in data["blocks"]:
        if row["blocker_id"] == user_id:
            hidden.add(row["blocked_id"])
        elif row["blocked_id"] == user_id:
            hidden.add(row["blocker_id"])
    return hidden


def is_blocked(data: dict, a: str, b: str) -> bool:
    return b in blocked_ids(data, a)


def preset_id(user: dict) -> str | None:
    if user.get("has_photo"):
        return None
    chosen = user.get("avatar_preset")
    if chosen in PRESETS:
        return chosen
    keys = list(PRESETS)
    return keys[sum(ord(char) for char in user["user_id"]) % len(keys)]


def public_user(user: dict, lat: float | None = None, lon: float | None = None) -> dict:
    rev = int(user.get("avatar_rev") or 0)
    item = {
        "user_id": user["user_id"],
        "name": user["name"],
        "age": user["age"],
        "avatar_url": f"/assets/avatar/{user['user_id']}?v={rev}",
        "avatar_preset": preset_id(user),
        "has_photo": bool(user.get("has_photo")),
        "avatar_rev": rev,
        "bio": user["bio"],
        "is_online": user.get("is_online", False),
    }
    if lat is not None and lon is not None and user.get("lat") is not None and user.get("lon") is not None:
        km = haversine(lat, lon, user["lat"], user["lon"])
        item["distance_km"] = round(km, 2 if km < 10 else 1)
    return item


class Handler(BaseHTTPRequestHandler):
    server_version = "BlizheServer/1.0"

    def log_message(self, fmt: str, *args) -> None:
        print(f"[{self.log_date_time_string()}] {self.address_string()} {fmt % args}")

    def send_json(self, code: int, obj: dict) -> None:
        raw = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(raw)

    def read_json(self) -> dict:
        length = int(self.headers.get("Content-Length") or 0)
        if length > 1_000_000:
            raise ValueError("Слишком большое тело запроса")
        raw = self.rfile.read(length) if length else b""
        if not raw:
            return {}
        data = json.loads(raw.decode())
        if not isinstance(data, dict):
            raise ValueError("Ожидался JSON-объект")
        return data

    def current_user(self, data: dict) -> dict | None:
        header = self.headers.get("Authorization") or ""
        if not header.startswith("Bearer "):
            return None
        uid = data["sessions"].get(header[7:].strip())
        return find_user(data, uid) if uid else None

    def require_user(self, data: dict) -> dict | None:
        user = self.current_user(data)
        if not user:
            self.send_json(401, {"error": "Нужно войти"})
        return user

    def do_GET(self) -> None:  # noqa: N802
        self.route("GET")

    def do_POST(self) -> None:  # noqa: N802
        self.route("POST")

    def do_PUT(self) -> None:  # noqa: N802
        self.route("PUT")

    def do_PATCH(self) -> None:  # noqa: N802
        self.route("PATCH")

    def do_DELETE(self) -> None:  # noqa: N802
        self.route("DELETE")

    def route(self, method: str) -> None:
        try:
            parsed = urlparse(self.path)
            path = parsed.path.rstrip("/") or "/"
            query = parse_qs(parsed.query)
            if path == "/favicon.ico":
                self.send_response(204)
                self.end_headers()
                return
            if path.startswith("/assets/avatar/"):
                name = path.rsplit("/", 1)[-1].split("?")[0]
                self.avatar(name.split(".")[0])
                return
            if path.startswith("/api/"):
                self.api(method, path, query)
                return
            self.send_json(404, {"error": "Не найдено"})
        except json.JSONDecodeError:
            self.send_json(400, {"error": "Некорректный JSON"})
        except ValueError as exc:
            self.send_json(400, {"error": str(exc)})
        except Exception as exc:  # noqa: BLE001
            self.send_json(500, {"error": f"Внутренняя ошибка: {exc}"})

    def avatar(self, user_id: str) -> None:
        with LOCK:
            user = find_user(db(), user_id)
            photo = PHOTOS / f"{user_id}.jpg"
            if user and user.get("has_photo") and photo.exists():
                body = photo.read_bytes()
                content_type = "image/jpeg"
            else:
                chosen = PRESETS.get((user or {}).get("avatar_preset") or "") or PRESETS["f1"]
                body = look_svg(chosen).encode()
                content_type = "image/svg+xml; charset=utf-8"
        self.send_response(200)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-cache")
        self.end_headers()
        self.wfile.write(body)

    def api(self, method: str, path: str, query: dict) -> None:
        with LOCK:
            data = db()
            if path == "/api/v1/health" and method == "GET":
                self.send_json(200, {"ok": True})
                return
            if path == "/api/v1/register" and method == "POST":
                self.register(data)
                return
            if path == "/api/v1/register/confirm" and method == "POST":
                self.confirm_register(data)
                return
            if path == "/api/v1/login" and method == "POST":
                self.login(data)
                return
            if path == "/api/v1/logout" and method == "POST":
                self.logout(data)
                return
            me = self.require_user(data)
            if not me:
                return
            if path == "/api/v1/users/feed" and method == "GET":
                self.feed(data, me, query)
                return
            if path == "/api/v1/users/me/location" and method == "POST":
                self.save_location(me)
                return
            if path == "/api/v1/users/me/avatar" and method == "PUT":
                self.set_preset(me)
                return
            if path == "/api/v1/users/me/avatar" and method == "POST":
                self.set_photo(me)
                return
            if path == "/api/v1/users/me" and method == "GET":
                self.send_json(200, public_user(me))
                return
            if path == "/api/v1/users/me" and method in {"PUT", "PATCH", "POST"}:
                self.patch_me(data, me)
                return
            if path == "/api/v1/users/blocked" and method == "GET":
                self.blocked(data, me)
                return
            if path == "/api/v1/chats" and method == "GET":
                self.chat_list(data, me)
                return
            if path == "/api/v1/chats" and method == "POST":
                self.open_chat(data, me)
                return
            parts = path.split("/")
            if len(parts) >= 5 and parts[3] == "users":
                user_id = parts[4]
                if len(parts) == 5 and method == "GET":
                    self.user_detail(data, me, user_id)
                    return
                if len(parts) == 6 and parts[5] == "block" and method == "POST":
                    self.block(data, me, user_id)
                    return
                if len(parts) == 6 and parts[5] == "block" and method == "DELETE":
                    self.unblock(data, me, user_id)
                    return
                if len(parts) == 6 and parts[5] == "reports" and method == "POST":
                    self.report(data, me, user_id)
                    return
            if len(parts) >= 6 and parts[3] == "chats" and parts[5] == "messages":
                chat_id = parts[4]
                if len(parts) == 6 and method == "GET":
                    self.messages(data, me, chat_id, query)
                    return
                if len(parts) == 6 and method == "POST":
                    self.send_message(data, me, chat_id)
                    return
                if len(parts) == 7 and parts[6] == "poll" and method == "GET":
                    self.poll(data, me, chat_id, query)
                    return
            self.send_json(404, {"error": "Маршрут не найден"})

    def register(self, data: dict) -> None:
        email, password = self._credentials()
        if email is None:
            return
        salt = secrets.token_hex(8)
        data.setdefault("pending", {})[email] = {
            "salt": salt,
            "password_hash": hash_pw(password, salt),
            "created_at": now_iso(),
        }
        save()
        self.send_json(200, {"confirmation_required": True})

    def confirm_register(self, data: dict) -> None:
        body = self.read_json()
        email = str(body.get("email") or "").strip().lower()
        password = str(body.get("password") or "")
        code = str(body.get("code") or "").strip()
        if code != CONFIRM_CODE:
            self.send_json(400, {"error": "Неверный код"})
            return
        pending = data.get("pending", {}).get(email)
        if not pending or hash_pw(password, pending["salt"]) != pending["password_hash"]:
            self.send_json(400, {"error": "Сначала начните регистрацию"})
            return
        if any(user.get("email") == email for user in data["users"]):
            self.send_json(409, {"error": "Такая почта уже зарегистрирована"})
            return
        salt = secrets.token_hex(8)
        user = {
            "user_id": str(uuid.uuid4()),
            "email": email,
            "password_hash": hash_pw(password, salt),
            "salt": salt,
            "name": email.split("@")[0][:40],
            "age": 18,
            "bio": "",
            "is_online": True,
            "is_seed": False,
            "lat": None,
            "lon": None,
            "has_location": False,
            "look": presets(email),
        }
        data["users"].append(user)
        data.get("pending", {}).pop(email, None)
        token = secrets.token_urlsafe(24)
        data["sessions"][token] = user["user_id"]
        save()
        self.send_json(200, {"user_id": user["user_id"], "token": token})

    def _credentials(self):
        body = self.read_json()
        email = str(body.get("email") or "").strip().lower()
        password = str(body.get("password") or "")
        if "@" not in email or "." not in email.split("@")[-1]:
            self.send_json(400, {"error": "Нужна почта вида name@mail.ru"})
            return None, None
        if len(password) < 4:
            self.send_json(400, {"error": "Пароль должен быть не короче 4 символов"})
            return None, None
        data = db()
        if any(user.get("email") == email for user in data["users"]):
            self.send_json(409, {"error": "Такая почта уже зарегистрирована"})
            return None, None
        return email, password

    def login(self, data: dict) -> None:
        body = self.read_json()
        email = str(body.get("email") or "").strip().lower()
        password = str(body.get("password") or "")
        user = next((item for item in data["users"] if item.get("email") == email), None)
        if not user or not user.get("salt") or user["password_hash"] != hash_pw(password, user["salt"]):
            self.send_json(401, {"error": "Неверная почта или пароль"})
            return
        token = secrets.token_urlsafe(24)
        data["sessions"][token] = user["user_id"]
        save()
        self.send_json(200, {"token": token, "user_id": user["user_id"]})

    def logout(self, data: dict) -> None:
        header = self.headers.get("Authorization") or ""
        token = header[7:].strip() if header.startswith("Bearer ") else ""
        user_id = data["sessions"].pop(token, None) if token else None
        user = find_user(data, user_id) if user_id else None
        if user and not user.get("is_seed"):
            user["has_location"] = False
            user["lat"] = None
            user["lon"] = None
        if token or user:
            save()
        self.send_json(200, {"ok": True})

    def save_location(self, me: dict) -> None:
        body = self.read_json()
        try:
            lat = float(body["lat"])
            lon = float(body["lon"])
        except (KeyError, TypeError, ValueError) as exc:
            raise ValueError("Нужны координаты lat и lon") from exc
        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            raise ValueError("Координаты вне диапазона")
        me["lat"] = lat
        me["lon"] = lon
        me["has_location"] = True
        save()
        self.send_json(200, {"ok": True})

    def set_preset(self, me: dict) -> None:
        preset = str(self.read_json().get("preset") or "")
        if preset not in PRESETS:
            self.send_json(400, {"error": "Такого портрета нет"})
            return
        me["avatar_preset"] = preset
        me["has_photo"] = False
        me["avatar_rev"] = int(me.get("avatar_rev") or 0) + 1
        save()
        self.send_json(200, public_user(me))

    def set_photo(self, me: dict) -> None:
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > 1_500_000:
            self.send_json(400, {"error": "Фото слишком большое или пустое"})
            return
        raw = self.rfile.read(length)
        if not raw.startswith(b"\xff\xd8"):
            self.send_json(400, {"error": "Нужна фотография JPEG"})
            return
        PHOTOS.mkdir(exist_ok=True)
        (PHOTOS / f"{me['user_id']}.jpg").write_bytes(raw)
        me["has_photo"] = True
        me["avatar_rev"] = int(me.get("avatar_rev") or 0) + 1
        save()
        self.send_json(200, public_user(me))

    def feed(self, data: dict, me: dict, query: dict) -> None:
        try:
            limit = max(1, min(50, int((query.get("limit") or ["10"])[0])))
            cursor = max(0, int((query.get("cursor") or ["0"])[0]))
            lat = float(query["lat"][0])
            lon = float(query["lon"][0])
        except (KeyError, ValueError, IndexError) as exc:
            raise ValueError("Нужны координаты lat и lon") from exc
        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            raise ValueError("Координаты вне диапазона")
        me["lat"] = lat
        me["lon"] = lon
        me["has_location"] = True
        hidden = blocked_ids(data, me["user_id"])
        rows = []
        for user in data["users"]:
            if user["user_id"] == me["user_id"] or user["user_id"] in hidden:
                continue
            if user.get("is_seed") or not user.get("has_location"):
                continue
            if user.get("lat") is None or user.get("lon") is None:
                continue
            rows.append(public_user(user, lat, lon))
        rows.sort(key=lambda item: (item.get("distance_km", 9999), item["name"]))
        page = rows[cursor:cursor + limit]
        next_cursor = cursor + limit if cursor + limit < len(rows) else None
        save()
        self.send_json(200, {"items": page, "next_cursor": next_cursor})

    def user_detail(self, data: dict, me: dict, user_id: str) -> None:
        user = find_user(data, user_id)
        if not user or is_blocked(data, me["user_id"], user_id):
            self.send_json(404, {"error": "Пользователь недоступен"})
            return
        self.send_json(200, public_user(user, me.get("lat"), me.get("lon")))

    def patch_me(self, data: dict, me: dict) -> None:
        body = self.read_json()
        if "name" in body:
            name = str(body.get("name") or "").strip()
            if not name or len(name) > 40:
                self.send_json(400, {"error": "Имя должно быть от 1 до 40 символов"})
                return
            me["name"] = name
        if body.get("age") is not None and "age" in body:
            age = int(body["age"])
            if not 16 <= age <= 99:
                self.send_json(400, {"error": "Возраст может быть только от 16 до 99"})
                return
            me["age"] = age
        key = "short_bio" if "short_bio" in body else "bio" if "bio" in body else None
        if key:
            bio = str(body.get(key) or "").strip()
            if len(bio) > 300:
                self.send_json(400, {"error": "Описание длиннее 300 символов"})
                return
            me["bio"] = bio
        save()
        self.send_json(200, public_user(me))

    def blocked(self, data: dict, me: dict) -> None:
        rows = []
        for row in data["blocks"]:
            if row["blocker_id"] != me["user_id"]:
                continue
            user = find_user(data, row["blocked_id"])
            if user:
                rows.append(public_user(user))
        self.send_json(200, {"users": rows})

    def block(self, data: dict, me: dict, user_id: str) -> None:
        if user_id == me["user_id"]:
            self.send_json(400, {"error": "Нельзя заблокировать себя"})
            return
        if not find_user(data, user_id):
            self.send_json(404, {"error": "Пользователь не найден"})
            return
        if not any(row["blocker_id"] == me["user_id"] and row["blocked_id"] == user_id for row in data["blocks"]):
            data["blocks"].append({"blocker_id": me["user_id"], "blocked_id": user_id, "created_at": now_iso()})
            save()
        self.send_json(200, {"ok": True})

    def unblock(self, data: dict, me: dict, user_id: str) -> None:
        before = len(data["blocks"])
        data["blocks"] = [row for row in data["blocks"] if not (row["blocker_id"] == me["user_id"] and row["blocked_id"] == user_id)]
        if len(data["blocks"]) != before:
            save()
        self.send_json(200, {"ok": True})

    def report(self, data: dict, me: dict, user_id: str) -> None:
        if user_id == me["user_id"]:
            self.send_json(400, {"error": "Нельзя жаловаться на себя"})
            return
        if not find_user(data, user_id):
            self.send_json(404, {"error": "Пользователь не найден"})
            return
        body = self.read_json()
        reason = str(body.get("reason") or "")
        if reason not in REASONS:
            self.send_json(400, {"error": "Выберите причину жалобы"})
            return
        comment = str(body.get("comment") or "").strip()
        data["reports"].append({
            "report_id": secrets.token_hex(8),
            "reporter_id": me["user_id"],
            "target_user_id": user_id,
            "reason": reason,
            "comment": comment[:500],
            "created_at": now_iso(),
        })
        save()
        self.send_json(200, {"ok": True})

    def peer_id(self, chat: dict, me: str) -> str:
        return next(uid for uid in chat["members"] if uid != me)

    def chat_view(self, data: dict, me: dict, chat: dict) -> dict | None:
        peer_id = self.peer_id(chat, me["user_id"])
        if is_blocked(data, me["user_id"], peer_id):
            return None
        peer = find_user(data, peer_id)
        if not peer:
            return None
        last = chat["messages"][-1] if chat["messages"] else None
        unread = sum(1 for message in chat["messages"] if message["sender_id"] != me["user_id"] and not message["is_read"])
        return {
            "chat_id": chat["chat_id"],
            "peer": public_user(peer),
            "last_message": None if not last else {
                "message_id": last["message_id"],
                "text": last["text"],
                "timestamp": last["timestamp"],
                "is_read": last["is_read"],
            },
            "unread_count": unread,
        }

    def chat_list(self, data: dict, me: dict) -> None:
        rows = []
        for chat in data["chats"]:
            if me["user_id"] not in chat["members"]:
                continue
            view = self.chat_view(data, me, chat)
            if view:
                rows.append(view)
        rows.sort(key=lambda row: (row["last_message"] or {}).get("timestamp") or "", reverse=True)
        self.send_json(200, {"chats": rows, "next_cursor": None})

    def own_chat(self, data: dict, me: dict, chat_id: str) -> dict | None:
        return next((chat for chat in data["chats"] if chat["chat_id"] == chat_id and me["user_id"] in chat["members"]), None)

    def open_chat(self, data: dict, me: dict) -> None:
        target_id = str(self.read_json().get("target_user_id") or "")
        if not find_user(data, target_id) or target_id == me["user_id"]:
            self.send_json(404, {"error": "Собеседник не найден"})
            return
        if is_blocked(data, me["user_id"], target_id):
            self.send_json(403, {"error": "Пользователь заблокирован"})
            return
        chat = next((item for item in data["chats"] if set(item["members"]) == {me["user_id"], target_id}), None)
        if not chat:
            chat = {"chat_id": str(uuid.uuid4()), "members": [me["user_id"], target_id], "messages": []}
            data["chats"].append(chat)
            save()
        self.send_json(200, {"chat_id": chat["chat_id"]})

    def messages(self, data: dict, me: dict, chat_id: str, query: dict) -> None:
        chat = self.own_chat(data, me, chat_id)
        if not chat:
            self.send_json(404, {"error": "Диалог не найден"})
            return
        if is_blocked(data, me["user_id"], self.peer_id(chat, me["user_id"])):
            self.send_json(403, {"error": "Пользователь заблокирован"})
            return
        try:
            limit = max(1, min(100, int((query.get("limit") or ["50"])[0])))
            raw = (query.get("cursor") or [""])[0]
            cursor = int(raw) if raw not in ("", "0") else None
        except ValueError as exc:
            raise ValueError("Некорректный курсор сообщений") from exc
        pool = [message for message in chat["messages"] if cursor is None or message["message_id"] < cursor]
        chosen = pool[-limit:]
        for message in chosen:
            if message["sender_id"] != me["user_id"]:
                message["is_read"] = True
        save()
        self.send_json(200, {
            "messages": chosen,
            "next_cursor": chosen[0]["message_id"] if len(pool) > limit else None,
        })

    def send_message(self, data: dict, me: dict, chat_id: str) -> None:
        chat = self.own_chat(data, me, chat_id)
        if not chat:
            self.send_json(404, {"error": "Диалог не найден"})
            return
        peer_id = self.peer_id(chat, me["user_id"])
        if is_blocked(data, me["user_id"], peer_id):
            self.send_json(403, {"error": "Нельзя написать заблокированному"})
            return
        text = str(self.read_json().get("text") or "").strip()
        if not text:
            self.send_json(400, {"error": "Пустое сообщение"})
            return
        if len(text) > 2000:
            self.send_json(400, {"error": "Сообщение длиннее 2000 символов"})
            return
        message = {
            "message_id": data["next_message_id"],
            "sender_id": me["user_id"],
            "text": text,
            "timestamp": now_iso(),
            "is_read": True,
        }
        data["next_message_id"] += 1
        chat["messages"].append(message)
        peer = find_user(data, peer_id)
        save()
        if peer and peer.get("is_seed"):
            self.schedule_reply(chat_id, peer_id)
        self.send_json(200, message)

    def schedule_reply(self, chat_id: str, peer_id: str) -> None:
        def run() -> None:
            import time
            time.sleep(1.2)
            with LOCK:
                data = db()
                chat = next((item for item in data["chats"] if item["chat_id"] == chat_id), None)
                if not chat or peer_id not in chat["members"]:
                    return
                other = next(uid for uid in chat["members"] if uid != peer_id)
                if is_blocked(data, other, peer_id):
                    return
                chat["messages"].append({
                    "message_id": data["next_message_id"],
                    "sender_id": peer_id,
                    "text": REPLIES[data["next_message_id"] % len(REPLIES)],
                    "timestamp": now_iso(),
                    "is_read": False,
                })
                data["next_message_id"] += 1
                save()

        threading.Thread(target=run, daemon=True).start()

    def poll(self, data: dict, me: dict, chat_id: str, query: dict) -> None:
        chat = self.own_chat(data, me, chat_id)
        if not chat:
            self.send_json(404, {"error": "Диалог не найден"})
            return
        if is_blocked(data, me["user_id"], self.peer_id(chat, me["user_id"])):
            self.send_json(403, {"error": "Пользователь заблокирован"})
            return
        try:
            after_id = int((query.get("after_id") or ["0"])[0])
        except ValueError as exc:
            raise ValueError("Некорректный after_id") from exc
        fresh = [message for message in chat["messages"] if message["message_id"] > after_id]
        for message in fresh:
            if message["sender_id"] != me["user_id"]:
                message["is_read"] = True
        if fresh:
            save()
        self.send_json(200, {"messages": fresh})


def main() -> None:
    db()
    httpd = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"Сервер слушает http://0.0.0.0:{PORT}")
    print("Телефоны в той же Wi-Fi сети должны открывать приложение с этим адресом.")
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\nОстановлено")
        httpd.server_close()


if __name__ == "__main__":
    main()
