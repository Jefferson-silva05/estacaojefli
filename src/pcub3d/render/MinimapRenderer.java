package pcub3d.render;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import pcub3d.model.Actor;
import pcub3d.model.Camera;
import pcub3d.model.CellType;
import pcub3d.model.Collectible;
import pcub3d.model.CollectibleKind;
import pcub3d.model.CrewMember;
import pcub3d.model.GameMap;
import pcub3d.model.GameState;
import pcub3d.model.GuideTarget;
import pcub3d.model.HullBreach;
import pcub3d.model.PatrolDrone;
import pcub3d.model.PowerPanel;
import pcub3d.model.WallDevice;
import pcub3d.render.HudFonts.Weight;

/**
 * Minimapa guiado. As passagens (corredores, salas e eclusas) aparecem nítidas, com paredes bem marcadas, e a rota
 * até o próximo objetivo SEGUE as passagens (caminho mais curto pelas células livres e eclusas), com cantos
 * arredondados e setas que fluem na direção do destino. Modos: compacto → grande (legenda) → oculto.
 */
final class MinimapRenderer {
    private static final Color CELL_COL = new Color(255, 205, 80);
    private static final Color O2_COL = new Color(130, 200, 255);
    private static final Color ALERT = new Color(255, 90, 80);
    private static final Color CORE_COL = new Color(110, 240, 255);
    private static final Color AMBER = HudStyle.AMBER;

    /** 0 = compacto, 1 = grande, 2 = oculto. */
    private int mode = 0;
    /** Borda direita do minimapa compacto: mensagens e dicas nunca passam por baixo dele. */
    private double safeLeft = 0;

    private BufferedImage mapCache;
    private GameMap cacheMap;
    private int cacheVersion = -1, cacheRecovery = -1;
    private double cacheCs = -1;

    private long routeKey = Long.MIN_VALUE;
    private List<double[]> routeCells = new ArrayList<>();

    void toggle() { mode = (mode + 1) % 3; }
    int mode() { return mode; }
    boolean isBig() { return mode == 1; }
    boolean isVisible() { return mode != 2; }
    double safeLeft() { return mode == 2 ? 0 : safeLeft; }
    void resetSafe() { safeLeft = 0; }

