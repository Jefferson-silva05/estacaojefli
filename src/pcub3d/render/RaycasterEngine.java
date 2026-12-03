package pcub3d.render;

import java.util.ArrayList;
import java.util.List;

import pcub3d.model.Actor;
import pcub3d.model.Camera;
import pcub3d.model.CellType;
import pcub3d.model.Collectible;
import pcub3d.model.CrewMember;
import pcub3d.model.PatrolDrone;
import pcub3d.model.CollectibleKind;
import pcub3d.model.GameMap;
import pcub3d.model.GameState;
import pcub3d.model.Orientation;
import pcub3d.model.Airlock;
import pcub3d.model.SceneConfig;
import pcub3d.model.WallDevice;

/**
 * Motor de Raycasting (DDA). Desenha em um vetor de pixels RGB: chão e teto, paredes texturizadas
 * por orientação cardeal, eclusas deslizantes, paredes interativas e sprites (células, cilindros e núcleo).
 * O ambiente (cores, névoa e tom) varia com o estresse climático do setor e a restauração do domo.
 */
public final class RaycasterEngine {
    private static final double MAX_FOG_DIST = 16.0;
    /** Névoa de um setor apagado (vermelho-escuro de emergência) e de um setor com energia plena (frio e claro). */
    private static final int FOG_DARK = 0x2A1218;
    private static final int FOG_COOL = 0x9CC4DC;
    /** Luminária do teto: vermelha de emergência quando apagado, branca quando energizado. */
    private static final int LAMP_DARK = 0xB02828;
    private static final int LAMP_MID = 0xFFB440;
    private static final int LAMP_COOL = 0xF2FAFF;
    /** Friso luminoso do chão (ciano) que acende com a energia. */
    private static final int NEON = 0x5AE6FF;

    private static final class Hit {
        double dist;
        double wallX;
        int side;
        int mapX, mapY;
        int stepX, stepY;
        int prevX, prevY;
        boolean door;
        double doorProgress;
        double rdx, rdy;
    }

    private static final class Sprite {
        double x, y, d2;
        Texture tex;
        double w, h, z0;
        boolean emissive;
    }

    /** Parâmetros de ambiente calculados uma vez por quadro. */
    private static final class Env {
        int floorC, ceilC;
        int fogR, fogG, fogB;
        double recovery;
        double playerStress;
        double brightness = 1.0;
    }

    private final int width;
    private final int height;
    private final double[] zBuffer;
    private final float[] vignette;
    private final Hit hit = new Hit();
    private final Hit back = new Hit();
    private final Env env = new Env();
    private double envGlow;
    private double lastClock;
    private boolean envInit;

    private static final double INV_LN2 = 1.0 / Math.log(2.0);

