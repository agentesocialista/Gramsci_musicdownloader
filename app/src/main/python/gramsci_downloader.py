"""Bridge between the Android app and yt-dlp.

All functions return JSON strings so they can be called with PyObject.callAttr.
Files are always written inside a directory supplied by Kotlin (app-private cache).
"""

import json
import os

from yt_dlp import YoutubeDL

_META_KEYS = (
    "id",
    "title",
    "duration",
    "thumbnail",
    "webpage_url",
    "url",
    "uploader",
    "channel",
    "album",
    "track",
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
