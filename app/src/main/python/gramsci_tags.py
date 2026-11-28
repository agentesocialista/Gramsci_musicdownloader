"""Write standard MP4/M4A metadata atoms without ffmpeg or third-party modules.

Android's media scanner and players such as Musicolet read the `ilst` metadata
inside `moov/udta/meta`. yt-dlp writes only an `encoder` atom, so the downloaded
files end up as "unknown artist" in other apps. This module replaces that with
title, artist, album, album artist, track number, year, genre and cover.
"""

import os
import struct


def _atom(kind, payload):
    size = 8 + len(payload)
    if size <= 0xFFFFFFFF:
        return struct.pack(">I", size) + kind + payload
    return struct.pack(">I", 1) + kind + struct.pack(">Q", 16 + len(payload)) + payload


def _children(data, start, end):
    """Yield (type, offset, total_size) for each atom in [start, end)."""
    pos = start
    while pos + 8 <= end:
        size = struct.unpack(">I", data[pos:pos + 4])[0]
        kind = bytes(data[pos + 4:pos + 8])
        if size == 1:
            if pos + 16 > end:
                return
            size = struct.unpack(">Q", data[pos + 8:pos + 16])[0]
        elif size == 0:
            size = end - pos
        if size < 8 or pos + size > end:
            return
        yield kind, pos, size
        pos += size


def _find(data, start, end, kind):
    for found, pos, size in _children(data, start, end):
        if found == kind:
            return pos, size
    return None


def _item(name, data_type, payload):
    """One MP4 metadata item: a four-character name containing a data atom."""
    value = _atom(b"data", struct.pack(">I", data_type) + b"\0\0\0\0" + payload)
    return _atom(name, value)


def _text(name, value):
    if value is None or not str(value).strip():
        return None
    return _item(name, 1, str(value).strip().encode("utf-8"))


def _pair(name, number, total):
    if not number or number < 1:
        return None
    payload = b"\0\0" + struct.pack(
        ">HH", min(int(number), 0xFFFF), min(int(total or 0), 0xFFFF)
    ) + b"\0\0"
    return _item(name, 0, payload)


def _cover(path):
    if not path or not os.path.isfile(path):
        return None
    with open(path, "rb") as handle:
        image = handle.read()
    if not image:
        return None
    return _item(b"covr", 13, image)


def _build_ilst(data, start, end, values):
    ours = {
        b"\xa9nam", b"\xa9ART", b"\xa9alb", b"aART",
        b"trkn", b"\xa9day", b"\xa9gen", b"covr",
    }
    generated = [item for item in values if item is not None]
    # Keep atoms written by other tools (for example the encoder tag).
    kept = [
        bytes(data[pos:pos + size])
        for kind, pos, size in _children(data, start, end)
        if kind not in ours
    ]
    return _atom(b"ilst", b"".join(kept + generated))


def _build_meta(data, found, values):
    # `meta` is a full atom: 8 bytes of header plus 4 bytes of version/flags.
    old_ilst = _find(data, found[0] + 12, found[0] + found[1], b"ilst") if found else None
    ilst = _build_ilst(
        data, old_ilst[0] + 8, old_ilst[0] + old_ilst[1], values
    ) if old_ilst else _build_ilst(data, 0, 0, values)
    if not found:
        return _atom(b"meta", b"\0\0\0\0" + ilst)
    children = []
    for kind, pos, size in _children(data, found[0] + 12, found[0] + found[1]):
        children.append(ilst if kind == b"ilst" else bytes(data[pos:pos + size]))
    if not any(kind == b"ilst" for kind, _, _ in _children(data, found[0] + 12, found[0] + found[1])):
        children.append(ilst)
    return _atom(b"meta", b"\0\0\0\0" + b"".join(children))


def _build_udta(data, found, values):
    if not found:
        return _atom(b"udta", _build_meta(data, None, values))
    children = []
    meta_seen = False
    for kind, pos, size in _children(data, found[0] + 8, found[0] + found[1]):
        if kind == b"meta":
            children.append(_build_meta(data, (pos, size), values))
            meta_seen = True
        else:
            children.append(bytes(data[pos:pos + size]))
    if not meta_seen:
        children.append(_build_meta(data, None, values))
    return _atom(b"udta", b"".join(children))


def write_m4a_tags(
    path,
    title="",
    artist="",
    album="",
    album_artist="",
    track=0,
    total=0,
    year="",
    genre="",
    cover=None,
):
    """Patch an existing .m4a in place. Returns True when tags were written."""
    if not path or not os.path.isfile(path):
        return False
    with open(path, "rb") as handle:
        data = bytearray(handle.read())

    moov = _find(data, 0, len(data), b"moov")
    if not moov:
        return False
    moov_start, moov_size = moov
    moov_end = moov_start + moov_size
    udta = _find(data, moov_start + 8, moov_end, b"udta")

    values = [
        _text(b"\xa9nam", title),
        _text(b"\xa9ART", artist),
        _text(b"\xa9alb", album),
        _text(b"aART", album_artist or artist),
        _pair(b"trkn", track, total),
        _text(b"\xa9day", year),
        _text(b"\xa9gen", genre),
        _cover(cover),
    ]

    payload = bytearray()
    udta_seen = False
    for kind, pos, size in _children(data, moov_start + 8, moov_end):
        if kind == b"udta":
            payload += _build_udta(data, (pos, size), values)
            udta_seen = True
        else:
            payload += bytes(data[pos:pos + size])
    if not udta_seen:
        payload += _build_udta(data, None, values)

    output = bytes(data[:moov_start]) + _atom(b"moov", bytes(payload)) + bytes(data[moov_end:])
    temporary = path + ".tags.tmp"
    with open(temporary, "wb") as handle:
        handle.write(output)
    os.replace(temporary, path)
    return True
