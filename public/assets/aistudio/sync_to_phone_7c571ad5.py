"""Синхронизация фактов памяти между ПК и телефоном (Jarvis-Mini). Запуск: python sync_to_phone.py

Что делает (каждые 60 секунд, пока телефон в сети):
  * читает факты с телефона и с ПК и сливает их В ОБЕ СТОРОНЫ (трёхсторонне, с учётом удалений);
  * на телефон НЕ копируется файл базы: изменения применяются командой по SSH к живой базе,
    поэтому факт, запомненный на телефоне во время синхронизации, не затирается;
  * на ПК новые факты добавляются с исходной датой и попадают в смысловой индекс memory_vec;
  * memory_vec.db на телефон не отправляется (там поиск только по тексту).

Удаления: факт, удалённый на одной стороне после прошлой синхронизации, удаляется и на другой.
Для этого рядом хранится sync_state.json (список фактов на момент прошлой синхронизации).
Защита: если «удалилось» больше половины базы (пустая или сломанная база), удаления пропускаются,
а недостающее восстанавливается.

Запуск: python sync_to_phone.py          постоянно
        python sync_to_phone.py --once   один раз
        python sync_to_phone.py --dry    показать, что изменится, ничего не меняя
На телефоне нужен python3 (он есть, раз работает jarvis.py) и ключевой вход по SSH (порт 8022).
"""
import json
import os
import re
import socket
import sqlite3
import subprocess
import sys
import time

# --- НАСТРОЙКИ ---
# Адрес и пользователь телефона в коде не хранятся: задайте их в sync_phone.json рядом с программой, например
#   {"ip": "<IP телефона>", "user": "<пользователь Termux>", "port": 8022, "scan_from": 100, "scan_to": 109}
# Пока файла нет, синхронизация не настроена и ничего не делает.
LAST_KNOWN_IP = ""
USER = ""
PORT = 8022
SCAN_RANGE = range(100, 110)
PHONE_DB = "~/jarvis/memory.db"
INTERVAL = 60          # секунд между проверками
OFFLINE_INTERVAL = 300  # если телефона нет в сети, проверяем реже
MAX_DELETE_SHARE = 0.5  # удалений больше этой доли базы = подозрительно

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
if BASE_DIR not in sys.path:
    sys.path.insert(0, BASE_DIR)
IP_CACHE_FILE = os.path.join(BASE_DIR, "phone_ip.txt")
STATE_FILE = os.path.join(BASE_DIR, "sync_state.json")
try:
    import memory_db
    DB_PATH = memory_db.DB_PATH
except Exception:
    memory_db = None
    DB_PATH = os.path.join(BASE_DIR, "memory.db")



def _load_phone_config():
    """Читает sync_phone.json (необязательный). Значения проверяются: адрес и имя идут в команду ssh."""
    global LAST_KNOWN_IP, USER, PORT, SCAN_RANGE, PHONE_DB
    try:
        with open(os.path.join(BASE_DIR, "sync_phone.json"), encoding="utf-8") as f:
            d = json.load(f)
    except (OSError, ValueError):
        return
    if not isinstance(d, dict):
        return
    ip, user = d.get("ip"), d.get("user")
    if isinstance(ip, str) and re.fullmatch(r"\d{1,3}(\.\d{1,3}){3}", ip.strip()):
        LAST_KNOWN_IP = ip.strip()
    if isinstance(user, str) and re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_.-]{0,31}", user.strip()):
        USER = user.strip()
    if isinstance(d.get("port"), int) and 1 <= d["port"] <= 65535:
        PORT = d["port"]
    lo, hi = d.get("scan_from"), d.get("scan_to")
    if isinstance(lo, int) and isinstance(hi, int) and 0 <= lo <= hi <= 254:
        SCAN_RANGE = range(lo, hi + 1)
    if isinstance(d.get("phone_db"), str) and re.fullmatch(r"[~A-Za-z0-9_./-]{1,120}", d["phone_db"]):
        PHONE_DB = d["phone_db"]


_load_phone_config()


def configured():
    return bool(USER and (LAST_KNOWN_IP or os.path.exists(IP_CACHE_FILE)))


SSH_OPTS = ["-p", str(PORT), "-o", "BatchMode=yes", "-o", "ConnectTimeout=5",
            "-o", "StrictHostKeyChecking=accept-new"]

