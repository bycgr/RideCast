from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw

SRC = Path(r"C:\Users\lalala\.cursor\projects\d-person-code-CarWithin\assets\ridecast-logo.jpg")
RES = Path(r"d:\person\code\CarWithin\android\app\src\main\res")
BRAND = Path(r"d:\person\code\CarWithin\android\branding")


def make_round(square: Image.Image) -> Image.Image:
    size = square.size[0]
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(square, (0, 0), mask)
    return out


def main() -> None:
    BRAND.mkdir(parents=True, exist_ok=True)
    img = Image.open(SRC).convert("RGBA")
    w, h = img.size
    corners = [
        img.getpixel((8, 8)),
        img.getpixel((w - 9, 8)),
        img.getpixel((8, h - 9)),
        img.getpixel((w - 9, h - 9)),
    ]
    avg = tuple(sum(c[i] for c in corners) // 4 for i in range(3))
    bg_hex = "#{:02X}{:02X}{:02X}".format(*avg)
    print(f"bg={bg_hex} size={w}x{h}")

    master = img.convert("RGBA")
    master.save(BRAND / "ridecast-logo.png", optimize=True)
    master.convert("RGB").save(BRAND / "ridecast-logo.jpg", quality=95)

    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    master.save(nodpi / "ridecast_launcher_art.png", optimize=True)

    # Adaptive foreground canvas: 108dp @ xxxhdpi = 432px.
    # Keep content inside ~72% so round/squircle masks don't clip the gauge.
    fg_size = 432
    safe = int(fg_size * 0.72)
    fg_canvas = Image.new("RGBA", (fg_size, fg_size), (0, 0, 0, 0))
    scaled = master.resize((safe, safe), Image.Resampling.LANCZOS)
    ox = (fg_size - safe) // 2
    oy = (fg_size - safe) // 2
    fg_canvas.paste(scaled, (ox, oy), scaled)
    (RES / "drawable").mkdir(parents=True, exist_ok=True)
    fg_canvas.save(RES / "drawable" / "ridecast_launcher_fg.png", optimize=True)

    legacy = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, size in legacy.items():
        d = RES / folder
        d.mkdir(parents=True, exist_ok=True)
        sq = master.resize((size, size), Image.Resampling.LANCZOS)
        sq.save(d / "ic_launcher.webp", "WEBP", quality=92, method=6)
        make_round(sq).save(d / "ic_launcher_round.webp", "WEBP", quality=92, method=6)
        print(f"{folder} {size} ok")

    colors = RES / "values" / "ridecast_launcher.xml"
    colors.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<resources>\n"
        f'    <color name="ridecast_launcher_background">{bg_hex}</color>\n'
        "</resources>\n",
        encoding="utf-8",
    )
    print(f"wrote {colors}")


if __name__ == "__main__":
    main()
