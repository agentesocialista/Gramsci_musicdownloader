"""Bridge between the Android app and yt-dlp.

All functions return JSON strings so they can be called with PyObject.callAttr.
Files are always written inside a directory supplied by Kotlin (app-private cache).
"""

import json
import os

from yt_dlp import YoutubeDL

from gramsci_tags import write_m4a_tags

_META_KEYS = (
    "id",
    "title",
    "duration",
    "thumbnail",
    "webpage_url",
    "url",
    "uploader",
    "channel",
    "artist",
    "artists",
    "album",
    "track",
    "track_number",
    "playlist_index",
    "playlist_count",
    "release_year",
    "upload_date",
    "genre",
)


def _meta(info):
    if not isinstance(info, dict):
        return {}
    return {key: info.get(key) for key in _META_KEYS}


def probe(url):
    """Inspect a URL. Returns either a video description or a flat playlist."""
    options = {
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        "extract_flat": "in_playlist",
        "playlistend": 500,
        "ignoreerrors": True,
    }
    try:
        with YoutubeDL(options) as ydl:
            info = ydl.extract_info(url, download=False)
    except Exception as exc:  # surfaced to the UI as a readable message
        return json.dumps({"type": "error", "message": str(exc)})

    if not info:
        return json.dumps({"type": "error", "message": "Nessun contenuto trovato"})

    entries = info.get("entries")
    if entries is not None and info.get("_type") == "playlist":
        items = []
        for entry in entries:
            if not entry:
                continue
            item = _meta(entry)
            item["url"] = item.get("url") or "https://www.youtube.com/watch?v=" + str(item.get("id"))
            items.append(item)
        return json.dumps(
            {
                "type": "playlist",
                "title": info.get("title") or "Playlist",
                "items": items,
            }
        )

    item = _meta(info)
    item["type"] = "video"
    item["url"] = item.get("webpage_url") or url
    return json.dumps(item)


def download(url, directory, video_id, progress_file):
    """Download a single audio track. Progress is written to progress_file."""
    template = os.path.join(directory, "%(id)s.%(ext)s")

    def progress_hook(data):
        try:
            payload = {
                "status": data.get("status"),
                "downloaded_bytes": data.get("downloaded_bytes") or 0,
                "total_bytes": data.get("total_bytes") or data.get("total_bytes_estimate") or 0,
                "filename": data.get("filename"),
            }
            with open(progress_file, "w") as handle:
                json.dump(payload, handle)
        except Exception:
            pass

    options = {
        "format": "bestaudio[ext=m4a]/bestaudio/best",
        "outtmpl": template,
        "quiet": True,
        "no_warnings": True,
        "noplaylist": True,
        "ignoreerrors": False,
        "writeinfojson": True,
        "progress_hooks": [progress_hook],
    }
    try:
        with YoutubeDL(options) as ydl:
            info = ydl.extract_info(url, download=True)
    except Exception as exc:
        return json.dumps({"ok": False, "message": str(exc)})

    if not info:
        return json.dumps({"ok": False, "message": "Download non riuscito"})

    return json.dumps({"ok": True, **_meta(info)})


def tag_file(path, metadata, cover_path=None):
    """Write playable metadata into an audio file already on disk.

    The sidecar keeps the full yt-dlp information, but other players read the
    tags inside the audio file, so both are written.
    """
    try:
        info = json.loads(metadata) if isinstance(metadata, str) else metadata
    except Exception as exc:
        return json.dumps({"ok": False, "message": str(exc)})

    def clean(value):
        """yt-dlp and Android both use the word 'null' for missing values."""
        if value is None:
            return ""
        text = str(value).strip()
        return "" if text.lower() in ("null", "none", "unknown", "<unknown>") else text

    artists = info.get("artists") or []
    artist = (
        clean(info.get("artist"))
        or clean(artists[0] if isinstance(artists, list) and artists else "")
        or clean(info.get("uploader"))
        or clean(info.get("channel"))
    )
    upload_date = clean(info.get("upload_date"))
    ok = write_m4a_tags(
        path,
        title=clean(info.get("title")) or clean(info.get("track")),
        artist=artist,
        album=clean(info.get("album")),
        album_artist=artist,
        track=info.get("track_number") or info.get("playlist_index") or 0,
        total=info.get("playlist_count") or 0,
        year=clean(info.get("release_year")) or upload_date[:4],
        genre=clean(info.get("genre")),
        cover=cover_path,
    )
    return json.dumps(
        {"ok": ok, "message": None if ok else "Formato audio non compatibile"}
    )
