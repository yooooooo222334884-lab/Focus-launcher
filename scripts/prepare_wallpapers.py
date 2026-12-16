#!/usr/bin/env python3
"""Download and prepare the ten openly licensed portrait wallpapers for Focus Launcher."""
from io import BytesIO
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.parse import urlsplit, urlunsplit
from PIL import Image, ImageOps
import time

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app" / "src" / "main" / "assets" / "wallpapers"
OUT.mkdir(parents=True, exist_ok=True)

SOURCES = [
    {
        "title": "Waterfall in the Forest of Bergisches Land",
        "filename": "Wasserfall_im_Naturpark_Bergisches_Land.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/9/95/Wasserfall_im_Naturpark_Bergisches_Land.jpg",
        "author": "Elisabeth Schittenhelm",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Wasserfall_im_Naturpark_Bergisches_Land.jpg",
    },
    {
        "title": "Waterfall in El Yunque National Forest",
        "filename": "Waterfall_in_El_Yunque_National_Forest.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/6/69/Waterfall_in_El_Yunque_National_Forest.jpg",
        "author": "Jami430",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Waterfall_in_El_Yunque_National_Forest.jpg",
    },
    {
        "title": "Peace and quiet in the forest",
        "filename": "Peace_and_quiet_in_the_forest.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ad/Peace_and_quiet_in_the_forest.jpg",
        "author": "Lauwz The Kiwistralian",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Peace_and_quiet_in_the_forest.jpg",
    },
    {
        "title": "Waterfall in Kanneliya Rain Forest",
        "filename": "Waterfall_in_kanneliya.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ac/Waterfall_in_kanneliya.jpg",
        "author": "Leeno2001",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Waterfall_in_kanneliya.jpg",
    },
    {
        "title": "Njupeskär Waterfall",
        "filename": "Njupeskar_Waterfall.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/6/6e/Njupesk%C3%A4r_Waterfall.jpg",
        "author": "Niklasmagnussonstockholm",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Njupesk%C3%A4r_Waterfall.jpg",
    },
    {
        "title": "Waterfall at the Plant Conservatory, Gangtok",
        "filename": "Gangtok_Conservatory_Waterfall.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/f/f1/The_unnamed_waterfall_inside_the_Plant_Conservatory_in_Bulbullay%2C_Gangtok_02.jpg",
        "author": "Pinakpani",
        "license": "CC BY 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:The_unnamed_waterfall_inside_the_Plant_Conservatory_in_Bulbullay,_Gangtok_02.jpg",
    },
    {
        "title": "Bakthang Falls near Gangtok, Sikkim",
        "filename": "Bakthang_Falls_near_Gangtok_Sikkim.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/6/60/Bakthang_Falls_near_Gangtok%2C_Sikkim_01.jpg",
        "author": "Pinakpani",
        "license": "CC BY 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Bakthang_Falls_near_Gangtok,_Sikkim_01.jpg",
    },
    {
        "title": "Lhasa Waterfall near Gangtok",
        "filename": "Lhasa_Waterfall_near_Gangtok.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/5/59/Lhasa_Waterfall_near_Gangtok_05.jpg",
        "author": "Pinakpani",
        "license": "CC BY 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Lhasa_Waterfall_near_Gangtok_05.jpg",
    },
    {
        "title": "Paradise Falls, Alpine National Park",
        "filename": "Paradise_Falls_Alpine_National_Park.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/b/bc/Paradise_Falls_%28Waterfall%29.jpg",
        "author": "Lukem99",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Paradise_Falls_(Waterfall).jpg",
    },
    {
        "title": "Buruwisan Falls",
        "filename": "Buruwisan_Falls.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/c/c6/Buruwisan_Falls.jpg",
        "author": "Dionisia.besas",
        "license": "CC BY-SA 4.0",
        "page": "https://commons.wikimedia.org/wiki/File:Buruwisan_Falls.jpg",
    },
]

TARGET = (2160, 4680)  # portrait 19.5:9, for the Vivo S1 display ratio
CREDITS = [
    "FOCUS LAUNCHER - WALLPAPER CREDITS",
    "The photos below are from Wikimedia Commons. They are included with attribution.",
    "Each image is center-cropped and resized to 2160 x 4680 pixels for a phone wallpaper.",
    "Images marked CC BY-SA 4.0 are distributed here under CC BY-SA 4.0 after cropping/resizing.",
    "Images marked CC BY 4.0 are distributed here under CC BY 4.0 after cropping/resizing.",
    "",
]

def thumbnail_url(original_url: str) -> str:
    parts = urlsplit(original_url)
    prefix, filename = parts.path.rsplit("/", 1)
    prefix = prefix.replace("/commons/", "/commons/thumb/", 1)
    thumb_path = prefix + "/" + filename + "/3840px-" + filename
    return urlunsplit((parts.scheme, parts.netloc, thumb_path, "", ""))

