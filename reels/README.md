# StudySetu Reels Generator

Create consistent **1080×1920, 30 fps (~20s)** Instagram Reels in the official StudySetu teal style by editing a JSON file and running [`make_reel.py`](make_reel.py).

For visual rules, palette hex codes, safe zones, and the full schema, see [`REELS_SPEC.md`](../REELS_SPEC.md).

---

## 1. Prerequisites

- **Python 3.10+**
- **FFmpeg & ffprobe** (with `libx264`, `aac`, `xfade`, `acrossfade`, `loudnorm`)
- **Fonts:** `fonts-inter` and `fonts-noto-core` (for `Inter Display` + `Noto Sans Devanagari`)
- **Python packages:** `Pillow`, `edge-tts` *(recommended)*, `gTTS` *(optional fallback)*

Ubuntu / Debian quick install:
```bash
sudo apt-get update && sudo apt-get install -y ffmpeg fonts-inter fonts-noto-core
pip install pillow edge-tts gTTS
```

---

## 2. Quick Start (Make a Reel in 2 Steps)

1. **Copy the starter JSON** and edit your slides, headlines, and Hindi voice lines:
   ```bash
   cp reels/studysetu_intro.json reels/my_feature.json
   ```
2. **Run the generator:**
   ```bash
   python3 reels/make_reel.py reels/my_feature.json
   ```

The finished MP4 is saved to `reels/out/my_feature.mp4` (or the `"output"` path in your JSON), complete with:
- Clean `#F4F8F7` teal-tinted paper canvas + `"StudySetu"` brand chip
- Bold uppercase headlines + optional category tag + subtle progress bar + bold teal slide counter (`1/6`)
- Smooth Ken Burns zoom motion per slide (`1.00 ↔ 1.07`)
- `0.3s` fade crossfades (video + equal-power audio)
- Hindi TTS voiceover per slide (cached in `reels/.cache/tts/`)
- Two-pass EBU R128 loudness normalization (`-14.0 LUFS`, `-1.0 dBTP`)

---

## 3. Making a New Reel (JSON Guide)

Drop your screenshots into `reels/assets/` (or reference any path relative to the JSON file), then edit `reels/<name>.json`:

```json
{
  "name": "my_feature",
  "output": "out/my_feature.mp4",
  "slides": [
    {
      "image": "assets/attendance.png",
      "headline": "Attendance 75%\nse neeche?",
      "tag": "Attendance",
      "voice": "अटेंडेंस पचहत्तर परसेंट से नीचे जा रही है?"
    },
    {
      "layout": "cta",
      "headline": "College ke liye\nfree app",
      "tag": "Download",
      "cta_text": "Free download\nlink bio me",
      "cta_url": "github.com/Ankitkansal2008/android-app/releases",
      "voice": "StudySetu बिल्कुल फ्री है, लिंक बायो में है।"
    }
  ]
}
```

### Handy per-slide options
| Key | Default | Notes |
| --- | --- | --- |
| `image` | *(required unless `layout: "cta"`)* | PNG/JPG screenshot path |
| `headline` | `""` | Uppercased automatically for Latin/Hinglish; supports `\n` |
| `tag` | `""` | Optional secondary pill next to `"StudySetu"` brand chip |
| `subline` | `""` | Optional short subtitle beneath the headline |
| `voice` | `""` | Hindi voiceover text (Devanagari recommended for best TTS) |
| `voice_file` | `null` | Use your own recorded `.mp3`/`.wav` instead of TTS |
| `duration` | *auto* | Override duration in seconds (auto-fits voiceover otherwise) |
| `zoom` | `"auto"` | `"in"`, `"out"`, `"none"`, or `"auto"` (alternates in/out) |
| `fit` | `"card"` | `"card"` (rounded phone frame), `"contain"`, or `"cover"` (full-bleed) |

---

## 4. Cutting in Google Flow Video Clips

Export clips from **Google Flow** as `.mp4` (ideally `9:16`), save them in `reels/assets/`, and add a `clips` array to your JSON (see [`with_flow_clip.example.json`](with_flow_clip.example.json)):

```json
"clips": [
  {
    "video": "assets/flow_hook.mp4",
    "position": "intro",
    "trim_start": 0.0,
    "duration": 2.8,
    "fit": "cover",
    "headline": "Exam week\nstress?",
    "voice": "एग्ज़ाम वीक का स्ट्रेस अब खत्म।",
    "audio_mode": "mute",
    "overlay": true
  },
  {
    "video": "assets/flow_broll.mp4",
    "after_slide": 2,
    "trim_start": 0.5,
    "trim_end": 3.5,
    "fit": "contain_blur",
    "audio_mode": "mix",
    "clip_volume": 0.25,
    "overlay": true
  }
]
```

- **Placement:** `"position": "intro"`, `"position": "outro"`, `"after_slide": N`, or `"before_slide": N` (1-based). You can also put a clip directly inside `slides[]` with `"type": "clip"`.
- **Framing:** `"cover"` fills `1080×1920` (best for 9:16 clips); `"contain_blur"` keeps landscape/square clips uncropped over a blurred background.
- **Audio:** `"mute"` (cleanest under Hindi narration), `"keep"` (keeps clip audio), or `"mix"` (ducks clip audio beneath narration using `clip_volume`).

---

## 5. Useful CLI Flags

```bash
# Validate JSON & asset paths without rendering
python3 reels/make_reel.py reels/studysetu_intro.json --dry-run

# Override output file path
python3 reels/make_reel.py reels/studysetu_intro.json -o /tmp/test.mp4

# Switch Hindi voice (female: hi-IN-SwaraNeural, male: hi-IN-MadhurNeural)
python3 reels/make_reel.py reels/studysetu_intro.json --voice hi-IN-SwaraNeural --rate "+18%"

# Use offline/fallback TTS or render silently
python3 reels/make_reel.py reels/studysetu_intro.json --tts gtts
python3 reels/make_reel.py reels/studysetu_intro.json --no-audio

# Force regenerate TTS audio (ignore cache)
python3 reels/make_reel.py reels/studysetu_intro.json --no-cache
```

---

## 6. Folder Layout

```text
reels/
├── make_reel.py                  # Reusable reel generator script
├── README.md                     # This guide
├── studysetu_intro.json          # Ready-to-run 6-slide intro reel
├── with_flow_clip.example.json   # Example JSON showing Google Flow clips
├── assets/                       # Phone screenshots & Flow video clips
├── .cache/tts/                   # Cached TTS audio (gitignored)
└── out/                          # Rendered MP4 outputs (gitignored)
```

---

## 7. Troubleshooting

- **`Command failed ... libx264` / `ffmpeg not found`:** Install FFmpeg (`sudo apt-get install ffmpeg`).
- **Devanagari headline looks boxy:** Install `fonts-noto-core` so `NotoSansDevanagari-Bold.ttf` is available.
- **Reel runs longer than ~20s:** Shorten voice lines to 5–8 words per slide or bump `"rate"` in `"audio"` (e.g. `"+24%"`).
- **Flow clip cuts off abruptly:** Make sure `duration <= (trim_end - trim_start) / speed` and keep clips 2–4s long.
- **First TTS call fails offline:** Pass `--tts espeak` (if `espeak-ng` is installed) or `--no-audio`, or supply `"voice_file"` per slide.
