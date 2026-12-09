#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently clean verbose technical details (px distances, internal formulas) in Server/data/versions/version_skill."""
import argparse
import os
import pathlib
import re
import struct
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
VERSION_SKILL_PATH = ROOT / "Server" / "data" / "versions" / "version_skill"

PLAYER_SKILL_IDS = {
    1, 3, 4, 7, 9, 12, 16, 18, 22, 24,
    27, 28, 29, 30, 31, 32, 33, 34, 35,
    37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47,
}


class BinReader:
    def __init__(self, data: bytes):
        self.data = data
        self.pos = 0

    def ri(self) -> int:
        v = struct.unpack_from(">i", self.data, self.pos)[0]
        self.pos += 4
        return v

    def rf(self) -> float:
        v = struct.unpack_from(">f", self.data, self.pos)[0]
        self.pos += 4
        return v

    def rb(self) -> int:
        v = struct.unpack_from(">b", self.data, self.pos)[0]
        self.pos += 1
        return v

    def rutf(self) -> str:
        ln = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        s = self.data[self.pos : self.pos + ln].decode("utf-8")
        self.pos += ln
        return s


def write_utf(s: str) -> bytes:
    if "\x00" in s or any(ord(ch) > 0xFFFF for ch in s):
        raise ValueError(f"Unsupported UTF char in: {s!r}")
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def parse_version_skill(data: bytes):
    r = BinReader(data)
    ver = r.ri()
    cnt = r.ri()
    skills = []
    for _ in range(cnt):
        sk = {
            "id": r.ri(),
            "name": r.rutf(),
            "skillType": r.ri(),
            "desc": r.rutf(),
            "iconPath": r.rutf(),
            "levels": [],
        }
        lc = r.rb()
        for _ in range(lc):
            sk["levels"].append({
                "level": r.rb(),
                "rangeX": r.rf(),
                "rangeY": r.rf(),
                "manaType": r.rb(),
                "manaCost": r.ri(),
                "b1": r.rb(),
                "damagePercent": r.ri(),
                "b2": r.rb(),
                "b3": r.rb(),
                "i1": r.ri(),
                "i2": r.ri(),
                "cooldownMs": r.ri(),
                "effectAnimId": r.ri(),
                "desc": r.rutf(),
                "reqSkillPoints": r.ri(),
                "reqPlayerLevel": r.ri(),
                "extraParam": r.ri(),
            })
        skills.append(sk)
    tail = data[r.pos :]
    return ver, skills, tail


def serialize_version_skill(ver: int, skills, tail: bytes) -> bytes:
    out = bytearray()
    out += struct.pack(">ii", ver, len(skills))
    for sk in skills:
        out += struct.pack(">i", sk["id"])
        out += write_utf(sk["name"])
        out += struct.pack(">i", sk["skillType"])
        out += write_utf(sk["desc"])
        out += write_utf(sk["iconPath"])
        out += struct.pack(">b", len(sk["levels"]))
        for lv in sk["levels"]:
            out += struct.pack(">bffbi", lv["level"], lv["rangeX"], lv["rangeY"], lv["manaType"], lv["manaCost"])
            out += struct.pack(">bibbiiii", lv["b1"], lv["damagePercent"], lv["b2"], lv["b3"], lv["i1"], lv["i2"], lv["cooldownMs"], lv["effectAnimId"])
            out += write_utf(lv["desc"])
            out += struct.pack(">iii", lv["reqSkillPoints"], lv["reqPlayerLevel"], lv["extraParam"])
    out += tail
    return bytes(out)


def clean_level_desc(sid: int, lv: dict) -> str:
    old = lv["desc"].replace("\r\n", "\n").replace("\r", "\n").strip()
    lines = old.split("\n")
    if not lines:
        return old
    first = lines[0]
    rest = lines[1:]

    if sid == 3:  # Thái Dương Hạ San
        m = re.search(r"\[#fff600\](\d+)\[reset\]", first)
        sec = m.group(1) if m else str(lv["level"] + 2)
        first = f"Tác dụng: Choáng kẻ địch xung quanh trong [#fff600]{sec}[reset] giây"
    elif sid == 9:  # Quả cầu kênh khi
        dmg = lv["damagePercent"]
        first = f"Sát thương: [#fff600]{dmg}%[reset] Sức đánh + [#fff600]10%[reset] tổng HP mục tiêu trong khu"
    elif sid == 12:  # Bom Hi Sinh
        dmg = lv["damagePercent"]
        first = f"Sát thương: [#fff600]{dmg}%[reset] HP tối đa (nổ diện rộng quanh bản thân)"
    elif sid == 16:  # Khiên Năng Lượng
        m = re.search(r"\[#fff600\](\d+)\[reset\]", first)
        sec = m.group(1) if m else str(10 + lv["level"] * 5)
        first = f"Tác dụng: Khiên bảo vệ [#fff600]{sec}[reset] giây, giảm sát thương nhận vào về 1 HP"
    elif sid == 18:  # Trị Thương
        m = re.search(r"\[#fff600\](\d+%)\[reset\]", first)
        pct = m.group(1) if m else f"{45 + lv['level'] * 5}%"
        first = f"Tác dụng: Hồi [#fff600]{pct}[reset] HP & KI cho bản thân và đồng đội xung quanh (kèm hồi sinh)"
    elif sid == 22:  # Makankosappo
        dmg = lv["damagePercent"]
        first = f"Sát thương: [#fff600]{dmg}%[reset] KI tối đa (xuyên giáp)"
    elif sid == 46:  # Huýt sáo
        m = re.search(r"\[#fff600\](\+\d+%)\[reset\]", first)
        pct = m.group(1) if m else f"+{30 + lv['level'] * 10}%"
        first = f"Tác dụng: [#fff600]{pct}[reset] HP tối đa trong 30 giây cho bản thân & đồng đội, giải Trói"

    return "\n".join([first] + rest)


def apply_updates(path: pathlib.Path, dry_run: bool = False) -> int:
    raw = path.read_bytes()
    ver, skills, tail = parse_version_skill(raw)
    changed = 0
    for sk in skills:
        if sk["id"] not in PLAYER_SKILL_IDS:
            continue
        for lv in sk["levels"]:
            new_desc = clean_level_desc(sk["id"], lv)
            if lv["desc"] != new_desc:
                lv["desc"] = new_desc
                changed += 1

    new_ver = ver + 1 if changed > 0 else ver
    if changed > 0 and not dry_run:
        payload = serialize_version_skill(new_ver, skills, tail)
        v2, s2, t2 = parse_version_skill(payload)
        assert v2 == new_ver and len(s2) == len(skills) and t2 == tail
        tmp = path.with_suffix(".tmp_update")
        tmp.write_bytes(payload)
        os.replace(tmp, path)

    print(f"version_skill: ver {ver} -> {new_ver} | skills={len(skills)} | level_descs_changed={changed} | dry_run={dry_run}")
    return new_ver


def main() -> int:
    ap = argparse.ArgumentParser(description="Clean verbose player skill descriptions in Server/data/versions/version_skill.")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    if not VERSION_SKILL_PATH.is_file():
        print(f"ERROR: Not found: {VERSION_SKILL_PATH}", file=sys.stderr)
        return 1
    apply_updates(VERSION_SKILL_PATH, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