    // ===================================================================== desenho
    void draw(Graphics2D g, GameState st, int w, int h, double k) {
        if (mode == 2) { safeLeft = 0; return; }
        GameMap map = st.map();
        boolean big = mode == 1;
        double boxW = big ? w * 0.56 : 206 * k;
        double boxH = big ? h * 0.38 : 122 * k;
        double cs = Math.min(boxW / map.width(), boxH / map.height());
        double mw = map.width() * cs, mh = map.height() * cs;
        double pad = (big ? 16 : 11) * k;
        double head = (big ? 32 : 27) * k;
        double foot = (big ? 58 : 36) * k;
        double pw = Math.max(mw + 2 * pad, (big ? 560 : 232) * k), ph = mh + head + foot + pad * 0.2;
        double px = big ? (w - pw) / 2 : 14 * k;
        double py = big ? 140 * k : h - ph - 14 * k;
        safeLeft = big ? 0 : px + pw + 12 * k;
        double mx = px + (pw - mw) / 2, my = py + head;

        if (big) {
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(0, 0, w, h);
        }
        HudStyle.glass(g, px, py, pw, ph, 16 * k, new Color(150, 225, 255), big ? 1.05 : 0.9);

        Camera cam = st.camera();
        GuideTarget guide = st.guide();

        // cabeçalho
        Font lab = HudStyle.label(9.5 * k);
        HudStyle.text(g, "MAPA", px + pad, py + 18 * k, lab, HudStyle.alpha(HudStyle.SUB, 230));
        int left = st.remainingCells();
        String cnt;
        if (left > 0) cnt = left + (left == 1 ? " célula" : " células") + (big ? " restantes" : "");
        else cnt = st.core().isRestored() ? "núcleo carregado" : "leve ao núcleo";
        Font cf = HudStyle.ui(Weight.REGULAR, 10.5 * k);
        double cw = HudStyle.width(g, cf, cnt);
        HudStyle.text(g, cnt, px + pw - pad - cw, py + 18 * k, cf, HudStyle.TEXT);
        drawItem(g, px + pw - pad - cw - 10 * k, py + 14.2 * k, 3.7 * k, CELL_COL, true);

        // planta estática (cache) + marcadores dinâmicos
        ensureMapLayer(st, cs, (int) Math.ceil(mw) + 2, (int) Math.ceil(mh) + 2);
        g.drawImage(mapCache, (int) Math.round(mx), (int) Math.round(my), null);

        double pulse = 0.5 + 0.5 * Math.sin(st.clock() * 3.2);
        double cx = mx + cam.x() * cs, cy = my + cam.y() * cs;
        double itemR = Math.max(2.6 * k, cs * 0.55);

        // paredes interativas
        for (WallDevice d : st.devices()) {
            if (!st.isExplored(d.x(), d.y())) continue;
            double dx = mx + (d.x() + 0.5) * cs, dy = my + (d.y() + 0.5) * cs;
            double s = Math.max(3.2 * k, cs * 0.85);
            if (d instanceof PowerPanel p) {
                Color c = p.isActive() ? CORE_COL : HudStyle.alpha(AMBER, 150 + 105 * pulse);
                g.setColor(c);
                g.fill(new RoundRectangle2D.Double(dx - s / 2, dy - s / 2, s, s, s * 0.35, s * 0.35));
            } else if (d instanceof HullBreach b) {
                g.setColor(b.isSealed() ? new Color(150, 170, 180, 150) : HudStyle.alpha(ALERT, 140 + 115 * pulse));
                g.setStroke(new BasicStroke((float) Math.max(1.3, 1.4 * k)));
                g.draw(new Ellipse2D.Double(dx - s * 0.5, dy - s * 0.5, s, s));
            } else {
                g.setColor(new Color(170, 215, 235, 170));
                g.fill(new Ellipse2D.Double(dx - s * 0.28, dy - s * 0.28, s * 0.56, s * 0.56));
            }
        }

        // rota que segue as passagens
        double routeLen = -1;
        if (guide != null) routeLen = drawRoute(g, st, guide, mx, my, cs, k, pulse);

        // itens
        for (Collectible c : st.collectibles()) {
            if (c.isCollected()) continue;
            boolean energy = c.kind() == CollectibleKind.ENERGY;
            Color col = energy ? CELL_COL : O2_COL;
            double lx = mx + c.x() * cs, ly = my + c.y() * cs;
            double glowR = itemR * (1.9 + 0.4 * pulse);
            g.setPaint(new RadialGradientPaint(new Point2D.Double(lx, ly), (float) glowR, new float[]{0f, 1f},
                    new Color[]{HudStyle.alpha(col, 70 + 45 * pulse), HudStyle.alpha(col, 0)}));
            g.fill(new Ellipse2D.Double(lx - glowR, ly - glowR, glowR * 2, glowR * 2));
            drawItem(g, lx, ly, itemR, col, energy);
        }

        // personagens: tripulantes na cor do próprio traje; drones vermelho (hostil) / ciano (calmo)
        for (Actor a : st.actors()) {
            double ax = mx + a.x() * cs, ay = my + a.y() * cs;
            double s = Math.max(2.9 * k, cs * 0.62);
            if (a instanceof CrewMember c) {
                Color suit = HudStyle.rgb(c.suitRgb());
                if (!c.isRescued()) {
                    double gr = s * (1.9 + 0.7 * pulse);
                    g.setPaint(new RadialGradientPaint(new Point2D.Double(ax, ay), (float) gr, new float[]{0f, 1f},
                            new Color[]{HudStyle.alpha(suit, 120 + 60 * pulse), HudStyle.alpha(suit, 0)}));
                    g.fill(new Ellipse2D.Double(ax - gr, ay - gr, gr * 2, gr * 2));
                }
                g.setColor(suit);
                g.fill(new Ellipse2D.Double(ax - s * 0.55, ay - s * 0.95, s * 1.1, s * 1.1));
                g.fill(new RoundRectangle2D.Double(ax - s * 0.75, ay + s * 0.2, s * 1.5, s * 0.9, s * 0.6, s * 0.6));
                if (c.isRescued()) {                         // anel verde: a salvo
                    g.setColor(HudStyle.GREEN);
                    g.setStroke(new BasicStroke((float) Math.max(1.1, 1.2 * k)));
                    g.draw(new Ellipse2D.Double(ax - s * 1.15, ay - s * 1.2, s * 2.3, s * 2.5));
                }
            } else if (a instanceof PatrolDrone d && st.isExplored((int) a.x(), (int) a.y())) {
                Color col = d.isHostile() ? ALERT : CORE_COL;
                AffineTransform ot = g.getTransform();
                g.translate(ax, ay);
                g.rotate(Math.PI / 4);
                g.setColor(HudStyle.alpha(col, d.isHostile() ? 170 + 85 * pulse : 220));
                g.fill(new Rectangle2D.Double(-s * 0.55, -s * 0.55, s * 1.1, s * 1.1));
                g.setTransform(ot);
            }
        }

        // jogador: cone de visão + seta
        double len = 5.5 * cs;
        Path2D cone = new Path2D.Double();
        cone.moveTo(cx, cy);
        cone.lineTo(cx + (cam.dirX() - cam.planeX()) * len, cy + (cam.dirY() - cam.planeY()) * len);
        cone.lineTo(cx + (cam.dirX() + cam.planeX()) * len, cy + (cam.dirY() + cam.planeY()) * len);
        cone.closePath();
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (len * 1.1), new float[]{0f, 1f},
                new Color[]{new Color(200, 245, 255, 100), new Color(200, 245, 255, 0)}));
        g.fill(cone);
        AffineTransform old = g.getTransform();
        g.translate(cx, cy);
        g.rotate(Math.atan2(cam.dirY(), cam.dirX()));
        double ar = Math.max(3.6 * k, cs * 0.85);
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(ar, 0);
        arrow.lineTo(-ar * 0.75, ar * 0.72);
        arrow.lineTo(-ar * 0.35, 0);
        arrow.lineTo(-ar * 0.75, -ar * 0.72);
        arrow.closePath();
        g.setColor(new Color(255, 255, 255, 250));
        g.fill(arrow);
        g.setColor(new Color(60, 200, 255));
        g.setStroke(new BasicStroke((float) Math.max(1.1, 1.1 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(arrow);
        g.setTransform(old);

        drawFooter(g, st, guide, routeLen, px, py, pw, ph, pad, k, big);
    }

    // ===================================================================== rodapé
    private void drawFooter(Graphics2D g, GameState st, GuideTarget guide, double routeLen,
                            double px, double py, double pw, double ph, double pad, double k, boolean big) {
        Font gf = HudStyle.ui(Weight.MEDIUM, 10.5 * k);
        String txt;
        Color accent = AMBER;
        if (guide != null) {
            txt = guide.label();
            accent = guideColor(guide);
        } else {
            txt = st.phase() == GameState.Phase.PLAYING ? "explore a estação" : "";
        }
        double rowTop = py + ph - (big ? 56 : 33) * k;
        String dist = routeLen >= 0 ? Math.max(1, Math.round(routeLen)) + " m" : "";
        double distW = 0;
        Font df = HudStyle.ui(Weight.BOLD, 9.5 * k);
        if (!dist.isEmpty()) distW = HudStyle.width(g, df, dist) + 14 * k;
        double avail = pw - 2 * pad - 14 * k - distW - 6 * k;
        List<String> lines = HudStyle.wrap(g, gf, txt, avail);
        if (lines.size() > 2) {
            lines = new ArrayList<>(lines.subList(0, 2));
            String l2 = lines.get(1);
            while (HudStyle.width(g, gf, l2 + "…") > avail && l2.length() > 3) l2 = l2.substring(0, l2.length() - 1);
            lines.set(1, l2 + "…");
        }
        // marcador de rota (seta) na cor do objetivo
        double ix = px + pad + 4 * k, iy = rowTop + 7 * k;
        Path2D chev = new Path2D.Double();
        chev.moveTo(ix - 3 * k, iy - 4 * k);
        chev.lineTo(ix + 3 * k, iy);
        chev.lineTo(ix - 3 * k, iy + 4 * k);
        g.setColor(accent);
        g.setStroke(new BasicStroke((float) (1.8 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(chev);
        double ty = rowTop + 10.5 * k;
        for (String l : lines) {
            HudStyle.text(g, l, px + pad + 14 * k, ty, gf, HudStyle.alpha(new Color(255, 240, 200), 245));
            ty += 13 * k;
        }
        if (!dist.isEmpty()) {
            double bx = px + pw - pad - distW + 2 * k, by = rowTop;
            HudStyle.pill(g, bx, by, distW - 2 * k, 15 * k, HudStyle.alpha(accent, 34), HudStyle.alpha(accent, 150));
            HudStyle.text(g, dist, bx + 7 * k, by + 11 * k, df, HudStyle.alpha(accent, 255));
        }

        if (big) drawLegend(g, px, py, pw, ph, pad, k);
    }

    private void drawLegend(Graphics2D g, double px, double py, double pw, double ph, double pad, double k) {
        Font lf = HudStyle.ui(Weight.REGULAR, 9.5 * k);
        Color legend = new Color(170, 200, 215);
        double ly = py + ph - 12 * k;
        double lx = px + pad;
        String[] names = {"energia", "oxigênio", "núcleo", "painel", "brecha", "eclusa", "tripulante", "drone", "rota"};
        for (int i = 0; i < names.length; i++) {
            double my2 = ly - 3.5 * k;
            switch (i) {
                case 0 -> drawItem(g, lx + 4 * k, my2, 3.6 * k, CELL_COL, true);
                case 1 -> drawItem(g, lx + 4 * k, my2, 3.4 * k, O2_COL, false);
                case 2 -> { g.setColor(CORE_COL); g.fill(new Ellipse2D.Double(lx + 0.5 * k, my2 - 3.5 * k, 7 * k, 7 * k)); }
                case 3 -> { g.setColor(AMBER); g.fill(new RoundRectangle2D.Double(lx + 1 * k, my2 - 3 * k, 6 * k, 6 * k, 2, 2)); }
                case 4 -> { g.setColor(ALERT); g.setStroke(new BasicStroke((float) (1.3 * k))); g.draw(new Ellipse2D.Double(lx + 1 * k, my2 - 3 * k, 6 * k, 6 * k)); }
                case 5 -> { g.setColor(new Color(255, 206, 120)); g.fill(new RoundRectangle2D.Double(lx + 3 * k, my2 - 4 * k, 2.4 * k, 8 * k, 3, 3)); }
                case 6 -> {
                    g.setColor(HudStyle.rgb(CrewMember.suitRgb(0))); g.fill(new Ellipse2D.Double(lx + 0.2 * k, my2 - 3.6 * k, 2.8 * k, 2.8 * k));
                    g.setColor(HudStyle.rgb(CrewMember.suitRgb(1))); g.fill(new Ellipse2D.Double(lx + 2.6 * k, my2 - 3.6 * k, 2.8 * k, 2.8 * k));
                    g.setColor(HudStyle.rgb(CrewMember.suitRgb(2))); g.fill(new Ellipse2D.Double(lx + 5.0 * k, my2 - 3.6 * k, 2.8 * k, 2.8 * k));
                    g.setColor(HudStyle.rgb(CrewMember.suitRgb(0))); g.fill(new RoundRectangle2D.Double(lx + 0.2 * k, my2 + 0.2 * k, 7.6 * k, 3.4 * k, 4, 4));
                }
                case 7 -> { AffineTransform ot = g.getTransform(); g.translate(lx + 4 * k, my2); g.rotate(Math.PI / 4); g.setColor(ALERT); g.fill(new Rectangle2D.Double(-2.6 * k, -2.6 * k, 5.2 * k, 5.2 * k)); g.setTransform(ot); }
                default -> {
                    g.setColor(AMBER);
                    g.setStroke(new BasicStroke((float) (1.8 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.draw(new Line2D.Double(lx, my2, lx + 7 * k, my2));
                    Path2D c = new Path2D.Double();
                    c.moveTo(lx + 3.4 * k, my2 - 2.6 * k); c.lineTo(lx + 6.6 * k, my2); c.lineTo(lx + 3.4 * k, my2 + 2.6 * k);
                    g.draw(c);
                }
            }
            g.setFont(lf);
            g.setColor(legend);
            g.drawString(names[i], (float) (lx + 11 * k), (float) ly);
            lx += 11 * k + HudStyle.width(g, lf, names[i]) + 11 * k;
        }
    }

    static Color guideColor(GuideTarget gd) {
        if (gd.rgb() >= 0) return HudStyle.rgb(gd.rgb());
        return switch (gd.kind()) {
            case OXYGEN -> O2_COL;
            case PANEL -> AMBER;
            case CORE -> CORE_COL;
            case CREW -> new Color(255, 170, 70);
            case CELL -> CELL_COL;
        };
    }

    // ===================================================================== rota
    /**
     * Pontos da rota (em células): posição do jogador, centros das células do caminho e o destino. Segue as
     * passagens; devolve vazio se o destino não for alcançável.
     */
    List<double[]> routePoints(GameState st, GuideTarget gd) {
        GameMap map = st.map();
        Camera cam = st.camera();
        int sx = (int) Math.floor(cam.x()), sy = (int) Math.floor(cam.y());
        int gx = (int) Math.floor(gd.x()), gy = (int) Math.floor(gd.y());
        long key = ((long) sx << 48) ^ ((long) sy << 32) ^ ((long) gx << 16) ^ gy;
        if (key != routeKey || cacheMap != map) {
            routeKey = key;
            routeCells = map.route(cam.x(), cam.y(), gd.x(), gd.y());
        }
        List<double[]> pts = new ArrayList<>();
        if (routeCells.isEmpty()) return pts;
        pts.add(new double[]{cam.x(), cam.y()});
        for (int i = 1; i < routeCells.size(); i++) pts.add(routeCells.get(i));
        boolean goalWalkable = GameMap.isWalkable(map.cell(gx, gy));
        if (goalWalkable && pts.size() >= 2) pts.set(pts.size() - 1, new double[]{gd.x(), gd.y()});
        else pts.add(new double[]{gd.x(), gd.y()});
        return simplify(pts);
    }

    /** Remove os pontos intermediários em linha reta: só ficam o início, os cantos e o fim. */
    static List<double[]> simplify(List<double[]> raw) {
        List<double[]> in = new ArrayList<>();                   // descarta pontos repetidos (jogador no centro da célula)
        for (double[] p : raw) {
            if (!in.isEmpty() && Math.hypot(p[0] - in.get(in.size() - 1)[0], p[1] - in.get(in.size() - 1)[1]) < 1e-6) continue;
            in.add(p);
        }
        if (in.size() <= 2) return in;
        List<double[]> out = new ArrayList<>();
        out.add(in.get(0));
        for (int i = 1; i < in.size() - 1; i++) {
            double[] a = out.get(out.size() - 1), b = in.get(i), c = in.get(i + 1);
            double ux = b[0] - a[0], uy = b[1] - a[1], vx = c[0] - b[0], vy = c[1] - b[1];
            double cross = ux * vy - uy * vx, dot = ux * vx + uy * vy;
            if (Math.abs(cross) < 1e-6 && dot > 0) continue;
            out.add(b);
        }
        out.add(in.get(in.size() - 1));
        return out;
    }

    static double length(List<double[]> pts) {
        double len = 0;
        for (int i = 1; i < pts.size(); i++) len += Math.hypot(pts.get(i)[0] - pts.get(i - 1)[0], pts.get(i)[1] - pts.get(i - 1)[1]);
        return len;
    }

    /** Desenha a rota e devolve o comprimento em células (metros), ou -1 se não houver caminho. */
    private double drawRoute(Graphics2D g, GameState st, GuideTarget gd, double mx, double my, double cs, double k, double pulse) {
        List<double[]> pts = routePoints(st, gd);
        if (pts.size() < 2) return -1;
        double meters = length(pts);
        Color acc = guideColor(gd);

        // polilinha em pixels, com cantos arredondados
        List<double[]> poly = new ArrayList<>();
        double rad = cs * 0.42;
        poly.add(new double[]{mx + pts.get(0)[0] * cs, my + pts.get(0)[1] * cs});
        for (int i = 1; i < pts.size() - 1; i++) {
            double[] a = pts.get(i - 1), p = pts.get(i), b = pts.get(i + 1);
            double l1 = Math.hypot(p[0] - a[0], p[1] - a[1]) * cs, l2 = Math.hypot(b[0] - p[0], b[1] - p[1]) * cs;
            double r = Math.min(rad, Math.min(l1, l2) / 2);
            double pxx = mx + p[0] * cs, pyy = my + p[1] * cs;
            double ex = pxx + (a[0] - p[0]) * cs / l1 * r, ey = pyy + (a[1] - p[1]) * cs / l1 * r;
            double qx = pxx + (b[0] - p[0]) * cs / l2 * r, qy = pyy + (b[1] - p[1]) * cs / l2 * r;
            poly.add(new double[]{ex, ey});
            for (int s = 1; s < 6; s++) {
                double t = s / 6.0, u = 1 - t;
                poly.add(new double[]{u * u * ex + 2 * u * t * pxx + t * t * qx, u * u * ey + 2 * u * t * pyy + t * t * qy});
            }
            poly.add(new double[]{qx, qy});
        }
        double[] last = pts.get(pts.size() - 1);
        poly.add(new double[]{mx + last[0] * cs, my + last[1] * cs});

        Path2D path = new Path2D.Double();
        path.moveTo(poly.get(0)[0], poly.get(0)[1]);
        for (int i = 1; i < poly.size(); i++) path.lineTo(poly.get(i)[0], poly.get(i)[1]);

        double lw = Math.max(1.9 * k, cs * 0.22);
        g.setStroke(new BasicStroke((float) (lw * 3.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(HudStyle.alpha(acc, 38));
        g.draw(path);
        g.setStroke(new BasicStroke((float) (lw + 2.2 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0, 8, 16, 150));
        g.draw(path);
        g.setStroke(new BasicStroke((float) lw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(HudStyle.alpha(acc, 235));
        g.draw(path);

        // setas que fluem na direção do destino
        double total = 0;
        double[] cum = new double[poly.size()];
        for (int i = 1; i < poly.size(); i++) {
            total += Math.hypot(poly.get(i)[0] - poly.get(i - 1)[0], poly.get(i)[1] - poly.get(i - 1)[1]);
            cum[i] = total;
        }
        double spacing = Math.max(11 * k, cs * 1.5);
        double offset = (st.clock() * cs * 3.0) % spacing;
        int seg = 1;
        AffineTransform old = g.getTransform();
        for (double s = offset; s < total - lw * 2; s += spacing) {
            while (seg < poly.size() - 1 && cum[seg] < s) seg++;
            double[] a = poly.get(seg - 1), b = poly.get(seg);
            double segLen = cum[seg] - cum[seg - 1];
            if (segLen < 1e-6) continue;
            double f = (s - cum[seg - 1]) / segLen;
            double x = a[0] + (b[0] - a[0]) * f, y = a[1] + (b[1] - a[1]) * f;
            double ang = Math.atan2(b[1] - a[1], b[0] - a[0]);
            g.translate(x, y);
            g.rotate(ang);
            double cr = lw * 1.25;
            Path2D c = new Path2D.Double();
            c.moveTo(-cr * 0.6, -cr);
            c.lineTo(cr * 0.7, 0);
            c.lineTo(-cr * 0.6, cr);
            g.setStroke(new BasicStroke((float) Math.max(1.1, lw * 0.55), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(255, 255, 255, 235));
            g.draw(c);
            g.setTransform(old);
        }

        // destino: anel pulsante
        double gx = mx + gd.x() * cs, gy = my + gd.y() * cs;
        double rr = Math.max(3 * k, cs * 0.6) * (1.5 + 0.6 * pulse);
        g.setColor(HudStyle.alpha(acc, 210 - 110 * pulse));
        g.setStroke(new BasicStroke((float) Math.max(1.2, 1.3 * k)));
        g.draw(new Ellipse2D.Double(gx - rr, gy - rr, rr * 2, rr * 2));
        return meters;
    }

    // ===================================================================== planta
    /** Item do minimapa: losango para célula de energia, círculo com anel para cilindro de oxigênio. */
    static void drawItem(Graphics2D g, double x, double y, double r, Color c, boolean energy) {
        g.setColor(c);
        if (energy) {
            Path2D d = new Path2D.Double();
            d.moveTo(x, y - r * 1.2);
            d.lineTo(x + r * 0.9, y);
            d.lineTo(x, y + r * 1.2);
            d.lineTo(x - r * 0.9, y);
            d.closePath();
            g.fill(d);
            g.setColor(new Color(255, 255, 255, 140));
            g.setStroke(new BasicStroke((float) Math.max(0.8, r * 0.18)));
            g.draw(d);
        } else {
            g.fill(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
            g.setColor(new Color(255, 255, 255, 170));
            g.setStroke(new BasicStroke((float) Math.max(0.8, r * 0.2)));
            g.draw(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
            g.fill(new Ellipse2D.Double(x - r * 0.3, y - r * 0.3, r * 0.6, r * 0.6));
        }
    }

    /**
     * Desenha (ou reaproveita) a planta estática: passagens com piso colorido pelo estado de energia do setor,
     * paredes bem marcadas e eclusas em destaque. Refaz quando algo é descoberto ou a energia de um setor muda.
     * As áreas ainda não exploradas aparecem esmaecidas, mas com o desenho das passagens legível.
     */
    private void ensureMapLayer(GameState st, double cs, int iw, int ih) {
        GameMap map = st.map();
        int sig = 17;
        for (int s = 0; s < Math.max(1, map.sectorCount()); s++) sig = sig * 31 + (int) (st.glowAt(s) * 12);
        if (mapCache != null && cacheMap == map && cacheVersion == st.exploredVersion()
                && cacheRecovery == sig && Math.abs(cacheCs - cs) < 1e-6
                && mapCache.getWidth() == iw && mapCache.getHeight() == ih) {
            return;
        }
        cacheMap = map; cacheVersion = st.exploredVersion(); cacheRecovery = sig; cacheCs = cs;
        mapCache = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
        Graphics2D m = mapCache.createGraphics();
        m.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        Color noPower = new Color(206, 78, 74), onPower = new Color(70, 200, 232);
        Color edgeOff = new Color(255, 176, 156), edgeOn = new Color(196, 247, 255);
        Color ghostFill = new Color(150, 176, 204, 46);
        Color door = new Color(255, 206, 120);
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        // composição SRC: células vizinhas (que se sobrepõem em 0,7 px) substituem em vez de somar o alfa
        m.setComposite(AlphaComposite.Src);
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                if (!GameMap.isWalkable(map.cell(x, y))) continue;
                boolean ex = st.isExplored(x, y);
                Color f = HudStyle.mix(noPower, onPower, st.glowAt(map.sectorAt(x, y)));
                m.setColor(ex ? new Color(f.getRed(), f.getGreen(), f.getBlue(), 150) : ghostFill);
                m.fill(new Rectangle2D.Double(x * cs, y * cs, cs + 0.7, cs + 0.7));
            }
        }
        m.setComposite(AlphaComposite.SrcOver);
        // trama fina do piso, para dar escala às passagens
        if (cs >= 5) {
            m.setStroke(new BasicStroke(0.8f));
            for (int y = 0; y < map.height(); y++) {
                for (int x = 0; x < map.width(); x++) {
                    if (!GameMap.isWalkable(map.cell(x, y)) || !st.isExplored(x, y)) continue;
                    m.setColor(new Color(255, 255, 255, 16));
                    m.draw(new Rectangle2D.Double(x * cs + 0.4, y * cs + 0.4, cs - 0.8, cs - 0.8));
                }
            }
        }
        // paredes: contorno nítido de todas as passagens (mais forte onde já foi explorado)
        double wallW = Math.max(1.3, cs * 0.17);
        m.setStroke(new BasicStroke((float) wallW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                if (!GameMap.isWalkable(map.cell(x, y))) continue;
                boolean ex = st.isExplored(x, y);
                Color e = HudStyle.mix(edgeOff, edgeOn, st.glowAt(map.sectorAt(x, y)));
                m.setColor(ex ? new Color(e.getRed(), e.getGreen(), e.getBlue(), 235) : new Color(176, 200, 224, 96));
                for (int[] d : dirs) {
                    if (GameMap.isWalkable(map.cell(x + d[0], y + d[1]))) continue;
                    double x0 = x * cs, y0 = y * cs;
                    if (d[0] == -1) m.draw(new Line2D.Double(x0, y0, x0, y0 + cs));
                    else if (d[0] == 1) m.draw(new Line2D.Double(x0 + cs, y0, x0 + cs, y0 + cs));
                    else if (d[1] == -1) m.draw(new Line2D.Double(x0, y0, x0 + cs, y0));
                    else m.draw(new Line2D.Double(x0, y0 + cs, x0 + cs, y0 + cs));
                }
            }
        }
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                CellType t = map.cell(x, y);
                boolean ex = st.isExplored(x, y);
                double cx = (x + 0.5) * cs, cy = (y + 0.5) * cs;
                if (t == CellType.DOOR) {
                    boolean horizontalPassage = GameMap.isWalkable(map.cell(x - 1, y)) && GameMap.isWalkable(map.cell(x + 1, y));
                    double thick = Math.max(2.2, cs * 0.34), longSide = cs * 1.05;
                    m.setColor(ex ? door : HudStyle.alpha(door, 120));
                    if (horizontalPassage) m.fill(new RoundRectangle2D.Double(cx - thick / 2, cy - longSide / 2, thick, longSide, thick, thick));
                    else m.fill(new RoundRectangle2D.Double(cx - longSide / 2, cy - thick / 2, longSide, thick, thick, thick));
                } else if (t == CellType.CORE) {
                    double tr = cs * 0.8;
                    m.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (tr * 1.9), new float[]{0f, 1f},
                            new Color[]{new Color(110, 240, 255, 110), new Color(110, 240, 255, 0)}));
                    m.fill(new Ellipse2D.Double(cx - tr * 1.9, cy - tr * 1.9, tr * 3.8, tr * 3.8));
                    m.setColor(CORE_COL);
                    m.fill(new Ellipse2D.Double(cx - tr, cy - tr, tr * 2, tr * 2));
                    m.setColor(new Color(8, 30, 40));
                    m.fill(new Ellipse2D.Double(cx - tr * 0.36, cy - tr * 0.36, tr * 0.72, tr * 0.72));
                }
            }
        }
        m.dispose();
    }
}
