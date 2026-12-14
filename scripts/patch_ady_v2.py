#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Vá bytecode ady.class (gắn hook V2SkillEngine cmd=18 & BossEngine cmd=92) từ Client/game.jar.bak_tlr103."""
import os
import struct
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
jar_path = os.path.join(ROOT, "Client", "game.jar.bak_tlr103")
with zipfile.ZipFile(jar_path, "r") as zf:
    raw = bytearray(zf.read("ady.class"))

pos = 8
cp_count = struct.unpack_from(">H", raw, pos)[0]
pos += 2

cp = [None]
i = 1
while i < cp_count:
    tag = raw[pos]
    pos += 1
    if tag == 1:
        ln = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        s = raw[pos : pos + ln].decode("utf-8", errors="surrogatepass")
        pos += ln
        cp.append((tag, s))
    elif tag in (3, 4):
        cp.append((tag, raw[pos : pos + 4]))
        pos += 4
    elif tag in (5, 6):
        cp.append((tag, raw[pos : pos + 8]))
        pos += 8
        cp.append(None)
        i += 1
    elif tag in (7, 8, 16, 19, 20):
        cp.append((tag, struct.unpack_from(">H", raw, pos)[0]))
        pos += 2
    elif tag in (9, 10, 11, 12, 17, 18):
        v1, v2 = struct.unpack_from(">HH", raw, pos)
        pos += 4
        cp.append((tag, v1, v2))
    elif tag == 15:
        v1, v2 = struct.unpack_from(">BH", raw, pos)
        pos += 3
        cp.append((tag, v1, v2))
    else:
        raise RuntimeError(f"Unknown CP tag {tag}")
    i += 1

cp_end_pos = pos
field_b_idx = None
for idx, entry in enumerate(cp):
    if entry and entry[0] == 9:
        cls_name = cp[cp[entry[1]][1]][1]
        nt = cp[entry[2]]
        if cls_name == "ady" and cp[nt[1]][1] == "b" and cp[nt[2]][1] == "Lajx;":
            field_b_idx = idx
            break
assert field_b_idx is not None

new_cp_bytes = bytearray()
next_cp = cp_count


def add_utf8(s):
    global next_cp
    b = s.encode("utf-8")
    new_cp_bytes.append(1)
    new_cp_bytes.extend(struct.pack(">H", len(b)))
    new_cp_bytes.extend(b)
    idx = next_cp
    next_cp += 1
    return idx


def add_class(utf_idx):
    global next_cp
    new_cp_bytes.append(7)
    new_cp_bytes.extend(struct.pack(">H", utf_idx))
    idx = next_cp
    next_cp += 1
    return idx


def add_nat(name_idx, desc_idx):
    global next_cp
    new_cp_bytes.append(12)
    new_cp_bytes.extend(struct.pack(">HH", name_idx, desc_idx))
    idx = next_cp
    next_cp += 1
    return idx


def add_methodref(cls_idx, nat_idx):
    global next_cp
    new_cp_bytes.append(10)
    new_cp_bytes.extend(struct.pack(">HH", cls_idx, nat_idx))
    idx = next_cp
    next_cp += 1
    return idx


mref_v2 = add_methodref(add_class(add_utf8("V2SkillEngine")), add_nat(add_utf8("handleCmd18"), add_utf8("(Lajx;Labh;IZLaee;)V")))
mref_boss = add_methodref(add_class(add_utf8("BossEngine")), add_nat(add_utf8("handleCmd92"), add_utf8("(Lajx;ILaee;)V")))
mref_wchat = add_methodref(add_class(add_utf8("WorldChatTopHudHelper")), add_nat(add_utf8("handleCmd5Sub2"), add_utf8("(Lajx;Laee;)V")))
mref_trade = add_methodref(add_class(add_utf8("TradeUiHelper")), add_nat(add_utf8("handleCmd91Extra"), add_utf8("(Lajx;ILaee;)V")))
mref_clan_cz = add_methodref(add_class(add_utf8("ClanUiHelper")), add_nat(add_utf8("handleCmd95Extra"), add_utf8("(Lajx;ILaee;)V")))
cw_cls_idx = add_class(add_utf8("ConsignmentWheelUiHelper"))
mref_c33 = add_methodref(cw_cls_idx, add_nat(add_utf8("handleCmd33Extra"), add_utf8("(Lajx;ILaee;)V")))
mref_c111 = add_methodref(cw_cls_idx, add_nat(add_utf8("handleCmd111Extra"), add_utf8("(Lajx;ILaee;)V")))
mref_c19 = add_methodref(cw_cls_idx, add_nat(add_utf8("handleCmd19Extra"), add_utf8("(Lajx;ILaee;)V")))


def parse_last_stackmap_offset(s_data):
    num_entries = struct.unpack_from(">H", s_data, 0)[0]
    sp = 2
    cur_off = -1
    for _ in range(num_entries):
        ft = s_data[sp]
        sp += 1
        if ft <= 63:
            delta = ft
        elif ft <= 127:
            delta = ft - 64
            vt = s_data[sp]
            sp += 1
            if vt in (7, 8):
                sp += 2
        elif ft == 247:
            delta = struct.unpack_from(">H", s_data, sp)[0]
            sp += 2
            vt = s_data[sp]
            sp += 1
            if vt in (7, 8):
                sp += 2
        elif 248 <= ft <= 251:
            delta = struct.unpack_from(">H", s_data, sp)[0]
            sp += 2
        elif 252 <= ft <= 254:
            delta = struct.unpack_from(">H", s_data, sp)[0]
            sp += 2
            for _ in range(ft - 251):
                vt = s_data[sp]
                sp += 1
                if vt in (7, 8):
                    sp += 2
        elif ft == 255:
            delta = struct.unpack_from(">H", s_data, sp)[0]
            sp += 2
            nl = struct.unpack_from(">H", s_data, sp)[0]
            sp += 2
            for _ in range(nl):
                vt = s_data[sp]
                sp += 1
                if vt in (7, 8):
                    sp += 2
            ns = struct.unpack_from(">H", s_data, sp)[0]
            sp += 2
            for _ in range(ns):
                vt = s_data[sp]
                sp += 1
                if vt in (7, 8):
                    sp += 2
        cur_off = delta if cur_off == -1 else (cur_off + delta + 1)
    return num_entries, cur_off


p = cp_end_pos + 6
icnt = struct.unpack_from(">H", raw, p)[0]
p += 2 + 2 * icnt
fcnt = struct.unpack_from(">H", raw, p)[0]
p += 2
for _ in range(fcnt):
    p += 6
    ac = struct.unpack_from(">H", raw, p)[0]
    p += 2
    for _ in range(ac):
        p += 2
        alen = struct.unpack_from(">I", raw, p)[0]
        p += 4 + alen

mcnt = struct.unpack_from(">H", raw, p)[0]
p += 2
patched_bd = False
patched_x = False
patched_r = False
patched_ax = False
patched_cz = False
patched_be = False
patched_bf = False
patched_bw = False
out_methods = bytearray()
m_start_pos = p

for _ in range(mcnt):
    m0 = p
    acc, ni, di, ac = struct.unpack_from(">HHHH", raw, p)
    p += 8
    mname = cp[ni][1]
    mdesc = cp[di][1]
    if not (mdesc == "(Laee;)V" and mname in ("bd", "x", "r", "ax", "cz", "be", "bf", "bw")):
        for _ in range(ac):
            p += 2
            alen = struct.unpack_from(">I", raw, p)[0]
            p += 4 + alen
        out_methods.extend(raw[m0:p])
        continue

    out_methods.extend(raw[m0 : m0 + 8])
    for _ in range(ac):
        a0 = p
        ani = struct.unpack_from(">H", raw, p)[0]
        p += 2
        alen = struct.unpack_from(">I", raw, p)[0]
        p += 4
        aname = cp[ani][1]
        abody = bytearray(raw[p : p + alen])
        p += alen
        if aname != "Code":
            out_methods.extend(raw[a0:p])
            continue

        max_stack, max_locals, code_len = struct.unpack_from(">HHI", abody, 0)
        code = bytearray(abody[8 : 8 + code_len])
        rest_pos = 8 + code_len
        exc_len = struct.unpack_from(">H", abody, rest_pos)[0]
        exc_bytes = abody[rest_pos : rest_pos + 2 + exc_len * 8]
        rest_pos += 2 + exc_len * 8
        sub_ac = struct.unpack_from(">H", abody, rest_pos)[0]
        rest_pos += 2

        if mname == "bd":
            assert code_len == 7440 and code[7439] == 0xB1 and code[117] == 0xAA
            ts_pad_end = (117 + 4) & ~3
            struct.pack_into(">i", code, ts_pad_end, 7440 - 117)
            code.extend(bytearray([0x2A, 0xB4, (field_b_idx >> 8) & 0xFF, field_b_idx & 0xFF, 0x2D, 0x15, 0x04, 0x15, 0x05, 0x2B, 0xB8, (mref_v2 >> 8) & 0xFF, mref_v2 & 0xFF, 0xB1]))
            new_max_stack = max(max_stack, 6)
            expected_last = 7439
            ff = bytearray([255]) + struct.pack(">HH", 0, 6) + struct.pack(">BH", 7, 46) + struct.pack(">BH", 7, 86) + bytearray([0]) + struct.pack(">BH", 7, 28) + bytearray([1, 1]) + struct.pack(">H", 0)
            patched_bd = True
        elif mname == "x":
            assert code_len == 877 and code[876] == 0xB1 and code[6] == 0xAA
            ts_pad_end = (6 + 4) & ~3
            struct.pack_into(">i", code, ts_pad_end, 877 - 6)
            code.extend(bytearray([0x2A, 0xB4, (field_b_idx >> 8) & 0xFF, field_b_idx & 0xFF, 0x1C, 0x2B, 0xB8, (mref_boss >> 8) & 0xFF, mref_boss & 0xFF, 0xB1]))
            new_max_stack = max(max_stack, 4)
            expected_last = 876
            ff = bytearray([255]) + struct.pack(">HH", 0, 3) + struct.pack(">BH", 7, 46) + struct.pack(">BH", 7, 86) + bytearray([1]) + struct.pack(">H", 0)
            patched_x = True
        elif mname == "ax":
            assert code_len == 219 and code[218] == 0xB1 and code[10] == 0xAA
            ts_pad_end = (10 + 4) & ~3
            struct.pack_into(">i", code, ts_pad_end, 219 - 10)
            code.extend(bytearray([0x2A, 0xB4, (field_b_idx >> 8) & 0xFF, field_b_idx & 0xFF, 0x1D, 0x2B, 0xB8, (mref_trade >> 8) & 0xFF, mref_trade & 0xFF, 0xB1]))
            new_max_stack = max(max_stack, 4)
            expected_last = 218
            ff = bytearray([255]) + struct.pack(">HH", 0, 4) + struct.pack(">BH", 7, 46) + struct.pack(">BH", 7, 86) + struct.pack(">BH", 7, 178) + bytearray([1]) + struct.pack(">H", 0)
            patched_ax = True
        elif mname == "cz":
            assert code_len == 460 and code[459] == 0xB1 and code[6] == 0xAA
            ts_pad_end = (6 + 4) & ~3
            struct.pack_into(">i", code, ts_pad_end, 460 - 6)
            code.extend(bytearray([0x2A, 0xB4, (field_b_idx >> 8) & 0xFF, field_b_idx & 0xFF, 0x1C, 0x2B, 0xB8, (mref_clan_cz >> 8) & 0xFF, mref_clan_cz & 0xFF, 0xB1]))
            new_max_stack = max(max_stack, 4)
            expected_last = 459
            ff = bytearray([255]) + struct.pack(">HH", 0, 3) + struct.pack(">BH", 7, 46) + struct.pack(">BH", 7, 86) + bytearray([1]) + struct.pack(">H", 0)
            patched_cz = True
        elif mname in ("be", "bf", "bw"):
            exp_len, exp_sw, target_mref = (
                (174, 0xAB, mref_c33) if mname == "be"
                else ((276, 0xAB, mref_c111) if mname == "bf" else (154, 0xAA, mref_c19))
            )
            assert code_len == exp_len and code[exp_len - 1] == 0xB1 and code[6] == exp_sw
            ts_pad_end = (6 + 4) & ~3
            struct.pack_into(">i", code, ts_pad_end, exp_len - 6)
            code.extend(bytearray([0x2A, 0xB4, (field_b_idx >> 8) & 0xFF, field_b_idx & 0xFF, 0x1C, 0x2B, 0xB8, (target_mref >> 8) & 0xFF, target_mref & 0xFF, 0xB1]))
            new_max_stack = max(max_stack, 4)
            expected_last = exp_len - 1
            ff = bytearray([255]) + struct.pack(">HH", 0, 3) + struct.pack(">BH", 7, 46) + struct.pack(">BH", 7, 86) + bytearray([1]) + struct.pack(">H", 0)
            if mname == "be":
                patched_be = True
            elif mname == "bf":
                patched_bf = True
            else:
                patched_bw = True
        else:
            assert code_len == 540 and code[539] == 0xB1 and code[352] == 0x2B and code[470] == 0xA7 and code[473] == 0x2B
            # Đặt 110 byte nop ở 352..461 rồi mới chèn invoke + goto 539 ở 462..472
            # để KHÔNG tạo dead-code sau goto trước StackMapFrame @473!
            patch_r = bytearray([
                0x2A,
                0xB4, (field_b_idx >> 8) & 0xFF, field_b_idx & 0xFF,
                0x2B,
                0xB8, (mref_wchat >> 8) & 0xFF, mref_wchat & 0xFF,
                0xA7, 0x00, 0x45,
            ])
            start_r = 473 - len(patch_r)
            for zi in range(352, start_r):
                code[zi] = 0x00
            code[start_r:473] = patch_r
            new_max_stack = max(max_stack, 3)
            expected_last = None
            ff = None
            patched_r = True

        new_sub_attrs = bytearray()
        for _ in range(sub_ac):
            s_ani = struct.unpack_from(">H", abody, rest_pos)[0]
            rest_pos += 2
            s_alen = struct.unpack_from(">I", abody, rest_pos)[0]
            rest_pos += 4
            s_name = cp[s_ani][1]
            s_data = bytearray(abody[rest_pos : rest_pos + s_alen])
            rest_pos += s_alen
            if s_name == "StackMapTable" and ff is not None:
                num_entries, cur_off = parse_last_stackmap_offset(s_data)
                assert cur_off == expected_last
                struct.pack_into(">H", s_data, 0, num_entries + 1)
                s_data.extend(ff)
            new_sub_attrs.extend(struct.pack(">HI", s_ani, len(s_data)))
            new_sub_attrs.extend(s_data)

        new_code_attr = bytearray()
        new_code_attr.extend(struct.pack(">HHI", new_max_stack, max_locals, len(code)))
        new_code_attr.extend(code)
        new_code_attr.extend(exc_bytes)
        new_code_attr.extend(struct.pack(">H", sub_ac))
        new_code_attr.extend(new_sub_attrs)
        out_methods.extend(struct.pack(">HI", ani, len(new_code_attr)))
        out_methods.extend(new_code_attr)

