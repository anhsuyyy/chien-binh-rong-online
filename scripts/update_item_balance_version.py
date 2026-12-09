#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently sync item names, descriptions, and option strings in Server/data/versions/version_item."""
import argparse
import os
import pathlib
import struct
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
VERSION_ITEM_PATH = ROOT / "Server" / "data" / "versions" / "version_item"

STONE_DESC_PREFIX = "Dùng để khảm vào trang bị chính hoặc ghép lên cấp cao hơn tại Bà Hạt Mít (Đảo Kame).\n"
SOUL_DESC_PREFIX = "Dùng để ép vào lỗ sao trang bị tại Quốc Vương Namek (Đảo Guru).\n"
PET_STONE_PREFIX = "Bảo thạch dùng để khảm vào trang bị Đệ tử.\n"

# (id) -> (new_name_or_None, new_desc)
ITEM_UPDATES = {
    101: (None, "Thu thập 10 mảnh ghép thành 1 Đá cực quang xanh tại Bà Hạt Mít (Đảo Kame)."),
    102: (None, "Nguyên liệu cường hóa 4 món trang bị chính (+1 đến +10) tại Bà Hạt Mít (Đảo Kame).\n+ 10% chỉ số lãi kép mỗi cấp cường hóa."),
    # 7 Linh Hồn Rồng (#103..#109) khớp 100% màu PNG thực tế (409103..409109.png)
    103: ("Linh hồn phản kích", SOUL_DESC_PREFIX + "+ 5% Phản sát thương nhận vào (tối đa 60%)."),
    104: ("Linh hồn luyện tập", SOUL_DESC_PREFIX + "+ 5% Tiềm năng và Sức mạnh (TNSM) khi đánh quái."),
    105: ("Linh hồn sinh khí", SOUL_DESC_PREFIX + "+ 5% Hút KI (chuyển 5% sát thương gây ra thành KI, tối đa 50%)."),
    106: ("Linh hồn sinh lực", SOUL_DESC_PREFIX + "+ 5% Hút HP (chuyển 5% sát thương gây ra thành HP, tối đa 50%)."),
    107: ("Linh hồn tài lộc", SOUL_DESC_PREFIX + "+ 5% Vàng rơi khi hạ quái."),
    108: ("Linh hồn phá giáp", SOUL_DESC_PREFIX + "+ 5% Xuyên giáp đòn đánh cận chiến (tối đa 60%)."),
    109: ("Linh hồn phá khí", SOUL_DESC_PREFIX + "+ 5% Xuyên giáp đòn chưởng (tối đa 60%)."),
    # Đá Xanh lá (#117..#123)
    117: (None, STONE_DESC_PREFIX + "+ 0.2% Chí mạng"),
    118: (None, STONE_DESC_PREFIX + "+ 0.4% Chí mạng"),
    119: (None, STONE_DESC_PREFIX + "+ 0.7% Chí mạng"),
    120: (None, STONE_DESC_PREFIX + "+ 1.0% Chí mạng"),
    121: (None, STONE_DESC_PREFIX + "+ 1.3% Chí mạng"),
    122: (None, STONE_DESC_PREFIX + "+ 1.6% Chí mạng"),
    123: (None, STONE_DESC_PREFIX + "+ 2.0% Chí mạng"),
    # Đá Xanh dương (#124..#130)
    124: (None, STONE_DESC_PREFIX + "+ 1.000 KI"),
    125: (None, STONE_DESC_PREFIX + "+ 2.500 KI"),
    126: (None, STONE_DESC_PREFIX + "+ 5.000 KI"),
    127: (None, STONE_DESC_PREFIX + "+ 8.500 KI"),
    128: (None, STONE_DESC_PREFIX + "+ 13.000 KI"),
    129: (None, STONE_DESC_PREFIX + "+ 18.500 KI"),
    130: (None, STONE_DESC_PREFIX + "+ 25.000 KI"),
    # Đá Vàng (#131..#137)
    131: (None, STONE_DESC_PREFIX + "+ 60 Sức đánh"),
    132: (None, STONE_DESC_PREFIX + "+ 150 Sức đánh"),
    133: (None, STONE_DESC_PREFIX + "+ 300 Sức đánh"),
    134: (None, STONE_DESC_PREFIX + "+ 500 Sức đánh"),
    135: (None, STONE_DESC_PREFIX + "+ 750 Sức đánh"),
    136: (None, STONE_DESC_PREFIX + "+ 1.050 Sức đánh"),
    137: (None, STONE_DESC_PREFIX + "+ 1.400 Sức đánh"),
    # Đá Cam (#138..#144)
    138: (None, STONE_DESC_PREFIX + "+ 0.5% Sát thương chí mạng"),
    139: (None, STONE_DESC_PREFIX + "+ 1.0% Sát thương chí mạng"),
    140: (None, STONE_DESC_PREFIX + "+ 1.5% Sát thương chí mạng"),
    141: (None, STONE_DESC_PREFIX + "+ 2.2% Sát thương chí mạng"),
    142: (None, STONE_DESC_PREFIX + "+ 3.0% Sát thương chí mạng"),
    143: (None, STONE_DESC_PREFIX + "+ 3.8% Sát thương chí mạng"),
    144: (None, STONE_DESC_PREFIX + "+ 4.5% Sát thương chí mạng"),
    # Đá Đỏ (#145..#151)
    145: (None, STONE_DESC_PREFIX + "+ 1.000 HP"),
    146: (None, STONE_DESC_PREFIX + "+ 2.500 HP"),
    147: (None, STONE_DESC_PREFIX + "+ 5.000 HP"),
    148: (None, STONE_DESC_PREFIX + "+ 8.500 HP"),
    149: (None, STONE_DESC_PREFIX + "+ 13.000 HP"),
    150: (None, STONE_DESC_PREFIX + "+ 18.500 HP"),
    151: (None, STONE_DESC_PREFIX + "+ 25.000 HP"),
    # 7 Ngọc Rồng (#182..#188)
    **{
        i: (None, "Thu thập đủ 7 viên Ngọc rồng từ 1 đến 7 sao để triệu hồi Rồng Thần thực hiện điều ước.")
        for i in range(182, 189)
    },
    # Tàu vũ trụ, Đậu thần, Rương, Sách KN, Giáp LT, Thức ăn/Dược phẩm, Tẩy điểm, Bảo vệ, Đá Đệ tử, Áo lạnh, Bùa gỡ
    189: (None, "Tàu vũ trụ cỡ nhỏ dùng 1 lần do tập đoàn Capsule chế tạo, giúp bay nhanh liên hành tinh."),
    190: (None, "Tàu vũ trụ cỡ nhỏ dùng 1 lần do tập đoàn Capsule chế tạo, giúp bay nhanh liên hành tinh."),
    191: (None, "Tàu vũ trụ cỡ nhỏ dùng 1 lần do tập đoàn Capsule chế tạo, giúp bay nhanh liên hành tinh."),
    192: (None, "Chiến thuyền vũ trụ dùng vĩnh viễn, giúp bay nhanh tới mọi hành tinh đã mở khóa."),
    **{i: (None, "Đậu thần hồi đầy 100% HP, KI, Thể lực và hồi sinh ngay tại chỗ.") for i in range(193, 201)},
    204: (None, "Rương báu vật xanh: mở nhận 3 Đá cực quang xanh và 1 Đá ngũ sắc cấp 3 ngẫu nhiên."),
    205: (None, "Rương báu vật tím: mở nhận 5 Đá cực quang xanh, 1 Đá ngũ sắc cấp 4 và 35% cơ hội nhận 1 Linh Hồn Rồng."),
    207: (None, "Dùng để học và nâng cấp kỹ năng chiến đấu trong bảng Kỹ năng."),
    219: (None, "Giáp luyện tập bậc 1: Giảm 10% Sức đánh khi đang mặc để tích lũy thời gian (tối đa 1.000 phút). Tháo cất hành trang tăng +10% Sức đánh."),
    221: (None, "Giáp luyện tập bậc 2: Giảm 20% Sức đánh khi đang mặc để tích lũy thời gian (tối đa 1.000 phút). Tháo cất hành trang tăng +20% Sức đánh."),
    220: (None, "Giáp luyện tập bậc 3: Giảm 30% Sức đánh khi đang mặc để tích lũy thời gian (tối đa 1.000 phút). Tháo cất hành trang tăng +30% Sức đánh."),
    222: (None, "Thức ăn bổ dưỡng dùng trong chiến đấu.\n+ 50% Tiềm năng và Sức mạnh trong 30 phút."),
    223: (None, "Thức ăn hảo hạng dùng trong chiến đấu.\n+ 100% Tiềm năng và Sức mạnh trong 30 phút."),
    224: (None, "Thức ăn hồi phục dùng trong chiến đấu.\nHồi +50 HP và KI mỗi 5 giây (duy trì 30 phút)."),
    225: (None, "Thức ăn hồi phục dùng trong chiến đấu.\nHồi +100 HP và KI mỗi 5 giây (duy trì 30 phút)."),
    226: (None, "Thức ăn hồi phục dùng trong chiến đấu.\nHồi +150 HP và KI mỗi 5 giây (duy trì 30 phút)."),
    227: (None, "Thức ăn hồi phục dùng trong chiến đấu.\nHồi +200 HP và KI mỗi 5 giây (duy trì 30 phút)."),
    235: (None, "Dùng để hoàn trả 100% toàn bộ điểm Tiềm năng đã cộng vào 5 chỉ số gốc."),
    239: (None, "Đặt kèm khi cường hóa từ +5 đến +10 tại Bà Hạt Mít: nếu thất bại không bị rớt về mốc +4/+7 và không bị giảm -10% chỉ số gốc."),
    254: (None, "Thức ăn tăng lực tức thì.\nHồi +50% HP, KI và + 100 Sức đánh trong 60 giây."),
    258: (None, "Trái cây hồi phục năng lượng.\nHồi +20% Thể lực nhân vật."),
    259: (None, "Trái cây quý hồi phục năng lượng.\nHồi +100% Thể lực nhân vật."),
    306: (None, "Dược phẩm tăng cường thể lực chiến đấu.\n+ 100% HP gốc trong 5 phút."),
    307: (None, "Dược phẩm tăng cường nội lực chiến đấu.\n+ 100% KI gốc trong 5 phút."),
    308: (None, "Vỏ giáp phòng thủ cường hóa.\nGiảm 25% sát thương nhận vào trong 5 phút."),
    317: (None, "Dược phẩm tăng cường thể lực.\n+ 50% HP gốc trong 5 phút."),
    318: (None, "Dược phẩm tăng cường nội lực.\n+ 50% KI gốc trong 5 phút."),
    319: (None, "Thần giáp hộ thể tối thượng.\nGiảm 50% sát thương nhận vào trong 5 phút."),
    320: (None, "Dược phẩm kích phát chiến ý.\n+ 10% Sức đánh và + 15% sát thương lên quái trong 5 phút."),
    365: (None, PET_STONE_PREFIX + "+ 100 ~ 1.500 Sức đánh"),
    366: (None, PET_STONE_PREFIX + "+ 1.500 ~ 25.000 KI"),
    368: (None, PET_STONE_PREFIX + "+ 1.500 ~ 25.000 HP"),
    370: (None, PET_STONE_PREFIX + "+ 0.2% ~ 2.0% Chí mạng"),
    371: (None, PET_STONE_PREFIX + "+ 0.5% ~ 4.5% Sát thương chí mạng"),
    373: (None, "Trái cây hồi phục năng lượng cho Đệ tử.\nHồi +100% Thể lực Đệ tử."),
    **{i: (None, "Áo khoác giữ ấm tại Hành tinh Cold: miễn nhiễm hiệu ứng đóng băng -50% HP và Sức đánh.") for i in range(432, 437)},
    448: (None, "Dùng để tháo nguyên vẹn 1 viên Đá Ngũ Sắc đã khảm về Hành trang tại Bà Hạt Mít (Đảo Kame)."),
}

