package pcub3d.render;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pcub3d.render.HudFonts.Weight;

/** Paleta e peças de desenho compartilhadas pela interface (vidro fosco, chips de tecla, barras, brilhos). */
final class HudStyle {
    static final Color TEXT = new Color(234, 245, 250);
    static final Color SUB = new Color(152, 180, 194);
    static final Color DIM = new Color(112, 138, 154);
    static final Color CYAN = new Color(112, 238, 255);
    static final Color AMBER = new Color(255, 196, 92);
    static final Color RED = new Color(255, 98, 86);
    static final Color GREEN = new Color(112, 244, 172);
    static final Color BLUE = new Color(132, 200, 255);

    private static final Map<Integer, BufferedImage> GLOWS = new HashMap<>();

    private HudStyle() { }

    // ------------------------------------------------------------------ cores
    static Color alpha(Color c, double a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.max(0, Math.min(255, a)));
    }

    static Color mix(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    static Color rgb(int rgb) { return new Color(rgb); }

    // ------------------------------------------------------------------ texto
    static double width(Graphics2D g, Font f, String s) {
        return f.getStringBounds(s, g.getFontRenderContext()).getWidth();
    }

    /** Texto com sombra suave (legível sobre qualquer fundo 3D). */
    static void text(Graphics2D g, String s, double x, double y, Font f, Color c) {
        g.setFont(f);
        g.setColor(new Color(0, 0, 0, Math.min(150, c.getAlpha() / 2)));
        g.drawString(s, (float) x, (float) (y + 1.2));
        g.setColor(c);
        g.drawString(s, (float) x, (float) y);
    }

    static void textRight(Graphics2D g, String s, double right, double y, Font f, Color c) {
        text(g, s, right - width(g, f, s), y, f, c);
    }

    static void textCentered(Graphics2D g, String s, double cx, double y, Font f, Color c) {
        text(g, s, cx - width(g, f, s) / 2, y, f, c);
    }

    static Font ui(Weight w, double size) { return HudFonts.get(w, size); }

    /** Rótulo pequeno em caixa-alta com espaçamento (estilo painel de nave). */
    static Font label(double size) { return HudFonts.get(Weight.MEDIUM, size, 0.14f); }

    static List<String> wrap(Graphics2D g, Font f, String text, double maxW) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ", -1)) {
            String trial = cur.length() == 0 ? word : cur + " " + word;
            if (width(g, f, trial) > maxW && cur.length() > 0) {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(trial);
            }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        return lines;
    }

    // ------------------------------------------------------------------ superfícies
    /** Cartão de vidro fosco com sombra, filete de luz no topo e borda fina na cor de destaque. */
    static void glass(Graphics2D g, double x, double y, double w, double h, double r, Color accent, double a) {
        for (int i = 3; i >= 1; i--) {
            g.setColor(new Color(0, 0, 0, 14));
            g.fill(new RoundRectangle2D.Double(x - i * 1.5, y - i * 1.5 + 3, w + i * 3, h + i * 3, r + i * 3, r + i * 3));
        }
        RoundRectangle2D box = new RoundRectangle2D.Double(x, y, w, h, r, r);
        g.setPaint(new LinearGradientPaint(new Point2D.Double(x, y), new Point2D.Double(x, y + h), new float[]{0f, 1f},
                new Color[]{new Color(18, 32, 48, (int) (205 * a)), new Color(6, 12, 22, (int) (222 * a))}));
        g.fill(box);
        g.setPaint(new LinearGradientPaint(new Point2D.Double(x, y), new Point2D.Double(x + w, y), new float[]{0f, 0.5f, 1f},
                new Color[]{alpha(accent, 150 * a), alpha(accent, 40 * a), alpha(accent, 12 * a)}));
        g.setStroke(new BasicStroke(1.1f));
        g.draw(box);
        g.setColor(new Color(255, 255, 255, (int) (22 * a)));
        g.setStroke(new BasicStroke(1f));
        g.draw(new RoundRectangle2D.Double(x + 0.5, y + 0.5, w - 1, h - 1, r - 1, r - 1));
    }

    static void pill(Graphics2D g, double x, double y, double w, double h, Color fill, Color border) {
        RoundRectangle2D p = new RoundRectangle2D.Double(x, y, w, h, h, h);
        g.setColor(fill);
        g.fill(p);
        g.setColor(border);
        g.setStroke(new BasicStroke(1f));
        g.draw(p);
    }

    /** Chip de tecla (ex.: [E]). Devolve a largura ocupada. */
    static double keyChip(Graphics2D g, String key, double x, double y, double size, Color accent) {
        Font f = ui(Weight.BOLD, size);
        double tw = width(g, f, key);
        double w = Math.max(size * 1.7, tw + size * 0.9), h = size * 1.7;
        RoundRectangle2D r = new RoundRectangle2D.Double(x, y, w, h, size * 0.5, size * 0.5);
        g.setColor(alpha(accent, 40));
        g.fill(r);
        g.setColor(alpha(accent, 190));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(r);
        g.setFont(f);
        g.setColor(accent);
        g.drawString(key, (float) (x + (w - tw) / 2), (float) (y + h * 0.5 + size * 0.36));
        return w;
    }

    /** Barra segmentada (estilo medidor de nave). */
    static void segBar(Graphics2D g, double x, double y, double w, double h, double frac, Color c, double k) {
        double seg = Math.max(4, 7 * k), gap = Math.max(1.5, 2 * k);
        int n = Math.max(6, (int) ((w + gap) / (seg + gap)));
        double sw = (w - gap * (n - 1)) / n;
        double fill = Math.max(0, Math.min(1, frac)) * n;
        for (int i = 0; i < n; i++) {
            double sx = x + i * (sw + gap);
            RoundRectangle2D r = new RoundRectangle2D.Double(sx, y, sw, h, h * 0.45, h * 0.45);
            g.setColor(new Color(255, 255, 255, 28));
            g.fill(r);
            double f = Math.max(0, Math.min(1, fill - i));
            if (f <= 0) continue;
            g.setColor(alpha(c, 255 * (0.55 + 0.45 * f)));
            g.fill(new RoundRectangle2D.Double(sx, y, sw * (f < 1 ? Math.max(0.35, f) : 1), h, h * 0.45, h * 0.45));
        }
    }

    // ------------------------------------------------------------------ brilhos
    /** Sprite radial branco-colorido em cache (para brilho de estrelas, sem recalcular gradientes a cada quadro). */
    static BufferedImage glow(Color c) {
        return GLOWS.computeIfAbsent(c.getRGB(), key -> {
            int n = 64;
            BufferedImage im = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = im.createGraphics();
            g.setPaint(new RadialGradientPaint(new Point2D.Double(n / 2.0, n / 2.0), n / 2f, new float[]{0f, 0.25f, 1f},
                    new Color[]{new Color(c.getRed(), c.getGreen(), c.getBlue(), 255),
                                new Color(c.getRed(), c.getGreen(), c.getBlue(), 110),
                                new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
            g.fillRect(0, 0, n, n);
            g.dispose();
            return im;
        });
    }

    static void drawGlow(Graphics2D g, double cx, double cy, double r, Color c, double alpha) {
        if (alpha <= 0.01) return;
        java.awt.Composite old = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, alpha)));
        g.drawImage(glow(c), (int) Math.round(cx - r), (int) Math.round(cy - r), (int) Math.round(r * 2), (int) Math.round(r * 2), null);
        g.setComposite(old);
    }

    /** Estrela de quatro pontas (brilho de estrela no céu). */
    static void sparkle(Graphics2D g, double cx, double cy, double r, Color c) {
        Path2D p = new Path2D.Double();
        double in = r * 0.18;
        p.moveTo(cx, cy - r);
        p.quadTo(cx + in, cy - in, cx + r, cy);
        p.quadTo(cx + in, cy + in, cx, cy + r);
        p.quadTo(cx - in, cy + in, cx - r, cy);
        p.quadTo(cx - in, cy - in, cx, cy - r);
        g.setColor(c);
        g.fill(p);
    }

    static void dot(Graphics2D g, double cx, double cy, double r, Color c) {
        g.setColor(c);
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
    }
}