assert patched_bd and patched_x and patched_r and patched_ax and patched_cz and patched_be and patched_bf and patched_bw
final_cls = bytearray(raw[:8]) + struct.pack(">H", next_cp) + raw[10:cp_end_pos] + new_cp_bytes + raw[cp_end_pos:m_start_pos] + out_methods + raw[p:]

out_path = os.path.join(ROOT, "Client", "patch_classes", "ady.class")
os.makedirs(os.path.dirname(out_path), exist_ok=True)
with open(out_path, "wb") as f:
    f.write(final_cls)
print(f"Patched {out_path} ({len(final_cls)} bytes)")

# --- Vá atq$d.class (PopupInfoItem Star Bar): 1..5 sao -> 5 màu sao tăng dần khớp 5 màu viền cấp đồ ---
# 1 sao (<=1): mainimg/11 (Sao vàng) | 2 sao (>1): mainimg/132 | 3 sao (>2): mainimg/133 | 4 sao (>3): mainimg/134 | 5 sao (>4): mainimg/135
with zipfile.ZipFile(jar_path, "r") as zf:
    star_raw = bytearray(zf.read("atq$d.class"))

matched_star_offset = -1
for i in range(len(star_raw) - 60):
    if (
        star_raw[i + 4 : i + 6] == bytes([0x10, 0x08])
        and star_raw[i + 21 : i + 23] == bytes([0x10, 0x06])
        and star_raw[i + 38] == 0x07
        and star_raw[i + 54] == 0x05
    ):
        matched_star_offset = i
        break

assert matched_star_offset >= 0, "Could not locate star color thresholds in atq$d.class!"
star_raw[matched_star_offset + 5] = 0x04   # bipush 4 (i > 4 -> 5 sao: Tím)
star_raw[matched_star_offset + 22] = 0x03  # bipush 3 (i > 3 -> 4 sao: Đỏ/Hồng)
star_raw[matched_star_offset + 38] = 0x05  # iconst_2 (i > 2 -> 3 sao: Xanh lam)
star_raw[matched_star_offset + 54] = 0x04  # iconst_1 (i > 1 -> 2 sao: Xanh lá; 1 sao: Vàng)

star_out_path = os.path.join(ROOT, "Client", "patch_classes", "atq$d.class")
with open(star_out_path, "wb") as f:
    f.write(star_raw)
print(f"Patched {star_out_path} ({len(star_raw)} bytes)")


def patch_ajx():
    """Hook ajx.e(float) -> WorldLayerPipeline, nop avc.c() in ajx.aa(), and raise ajx.a(float) dt cap to 0.033333335f."""
    with zipfile.ZipFile(jar_path, "r") as zf:
        ajx_raw = bytearray(zf.read("ajx.class"))

    pos_a = 8
    cp_cnt = struct.unpack_from(">H", ajx_raw, pos_a)[0]
    pos_a += 2
    jcp = [None]
    jcp_offsets = [None]
    idx_a = 1
    while idx_a < cp_cnt:
        t = ajx_raw[pos_a]
        pos_a += 1
        jcp_offsets.append(pos_a)
        if t == 1:
            ln_a = struct.unpack_from(">H", ajx_raw, pos_a)[0]
            pos_a += 2
            s_a = ajx_raw[pos_a : pos_a + ln_a].decode("utf-8", errors="surrogatepass")
            pos_a += ln_a
            jcp.append((t, s_a))
        elif t in (3, 4):
            jcp.append((t, ajx_raw[pos_a : pos_a + 4]))
            pos_a += 4
        elif t in (5, 6):
            jcp.append((t, ajx_raw[pos_a : pos_a + 8]))
            pos_a += 8
            jcp.append(None)
            jcp_offsets.append(None)
            idx_a += 1
        elif t in (7, 8, 16, 19, 20):
            jcp.append((t, struct.unpack_from(">H", ajx_raw, pos_a)[0]))
            pos_a += 2
        elif t in (9, 10, 11, 12, 17, 18):
            a1, a2 = struct.unpack_from(">HH", ajx_raw, pos_a)
            pos_a += 4
            jcp.append((t, a1, a2))
        elif t == 15:
            a1, a2 = struct.unpack_from(">BH", ajx_raw, pos_a)
            pos_a += 3
            jcp.append((t, a1, a2))
        else:
            raise RuntimeError(f"Unknown ajx CP tag {t}")
        idx_a += 1

    old_dt_bytes = struct.pack(">f", 0.013333334)
    new_dt_bytes = struct.pack(">f", 0.033333335)
    assert old_dt_bytes == b"\x3c\x5a\x74\x0e" and new_dt_bytes == b"\x3d\x08\x88\x89"
    dt_float_matches = [
        (k_i, jcp_offsets[k_i])
        for k_i, k_e in enumerate(jcp)
        if k_e and k_e[0] == 4 and bytes(k_e[1]) == old_dt_bytes
    ]
    assert len(dt_float_matches) == 1, f"Expected single 0.013333334f float in ajx CP, got {dt_float_matches}"
    dt_cp_idx, dt_cp_off = dt_float_matches[0]
    assert dt_cp_idx <= 255 and bytes(ajx_raw[dt_cp_off : dt_cp_off + 4]) == old_dt_bytes
    ajx_raw[dt_cp_off : dt_cp_off + 4] = new_dt_bytes

    avc_c_mref_idx = None
    for k_i, k_e in enumerate(jcp):
        if k_e and k_e[0] == 10:
            c_name = jcp[jcp[k_e[1]][1]][1]
            k_nt = jcp[k_e[2]]
            if c_name == "avc" and jcp[k_nt[1]][1] == "c" and jcp[k_nt[2]][1] == "()V":
                assert avc_c_mref_idx is None, "Duplicate avc.c:()V Methodref in ajx CP"
                avc_c_mref_idx = k_i
    assert avc_c_mref_idx is not None, "Could not locate avc.c:()V Methodref in ajx CP"

    jcp_end = pos_a
    ext_cp = bytearray()
    ext_next = [cp_cnt]

    def x_utf8(val):
        b = val.encode("utf-8")
        ext_cp.append(1)
        ext_cp.extend(struct.pack(">H", len(b)))
        ext_cp.extend(b)
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def x_class(u):
        ext_cp.append(7)
        ext_cp.extend(struct.pack(">H", u))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def x_nat(ni_u, di_u):
        ext_cp.append(12)
        ext_cp.extend(struct.pack(">HH", ni_u, di_u))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def x_mref(ci, nati):
        ext_cp.append(10)
        ext_cp.extend(struct.pack(">HH", ci, nati))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def x_fref(ci, nati):
        ext_cp.append(9)
        ext_cp.extend(struct.pack(">HH", ci, nati))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    ajx_cls_idx = None
    existing_frefs = {}
    for k_i, k_e in enumerate(jcp):
        if k_e and k_e[0] == 7 and jcp[k_e[1]][1] == "ajx":
            ajx_cls_idx = k_i
        elif k_e and k_e[0] == 9:
            c_name = jcp[jcp[k_e[1]][1]][1]
            if c_name == "ajx":
                k_nt = jcp[k_e[2]]
                existing_frefs[(jcp[k_nt[1]][1], jcp[k_nt[2]][1])] = k_i
    assert ajx_cls_idx is not None

    req_fields = [
        ("ao", "[Lcom/badlogic/gdx/utils/Array;"),
        ("ae", "Lcom/badlogic/gdx/utils/Array;"),
        ("aa", "Lcom/badlogic/gdx/utils/Array;"),
        ("z", "Lcom/badlogic/gdx/utils/Array;"),
        ("af", "Lcom/badlogic/gdx/utils/Array;"),
        ("x", "Lcom/badlogic/gdx/utils/Array;"),
        ("ac", "Lcom/badlogic/gdx/utils/Array;"),
        ("y", "Lcom/badlogic/gdx/utils/Array;"),
        ("ad", "Lcom/badlogic/gdx/utils/Array;"),
        ("ag", "Lcom/badlogic/gdx/utils/Array;"),
        ("ak", "Lcom/badlogic/gdx/utils/Array;"),
        ("m", "Lcom/badlogic/gdx/graphics/Color;"),
    ]
    fref_indices = []
    for fname, fdesc in req_fields:
        f_idx = existing_frefs.get((fname, fdesc))
        if f_idx is None:
            f_idx = x_fref(ajx_cls_idx, x_nat(x_utf8(fname), x_utf8(fdesc)))
        fref_indices.append(f_idx)

    render_desc = (
        "(Lajx;F[Lcom/badlogic/gdx/utils/Array;Lcom/badlogic/gdx/utils/Array;"
        "Lcom/badlogic/gdx/utils/Array;Lcom/badlogic/gdx/utils/Array;"
        "Lcom/badlogic/gdx/utils/Array;Lcom/badlogic/gdx/utils/Array;"
        "Lcom/badlogic/gdx/utils/Array;Lcom/badlogic/gdx/utils/Array;"
        "Lcom/badlogic/gdx/utils/Array;Lcom/badlogic/gdx/utils/Array;"
        "Lcom/badlogic/gdx/utils/Array;Lcom/badlogic/gdx/graphics/Color;)V"
    )
    mref_world_pipe = x_mref(
        x_class(x_utf8("WorldLayerPipeline")),
        x_nat(x_utf8("renderWorldPass"), x_utf8(render_desc)),
    )

    ap = jcp_end + 6
    a_icnt = struct.unpack_from(">H", ajx_raw, ap)[0]
    ap += 2 + 2 * a_icnt
    a_fcnt = struct.unpack_from(">H", ajx_raw, ap)[0]
    ap += 2
    for _ in range(a_fcnt):
        ap += 6
        f_ac = struct.unpack_from(">H", ajx_raw, ap)[0]
        ap += 2
        for _ in range(f_ac):
            ap += 2
            f_alen = struct.unpack_from(">I", ajx_raw, ap)[0]
            ap += 4 + f_alen

    a_mcnt = struct.unpack_from(">H", ajx_raw, ap)[0]
    ap += 2
    ajx_m_start = ap
    ajx_out_methods = bytearray()
    patched_e = False
    patched_aa_gc = False
    verified_a_dt = False

    new_code = bytearray([0x2A, 0x23])  # aload_0, fload_1
    for f_idx in fref_indices:
        new_code.extend([0x2A, 0xB4, (f_idx >> 8) & 0xFF, f_idx & 0xFF])
    new_code.extend([0xB8, (mref_world_pipe >> 8) & 0xFF, mref_world_pipe & 0xFF, 0xB1])

    gc_call_bytes = bytes([0xB8, (avc_c_mref_idx >> 8) & 0xFF, avc_c_mref_idx & 0xFF])
    dt_clamp_bytes = bytes([0x12, dt_cp_idx, 0x23, 0xB8])

    for _ in range(a_mcnt):
        m0_a = ap
        _, m_ni, m_di, m_ac = struct.unpack_from(">HHHH", ajx_raw, ap)
        ap += 8
        m_name = jcp[m_ni][1]
        m_desc = jcp[m_di][1]
        is_e = m_name == "e" and m_desc == "(F)V"
        is_aa = m_name == "aa" and m_desc == "()V"
        is_a = m_name == "a" and m_desc == "(F)V"
        if not (is_e or is_aa or is_a):
            for _ in range(m_ac):
                ap += 2
                m_alen = struct.unpack_from(">I", ajx_raw, ap)[0]
                ap += 4 + m_alen
            ajx_out_methods.extend(ajx_raw[m0_a:ap])
            continue

        ajx_out_methods.extend(ajx_raw[m0_a:ap])
        for _ in range(m_ac):
            c_ani = struct.unpack_from(">H", ajx_raw, ap)[0]
            ap += 2
            c_alen = struct.unpack_from(">I", ajx_raw, ap)[0]
            ap += 4
            c_body = bytearray(ajx_raw[ap : ap + c_alen])
            ap += c_alen
            if jcp[c_ani][1] != "Code":
                ajx_out_methods.extend(struct.pack(">HI", c_ani, c_alen))
                ajx_out_methods.extend(c_body)
                continue
            if is_e:
                new_attr = bytearray()
                new_attr.extend(struct.pack(">HHI", 16, 2, len(new_code)))
                new_attr.extend(new_code)
                new_attr.extend(struct.pack(">HH", 0, 0))
                ajx_out_methods.extend(struct.pack(">HI", c_ani, len(new_attr)))
                ajx_out_methods.extend(new_attr)
                patched_e = True
            elif is_aa:
                code_len = struct.unpack_from(">I", c_body, 4)[0]
                code_slice = c_body[8 : 8 + code_len]
                assert code_slice.count(gc_call_bytes) == 1, f"Unexpected avc.c() count in ajx.aa(): {code_slice.count(gc_call_bytes)}"
                gc_off = code_slice.index(gc_call_bytes)
                assert gc_off + 3 < code_len and code_slice[gc_off + 3] == 0xB1, "Unexpected instruction after avc.c() in ajx.aa()"
                c_body[8 + gc_off : 8 + gc_off + 3] = b"\x00\x00\x00"
                ajx_out_methods.extend(struct.pack(">HI", c_ani, len(c_body)))
                ajx_out_methods.extend(c_body)
                patched_aa_gc = True
            else:  # is_a
                code_len = struct.unpack_from(">I", c_body, 4)[0]
                code_slice = c_body[8 : 8 + code_len]
                assert code_slice.count(dt_clamp_bytes) == 1, f"Could not verify dt clamp in ajx.a(float)"
                dt_off = code_slice.index(dt_clamp_bytes)
                assert code_slice[dt_off + 6 : dt_off + 10] == b"\x10\x64\x10\x64", "Expected World.step(..., 100, 100) after dt clamp in ajx.a(float)"
                ajx_out_methods.extend(struct.pack(">HI", c_ani, len(c_body)))
                ajx_out_methods.extend(c_body)
                verified_a_dt = True

    assert patched_e and patched_aa_gc and verified_a_dt, (
        f"ajx patch incomplete: e={patched_e}, aa={patched_aa_gc}, a={verified_a_dt}"
    )
    ajx_final = (
        bytearray(ajx_raw[:8])
        + struct.pack(">H", ext_next[0])
        + ajx_raw[10:jcp_end]
        + ext_cp
        + ajx_raw[jcp_end:ajx_m_start]
        + ajx_out_methods
        + ajx_raw[ap:]
    )
    ajx_out_path = os.path.join(ROOT, "Client", "patch_classes", "ajx.class")
    with open(ajx_out_path, "wb") as f:
        f.write(ajx_final)
    print(f"Patched {ajx_out_path} ({len(ajx_final)} bytes)")


