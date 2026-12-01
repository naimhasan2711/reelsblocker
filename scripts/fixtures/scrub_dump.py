#!/usr/bin/env python3
"""Scrub a `uiautomator dump` XML so it can be committed as a detection test fixture.

Privacy rules (THREAT_MODEL I1/I2, docs/DETECTION_RULES.md):
- Every `text` and `content-desc` is replaced, except:
  * generic UI labels in KEEP_LABELS (tab names, toolbar buttons) — not personal;
  * the Shorts time-bar description, whose digits are kept (no personal data, used for fingerprints);
  * browser URL bars: kept only when they are YouTube URLs, with every video ID replaced by a
    deterministic fake ID so the URL shape is preserved.
- Non-empty values become "[text]" / "[desc]" so the presence of a label is still testable.

Usage: scrub_dump.py <raw.xml> <out.xml>
"""
import hashlib
import re
import sys
import xml.etree.ElementTree as ET

KEEP_LABELS = {
    "Home", "Shorts", "Create", "You", "Subscriptions", "Search", "More actions", "New tab",
    "Navigate up", "Back", "Share", "Like", "Dislike", "Comments", "Remix",
}
URL_BAR_SUFFIXES = (":id/url_bar", ":id/mozac_browser_toolbar_url_view", ":id/location_bar_edit_text")
TIME_BAR_SUFFIX = ":id/reel_time_bar"
YOUTUBE_URL = re.compile(r"^(https?://)?([a-z0-9-]+\.)*(youtube\.com|youtu\.be)(/.*)?$", re.IGNORECASE)
VIDEO_ID = re.compile(r"(?<=/shorts/)[A-Za-z0-9_-]{6,}|(?<=[?&]v=)[A-Za-z0-9_-]{6,}|(?<=youtu\.be/)[A-Za-z0-9_-]{6,}")


def fake_id(real: str) -> str:
    digest = hashlib.sha256(("reels-fixture:" + real).encode()).hexdigest()
    alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    return "fx" + "".join(alphabet[int(digest[i:i + 2], 16) % len(alphabet)] for i in range(0, 18, 2))


def scrub_url(value: str) -> str:
    if not YOUTUBE_URL.match(value.strip()):
        return "[text]" if value else ""
    return VIDEO_ID.sub(lambda m: fake_id(m.group(0)), value)


def scrub_time_bar(value: str) -> str:
    # Keep only the structure "<n> minutes <n> seconds of <n> minutes <n> seconds" (English UI).
    return value if re.fullmatch(r"[0-9a-zA-Z ]{0,80}", value) else "[desc]"


def scrub_node(node: ET.Element, in_time_bar: bool) -> None:
    rid = node.get("resource-id", "")
    in_time_bar = in_time_bar or rid.endswith(TIME_BAR_SUFFIX)
    text = node.get("text", "")
    desc = node.get("content-desc", "")
    if rid.endswith(URL_BAR_SUFFIXES):
        node.set("text", scrub_url(text))
    else:
        node.set("text", text if text in KEEP_LABELS else ("[text]" if text else ""))
    if in_time_bar:
        # The description sits on an unnamed SeekBar inside the reel_time_bar subtree.
        node.set("content-desc", scrub_time_bar(desc))
    else:
        node.set("content-desc", desc if desc in KEEP_LABELS else ("[desc]" if desc else ""))
    if node.get("hint") is not None:
        node.set("hint", "")
    for child in node:
        scrub_node(child, in_time_bar)


def main(src: str, dst: str) -> None:
    tree = ET.parse(src)
    for top in tree.getroot():
        scrub_node(top, in_time_bar=False)
    tree.write(dst, encoding="UTF-8", xml_declaration=True)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
