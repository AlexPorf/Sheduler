#!/usr/bin/env python3
"""Read the old debug build over USB. Only the computer receives new files."""

import argparse
import csv
import hashlib
import os
import re
import shutil
import sqlite3
import subprocess
import ssl
import sys
import tempfile
from collections import Counter
from contextlib import closing, contextmanager
from datetime import date, datetime, time
from pathlib import Path

ROOT = Path(__file__).resolve().parent
PACKAGE = "com.alexp.sheduler"
TRANSFER_PACKAGE = PACKAGE + ".transfer"
DB = "attendance_record_db"
COLUMNS = ("date", "timeIn", "timeOut")
QUERY = "SELECT date, timeIn, timeOut FROM attendance_records ORDER BY date, timeIn, id"


def sdk_dirs():
    local = ROOT / "local.properties"
    if local.is_file():
        for line in local.read_text().splitlines():
            if line.startswith("sdk.dir="):
                yield Path(line.split("=", 1)[1].strip())
    for name in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.getenv(name):
            yield Path(os.environ[name])
    yield Path.home() / "Android/Sdk"
    yield Path("/opt/android-sdk")


def tool(name):
    for sdk in sdk_dirs():
        pattern = "platform-tools/adb" if name == "adb" else "build-tools/*/" + name
        for path in sorted(sdk.glob(pattern), reverse=True):
            if path.is_file() and os.access(path, os.X_OK):
                return str(path)
    path = shutil.which(name)
    if not path:
        raise RuntimeError(f"Не найден {name}. Проверьте путь к Android SDK.")
    return path


def run(*args, include_stderr=False):
    result = subprocess.run(args, capture_output=True, timeout=90)
    if result.returncode:
        reason = result.stderr.decode(errors="replace").strip()
        raise RuntimeError(reason or f"Ошибка команды {Path(args[0]).name}")
    if include_stderr:
        return result.stdout + b"\n" + result.stderr
    return result.stdout


def snapshot(adb, package):
    # No PTY, so SQLite bytes are not converted to terminal line endings.
    prefix = (adb, "shell", "-T", "run-as", package)
    try:
        names = run(*prefix, "ls", "-1", "databases").decode().splitlines()
    except RuntimeError as error:
        if package == TRANSFER_PACKAGE and "unknown package" in str(error).lower():
            raise RuntimeError(
                "На этом телефоне не найдено приложение «Sheduler 2». "
                "Установите его командой sh gradlew :app:installTransfer, "
                "откройте «Импорт» и выберите records.csv."
            ) from error
        if package == TRANSFER_PACKAGE and "no such file" in str(error).lower():
            raise RuntimeError("Откройте «Sheduler 2» и импортируйте records.csv.") from error
        raise
    if DB not in names:
        raise RuntimeError(f"В приложении {package} не найдена база {DB}.")
    # SQLite rebuilds the shared memory index locally from the WAL.
    return {
        name: run(*prefix, "cat", "databases/" + name)
        for name in (DB, DB + "-wal", DB + "-journal") if name in names
    }


@contextmanager
def local_database(adb, package):
    files = snapshot(adb, package)
    if files != snapshot(adb, package):
        raise RuntimeError("База менялась во время чтения. Повторите без редактирования записей.")
    if not files[DB].startswith(b"SQLite format 3\0"):
        raise RuntimeError("Полученный файл не похож на базу SQLite.")
    with tempfile.TemporaryDirectory() as temp:
        for name, content in files.items():
            (Path(temp) / name).write_bytes(content)
        # Work only on the local copy. Include all committed WAL transactions.
        with closing(sqlite3.connect(Path(temp) / DB)) as source:
            if source.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                raise RuntimeError(f"Копия SQLite для {package} не прошла проверку целостности.")
            yield source


def backup(adb):
    with local_database(adb, PACKAGE) as source:
        folder = Path(tempfile.mkdtemp(prefix=datetime.now().strftime("Sheduler-%Y%m%d-%H%M%S-"),
                                       dir=Path.home()))
        print(f"Папка на компьютере — {folder}")
        with closing(sqlite3.connect(folder / "records.sqlite")) as saved:
            source.backup(saved)
            if saved.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                raise RuntimeError("Копия SQLite не прошла проверку целостности.")
            rows = saved.execute(QUERY).fetchall()
            if not rows or rows != source.execute(QUERY).fetchall():
                raise RuntimeError("Копия пуста или состав записей отличается.")
    print(f"SQLite проверена. Записей — {len(rows)}.")
    for day, start, end in rows:
        if not valid_interval(day, start, end):
            raise RuntimeError("Формат записей отличается. Сохраните records.sqlite для проверки.")
    csv_file = folder / "records.csv"
    with csv_file.open("x", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream)
        writer.writerow(COLUMNS)
        writer.writerows(rows)
    with csv_file.open(encoding="utf-8", newline="") as stream:
        reader = csv.reader(stream)
        if tuple(next(reader, [])) != COLUMNS or list(map(tuple, reader)) != rows:
            raise RuntimeError("Проверка CSV не прошла.")
    print(f"CSV проверен. Даты от {rows[0][0]} до {rows[-1][0]}.")
    print("Сверьте число записей и крайние даты со старым приложением.")


def verify_transfer(adb):
    # Local IDs may change after import. Compare the full set of intervals with multiplicities.
    with local_database(adb, PACKAGE) as old:
        original = Counter(old.execute(QUERY))
    if not original:
        raise RuntimeError("В старом приложении нет записей для сравнения.")
    with local_database(adb, TRANSFER_PACKAGE) as new:
        imported = Counter(new.execute(QUERY))
    if not imported:
        raise RuntimeError("В «Sheduler 2» пока нет записей. Импортируйте records.csv.")
    compare_rows(original, imported)


