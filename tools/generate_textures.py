#!/usr/bin/env python3
"""
Gerador procedural das texturas do jogo "Estacao JEFLI: Blackout Orbital".
Requer: pip install pillow numpy
Uso:    python3 tools/generate_textures.py
Saida:  assets/textures/*.png

Paredes em 3 estagios de energia (sem energia / reserva / energia plena) x 4 orientacoes,
paredes interativas (painel, brecha, terminal), eclusa, Nucleo de Energia (4 estagios) e itens.
"""
import math, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets", "textures")
os.makedirs(OUT_DIR, exist_ok=True)

S = 512          # resolucao interna das paredes (supersample 2x)
FINAL = 256      # resolucao final das paredes


def font(size):
    for name in ("DejaVuSans-Bold.ttf", "Arial Bold.ttf", "arialbd.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    return ImageFont.load_default()


def noise(w, h, cell, seed):
    rs = np.random.RandomState(seed)
    g = rs.rand(max(2, h // cell), max(2, w // cell)).astype(np.float32)
    im = Image.fromarray((g * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)
    return np.asarray(im).astype(np.float32) / 255.0


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))


def vgrad(w, h, top, bottom):
    arr = np.zeros((h, w, 3), np.float32)
    for y in range(h):
        arr[y, :, :] = lerp(top, bottom, y / max(1, h - 1))
    return arr


def to_img(arr):
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")


# --------------------------------------------------------------------------
# Paredes: cortina de vidro contemporanea (montantes finos, vidro limpo, LED discreto)
# Desenhadas em 512 px (supersample 2x) e reduzidas para 256 px.
# --------------------------------------------------------------------------
def brushed(w, h, seed, amp=0.05):
    """Granulado vertical de aluminio escovado (multiplicador em torno de 1.0)."""
    rs = np.random.RandomState(seed)
    col = np.repeat(rs.rand(1, w).astype(np.float32), h, axis=0)
    fine = rs.rand(h, w).astype(np.float32) * 0.35
    return 1.0 + amp * ((col * 0.8 + fine) - 0.55)


def blur_rgba(layer, radius):
    """Desfoque de camada RGBA com alfa pre-multiplicado (sem halo escuro nas bordas)."""
    a = np.asarray(layer).astype(np.float32)
    al = a[:, :, 3:4] / 255.0
    chans = [a[:, :, 0] * al[:, :, 0], a[:, :, 1] * al[:, :, 0], a[:, :, 2] * al[:, :, 0], a[:, :, 3]]
    out = [np.asarray(Image.fromarray(np.clip(c, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(radius))).astype(np.float32)
           for c in chans]
    alpha = out[3]
    safe = np.maximum(alpha, 1.0) / 255.0
    rgb = np.stack([np.clip(out[i] / safe, 0, 255) for i in range(3)], axis=2)
    res = np.concatenate([rgb, alpha[:, :, None]], axis=2)
    return Image.fromarray(res.astype(np.uint8), "RGBA")


def comp(img, layer):
    """Compoe uma camada RGBA sobre uma imagem RGB e devolve RGB (desenhar em RGB mistura o alfa de verdade)."""
    out = img.convert("RGBA")
    out.alpha_composite(layer)
    return out.convert("RGB")


def brushed(w, h, seed, amp=0.05):
    """Granulado vertical de metal escovado (multiplicador em torno de 1.0)."""
    rs = np.random.RandomState(seed)
    col = np.repeat(rs.rand(1, w).astype(np.float32), h, axis=0)
    fine = rs.rand(h, w).astype(np.float32) * 0.35
    return 1.0 + amp * ((col * 0.8 + fine) - 0.55)


def blur_rgba(layer, radius):
    """Desfoque de camada RGBA com alfa pre-multiplicado (sem halo escuro nas bordas)."""
    a = np.asarray(layer).astype(np.float32)
    al = a[:, :, 3:4] / 255.0
    chans = [a[:, :, 0] * al[:, :, 0], a[:, :, 1] * al[:, :, 0], a[:, :, 2] * al[:, :, 0], a[:, :, 3]]
    out = [np.asarray(Image.fromarray(np.clip(c, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(radius))).astype(np.float32)
           for c in chans]
    alpha = out[3]
    safe = np.maximum(alpha, 1.0) / 255.0
    rgb = np.stack([np.clip(out[i] / safe, 0, 255) for i in range(3)], axis=2)
    return Image.fromarray(np.concatenate([rgb, alpha[:, :, None]], axis=2).astype(np.uint8), "RGBA")


def comp(img, layer):
    """Compoe uma camada RGBA sobre uma imagem RGB e devolve RGB (desenhar em RGB mistura o alfa de verdade)."""
    out = img.convert("RGBA")
    out.alpha_composite(layer)
    return out.convert("RGB")


def glow_layer(size, draw_fn, radius):
    """Camada de brilho: desenha formas coloridas e desfoca (para neon/LED)."""
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(layer))
    return blur_rgba(layer, radius)


# --------------------------------------------------------------------------
# Paredes da Estacao JEFLI: modulos de casco brancos/cinza com neon.
# Estado 0 = sem energia (escuro, emergencia vermelha) | 1 = reserva (ambar) | 2 = energia plena (branco + ciano)
# Desenhadas em 512 px e reduzidas para 256 px.
# --------------------------------------------------------------------------
BASEP = {0: (48, 54, 64), 1: (124, 128, 138), 2: (228, 234, 242)}
KICK = {0: (30, 34, 42), 1: (72, 76, 86), 2: (150, 158, 172)}
LEDC = {0: (150, 34, 34), 1: (255, 176, 56), 2: (96, 232, 255)}
GLOWA = {0: 0, 1: 110, 2: 170}
ORIENT = {  # letra, tom, semente, tipo de abertura
    "N": ("N", (0.97, 1.00, 1.04), 11, "view"),
    "S": ("S", (1.03, 1.00, 0.97), 23, "vent"),
    "W": ("O", (1.00, 1.03, 0.98), 37, "port"),
    "E": ("L", (1.04, 1.00, 0.96), 51, "slits"),
}
Y_LED = (394, 404)          # faixa de neon (acima do rodape)
Y_KICK = 420                # inicio do rodape


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)


def wall_shell(state, seed):
    """Casco base: painel escovado, junta do modulo, conduto no topo e rodape escuro. Retorna imagem RGB."""
    base = np.zeros((S, S, 3), np.float32)
    base[:] = BASEP[state]
    base *= np.linspace(1.06, 0.94, S)[:, None, None]
    base *= brushed(S, S, seed, 0.04)[:, :, None]
    img = to_img(base)
    d = ImageDraw.Draw(img, "RGBA")
    dark, light = shade(BASEP[state], 0.55), shade(BASEP[state], 1.12)
    # junta do modulo (da leitura ao ritmo da fachada)
    d.rectangle([0, 0, S - 1, S - 1], outline=dark + (255,), width=4)
    d.rectangle([4, 4, S - 5, S - 5], outline=light + (110,), width=2)
    # conduto no topo
    d.rounded_rectangle([26, 30, S - 26, 52], radius=11, fill=shade(BASEP[state], 0.62) + (255,))
    d.line([(34, 37), (S - 34, 37)], fill=light + (170,), width=3)
    # parafusos discretos nos cantos
    for (x, y) in [(22, 74), (S - 22, 74), (22, Y_KICK - 14), (S - 22, Y_KICK - 14)]:
        d.ellipse([x - 5, y - 5, x + 5, y + 5], fill=dark + (255,))
        d.ellipse([x - 3, y - 4, x + 1, y], fill=light + (150,))
    # rodape escuro
    kick = to_img(vgrad(S, S - Y_KICK, shade(KICK[state], 1.15), shade(KICK[state], 0.85)) * brushed(S, S - Y_KICK, seed + 3, 0.05)[:, :, None])
    img.paste(kick, (0, Y_KICK))
    d = ImageDraw.Draw(img, "RGBA")
    d.line([(0, Y_KICK), (S, Y_KICK)], fill=(255, 255, 255, 70), width=3)
    d.line([(0, Y_KICK + 3), (S, Y_KICK + 3)], fill=(0, 0, 0, 90), width=2)
    return img


def led_strip(img, box, state, extra=1.0):
    """Faixa de neon com brilho (apagada/vermelha no estado 0)."""
    color = LEDC[state]
    ga = int(GLOWA[state] * extra)
    if ga > 0:
        x0, y0, x1, y1 = box
        img = comp(img, glow_layer(img.size, lambda g: g.rounded_rectangle([x0 - 4, y0 - 4, x1 + 4, y1 + 4], radius=10, fill=color + (ga,)), 10))
    d = ImageDraw.Draw(img, "RGBA")
    d.rounded_rectangle(box, radius=(box[3] - box[1]) // 2, fill=color + ((255,) if state else (190,)))
    if state == 2:   # luz derramando sobre o painel
        x0, y0, x1, y1 = box
        img = comp(img, glow_layer(img.size, lambda g: g.rectangle([x0, y0 - 70, x1, y0 - 4], fill=color + (46,)), 22))
    return img


def space_view(w, h, seed, state):
    """Vista do espaco para as janelas: estrelas e o limbo de um planeta."""
    rs = random.Random(seed)
    im = to_img(vgrad(w, h, (4, 8, 22), (10, 22, 50)))
    d = ImageDraw.Draw(im, "RGBA")
    cx, cy, r = int(w * (0.55 + 0.3 * rs.random())), int(h * 1.45), int(h * 1.0)
    d.ellipse([cx - r - 10, cy - r - 10, cx + r + 10, cy + r + 10], fill=(110, 190, 255, 60))
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(24, 78, 156, 255))
    d.ellipse([cx - r + 24, cy - r + 6, cx + r - 70, cy - r + 70], fill=(70, 140, 210, 120))
    im = im.filter(ImageFilter.GaussianBlur(1.6))
    d = ImageDraw.Draw(im, "RGBA")
    for _ in range(max(10, w * h // 2200)):
        x, y = rs.randint(0, w - 1), rs.randint(0, int(h * 0.7))
        a = rs.randint(110, 255)
        rr = 1 if rs.random() < 0.8 else 2
        d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(255, 255, 255, a))
    if state == 0:     # reflexo da luz de emergencia no vidro
        d.rectangle([0, 0, w, h], fill=(200, 30, 30, 36))
    return im


def paste_view(img, box, shape, state, seed, radius=26):
    """Janela com moldura: shape = 'rrect' ou 'ellipse'."""
    x0, y0, x1, y1 = box
    bz = shade(KICK[state], 1.25)
    d = ImageDraw.Draw(img, "RGBA")
    pad = 14
    if shape == "ellipse":
        d.ellipse([x0 - pad, y0 - pad, x1 + pad, y1 + pad], fill=bz + (255,), outline=(0, 0, 0, 130), width=3)
    else:
        d.rounded_rectangle([x0 - pad, y0 - pad, x1 + pad, y1 + pad], radius=radius + pad, fill=bz + (255,), outline=(0, 0, 0, 130), width=3)
    w, h = x1 - x0, y1 - y0
    view = space_view(w, h, seed, state)
    mask = Image.new("L", (w, h), 0)
    md = ImageDraw.Draw(mask)
    if shape == "ellipse":
        md.ellipse([0, 0, w - 1, h - 1], fill=255)
    else:
        md.rounded_rectangle([0, 0, w - 1, h - 1], radius=radius, fill=255)
    img.paste(view, (x0, y0), mask)
    d = ImageDraw.Draw(img, "RGBA")
    # reflexo diagonal suave no vidro
    refl = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(refl).polygon([(w * 0.12, 0), (w * 0.38, 0), (w * 0.05, h), (-w * 0.2, h)], fill=(255, 255, 255, 34))
    refl = blur_rgba(refl, 6)
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    layer.paste(refl, (x0, y0), mask)
    return comp(img, layer)


def make_wall(state, orient):
    letter, tint, seed, kind = ORIENT[orient]
    rs = random.Random(seed * 10 + state)
    img = wall_shell(state, seed + state)

    if kind == "view":
        img = paste_view(img, (96, 100, 416, 256), "rrect", state, seed + 1, 30)
    elif kind == "port":
        img = paste_view(img, (160, 76, 352, 268), "ellipse", state, seed + 2)
    elif kind == "slits":
        img = paste_view(img, (122, 84, 214, 272), "rrect", state, seed + 3, 40)
        img = paste_view(img, (298, 84, 390, 272), "rrect", state, seed + 4, 40)
    else:   # grelha de ventilacao
        d = ImageDraw.Draw(img, "RGBA")
        d.rounded_rectangle([88, 92, 424, 262], radius=18, fill=shade(KICK[state], 1.25) + (255,), outline=(0, 0, 0, 130), width=3)
        d.rounded_rectangle([104, 106, 408, 248], radius=10, fill=(10, 14, 18, 255))
        for y in range(114, 244, 18):
            d.rounded_rectangle([112, y, 400, y + 9], radius=4, fill=shade(BASEP[state], 0.5) + (255,))
            d.line([(116, y + 1), (396, y + 1)], fill=(255, 255, 255, 40), width=1)
        c = LEDC[state]
        d.ellipse([392, 74, 408, 90], fill=c + (255,))

    # neon do modulo
    img = led_strip(img, (44, Y_LED[0], S - 44, Y_LED[1]), state)
    d = ImageDraw.Draw(img, "RGBA")

    if state == 0:     # sujeira leve e uma luz de emergencia
        smudge = Image.new("RGBA", img.size, (0, 0, 0, 0))
        sd = ImageDraw.Draw(smudge)
        for _ in range(7):
            x, y = rs.randint(30, S - 30), rs.randint(80, 400)
            sd.ellipse([x - 50, y - 24, x + 50, y + 24], fill=(0, 0, 0, 34))
        img = comp(img, blur_rgba(smudge, 14))
        img = comp(img, glow_layer(img.size, lambda g: g.ellipse([S - 52, 66, S - 30, 88], fill=(255, 40, 40, 210)), 8))
        d = ImageDraw.Draw(img, "RGBA")
        d.ellipse([S - 49, 69, S - 33, 85], fill=(255, 70, 60, 255))

    # placa de orientacao no rodape
    plate = [30, S - 62, 88, S - 28]
    d.rounded_rectangle(plate, radius=8, fill=(14, 18, 22, 225), outline=(255, 255, 255, 50), width=2)
    d.text(((plate[0] + plate[2]) // 2, (plate[1] + plate[3]) // 2 + 1), letter, font=font(26), fill=LEDC[state] + (255,), anchor="mm")
    d.line([(112, S - 45), (S - 34, S - 45)], fill=(0, 0, 0, 110), width=3)
    d.line([(112, S - 42), (S - 34, S - 42)], fill=(255, 255, 255, 34), width=1)

    arr = np.asarray(img).astype(np.float32) * np.array(tint, np.float32)[None, None, :]
    return to_img(arr).resize((FINAL, FINAL), Image.LANCZOS)


# --------------------------------------------------------------------------
# Paredes interativas
# --------------------------------------------------------------------------
def corner_brackets(d, box, color, ln=30, w=6):
    x0, y0, x1, y1 = box
    for (x, y, sx, sy) in ((x0, y0, 1, 1), (x1, y0, -1, 1), (x0, y1, 1, -1), (x1, y1, -1, -1)):
        d.line([(x, y), (x + sx * ln, y)], fill=color + (255,), width=w)
        d.line([(x, y), (x, y + sy * ln)], fill=color + (255,), width=w)


def make_panel(on):
    """Painel de energia: botao de power grande; vermelho/apagado ou ciano/online."""
    st = 2 if on else 0
    img = wall_shell(st, 91 + st)
    col = LEDC[st] if on else (255, 70, 60)
    cx, cy = S // 2, 200
    box = [118, 88, 394, 372]
    d = ImageDraw.Draw(img, "RGBA")
    d.rounded_rectangle([box[0] - 14, box[1] - 14, box[2] + 14, box[3] + 14], radius=40, fill=shade(KICK[st], 1.25) + (255,), outline=(0, 0, 0, 140), width=3)
    d.rounded_rectangle(box, radius=28, fill=(8, 12, 18, 255))
    img = comp(img, glow_layer(img.size, lambda g: g.ellipse([cx - 80, cy - 80, cx + 80, cy + 80], fill=col + ((150 if on else 210),)), 30))
    d = ImageDraw.Draw(img, "RGBA")
    d.arc([cx - 62, cy - 62, cx + 62, cy + 62], 310, 360, fill=col + (255,), width=14)
    d.arc([cx - 62, cy - 62, cx + 62, cy + 62], 0, 230, fill=col + (255,), width=14)
    d.line([(cx, cy - 84), (cx, cy - 16)], fill=col + (255,), width=14)
    for (x, y) in ((cx, cy - 84), (cx, cy - 16)):
        d.ellipse([x - 7, y - 7, x + 7, y + 7], fill=col + (255,))
    d.text((cx, 300), "ONLINE" if on else "SEM ENERGIA", font=font(28 if on else 24), fill=col + (255,), anchor="mm")
    d.rounded_rectangle([cx - 84, 326, cx + 84, 350], radius=12, fill=(24, 30, 38, 255), outline=(255, 255, 255, 40), width=2)
    kx = cx + 60 if on else cx - 60
    img = comp(img, glow_layer(img.size, lambda g: g.ellipse([kx - 22, 326, kx + 22, 350], fill=col + (200,)), 8))
    d = ImageDraw.Draw(img, "RGBA")
    d.ellipse([kx - 18, 328, kx + 18, 348], fill=col + (255,))
    corner_brackets(d, [box[0] - 26, box[1] - 26, box[2] + 26, box[3] + 26], col if on else (255, 196, 60))
    d.text((S // 2, S - 45), "PAINEL DE ENERGIA", font=font(22), fill=(255, 255, 255, 190), anchor="mm")
    return img.resize((FINAL, FINAL), Image.LANCZOS)


def jagged(cx, cy, rmin, rmax, n, rs):
    pts = []
    for i in range(n):
        a = 2 * math.pi * i / n
        r = rs.uniform(rmin, rmax)
        pts.append((cx + math.cos(a) * r * 1.15, cy + math.sin(a) * r))
    return pts


def make_breach(sealed):
    """Brecha no casco: rasgo irregular com o espaco atras e ar escapando; ou remendo soldado."""
    rs = random.Random(33 if not sealed else 34)
    img = wall_shell(1 if sealed else 0, 71 + int(sealed))
    cx, cy = S // 2, 226
    d = ImageDraw.Draw(img, "RGBA")
    if not sealed:
        # chamuscado ao redor
        img = comp(img, glow_layer(img.size, lambda g: g.ellipse([cx - 190, cy - 150, cx + 190, cy + 150], fill=(0, 0, 0, 120)), 26))
        d = ImageDraw.Draw(img, "RGBA")
        outer = jagged(cx, cy, 110, 150, 16, rs)
        d.polygon(outer, fill=(96, 102, 112, 255), outline=(20, 22, 26, 255))
        inner = jagged(cx, cy, 70, 112, 14, rs)
        d.polygon(inner, fill=(10, 12, 18, 255), outline=(180, 186, 196, 255))
        hole = Image.new("L", img.size, 0)
        ImageDraw.Draw(hole).polygon(inner, fill=255)
        sp = space_view(S, S, 90, 0)
        img.paste(sp, (0, 0), hole)
        d = ImageDraw.Draw(img, "RGBA")
        d.line(inner + [inner[0]], fill=(255, 150, 60, 200), width=4)           # borda aquecida
        # ar escapando
        wisps = Image.new("RGBA", img.size, (0, 0, 0, 0))
        wd = ImageDraw.Draw(wisps)
        for _ in range(14):
            y = rs.randint(cy - 60, cy + 60)
            x0 = cx + rs.randint(10, 60)
            wd.line([(x0, y), (x0 + rs.randint(80, 190), y + rs.randint(-40, 40))], fill=(235, 245, 255, rs.randint(50, 120)), width=rs.randint(3, 7))
        img = comp(img, blur_rgba(wisps, 5))
        # luz de alerta
        img = comp(img, glow_layer(img.size, lambda g: g.ellipse([S - 76, 66, S - 30, 112], fill=(255, 40, 40, 230)), 14))
        d = ImageDraw.Draw(img, "RGBA")
        d.ellipse([S - 66, 76, S - 40, 102], fill=(255, 90, 80, 255))
        label, lc = "BRECHA NO CASCO", (255, 110, 100)
    else:
        d.rounded_rectangle([104, 96, 408, 356], radius=22, fill=(150, 156, 168, 255), outline=(30, 34, 40, 255), width=5)
        d.rounded_rectangle([118, 110, 394, 342], radius=14, fill=(120, 126, 138, 255), outline=(255, 255, 255, 60), width=3)
        for (x, y) in [(132, 124), (380, 124), (132, 328), (380, 328), (256, 118), (256, 334), (126, 226), (386, 226)]:
            d.ellipse([x - 8, y - 8, x + 8, y + 8], fill=(60, 66, 76, 255))
            d.ellipse([x - 5, y - 6, x - 1, y - 2], fill=(220, 226, 236, 180))
        d.line([(150, 226), (362, 226)], fill=(30, 34, 40, 170), width=4)              # solda
        d.line([(256, 150), (256, 306)], fill=(30, 34, 40, 120), width=3)
        d.text((cx, 190), "SELADO", font=font(34), fill=(40, 46, 54, 255), anchor="mm")
        img = comp(img, glow_layer(img.size, lambda g: g.ellipse([S - 74, 66, S - 30, 110], fill=(70, 255, 150, 220)), 12))
        d = ImageDraw.Draw(img, "RGBA")
        d.ellipse([S - 64, 76, S - 40, 100], fill=(110, 255, 170, 255))
        label, lc = "CASCO INTEGRO", (110, 255, 170)
    d.text((S // 2, S - 45), label, font=font(24), fill=lc + (235,), anchor="mm")
    # listras de seguranca (topo)
    d.rectangle([60, 66, 400, 82], fill=(20, 22, 26, 255))
    for x in range(40, 420, 34):
        d.polygon([(x, 82), (x + 14, 82), (x + 30, 66), (x + 16, 66)], fill=(240, 176, 40, 235))
    return img.resize((FINAL, FINAL), Image.LANCZOS)


def make_screen():
    """Terminal de informacoes: oxigenio, energia e setores."""
    img = wall_shell(1, 55)
    d = ImageDraw.Draw(img, "RGBA")
    box = [96, 84, 416, 346]
    d.rounded_rectangle([box[0] - 14, box[1] - 14, box[2] + 14, box[3] + 14], radius=34, fill=shade(KICK[1], 1.3) + (255,), outline=(0, 0, 0, 140), width=3)
    d.rounded_rectangle(box, radius=22, fill=(6, 12, 22, 255))
    img = comp(img, glow_layer(img.size, lambda g: g.rounded_rectangle([box[0] + 6, box[1] + 6, box[2] - 6, box[3] - 6], radius=18, fill=(60, 190, 255, 70)), 24))
    d = ImageDraw.Draw(img, "RGBA")
    for y in range(box[1] + 6, box[3] - 4, 6):   # linhas de varredura
        d.line([(box[0] + 6, y), (box[2] - 6, y)], fill=(0, 0, 0, 40), width=1)
    cy = (90, 200, 255)
    d.text((box[0] + 24, box[1] + 28), "JEFLI // STATUS", font=font(22), fill=cy + (255,), anchor="lm")
    for i, (name, frac, col) in enumerate((("O2", 0.72, (110, 235, 255)), ("ENERGIA", 0.38, (255, 190, 70)))):
        y = box[1] + 78 + i * 52
        d.text((box[0] + 24, y), name, font=font(20), fill=(210, 230, 240, 255), anchor="lm")
        x0, x1 = box[0] + 130, box[2] - 24
        d.rounded_rectangle([x0, y - 10, x1, y + 10], radius=10, fill=(20, 30, 44, 255), outline=(255, 255, 255, 50), width=2)
        d.rounded_rectangle([x0, y - 10, x0 + int((x1 - x0) * frac), y + 10], radius=10, fill=col + (255,))
    for i, col in enumerate(((230, 80, 70), (255, 190, 70), (100, 230, 255))):
        x = box[0] + 40 + i * 66
        d.rounded_rectangle([x, box[1] + 186, x + 48, box[1] + 222], radius=8, fill=col + (230,))
    pts = [(box[0] + 24 + i * 30, box[3] - 24 - int(18 * (1 + math.sin(i * 0.9)) + 8 * (i % 3))) for i in range(10)]
    d.line(pts, fill=cy + (255,), width=4)
    d.text((S // 2, S - 45), "TERMINAL", font=font(24), fill=(255, 255, 255, 190), anchor="mm")
    return img.resize((FINAL, FINAL), Image.LANCZOS)


# --------------------------------------------------------------------------
# Porta / camara de pressurizacao: painel de grafite com anel de luz
# --------------------------------------------------------------------------
def make_door():
    rs = random.Random(5)
    top, bot = (66, 74, 80), (40, 46, 52)
    base = vgrad(S, S, top, bot) * brushed(S, S, 77, 0.06)[:, :, None]
    img = to_img(base)
    d = ImageDraw.Draw(img, "RGBA")

    # moldura de aluminio fina
    d.rectangle([0, 0, S - 1, S - 1], outline=(176, 184, 186, 255), width=12)
    d.rectangle([12, 12, S - 13, S - 13], outline=(22, 26, 28, 255), width=4)
    d.line([(12, 16), (S - 12, 16)], fill=(255, 255, 255, 50), width=2)

    # junta central dupla (porta de correr)
    cx, cy = S // 2, S // 2
    d.rectangle([cx - 4, 22, cx + 4, S - 22], fill=(12, 16, 18, 255))
    d.line([(cx - 5, 22), (cx - 5, S - 22)], fill=(255, 255, 255, 46), width=1)
    d.line([(cx + 5, 22), (cx + 5, S - 22)], fill=(255, 255, 255, 46), width=1)

    # faixas de seguranca finas (listras ambar discretas)
    for y0, y1 in ((34, 54), (S - 54, S - 34)):
        d.rectangle([30, y0, S - 30, y1], fill=(22, 26, 28, 255))
        for x in range(10, S, 34):
            d.polygon([(x, y1), (x + 14, y1), (x + 14 + (y1 - y0), y0), (x + (y1 - y0), y0)], fill=(226, 156, 44, 235))
        d.rectangle([0, y0, 29, y1], fill=(46, 52, 58, 255))
        d.rectangle([S - 29, y0, S, y1], fill=(46, 52, 58, 255))

    # iris luminoso
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse([cx - 92, cy - 92, cx + 92, cy + 92], fill=(120, 255, 235, 150))
    img = comp(img, blur_rgba(glow, 26))
    d = ImageDraw.Draw(img, "RGBA")
    d.ellipse([cx - 112, cy - 112, cx + 112, cy + 112], fill=(176, 184, 186, 255))
    d.ellipse([cx - 104, cy - 104, cx + 104, cy + 104], fill=(24, 30, 34, 255))
    d.ellipse([cx - 82, cy - 82, cx + 82, cy + 82], outline=(150, 255, 240, 255), width=7)
    inner = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(inner).ellipse([cx - 70, cy - 70, cx + 70, cy + 70], fill=(70, 200, 190, 120))
    img = comp(img, blur_rgba(inner, 16))
    d = ImageDraw.Draw(img, "RGBA")
    d.arc([cx - 60, cy - 60, cx + 60, cy + 60], 200, 260, fill=(255, 255, 255, 150), width=5)   # brilho

    # rotulo e luzes de status
    lab = [cx - 70, 70, cx + 70, 108]
    d.rounded_rectangle(lab, radius=8, fill=(16, 20, 22, 235), outline=(255, 255, 255, 40), width=2)
    d.text((cx, 90), "ECLUSA", font=font(28), fill=(238, 188, 96, 255), anchor="mm")
    for i, col in enumerate(((255, 82, 64), (255, 196, 80), (96, 240, 140))):
        x = cx - 40 + i * 40
        d.ellipse([x - 9, S - 112, x + 9, S - 94], fill=col + ((255,) if i == 2 else (90,)))
    g2 = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(g2).ellipse([cx + 40 - 14, S - 117, cx + 40 + 14, S - 89], fill=(96, 240, 140, 120))
    img = comp(img, blur_rgba(g2, 6))
    return img.resize((FINAL, FINAL), Image.LANCZOS)


# --------------------------------------------------------------------------
# Sprites: Nucleo de Energia (4 estagios) e itens coletaveis
# --------------------------------------------------------------------------
TW, TH, TS = 192, 144, 3          # tamanho final do nucleo e supersample
CORE_COL = {0: (150, 44, 44), 1: (255, 176, 56), 2: (96, 232, 255), 3: (200, 252, 255)}
CORE_GLOW = {0: 0, 1: 120, 2: 180, 3: 235}


def resize_rgba(img, size):
    """Reduz uma imagem RGBA com alfa pre-multiplicado (sem franjas escuras nas bordas transparentes)."""
    a = np.asarray(img).astype(np.float32)
    al = a[:, :, 3] / 255.0
    chans = [a[:, :, 0] * al, a[:, :, 1] * al, a[:, :, 2] * al, a[:, :, 3]]
    out = [np.asarray(Image.fromarray(c, "F").resize(size, Image.LANCZOS)) for c in chans]
    alpha = np.clip(out[3], 0, 255)
    safe = np.maximum(alpha, 1.0) / 255.0
    rgb = np.stack([np.clip(out[i] / safe, 0, 255) for i in range(3)], axis=2)
    return Image.fromarray(np.concatenate([rgb, alpha[:, :, None]], axis=2).astype(np.uint8), "RGBA")


def metal_column(w, h, dark, light):
    """Cilindro metalico: gradiente horizontal com brilho lateral."""
    xs = np.linspace(-1, 1, w)
    prof = 0.55 + 0.45 * np.cos(xs * math.pi / 2) ** 1.5
    arr = np.zeros((h, w, 3), np.float32)
    for c in range(3):
        arr[:, :, c] = dark[c] + (light[c] - dark[c]) * prof[None, :]
    arr[:, int(w * 0.28):int(w * 0.34), :] += 28
    return to_img(arr)


def make_core(stage):
    W, H = TW * TS, TH * TS
    col = CORE_COL[stage]
    cx = W // 2
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    rs = random.Random(70 + stage)

    # brilho de fundo
    if CORE_GLOW[stage]:
        img.alpha_composite(glow_layer((W, H), lambda g: g.ellipse([cx - 140, 50, cx + 140, 230], fill=col + (CORE_GLOW[stage],)), 38))
        if stage == 3:   # feixes de luz
            beams = Image.new("RGBA", (W, H), (0, 0, 0, 0))
            bd = ImageDraw.Draw(beams)
            for ang in (-0.5, -0.2, 0.0, 0.25, 0.5):
                x2 = cx + math.tan(ang) * 260
                bd.polygon([(cx - 8, 110), (cx + 8, 110), (x2 + 26, 40), (x2 - 26, 40)], fill=col + (60,))
            img.alpha_composite(blur_rgba(beams, 10))

    d = ImageDraw.Draw(img)
    # plataforma octogonal (vista frontal achatada)
    d.ellipse([cx - 236, 330, cx + 236, 424], fill=(120, 128, 142, 255))
    d.ellipse([cx - 226, 326, cx + 226, 410], fill=(206, 212, 224, 255))
    d.ellipse([cx - 170, 340, cx + 170, 396], fill=(60, 66, 78, 255))
    d.ellipse([cx - 226, 326, cx + 226, 410], outline=col + (255,), width=6)

    # coluna
    cw, ctop, cbot = 104, 150, 372
    colimg = metal_column(cw, cbot - ctop, (70, 78, 92), (206, 214, 228) if stage else (120, 126, 138))
    img.paste(colimg, (cx - cw // 2, ctop))
    d = ImageDraw.Draw(img)
    for y in (186, 246, 306):
        d.rectangle([cx - cw // 2 - 8, y, cx + cw // 2 + 8, y + 12], fill=col + (255,) if stage else (80, 30, 30, 255))
    if CORE_GLOW[stage]:
        img.alpha_composite(glow_layer((W, H), lambda g: [g.rectangle([cx - cw // 2 - 8, y, cx + cw // 2 + 8, y + 12], fill=col + (200,)) for y in (186, 246, 306)], 10))
        d = ImageDraw.Draw(img)

    # cristal flutuante (octaedro)
    top, mid, bot, hw = 14, 92, 172, 56
    left = [(cx, top), (cx, bot), (cx - hw, mid)]
    right = [(cx, top), (cx, bot), (cx + hw, mid)]
    if stage == 0:
        lc, rc = (52, 56, 66, 255), (78, 82, 94, 255)
    else:
        lc = tuple(int(v * 0.72) for v in col) + (255,)
        rc = tuple(min(255, int(v * 1.05 + 20)) for v in col) + (255,)
    d.polygon(left, fill=lc)
    d.polygon(right, fill=rc)
    d.line([(cx, top), (cx - hw, mid), (cx, bot), (cx + hw, mid), (cx, top)], fill=(255, 255, 255, 170 if stage else 90), width=4)
    d.line([(cx - hw, mid), (cx + hw, mid)], fill=(255, 255, 255, 110 if stage else 50), width=3)
    if stage == 0:       # rachaduras
        for (a, b) in (((cx - 12, 40), (cx + 8, 90)), ((cx + 8, 90), (cx - 6, 140)), ((cx + 8, 90), (cx + 36, 104))):
            d.line([a, b], fill=(10, 12, 16, 255), width=4)
        d.ellipse([cx - 14, ctop + 150, cx + 14, ctop + 178], fill=(255, 60, 50, 255))   # luz de falha
    else:
        img.alpha_composite(glow_layer((W, H), lambda g: g.polygon([(cx, top + 10), (cx + hw - 10, mid), (cx, bot - 10), (cx - hw + 10, mid)], fill=(255, 255, 255, 120 if stage < 3 else 200)), 18))
        d = ImageDraw.Draw(img)

    # aneis orbitais
    if stage >= 1:
        rings = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        rd = ImageDraw.Draw(rings)
        n = 1 if stage == 1 else 2
        for i in range(n):
            rw = 150 + i * 36
            rd.ellipse([cx - rw, 92 - 22 - i * 8, cx + rw, 92 + 22 + i * 8], outline=col + (230,), width=6)
        img.alpha_composite(rings)
        img.alpha_composite(glow_layer((W, H), lambda g: [g.ellipse([cx - (150 + i * 36), 92 - 22 - i * 8, cx + (150 + i * 36), 92 + 22 + i * 8], outline=col + (190,), width=10) for i in range(n)], 8))
    # particulas de energia
    if stage >= 2:
        pl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        pd = ImageDraw.Draw(pl)
        for _ in range(12 if stage == 2 else 30):
            x, y, r = cx + rs.randint(-190, 190), rs.randint(10, 330), rs.randint(3, 8)
            pd.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, rs.randint(150, 255)))
        img.alpha_composite(blur_rgba(pl, 2))
        img.alpha_composite(pl)
    return resize_rgba(img, (TW, TH))


def make_item(kind):
    """Celula de energia (capsula ambar com raio) ou cilindro de oxigenio (tanque branco/azul). 128x128 final."""
    N = 256
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    energy = kind == "energy"
    gc = (255, 196, 60) if energy else (120, 200, 255)
    img.alpha_composite(glow_layer((N, N), lambda g: g.ellipse([40, 30, 216, 226], fill=gc + (190,)), 26))
    d = ImageDraw.Draw(img)
    if energy:
        d.rounded_rectangle([84, 38, 172, 222], radius=30, fill=(40, 46, 58, 255), outline=(150, 158, 172, 255), width=6)
        d.rounded_rectangle([96, 18, 160, 52], radius=10, fill=(176, 184, 198, 255))
        d.rounded_rectangle([96, 208, 160, 240], radius=10, fill=(176, 184, 198, 255))
        win = Image.fromarray(np.clip(np.stack([
            np.linspace(255, 255, 140), np.linspace(224, 150, 140), np.linspace(120, 30, 140)], axis=1)[:, None, :].repeat(56, 1), 0, 255).astype(np.uint8), "RGB")
        mask = Image.new("L", (56, 140), 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, 55, 139], radius=18, fill=255)
        img.paste(win, (100, 58), mask)
        d = ImageDraw.Draw(img)
        d.polygon([(138, 70), (112, 138), (130, 138), (118, 192), (150, 118), (131, 118)], fill=(255, 255, 255, 255))
    else:
        d.rounded_rectangle([80, 56, 176, 228], radius=40, fill=(238, 244, 250, 255), outline=(120, 140, 160, 255), width=6)
        d.rectangle([80, 118, 176, 164], fill=(60, 140, 230, 255))
        d.rounded_rectangle([112, 30, 144, 62], radius=6, fill=(150, 158, 172, 255))
        d.ellipse([100, 18, 156, 44], fill=(190, 198, 212, 255), outline=(90, 98, 112, 255), width=4)
        d.text((128, 141), "O2", font=font(40), fill=(255, 255, 255, 255), anchor="mm")
        d.rectangle([92, 66, 104, 112], fill=(255, 255, 255, 190))
    return resize_rgba(img, (128, 128))


CW, CH, CS = 96, 144, 3           # tripulante: tamanho final e supersample


# Paletas dos tripulantes: (traje, traje escuro, contorno do tronco, contorno das pernas)
CREW_PALETTES = {
    "":  ((238, 120, 48), (196, 92, 36), (120, 58, 20), (60, 34, 16)),     # Lia: laranja
    "b": ((58, 120, 240), (38, 86, 192), (20, 46, 122), (14, 26, 62)),      # JP: azul
    "c": ((156, 88, 228), (118, 62, 188), (68, 32, 118), (36, 18, 64)),     # Joel: violeta
}


def make_crew(rescued, frame, variant=""):
    """Tripulante de traje colorido (laranja, azul ou violeta conforme o personagem). Esperando ajuda: curvado, visor ambar, baliza vermelha piscando e '!'.
    Reanimado: de pe, visor ciano e acenando (2 quadros de animacao)."""
    W, H = CW * CS, CH * CS
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    cx = W // 2
    slump = 0 if rescued else 14
    suit, suit_d, suit_o, legs_o = CREW_PALETTES[variant]
    vis = (96, 232, 255) if rescued else (255, 150, 40)
    if rescued:        # aura suave: "esta a salvo"
        img.alpha_composite(glow_layer((W, H), lambda g: g.ellipse([cx - 120, 40, cx + 120, 420], fill=(96, 232, 255, 70)), 30))
    img.alpha_composite(glow_layer((W, H), lambda g: g.ellipse([cx - 90, H - 46, cx + 90, H - 12], fill=(0, 0, 0, 120)), 8))
    d = ImageDraw.Draw(img)
    # mochila
    d.rounded_rectangle([cx - 66, 150 + slump, cx + 66, 292], radius=18, fill=(86, 92, 104, 255), outline=(40, 44, 52, 255), width=4)
    # pernas e botas
    for x0 in (cx - 46, cx + 6):
        d.rounded_rectangle([x0, 276, x0 + 40, 394], radius=16, fill=suit_d + (255,), outline=legs_o + (255,), width=4)
        d.rounded_rectangle([x0 - 4, 372, x0 + 44, 414], radius=14, fill=(64, 68, 80, 255), outline=(30, 32, 40, 255), width=4)
    # braco esquerdo (sempre baixo)
    d.line([(cx - 62, 178 + slump), (cx - 88, 292)], fill=suit_d + (255,), width=38)
    d.ellipse([cx - 108, 278, cx - 70, 316], fill=(70, 74, 86, 255))
    # tronco
    d.rounded_rectangle([cx - 66, 150 + slump, cx + 66, 300], radius=32, fill=suit + (255,), outline=suit_o + (255,), width=5)
    d.rounded_rectangle([cx - 32, 192 + slump, cx + 32, 238 + slump], radius=10, fill=(26, 30, 38, 255))
    led = (96, 232, 255) if rescued else ((255, 70, 60) if frame == 0 else (120, 40, 36))
    d.ellipse([cx - 9, 205 + slump, cx + 9, 223 + slump], fill=led + (255,))
    d.rectangle([cx - 66, 274, cx + 66, 292], fill=(58, 62, 72, 255))
    # braco direito
    if rescued:
        hand = (cx + 124, 118) if frame == 0 else (cx + 108, 92)
        d.line([(cx + 62, 178), hand], fill=suit_d + (255,), width=38)
        d.ellipse([hand[0] - 20, hand[1] - 20, hand[0] + 20, hand[1] + 20], fill=(70, 74, 86, 255))
    else:
        d.line([(cx + 62, 178 + slump), (cx + 88, 292)], fill=suit_d + (255,), width=38)
        d.ellipse([cx + 70, 278, cx + 108, 316], fill=(70, 74, 86, 255))
    # capacete
    hy = 98 + slump
    d.ellipse([cx - 66, hy - 66, cx + 66, hy + 66], fill=(238, 242, 248, 255), outline=(140, 148, 162, 255), width=6)
    img.alpha_composite(glow_layer((W, H), lambda g: g.ellipse([cx - 46, hy - 30, cx + 46, hy + 32], fill=vis + (170,)), 10))
    d = ImageDraw.Draw(img)
    d.ellipse([cx - 46, hy - 34, cx + 46, hy + 32], fill=(12, 18, 32, 255), outline=(60, 66, 78, 255), width=4)
    d.ellipse([cx - 34, hy - 22, cx + 34, hy + 22], fill=tuple(int(v * 0.55) for v in vis) + (255,))
    d.arc([cx - 40, hy - 28, cx + 8, hy + 6], 200, 290, fill=(255, 255, 255, 200), width=6)
    if not rescued:    # antena com baliza piscando e alerta
        d.line([(cx + 34, hy - 58), (cx + 50, 34)], fill=(70, 74, 86, 255), width=8)
        bc = (255, 60, 50) if frame == 0 else (120, 36, 32)
        if frame == 0:
            img.alpha_composite(glow_layer((W, H), lambda g: g.ellipse([cx + 28, 14, cx + 74, 58], fill=(255, 60, 50, 230)), 10))
        d = ImageDraw.Draw(img)
        d.ellipse([cx + 38, 22, cx + 62, 46], fill=bc + (255,))
        r = 30 if frame == 0 else 36
        bx, by = cx + 96, 64
        img.alpha_composite(glow_layer((W, H), lambda g: g.ellipse([bx - r - 6, by - r - 6, bx + r + 6, by + r + 6], fill=(255, 190, 40, 150)), 8))
        d = ImageDraw.Draw(img)
        d.ellipse([bx - r, by - r, bx + r, by + r], fill=(255, 196, 48, 255), outline=(120, 80, 10, 255), width=4)
        d.text((bx, by + 1), "!", font=font(int(r * 1.5)), fill=(60, 36, 0, 255), anchor="mm")
    return resize_rgba(img, (192, 288))


def make_drone(hostile, frame):
    """Drone de manutencao: hostil (vermelho, faiscas) ou calmo (ciano, pulso suave). 160x160 final."""
    N = 288
    col = (255, 70, 56) if hostile else (96, 232, 255)
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    cx, cy = N // 2, 140
    img.alpha_composite(glow_layer((N, N), lambda g: g.ellipse([cx - 62, 208, cx + 62, 258], fill=col + (130,)), 14))
    d = ImageDraw.Draw(img)
    for sx in (-1, 1):         # propulsores laterais
        d.rounded_rectangle([cx + sx * 104 - 16, cy - 8, cx + sx * 104 + 16, cy + 34], radius=10, fill=(54, 58, 68, 255), outline=(26, 28, 34, 255), width=4)
    d.ellipse([cx - 100, cy - 34, cx + 100, cy + 46], fill=(74, 80, 94, 255), outline=(30, 34, 42, 255), width=5)
    d.ellipse([cx - 70, cy - 82, cx + 70, cy + 20], fill=(156, 164, 178, 255), outline=(40, 44, 52, 255), width=5)
    img.alpha_composite(glow_layer((N, N), lambda g: g.ellipse([cx - 100, cy - 4, cx + 100, cy + 24], outline=col + (230,), width=10), 6))
    d = ImageDraw.Draw(img)
    d.ellipse([cx - 100, cy - 4, cx + 100, cy + 24], outline=col + (255,), width=7)
    img.alpha_composite(glow_layer((N, N), lambda g: g.ellipse([cx - 40, cy - 60, cx + 40, cy + 8], fill=col + (210,)), 12))
    d = ImageDraw.Draw(img)
    d.ellipse([cx - 30, cy - 50, cx + 30, cy + 2], fill=(10, 14, 20, 255), outline=(60, 66, 78, 255), width=4)
    pr = 14 if frame == 0 else (18 if hostile else 11)
    d.ellipse([cx - pr, cy - 24 - pr, cx + pr, cy - 24 + pr], fill=col + (255,))
    d.line([(cx + 44, cy - 74), (cx + 62, cy - 120)], fill=(60, 64, 74, 255), width=8)
    img.alpha_composite(glow_layer((N, N), lambda g: g.ellipse([cx + 50, cy - 138, cx + 76, cy - 112], fill=col + (230,)), 6))
    d = ImageDraw.Draw(img)
    d.ellipse([cx + 52, cy - 136, cx + 74, cy - 114], fill=col + (255,))
    if hostile:        # faiscas eletricas
        rs = random.Random(5 + frame)
        sp = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        sd = ImageDraw.Draw(sp)
        for _ in range(4):
            x, y = cx + rs.choice((-1, 1)) * rs.randint(70, 118), cy + rs.randint(-60, 50)
            pts = [(x, y)]
            for _ in range(4):
                x += rs.randint(-22, 22); y += rs.randint(-20, 20)
                pts.append((x, y))
            sd.line(pts, fill=(255, 240, 150, 255), width=5)
        img.alpha_composite(blur_rgba(sp, 3))
        img.alpha_composite(sp)
    else:              # pulso calmo
        rr = 112 if frame == 0 else 132
        img.alpha_composite(glow_layer((N, N), lambda g: g.ellipse([cx - rr, cy - rr * 0.55, cx + rr, cy + rr * 0.55], outline=col + (110 if frame == 0 else 70,), width=6), 3))
    return resize_rgba(img, (160, 160))


def main():
    names = {"N": "north", "S": "south", "W": "west", "E": "east"}
    stage_names = {0: "", 1: "_mid", 2: "_live"}
    for state in (0, 1, 2):
        for o, nm in names.items():
            path = os.path.join(OUT_DIR, f"wall_{nm}{stage_names[state]}.png")
            make_wall(state, o).save(path)
            print("ok", path)
    make_door().save(os.path.join(OUT_DIR, "door_airlock.png"))
    make_panel(False).save(os.path.join(OUT_DIR, "panel_off.png"))
    make_panel(True).save(os.path.join(OUT_DIR, "panel_on.png"))
    make_breach(False).save(os.path.join(OUT_DIR, "breach_leak.png"))
    make_breach(True).save(os.path.join(OUT_DIR, "breach_sealed.png"))
    make_screen().save(os.path.join(OUT_DIR, "screen_info.png"))
    for st in range(4):
        make_core(st).save(os.path.join(OUT_DIR, f"core_{st}.png"))
    for i, (rescued, frame) in enumerate(((False, 0), (False, 1), (True, 0), (True, 1))):
        for v in CREW_PALETTES:
            nm = f"crew_{v}_{i}.png" if v else f"crew_{i}.png"
            make_crew(rescued, frame, v).save(os.path.join(OUT_DIR, nm))
        make_drone(not rescued, frame).save(os.path.join(OUT_DIR, f"drone_{i}.png"))
    make_item("energy").save(os.path.join(OUT_DIR, "cell_energy.png"))
    make_item("oxygen").save(os.path.join(OUT_DIR, "canister_oxygen.png"))
    print("Texturas geradas em", os.path.abspath(OUT_DIR))


if __name__ == "__main__":
    main()