# Скрипт, который выполняется на телефоне (читает stdin как программу, запрос зашит в текст).
PHONE_SCRIPT = r'''
import json, os, sqlite3
req = json.loads(%s)
db = sqlite3.connect(os.path.expanduser(req["db"]), timeout=15)
db.execute("CREATE TABLE IF NOT EXISTS facts (id INTEGER PRIMARY KEY AUTOINCREMENT, "
           "fact TEXT NOT NULL, created_at TEXT NOT NULL)")
for fact, ts in req.get("add", []):
    if not db.execute("SELECT 1 FROM facts WHERE fact=?", (fact,)).fetchone():
        db.execute("INSERT INTO facts (fact, created_at) VALUES (?, ?)", (fact, ts))
for fact in req.get("delete", []):
    db.execute("DELETE FROM facts WHERE fact=?", (fact,))
db.commit()
print("FACTS:" + json.dumps(db.execute("SELECT fact, created_at FROM facts ORDER BY id").fetchall()))
'''


# ---------- сеть ----------
def load_cached_ip():
    try:
        with open(IP_CACHE_FILE, "r", encoding="utf-8") as f:
            return f.read().strip() or LAST_KNOWN_IP
    except OSError:
        return LAST_KNOWN_IP


def save_cached_ip(ip):
    try:
        with open(IP_CACHE_FILE, "w", encoding="utf-8") as f:
            f.write(ip)
    except OSError:
        pass


def is_port_open(ip, port=PORT, timeout=1.0):
    try:
        with socket.create_connection((ip, port), timeout=timeout):
            return True
    except OSError:
        return False


def find_phone_ip():
    cached = load_cached_ip()
    if is_port_open(cached):
        return cached
    prefix = cached.rsplit(".", 1)[0]
    for i in SCAN_RANGE:
        ip = f"{prefix}.{i}"
        if ip != cached and is_port_open(ip, timeout=0.3):
            print(f"Найден телефон: {ip}")
            save_cached_ip(ip)
            return ip
    return None

def phone_call(ip, add=(), delete=()):
    """Применяет изменения к базе телефона и возвращает все её факты [(факт, дата), ...]."""
    req = {"db": PHONE_DB, "add": [list(x) for x in add], "delete": list(delete)}
    script = PHONE_SCRIPT % repr(json.dumps(req))  # ASCII-JSON внутри строкового литерала
    
    # --- ГЛУШИМ ОКНО (самый надежный способ для Windows) ---
    startupinfo = None
    flags = 0
    if os.name == "nt":
        startupinfo = subprocess.STARTUPINFO()
        startupinfo.dwFlags |= subprocess.STARTF_USESHOWWINDOW
        startupinfo.wShowWindow = 0  # SW_HIDE
        flags = 0x08000000  # CREATE_NO_WINDOW
    
    res = subprocess.run(
        ["ssh", *SSH_OPTS, f"{USER}@{ip}", "python3", "-"],
        input=script, 
        capture_output=True, 
        text=True, 
        encoding="utf-8", 
        timeout=60,
        creationflags=flags,
        startupinfo=startupinfo
    )
    # -----------------------------------------------------

    if res.returncode != 0:
        raise RuntimeError((res.stderr or res.stdout or "ssh завершился с ошибкой").strip()[-300:])
    
    for line in reversed(res.stdout.splitlines()):
        if line.startswith("FACTS:"):
            return [tuple(x) for x in json.loads(line[6:])]
            
    raise RuntimeError("телефон не вернул список фактов (нет python3?)")

# ---------- локальная база ----------
def _norm(text):
    return " ".join(str(text).split()).lower()  # как в memory_db: «Люблю пиццу» и «люблю пиццу» один факт


def pc_facts():
    if memory_db:
        memory_db.init_db()
    db = sqlite3.connect(DB_PATH, timeout=15)
    try:
        db.execute("CREATE TABLE IF NOT EXISTS facts (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                   "fact TEXT NOT NULL, created_at TEXT NOT NULL)")
        return db.execute("SELECT fact, created_at FROM facts ORDER BY id").fetchall()
    finally:
        db.close()


def pc_apply(add, delete):
    db = sqlite3.connect(DB_PATH, timeout=15)
    try:
        db.execute("CREATE TABLE IF NOT EXISTS facts (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                   "fact TEXT NOT NULL, created_at TEXT NOT NULL)")
        for fact, ts in add:
            if not db.execute("SELECT 1 FROM facts WHERE fact=?", (fact,)).fetchone():
                db.execute("INSERT INTO facts (fact, created_at) VALUES (?, ?)", (fact, ts))
        for fact in delete:
            db.execute("DELETE FROM facts WHERE fact=?", (fact,))
        db.commit()
    finally:
        db.close()
    if not (add or delete):
        return
    try:  # смысловой индекс: тяжёлую модель грузим только когда есть что менять
        import memory_vec
        for fact in delete:
            memory_vec.remove(fact)
        if delete:  # remove() режет по фрагменту; возвращаем то, что задето зря
            memory_vec.sync_from_sqlite(DB_PATH, "facts", "fact")
        for fact, ts in add:
            memory_vec.add(fact, created=ts)  # дата исходной записи сохраняется
    except Exception as e:
        print(f"Смысловой индекс не обновлён ({e}); потом: python memory_vec.py reindex")