patch_ajx()


def patch_atq():
    """Hook atq.a(agh) body text -> ExtendedEquipTooltipHelper.buildTooltipBody(agh, StringBuilder)."""
    with zipfile.ZipFile(jar_path, "r") as zf:
        atq_raw = bytearray(zf.read("atq.class"))

    pos_t = 8
    cp_cnt = struct.unpack_from(">H", atq_raw, pos_t)[0]
    pos_t += 2
    tcp = [None]
    idx_t = 1
    while idx_t < cp_cnt:
        t = atq_raw[pos_t]
        pos_t += 1
        if t == 1:
            ln_t = struct.unpack_from(">H", atq_raw, pos_t)[0]
            pos_t += 2
            s_t = atq_raw[pos_t : pos_t + ln_t].decode("utf-8", errors="surrogatepass")
            pos_t += ln_t
            tcp.append((t, s_t))
        elif t in (3, 4):
            tcp.append((t, atq_raw[pos_t : pos_t + 4]))
            pos_t += 4
        elif t in (5, 6):
            tcp.append((t, atq_raw[pos_t : pos_t + 8]))
            pos_t += 8
            tcp.append(None)
            idx_t += 1
        elif t in (7, 8, 16, 19, 20):
            tcp.append((t, struct.unpack_from(">H", atq_raw, pos_t)[0]))
            pos_t += 2
        elif t in (9, 10, 11, 12, 17, 18):
            a1, a2 = struct.unpack_from(">HH", atq_raw, pos_t)
            pos_t += 4
            tcp.append((t, a1, a2))
        elif t == 15:
            a1, a2 = struct.unpack_from(">BH", atq_raw, pos_t)
            pos_t += 3
            tcp.append((t, a1, a2))
        else:
            raise RuntimeError(f"Unknown atq CP tag {t}")
        idx_t += 1

    tcp_end = pos_t
    ext_cp = bytearray()
    ext_next = [cp_cnt]

    def t_utf8(val):
        b = val.encode("utf-8")
        ext_cp.append(1)
        ext_cp.extend(struct.pack(">H", len(b)))
        ext_cp.extend(b)
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def t_class(u):
        ext_cp.append(7)
        ext_cp.extend(struct.pack(">H", u))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def t_nat(ni_u, di_u):
        ext_cp.append(12)
        ext_cp.extend(struct.pack(">HH", ni_u, di_u))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def t_mref(ci, nati):
        ext_cp.append(10)
        ext_cp.extend(struct.pack(">HH", ci, nati))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    cls_helper = t_class(t_utf8("ExtendedEquipTooltipHelper"))
    mref_title = t_mref(
        cls_helper,
        t_nat(t_utf8("buildTooltipTitle"), t_utf8("(Lagh;Ljava/lang/String;)Ljava/lang/String;")),
    )
    mref_tooltip = t_mref(
        cls_helper,
        t_nat(t_utf8("buildTooltipBody"), t_utf8("(Lagh;Ljava/lang/StringBuilder;)Ljava/lang/String;")),
    )

    tp = tcp_end + 6
    t_icnt = struct.unpack_from(">H", atq_raw, tp)[0]
    tp += 2 + 2 * t_icnt
    t_fcnt = struct.unpack_from(">H", atq_raw, tp)[0]
    tp += 2
    for _ in range(t_fcnt):
        tp += 6
        f_ac = struct.unpack_from(">H", atq_raw, tp)[0]
        tp += 2
        for _ in range(f_ac):
            tp += 2
            f_alen = struct.unpack_from(">I", atq_raw, tp)[0]
            tp += 4 + f_alen

    t_mcnt = struct.unpack_from(">H", atq_raw, tp)[0]
    tp += 2
    atq_m_start = tp
    atq_out_methods = bytearray()
    patched_a = False

    # Original bytecode @1028..1062 (35B) in atq.a(agh): ce.setText(rawTitle) + this.cf + new StringBuilder() + sb.toString() + "\n"
    # NOTE: StackMapTable @992/@1028 marks locals[1] (agh) as Top (dead), so NEVER emit aload_1 (0x2B) here!
    # Instead read this.ci.a() (aload_0; getfield #283 ci:Lall; invokevirtual #352 all.a:()Lagh;), identical to @8..12.
    expected_tail = bytes.fromhex("2ab401172cb602082ab40118bb00c059b7020e1904b60212b602111218b60211b60212")
    replacement_tail = bytearray([
        0x2A,
        0xB4, 0x01, 0x17,
        0x2A, 0xB4, 0x01, 0x1B, 0xB6, 0x01, 0x60,
        0x2C,
        0xB8, (mref_title >> 8) & 0xFF, mref_title & 0xFF,
        0xB6, 0x02, 0x08,
        0x2A,
        0xB4, 0x01, 0x18,
        0x2A, 0xB4, 0x01, 0x1B, 0xB6, 0x01, 0x60,
        0x19, 0x04,
        0xB8, (mref_tooltip >> 8) & 0xFF, mref_tooltip & 0xFF,
        0x00,
    ])
    assert len(expected_tail) == 35 and len(replacement_tail) == 35

    # Original bytecode @328..337 in atq.d(): getstatic aeh.g; bipush 26 (0x1A -> 0x1B = 27pt); ldc 2.5f; invokestatic aeh.a
    expected_d_cf = bytes.fromhex("b200cd101a1205b8014e")

    for _ in range(t_mcnt):
        m0_t = tp
        _, m_ni, m_di, m_ac = struct.unpack_from(">HHHH", atq_raw, tp)
        tp += 8
        m_name = tcp[m_ni][1]
        m_desc = tcp[m_di][1]
        is_method_a = (m_name == "a" and m_desc == "(Lagh;)V")
        is_method_d = (m_name == "d" and m_desc == "()V")
        if not (is_method_a or is_method_d):
            for _ in range(m_ac):
                tp += 2
                m_alen = struct.unpack_from(">I", atq_raw, tp)[0]
                tp += 4 + m_alen
            atq_out_methods.extend(atq_raw[m0_t:tp])
            continue

        atq_out_methods.extend(atq_raw[m0_t:tp])
        for _ in range(m_ac):
            c_ani = struct.unpack_from(">H", atq_raw, tp)[0]
            tp += 2
            c_alen = struct.unpack_from(">I", atq_raw, tp)[0]
            tp += 4
            c_body = bytearray(atq_raw[tp : tp + c_alen])
            tp += c_alen
            if tcp[c_ani][1] != "Code":
                atq_out_methods.extend(struct.pack(">HI", c_ani, c_alen))
                atq_out_methods.extend(c_body)
                continue
            code_len = struct.unpack_from(">I", c_body, 4)[0]
            if is_method_d:
                assert code_len == 461 and bytes(c_body[8 + 328 : 8 + 338]) == expected_d_cf, "Unexpected bytecode in atq.d()"
                c_body[8 + 332] = 0x1B  # bipush 27 (cf body 27pt so stat lines pop & match UiPalette.SIZE_STAT)
            else:
                assert code_len == 1079 and bytes(c_body[8 + 1028 : 8 + 1063]) == expected_tail, "Unexpected bytecode in atq.a(agh)"
                c_body[8 + 1028 : 8 + 1063] = replacement_tail
                patched_a = True
            atq_out_methods.extend(struct.pack(">HI", c_ani, len(c_body)))
            atq_out_methods.extend(c_body)

    assert patched_a, "Failed to patch atq.a(agh)"
    atq_final = (
        bytearray(atq_raw[:8])
        + struct.pack(">H", ext_next[0])
        + atq_raw[10:tcp_end]
        + ext_cp
        + atq_raw[tcp_end:atq_m_start]
        + atq_out_methods
        + atq_raw[tp:]
    )
    atq_out_path = os.path.join(ROOT, "Client", "patch_classes", "atq.class")
    with open(atq_out_path, "wb") as f:
        f.write(atq_final)
    print(f"Patched {atq_out_path} ({len(atq_final)} bytes)")