OPTION_UPDATES = {
    21: "+ [#fff600]# [#ffffff]KI hồi phục mỗi 5 giây",
    25: "+ [#fff600]#% [#ffffff]Hút KI",
    117: "+ [#fff600]#% [#ffffff]TNSM khi đánh quái",
    118: "+ [#fff600]#% [#ffffff]Vàng rơi từ quái",
    119: "+ [#fff600]#% [#ffffff]Xuyên giáp cận chiến",
    120: "+ [#fff600]#% [#ffffff]Xuyên giáp chưởng",
    121: "Hồi [#fff600]#% [#ffffff]HP mỗi 30 giây",
    122: "Hồi [#fff600]#% [#ffffff]KI mỗi 30 giây",
    123: "+ [#fff600]#% [#ffffff]Giáp",
    124: "__TLR_Q__#",
}


class BinReader:
    def __init__(self, data: bytes):
        self.data = data
        self.pos = 0

    def read_int(self) -> int:
        v = struct.unpack_from(">i", self.data, self.pos)[0]
        self.pos += 4
        return v

    def read_byte(self) -> int:
        v = struct.unpack_from(">b", self.data, self.pos)[0]
        self.pos += 1
        return v

    def read_bool(self) -> bool:
        v = self.data[self.pos] != 0
        self.pos += 1
        return v

    def read_utf(self) -> str:
        ln = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        raw = self.data[self.pos : self.pos + ln]
        self.pos += ln
        return raw.decode("utf-8")


