#!/usr/bin/env python3
"""
Writes protocol/src/main/kotlin/dev/oms/remote/protocol/HostGlyphTable.kt from an oh-my-soup checkout.

oms draws Nerd Fonts icons (private-use code points) in titles, notices and command output when its
`nerd` symbol preset is on, and phones have no such font. The table maps:

- every glyph of the `nerd` preset to the glyph its `unicode` preset draws for the same symbol key
  (packages/tui/src/theme/data/symbols.json, compaction-symbols.ts);
- Nerd Fonts catalog glyphs (packages/coding-agent/src/utils/nerd-font-glyphs.txt), which session
  title cards use (`nf-md-bug`, ...), to an emoji of the same picture, chosen by the words of
  the glyph's name (KEYWORDS below).

Usage: python3 tools/gen-host-glyphs.py /path/to/oh-my-soup
"""
import json
import pathlib
import re
import sys

KEYWORDS = {
    # Security and systems
    "shield": "🛡️", "lock": "🔒", "lock_open": "🔓", "key": "🔑", "incognito": "🕵️", "bug": "🐛",
    "virus": "🦠", "skull": "💀", "bomb": "💣", "fire": "🔥", "alert": "⚠️", "alarm": "⏰",
    "bell": "🔔", "bell_off": "🔕", "radar": "📡", "satellite": "🛰️", "antenna": "📡", "router": "📡",
    "access_point": "📡", "wifi": "📶", "ethernet": "🔌", "lan": "🔌", "network": "🌐", "web": "🌐",
    "earth": "🌍", "globe": "🌐", "cloud": "☁️", "server": "🖥️", "database": "🗄️", "harddisk": "💽",
    "memory": "🧠", "console": "💻", "terminal": "💻", "laptop": "💻", "monitor": "🖥️", "desktop": "🖥️",
    "cellphone": "📱", "tablet": "📱", "phone": "📞", "keyboard": "⌨️", "mouse": "🖱️",
    "printer": "🖨️", "cursor_pointer": "👆", "camera": "📷", "video": "🎬", "movie": "🎬", "film": "🎞️", "image": "🖼️",
    "api": "🔌", "power_plug": "🔌", "battery": "🔋", "lightbulb": "💡", "robot": "🤖", "brain": "🧠",
    # Files and documents
    "file_tree": "🌲", "file": "📄", "folder": "📁", "archive": "🗜️", "zip_box": "🗜️",
    "package": "📦", "cube": "📦", "book": "📖", "notebook": "📓", "note": "📝", "text": "📝",
    "clipboard": "📋", "table": "📋", "script": "📜", "newspaper": "📰", "rss": "📰",
    "chart": "📊", "poll": "📊", "graph": "📈", "calendar": "📅", "clock": "🕐", "timer": "⏱️",
    "speedometer": "⏱️", "gauge": "⏱️", "history": "🕘", "hourglass": "⏳",
    # Places and things
    "map": "🗺️", "map_marker": "📍", "compass": "🧭", "home": "🏠", "office_building": "🏢",
    "domain": "🏢", "bank": "🏦", "hospital": "🏥", "school": "🏫", "store": "🏪", "cart": "🛒",
    "shopping": "🛍️", "cash": "💵", "currency_usd": "💲", "credit_card": "💳", "wallet": "👛",
    "gift": "🎁", "trophy": "🏆", "medal": "🏅", "crown": "👑", "star": "⭐", "heart": "❤️",
    "ticket": "🎫", "parking": "🅿️", "lifebuoy": "🛟", "scale_balance": "⚖️", "gavel": "⚖️",
    "sword": "⚔️", "palette": "🎨", "brush": "🖌️", "pencil": "✏️", "pen": "🖊️", "eraser": "🧽",
    "magnify": "🔍", "search": "🔍", "cog": "⚙️", "gear": "⚙️", "wrench": "🔧", "hammer": "🔨",
    "tools": "🛠️", "screwdriver": "🪛", "toolbox": "🧰", "puzzle": "🧩", "link": "🔗",
    "paperclip": "📎", "attachment": "📎", "pin": "📌", "pushpin": "📌", "bookmark": "🔖",
    "tag": "🏷️", "label": "🏷️", "flag": "🚩", "eye": "👁️", "eye_off": "🙈", "ghost": "👻",
    "alien": "👽", "account_group": "👥", "account": "👤", "human": "🧍", "baby": "👶",
    "emoticon": "🙂", "thumb_up": "👍", "thumb_down": "👎", "hand": "✋",
    # Messages
    "email": "📧", "mail": "📧", "message": "💬", "chat": "💬", "comment": "💬", "forum": "💬",
    "send": "📤", "inbox": "📥", "download": "📥", "upload": "📤", "headset": "🎧",
    "headphones": "🎧", "microphone": "🎤", "volume_high": "🔊", "speaker": "🔊", "music": "🎵",
    "translate": "🌐",
    # Travel
    "rocket": "🚀", "airplane": "✈️", "car": "🚗", "bus": "🚌", "train": "🚆", "truck": "🚚",
    "bike": "🚲", "bicycle": "🚲", "ship": "🚢", "ferry": "⛴️", "anchor": "⚓",
    # Science and nature
    "test_tube": "🧪", "flask": "⚗️", "beaker": "🧪", "microscope": "🔬", "atom": "⚛️", "dna": "🧬",
    "pill": "💊", "needle": "💉", "stethoscope": "🩺", "lightning_bolt": "⚡", "flash": "⚡",
    "weather_sunny": "☀️", "white_balance_sunny": "☀️", "moon": "🌙", "snowflake": "❄️",
    "water": "💧", "leaf": "🍃", "tree": "🌳", "flower": "🌸", "sprout": "🌱", "cat": "🐱",
    "dog": "🐶", "fish": "🐟", "penguin": "🐧", "duck": "🦆", "bird": "🐦", "snake": "🐍",
    "spider": "🕷️", "bee": "🐝", "coffee": "☕", "food": "🍔", "pizza": "🍕",
    "gamepad": "🎮", "controller": "🎮", "dice": "🎲",
    # Code and logos
    "call_split": "🔀", "call_merge": "🔀", "source_branch": "🌿", "source_merge": "🔀",
    "source_pull": "🔀", "git": "🌿", "github": "🐙", "gitlab": "🦊", "docker": "🐳",
    "kubernetes": "☸️", "linux": "🐧", "apple": "🍎", "android": "🤖", "windows": "🪟",
    "window": "🪟", "python": "🐍", "rust": "🦀", "java": "☕", "ruby": "💎", "php": "🐘",
    # Status
    "check": "✅", "check_circle": "✅", "close": "❌", "cancel": "🚫", "block_helper": "🚫",
    "help": "❓", "information": "ℹ️", "refresh": "🔄", "sync": "🔄", "autorenew": "🔄",
    "update": "🔄", "restore": "♻️", "recycle": "♻️", "delete": "🗑️", "trash_can": "🗑️",
}