    public RaycasterEngine(int width, int height) {
        this.width = width;
        this.height = height;
        this.zBuffer = new double[width];
        this.vignette = new float[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double nx = (x - width / 2.0) / (width / 2.0);
                double ny = (y - height / 2.0) / (height / 2.0);
                double d = (nx * nx + ny * ny) / 2.0;       // 0 no centro, 1 nos cantos
                vignette[y * width + x] = (float) (d * d * 0.85 + d * 0.15);
            }
        }
    }

    public int width() { return width; }
    public int height() { return height; }

    // ===================================================================== quadro
    public void render(GameState st, TextureManager tm, int[] px) {
        Camera cam = st.camera();
        GameMap map = st.map();
        SceneConfig cfg = st.scene().config();

        tm.setRecovery(st.recovery());

        // ambiente (chão, teto, névoa): segue o brilho do setor do jogador, com transição suave entre setores
        double gTarget = st.glowAt(st.currentSector());
        double raw = st.clock() - lastClock;
        lastClock = st.clock();
        if (!envInit || raw < 0 || raw > 0.5) { envGlow = gTarget; envInit = true; }
        else envGlow += (gTarget - envGlow) * Math.min(1.0, raw * 3.0);
        double g = envGlow;
        env.recovery = g;
        env.floorC = lerpRgb(cfg.floorDry(), cfg.floorLive(), g);
        env.ceilC = lerpRgb(cfg.ceilingDry(), cfg.ceilingLive(), g);
        int fog = lerpRgb(FOG_DARK, FOG_COOL, g);
        env.fogR = (fog >> 16) & 255;
        env.fogG = (fog >> 8) & 255;
        env.fogB = fog & 255;
        env.brightness = 0.9 + 0.35 * g;
        env.playerStress = st.stressAt(st.currentSector());

        drawFloorAndCeiling(cam, px);

        for (int x = 0; x < width; x++) {
            double camX = 2.0 * x / width - 1.0;
            double rdx = cam.dirX() + cam.planeX() * camX;
            double rdy = cam.dirY() + cam.planeY() * camX;
            cast(cam.x(), cam.y(), rdx, rdy, st, -1, -1, hit);

            if (hit.door && hit.doorProgress > 0.001) {
                // porta parcialmente aberta: desenha o que há atrás e, por cima, a porta
                cast(cam.x(), cam.y(), rdx, rdy, st, hit.mapX, hit.mapY, back);
                drawColumn(px, x, back, wallTexture(back, tm, st), 0.0, st);
                drawColumn(px, x, hit, tm.door(), hit.doorProgress, st);
                zBuffer[x] = hit.doorProgress < 0.5 ? hit.dist : back.dist;
            } else {
                drawColumn(px, x, hit, wallTexture(hit, tm, st), 0.0, st);
                zBuffer[x] = hit.dist;
            }
        }

        drawSprites(cam, st, tm, px);
        applyVignette(px);
    }

    // ===================================================================== DDA
    private void cast(double posX, double posY, double rdx, double rdy, GameState st,
                      int skipX, int skipY, Hit h) {
        GameMap map = st.map();
        int mapX = (int) Math.floor(posX), mapY = (int) Math.floor(posY);
        double ddx = rdx == 0 ? 1e30 : Math.abs(1.0 / rdx);
        double ddy = rdy == 0 ? 1e30 : Math.abs(1.0 / rdy);
        int stepX, stepY;
        double sideX, sideY;
        if (rdx < 0) { stepX = -1; sideX = (posX - mapX) * ddx; } else { stepX = 1; sideX = (mapX + 1.0 - posX) * ddx; }
        if (rdy < 0) { stepY = -1; sideY = (posY - mapY) * ddy; } else { stepY = 1; sideY = (mapY + 1.0 - posY) * ddy; }

        int side = 0;
        int prevX = mapX, prevY = mapY;
        h.door = false;
        h.doorProgress = 0;
        for (int i = 0; i < 512; i++) {
            prevX = mapX;
            prevY = mapY;
            if (sideX < sideY) { sideX += ddx; mapX += stepX; side = 0; }
            else { sideY += ddy; mapY += stepY; side = 1; }
            if (mapX == skipX && mapY == skipY) continue;

            CellType t = map.cell(mapX, mapY);
            boolean solid = false;
            if (GameMap.isWallLike(t) || t == CellType.VOID) {
                solid = true;
            } else if (t == CellType.DOOR) {
                Airlock d = st.doorAt(mapX, mapY);
                if (d != null && d.progress() < 1.0) {
                    solid = true;
                    h.door = true;
                    h.doorProgress = d.progress();
                }
            }
            if (solid) break;
        }
        h.side = side;
        h.mapX = mapX; h.mapY = mapY;
        h.prevX = prevX; h.prevY = prevY;
        h.stepX = stepX; h.stepY = stepY;
        h.rdx = rdx; h.rdy = rdy;
        h.dist = side == 0 ? sideX - ddx : sideY - ddy;
        double wx = side == 0 ? posY + h.dist * rdy : posX + h.dist * rdx;
        h.wallX = wx - Math.floor(wx);
    }

    /** Textura conforme a direção do raio: andando para o norte vê-se a parede NO, e assim por diante. */
    private Texture wallTexture(Hit h, TextureManager tm, GameState st) {
        if (h.door) return tm.door();
        WallDevice dev = st.deviceAt(h.mapX, h.mapY);
        if (dev != null) {
            Texture dt = tm.device(dev.kind(), dev.textureState());
            if (dt != null) return dt;
        }
        Orientation o;
        if (h.side == 0) o = h.stepX > 0 ? Orientation.EAST : Orientation.WEST;
        else o = h.stepY > 0 ? Orientation.SOUTH : Orientation.NORTH;
        int stage = st.sectorStage(st.map().sectorAt(h.prevX, h.prevY));
        return tm.wall(o, stage);
    }

    // ===================================================================== paredes
    private void drawColumn(int[] px, int x, Hit h, Texture tex, double progress, GameState st) {
        double dist = Math.max(h.dist, 0.05);
        int lineH = (int) (height / dist);
        if (lineH < 1) return;
        int drawStart = height / 2 - lineH / 2;
        int visibleH = progress > 0 ? (int) (lineH * (1.0 - progress)) : lineH;
        int y0 = Math.max(0, drawStart);
        int y1 = Math.min(height - 1, drawStart + visibleH - 1);
        if (y1 < y0) return;

        // Mipmap conforme quantos texels cabem em um pixel da tela (evita serrilhado à distância).
        double ratio = (double) tex.height() / lineH;
        int lvl = ratio > 1.0 ? Math.min(tex.mipCount() - 1, (int) (Math.log(ratio) * INV_LN2)) : 0;
        int[] pixels = tex.mipPixels(lvl);
        int texW = tex.mipWidth(lvl), texH = tex.mipHeight(lvl);

        // coordenada horizontal contínua; a textura é espelhada ao olhar para oeste ou sul
        double u = h.wallX;
        if ((h.side == 0 && h.rdx < 0) || (h.side == 1 && h.rdy > 0)) u = 1.0 - u;
        double fxs = u * texW - 0.5;
        int ix = (int) Math.floor(fxs);
        int wx = (int) ((fxs - ix) * 256);
        int x0t = ix < 0 ? 0 : (ix >= texW ? texW - 1 : ix);
        int x1t = ix + 1 < 0 ? 0 : (ix + 1 >= texW ? texW - 1 : ix + 1);

        double step = (double) texH / lineH;
        double texPos = (y0 - drawStart + progress * lineH) * step;

        int sec = st.map().sectorAt(h.prevX, h.prevY);
        double stress = st.stressAt(sec);
        double gl = st.glowAt(sec);
        double light = (h.side == 1 ? 0.80 : 1.0) / (1.0 + dist * 0.07);
        light = Math.max(0.28, light) * env.brightness * (0.70 + 0.30 * gl);
        double tr = lerp(1.0, 1.12, stress), tg = lerp(1.0, 0.82, stress), tb = lerp(1.0, 0.84, stress);
        int mr = (int) (light * tr * 256), mg = (int) (light * tg * 256), mb = (int) (light * tb * 256);
        double fogA = Math.min(1.0, Math.pow(dist / MAX_FOG_DIST, 1.2)) * (0.18 + 0.42 * stress);
        int f = (int) (fogA * 256);
        int fogC = lerpRgb(FOG_DARK, FOG_COOL, gl);
        int fr = ((fogC >> 16) & 255) * f, fg = ((fogC >> 8) & 255) * f, fb = (fogC & 255) * f;
        int inv = 256 - f;

        for (int y = y0; y <= y1; y++) {
            // interpolação bilinear (suaviza a ampliação de perto, sem "pixelões")
            double fy = texPos - 0.5;
            int iy = (int) Math.floor(fy);
            int wy = (int) ((fy - iy) * 256);
            texPos += step;
            int ya = iy < 0 ? 0 : (iy >= texH ? texH - 1 : iy);
            int yb = iy + 1 < 0 ? 0 : (iy + 1 >= texH ? texH - 1 : iy + 1);
            int ra = ya * texW, rb = yb * texW;
            int p = lerpPacked(lerpPacked(pixels[ra + x0t], pixels[ra + x1t], wx),
                               lerpPacked(pixels[rb + x0t], pixels[rb + x1t], wx), wy);
            int r = Math.min(255, (((p >> 16) & 255) * mr) >> 8);
            int g = Math.min(255, (((p >> 8) & 255) * mg) >> 8);
            int b = Math.min(255, ((p & 255) * mb) >> 8);
            px[y * width + x] = (((r * inv + fr) >> 8) << 16) | (((g * inv + fg) >> 8) << 8) | ((b * inv + fb) >> 8);
        }
    }

    /** Interpolação bilinear de 4 texels ARGB ponderada pelo alfa (cor não pré-multiplicada na saída). */
    private static int bilinear(int a, int b, int c, int d, int wu, int wv) {
        long w0 = (long) (256 - wu) * (256 - wv) * (a >>> 24);
        long w1 = (long) wu * (256 - wv) * (b >>> 24);
        long w2 = (long) (256 - wu) * wv * (c >>> 24);
        long w3 = (long) wu * wv * (d >>> 24);
        long sum = w0 + w1 + w2 + w3;
        if (sum == 0) return 0;
        long rr = w0 * ((a >> 16) & 255) + w1 * ((b >> 16) & 255) + w2 * ((c >> 16) & 255) + w3 * ((d >> 16) & 255);
        long gg = w0 * ((a >> 8) & 255) + w1 * ((b >> 8) & 255) + w2 * ((c >> 8) & 255) + w3 * ((d >> 8) & 255);
        long bb = w0 * (a & 255) + w1 * (b & 255) + w2 * (c & 255) + w3 * (d & 255);
        int alpha = (int) (sum >> 16);
        return (alpha << 24) | ((int) (rr / sum) << 16) | ((int) (gg / sum) << 8) | (int) (bb / sum);
    }

    /** Mistura linear de dois pixels RGB empacotados (peso w de 0 a 256), dois canais por multiplicação. */
    private static int lerpPacked(int a, int b, int w) {
        int rb = (((a & 0xFF00FF) * (256 - w) + (b & 0xFF00FF) * w) >>> 8) & 0xFF00FF;
        int g = (((a & 0x00FF00) * (256 - w) + (b & 0x00FF00) * w) >>> 8) & 0x00FF00;
        return rb | g;
    }

    // ===================================================================== chão e teto
    private void drawFloorAndCeiling(Camera cam, int[] px) {
        double dlx = cam.dirX() - cam.planeX(), dly = cam.dirY() - cam.planeY();
        double drx = cam.dirX() + cam.planeX(), dry = cam.dirY() + cam.planeY();
        double s = env.playerStress;
        double tr = lerp(1.0, 1.12, s), tg = lerp(1.0, 0.82, s), tb = lerp(1.0, 0.84, s);
        int half = height / 2;
        double gl = env.recovery;

        for (int y = half + 1; y < height; y++) {
            double rowDist = 0.5 * height / (y - half);
            double light = Math.max(0.25, 1.0 / (1.0 + rowDist * 0.09)) * env.brightness;
            double fogA = Math.min(1.0, Math.pow(rowDist / MAX_FOG_DIST, 1.2)) * (0.18 + 0.42 * s);

            int fBase = shade(env.floorC, light * tr, light * tg, light * tb, fogA);
            int fLine = shade(lerpRgb(env.floorC, NEON, 0.15 + 0.70 * gl), 0.55 + 0.45 * gl, 0.55 + 0.45 * gl, 0.55 + 0.45 * gl, fogA);
            int fAlt = shade(env.floorC, light * tr * 0.92, light * tg * 0.92, light * tb * 0.92, fogA);
            int cBase = shade(env.ceilC, light * tr, light * tg, light * tb, fogA);
            int cLine = shade(env.ceilC, light * tr * 0.70, light * tg * 0.70, light * tb * 0.70, fogA);
            int cLamp = shade(gl < 0.55 ? lerpRgb(LAMP_DARK, LAMP_MID, gl / 0.55) : lerpRgb(LAMP_MID, LAMP_COOL, (gl - 0.55) / 0.45), 0.55 + 0.45 * gl, 0.55 + 0.45 * gl, 0.55 + 0.45 * gl, fogA * 0.3);

            double fx = cam.x() + rowDist * dlx, fy = cam.y() + rowDist * dly;
            double sx = rowDist * (drx - dlx) / width, sy = rowDist * (dry - dly) / width;
            int rowF = y * width, rowC = (2 * half - y) * width;

            for (int x = 0; x < width; x++) {
                // chão: placas de grade de 0,5 m com linhas escuras
                double gx = fx * 2.0, gy = fy * 2.0;
                int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy);
                double fu = gx - ix, fv = gy - iy;
                px[rowF + x] = (fu < 0.035 || fv < 0.035) ? fLine : (((ix + iy) & 1) == 0 ? fBase : fAlt);

                // teto: painéis de 1 m, com luminárias a cada 3 painéis
                int cx = (int) Math.floor(fx), cy = (int) Math.floor(fy);
                double cu = fx - cx, cv = fy - cy;
                int c;
                if (cu < 0.03 || cv < 0.03) c = cLine;
                else if (Math.floorMod(cx, 3) == 1 && Math.floorMod(cy, 3) == 1 && cu > 0.2 && cu < 0.8 && cv > 0.2 && cv < 0.8) c = cLamp;
                else c = cBase;
                px[rowC + x] = c;

                fx += sx;
                fy += sy;
            }
        }
        // linha do horizonte e primeira linha do teto (espelho do chão)
        int base = shade(env.ceilC, 0.6, 0.6, 0.6, 0.2);
        for (int x = 0; x < width; x++) {
            px[half * width + x] = base;
            px[x] = px[width + x];
        }
    }

    private int shade(int rgb, double mr, double mg, double mb, double fogA) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * mr));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * mg));
        int b = Math.min(255, (int) ((rgb & 255) * mb));
        r = (int) (r + (env.fogR - r) * fogA);
        g = (int) (g + (env.fogG - g) * fogA);
        b = (int) (b + (env.fogB - b) * fogA);
        return (r << 16) | (g << 8) | b;
    }

    // ===================================================================== sprites
    private void drawSprites(Camera cam, GameState st, TextureManager tm, int[] px) {
        List<Sprite> list = new ArrayList<>();
        for (Collectible c : st.collectibles()) {
            if (c.isCollected()) continue;
            Texture t = c.kind() == CollectibleKind.ENERGY ? tm.energyCell() : tm.oxygenCanister();
            if (t == null) continue;
            Sprite s = new Sprite();
            s.x = c.x(); s.y = c.y(); s.tex = t;
            s.w = 0.42; s.h = 0.42;
            s.z0 = 0.14 + 0.05 * Math.sin(st.clock() * 2.4 + c.phase());
            s.emissive = true;
            list.add(s);
        }
        for (Actor a : st.actors()) {
            Sprite s = new Sprite();
            s.x = a.x(); s.y = a.y();
            if (a instanceof CrewMember c) {
                s.tex = tm.crew(c.variant(), c.isRescued(), ((int) (st.clock() * (c.isRescued() ? 3 : 2))) & 1);
                s.w = 0.8; s.h = 1.2; s.z0 = 0.0;
                s.emissive = !c.isRescued();       // a baliza do traje apagado continua visível no escuro
            } else if (a instanceof PatrolDrone d) {
                s.tex = tm.drone(d.isHostile(), d.frame(st.clock()));
                s.w = 0.7; s.h = 0.7;
                s.z0 = 0.38 + 0.05 * Math.sin(st.clock() * 3.0 + a.x() * 1.7);
                s.emissive = true;
            }
            if (s.tex != null) list.add(s);
        }
        Sprite core = new Sprite();
        core.x = st.core().x(); core.y = st.core().y(); core.tex = tm.core();
        core.w = 2.3; core.h = 1.725; core.z0 = 0.0;
        list.add(core);

        for (Sprite s : list) {
            double dx = s.x - cam.x(), dy = s.y - cam.y();
            s.d2 = dx * dx + dy * dy;
        }
        list.sort((a, b) -> Double.compare(b.d2, a.d2));

        double invDet = 1.0 / (cam.planeX() * cam.dirY() - cam.dirX() * cam.planeY());
        for (Sprite s : list) {
            double sx = s.x - cam.x(), sy = s.y - cam.y();
            double tx = invDet * (cam.dirY() * sx - cam.dirX() * sy);
            double ty = invDet * (-cam.planeY() * sx + cam.planeX() * sy);
            if (ty < 0.15) continue;

            int screenX = (int) ((width / 2.0) * (1 + tx / ty));
            double scale = height / ty;
            int spriteH = (int) (scale * s.h), spriteW = (int) (scale * s.w);
            if (spriteH < 1 || spriteW < 1) continue;
            int bottom = (int) (height / 2.0 + scale * (0.5 - s.z0));
            int top = bottom - spriteH;
            int left = screenX - spriteW / 2;

            int ssec = st.map().sectorAt((int) s.x, (int) s.y);
            double stress = st.stressAt(ssec);
            double sgl = st.glowAt(ssec);
            double light = s.emissive ? 0.95 : Math.max(0.35, 1.0 / (1.0 + ty * 0.07)) * env.brightness * (0.75 + 0.25 * sgl);
            double tr = lerp(1.0, 1.12, stress), tg = lerp(1.0, 0.82, stress), tb = lerp(1.0, 0.84, stress);
            if (s.emissive) { tr = 1; tg = 1; tb = 1; }
            int mr = (int) (light * tr * 256), mg = (int) (light * tg * 256), mb = (int) (light * tb * 256);
            double fogA = Math.min(1.0, Math.pow(ty / MAX_FOG_DIST, 1.2)) * (0.18 + 0.42 * stress);
            int f = (int) (fogA * 256);
            int inv = 256 - f;
            int sfog = lerpRgb(FOG_DARK, FOG_COOL, sgl);
            int fr = ((sfog >> 16) & 255) * f, fg = ((sfog >> 8) & 255) * f, fb = (sfog & 255) * f;

            Texture tex = s.tex;
            int texW = tex.width(), texH = tex.height();
            int[] pixels = tex.pixels();
            int xs = Math.max(0, left), xe = Math.min(width - 1, left + spriteW - 1);
            int ys = Math.max(0, top), ye = Math.min(height - 1, bottom - 1);
            for (int x = xs; x <= xe; x++) {
                if (ty >= zBuffer[x]) continue;
                // amostragem bilinear (com alfa pré-multiplicado): sprites suaves, sem "pixelões"
                double fu = ((x - left) + 0.5) * texW / (double) spriteW - 0.5;
                int u0 = (int) Math.floor(fu);
                int wu = (int) ((fu - u0) * 256);
                int u1 = Math.max(0, Math.min(texW - 1, u0 + 1));
                u0 = Math.max(0, Math.min(texW - 1, u0));
                for (int y = ys; y <= ye; y++) {
                    double fv = ((y - top) + 0.5) * texH / (double) spriteH - 0.5;
                    int v0 = (int) Math.floor(fv);
                    int wv = (int) ((fv - v0) * 256);
                    int v1 = Math.max(0, Math.min(texH - 1, v0 + 1));
                    v0 = Math.max(0, Math.min(texH - 1, v0));
                    int p = bilinear(pixels[v0 * texW + u0], pixels[v0 * texW + u1], pixels[v1 * texW + u0], pixels[v1 * texW + u1], wu, wv);
                    int a = p >>> 24;
                    if (a < 12) continue;
                    int r = Math.min(255, (((p >> 16) & 255) * mr) >> 8);
                    int g = Math.min(255, (((p >> 8) & 255) * mg) >> 8);
                    int b = Math.min(255, ((p & 255) * mb) >> 8);
                    r = (r * inv + fr) >> 8;
                    g = (g * inv + fg) >> 8;
                    b = (b * inv + fb) >> 8;
                    int idx = y * width + x;
                    if (a < 250) {
                        int d = px[idx];
                        r = (r * a + ((d >> 16) & 255) * (255 - a)) / 255;
                        g = (g * a + ((d >> 8) & 255) * (255 - a)) / 255;
                        b = (b * a + (d & 255) * (255 - a)) / 255;
                    }
                    px[idx] = (r << 16) | (g << 8) | b;
                }
            }
        }
    }

    // ===================================================================== pós-processamento
    /** Vinheta mais forte e quente sob estresse térmico; quase some com o domo restaurado. */
    private void applyVignette(int[] px) {
        double k = 0.20 + 0.65 * env.playerStress;
        float kf = (float) k;
        for (int i = 0; i < px.length; i++) {
            float m = 1f - kf * vignette[i];
            int p = px[i];
            int r = (int) (((p >> 16) & 255) * m);
            int g = (int) (((p >> 8) & 255) * m);
            int b = (int) ((p & 255) * m);
            px[i] = (r << 16) | (g << 8) | b;
        }
    }

    // ===================================================================== utilidades
    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static int lerpRgb(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) + ((((b >> 16) & 255) - ((a >> 16) & 255)) * t));
        int g = (int) (((a >> 8) & 255) + ((((b >> 8) & 255) - ((a >> 8) & 255)) * t));
        int bl = (int) ((a & 255) + (((b & 255) - (a & 255)) * t));
        return (r << 16) | (g << 8) | bl;
    }
}
