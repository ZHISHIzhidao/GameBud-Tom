from PIL import Image, ImageDraw
import os, math

S = 4  # supersample
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "res")

def draw_icon(px):
    n = px * S
    k = n / 108.0
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # 圆角方形背景（扁平纯色）
    r = int(n * 0.22)
    d.rounded_rectangle([0, 0, n - 1, n - 1], radius=r, fill=(164, 223, 36, 255))
    def P(x, y): return (x * k, y * k)
    def poly(pts, fill): d.polygon([P(x, y) for x, y in pts], fill=fill)
    GRAY = (140, 140, 160, 255); PINK = (255, 108, 125, 255); MUZ = (171, 171, 190, 255)
    DARK = (14, 27, 51, 255); CYAN = (55, 220, 255, 255); WHITE = (255, 255, 255, 255)
    NOSE = (255, 107, 120, 255); BROW = (238, 240, 247, 255); MOUTH = (74, 74, 96, 255)
    # 耳朵
    poly([(31, 48), (21.5, 30.5), (24.5, 27.5), (46, 35.5)], GRAY)
    poly([(77, 48), (86.5, 30.5), (83.5, 27.5), (62, 35.5)], GRAY)
    poly([(33.5, 45), (26.5, 32), (28.5, 30.3), (44, 36)], PINK)
    poly([(74.5, 45), (81.5, 32), (79.5, 30.3), (64, 36)], PINK)
    # 头
    d.ellipse([24 * k, 33 * k, 84 * k, 82 * k], fill=GRAY)
    # 口鼻区
    d.ellipse([39 * k, 58.8 * k, 69 * k, 75.2 * k], fill=MUZ)
    # 眉毛（旋转矩形）
    def brow(cx, cy, angle):
        w, h = 15.6, 5.6
        layer = Image.new("RGBA", (int(w * k * 2), int(h * k * 2)), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer)
        ld.rounded_rectangle([0.2 * k, 0.2 * k, (w - 0.2) * k, (h - 0.2) * k], radius=int(2.8 * k), fill=BROW)
        layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
        img.alpha_composite(layer, (int(cx * k - layer.width / 2), int(cy * k - layer.height / 2)))
    brow(42, 45, 12); brow(66, 45, -12)
    # 眼睛
    for cx in (41, 67):
        d.ellipse([(cx - 9) * k, 48 * k, (cx + 9) * k, 66 * k], fill=DARK)
        d.ellipse([(cx - 6.2) * k, 50.8 * k, (cx + 6.2) * k, 63.2 * k], outline=CYAN, width=max(1, int(2 * k)))
        d.ellipse([(cx - 3.7) * k, 53.6 * k, (cx - 0.3) * k, 57.0 * k], fill=WHITE)
    # 鼻子
    d.polygon([P(47.5, 64), P(54, 62.2), P(60.5, 64), P(54, 70.6)], fill=NOSE)
    # 微笑弧线
    pts = []
    for i in range(41):
        t = i / 40.0
        x = (1 - t) ** 2 * 43 + 2 * (1 - t) * t * 54 + t * t * 65
        y = (1 - t) ** 2 * 69.5 + 2 * (1 - t) * t * 78.5 + t * t * 69.5
        pts.append((x * k, y * k))
    d.line(pts, fill=MOUTH, width=max(1, int(2 * k)), joint="curve")
    return img.resize((px, px), Image.LANCZOS)

for dpi, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
    out = os.path.join(RES, "mipmap-" + dpi, "ic_launcher.png")
    ic = draw_icon(px)
    ic.save(out)
    ic.save(os.path.join(RES, "mipmap-" + dpi, "ic_launcher_round.png"))
    print(out, ic.size)
