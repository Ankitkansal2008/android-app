#!/usr/bin/env python3
"""StudySetu Instagram Reel generator.

Reads a JSON spec (e.g. ``reels/studysetu_intro.json``) with slides
``[{image, headline, voice, ...}]`` and optional Google Flow video clips,
and renders a consistent 1080x1920, 30fps MP4 with:

- Clean StudySetu teal & off-white paper visual system (see REELS_SPEC.md)
- "StudySetu" brand chip, optional category tag, bold uppercase headline,
  subtle progress bar, footer label, and bold teal slide counter
- Smooth sub-pixel eased Ken Burns zoom motion per slide
- 0.3s fade crossfades (video + equal-power audio) between all segments
- Extra video clips (Google Flow) trimmed, framed, overlaid, and cut in
- Hindi voiceover per slide via TTS (edge-tts -> gTTS -> espeak-ng fallback)
  or pre-recorded audio files
- Optional background music bed
- Two-pass EBU R128 loudness normalization (-14.0 LUFS / -1.0 dBTP)

Usage:
    python3 reels/make_reel.py reels/studysetu_intro.json
    python3 reels/make_reel.py reels/my_reel.json -o reels/out/my_reel.mp4
    python3 reels/make_reel.py reels/my_reel.json --dry-run
"""

from __future__ import annotations

import argparse
import asyncio
import hashlib
import json
import math
import os
import re
import shutil
import subprocess
import sys
import tempfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Optional

from PIL import Image, ImageColor, ImageDraw, ImageFilter, ImageFont

# ---------------------------------------------------------------------------
# Default StudySetu Reel Specification (matches REELS_SPEC.md & Color.kt)
# ---------------------------------------------------------------------------

DEFAULT_STYLE: dict[str, Any] = {
    "brand_chip": "StudySetu",
    "footer_text": "StudySetu · free app",
    "bg_color": "#F4F8F7",
    "teal_primary": "#1E6B6B",
    "teal_chip_bg": "#D6ECEB",
    "teal_chip_text": "#0E6E6B",
    "tag_chip_bg": "#EBF0EE",
    "tag_chip_text": "#3A4D4B",
    "headline_color": "#142120",
    "muted_color": "#536361",
    "card_surface": "#FFFFFF",
    "card_border": "#DCE5E3",
    "crossfade_sec": 0.3,
    "fps": 30,
    "width": 1080,
    "height": 1920,
    "progress_bar": True,
    "counter_mode": "slides",  # "slides" | "all"
    "safe_x": 72,
    "top_y": 120,
    "bottom_margin": 160,
}

DEFAULT_AUDIO: dict[str, Any] = {
    "tts": "auto",  # "auto" | "edge" | "gtts" | "espeak" | "none"
    "voice": "hi-IN-MadhurNeural",
    "rate": "+16%",
    "pitch": "+0Hz",
    "target_lufs": -14.0,
    "true_peak_db": -1.0,
    "lra": 7.0,
    "bg_music": None,
    "bg_music_volume": 0.12,
    "sample_rate": 48000,
}

DEFAULT_TIMING: dict[str, Any] = {
    "min_slide_sec": 2.6,
    "max_slide_sec": 6.5,
    "default_clip_sec": 3.0,
    "first_lead_in_sec": 0.08,
    "voice_lead_in_sec": 0.22,
    "voice_tail_pad_sec": 0.28,
    "trim_silence": True,
}

REPO_ROOT = Path(__file__).resolve().parent.parent


# ---------------------------------------------------------------------------
# Data structures
# ---------------------------------------------------------------------------

@dataclass
class SegmentSpec:
    kind: str  # "slide" | "clip"
    index_label: str  # e.g. "Slide 1" or "Clip 1"
    counter_num: Optional[int] = None
    counter_total: Optional[int] = None
    progress_frac: float = 0.0
    # Content
    image_path: Optional[Path] = None
    video_path: Optional[Path] = None
    layout: str = "standard"  # "standard" | "cta"
    headline: str = ""
    subline: str = ""
    tag: str = ""
    cta_text: str = ""
    cta_url: str = ""
    # Motion & framing
    fit: str = "card"  # slide: card|contain|cover; clip: cover|contain_blur
    zoom: str = "auto"  # in|out|none|auto
    zoom_amount: float = 0.07
    # Clip controls
    trim_start: float = 0.0
    trim_end: Optional[float] = None
    speed: float = 1.0
    audio_mode: str = "mute"  # mute|keep|mix
    clip_volume: Optional[float] = None
    overlay: bool = True
    show_counter: Optional[bool] = None
    # Audio / timing
    voice_text: str = ""
    voice_file: Optional[Path] = None
    explicit_duration: Optional[float] = None
    # Computed during build
    voice_wav: Optional[Path] = None
    voice_duration: float = 0.0
    duration: float = 3.0
    num_frames: int = 90
    raw: dict[str, Any] = field(default_factory=dict)


# ---------------------------------------------------------------------------
# Utility helpers
# ---------------------------------------------------------------------------

def run_cmd(cmd: list[str], check: bool = True, capture: bool = True) -> subprocess.CompletedProcess[str]:
    result = subprocess.run(
        cmd,
        check=False,
        text=True,
        stdout=subprocess.PIPE if capture else None,
        stderr=subprocess.PIPE if capture else None,
    )
    if check and result.returncode != 0:
        err = (result.stderr or result.stdout or "").strip()
        raise RuntimeError(f"Command failed ({result.returncode}): {' '.join(cmd[:6])} ...\n{err[-1500:]}")
    return result


def ensure_tool(name: str) -> str:
    path = shutil.which(name)
    if not path:
        raise RuntimeError(f"Required tool '{name}' not found on PATH. Install it (e.g. sudo apt-get install ffmpeg).")
    return path


def resolve_path(raw: Optional[str], base_dir: Path) -> Optional[Path]:
    if not raw:
        return None
    p = Path(raw).expanduser()
    if p.is_absolute():
        return p
    for root in (base_dir, REPO_ROOT, Path.cwd()):
        candidate = (root / p).resolve()
        if candidate.exists():
            return candidate
    return (base_dir / p).resolve()


def has_devanagari(text: str) -> bool:
    return any(
        ("\u0900" <= ch <= "\u097F")
        or ("\uA8E0" <= ch <= "\uA8FF")
        or ("\u1CD0" <= ch <= "\u1CFF")
        for ch in text
    )


def uppercase_headline(text: str) -> str:
    """Uppercase Latin characters while keeping Devanagari intact."""
    return "".join(ch.upper() if ord(ch) < 0x0900 else ch for ch in text)


def hex_rgba(hex_color: str, alpha: int = 255) -> tuple[int, int, int, int]:
    r, g, b = ImageColor.getrgb(hex_color)
    return (r, g, b, alpha)


def ease_in_out_sine(t: float) -> float:
    t = max(0.0, min(1.0, t))
    return 0.5 - 0.5 * math.cos(math.pi * t)


def ffprobe_json(path: Path) -> dict[str, Any]:
    proc = run_cmd([
        "ffprobe",
        "-v", "error",
        "-print_format", "json",
        "-show_format",
        "-show_streams",
        str(path),
    ])
    return json.loads(proc.stdout)


def probe_duration(path: Path) -> float:
    info = ffprobe_json(path)
    dur_str = info.get("format", {}).get("duration")
    if dur_str:
        try:
            return float(dur_str)
        except ValueError:
            pass
    for stream in info.get("streams", []):
        if stream.get("duration"):
            try:
                return float(stream["duration"])
            except ValueError:
                pass
    return 0.0


def probe_has_audio(path: Path) -> bool:
    info = ffprobe_json(path)
    return any(s.get("codec_type") == "audio" for s in info.get("streams", []))


# ---------------------------------------------------------------------------
# Font manager
# ---------------------------------------------------------------------------