patch_atq()


def patch_shop_price_card(class_name, expected_hex, field_g_idx, helper_method):
    """Hook aqv$a.b() / aqy$a.b() currency icon placement -> ShopPriceIconHelper.<helper_method>(Table, als)."""
    with zipfile.ZipFile(jar_path, "r") as zf:
        sraw = bytearray(zf.read(class_name))

    sp = 8
    cp_cnt = struct.unpack_from(">H", sraw, sp)[0]
    sp += 2
    scp = [None]
    si = 1
    while si < cp_cnt:
        t = sraw[sp]
        sp += 1
        if t == 1:
            ln = struct.unpack_from(">H", sraw, sp)[0]
            sp += 2
            scp.append((t, sraw[sp : sp + ln].decode("utf-8", errors="surrogatepass")))
            sp += ln
        elif t in (3, 4):
            scp.append((t, sraw[sp : sp + 4]))
            sp += 4
        elif t in (5, 6):
            scp.append((t, sraw[sp : sp + 8]))
            sp += 8
            scp.append(None)
            si += 1
        elif t in (7, 8, 16, 19, 20):
            scp.append((t, struct.unpack_from(">H", sraw, sp)[0]))
            sp += 2
        elif t in (9, 10, 11, 12, 17, 18):
            scp.append((t, struct.unpack_from(">HH", sraw, sp)))
            sp += 4
        elif t == 15:
            scp.append((t, struct.unpack_from(">BH", sraw, sp)))
            sp += 3
        else:
            raise RuntimeError(f"Unknown CP tag {t} in {class_name}")
        si += 1

    scp_end = sp
    ext_cp = bytearray()
    ext_next = [cp_cnt]

    def s_utf8(val):
        b = val.encode("utf-8")
        ext_cp.append(1)
        ext_cp.extend(struct.pack(">H", len(b)))
        ext_cp.extend(b)
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def s_class(u):
        ext_cp.append(7)
        ext_cp.extend(struct.pack(">H", u))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def s_nat(nu, du):
        ext_cp.append(12)
        ext_cp.extend(struct.pack(">HH", nu, du))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    def s_mref(ci, nati):
        ext_cp.append(10)
        ext_cp.extend(struct.pack(">HH", ci, nati))
        res = ext_next[0]
        ext_next[0] += 1
        return res

    mref_align = s_mref(
        s_class(s_utf8("ShopPriceIconHelper")),
        s_nat(s_utf8(helper_method), s_utf8("(Lcom/badlogic/gdx/scenes/scene2d/ui/Table;Lals;)V")),
    )

    tp = scp_end + 6
    tp += 2 + 2 * struct.unpack_from(">H", sraw, tp)[0]
    fcnt = struct.unpack_from(">H", sraw, tp)[0]
    tp += 2
    for _ in range(fcnt):
        tp += 6
        ac = struct.unpack_from(">H", sraw, tp)[0]
        tp += 2
        for _ in range(ac):
            tp += 2
            tp += 4 + struct.unpack_from(">I", sraw, tp)[0]

    mcnt = struct.unpack_from(">H", sraw, tp)[0]
    tp += 2
    m_start = tp
    out_m = bytearray()
    patched = False

    expected_b = bytes.fromhex(expected_hex)
    replacement_b = bytearray([
        0x2C,
        0x2A, 0xB4, (field_g_idx >> 8) & 0xFF, field_g_idx & 0xFF,
        0xB8, (mref_align >> 8) & 0xFF, mref_align & 0xFF,
    ]) + bytearray(len(expected_b) - 8)
    assert len(expected_b) == 27 and len(replacement_b) == 27

    for _ in range(mcnt):
        m0 = tp
        _, ni, di, ac = struct.unpack_from(">HHHH", sraw, tp)
        tp += 8
        if not (scp[ni][1] == "b" and scp[di][1] == "()V"):
            for _ in range(ac):
                tp += 2
                tp += 4 + struct.unpack_from(">I", sraw, tp)[0]
            out_m.extend(sraw[m0:tp])
            continue
        out_m.extend(sraw[m0:tp])
        for _ in range(ac):
            ani = struct.unpack_from(">H", sraw, tp)[0]
            tp += 2
            alen = struct.unpack_from(">I", sraw, tp)[0]
            tp += 4
            body = bytearray(sraw[tp : tp + alen])
            tp += alen
            if scp[ani][1] != "Code":
                out_m.extend(struct.pack(">HI", ani, alen))
                out_m.extend(body)
                continue
            assert bytes(body[8 + 251 : 8 + 278]) == expected_b, f"Unexpected bytecode in {class_name}.b()"
            body[8 + 251 : 8 + 278] = replacement_b
            out_m.extend(struct.pack(">HI", ani, len(body)))
            out_m.extend(body)
            patched = True

    assert patched, f"Failed to patch {class_name}.b()"
    final_bytes = (
        bytearray(sraw[:8])
        + struct.pack(">H", ext_next[0])
        + sraw[10:scp_end]
        + ext_cp
        + sraw[scp_end:m_start]
        + out_m
        + sraw[tp:]
    )
    out_path = os.path.join(ROOT, "Client", "patch_classes", class_name)
    with open(out_path, "wb") as f:
        f.write(final_bytes)
    print(f"Patched {out_path} ({len(final_bytes)} bytes)")


patch_shop_price_card("aqv$a.class", "2c2ab40039b600651206b60063b6005ab6005d1203b60060b60062", 0x0039, "addMainPriceIcon")
patch_shop_price_card("aqy$a.class", "2c2ab4004bb6007b1208b60079b60070b600731203b60076b60078", 0x004B, "addSpecialPriceIcon")


def patch_abh():
    """Hook abh.a(xy, long, boolean) HP subtraction -> BossEngine.applyClientDamageHp(abh, long) so live Bosses never fake-die/lose focus."""
    with zipfile.ZipFile(jar_path, "r") as zf:
        raw = bytearray(zf.read("abh.class"))

    pos = 8
    cp_cnt = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    cp = [None]
    i = 1
    while i < cp_cnt:
        t = raw[pos]
        pos += 1
        if t == 1:
            ln = struct.unpack_from(">H", raw, pos)[0]
            pos += 2
            cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass")))
            pos += ln
        elif t in (3, 4):
            cp.append((t, raw[pos : pos + 4]))
            pos += 4
        elif t in (5, 6):
            cp.append((t, raw[pos : pos + 8]))
            pos += 8
            cp.append(None)
            i += 1
        elif t in (7, 8, 16, 19, 20):
            cp.append((t, struct.unpack_from(">H", raw, pos)[0]))
            pos += 2
        elif t in (9, 10, 11, 12, 17, 18):
            cp.append((t, struct.unpack_from(">HH", raw, pos)))
            pos += 4
        elif t == 15:
            cp.append((t, struct.unpack_from(">BH", raw, pos)))
            pos += 3
        else:
            raise RuntimeError(f"Unknown abh CP tag {t}")
        i += 1

    cp_end = pos
    ext_cp = bytearray()
    ext_next = [cp_cnt]

    def b_utf8(val):
        b = val.encode("utf-8")
        ext_cp.append(1)
        ext_cp.extend(struct.pack(">H", len(b)))
        ext_cp.extend(b)
        r = ext_next[0]
        ext_next[0] += 1
        return r

    def b_class(u):
        ext_cp.append(7)
        ext_cp.extend(struct.pack(">H", u))
        r = ext_next[0]
        ext_next[0] += 1
        return r

    def b_nat(nu, du):
        ext_cp.append(12)
        ext_cp.extend(struct.pack(">HH", nu, du))
        r = ext_next[0]
        ext_next[0] += 1
        return r

    def b_mref(ci, nati):
        ext_cp.append(10)
        ext_cp.extend(struct.pack(">HH", ci, nati))
        r = ext_next[0]
        ext_next[0] += 1
        return r

    mref_apply = b_mref(
        b_class(b_utf8("BossEngine")),
        b_nat(b_utf8("applyClientDamageHp"), b_utf8("(Labh;J)Z")),
    )

    tp = cp_end + 6
    icnt = struct.unpack_from(">H", raw, tp)[0]
    tp += 2 + 2 * icnt
    fcnt = struct.unpack_from(">H", raw, tp)[0]
    tp += 2
    for _ in range(fcnt):
        tp += 6
        ac = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        for _ in range(ac):
            tp += 2
            tp += 4 + struct.unpack_from(">I", raw, tp)[0]

    mcnt = struct.unpack_from(">H", raw, tp)[0]
    tp += 2
    m_start = tp
    out_m = bytearray()
    patched = False

    # Original bytes @15..39 (25B) in abh.a(Lxy;JZ)V: this.t.j -= dmg; if (this.t.j > 0L) goto 91;
    expected_dmg = bytes.fromhex("2ab4006f59b4007e2065b5007e2ab4006fb4007e09949d0036")
    replacement_dmg = bytearray([
        0x2A,                                          # @15: aload_0
        0x20,                                          # @16: lload_2
        0xB8, (mref_apply >> 8) & 0xFF, mref_apply & 0xFF,  # @17..19: invokestatic BossEngine.applyClientDamageHp(abh, long)Z
        0x99, 0x00, 0x47,                              # @20..22: ifeq +71 (-> @91, alive -> hurt pose)
    ]) + bytearray(17)                                 # @23..39: 17 nops keeping offsets @40 and @91 unchanged
    assert len(expected_dmg) == 25 and len(replacement_dmg) == 25

    for _ in range(mcnt):
        m0 = tp
        _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp)
        tp += 8
        if not (cp[ni][1] == "a" and cp[di][1] == "(Lxy;JZ)V"):
            for _ in range(ac):
                tp += 2
                tp += 4 + struct.unpack_from(">I", raw, tp)[0]
            out_m.extend(raw[m0:tp])
            continue
        out_m.extend(raw[m0:tp])
        for _ in range(ac):
            ani = struct.unpack_from(">H", raw, tp)[0]
            tp += 2
            alen = struct.unpack_from(">I", raw, tp)[0]
            tp += 4
            body = bytearray(raw[tp : tp + alen])
            tp += alen
            if cp[ani][1] != "Code":
                out_m.extend(struct.pack(">HI", ani, alen))
                out_m.extend(body)
                continue
            code_len = struct.unpack_from(">I", body, 4)[0]
            assert code_len == 148 and bytes(body[8 + 15 : 8 + 40]) == expected_dmg, "Unexpected bytecode in abh.a(xy, long, boolean)"
            body[8 + 15 : 8 + 40] = replacement_dmg
            out_m.extend(struct.pack(">HI", ani, len(body)))
            out_m.extend(body)
            patched = True

    assert patched, "Failed to patch abh.a(xy, long, boolean)"
    final_bytes = (
        bytearray(raw[:8])
        + struct.pack(">H", ext_next[0])
        + raw[10:cp_end]
        + ext_cp
        + raw[cp_end:m_start]
        + out_m
        + raw[tp:]
    )
    out_path = os.path.join(ROOT, "Client", "patch_classes", "abh.class")
    with open(out_path, "wb") as f:
        f.write(final_bytes)
    print(f"Patched {out_path} ({len(final_bytes)} bytes)")


