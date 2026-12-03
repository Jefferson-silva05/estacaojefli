package pcub3d.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Céu da Estação JEFLI visto da órbita: estrelas cintilantes que giram devagar (a estação circula o planeta),
 * a curva do planeta com a atmosfera e luzes de cidades, o amanhecer orbital, a rota da própria estação e estrelas
 * cadentes. É interativo: o ponteiro "acende" as estrelas próximas e liga-as por linhas (constelação), e um clique
 * solta uma chuva de brilhos.
 */
public final class SkyField {
    private static final int STAR_COUNT = 460;
    private static final Color[] TINTS = {
        new Color(255, 255, 255), new Color(200, 224, 255), new Color(170, 206, 255), new Color(255, 236, 200), new Color(255, 214, 170)
    };

    private static final class Star {
        double r, angle, speed, size, phase, freq;
        int tint;
        boolean glint;
    }

    private static final class Spark {
        double x, y, vx, vy, life, max, size;
    }

    private final Star[] stars = new Star[STAR_COUNT];
    private final double[][] cityLights = new double[110][3];   // ângulo na superfície, distância do topo, fase
    private final List<Spark> sparks = new ArrayList<>();
    private final Random rnd = new Random(2026);
    private double t;
    private double shootIn = 2.5, shootLife, shootX, shootY, shootVx, shootVy;

    public SkyField() {
        for (int i = 0; i < stars.length; i++) {
            Star s = new Star();
            s.r = 0.08 + Math.pow(rnd.nextDouble(), 0.8) * 2.3;      // em alturas de tela, a partir do polo de rotação
            s.angle = rnd.nextDouble() * Math.PI * 2;
            double depth = rnd.nextDouble();
            s.speed = 0.012 + 0.016 * depth;                          // camadas com velocidades diferentes (paralaxe)
            s.size = 0.5 + depth * depth * 1.8;
            s.phase = rnd.nextDouble() * 6.28;
            s.freq = 0.6 + rnd.nextDouble() * 2.2;
            s.tint = rnd.nextInt(TINTS.length);
            s.glint = depth > 0.93;
            stars[i] = s;
        }
        for (double[] c : cityLights) {
            c[0] = (rnd.nextDouble() - 0.5) * 1.5;
            c[1] = Math.pow(rnd.nextDouble(), 1.4) * 0.16;
            c[2] = rnd.nextDouble() * 6.28;
        }
    }

    public double time() { return t; }