def write_utf(s: str) -> bytes:
    if "\x00" in s or any(ord(ch) > 0xFFFF for ch in s):
        raise ValueError(f"Unsupported Java Modified UTF-8 char in: {s!r}")
    b = s.encode("utf-8")
    if len(b) > 65535:
        raise ValueError(f"UTF string exceeds 65535 bytes: {len(b)}")
    return struct.pack(">H", len(b)) + b


def parse_version_item(data: bytes):
    r = BinReader(data)
    item_ver = r.read_int()
    item_count = r.read_int()
    items = []
    for _ in range(item_count):
        items.append({
            "id": r.read_int(),
            "type": r.read_int(),
            "classId": r.read_int(),
            "name": r.read_utf(),
            "desc": r.read_utf(),
            "iconId": r.read_int(),
            "maxStack": r.read_int(),
            "isUpToUp": r.read_bool(),
            "levelReq": r.read_int(),
        })
    opt_count = r.read_int()
    options = []
    for _ in range(opt_count):
        oid = r.read_int()
        oname = r.read_utf()
        options.append([oid, oname])
    cat_count = r.read_int()
    categories = []
    for _ in range(cat_count):
        categories.append({
            "id": r.read_int(),
            "name": r.read_utf(),
            "bodyPart": r.read_byte(),
            "equipSlot": r.read_byte(),
            "isEquip": r.read_bool(),
        })
    if r.pos != len(data):
        raise ValueError(f"Trailing bytes in version_item: {len(data) - r.pos}")
    return item_ver, items, options, categories