patch_abh()


def patch_trade_ui_hooks():
    """Hook atq$18.a, atb$1.clicked, atb$2.clicked, atc$1.clicked -> TradeUiHelper (safe UI & anti-lock)."""
    def patch_cls(cname, mname, mdesc, expected_len, build_code):
        with zipfile.ZipFile(jar_path, "r") as zf:
            raw = bytearray(zf.read(cname))
        pos = 8
        cp_cnt = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        cp = [None]
        i = 1
        while i < cp_cnt:
            t = raw[pos]
            pos += 1
            if t == 1:
                ln = struct.unpack_from(">H", raw, pos)[0]
                pos += 2
                cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass")))
                pos += ln
            elif t in (3, 4):
                cp.append((t, raw[pos : pos + 4]))
                pos += 4
            elif t in (5, 6):
                cp.append((t, raw[pos : pos + 8]))
                pos += 8
                cp.append(None)
                i += 1
            elif t in (7, 8, 16, 19, 20):
                cp.append((t, struct.unpack_from(">H", raw, pos)[0]))
                pos += 2
            elif t in (9, 10, 11, 12, 17, 18):
                v1, v2 = struct.unpack_from(">HH", raw, pos)
                cp.append((t, v1, v2))
                pos += 4
            elif t == 15:
                v1, v2 = struct.unpack_from(">BH", raw, pos)
                cp.append((t, v1, v2))
                pos += 3
            else:
                raise RuntimeError(f"Unknown CP tag {t} in {cname}")
            i += 1
        cp_end = pos
        ext_cp = bytearray()
        ext_next = [cp_cnt]

        def add_u8(v):
            b = v.encode("utf-8")
            ext_cp.append(1)
            ext_cp.extend(struct.pack(">H", len(b)))
            ext_cp.extend(b)
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_cls(u):
            ext_cp.append(7)
            ext_cp.extend(struct.pack(">H", u))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_nat(nu, du):
            ext_cp.append(12)
            ext_cp.extend(struct.pack(">HH", nu, du))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_mref(ci, nati):
            ext_cp.append(10)
            ext_cp.extend(struct.pack(">HH", ci, nati))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def find_ref(tag, c_name, n_name, d_name=None):
            for idx, e in enumerate(cp):
                if e and e[0] == tag:
                    if tag == 1 and e[1] == c_name:
                        return idx
                    if tag in (9, 10, 11):
                        cn = cp[cp[e[1]][1]][1]
                        nt = cp[e[2]]
                        if cn == c_name and cp[nt[1]][1] == n_name and cp[nt[2]][1] == d_name:
                            return idx
            raise RuntimeError(f"Missing ref {c_name}.{n_name}:{d_name} in {cname}")

        new_stack, new_locals, new_code = build_code(add_u8, add_cls, add_nat, add_mref, find_ref)
        tp = cp_end + 6
        tp += 2 + 2 * struct.unpack_from(">H", raw, tp)[0]
        fcnt = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        for _ in range(fcnt):
            tp += 6
            ac = struct.unpack_from(">H", raw, tp)[0]
            tp += 2
            for _ in range(ac):
                tp += 2
                tp += 4 + struct.unpack_from(">I", raw, tp)[0]
        mcnt = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        m_start = tp
        out_m = bytearray()
        patched = False
        for _ in range(mcnt):
            m0 = tp
            _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp)
            tp += 8
            if not (cp[ni][1] == mname and cp[di][1] == mdesc):
                for _ in range(ac):
                    tp += 2
                    tp += 4 + struct.unpack_from(">I", raw, tp)[0]
                out_m.extend(raw[m0:tp])
                continue
            out_m.extend(raw[m0:tp])
            for _ in range(ac):
                ani = struct.unpack_from(">H", raw, tp)[0]
                tp += 2
                alen = struct.unpack_from(">I", raw, tp)[0]
                tp += 4
                body = bytearray(raw[tp : tp + alen])
                tp += alen
                if cp[ani][1] != "Code":
                    out_m.extend(struct.pack(">HI", ani, alen))
                    out_m.extend(body)
                    continue
                clen = struct.unpack_from(">I", body, 4)[0]
                assert clen == expected_len, f"Unexpected {cname}.{mname} len={clen}"
                new_body = struct.pack(">HHI", new_stack, new_locals, len(new_code)) + new_code + struct.pack(">HH", 0, 0)
                out_m.extend(struct.pack(">HI", ani, len(new_body)))
                out_m.extend(new_body)
                patched = True
        assert patched, f"Failed to patch {cname}.{mname}"
        final_bytes = bytearray(raw[:8]) + struct.pack(">H", ext_next[0]) + raw[10:cp_end] + ext_cp + raw[cp_end:m_start] + out_m + raw[tp:]
        out_path = os.path.join(ROOT, "Client", "patch_classes", cname)
        with open(out_path, "wb") as f:
            f.write(final_bytes)
        print(f"Patched {out_path} ({len(final_bytes)} bytes)")

    patch_cls("atq$18.class", "a", "(Lagh;)V", 141, lambda u8, cls, nat, mref, ref: (
        1, 2, bytearray([0x2B, 0xB8]) + struct.pack(">H", mref(cls(u8("TradeUiHelper")), nat(u8("onPickBagItemForTrade"), u8("(Lagh;)V")))) + bytearray([0xB1])
    ))
    patch_cls("atb$1.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 49, lambda u8, cls, nat, mref, ref: (
        1, 4, bytearray([0x2A, 0xB4]) + struct.pack(">H", ref(9, "atb$1", "a", "Lall;")) + bytearray([0xB8]) + struct.pack(">H", mref(cls(u8("TradeUiHelper")), nat(u8("onClickTradeSlot"), u8("(Lall;)V")))) + bytearray([0xB1])
    ))
    patch_cls("atb$2.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 35, lambda u8, cls, nat, mref, ref: (
        0, 4, bytearray([0xB8]) + struct.pack(">H", mref(cls(u8("TradeUiHelper")), nat(u8("onClickMyGoldBox"), u8("()V")))) + bytearray([0xB1])
    ))
    patch_cls("atc$1.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 73, lambda u8, cls, nat, mref, ref: (
        2, 4,
        bytearray([0x2A, 0xB4]) + struct.pack(">H", ref(9, "atc$1", "a", "Latc;"))
        + bytearray([0x59, 0xB8]) + struct.pack(">H", ref(10, "atc", "a", "(Latc;)Lajq;"))
        + bytearray([0xB8]) + struct.pack(">H", mref(cls(u8("TradeUiHelper")), nat(u8("onClickTradeAction"), u8("(Latc;Lajq;)V"))))
        + bytearray([0xB1])
    ))


patch_trade_ui_hooks()