def download(url: str, path: Path) -> None:
    request = Request(url, headers={"User-Agent": "FocusLauncherBuild/0.3 (attribution included in bundled credits; github.com/yooooooo222334884-lab/Focus-launcher)"})
    last_error = None
    for attempt in range(3):
        try:
            with urlopen(request, timeout=180) as response, path.open("wb") as target:
                while True:
                    chunk = response.read(1024 * 1024)
                    if not chunk:
                        break
                    target.write(chunk)
            if path.stat().st_size < 100_000:
                raise RuntimeError(f"Downloaded file is unexpectedly small: {path}")
            time.sleep(6)  # polite spacing between Wikimedia requests
            return
        except Exception as exc:
            last_error = exc
            path.unlink(missing_ok=True)
            if attempt < 2:
                # Wikimedia may temporarily return 429; back off before retrying.
                retry_after = 30 * (attempt + 1) if getattr(exc, "code", None) == 429 else 5 * (attempt + 1)
                time.sleep(retry_after)
    raise RuntimeError(f"Could not download {url}: {last_error}")

def prepare(source: dict, index: int) -> str:
    temp = OUT / ("source_" + str(index).zfill(2) + ".jpg")
    output_name = "wallpaper_" + str(index).zfill(2) + ".jpg"
    output = OUT / output_name
    if not output.exists():
        print(f"Downloading {index}/10: {source['title']}", flush=True)
        download(thumbnail_url(source["url"]), temp)
        with Image.open(temp) as opened:
            image = ImageOps.exif_transpose(opened).convert("RGB")
            if image.width < 3800 or image.height < 5600:
                raise RuntimeError(f"Unexpected resolution for {source['title']}: {image.size}")
            target_ratio = TARGET[0] / TARGET[1]
            width, height = image.size
            current_ratio = width / height
            if current_ratio > target_ratio:
                crop_width = int(height * target_ratio)
                left = (width - crop_width) // 2
                image = image.crop((left, 0, left + crop_width, height))
            else:
                crop_height = int(width / target_ratio)
                top = (height - crop_height) // 2
                image = image.crop((0, top, width, top + crop_height))
            image = image.resize(TARGET, Image.Resampling.LANCZOS)
            image.save(output, "JPEG", quality=97, subsampling=0, optimize=True, progressive=True)
        temp.unlink(missing_ok=True)
    size_mb = output.stat().st_size / (1024 * 1024)
    print(f"Prepared {output_name}: {TARGET[0]}x{TARGET[1]}, {size_mb:.2f} MB", flush=True)
    return output_name

gallery_cards = []
for index, source in enumerate(SOURCES, start=1):
    filename = prepare(source, index)
    CREDITS.extend([
        f"{index:02d}. {source['title']}",
        f"Creator: {source['author']}",
        f"Licence: {source['license']} ({'https://creativecommons.org/licenses/by/4.0/' if source['license'] == 'CC BY 4.0' else 'https://creativecommons.org/licenses/by-sa/4.0/'})",
        f"Original file page: {source['page']}",
        "Changes: center-cropped and resized to 2160 x 4680 pixels.",
        "",
    ])
    gallery_cards.append(f"""
      <article class="card">
        <img src="{filename}" alt="{source['title']}" loading="lazy">
        <div class="meta">
          <b>{index:02d}. {source['title']}</b>
          <small>Photo: {source['author']} · {source['license']}</small>
          <button onclick="Focus.applyWallpaper('{filename}')">Set as home wallpaper</button>
          <a href="{source['page']}" target="_blank">Source and licence</a>
        </div>
      </article>
    """)

html = """<!doctype html>
<html lang="en"><head><meta name="viewport" content="width=device-width, initial-scale=1">
<meta charset="utf-8"><title>Focus Launcher Wallpapers</title>
<style>
*{box-sizing:border-box}body{margin:0;padding:12px;background:#f5f8fc;color:#142234;font:14px system-ui,Arial}
.intro{padding:12px;background:#fff;border-radius:14px;margin-bottom:12px;line-height:1.5}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.card{background:#fff;border-radius:14px;overflow:hidden;box-shadow:0 2px 12px #102d5512}
img{display:block;width:100%;aspect-ratio:9/19.5;object-fit:cover;background:#dce4ee}
.meta{padding:9px;display:flex;flex-direction:column;gap:7px}
b{font-size:12px;line-height:1.35}
small{font-size:10px;color:#617188;line-height:1.4}
button{border:0;border-radius:9px;background:#276ef1;color:white;padding:10px 6px;font-weight:600;font-size:11px}
a{font-size:10px;color:#276ef1;overflow-wrap:anywhere}
footer{margin:14px 0;padding:12px;background:#fff;border-radius:12px;font-size:11px;color:#617188;line-height:1.5}
</style></head><body>
<div class="intro"><b>10 wallpapers · 2160 × 4680</b><br>Included in this app. Choose one and tap “Set as home wallpaper”. They work offline.</div>
<div class="grid">""" + "".join(gallery_cards) + """</div>
<footer>All creators and source licences are credited below in WALLPAPER_CREDITS.txt in the project. Each image is cropped/resized from its original Wikimedia Commons file.</footer>
</body></html>"""
(OUT / "gallery.html").write_text(html, encoding="utf-8")
(OUT / "WALLPAPER_CREDITS.txt").write_text("\n".join(CREDITS), encoding="utf-8")
total = sum((OUT / ("wallpaper_" + str(i).zfill(2) + ".jpg")).stat().st_size for i in range(1, 11))
print(f"Prepared all 10 wallpapers. Total JPEG payload: {total / (1024 * 1024):.2f} MB", flush=True)