def valid_interval(day, start, end):
    return (date.fromisoformat(day).isoformat() == day
            and time.fromisoformat(start).isoformat(timespec="minutes") == start
            and time.fromisoformat(end).isoformat(timespec="minutes") == end)


def read_csv(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.reader(stream, strict=True)
        if tuple(next(reader, [])) != COLUMNS:
            raise ValueError(f"{path.name} — ожидается заголовок date,timeIn,timeOut.")
        rows = Counter()
        for row in reader:
            if not row:
                continue
            if len(row) != 3:
                raise ValueError(f"{path.name} — ошибка в строке {reader.line_num}.")
            if not valid_interval(*row):
                raise ValueError(f"{path.name} — неверный формат строки {reader.line_num}.")
            rows[tuple(row)] += 1
        if not rows:
            raise ValueError(f"{path.name} — нет записей.")
        return rows


def compare_rows(original, imported):
    missing = sum((original - imported).values())
    extra = sum((imported - original).values())
    print(f"Исходных записей — {sum(original.values())}. После переноса — {sum(imported.values())}.")
    if missing or extra:
        raise RuntimeError(f"Отсутствует в новой версии — {missing}. Только в новой — {extra}.")
    print("Все записи совпадают по дате, началу и окончанию, включая повторы.")


def certificates(apk):
    signer = tool("apksigner")
    report = run(signer, "verify", "--print-certs", apk, include_stderr=True).decode(errors="replace")
    # Signer names may include an SDK range instead of a numeric index.
    digests = re.findall(
        r"^\s*Signer\b[^\r\n]*?\bcertificate SHA-?256 digest:\s*((?:[0-9a-f]{2}:?){31}[0-9a-f]{2})\s*$",
        report, re.I | re.M)
    if digests:
        return {digest.replace(":", "").lower() for digest in digests}

    # Fall back to the certificate itself if the CLI has changed its text labels.
    pem = run(signer, "verify", "--print-certs-pem", apk, include_stderr=True).decode(errors="replace")
    pem = pem.split("Source Stamp Signer", 1)[0]
    blocks = re.findall(r"-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----", pem, re.S)
    if not blocks:
        raise RuntimeError(f"Не удалось прочитать сертификат {apk.name}.")
    return {hashlib.sha256(ssl.PEM_cert_to_DER_cert(block)).hexdigest() for block in blocks}


def compare_signatures(adb, apk):
    directory = ROOT / "app/build/outputs/apk/debug"
    if apk is None:
        apk = directory / "app-debug.apk"
        if not apk.is_file():
            apk = directory / "app-debug.a"
    if not apk.is_file():
        raise RuntimeError("Укажите путь к новому APK первым аргументом скрипта.")
    paths = run(adb, "shell", "pm", "path", PACKAGE).decode().splitlines()
    base = next((p[8:] for p in paths if p.startswith("package:/") and p.endswith("/base.apk")), None)
    if not base:
        raise RuntimeError("На устройстве не найден base.apk старого приложения.")
    with tempfile.TemporaryDirectory() as temp:
        installed = Path(temp) / "installed.apk"
        run(adb, "pull", base, installed)
        same = certificates(installed) == certificates(apk)
    print(f"Проверен файл {apk.name}.")
    if same:
        print("Сертификаты совпадают. Причину отказа нужно уточнить по ошибке установщика.")
    else:
        print("Сертификаты различаются. Для обычного обновления нужен прежний ключ.")


ERRORS = (OSError, csv.Error, sqlite3.Error, subprocess.SubprocessError, RuntimeError, ValueError, TypeError)


def main():
    parser = argparse.ArgumentParser(description="Резервная копия и проверка переноса Sheduler")
    parser.add_argument("apk", type=Path, nargs="?", help="Путь к новому APK")
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--verify-transfer", action="store_true", help="Сверить записи двух приложений")
    modes.add_argument("--compare-csv", type=Path, nargs=2, metavar=("BACKUP", "EXPORT"),
                       help="Сверить резервную копию и новый экспорт без подключения телефона")
    modes.add_argument("--signatures-only", action="store_true", help="Только сравнить сертификаты")
    args = parser.parse_args()
    os.umask(0o077)
    if args.compare_csv:
        original, exported = args.compare_csv
        try:
            if original.samefile(exported):
                raise ValueError("Выберите резервную копию и отдельный экспорт из «Sheduler 2».")
            compare_rows(read_csv(original), read_csv(exported))
            return 0
        except ERRORS as error:
            print(f"Сверка CSV не прошла — {error}")
            return 1
    try:
        adb = tool("adb")
        if run(adb, "get-state").strip() != b"device":
            raise RuntimeError("Подключите один телефон и разрешите USB-отладку.")
    except ERRORS as error:
        print(f"Нет подключения — {error}")
        return 1
    if args.verify_transfer:
        try:
            verify_transfer(adb)
            return 0
        except ERRORS as error:
            print(f"Перенос не подтверждён — {error}")
            return 1
    status = 0
    if not args.signatures_only:
        try:
            backup(adb)
        except ERRORS as error:
            print(f"Резервная копия не подтверждена — {error}")
            status = 1
    try:
        compare_signatures(adb, args.apk)
    except ERRORS as error:
        print(f"Не удалось сравнить подписи — {error}")
        status = 1
    print("Старое приложение не удаляйте и не очищайте его данные.")
    return status


if __name__ == "__main__":
    sys.exit(main())