def patch_clan_ui_hooks():
    """Hook amw$a/b/f, amy$a, amw$d$1$1, amv$1$1 -> ClanUiHelper."""
    def patch_method(cname, mname, mdesc, expected_len, mode, build_fn):
        with zipfile.ZipFile(jar_path, "r") as zf:
            raw = bytearray(zf.read(cname))
        pos = 8
        cp_cnt = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        cp = [None]
        i = 1
        while i < cp_cnt:
            t = raw[pos]
            pos += 1
            if t == 1:
                ln = struct.unpack_from(">H", raw, pos)[0]
                pos += 2
                cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass")))
                pos += ln
            elif t in (3, 4):
                cp.append((t, raw[pos : pos + 4]))
                pos += 4
            elif t in (5, 6):
                cp.append((t, raw[pos : pos + 8]))
                pos += 8
                cp.append(None)
                i += 1
            elif t in (7, 8, 16, 19, 20):
                cp.append((t, struct.unpack_from(">H", raw, pos)[0]))
                pos += 2
            elif t in (9, 10, 11, 12, 17, 18):
                v1, v2 = struct.unpack_from(">HH", raw, pos)
                cp.append((t, v1, v2))
                pos += 4
            elif t == 15:
                v1, v2 = struct.unpack_from(">BH", raw, pos)
                cp.append((t, v1, v2))
                pos += 3
            else:
                raise RuntimeError(f"Unknown CP tag {t} in {cname}")
            i += 1
        cp_end = pos
        ext_cp = bytearray()
        ext_next = [cp_cnt]

        def add_u8(v):
            b = v.encode("utf-8")
            ext_cp.append(1)
            ext_cp.extend(struct.pack(">H", len(b)))
            ext_cp.extend(b)
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_cls(u):
            ext_cp.append(7)
            ext_cp.extend(struct.pack(">H", u))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_nat(nu, du):
            ext_cp.append(12)
            ext_cp.extend(struct.pack(">HH", nu, du))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_mref(ci, nati):
            ext_cp.append(10)
            ext_cp.extend(struct.pack(">HH", ci, nati))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def find_ref(tag, c_name, n_name, d_name=None):
            for idx, e in enumerate(cp):
                if e and e[0] == tag:
                    if tag == 1 and e[1] == c_name:
                        return idx
                    if tag in (9, 10, 11):
                        cn = cp[cp[e[1]][1]][1]
                        nt = cp[e[2]]
                        if cn == c_name and cp[nt[1]][1] == n_name and cp[nt[2]][1] == d_name:
                            return idx
            raise RuntimeError(f"Missing ref {c_name}.{n_name}:{d_name} in {cname}")

        tp = cp_end + 6
        tp += 2 + 2 * struct.unpack_from(">H", raw, tp)[0]
        fcnt = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        for _ in range(fcnt):
            tp += 6
            ac = struct.unpack_from(">H", raw, tp)[0]
            tp += 2
            for _ in range(ac):
                tp += 2
                tp += 4 + struct.unpack_from(">I", raw, tp)[0]
        mcnt = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        m_start = tp
        out_m = bytearray()
        patched = False
        for _ in range(mcnt):
            m0 = tp
            _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp)
            tp += 8
            if not (cp[ni][1] == mname and cp[di][1] == mdesc):
                for _ in range(ac):
                    tp += 2
                    tp += 4 + struct.unpack_from(">I", raw, tp)[0]
                out_m.extend(raw[m0:tp])
                continue
            out_m.extend(raw[m0:tp])
            for _ in range(ac):
                ani = struct.unpack_from(">H", raw, tp)[0]
                tp += 2
                alen = struct.unpack_from(">I", raw, tp)[0]
                tp += 4
                body = bytearray(raw[tp : tp + alen])
                tp += alen
                if cp[ani][1] != "Code":
                    out_m.extend(struct.pack(">HI", ani, alen))
                    out_m.extend(body)
                    continue
                max_stk, max_loc, clen = struct.unpack_from(">HHI", body, 0)
                assert clen == expected_len, f"Unexpected {cname}.{mname} len={clen}"
                if mode == "replace":
                    ns, nl, nc = build_fn(add_u8, add_cls, add_nat, add_mref, find_ref)
                    new_body = struct.pack(">HHI", ns, nl, len(nc)) + nc + struct.pack(">HH", 0, 0)
                else:
                    code = bytearray(body[8 : 8 + clen])
                    assert code[-1] == 0xB1
                    tail_bytes, need_stk = build_fn(add_u8, add_cls, add_nat, add_mref, find_ref)
                    code[-1:] = tail_bytes
                    rest_bytes = body[8 + clen :]
                    new_body = struct.pack(">HHI", max(max_stk, need_stk), max_loc, len(code)) + code + rest_bytes
                out_m.extend(struct.pack(">HI", ani, len(new_body)))
                out_m.extend(new_body)
                patched = True
        assert patched, f"Failed to patch {cname}.{mname}"
        final_bytes = bytearray(raw[:8]) + struct.pack(">H", ext_next[0]) + raw[10:cp_end] + ext_cp + raw[cp_end:m_start] + out_m + raw[tp:]
        out_path = os.path.join(ROOT, "Client", "patch_classes", cname)
        with open(out_path, "wb") as f:
            f.write(final_bytes)
        print(f"Patched {out_path} ({len(final_bytes)} bytes)")

    def patch_tail_helper(cname, mname, mdesc, expected_len, helper_method):
        patch_method(
            cname, mname, mdesc, expected_len, "tail",
            lambda u8, cls, nat, mref, ref: (
                bytearray([0x2A, 0xB8]) + struct.pack(">H", mref(cls(u8("ClanUiHelper")), nat(u8(helper_method), u8("(Ljava/lang/Object;)V")))) + bytearray([0xB1]),
                1,
            ),
        )

    patch_method(
        "aat.class", "a", "(BBJJ)V", 138, "tail",
        lambda u8, cls, nat, mref, ref: (
            bytearray([0x2A, 0xB8])
            + struct.pack(">H", mref(cls(u8("BossEngine")), nat(u8("onMobStatsSynced"), u8("(Laat;)V"))))
            + bytearray([0xB1]),
            1,
        ),
    )

    patch_tail_helper("amw.class", "j", "()V", 99, "reorderClanTabs")
    patch_tail_helper("amw$a.class", "a", "()V", 66, "decorateChestTab")
    patch_tail_helper("amy$a.class", "a", "()V", 9, "decorateNoClanTab")

    with zipfile.ZipFile(jar_path, "r") as zf:
        raw_b = bytearray(zf.read("amw$b.class"))

    def patch_amwb():
        raw = bytearray(raw_b)
        pos = 8
        cp_cnt = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        cp = [None]
        i = 1
        while i < cp_cnt:
            t = raw[pos]; pos += 1
            if t == 1:
                ln = struct.unpack_from(">H", raw, pos)[0]; pos += 2
                cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass"))); pos += ln
            elif t in (3, 4): cp.append((t, raw[pos : pos + 4])); pos += 4
            elif t in (5, 6): cp.append((t, raw[pos : pos + 8])); pos += 8; cp.append(None); i += 1
            elif t in (7, 8, 16, 19, 20): cp.append((t, struct.unpack_from(">H", raw, pos)[0])); pos += 2
            elif t in (9, 10, 11, 12, 17, 18): v1, v2 = struct.unpack_from(">HH", raw, pos); cp.append((t, v1, v2)); pos += 4
            elif t == 15: v1, v2 = struct.unpack_from(">BH", raw, pos); cp.append((t, v1, v2)); pos += 3
            else: raise RuntimeError(f"Unknown CP tag {t}")
            i += 1
        cp_end = pos
        ext_cp = bytearray(); ext_next = [cp_cnt]
        def add_u8(v):
            b = v.encode("utf-8"); ext_cp.append(1); ext_cp.extend(struct.pack(">H", len(b))); ext_cp.extend(b); r = ext_next[0]; ext_next[0] += 1; return r
        def add_cls(u):
            ext_cp.append(7); ext_cp.extend(struct.pack(">H", u)); r = ext_next[0]; ext_next[0] += 1; return r
        def add_nat(nu, du):
            ext_cp.append(12); ext_cp.extend(struct.pack(">HH", nu, du)); r = ext_next[0]; ext_next[0] += 1; return r
        def add_mref(ci, nati):
            ext_cp.append(10); ext_cp.extend(struct.pack(">HH", ci, nati)); r = ext_next[0]; ext_next[0] += 1; return r
        c_info = add_cls(add_u8("ClanInfoUiHelper"))
        sig_obj = add_u8("(Ljava/lang/Object;)V")
        m_dec = add_mref(c_info, add_nat(add_u8("decorateClanInfoTab"), sig_obj))
        m_tmr = add_mref(c_info, add_nat(add_u8("updateLogoValidity"), sig_obj))
        m_ref = add_mref(c_info, add_nat(add_u8("refreshClanInfoTab"), sig_obj))
        m_skl = add_mref(c_info, add_nat(add_u8("refreshSkillDetail"), sig_obj))
        targets = {
            ("a", "()V"): ("tail", m_dec),
            ("b", "(F)V"): ("replace", m_tmr),
            ("a", "(F)V"): ("tail", m_ref),
            ("a", "(Lafi;)V"): ("tail", m_skl),
        }
        tp = cp_end + 6
        tp += 2 + 2 * struct.unpack_from(">H", raw, tp)[0]
        fcnt = struct.unpack_from(">H", raw, tp)[0]; tp += 2
        for _ in range(fcnt):
            tp += 6; ac = struct.unpack_from(">H", raw, tp)[0]; tp += 2
            for _ in range(ac): tp += 2; tp += 4 + struct.unpack_from(">I", raw, tp)[0]
        mcnt = struct.unpack_from(">H", raw, tp)[0]; tp += 2
        m_start = tp; out_m = bytearray(); cnt_done = 0
        for _ in range(mcnt):
            m0 = tp; _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp); tp += 8
            mn, md = cp[ni][1], cp[di][1]
            spec = targets.get((mn, md))
            if not spec:
                for _ in range(ac): tp += 2; tp += 4 + struct.unpack_from(">I", raw, tp)[0]
                out_m.extend(raw[m0:tp]); continue
            mode, mref_target = spec
            out_m.extend(raw[m0:tp])
            for _ in range(ac):
                ani = struct.unpack_from(">H", raw, tp)[0]; tp += 2
                alen = struct.unpack_from(">I", raw, tp)[0]; tp += 4
                body = bytearray(raw[tp : tp + alen]); tp += alen
                if cp[ani][1] != "Code":
                    out_m.extend(struct.pack(">HI", ani, alen)); out_m.extend(body); continue
                ms, ml, cl = struct.unpack_from(">HHI", body, 0)
                if mode == "replace":
                    nc = bytearray([0x2A, 0xB8]) + struct.pack(">H", mref_target) + bytearray([0xB1])
                    nb = struct.pack(">HHI", max(1, ms), max(2, ml), len(nc)) + nc + struct.pack(">HH", 0, 0)
                else:
                    code = bytearray(body[8 : 8 + cl])
                    assert code[-1] == 0xB1
                    code[-1:] = bytearray([0x2A, 0xB8]) + struct.pack(">H", mref_target) + bytearray([0xB1])
                    rest = bytearray(body[8 + cl :])
                    if mn == "a" and md == "(F)V":
                        assert rest.endswith(b"\xF8\x00\x0E"), f"Unexpected StackMapTable tail for amw$b.a(F)V: {rest[-10:].hex()}"
                        rest[-3] = 0xFB  # chop_frame -> same_frame_extended so locals[0] (this) stays live at tail
                    nb = struct.pack(">HHI", max(ms, 1), ml, len(code)) + code + rest
                out_m.extend(struct.pack(">HI", ani, len(nb))); out_m.extend(nb); cnt_done += 1
        assert cnt_done == 4, f"Expected 4 patched methods in amw$b, got {cnt_done}"
        fb = bytearray(raw[:8]) + struct.pack(">H", ext_next[0]) + raw[10:cp_end] + ext_cp + raw[cp_end:m_start] + out_m + raw[tp:]
        out_p = os.path.join(ROOT, "Client", "patch_classes", "amw$b.class")
        with open(out_p, "wb") as f: f.write(fb)
        print(f"Patched {out_p} ({len(fb)} bytes)")

    patch_amwb()

    with zipfile.ZipFile(jar_path, "r") as zf:
        raw_f = bytearray(zf.read("amw$f.class"))

    def patch_amwf():
        raw = bytearray(raw_f)
        pos = 8
        cp_cnt = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        cp = [None]
        i = 1
        while i < cp_cnt:
            t = raw[pos]; pos += 1
            if t == 1:
                ln = struct.unpack_from(">H", raw, pos)[0]; pos += 2
                cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass"))); pos += ln
            elif t in (3, 4): cp.append((t, raw[pos : pos + 4])); pos += 4
            elif t in (5, 6): cp.append((t, raw[pos : pos + 8])); pos += 8; cp.append(None); i += 1
            elif t in (7, 8, 16, 19, 20): cp.append((t, struct.unpack_from(">H", raw, pos)[0])); pos += 2
            elif t in (9, 10, 11, 12, 17, 18): v1, v2 = struct.unpack_from(">HH", raw, pos); cp.append((t, v1, v2)); pos += 4
            elif t == 15: v1, v2 = struct.unpack_from(">BH", raw, pos); cp.append((t, v1, v2)); pos += 3
            else: raise RuntimeError(f"Unknown CP tag {t}")
            i += 1
        cp_end = pos
        ext_cp = bytearray(); ext_next = [cp_cnt]
        def add_u8(v):
            b = v.encode("utf-8"); ext_cp.append(1); ext_cp.extend(struct.pack(">H", len(b))); ext_cp.extend(b); r = ext_next[0]; ext_next[0] += 1; return r
        def add_cls(u):
            ext_cp.append(7); ext_cp.extend(struct.pack(">H", u)); r = ext_next[0]; ext_next[0] += 1; return r
        def add_nat(nu, du):
            ext_cp.append(12); ext_cp.extend(struct.pack(">HH", nu, du)); r = ext_next[0]; ext_next[0] += 1; return r
        def add_mref(ci, nati):
            ext_cp.append(10); ext_cp.extend(struct.pack(">HH", ci, nati)); r = ext_next[0]; ext_next[0] += 1; return r
        c_helper = add_cls(add_u8("ClanUiHelper"))
        m_dec = add_mref(c_helper, add_nat(add_u8("decorateNoticeTab"), add_u8("(Ljava/lang/Object;)V")))
        m_ref = add_mref(c_helper, add_nat(add_u8("refreshNoticeTab"), add_u8("(Ljava/lang/Object;)V")))
        tp = cp_end + 6
        tp += 2 + 2 * struct.unpack_from(">H", raw, tp)[0]
        fcnt = struct.unpack_from(">H", raw, tp)[0]; tp += 2
        for _ in range(fcnt):
            tp += 6; ac = struct.unpack_from(">H", raw, tp)[0]; tp += 2
            for _ in range(ac): tp += 2; tp += 4 + struct.unpack_from(">I", raw, tp)[0]
        mcnt = struct.unpack_from(">H", raw, tp)[0]; tp += 2
        m_start = tp; out_m = bytearray(); cnt_done = 0
        for _ in range(mcnt):
            m0 = tp; _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp); tp += 8
            mn, md = cp[ni][1], cp[di][1]
            if not ((mn == "a" and md == "()V") or (mn == "a" and md == "(F)V")):
                for _ in range(ac): tp += 2; tp += 4 + struct.unpack_from(">I", raw, tp)[0]
                out_m.extend(raw[m0:tp]); continue
            out_m.extend(raw[m0:tp])
            for _ in range(ac):
                ani = struct.unpack_from(">H", raw, tp)[0]; tp += 2
                alen = struct.unpack_from(">I", raw, tp)[0]; tp += 4
                body = bytearray(raw[tp : tp + alen]); tp += alen
                if cp[ani][1] != "Code":
                    out_m.extend(struct.pack(">HI", ani, alen)); out_m.extend(body); continue
                ms, ml, cl = struct.unpack_from(">HHI", body, 0)
                code = bytearray(body[8 : 8 + cl])
                mref_target = m_dec if md == "()V" else m_ref
                assert code[-1] == 0xB1
                code[-1:] = bytearray([0x2A, 0xB8]) + struct.pack(">H", mref_target) + bytearray([0xB1])
                nb = struct.pack(">HHI", max(ms, 1), ml, len(code)) + code + body[8 + cl :]
                out_m.extend(struct.pack(">HI", ani, len(nb))); out_m.extend(nb); cnt_done += 1
        assert cnt_done == 2
        fb = bytearray(raw[:8]) + struct.pack(">H", ext_next[0]) + raw[10:cp_end] + ext_cp + raw[cp_end:m_start] + out_m + raw[tp:]
        out_p = os.path.join(ROOT, "Client", "patch_classes", "amw$f.class")
        with open(out_p, "wb") as f: f.write(fb)
        print(f"Patched {out_p} ({len(fb)} bytes)")

    patch_amwf()

    patch_method(
        "amw$a$1$1.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 148, "replace",
        lambda u8, cls, nat, mref, ref: (
            1, 4,
            bytearray([0x2A, 0xB4]) + struct.pack(">H", ref(9, "amw$a$1$1", "a", "Lall;"))
            + bytearray([0xB8])
            + struct.pack(">H", mref(cls(u8("ClanUiHelper")), nat(u8("onClickClanChestSlot"), u8("(Lall;)V"))))
            + bytearray([0xB1]),
        ),
    )
    patch_method(
        "amw$d$1$1.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 335, "replace",
        lambda u8, cls, nat, mref, ref: (
            3, 4,
            bytearray([0x2A, 0xB4]) + struct.pack(">H", ref(9, "amw$d$1$1", "a", "Lamn;"))
            + bytearray([0x24, 0x25, 0xB8])
            + struct.pack(">H", mref(cls(u8("ClanUiHelper")), nat(u8("onClickClanMember"), u8("(Lamn;FF)V"))))
            + bytearray([0xB1]),
        ),
    )
    patch_method(
        "amv$1$1.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 80, "replace",
        lambda u8, cls, nat, mref, ref: (
            4, 4,
            bytearray([0x2A, 0xB4]) + struct.pack(">H", ref(9, "amv$1$1", "b", "Lamv$1;"))
            + bytearray([0xB4]) + struct.pack(">H", ref(9, "amv$1", "a", "Lamv;"))
            + bytearray([0x2A, 0xB4]) + struct.pack(">H", ref(9, "amv$1$1", "a", "Lamr;"))
            + bytearray([0x24, 0x25, 0xB8])
            + struct.pack(">H", mref(cls(u8("ClanUiHelper")), nat(u8("onClickClanListRow"), u8("(Lamv;Lamr;FF)V"))))
            + bytearray([0xB1]),
        ),
    )