KEY_ORDER = ["status.", "icon.", "cmd.", "tool.", "md.", "chip.", "tab.", "lang.", "mention.", "sep.pipe", "sep.slash"]

PUA = re.compile("[\ue000-\uf8ff\U000f0000-\U0010ffff]")


def kotlin_string(text):
    return '"' + text.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'


def preset_table(root):
    theme = root / "packages/tui/src/theme"
    data = json.loads((theme / "data/symbols.json").read_text(encoding="utf-8"))
    nerd = data["presets"]["nerd"]
    unicode = dict(data["presets"]["unicode"])
    compaction = (theme / "compaction-symbols.ts").read_text(encoding="utf-8")
    for key, glyph in re.findall(r'"([\w.]+)":\s*"([^"]+)"', compaction):
        unicode[key] = glyph
    table = {}
    # Several keys share a glyph: icons and statuses name it best, separators and vim modes worst.
    def rank(item):
        key = item[0]
        group = next((i for i, prefix in enumerate(KEY_ORDER) if key.startswith(prefix)), len(KEY_ORDER))
        return group, ".vim" in key
    for key, value in sorted(nerd.items(), key=rank):
        plain = unicode.get(key)
        glyphs = PUA.findall(value)
        if len(glyphs) != 1 or plain is None:
            continue
        # `thinking.low` is "<glyph> low" in both presets: map the glyph alone.
        if PUA.sub("", value).strip():
            plain = plain.split()[0]
        plain = plain.strip()
        code = ord(glyphs[0])
        if plain and not PUA.search(plain) and code not in table:
            table[code] = (plain, key)
    return table


def catalog_table(root, skip):
    catalog = root / "packages/coding-agent/src/utils/nerd-font-glyphs.txt"
    by_emoji = {}
    seen = set()
    for line in catalog.read_text(encoding="utf-8").splitlines():
        if line.startswith("#") or " " not in line:
            continue
        name, code = line.rsplit(" ", 1)
        code = int(code, 16)
        if code in skip or code in seen:
            continue
        words = name.split("-", 1)[1].split("_")
        emoji = None
        for start in range(len(words)):
            for end in range(len(words), start, -1):
                emoji = KEYWORDS.get("_".join(words[start:end]))
                if emoji:
                    break
            if emoji:
                break
        if emoji:
            seen.add(code)
            by_emoji.setdefault(emoji, []).append(code)
    return by_emoji


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    root = pathlib.Path(sys.argv[1])
    preset = preset_table(root)
    catalog = catalog_table(root, preset.keys())
    out = pathlib.Path(__file__).resolve().parent.parent / "protocol/src/main/kotlin/dev/oms/remote/protocol/HostGlyphTable.kt"
    lines = [
        "// Generated by tools/gen-host-glyphs.py from oh-my-soup's symbol presets and Nerd Fonts catalog. Do not edit.",
        "package dev.oms.remote.protocol",
        "",
        "/** Nerd Fonts code points oms draws, and what a phone shows instead (see [dev.oms.remote.protocol.api.HostText.glyphs]). */",
        "internal object HostGlyphTable {",
        "    /** Hex code point, then the glyph oms's `unicode` preset draws for the same symbol key. */",
        "    val PRESET: Array<String> = arrayOf(",
    ]
    for code in sorted(preset):
        plain, key = preset[code]
        lines.append(f"        \"{code:x}\", {kotlin_string(plain)}, // {key}")
    lines += [
        "    )",
        "",
        "    /** An emoji, then the space-separated hex code points of the catalog glyphs that picture the same thing. */",
        "    val CATALOG: Array<String> = arrayOf(",
    ]
    for emoji in sorted(catalog, key=lambda e: -len(catalog[e])):
        codes = " ".join(f"{c:x}" for c in sorted(catalog[emoji]))
        lines.append(f"        {kotlin_string(emoji)}, \"{codes}\",")
    lines += ["    )", "}", ""]
    out.write_text("\n".join(lines), encoding="utf-8")
    print(f"{out}: {len(preset)} preset glyphs, {sum(map(len, catalog.values()))} catalog glyphs")


if __name__ == "__main__":
    main()