class FontLibrary:
    """Loads crisp display/body Latin fonts plus Devanagari fonts."""

    CANDIDATES = {
        "display_extrabold": [
            "/usr/share/fonts/opentype/inter/InterDisplay-ExtraBold.otf",
            "/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf",
            "/usr/share/fonts/opentype/inter/InterDisplay-Bold.otf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        ],
        "display_bold": [
            "/usr/share/fonts/opentype/inter/InterDisplay-Bold.otf",
            "/usr/share/fonts/opentype/inter/Inter-Bold.otf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        ],
        "semibold": [
            "/usr/share/fonts/opentype/inter/Inter-SemiBold.otf",
            "/usr/share/fonts/opentype/inter/InterDisplay-SemiBold.otf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        ],
        "medium": [
            "/usr/share/fonts/opentype/inter/Inter-Medium.otf",
            "/usr/share/fonts/opentype/inter/Inter-Regular.otf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        ],
        "deva_bold": [
            "/usr/share/fonts/truetype/noto/NotoSansDevanagari-Bold.ttf",
            "/usr/share/fonts/truetype/noto/NotoSerifDevanagari-Bold.ttf",
            "/usr/share/fonts/truetype/freefont/FreeSansBold.ttf",
        ],
        "deva_regular": [
            "/usr/share/fonts/truetype/noto/NotoSansDevanagari-Regular.ttf",
            "/usr/share/fonts/truetype/noto/NotoSerifDevanagari-Regular.ttf",
            "/usr/share/fonts/truetype/freefont/FreeSans.ttf",
        ],
    }

    def __init__(self) -> None:
        self._paths: dict[str, str] = {}
        self._cache: dict[tuple[str, int], ImageFont.FreeTypeFont] = {}
        for role, paths in self.CANDIDATES.items():
            found = next((p for p in paths if os.path.isfile(p)), None)
            if found:
                self._paths[role] = found
        if "display_extrabold" not in self._paths:
            self._paths["display_extrabold"] = self._fc_match("sans-serif:weight=bold")
        if "display_bold" not in self._paths:
            self._paths["display_bold"] = self._paths["display_extrabold"]
        if "semibold" not in self._paths:
            self._paths["semibold"] = self._paths["display_bold"]
        if "medium" not in self._paths:
            self._paths["medium"] = self._fc_match("sans-serif:weight=regular")

    @staticmethod
    def _fc_match(pattern: str) -> str:
        if shutil.which("fc-match"):
            proc = run_cmd(["fc-match", "-f", "%{file}", pattern], check=False)
            p = proc.stdout.strip()
            if p and os.path.isfile(p):
                return p
        raise RuntimeError(f"Could not find a suitable font for pattern '{pattern}'.")

    def get(self, role: str, size: int) -> ImageFont.FreeTypeFont:
        key = (role, size)
        if key not in self._cache:
            path = self._paths.get(role) or self._paths["display_bold"]
            self._cache[key] = ImageFont.truetype(path, size=size)
        return self._cache[key]

    def for_text(self, text: str, bold: bool, size: int, extrabold: bool = False) -> ImageFont.FreeTypeFont:
        if has_devanagari(text):
            role = "deva_bold" if (bold or extrabold) and "deva_bold" in self._paths else "deva_regular"
            if role not in self._paths:
                role = "display_extrabold" if extrabold else ("display_bold" if bold else "medium")
            return self.get(role, size)
        if extrabold:
            return self.get("display_extrabold", size)
        if bold:
            return self.get("display_bold", size)
        return self.get("medium", size)


# ---------------------------------------------------------------------------
# Text layout & Pillow drawing helpers
# ---------------------------------------------------------------------------

def measure_text(draw: ImageDraw.ImageDraw, text: str, font: ImageFont.FreeTypeFont) -> tuple[int, int, int, int]:
    return draw.textbbox((0, 0), text, font=font)


def wrap_text(draw: ImageDraw.ImageDraw, text: str, font: ImageFont.FreeTypeFont, max_width: int) -> list[str]:
    lines: list[str] = []
    for paragraph in text.splitlines():
        words = paragraph.split()
        if not words:
            lines.append("")
            continue
        cur = words[0]
        for word in words[1:]:
            candidate = f"{cur} {word}"
            bbox = measure_text(draw, candidate, font)
            if (bbox[2] - bbox[0]) <= max_width:
                cur = candidate
            else:
                lines.append(cur)
                cur = word
        lines.append(cur)
    return lines


def fit_headline(
    draw: ImageDraw.ImageDraw,
    fonts: FontLibrary,
    text: str,
    max_width: int,
    max_lines: int = 3,
    start_size: int = 86,
    min_size: int = 52,
) -> tuple[ImageFont.FreeTypeFont, list[str], int]:
    """Find largest display font size that wraps cleanly within max_width & max_lines."""
    clean = uppercase_headline(text.strip())
    is_deva = has_devanagari(clean)
    for size in range(start_size, min_size - 1, -2):
        font = fonts.for_text(clean, bold=True, extrabold=not is_deva, size=size)
        lines = wrap_text(draw, clean, font, max_width)
        max_lw = max((measure_text(draw, ln, font)[2] - measure_text(draw, ln, font)[0]) for ln in lines) if lines else 0
        if len(lines) <= max_lines and max_lw <= max_width:
            line_h = int(size * (1.28 if is_deva else 1.08))
            return font, lines, line_h
    font = fonts.for_text(clean, bold=True, extrabold=not is_deva, size=min_size)
    lines = wrap_text(draw, clean, font, max_width)
    line_h = int(min_size * (1.28 if is_deva else 1.08))
    return font, lines, line_h


def draw_rounded_pill(
    canvas: Image.Image,
    fonts: FontLibrary,
    x: int,
    y: int,
    text: str,
    bg_hex: str,
    fg_hex: str,
    font_size: int = 34,
    pad_x: int = 30,
    pad_y: int = 14,
    bold: bool = True,
) -> int:
    """Draw a crisp 2x-supersampled rounded pill chip; returns right edge x."""
    scale = 2
    font = fonts.for_text(text, bold=bold, size=font_size * scale)
    tmp_draw = ImageDraw.Draw(canvas)
    bbox = tmp_draw.textbbox((0, 0), text, font=font)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    pw = tw + pad_x * 2 * scale
    ph = max(th + pad_y * 2 * scale, int((font_size + pad_y * 1.9) * scale))

    pill = Image.new("RGBA", (pw, ph), (0, 0, 0, 0))
    pdraw = ImageDraw.Draw(pill)
    pdraw.rounded_rectangle([(0, 0), (pw - 1, ph - 1)], radius=ph // 2, fill=hex_rgba(bg_hex, 255))
    tx = (pw - tw) // 2 - bbox[0]
    ty = (ph - th) // 2 - bbox[1]
    pdraw.text((tx, ty), text, font=font, fill=hex_rgba(fg_hex, 255))

    pill_sm = pill.resize((pw // scale, ph // scale), resample=Image.Resampling.LANCZOS)
    canvas.alpha_composite(pill_sm, dest=(x, y))
    return x + (pw // scale)


def make_scrim(width: int, height: int, top_h: int = 560, bot_h: int = 340, max_alpha: int = 150) -> Image.Image:
    """Create a subtle vertical gradient scrim for full-bleed cover images or clips."""
    scrim = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(scrim)
    for y in range(top_h):
        frac = 1.0 - (y / top_h)
        a = int(max_alpha * (frac ** 1.45))
        draw.line([(0, y), (width, y)], fill=(12, 26, 26, a))
    for y in range(height - bot_h, height):
        frac = (y - (height - bot_h)) / bot_h
        a = int((max_alpha * 0.92) * (frac ** 1.4))
        draw.line([(0, y), (width, y)], fill=(12, 26, 26, a))
    return scrim


def build_rounded_mask(w: int, h: int, radius: int) -> Image.Image:
    """Supersampled anti-aliased rounded rectangle alpha mask."""
    s = 2
    mask = Image.new("L", (w * s, h * s), 0)
    mdraw = ImageDraw.Draw(mask)
    mdraw.rounded_rectangle([(0, 0), (w * s - 1, h * s - 1)], radius=radius * s, fill=255)
    return mask.resize((w, h), resample=Image.Resampling.LANCZOS)


def draw_card_shadow(
    canvas: Image.Image,
    x: int,
    y: int,
    w: int,
    h: int,
    radius: int,
) -> None:
    """Soft, calm academic drop shadow matching StudySetu decks."""
    blur = 26
    pad = blur * 2
    sh = Image.new("RGBA", (w + pad * 2, h + pad * 2), (0, 0, 0, 0))
    sdraw = ImageDraw.Draw(sh)
    sdraw.rounded_rectangle(
        [(pad, pad + 10), (pad + w, pad + h + 10)],
        radius=radius,
        fill=(14, 42, 42, 34),
    )
    sh = sh.filter(ImageFilter.GaussianBlur(radius=blur))
    canvas.alpha_composite(sh, dest=(x - pad, y - pad))


def draw_brand_header_and_footer(
    canvas: Image.Image,
    fonts: FontLibrary,
    style: dict[str, Any],
    seg: SegmentSpec,
    on_dark: bool = False,
) -> int:
    """Draw brand chip, optional tag chip, uppercase headline, subline, progress bar, footer & counter.

    Returns bottom Y coordinate of the header block (where card content can begin).
    """
    w = style["width"]
    h = style["height"]
    safe_x = style["safe_x"]
    top_y = style["top_y"]
    bottom_margin = style["bottom_margin"]
    max_head_w = w - safe_x - 140  # extra right-rail safety for Instagram UI

    draw = ImageDraw.Draw(canvas)

    # 1. Brand chip "StudySetu" (+ optional secondary category tag)
    chip_text = style["brand_chip"]
    if on_dark:
        next_x = draw_rounded_pill(
            canvas, fonts, safe_x, top_y, chip_text,
            bg_hex=style["teal_chip_bg"], fg_hex=style["teal_chip_text"],
            font_size=33, pad_x=28, pad_y=12, bold=True,
        )
    else:
        next_x = draw_rounded_pill(
            canvas, fonts, safe_x, top_y, chip_text,
            bg_hex=style["teal_chip_bg"], fg_hex=style["teal_chip_text"],
            font_size=33, pad_x=28, pad_y=12, bold=True,
        )

    if seg.tag and seg.tag.strip().lower() != chip_text.strip().lower():
        tag_bg = "#FFFFFF" if on_dark else style["tag_chip_bg"]
        tag_fg = "#1E6B6B" if on_dark else style["tag_chip_text"]
        draw_rounded_pill(
            canvas, fonts, next_x + 16, top_y + 2, seg.tag.strip(),
            bg_hex=tag_bg, fg_hex=tag_fg,
            font_size=28, pad_x=24, pad_y=11, bold=True,
        )

    cursor_y = top_y + 84

    # 2. Big bold uppercase headline
    head_color = "#FFFFFF" if on_dark else style["headline_color"]
    if seg.headline.strip():
        hfont, hlines, line_h = fit_headline(
            draw, fonts, seg.headline, max_width=max_head_w, max_lines=3, start_size=84, min_size=50,
        )
        for line in hlines:
            draw.text((safe_x, cursor_y), line, font=hfont, fill=hex_rgba(head_color, 255))
            cursor_y += line_h
        cursor_y += 12

    # 3. Optional subline
    sub_color = "#E4EFEE" if on_dark else style["muted_color"]
    if seg.subline.strip():
        sfont = fonts.for_text(seg.subline, bold=False, size=36)
        slines = wrap_text(draw, seg.subline.strip(), sfont, max_head_w)
        for line in slines[:2]:
            draw.text((safe_x, cursor_y), line, font=sfont, fill=hex_rgba(sub_color, 255))
            cursor_y += 46
        cursor_y += 10

    # 4. Subtle progress bar + Footer bar inside bottom safe area
    footer_y = h - bottom_margin - 48
    if style.get("progress_bar", True) and seg.progress_frac > 0:
        bar_y = footer_y - 26
        bar_w = w - safe_x * 2
        bar_h = 6
        track_col = (255, 255, 255, 85) if on_dark else hex_rgba(style["teal_chip_bg"], 255)
        fill_col = hex_rgba("#7BC4C2" if on_dark else style["teal_primary"], 255)
        draw.rounded_rectangle([(safe_x, bar_y), (safe_x + bar_w, bar_y + bar_h)], radius=3, fill=track_col)
        fw = max(12, int(bar_w * min(1.0, seg.progress_frac)))
        draw.rounded_rectangle([(safe_x, bar_y), (safe_x + fw, bar_y + bar_h)], radius=3, fill=fill_col)

    footer_text = style.get("footer_text", "StudySetu · free app")
    if footer_text:
        ffont = fonts.for_text(footer_text, bold=False, size=32)
        fcol = "#F0F7F6" if on_dark else style["muted_color"]
        draw.text((safe_x, footer_y), footer_text, font=ffont, fill=hex_rgba(fcol, 255))

    # 5. Slide counter (e.g. 1/6)
    show_cnt = seg.show_counter if seg.show_counter is not None else (seg.counter_num is not None)
    if show_cnt and seg.counter_num is not None and seg.counter_total:
        ctext = f"{seg.counter_num}/{seg.counter_total}"
        cfont = fonts.get("display_bold", 42)
        cbbox = draw.textbbox((0, 0), ctext, font=cfont)
        cw = cbbox[2] - cbbox[0]
        ccol = "#AEE2DF" if on_dark else style["teal_primary"]
        draw.text((w - safe_x - cw, footer_y - 6), ctext, font=cfont, fill=hex_rgba(ccol, 255))

    return cursor_y


def draw_cta_block(
    canvas: Image.Image,
    fonts: FontLibrary,
    style: dict[str, Any],
    seg: SegmentSpec,
    start_y: int,
) -> None:
    """Render a clean StudySetu download/CTA slide body matching PDF2 slide 6/6."""
    w = style["width"]
    h = style["height"]
    safe_x = style["safe_x"]
    content_w = w - safe_x * 2
    draw = ImageDraw.Draw(canvas)

    # Center vertically between header end and footer bar
    footer_top = h - style["bottom_margin"] - 96
    cta_text = uppercase_headline(seg.cta_text.strip() or "FREE DOWNLOAD\nLINK BIO ME")
    cta_url = seg.cta_url.strip()

    cfont, clines, line_h = fit_headline(
        draw, fonts, cta_text, max_width=content_w - 60, max_lines=3, start_size=78, min_size=50,
    )
    url_font = fonts.get("medium", 33)
    url_lines = wrap_text(draw, cta_url, url_font, content_w - 60) if cta_url else []

    total_h = len(clines) * line_h + (36 + len(url_lines) * 48 if url_lines else 0) + 120
    card_h = max(460, min(total_h + 120, footer_top - start_y - 80))
    card_y = start_y + (footer_top - start_y - card_h) // 2

    # Soft elevated card matching StudySetu UI
    draw_card_shadow(canvas, safe_x, card_y, content_w, card_h, radius=36)
    draw.rounded_rectangle(
        [(safe_x, card_y), (safe_x + content_w, card_y + card_h)],
        radius=36,
        fill=hex_rgba(style["card_surface"], 255),
        outline=hex_rgba(style["card_border"], 255),
        width=2,
    )
    # Teal accent bar at top of CTA card
    draw.rounded_rectangle(
        [(safe_x + 56, card_y + 56), (safe_x + 176, card_y + 68)],
        radius=6,
        fill=hex_rgba(style["teal_primary"], 255),
    )

    inner_h = len(clines) * line_h + (36 + len(url_lines) * 48 if url_lines else 0)
    ty = card_y + (card_h - inner_h) // 2 + 12
    for line in clines:
        draw.text((safe_x + 56, ty), line, font=cfont, fill=hex_rgba(style["teal_primary"], 255))
        ty += line_h

    if url_lines:
        ty += 30
        for line in url_lines:
            draw.text((safe_x + 56, ty), line, font=url_font, fill=hex_rgba(style["headline_color"], 255))
            ty += 48


def subpixel_zoom_crop(img: Image.Image, target_w: int, target_h: int, zoom: float) -> Image.Image:
    """Center-crop and resize with floating-point coordinates for jitter-free Ken Burns zoom."""
    iw, ih = img.size
    target_ar = target_w / target_h
    img_ar = iw / ih

    if img_ar > target_ar:
        # Image is wider than target box
        crop_h = ih / zoom
        crop_w = crop_h * target_ar
    else:
        # Image is taller than target box
        crop_w = iw / zoom
        crop_h = crop_w / target_ar

    x0 = (iw - crop_w) * 0.5
    y0 = (ih - crop_h) * 0.5
    return img.resize(
        (target_w, target_h),
        resample=Image.Resampling.BICUBIC,
        box=(x0, y0, x0 + crop_w, y0 + crop_h),
    )


def fit_contain_canvas(img: Image.Image, target_w: int, target_h: int, bg_hex: str) -> Image.Image:
    """Fit entire image cleanly inside target_w x target_h on bg_hex."""
    out = Image.new("RGB", (target_w, target_h), ImageColor.getrgb(bg_hex))
    iw, ih = img.size
    scale = min(target_w / iw, target_h / ih)
    nw, nh = max(1, int(round(iw * scale))), max(1, int(round(ih * scale)))
    resized = img.resize((nw, nh), resample=Image.Resampling.LANCZOS)
    out.paste(resized, ((target_w - nw) // 2, (target_h - nh) // 2))
    return out


# ---------------------------------------------------------------------------
# TTS & Audio helpers
# ---------------------------------------------------------------------------

def synthesize_tts(
    text: str,
    out_raw: Path,
    backend: str,
    voice: str,
    rate: str,
    pitch: str,
) -> str:
    """Generate speech audio using edge-tts, gTTS, or espeak-ng. Returns backend used."""
    order = [backend] if backend != "auto" else ["edge", "gtts", "espeak"]
    errors: list[str] = []

    for candidate in order:
        try:
            if candidate == "none":
                return "none"
            if candidate == "edge":
                import time
                import edge_tts  # type: ignore

                last_err: Optional[Exception] = None
                for attempt in range(3):
                    try:
                        async def _run_edge() -> None:
                            comm = edge_tts.Communicate(text=text, voice=voice, rate=rate, pitch=pitch)
                            await comm.save(str(out_raw))

                        asyncio.run(_run_edge())
                        if out_raw.exists() and out_raw.stat().st_size > 200:
                            return "edge"
                        raise RuntimeError("edge-tts produced empty output")
                    except Exception as exc:
                        last_err = exc
                        if attempt < 2:
                            time.sleep(0.8 * (attempt + 1))
                assert last_err is not None
                raise last_err

            if candidate == "gtts":
                from gtts import gTTS  # type: ignore

                tts = gTTS(text=text, lang="hi", slow=False)
                tts.save(str(out_raw))
                if out_raw.exists() and out_raw.stat().st_size > 200:
                    return "gtts"
                raise RuntimeError("gTTS produced empty output")

            if candidate == "espeak":
                exe = shutil.which("espeak-ng") or shutil.which("espeak")
                if not exe:
                    raise RuntimeError("espeak-ng not installed")
                wav_tmp = out_raw.with_suffix(".espeak.wav")
                run_cmd([exe, "-v", "hi", "-s", "150", "-w", str(wav_tmp), text])
                wav_tmp.replace(out_raw)
                return "espeak"

        except Exception as exc:
            errors.append(f"{candidate}: {exc}")
            if backend != "auto":
                raise RuntimeError(f"TTS backend '{candidate}' failed: {exc}") from exc

    raise RuntimeError(f"All TTS backends failed for text {text[:40]!r}: {'; '.join(errors)}")


def prepare_voice_wav(
    src_audio: Path,
    dest_wav: Path,
    sample_rate: int,
    trim_silence: bool,
) -> float:
    """Convert voice audio to clean mono/stereo 48kHz PCM WAV with optional silence trim."""
    filters = ["aresample=" + str(sample_rate)]
    if trim_silence:
        # Gentle trim preserving Hindi initial consonants and ending vowels
        filters.append(
            "silenceremove=start_periods=1:start_duration=0.04:start_threshold=-42dB,"
            "areverse,"
            "silenceremove=start_periods=1:start_duration=0.08:start_threshold=-42dB,"
            "areverse"
        )
    af = ",".join(filters)
    run_cmd([
        "ffmpeg", "-y", "-v", "error",
        "-i", str(src_audio),
        "-af", af,
        "-ac", "2",
        "-ar", str(sample_rate),
        "-c:a", "pcm_s16le",
        str(dest_wav),
    ])
    dur = probe_duration(dest_wav)
    # Fallback if aggressive trim emptied very quiet audio
    if dur < 0.08 and trim_silence:
        return prepare_voice_wav(src_audio, dest_wav, sample_rate, trim_silence=False)
    return dur


def make_silent_wav(dest_wav: Path, duration: float, sample_rate: int) -> None:
    run_cmd([
        "ffmpeg", "-y", "-v", "error",
        "-f", "lavfi",
        "-i", f"anullsrc=channel_layout=stereo:sample_rate={sample_rate}",
        "-t", f"{duration:.6f}",
        "-c:a", "pcm_s16le",
        str(dest_wav),
    ])


def build_segment_audio(
    dest_wav: Path,
    seg: SegmentSpec,
    seg_index: int,
    audio_cfg: dict[str, Any],
    timing_cfg: dict[str, Any],
) -> None:
    """Build exact-duration stereo PCM WAV for a single segment."""
    sr = int(audio_cfg["sample_rate"])
    dur = seg.duration
    lead_in = timing_cfg["first_lead_in_sec"] if seg_index == 0 else timing_cfg["voice_lead_in_sec"]
    lead_in = min(lead_in, max(0.0, dur - seg.voice_duration - 0.05)) if seg.voice_wav else 0.0
    delay_ms = max(0, int(round(lead_in * 1000)))

    if seg.voice_wav and seg.voice_wav.exists():
        run_cmd([
            "ffmpeg", "-y", "-v", "error",
            "-i", str(seg.voice_wav),
            "-af", f"adelay={delay_ms}|{delay_ms},apad=whole_dur={dur:.6f},atrim=duration={dur:.6f}",
            "-ac", "2",
            "-ar", str(sr),
            "-c:a", "pcm_s16le",
            str(dest_wav),
        ])
    else:
        make_silent_wav(dest_wav, dur, sr)


# ---------------------------------------------------------------------------
# Segment video renderers
# ---------------------------------------------------------------------------

def render_slide_mp4(
    seg: SegmentSpec,
    out_mp4: Path,
    audio_wav: Path,
    style: dict[str, Any],
    fonts: FontLibrary,
) -> None:
    """Render a StudySetu slide with crisp stationary chrome and smooth sub-pixel zoom."""
    w = int(style["width"])
    h = int(style["height"])
    fps = int(style["fps"])
    n_frames = seg.num_frames
    safe_x = int(style["safe_x"])
    bottom_margin = int(style["bottom_margin"])

    fit = seg.fit
    zoom_mode = seg.zoom
    z_amt = seg.zoom_amount

    # Prepare static base & zoomable image
    if seg.layout == "cta" or seg.image_path is None:
        base = Image.new("RGBA", (w, h), hex_rgba(style["bg_color"], 255))
        header_bottom = draw_brand_header_and_footer(base, fonts, style, seg, on_dark=False)
        draw_cta_block(base, fonts, style, seg, start_y=header_bottom + 24)
        static_rgb = base.convert("RGB")
        zoom_mode = "none"
        src_img = None
        overlay_rgba = None
        card_rect = None
        card_mask = None
    elif fit == "cover":
        src_img = Image.open(seg.image_path).convert("RGB")
        overlay_rgba = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        overlay_rgba.alpha_composite(make_scrim(w, h))
        draw_brand_header_and_footer(overlay_rgba, fonts, style, seg, on_dark=True)
        static_rgb = None
        card_rect = None
        card_mask = None
    else:
        # "card" or "contain" mode: rounded StudySetu phone-style card frame
        base = Image.new("RGBA", (w, h), hex_rgba(style["bg_color"], 255))
        header_bottom = draw_brand_header_and_footer(base, fonts, style, seg, on_dark=False)

        area_top = max(header_bottom + 42, 410)
        area_bot = h - bottom_margin - 122
        max_cw = int((w - safe_x * 2) * 0.94)
        max_ch = max(420, int((area_bot - area_top) * 0.95))

        raw_img = Image.open(seg.image_path).convert("RGB")
        iw, ih = raw_img.size
        img_ar = iw / ih

        # Size card to match screenshot aspect ratio cleanly inside safe bounds
        if max_cw / max_ch > img_ar:
            card_h = max_ch
            card_w = int(round(card_h * img_ar))
            card_w = max(min(card_w, max_cw), min(520, max_cw))
        else:
            card_w = max_cw
            card_h = int(round(card_w / img_ar))
            card_h = min(card_h, max_ch)

        card_x = (w - card_w) // 2
        card_y = area_top + (max_ch - card_h) // 2
        radius = 36

        card_mask = build_rounded_mask(card_w, card_h, radius=radius)
        card_rect = (card_x, card_y, card_w, card_h)

        # Pre-prepare rounded card sprite (+ shadow) so scaling never crops app UI text
        if fit == "contain":
            inner_img = fit_contain_canvas(raw_img, card_w, card_h, style["card_surface"])
        else:
            inner_img = raw_img.resize((card_w, card_h), resample=Image.Resampling.LANCZOS)

        card_pad = 56
        card_sprite = Image.new("RGBA", (card_w + card_pad * 2, card_h + card_pad * 2), (0, 0, 0, 0))
        draw_card_shadow(card_sprite, card_pad, card_pad, card_w, card_h, radius=radius)
        cs_draw = ImageDraw.Draw(card_sprite)
        cs_draw.rounded_rectangle(
            [(card_pad, card_pad), (card_pad + card_w, card_pad + card_h)],
            radius=radius,
            fill=hex_rgba(style["card_surface"], 255),
        )
        card_sprite.paste(inner_img, (card_pad, card_pad), mask=card_mask)
        cs_draw.rounded_rectangle(
            [(card_pad, card_pad), (card_pad + card_w, card_pad + card_h)],
            radius=radius,
            outline=hex_rgba(style["card_border"], 255),
            width=2,
        )
        card_center = (card_x + card_w // 2, card_y + card_h // 2)
        src_img = inner_img
        overlay_rgba = None
        # Default zoom amplitude for card breathing is subtle (up to 5.5%)
        z_amt = min(z_amt, 0.055)
        static_rgb = base.convert("RGB")

    # Pipe raw RGB24 frames directly into ffmpeg (fast, zero temp PNG spam)
    ffmpeg_cmd = [
        "ffmpeg", "-y", "-v", "error",
        "-f", "rawvideo",
        "-vcodec", "rawvideo",
        "-pix_fmt", "rgb24",
        "-s", f"{w}x{h}",
        "-r", str(fps),
        "-i", "-",
        "-i", str(audio_wav),
        "-c:v", "libx264",
        "-preset", "fast",
        "-crf", "18",
        "-pix_fmt", "yuv420p",
        "-r", str(fps),
        "-c:a", "aac",
        "-b:a", "192k",
        "-ar", str(style.get("sample_rate", 48000)),
        "-ac", "2",
        "-shortest",
        str(out_mp4),
    ]
    proc = subprocess.Popen(ffmpeg_cmd, stdin=subprocess.PIPE, stderr=subprocess.PIPE)
    assert proc.stdin is not None

    try:
        if src_img is None:
            raw_bytes = static_rgb.tobytes()
            for _ in range(n_frames):
                proc.stdin.write(raw_bytes)
        else:
            for i in range(n_frames):
                t = i / max(1, n_frames - 1)
                e = ease_in_out_sine(t)
                if zoom_mode == "in":
                    zoom = 1.0 + z_amt * e
                elif zoom_mode == "out":
                    zoom = (1.0 + z_amt) - z_amt * e
                else:
                    zoom = 1.0

                if fit == "cover":
                    frame_rgb = subpixel_zoom_crop(src_img, w, h, zoom)
                    frame_rgba = frame_rgb.convert("RGBA")
                    frame_rgba.alpha_composite(overlay_rgba)
                    proc.stdin.write(frame_rgba.convert("RGB").tobytes())
                else:
                    # Smooth sub-pixel scale of the whole rounded card around its center
                    sw = card_sprite.width * zoom
                    sh = card_sprite.height * zoom
                    scale_w = max(1, int(round(sw)))
                    scale_h = max(1, int(round(sh)))
                    # Use slight sub-pixel canvas sizing to avoid stepping shimmer
                    scaled = card_sprite.resize((scale_w, scale_h), resample=Image.Resampling.BICUBIC)
                    frame_rgba = static_rgb.convert("RGBA")
                    dx = int(round(card_center[0] - scale_w / 2.0))
                    dy = int(round(card_center[1] - scale_h / 2.0))
                    frame_rgba.alpha_composite(scaled, dest=(dx, dy))
                    proc.stdin.write(frame_rgba.convert("RGB").tobytes())
        proc.stdin.close()
    except BrokenPipeError:
        pass

    stderr = proc.stderr.read().decode("utf-8", errors="replace") if proc.stderr else ""
    rc = proc.wait()
    if rc != 0:
        raise RuntimeError(f"ffmpeg failed encoding {seg.index_label}:\n{stderr[-1500:]}")


def render_clip_mp4(
    seg: SegmentSpec,
    out_mp4: Path,
    voice_audio_wav: Path,
    style: dict[str, Any],
    fonts: FontLibrary,
    temp_dir: Path,
    sample_rate: int,
) -> None:
    """Conform an external video clip (e.g. Google Flow) to 1080x1920 30fps with optional StudySetu overlay."""
    assert seg.video_path is not None
    w = int(style["width"])
    h = int(style["height"])
    fps = int(style["fps"])
    dur = seg.duration
    speed = max(0.25, min(4.0, float(seg.speed)))

    # Optional overlay PNG
    overlay_png: Optional[Path] = None
    if seg.overlay:
        ov = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        if seg.headline.strip() or seg.subline.strip():
            ov.alpha_composite(make_scrim(w, h, top_h=520, bot_h=280, max_alpha=155))
        else:
            ov.alpha_composite(make_scrim(w, h, top_h=280, bot_h=260, max_alpha=115))
        draw_brand_header_and_footer(ov, fonts, style, seg, on_dark=True)
        overlay_png = temp_dir / f"overlay_{out_mp4.stem}.png"
        ov.save(overlay_png)

    # Video trim + speed + aspect framing
    src_dur = probe_duration(seg.video_path)
    trim_start = max(0.0, float(seg.trim_start))
    input_args = ["-ss", f"{trim_start:.6f}"]
    raw_read_dur = dur * speed
    if seg.trim_end is not None:
        raw_read_dur = min(raw_read_dur, max(0.1, float(seg.trim_end) - trim_start))
    input_args += ["-i", str(seg.video_path)]

    setpts = f"setpts=(PTS-STARTPTS)/{speed:.5f}" if abs(speed - 1.0) > 1e-3 else "setpts=PTS-STARTPTS"
    if seg.fit == "contain_blur":
        vchain = (
            f"[0:v]{setpts},fps={fps},split=2[bg][fg];"
            f"[bg]scale={w}:{h}:force_original_aspect_ratio=increase,crop={w}:{h},boxblur=24:4[bg2];"
            f"[fg]scale={w}:{h}:force_original_aspect_ratio=decrease[fg2];"
            f"[bg2][fg2]overlay=(W-w)/2:(H-h)/2,trim=duration={dur:.6f},setpts=PTS-STARTPTS,format=yuv420p[vbase]"
        )
    else:
        vchain = (
            f"[0:v]{setpts},fps={fps},"
            f"scale={w}:{h}:force_original_aspect_ratio=increase,crop={w}:{h},"
            f"trim=duration={dur:.6f},setpts=PTS-STARTPTS,format=yuv420p[vbase]"
        )

    cmd = ["ffmpeg", "-y", "-v", "error", *input_args, "-i", str(voice_audio_wav)]
    filter_parts = [vchain]

    if overlay_png is not None:
        cmd += ["-loop", "1", "-t", f"{dur:.6f}", "-i", str(overlay_png)]
        filter_parts.append("[vbase][2:v]overlay=0:0:shortest=1,format=yuv420p[vout]")
        vmap = "[vout]"
    else:
        vmap = "[vbase]"

    # Handle clip audio mode: mute | keep | mix
    has_src_audio = probe_has_audio(seg.video_path) and seg.audio_mode in ("keep", "mix")
    if has_src_audio:
        atempo_filters = []
        rem = speed
        while rem > 2.0:
            atempo_filters.append("atempo=2.0")
            rem /= 2.0
        while rem < 0.5:
            atempo_filters.append("atempo=0.5")
            rem /= 0.5
        if abs(rem - 1.0) > 1e-3:
            atempo_filters.append(f"atempo={rem:.4f}")
        vol = seg.clip_volume if seg.clip_volume is not None else (0.30 if seg.audio_mode == "mix" else 1.0)
        base_af = ",".join([
            f"atrim=duration={raw_read_dur:.6f}",
            "asetpts=PTS-STARTPTS",
            *atempo_filters,
            f"volume={vol:.3f}",
            f"aresample={sample_rate}",
            f"apad=whole_dur={dur:.6f}",
            f"atrim=duration={dur:.6f}",
        ])
        if seg.audio_mode == "keep" and not seg.voice_wav:
            filter_parts.append(f"[0:a]{base_af}[aout]")
        else:
            filter_parts.append(f"[0:a]{base_af}[ca]")
            filter_parts.append(
                f"[1:a]aresample={sample_rate},apad=whole_dur={dur:.6f},atrim=duration={dur:.6f}[va]"
            )
            filter_parts.append(f"[ca][va]amix=inputs=2:duration=first:normalize=0[aout]")
        amap = "[aout]"
    else:
        amap = "1:a"

    cmd += [
        "-filter_complex", ";".join(filter_parts),
        "-map", vmap,
        "-map", amap,
        "-t", f"{dur:.6f}",
        "-c:v", "libx264",
        "-preset", "fast",
        "-crf", "18",
        "-pix_fmt", "yuv420p",
        "-r", str(fps),
        "-c:a", "aac",
        "-b:a", "192k",
        "-ar", str(sample_rate),
        "-ac", "2",
        str(out_mp4),
    ]
    if src_dur > 0 and trim_start >= src_dur:
        raise RuntimeError(f"Clip '{seg.video_path.name}' trim_start ({trim_start}s) >= clip duration ({src_dur:.2f}s).")
    run_cmd(cmd)


# ---------------------------------------------------------------------------
# Crossfade assembly & two-pass loudness normalization
# ---------------------------------------------------------------------------

def concat_with_crossfade(
    segment_mp4s: list[Path],
    durations: list[float],
    crossfade: float,
    out_mp4: Path,
    fps: int,
    sample_rate: int,
) -> float:
    """Join segments with smooth xfade video + equal-power acrossfade audio."""
    if len(segment_mp4s) == 1:
        shutil.copy2(segment_mp4s[0], out_mp4)
        return durations[0]

    # Clamp crossfade safely so no transition exceeds 40% of either adjacent segment
    cf = crossfade
    for d in durations:
        cf = min(cf, d * 0.4)
    cf = max(0.0, cf)

    cmd = ["ffmpeg", "-y", "-v", "error"]
    for p in segment_mp4s:
        cmd += ["-i", str(p)]

    if cf < 0.02:
        inputs_v = "".join(f"[{i}:v]" for i in range(len(segment_mp4s)))
        inputs_a = "".join(f"[{i}:a]" for i in range(len(segment_mp4s)))
        fc = f"{inputs_v}{inputs_a}concat=n={len(segment_mp4s)}:v=1:a=1[vout][aout]"
        total_dur = sum(durations)
    else:
        parts: list[str] = []
        cum = durations[0]
        prev_v = "[0:v]"
        prev_a = "[0:a]"
        for i in range(1, len(segment_mp4s)):
            offset = cum - cf
            next_v = f"[v{i}]" if i < len(segment_mp4s) - 1 else "[vout]"
            next_a = f"[a{i}]" if i < len(segment_mp4s) - 1 else "[aout]"
            parts.append(
                f"{prev_v}[{i}:v]xfade=transition=fade:duration={cf:.6f}:offset={offset:.6f}{next_v}"
            )
            parts.append(
                f"{prev_a}[{i}:a]acrossfade=d={cf:.6f}:c1=qsin:c2=qsin{next_a}"
            )
            prev_v = next_v
            prev_a = next_a
            cum = cum + durations[i] - cf
        fc = ";".join(parts)
        total_dur = cum

    cmd += [
        "-filter_complex", fc,
        "-map", "[vout]",
        "-map", "[aout]",
        "-c:v", "libx264",
        "-preset", "fast",
        "-crf", "18",
        "-pix_fmt", "yuv420p",
        "-r", str(fps),
        "-c:a", "pcm_s16le",
        "-ar", str(sample_rate),
        "-ac", "2",
        str(out_mp4.with_suffix(".mkv")),
    ]
    run_cmd(cmd)
    out_mkv = out_mp4.with_suffix(".mkv")
    out_mkv.replace(out_mp4)
    return total_dur


def mix_bg_music(
    in_media: Path,
    music_path: Path,
    volume: float,
    total_dur: float,
    out_media: Path,
    sample_rate: int,
) -> None:
    fade_out_start = max(0.0, total_dur - 1.2)
    run_cmd([
        "ffmpeg", "-y", "-v", "error",
        "-i", str(in_media),
        "-stream_loop", "-1",
        "-i", str(music_path),
        "-filter_complex",
        (
            f"[1:a]aresample={sample_rate},volume={volume:.4f},"
            f"afade=t=in:st=0:d=0.4,afade=t=out:st={fade_out_start:.3f}:d=1.2,"
            f"atrim=duration={total_dur:.6f}[bgm];"
            f"[0:a][bgm]amix=inputs=2:duration=first:normalize=0[aout]"
        ),
        "-map", "0:v",
        "-map", "[aout]",
        "-c:v", "copy",
        "-c:a", "pcm_s16le",
        "-ar", str(sample_rate),
        "-ac", "2",
        str(out_media),
    ])


def measure_loudness(media_path: Path, target_i: float, target_tp: float, target_lra: float) -> Optional[dict[str, str]]:
    proc = run_cmd([
        "ffmpeg", "-y", "-i", str(media_path),
        "-af", f"loudnorm=I={target_i}:TP={target_tp}:LRA={target_lra}:print_format=json",
        "-f", "null", "-",
    ], check=False)
    matches = re.findall(r"\{[^{}]*\"input_i\"[^{}]*\}", proc.stderr, flags=re.S)
    if not matches:
        return None
    data = json.loads(matches[-1])
    if str(data.get("input_i", "")).lower() in ("-inf", "inf", "nan"):
        return None
    return data


def finalize_loudnorm_mp4(
    in_media: Path,
    out_mp4: Path,
    audio_cfg: dict[str, Any],
    fps: int,
) -> Optional[dict[str, str]]:
    """Run two-pass EBU R128 loudness normalization and encode final Instagram-ready MP4."""
    target_i = float(audio_cfg["target_lufs"])
    target_tp = float(audio_cfg["true_peak_db"])
    target_lra = float(audio_cfg["lra"])
    sr = int(audio_cfg["sample_rate"])

    measured = measure_loudness(in_media, target_i, target_tp, target_lra)
    out_mp4.parent.mkdir(parents=True, exist_ok=True)

    cmd = ["ffmpeg", "-y", "-v", "error", "-i", str(in_media)]
    if measured:
        af = (
            f"loudnorm=I={target_i}:TP={target_tp}:LRA={target_lra}:"
            f"measured_I={measured['input_i']}:measured_TP={measured['input_tp']}:"
            f"measured_LRA={measured['input_lra']}:measured_thresh={measured['input_thresh']}:"
            f"offset={measured['target_offset']}:linear=true:print_format=summary"
        )
        cmd += ["-af", af]

    cmd += [
        "-c:v", "libx264",
        "-preset", "medium",
        "-crf", "20",
        "-profile:v", "high",
        "-level", "4.1",
        "-pix_fmt", "yuv420p",
        "-r", str(fps),
        "-movflags", "+faststart",
        "-c:a", "aac",
        "-b:a", "192k",
        "-ar", str(sr),
        "-ac", "2",
        str(out_mp4),
    ]
    run_cmd(cmd)
    return measure_loudness(out_mp4, target_i, target_tp, target_lra)


# ---------------------------------------------------------------------------
# Spec parsing
# ---------------------------------------------------------------------------

def _parse_voice_text(item: dict[str, Any]) -> str:
    for key in ("voice", "voice_line", "narration", "hindi_text", "voiceover"):
        val = item.get(key)
        if isinstance(val, str) and val.strip():
            return val.strip()
    return ""


def _build_slide_segment(item: dict[str, Any], idx: int, base_dir: Path) -> SegmentSpec:
    layout = str(item.get("layout") or "standard").lower()
    raw_img = item.get("image")
    image_path = resolve_path(raw_img, base_dir) if raw_img else None
    if image_path is None and layout != "cta":
        # Allow text-only slide if cta_text provided, otherwise warn later
        if item.get("cta_text"):
            layout = "cta"

    default_fit = "card"
    return SegmentSpec(
        kind="slide",
        index_label=f"Slide {idx}",
        image_path=image_path,
        layout=layout,
        headline=str(item.get("headline") or ""),
        subline=str(item.get("subline") or item.get("body") or ""),
        tag=str(item.get("tag") or item.get("chip") or ""),
        cta_text=str(item.get("cta_text") or ""),
        cta_url=str(item.get("cta_url") or ""),
        fit=str(item.get("fit") or default_fit).lower(),
        zoom=str(item.get("zoom") or ("none" if layout == "cta" else "auto")).lower(),
        zoom_amount=float(item.get("zoom_amount", 0.07)),
        voice_text=_parse_voice_text(item),
        voice_file=resolve_path(item.get("voice_file"), base_dir),
        explicit_duration=float(item["duration"]) if item.get("duration") is not None else None,
        show_counter=item.get("show_counter"),
        raw=item,
    )


def _build_clip_segment(item: dict[str, Any], idx: int, base_dir: Path) -> SegmentSpec:
    raw_vid = item.get("video") or item.get("path") or item.get("file") or item.get("clip")
    video_path = resolve_path(raw_vid, base_dir)
    if video_path is None:
        raise ValueError(f"Clip #{idx} is missing a 'video' (or 'path') field.")

    return SegmentSpec(
        kind="clip",
        index_label=f"Clip {idx}",
        video_path=video_path,
        headline=str(item.get("headline") or ""),
        subline=str(item.get("subline") or ""),
        tag=str(item.get("tag") or item.get("chip") or ""),
        fit=str(item.get("fit") or "cover").lower(),
        zoom="none",
        trim_start=float(item.get("trim_start", 0.0)),
        trim_end=float(item["trim_end"]) if item.get("trim_end") is not None else None,
        speed=float(item.get("speed", 1.0)),
        audio_mode=str(item.get("audio_mode") or "mute").lower(),
        clip_volume=float(item["clip_volume"]) if item.get("clip_volume") is not None else None,
        overlay=bool(item.get("overlay", True)),
        show_counter=item.get("show_counter"),
        voice_text=_parse_voice_text(item),
        voice_file=resolve_path(item.get("voice_file"), base_dir),
        explicit_duration=float(item["duration"]) if item.get("duration") is not None else None,
        raw=item,
    )


def parse_reel_spec(spec: dict[str, Any], base_dir: Path) -> tuple[list[SegmentSpec], dict[str, Any], dict[str, Any], dict[str, Any]]:
    style = {**DEFAULT_STYLE, **(spec.get("style") or {})}
    audio_cfg = {**DEFAULT_AUDIO, **(spec.get("audio") or {})}
    timing_cfg = {**DEFAULT_TIMING, **(spec.get("timing") or {})}

    # Build slide list (also supports inline clips inside "slides")
    raw_slides = spec.get("slides") or []
    timeline_slides: list[SegmentSpec] = []
    slide_num = 0
    clip_num = 0

    for item in raw_slides:
        if not isinstance(item, dict):
            raise ValueError(f"Each entry in 'slides' must be a JSON object, got {type(item).__name__}.")
        if item.get("type") == "clip" or any(k in item for k in ("video", "clip")):
            clip_num += 1
            timeline_slides.append(_build_clip_segment(item, clip_num, base_dir))
        else:
            slide_num += 1
            timeline_slides.append(_build_slide_segment(item, slide_num, base_dir))

    # Place external top-level clips[] (e.g. Google Flow clips)
    intros: list[SegmentSpec] = []
    outros: list[SegmentSpec] = []
    before_map: dict[int, list[SegmentSpec]] = {}
    after_map: dict[int, list[SegmentSpec]] = {}

    for item in spec.get("clips") or []:
        clip_num += 1
        cseg = _build_clip_segment(item, clip_num, base_dir)
        pos = item.get("position")
        if item.get("after_slide") is not None:
            after_map.setdefault(int(item["after_slide"]), []).append(cseg)
        elif item.get("before_slide") is not None:
            before_map.setdefault(int(item["before_slide"]), []).append(cseg)
        elif isinstance(pos, int):
            after_map.setdefault(pos, []).append(cseg)
        elif str(pos or "outro").lower() == "intro":
            intros.append(cseg)
        else:
            outros.append(cseg)

    segments: list[SegmentSpec] = list(intros)
    current_slide_num = 0
    for seg in timeline_slides:
        if seg.kind == "slide":
            current_slide_num += 1
            segments.extend(before_map.get(current_slide_num, []))
            segments.append(seg)
            segments.extend(after_map.get(current_slide_num, []))
        else:
            segments.append(seg)
    segments.extend(outros)

    if not segments:
        raise ValueError("Reel JSON has no slides or clips to render.")

    # Assign alternating zoom & slide counters & progress bar fractions
    counter_mode = str(style.get("counter_mode") or "slides").lower()
    total_slides = sum(1 for s in segments if s.kind == "slide")
    total_all = len(segments)
    s_counter = 0
    zoom_toggle = 0

    for i, seg in enumerate(segments):
        if seg.kind == "slide":
            s_counter += 1
            if seg.zoom == "auto":
                seg.zoom = "in" if zoom_toggle % 2 == 0 else "out"
                zoom_toggle += 1
            if counter_mode == "all":
                seg.counter_num = i + 1
                seg.counter_total = total_all
            else:
                seg.counter_num = s_counter
                seg.counter_total = total_slides
            if seg.show_counter is None:
                seg.show_counter = True
        else:
            if counter_mode == "all":
                seg.counter_num = i + 1
                seg.counter_total = total_all
                if seg.show_counter is None:
                    seg.show_counter = True
            else:
                if seg.show_counter is None:
                    seg.show_counter = False
        seg.progress_frac = (i + 1) / total_all

    return segments, style, audio_cfg, timing_cfg


def validate_inputs(segments: list[SegmentSpec], bg_music: Optional[Path]) -> None:
    missing: list[str] = []
    for seg in segments:
        if seg.kind == "slide" and seg.layout != "cta":
            if seg.image_path is None:
                missing.append(f"{seg.index_label}: missing 'image' path (or set layout='cta').")
            elif not seg.image_path.exists():
                missing.append(f"{seg.index_label}: image not found -> {seg.image_path}")
        if seg.kind == "clip":
            if seg.video_path is None or not seg.video_path.exists():
                missing.append(f"{seg.index_label}: video clip not found -> {seg.video_path}")
        if seg.voice_file is not None and not seg.voice_file.exists():
            missing.append(f"{seg.index_label}: voice_file not found -> {seg.voice_file}")
    if bg_music is not None and not bg_music.exists():
        missing.append(f"bg_music not found -> {bg_music}")
    if missing:
        raise FileNotFoundError("Missing input asset(s):\n  - " + "\n  - ".join(missing))


# ---------------------------------------------------------------------------
# Main pipeline
# ---------------------------------------------------------------------------

def build_reel(
    spec_path: Path,
    output_override: Optional[Path] = None,
    tts_override: Optional[str] = None,
    voice_override: Optional[str] = None,
    rate_override: Optional[str] = None,
    no_audio: bool = False,
    use_cache: bool = True,
    keep_temp: bool = False,
    dry_run: bool = False,
) -> Optional[Path]:
    ensure_tool("ffmpeg")
    ensure_tool("ffprobe")

    spec = json.loads(spec_path.read_text(encoding="utf-8"))
    base_dir = spec_path.parent.resolve()
    segments, style, audio_cfg, timing_cfg = parse_reel_spec(spec, base_dir)

    if tts_override:
        audio_cfg["tts"] = tts_override
    if voice_override:
        audio_cfg["voice"] = voice_override
    if rate_override:
        audio_cfg["rate"] = rate_override
    if no_audio:
        audio_cfg["tts"] = "none"

    bg_music_path = resolve_path(audio_cfg.get("bg_music"), base_dir)
    validate_inputs(segments, bg_music_path)

    # Output path
    if output_override:
        out_mp4 = output_override.resolve()
    elif spec.get("output"):
        out_raw = Path(spec["output"])
        out_mp4 = out_raw if out_raw.is_absolute() else (base_dir / out_raw).resolve()
    else:
        name = spec.get("name") or spec_path.stem
        out_mp4 = (base_dir / "out" / f"{name}.mp4").resolve()

    fps = int(style["fps"])
    sr = int(audio_cfg["sample_rate"])
    crossfade = float(style["crossfade_sec"])
    style["sample_rate"] = sr

    if dry_run:
        print(f"[dry-run] Validated {spec_path} -> {out_mp4}")
        print(f"  Format: {style['width']}x{style['height']} @ {fps}fps | crossfade={crossfade}s | tts={audio_cfg['tts']} ({audio_cfg['voice']})")
        for i, seg in enumerate(segments, 1):
            src = seg.image_path.name if seg.kind == "slide" and seg.image_path else (
                seg.video_path.name if seg.kind == "clip" and seg.video_path else "CTA card"
            )
            print(
                f"  {i}. {seg.index_label:8s} | {src:24s} | headline={seg.headline!r} | "
                f"fit={seg.fit} zoom={seg.zoom} | voice={'yes' if (seg.voice_text or seg.voice_file) else 'no'}"
            )
        return None

    fonts = FontLibrary()
    cache_dir = base_dir / ".cache" / "tts"
    if use_cache:
        cache_dir.mkdir(parents=True, exist_ok=True)

    tmp_ctx = tempfile.TemporaryDirectory(prefix="studysetu_reel_")
    temp_dir = Path(tmp_ctx.name)
    try:
        # 1. Generate / prepare Hindi voiceover audio per segment & calculate durations
        print(f"==> Building StudySetu reel: {spec.get('name') or spec_path.stem}")
        used_backends: set[str] = set()
        for idx, seg in enumerate(segments):
            if not no_audio and seg.voice_file is not None:
                dest_wav = temp_dir / f"voice_{idx:02d}.wav"
                seg.voice_duration = prepare_voice_wav(
                    seg.voice_file, dest_wav, sr, bool(timing_cfg["trim_silence"])
                )
                seg.voice_wav = dest_wav
                used_backends.add("file")
            elif not no_audio and seg.voice_text and audio_cfg["tts"] != "none":
                key_payload = json.dumps({
                    "tts": audio_cfg["tts"],
                    "voice": audio_cfg["voice"],
                    "rate": audio_cfg["rate"],
                    "pitch": audio_cfg["pitch"],
                    "text": seg.voice_text,
                }, ensure_ascii=False, sort_keys=True)
                digest = hashlib.sha256(key_payload.encode("utf-8")).hexdigest()[:16]
                cached_raw = cache_dir / f"{digest}.audio"
                raw_audio = cached_raw if use_cache else (temp_dir / f"raw_{idx:02d}.audio")
                if not (use_cache and cached_raw.exists() and cached_raw.stat().st_size > 200):
                    backend_used = synthesize_tts(
                        seg.voice_text,
                        raw_audio,
                        backend=str(audio_cfg["tts"]),
                        voice=str(audio_cfg["voice"]),
                        rate=str(audio_cfg["rate"]),
                        pitch=str(audio_cfg["pitch"]),
                    )
                    used_backends.add(backend_used)
                else:
                    used_backends.add("cache")
                dest_wav = temp_dir / f"voice_{idx:02d}.wav"
                seg.voice_duration = prepare_voice_wav(
                    raw_audio, dest_wav, sr, bool(timing_cfg["trim_silence"])
                )
                seg.voice_wav = dest_wav

            # Compute segment duration so narration never collides with crossfades
            lead_in = float(timing_cfg["first_lead_in_sec"] if idx == 0 else timing_cfg["voice_lead_in_sec"])
            tail_pad = float(timing_cfg["voice_tail_pad_sec"])
            if seg.explicit_duration is not None:
                target_d = float(seg.explicit_duration)
                if seg.voice_wav and target_d < seg.voice_duration + 0.15:
                    target_d = seg.voice_duration + lead_in + tail_pad
            elif seg.kind == "clip":
                assert seg.video_path is not None
                clip_raw_d = probe_duration(seg.video_path)
                end = seg.trim_end if seg.trim_end is not None else clip_raw_d
                avail_d = max(0.5, (end - seg.trim_start) / max(0.25, seg.speed))
                if seg.voice_wav:
                    needed = seg.voice_duration + lead_in + tail_pad
                    target_d = min(max(avail_d, needed), float(timing_cfg["max_slide_sec"]))
                else:
                    target_d = min(avail_d, float(timing_cfg["default_clip_sec"]))
            else:
                base_min = float(timing_cfg["min_slide_sec"])
                base_max = float(timing_cfg["max_slide_sec"])
                if seg.voice_wav:
                    target_d = max(base_min, seg.voice_duration + lead_in + tail_pad)
                else:
                    target_d = max(base_min, 3.0)
                target_d = min(target_d, base_max if not seg.voice_wav else max(base_max, seg.voice_duration + lead_in + tail_pad))

            # Snap to exact frame boundary so xfade has zero A/V drift
            seg.num_frames = max(int(round(fps * 1.0)), int(round(target_d * fps)))
            seg.duration = seg.num_frames / fps

        # 2. Render each segment MP4
        seg_mp4s: list[Path] = []
        seg_durs: list[float] = []
        cursor = 0.0
        for idx, seg in enumerate(segments):
            aud_wav = temp_dir / f"seg_{idx:02d}.wav"
            build_segment_audio(aud_wav, seg, idx, audio_cfg, timing_cfg)
            seg_mp4 = temp_dir / f"seg_{idx:02d}.mp4"
            if seg.kind == "slide":
                render_slide_mp4(seg, seg_mp4, aud_wav, style, fonts)
            else:
                render_clip_mp4(seg, seg_mp4, aud_wav, style, fonts, temp_dir, sr)
            seg_mp4s.append(seg_mp4)
            seg_durs.append(seg.duration)
            end_t = cursor + seg.duration
            print(
                f"  [{idx+1}/{len(segments)}] {seg.index_label:8s} "
                f"{cursor:5.2f}s -> {end_t:5.2f}s (dur {seg.duration:.2f}s, voice {seg.voice_duration:.2f}s, "
                f"fit={seg.fit}, zoom={seg.zoom})"
            )
            cursor = end_t - crossfade

        # 3. Crossfade all segments together
        joined = temp_dir / "joined.mkv"
        total_dur = concat_with_crossfade(seg_mp4s, seg_durs, crossfade, joined, fps, sr)

        # 4. Optional background music mix
        master_in = joined
        if bg_music_path and not no_audio:
            with_bgm = temp_dir / "joined_bgm.mkv"
            mix_bg_music(joined, bg_music_path, float(audio_cfg["bg_music_volume"]), total_dur, with_bgm, sr)
            master_in = with_bgm

        # 5. Two-pass loudness normalization & final Instagram-ready H.264/AAC MP4
        print(f"==> Normalizing loudness (target {audio_cfg['target_lufs']} LUFS, {audio_cfg['true_peak_db']} dBTP)...")
        final_stats = finalize_loudnorm_mp4(master_in, out_mp4, audio_cfg, fps)

        size_mb = out_mp4.stat().st_size / (1024 * 1024)
        actual_dur = probe_duration(out_mp4)
        print(f"==> Done: {out_mp4}")
        print(f"    Duration : {actual_dur:.2f}s ({style['width']}x{style['height']} @ {fps}fps)")
        print(f"    Size     : {size_mb:.2f} MB")
        print(f"    TTS      : {', '.join(sorted(used_backends)) or 'none'}")
        if final_stats:
            print(f"    Loudness : {final_stats['input_i']} LUFS (TP {final_stats['input_tp']} dBTP, LRA {final_stats['input_lra']})")
        if keep_temp:
            kept = out_mp4.parent / f".tmp_{out_mp4.stem}"
            if kept.exists():
                shutil.rmtree(kept)
            shutil.copytree(temp_dir, kept)
            print(f"    Temp kept: {kept}")
        return out_mp4
    finally:
        tmp_ctx.cleanup()


def main(argv: Optional[list[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Build a consistent StudySetu Instagram Reel (1080x1920, 30fps MP4) from a JSON spec.",
    )
    parser.add_argument("spec", type=Path, help="Path to reel JSON file (e.g. reels/studysetu_intro.json)")
    parser.add_argument("-o", "--output", type=Path, default=None, help="Override output MP4 path")
    parser.add_argument(
        "--tts",
        choices=["auto", "edge", "gtts", "espeak", "none"],
        default=None,
        help="Override TTS backend (default: from JSON or 'auto')",
    )
    parser.add_argument("--voice", default=None, help="Override edge-tts voice (e.g. hi-IN-SwaraNeural)")
    parser.add_argument("--rate", default=None, help="Override edge-tts speech rate (e.g. +16%%)")
    parser.add_argument("--no-audio", action="store_true", help="Skip TTS and background music (silent video)")
    parser.add_argument("--no-cache", action="store_true", help="Disable TTS audio caching")
    parser.add_argument("--keep-temp", action="store_true", help="Keep intermediate files for debugging")
    parser.add_argument("--dry-run", action="store_true", help="Validate JSON and asset paths without rendering")
    args = parser.parse_args(argv)

    try:
        build_reel(
            spec_path=args.spec.resolve(),
            output_override=args.output,
            tts_override=args.tts,
            voice_override=args.voice,
            rate_override=args.rate,
            no_audio=args.no_audio,
            use_cache=not args.no_cache,
            keep_temp=args.keep_temp,
            dry_run=args.dry_run,
        )
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