patch_clan_ui_hooks()


def patch_function_tabs_ui():
    """Patch 3 Tab Chức năng native (BXH, Hòm thư, Phúc lợi): >= 24pt, khóa gửi đồ khóa & chống NPE."""
    def edit_cls(cname, handler):
        with zipfile.ZipFile(jar_path, "r") as zf:
            raw = bytearray(zf.read(cname))
        pos = 8
        cp_cnt = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        cp = [None]
        cp_offsets = [0]
        i = 1
        while i < cp_cnt:
            cp_offsets.append(pos)
            t = raw[pos]
            pos += 1
            if t == 1:
                ln = struct.unpack_from(">H", raw, pos)[0]
                pos += 2
                cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass")))
                pos += ln
            elif t in (3, 4):
                cp.append((t, struct.unpack_from(">i" if t == 3 else ">f", raw, pos)[0]))
                pos += 4
            elif t in (5, 6):
                cp.append((t, raw[pos : pos + 8]))
                pos += 8
                cp.append(None)
                cp_offsets.append(0)
                i += 1
            elif t in (7, 8, 16, 19, 20):
                cp.append((t, struct.unpack_from(">H", raw, pos)[0]))
                pos += 2
            elif t in (9, 10, 11, 12, 17, 18):
                v1, v2 = struct.unpack_from(">HH", raw, pos)
                cp.append((t, v1, v2))
                pos += 4
            elif t == 15:
                v1, v2 = struct.unpack_from(">BH", raw, pos)
                cp.append((t, v1, v2))
                pos += 3
            else:
                raise RuntimeError(f"Unknown CP tag {t} in {cname}")
            i += 1
        cp_end = pos
        cp_block = bytearray(raw[10:cp_end])
        ext_cp = bytearray()
        ext_next = [cp_cnt]

        def set_float(idx, expected, new_val):
            assert cp[idx] and cp[idx][0] == 4 and abs(cp[idx][1] - expected) < 1e-4, f"{cname} CP#{idx}={cp[idx]}"
            rel = cp_offsets[idx] - 10 + 1
            struct.pack_into(">f", cp_block, rel, new_val)

        def add_u8(v):
            b = v.encode("utf-8")
            ext_cp.append(1)
            ext_cp.extend(struct.pack(">H", len(b)))
            ext_cp.extend(b)
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_cls(name):
            u = add_u8(name)
            ext_cp.append(7)
            ext_cp.extend(struct.pack(">H", u))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_nat(name, desc):
            nu, du = add_u8(name), add_u8(desc)
            ext_cp.append(12)
            ext_cp.extend(struct.pack(">HH", nu, du))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def add_mref(cls_idx, name, desc):
            nati = add_nat(name, desc)
            ext_cp.append(10)
            ext_cp.extend(struct.pack(">HH", cls_idx, nati))
            r = ext_next[0]
            ext_next[0] += 1
            return r

        def find_ref(tag, c_name, n_name, d_name=None):
            for idx, e in enumerate(cp):
                if e and e[0] == tag:
                    if tag == 1 and e[1] == c_name:
                        return idx
                    if tag in (9, 10, 11):
                        cn = cp[cp[e[1]][1]][1]
                        nt = cp[e[2]]
                        if cn == c_name and cp[nt[1]][1] == n_name and cp[nt[2]][1] == d_name:
                            return idx
            raise RuntimeError(f"Missing ref {c_name}.{n_name}:{d_name} in {cname}")

        tp = cp_end + 6
        tp += 2 + 2 * struct.unpack_from(">H", raw, tp)[0]
        fcnt = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        for _ in range(fcnt):
            tp += 6
            ac = struct.unpack_from(">H", raw, tp)[0]
            tp += 2
            for _ in range(ac):
                tp += 2
                tp += 4 + struct.unpack_from(">I", raw, tp)[0]
        mcnt = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        m_start = tp
        out_m = bytearray()
        helper_cls = {}

        def helper_mref(mname, mdesc, cls_name="FunctionTabsUiHelper"):
            if cls_name not in helper_cls:
                helper_cls[cls_name] = add_cls(cls_name)
            return add_mref(helper_cls[cls_name], mname, mdesc)

        for _ in range(mcnt):
            m0 = tp
            _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp)
            tp += 8
            mn, md = cp[ni][1], cp[di][1]
            m_hdr = raw[m0:tp]
            m_attrs = bytearray()
            for _ in range(ac):
                ani = struct.unpack_from(">H", raw, tp)[0]
                tp += 2
                alen = struct.unpack_from(">I", raw, tp)[0]
                tp += 4
                body = bytearray(raw[tp : tp + alen])
                tp += alen
                if cp[ani][1] == "Code":
                    ms, ml, cl = struct.unpack_from(">HHI", body, 0)
                    code = bytearray(body[8 : 8 + cl])
                    rest = bytearray(body[8 + cl :])
                    res = handler(mn, md, ms, ml, code, rest, cp, set_float, helper_mref, find_ref, add_cls, add_u8)
                    if res is not None:
                        ns, nl, ncode, nrest = res
                        body = struct.pack(">HHI", ns, nl, len(ncode)) + ncode + nrest
                m_attrs.extend(struct.pack(">HI", ani, len(body)))
                m_attrs.extend(body)
            out_m.extend(m_hdr)
            out_m.extend(m_attrs)

        fb = bytearray(raw[:8]) + struct.pack(">H", ext_next[0]) + cp_block + ext_cp + raw[cp_end:m_start] + out_m + raw[tp:]
        out_p = os.path.join(ROOT, "Client", "patch_classes", cname)
        with open(out_p, "wb") as f:
            f.write(fb)
        print(f"Patched {out_p} ({len(fb)} bytes)")

    def h_atq29(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md == "(Lagh;)V":
            assert len(code) == 158
            nc = bytearray([0x2B, 0xB8]) + struct.pack(">H", hmref("onPickBagItemForMail", "(Lagh;)V")) + bytearray([0xB1])
            return (1, 2, nc, struct.pack(">HH", 0, 0))

    def h_atq27(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md == "(Lagh;)V":
            assert len(code) == 83
            nc = bytearray([0x2B, 0xB8]) + struct.pack(">H", hmref("onPickBagItemForSkinConsign", "(Lagh;)V", "ConsignmentWheelUiHelper")) + bytearray([0xB1])
            return (1, 2, nc, struct.pack(">HH", 0, 0))

    def h_aox11(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "clicked" and md == "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V":
            assert len(code) == 60
            agu_cls = add_cls("agu")
            smt_u8 = next((idx for idx, e in enumerate(cp) if e and e[0] == 1 and e[1] == "StackMapTable"), None)
            if smt_u8 is None:
                smt_u8 = add_u8("StackMapTable")
            nc = (
                bytearray([0x2A, 0xB4]) + struct.pack(">H", find_ref(9, "aox$1$1", "a", "Laow;"))
                + bytearray([0xB8]) + struct.pack(">H", hmref("prepareClickMailRow", "(Laow;)Lagu;"))
                + bytearray([0x59, 0xC6, 0x00, 0x0F, 0x2A, 0xB4]) + struct.pack(">H", find_ref(9, "aox$1$1", "b", "Laox$1;"))
                + bytearray([0xB4]) + struct.pack(">H", find_ref(9, "aox$1", "a", "Laox;"))
                + bytearray([0x5F, 0xB8]) + struct.pack(">H", find_ref(10, "aox", "a", "(Laox;Lagu;)V"))
                + bytearray([0xB1, 0x57, 0xB1])
            )
            smt = bytearray([0x00, 0x01, 64 + 23, 0x07]) + struct.pack(">H", agu_cls)
            nrest = struct.pack(">HH", 0, 1) + struct.pack(">HI", smt_u8, len(smt)) + smt
            return (3, 4, nc, nrest)

    def h_apx1(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "clicked" and md == "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V":
            assert len(code) == 122
            nc = (
                bytearray([0x2A, 0xB4]) + struct.pack(">H", find_ref(9, "apx$1", "a", "Lapx;"))
                + bytearray([0x59, 0xB8]) + struct.pack(">H", find_ref(10, "apx", "a", "(Lapx;)Laio;"))
                + bytearray([0x24, 0x25, 0xB8]) + struct.pack(">H", hmref("onClickRankRow", "(Lapx;Laio;FF)V"))
                + bytearray([0xB1])
            )
            return (4, 4, nc, struct.pack(">HH", 0, 0))

    def h_apx(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "draw" and md == "(Lcom/badlogic/gdx/graphics/g2d/Batch;F)V":
            assert len(code) == 401 and code[361] == 0x2A and code[368] == 0xB8 and code[371] == 0xB4
            code[365:374] = bytearray([0x2A, 0xB8]) + struct.pack(">H", hmref("formatRankClassName", "(Laio;Lapx;)Ljava/lang/String;")) + bytearray([0x00] * 5)
            return (ms, ml, code, rest)

    def h_aox(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "c" and md == "()V":
            assert len(code) == 476
            assert code[365:368] == bytearray([0x56, 0x10, 21]) and code[425:428] == bytearray([0x56, 0x10, 21])
            assert code[475] == 0xB1
            set_float(17, 348.0, 338.0)
            code[367] = 24
            code[427] = 24
            code[-1:] = bytearray([0x19, 0x04, 0xB8]) + struct.pack(">H", hmref("widenMailDeleteButton", "(Lcom/badlogic/gdx/scenes/scene2d/ui/Button;)V")) + bytearray([0xB1])
            return (max(ms, 1), ml, code, rest)
        if mn == "q" and md == "()V":
            assert len(code) == 228
            assert code[107:110] == bytearray([0x56, 0x10, 21]) and code[175:178] == bytearray([0x56, 0x10, 21])
            code[109] = 24
            code[177] = 24
            return (ms, ml, code, rest)
        if mn == "d" and md == "()V":
            assert len(code) == 169 and code[141] == 0xB8 and code[160] == 0xB6 and code[165] == 0xB7 and code[168] == 0xB1
            m_a_agu = code[166:168]
            code[141:144] = bytearray([0x00, 0x00, 0x00])
            code[160:169] = (
                bytearray([0xB8]) + struct.pack(">H", hmref("deleteSelectedMails", "(I[I)Z"))
                + bytearray([0x99, 0x00, 0x08, 0x2A, 0x01, 0xB7]) + m_a_agu + bytearray([0xB1])
            )
            # Update StackMapTable: replace trailing frames 7 & 8 (adz stack) and add frame 9 (return at 171)
            ex_cnt = struct.unpack_from(">H", rest, 0)[0]
            assert ex_cnt == 0
            sub_ac = struct.unpack_from(">H", rest, 2)[0]
            sp = 4
            nrest = bytearray(rest[:4])
            smt_name_idx = None
            for _ in range(sub_ac):
                sni, salen = struct.unpack_from(">HI", rest, sp)
                sdata = rest[sp + 6 : sp + 6 + salen]
                if cp[sni][1] == "StackMapTable":
                    smt_name_idx = sni
                    tail_old = bytes.fromhex("5007002aff000000040700350000070029000207002a01")
                    assert sdata.startswith(b"\x00\x09") and sdata.endswith(tail_old), f"Unexpected aox.d StackMapTable: {sdata.hex()}"
                    sdata = bytearray(b"\x00\x0a") + sdata[2 : -len(tail_old)] + bytes([16, 64, 1, 11])
                nrest.extend(struct.pack(">HI", sni, len(sdata)))
                nrest.extend(sdata)
                sp += 6 + salen
            assert smt_name_idx is not None
            return (ms, ml, code, nrest)
        if mn == "a" and md == "(F)V":
            assert len(code) == 502 and code[445:448] == bytearray([0xB2, 0x00, 0x58])
            code[447] = 0x59  # afz.bz -> afz.ca when refreshing selected Sent mail
            return (ms, ml, code, rest)

    def h_aoy(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "c" and md == "()V":
            assert len(code) == 500
            assert code[399:402] == bytearray([0x49, 0x10, 21]) and code[454:457] == bytearray([0x49, 0x10, 21])
            code[401] = 24
            code[456] = 24
            return (ms, ml, code, rest)

    def h_aow(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "c" and md == "()V":
            assert len(code) == 189 and code[138:141] == bytearray([0x23, 0x10, 22])
            set_float(7, 400.0, 378.0)
            code[140] = 24
            return (ms, ml, code, rest)
        if mn == "d" and md == "()V":
            assert len(code) == 95 and code[47:50] == bytearray([0x23, 0x10, 20])
            set_float(6, 120.0, 142.0)
            code[49] = 24
            return (ms, ml, code, rest)

    def h_reward_btn(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md == "()V":
            assert len(code) == 209 and code[147:150] == bytearray([0x29, 0x10, 23])
            code[149] = 25
            return (ms, ml, code, rest)

    def h_atg(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md == "()V":
            assert len(code) == 180 and code[74:77] == bytearray([0x1A, 0x10, 20]) and code[125:128] == bytearray([0x1B, 0x10, 22])
            code[76] = 24
            code[127] = 24
            return (ms, ml, code, rest)

    def h_ath(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md == "()V":
            assert len(code) == 373 and code[352:355] == bytearray([0x2F, 0x10, 22])
            code[354] = 24
            return (ms, ml, code, rest)

    def h_skin_gem_card(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md in ("(Laix;)V", "()V") and len(code) in (143, 396, 111, 399):
            off = 109 if (md == "(Laix;)V" and len(code) == 143) else (77 if md == "(Laix;)V" else 263)
            assert code[off : off + 4] == bytearray([0x11, 0x01, 0xC6, 0xB8]), f"Unexpected sipush 454 at {off}"
            code[off + 1 : off + 3] = bytearray([0x00, 0xAE])  # sipush 454 -> sipush 174 (Ngọc)
            return (ms, ml, code, rest)

    def h_skin_gem_sell(mn, md, ms, ml, code, rest, cp, set_float, hmref, find_ref, add_cls, add_u8):
        if mn == "a" and md == "()V" and len(code) == 570:
            assert code[191:195] == bytearray([0x11, 0x01, 0xC6, 0xB8]), "Unexpected sipush 454 in ane$f.a"
            code[192:194] = bytearray([0x00, 0xAE])  # sipush 454 -> sipush 174 (Ngọc)
            return (ms, ml, code, rest)

    edit_cls("atq$29.class", h_atq29)
    edit_cls("atq$27.class", h_atq27)
    edit_cls("aox$1$1.class", h_aox11)
    edit_cls("apx$1.class", h_apx1)
    edit_cls("apx.class", h_apx)
    edit_cls("aox.class", h_aox)
    edit_cls("aoy.class", h_aoy)
    edit_cls("aow.class", h_aow)
    edit_cls("ate.class", h_reward_btn)
    edit_cls("ati.class", h_reward_btn)
    edit_cls("atk.class", h_reward_btn)
    edit_cls("atg.class", h_atg)
    edit_cls("ath.class", h_ath)
    edit_cls("and$a.class", h_skin_gem_card)
    edit_cls("ane$d.class", h_skin_gem_card)
    edit_cls("ane$f.class", h_skin_gem_sell)


patch_function_tabs_ui()


def _patch_single_class_method(cname, mname, mdesc, expected_len, handler):
    """Generic CP+Code patcher for single-method hooks preserving StackMapTable."""
    with zipfile.ZipFile(jar_path, "r") as zf:
        raw = bytearray(zf.read(cname))
    pos = 8
    cp_cnt = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    cp = [None]
    i = 1
    while i < cp_cnt:
        t = raw[pos]
        pos += 1
        if t == 1:
            ln = struct.unpack_from(">H", raw, pos)[0]
            pos += 2
            cp.append((t, raw[pos : pos + ln].decode("utf-8", errors="surrogatepass")))
            pos += ln
        elif t in (3, 4):
            cp.append((t, raw[pos : pos + 4]))
            pos += 4
        elif t in (5, 6):
            cp.append((t, raw[pos : pos + 8]))
            pos += 8
            cp.append(None)
            i += 1
        elif t in (7, 8, 16, 19, 20):
            cp.append((t, struct.unpack_from(">H", raw, pos)[0]))
            pos += 2
        elif t in (9, 10, 11, 12, 17, 18):
            cp.append((t, struct.unpack_from(">HH", raw, pos)))
            pos += 4
        elif t == 15:
            cp.append((t, struct.unpack_from(">BH", raw, pos)))
            pos += 3
        else:
            raise RuntimeError(f"Unknown CP tag {t} in {cname}")
        i += 1
    cp_end = pos
    ext_cp = bytearray()
    ext_next = [cp_cnt]

    def add_u8(v):
        b = v.encode("utf-8")
        ext_cp.append(1)
        ext_cp.extend(struct.pack(">H", len(b)))
        ext_cp.extend(b)
        r = ext_next[0]
        ext_next[0] += 1
        return r

    def add_cls(name):
        u = add_u8(name)
        ext_cp.append(7)
        ext_cp.extend(struct.pack(">H", u))
        r = ext_next[0]
        ext_next[0] += 1
        return r

    def add_mref(cls_idx, name, desc):
        nu, du = add_u8(name), add_u8(desc)
        ext_cp.append(12)
        ext_cp.extend(struct.pack(">HH", nu, du))
        nati = ext_next[0]
        ext_next[0] += 1
        ext_cp.append(10)
        ext_cp.extend(struct.pack(">HH", cls_idx, nati))
        r = ext_next[0]
        ext_next[0] += 1
        return r

    tp = cp_end + 6
    tp += 2 + 2 * struct.unpack_from(">H", raw, tp)[0]
    fcnt = struct.unpack_from(">H", raw, tp)[0]
    tp += 2
    for _ in range(fcnt):
        tp += 6
        ac = struct.unpack_from(">H", raw, tp)[0]
        tp += 2
        for _ in range(ac):
            tp += 2
            tp += 4 + struct.unpack_from(">I", raw, tp)[0]
    mcnt = struct.unpack_from(">H", raw, tp)[0]
    tp += 2
    m_start = tp
    out_m = bytearray()
    patched = False
    for _ in range(mcnt):
        m0 = tp
        _, ni, di, ac = struct.unpack_from(">HHHH", raw, tp)
        tp += 8
        if not (cp[ni][1] == mname and cp[di][1] == mdesc):
            for _ in range(ac):
                tp += 2
                tp += 4 + struct.unpack_from(">I", raw, tp)[0]
            out_m.extend(raw[m0:tp])
            continue
        out_m.extend(raw[m0:tp])
        for _ in range(ac):
            ani = struct.unpack_from(">H", raw, tp)[0]
            tp += 2
            alen = struct.unpack_from(">I", raw, tp)[0]
            tp += 4
            body = bytearray(raw[tp : tp + alen])
            tp += alen
            if cp[ani][1] != "Code":
                out_m.extend(struct.pack(">HI", ani, alen))
                out_m.extend(body)
                continue
            ms, ml, cl = struct.unpack_from(">HHI", body, 0)
            assert cl == expected_len, f"Unexpected {cname}.{mname} len={cl}"
            code = bytearray(body[8 : 8 + cl])
            rest = bytearray(body[8 + cl :])
            ns, nl, ncode, nrest = handler(ms, ml, code, rest, add_cls, add_mref)
            new_body = struct.pack(">HHI", ns, nl, len(ncode)) + ncode + nrest
            out_m.extend(struct.pack(">HI", ani, len(new_body)))
            out_m.extend(new_body)
            patched = True
    assert patched, f"Failed to patch {cname}.{mname}"
    final_bytes = bytearray(raw[:8]) + struct.pack(">H", ext_next[0]) + raw[10:cp_end] + ext_cp + raw[cp_end:m_start] + out_m + raw[tp:]
    out_path = os.path.join(ROOT, "Client", "patch_classes", cname)
    with open(out_path, "wb") as f:
        f.write(final_bytes)
    print(f"Patched {out_path} ({len(final_bytes)} bytes)")


def patch_ye_shop_refresh():
    """Hook ye.r(): keep ShopPanel open when receiving Charm Shop refresh."""
    expected_tail = bytes.fromhex("2ab40076b600b2b1")

    def handle(ms, ml, code, rest, add_cls, add_mref):
        assert bytes(code[27:35]) == expected_tail, f"Unexpected ye.r() tail: {code[27:35].hex()}"
        mref = add_mref(add_cls("CharmShopClientHelper"), "refreshOrToggleShop", "(Lalv;)V")
        code[31:34] = bytearray([0xB8]) + struct.pack(">H", mref)
        return (ms, ml, code, rest)

    _patch_single_class_method("ye.class", "r", "()V", 35, handle)


def patch_aqv_shop_buttons():
    """Hook aqv$a$1.clicked(): hide 'Mua nhiều' for Charm Shop [700000..799999]."""
    expected_head = bytes.fromhex("b8000f2ab4000a")

    def handle(ms, ml, code, rest, add_cls, add_mref):
        assert bytes(code[:7]) == expected_head, f"Unexpected aqv$a$1.clicked head: {code[:7].hex()}"
        mref = add_mref(add_cls("CharmShopClientHelper"), "showShopItemPopup", "(Laqv$a;)V")
        nc = bytearray([0x2A, 0xB4, 0x00, 0x0A, 0xB8]) + struct.pack(">H", mref) + bytearray([0xB1])
        return (1, 4, nc, struct.pack(">HH", 0, 0))

    _patch_single_class_method("aqv$a$1.class", "clicked", "(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V", 60, handle)


patch_ye_shop_refresh()
patch_aqv_shop_buttons()