    public void update(double dt) {
        t += dt;
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark s = sparks.get(i);
            s.life -= dt;
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.vx *= 0.985;
            s.vy *= 0.985;
            if (s.life <= 0) sparks.remove(i);
        }
        if (shootLife > 0) {
            shootLife -= dt;
            shootX += shootVx * dt;
            shootY += shootVy * dt;
        } else {
            shootIn -= dt;
            if (shootIn <= 0) {
                shootLife = 0.8;
                shootIn = 4 + rnd.nextDouble() * 5;
                shootX = 0.15 + rnd.nextDouble() * 0.8;       // frações da tela
                shootY = rnd.nextDouble() * 0.35;
                double ang = Math.toRadians(150 + rnd.nextDouble() * 20);
                double sp = 0.9 + rnd.nextDouble() * 0.5;      // telas por segundo
                shootVx = Math.cos(ang) * sp;
                shootVy = Math.sin(ang) * sp * -1;
            }
        }
    }

    /** Clique: solta uma chuva de brilhos a partir do ponto. */
    public void burst(double x, double y, double k) {
        for (int i = 0; i < 18; i++) {
            Spark s = new Spark();
            double a = rnd.nextDouble() * Math.PI * 2, v = (40 + rnd.nextDouble() * 150) * k;
            s.x = x; s.y = y;
            s.vx = Math.cos(a) * v; s.vy = Math.sin(a) * v;
            s.max = s.life = 0.8 + rnd.nextDouble() * 0.9;
            s.size = (2.5 + rnd.nextDouble() * 4) * k;
            sparks.add(s);
        }
    }

    /**
     * Desenha o céu em toda a tela. Ponteiro em (px, py); fora da janela use um valor negativo grande.
     * {@code dawn} liga o amanhecer orbital e a rota da estação (telas de título).
     */
    public void draw(Graphics2D g, int w, int h, double k, double px, double py, boolean planet) {
        g.setPaint(new LinearGradientPaint(new Point2D.Double(0, 0), new Point2D.Double(0, h), new float[]{0f, 0.6f, 1f},
                new Color[]{new Color(2, 4, 12), new Color(4, 9, 22), new Color(8, 18, 40)}));
        g.fillRect(0, 0, w, h);

        // véu suave da Via Láctea (faixa diagonal que gira junto com o céu)
        double rot = t * 0.015;
        double cx = w / 2.0, cy = h * 1.1;
        java.awt.geom.AffineTransform old = g.getTransform();
        g.translate(cx, cy);
        g.rotate(rot * 0.7 - 0.5);
        g.setPaint(new LinearGradientPaint(new Point2D.Double(0, -h * 1.4), new Point2D.Double(0, -h * 0.4), new float[]{0f, 0.5f, 1f},
                new Color[]{new Color(120, 140, 255, 0), new Color(120, 150, 255, 20), new Color(120, 140, 255, 0)}));
        g.fillRect((int) (-w * 1.6), (int) (-h * 1.5), (int) (w * 3.2), (int) h);
        g.setTransform(old);

        // estrelas
        List<double[]> near = new ArrayList<>();
        double reach = 130 * k;
        for (Star s : stars) {
            double a = s.angle + t * s.speed;
            double x = cx + Math.cos(a) * s.r * h, y = cy + Math.sin(a) * s.r * h;
            if (x < -6 || x > w + 6 || y < -6 || y > h + 6) continue;
            double tw = 0.55 + 0.45 * Math.sin(t * s.freq + s.phase);
            double dx = px - x, dy = py - y, d = Math.hypot(dx, dy);
            double boost = 0;
            if (d < reach) {
                boost = 1 - d / reach;
                x += dx * 0.10 * boost;                       // as estrelas "se aproximam" do ponteiro
                y += dy * 0.10 * boost;
                near.add(new double[]{x, y, d});
            }
            Color base = TINTS[s.tint];
            double alpha = Math.min(1, (0.35 + 0.65 * tw) * (0.55 + s.size * 0.3) + boost * 0.6);
            double r = Math.max(0.7, s.size * k * (1 + boost * 0.9));
            if (s.glint || boost > 0.35) {
                HudStyle.drawGlow(g, x, y, r * 5.5, base, alpha * 0.55);
                HudStyle.sparkle(g, x, y, r * (3.0 + 1.5 * tw), HudStyle.alpha(base, 150 * alpha));
            }
            g.setColor(HudStyle.alpha(base, 255 * alpha));
            g.fill(new Ellipse2D.Double(x - r / 2, y - r / 2, r, r));
        }
        // constelação: linhas do ponteiro às estrelas mais próximas
        if (!near.isEmpty()) {
            near.sort((a, b) -> Double.compare(a[2], b[2]));
            g.setStroke(new BasicStroke((float) Math.max(0.8, k * 0.9)));
            for (int i = 0; i < Math.min(6, near.size()); i++) {
                double[] n = near.get(i);
                g.setColor(new Color(160, 230, 255, (int) (110 * (1 - n[2] / reach))));
                g.draw(new Line2D.Double(px, py, n[0], n[1]));
                if (i > 0) {
                    double[] p = near.get(i - 1);
                    g.setColor(new Color(160, 230, 255, (int) (50 * (1 - n[2] / reach))));
                    g.draw(new Line2D.Double(p[0], p[1], n[0], n[1]));
                }
            }
        }

        if (planet) drawPlanet(g, w, h, k);

        // estrela cadente
        if (shootLife > 0) {
            double f = shootLife / 0.8, x = shootX * w, y = shootY * h;
            double tx = x - shootVx * 0.12 * w, ty = y - shootVy * 0.12 * h;
            g.setPaint(new LinearGradientPaint(new Point2D.Double(x, y), new Point2D.Double(tx, ty), new float[]{0f, 1f},
                    new Color[]{new Color(255, 255, 255, (int) (230 * Math.sin(Math.PI * (1 - f)))), new Color(180, 220, 255, 0)}));
            g.setStroke(new BasicStroke((float) (1.6 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(x, y, tx, ty));
        }

        // brilhos de clique
        for (Spark s : sparks) {
            double f = s.life / s.max;
            Color c = HudStyle.alpha(new Color(190, 240, 255), 255 * f);
            HudStyle.drawGlow(g, s.x, s.y, s.size * 3, new Color(150, 220, 255), f * 0.6);
            HudStyle.sparkle(g, s.x, s.y, s.size * (0.6 + 0.6 * f), c);
        }
    }

    /** Curva do planeta com atmosfera, luzes de cidades, amanhecer orbital e a rota da estação. */
    private void drawPlanet(Graphics2D g, int w, int h, double k) {
        double R = w * 0.95, pcx = w / 2.0, pcy = h + R * 0.86;     // topo do planeta ~ 0,09 R acima da borda inferior
        double top = pcy - R;

        // atmosfera (anel de luz azul)
        float[] fr = {0f, 0.90f, 0.965f, 0.985f, 1f};
        g.setPaint(new RadialGradientPaint(new Point2D.Double(pcx, pcy), (float) (R * 1.09), fr,
                new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 0), new Color(60, 130, 255, 90), new Color(110, 190, 255, 120), new Color(110, 190, 255, 0)}));
        g.fill(new Ellipse2D.Double(pcx - R * 1.09, pcy - R * 1.09, R * 2.18, R * 2.18));
        // corpo
        g.setPaint(new RadialGradientPaint(new Point2D.Double(pcx, pcy - R * 0.2), (float) R, new float[]{0f, 0.82f, 1f},
                new Color[]{new Color(3, 8, 18), new Color(6, 16, 34), new Color(16, 44, 86)}));
        g.fill(new Ellipse2D.Double(pcx - R, pcy - R, R * 2, R * 2));
        // luzes das cidades (a superfície gira mais devagar que o céu)
        for (double[] c : cityLights) {
            double a = -Math.PI / 2 + ((c[0] + t * 0.0045 + 0.75) % 1.5 - 0.75);
            double rr = R - c[1] * R * 0.5;
            double x = pcx + Math.cos(a) * rr, y = pcy + Math.sin(a) * rr;
            if (y > h + 2 || y < top) continue;
            double tw = 0.5 + 0.5 * Math.sin(t * 1.3 + c[2]);
            g.setColor(new Color(255, 214, 140, (int) (70 + 140 * tw)));
            g.fill(new Ellipse2D.Double(x - 0.9 * k, y - 0.9 * k, 1.8 * k, 1.8 * k));
        }
        // amanhecer orbital: o sol surge na borda, cresce e se põe
        double phase = (t / 75.0) % 1.0;
        double sunA = -Math.PI / 2 + (phase - 0.5) * 1.1;
        double sx = pcx + Math.cos(sunA) * R, sy = pcy + Math.sin(sunA) * R;
        double glare = Math.sin(Math.PI * phase);
        glare = glare * glare;
        if (glare > 0.01) {
            g.setPaint(new RadialGradientPaint(new Point2D.Double(sx, sy), (float) (260 * k), new float[]{0f, 0.18f, 1f},
                    new Color[]{new Color(255, 244, 214, (int) (230 * glare)), new Color(255, 190, 120, (int) (120 * glare)), new Color(255, 160, 90, 0)}));
            g.fill(new Ellipse2D.Double(sx - 260 * k, sy - 260 * k, 520 * k, 520 * k));
            HudStyle.sparkle(g, sx, sy, 34 * k * glare, new Color(255, 250, 235, (int) (200 * glare)));
        }

        // rota da estação: arco tracejado sobre o limbo, com a JEFLI deslizando por ele
        double ox = w * 0.5, oy = top - 6 * k, rx = w * 0.46, ry = 54 * k;
        g.setColor(new Color(150, 220, 255, 46));
        g.setStroke(new BasicStroke((float) Math.max(1, k), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f,
                new float[]{(float) (3 * k), (float) (6 * k)}, (float) ((t * 6) % 100)));
        g.draw(new Arc2D.Double(ox - rx, oy - ry, rx * 2, ry * 2, 0, 180, Arc2D.OPEN));
        double ang = Math.PI - ((t / 38.0) % 1.0) * Math.PI;          // percorre o arco da esquerda para a direita
        double sx2 = ox + Math.cos(ang) * rx, sy2 = oy - Math.sin(ang) * ry;
        HudStyle.drawGlow(g, sx2, sy2, 16 * k, new Color(130, 235, 255), 0.9);
        g.setColor(new Color(235, 250, 255));
        g.fill(new java.awt.geom.Rectangle2D.Double(sx2 - 3.5 * k, sy2 - 1 * k, 7 * k, 2 * k));
        g.fill(new java.awt.geom.Rectangle2D.Double(sx2 - 1 * k, sy2 - 3 * k, 2 * k, 6 * k));
        if (((int) (t * 1.6)) % 2 == 0) HudStyle.dot(g, sx2, sy2 - 4.5 * k, 1.3 * k, new Color(255, 120, 100));
    }
}
