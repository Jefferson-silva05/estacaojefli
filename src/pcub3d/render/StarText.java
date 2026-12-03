package pcub3d.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Texto feito de estrelas. Cada letra é uma nuvem de pontos de luz que cintila e orbita de leve em torno da sua
 * posição; ao aparecer, as estrelas viajam do céu até formar as letras. Interativo: o ponteiro afasta as estrelas
 * (que depois voltam ao lugar), o clique espalha tudo numa explosão de brilho e uma onda de luz percorre o texto.
 */
public final class StarText {
    private static final class P {
        float hx, hy, x, y, vx, vy;
        float phase, freq, size, orbit, orbitSpeed, delay;
        boolean bright;
        Color color;
    }

    private final P[] ps;
    private final int width, height;
    private final String text;
    private final double fontSize;
    private double age;
    private final Ellipse2D.Float dot = new Ellipse2D.Float();

    /**
     * @param step distância entre as estrelas (px): menor = letras mais densas
     * @param left cor da esquerda do texto, {@code right} a da direita (gradiente), com alguns acentos âmbar
     */
    public StarText(String text, Font font, double step, Color left, Color right, long seed, int screenW, int screenH) {
        this.text = text;
        this.fontSize = font.getSize2D();
        BufferedImage probe = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setFont(font);
        FontMetrics fm = pg.getFontMetrics();
        int pad = 6;
        this.width = (int) Math.ceil(font.getStringBounds(text, pg.getFontRenderContext()).getWidth()) + pad * 2;
        this.height = fm.getAscent() + fm.getDescent() + pad * 2;
        int ascent = fm.getAscent();
        pg.dispose();

        BufferedImage mask = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = mask.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(font);
        g.setColor(Color.WHITE);
        g.drawString(text, pad, pad + ascent);
        g.dispose();

        Random rnd = new Random(seed);
        List<P> list = new ArrayList<>();
        for (double y = 0; y < height; y += step) {
            for (double x = 0; x < width; x += step) {
                int px = (int) Math.min(width - 1, x + rnd.nextDouble() * step * 0.6);
                int py = (int) Math.min(height - 1, y + rnd.nextDouble() * step * 0.6);
                if (((mask.getRGB(px, py) >>> 24) & 255) < 120) continue;
                P p = new P();
                p.hx = px;
                p.hy = py;
                p.x = (float) (rnd.nextDouble() * screenW - (screenW - width) / 2.0);   // nasce em algum ponto do céu
                p.y = (float) (rnd.nextDouble() * screenH - (screenH - height) / 2.0);
                p.phase = (float) (rnd.nextDouble() * 6.28);
                p.freq = (float) (0.8 + rnd.nextDouble() * 2.6);
                p.size = (float) (step * (0.50 + rnd.nextDouble() * 0.45));
                p.orbit = (float) (step * (0.10 + rnd.nextDouble() * 0.32));
                p.orbitSpeed = (float) ((0.5 + rnd.nextDouble() * 1.4) * (rnd.nextBoolean() ? 1 : -1));
                p.delay = (float) (px / (double) width * 0.9 + rnd.nextDouble() * 0.35);
                p.bright = rnd.nextDouble() < 0.035;
                double f = px / (double) width;
                Color c = HudStyle.mix(left, right, f);
                if (rnd.nextDouble() < 0.10) c = new Color(255, 226, 160);       // acentos quentes, como estrelas douradas
                p.color = c;
                list.add(p);
            }
        }
        this.ps = list.toArray(new P[0]);
    }

    public int width() { return width; }
    public int height() { return height; }
    public String text() { return text; }
    public double fontSize() { return fontSize; }
    public int count() { return ps.length; }

    /** Quanto o texto já se formou (0 a 1). */
    public double formed() { return Math.min(1, age / 2.0); }

    /**
     * Avança a física. (ox, oy) = canto do texto na tela; ponteiro em (px, py) no mesmo espaço;
     * {@code scale} acompanha o tamanho da tela.
     */
    public void update(double dt, double ox, double oy, double px, double py, double scale) {
        age += dt;
        double R = 80 * scale, R2 = R * R;
        double lx = px - ox, ly = py - oy;
        for (P p : ps) {
            if (age < p.delay * 0.7) continue;                     // letras da esquerda se formam primeiro
            double a = age * p.orbitSpeed + p.phase;
            double tx = p.hx + Math.cos(a) * p.orbit, ty = p.hy + Math.sin(a) * p.orbit;
            double ax = (tx - p.x) * 26 - p.vx * 5.5, ay = (ty - p.y) * 26 - p.vy * 5.5;
            double dx = p.x - lx, dy = p.y - ly, d2 = dx * dx + dy * dy;
            if (d2 < R2 && d2 > 0.01) {                            // o ponteiro afasta as estrelas
                double d = Math.sqrt(d2), f = (1 - d / R);
                ax += dx / d * f * f * 3600 * scale;
                ay += dy / d * f * f * 3600 * scale;
            }
            p.vx += ax * dt;
            p.vy += ay * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
        }
    }

    /** Clique: as estrelas próximas são lançadas para longe (e voltam). */
    public void burst(double ox, double oy, double px, double py, double scale) {
        double lx = px - ox, ly = py - oy, R = 190 * scale;
        for (P p : ps) {
            double dx = p.x - lx, dy = p.y - ly, d = Math.hypot(dx, dy);
            if (d > R) continue;
            double f = (1 - d / R) * (260 + 280 * ((p.phase * 7) % 1)) * scale;
            if (d < 0.01) { dx = 1; dy = 0; d = 1; }
            p.vx += dx / d * f;
            p.vy += dy / d * f;
        }
    }

    public void draw(Graphics2D g, double ox, double oy, double alpha) {
        double wave = (age * 0.22) % 1.4 - 0.2;                    // onda de luz que percorre o texto
        double form = formed();
        for (P p : ps) {
            double appear = Math.max(0, Math.min(1, (age - p.delay * 0.7) / 0.9));
            double tw = 0.5 + 0.5 * Math.sin(age * p.freq + p.phase);
            double disp = Math.hypot(p.x - p.hx, p.y - p.hy);
            double w = Math.exp(-Math.pow((p.hx / width - wave) / 0.06, 2));
            double a = (0.45 + 0.4 * tw + 0.6 * w + Math.min(0.5, disp * 0.02)) * (0.25 + 0.75 * appear) * alpha;
            a = Math.max(0, Math.min(1, a));
            double sz = p.size * (0.9 + 0.3 * tw + 0.5 * w);
            double x = ox + p.x, y = oy + p.y;
            if (p.bright) {
                HudStyle.drawGlow(g, x, y, sz * 3.6, p.color, a * 0.5);
                if (p.bright && form > 0.9) HudStyle.sparkle(g, x, y, sz * (1.8 + 1.0 * tw), HudStyle.alpha(Color.WHITE, 170 * a));
            }
            g.setColor(HudStyle.alpha(w > 0.5 ? Color.WHITE : p.color, 255 * a));
            dot.setFrame(x - sz / 2, y - sz / 2, sz, sz);
            g.fill(dot);
        }
    }
}