# ---------- слияние ----------
def load_state():
    try:
        with open(STATE_FILE, encoding="utf-8") as f:
            return set(json.load(f))
    except (OSError, ValueError):
        return None


def save_state(keys):
    tmp = STATE_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(sorted(keys), f, ensure_ascii=False)
    os.replace(tmp, STATE_FILE)


def merge(pc, ph, base):
    """pc, ph: списки (факт, дата); base: множество ключей прошлой синхронизации или None.
    Возвращает словарь: add_pc, add_ph (списки (факт, дата)), del_pc, del_ph (списки строк), final (ключи)."""
    pc_map = {_norm(f): (f, ts) for f, ts in pc if _norm(f)}
    ph_map = {_norm(f): (f, ts) for f, ts in ph if _norm(f)}
    base = base or set()
    gone_pc = {k for k in base if k not in pc_map and k in ph_map}   # удалено на ПК
    gone_ph = {k for k in base if k not in ph_map and k in pc_map}   # удалено на телефоне
    limit = max(3, int(len(base) * MAX_DELETE_SHARE))
    if len(gone_pc) > limit or len(gone_ph) > limit:
        print(f"Подозрительно много удалений (ПК {len(gone_pc)}, телефон {len(gone_ph)} из {len(base)}): "
              "пропускаю удаления и восстанавливаю недостающее.")
        gone_pc, gone_ph = set(), set()
    add_pc = [ph_map[k] for k in ph_map if k not in pc_map and k not in gone_pc]
    add_ph = [pc_map[k] for k in pc_map if k not in ph_map and k not in gone_ph]
    del_ph = [ph_map[k][0] for k in gone_pc]   # на телефоне стереть то, что стёрли на ПК
    del_pc = [pc_map[k][0] for k in gone_ph]
    final = (set(pc_map) | set(ph_map)) - gone_pc - gone_ph
    return {"add_pc": add_pc, "add_ph": add_ph, "del_pc": del_pc, "del_ph": del_ph, "final": final}


def sync_once(ip, dry=False):
    ph = phone_call(ip)                    # только чтение
    pc = pc_facts()
    plan = merge(pc, ph, load_state())
    changed = any(plan[k] for k in ("add_pc", "add_ph", "del_pc", "del_ph"))
    if changed:
        print(f"{time.strftime('%H:%M:%S')} на ПК: +{len(plan['add_pc'])} -{len(plan['del_pc'])}, "
              f"на телефон: +{len(plan['add_ph'])} -{len(plan['del_ph'])}")
        for f, _ in plan["add_pc"]:
            print("   с телефона:", f[:80])
        for f, _ in plan["add_ph"]:
            print("   на телефон:", f[:80])
    if dry:
        return changed
    if plan["add_ph"] or plan["del_ph"]:
        phone_call(ip, plan["add_ph"], plan["del_ph"])
    if plan["add_pc"] or plan["del_pc"]:
        pc_apply(plan["add_pc"], plan["del_pc"])
    save_state(plan["final"])
    return changed


def enabled():
    try:
        import settings
        return bool(settings.get("sync_enabled"))
    except Exception:
        return True


def main():
    once, dry = "--once" in sys.argv, "--dry" in sys.argv
    if not configured():
        print("Синхронизация с телефоном не настроена (нужен sync_phone.json с полями ip и user). Выхожу.")
        return 0 if not (once or dry) else 1
    if once or dry:
        ip = find_phone_ip()
        if not ip:
            print("Телефон не найден в сети.")
            return 1
        sync_once(ip, dry)
        print("Готово." if not dry else "Пробный запуск: ничего не изменено.")
        return 0
    print("Синхронизация фактов запущена (каждые 60 секунд). Ctrl+C для выхода.")
    last_err = None
    while True:
        wait = INTERVAL
        if not enabled():
            wait = OFFLINE_INTERVAL
        else:
            try:
                ip = find_phone_ip()
                if ip:
                    sync_once(ip)
                    last_err = None
                else:
                    wait = OFFLINE_INTERVAL
            except Exception as e:
                if str(e) != last_err:   # одну и ту же ошибку не повторяем каждую минуту
                    print("Ошибка синхронизации:", e)
                    last_err = str(e)
                wait = OFFLINE_INTERVAL
        try:
            time.sleep(wait)
        except KeyboardInterrupt:
            break
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        pass