def serialize_version_item(item_ver: int, items, options, categories) -> bytes:
    out = bytearray()
    out += struct.pack(">ii", item_ver, len(items))
    for it in items:
        out += struct.pack(">iii", it["id"], it["type"], it["classId"])
        out += write_utf(it["name"])
        out += write_utf(it["desc"])
        out += struct.pack(">ii?i", it["iconId"], it["maxStack"], it["isUpToUp"], it["levelReq"])
    out += struct.pack(">i", len(options))
    for oid, oname in options:
        out += struct.pack(">i", oid)
        out += write_utf(oname)
    out += struct.pack(">i", len(categories))
    for c in categories:
        out += struct.pack(">i", c["id"])
        out += write_utf(c["name"])
        out += struct.pack(">bb?", c["bodyPart"], c["equipSlot"], c["isEquip"])
    return bytes(out)


def apply_updates(path: pathlib.Path, dry_run: bool = False) -> int:
    raw = path.read_bytes()
    item_ver, items, options, categories = parse_version_item(raw)

    changed_items = 0
    seen_item_ids = set()
    for it in items:
        tid = it["id"]
        seen_item_ids.add(tid)
        if tid in ITEM_UPDATES:
            new_name, new_desc = ITEM_UPDATES[tid]
            item_changed = False
            if new_name is not None and it["name"] != new_name:
                it["name"] = new_name
                item_changed = True
            if it["desc"] != new_desc:
                it["desc"] = new_desc
                item_changed = True
            if item_changed:
                changed_items += 1

    missing_items = sorted(set(ITEM_UPDATES) - seen_item_ids)
    if missing_items:
        raise KeyError(f"Missing item IDs in version_item: {missing_items}")

    changed_opts = 0
    opt_index = {oid: idx for idx, (oid, _) in enumerate(options)}
    for oid in sorted(OPTION_UPDATES):
        target_str = OPTION_UPDATES[oid]
        if oid in opt_index:
            idx = opt_index[oid]
            if options[idx][1] != target_str:
                options[idx][1] = target_str
                changed_opts += 1
        else:
            options.append([oid, target_str])
            opt_index[oid] = len(options) - 1
            changed_opts += 1

    changed = (changed_items + changed_opts) > 0
    new_ver = item_ver + 1 if changed else item_ver

    if changed and not dry_run:
        payload = serialize_version_item(new_ver, items, options, categories)
        # Re-parse round-trip verification before atomic replace
        v2, it2, op2, ca2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and len(op2) == len(options) and len(ca2) == len(categories)
        tmp_path = path.with_suffix(".tmp_update")
        tmp_path.write_bytes(payload)
        os.replace(tmp_path, path)

    print(
        f"version_item: ver {item_ver} -> {new_ver} | items={len(items)} (changed={changed_items}) "
        f"| opts={len(options)} (changed={changed_opts}) | cats={len(categories)} | dry_run={dry_run}"
    )
    return new_ver


def main() -> int:
    parser = argparse.ArgumentParser(description="Update Server/data/versions/version_item safely.")
    parser.add_argument("--dry-run", action="store_true", help="Inspect changes without writing file.")
    args = parser.parse_args()
    if not VERSION_ITEM_PATH.is_file():
        print(f"ERROR: Not found: {VERSION_ITEM_PATH}", file=sys.stderr)
        return 1
    apply_updates(VERSION_ITEM_PATH, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
