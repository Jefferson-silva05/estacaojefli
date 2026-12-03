package pcub3d.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

import pcub3d.model.Actor;
import pcub3d.model.CrewMember;
import pcub3d.model.GameState;
import pcub3d.render.HudFonts.Weight;

/**
 * Telas de título (abertura de fase e vitória): o céu da órbita ao fundo e títulos feitos de estrelas que reagem
 * ao ponteiro. O corpo do texto fica legível, mas as letras perto do ponteiro acendem como estrelas.
 */
final class TitleScreens {
    private final SkyField sky = new SkyField();
    private StarText title;
    private StarText title2;
    private long lastNanos = System.nanoTime();
    private double px = -9999, py = -9999;
    private boolean pointerIn;
    private boolean clicked;
    private double clickX, clickY;
    private int lastW, lastH;

    void setPointer(double x, double y) { px = x; py = y; pointerIn = true; }
    void clearPointer() { px = -9999; py = -9999; pointerIn = false; }
    void click(double x, double y) { clicked = true; clickX = x; clickY = y; }

    /** Avança o céu e as partículas; chamado uma vez por quadro das telas de título. */
    private double tick() {
        long now = System.nanoTime();
        double dt = Math.min(0.05, (now - lastNanos) / 1e9);
        lastNanos = now;
        return dt;
    }

    private StarText ensure(StarText cur, String text, double size, double step, Color a, Color b, long seed, int w, int h) {
        if (cur != null && cur.text().equals(text) && Math.abs(cur.fontSize() - size) < 0.6 && lastW == w && lastH == h) return cur;
        return new StarText(text, HudFonts.get(Weight.BOLD, size, 0.10f), step, a, b, seed, w, h);
    }

    // ===================================================================== abertura
    void drawIntro(Graphics2D g, GameState st, HudContext ctx, int w, int h, double k) {
        double dt = tick();
        sky.update(dt);
        sky.draw(g, w, h, k, px, py, true);

        boolean first = ctx.index() == 0;
        String head = first ? "ESTAÇÃO JEFLI" : "FASE " + (ctx.index() + 1);
        double size = (first ? 46 : 50) * k;
        title = ensure(title, head, size, Math.max(1.7, 2.1 * k), new Color(120, 232, 255), new Color(255, 255, 255), 11, w, h);
        lastW = w; lastH = h;
        double tx = (w - title.width()) / 2.0, ty = 30 * k;
        title.update(dt, tx, ty, px, py, k);
        if (clicked) { title.burst(tx, ty, clickX, clickY, k); sky.burst(clickX, clickY, k); clicked = false; }
        title.draw(g, tx, ty, 1.0);

        double y = ty + title.height() + 2 * k;
        Font sub = HudFonts.get(Weight.MEDIUM, 13 * k, 0.30f);
        String subtitle = first ? "BLACKOUT ORBITAL  ·  ENGENHEIRO DE MANUTENÇÃO" : ctx.level().title().toUpperCase();
        HudStyle.textCentered(g, subtitle, w / 2.0, y + 12 * k, sub, HudStyle.AMBER);
        y += 26 * k;
        if (first && ctx.count() > 1) {
            HudStyle.textCentered(g, "FASE 1 DE " + ctx.count() + "  ·  " + ctx.level().title().toUpperCase(), w / 2.0, y + 8 * k,
                    HudFonts.get(Weight.MEDIUM, 10 * k, 0.20f), HudStyle.SUB);
            y += 18 * k;
        }

        // cartão com a história e o objetivo da fase
        double cw = Math.min(w - 40 * k, 700 * k), cx = (w - cw) / 2.0, pad = 18 * k;
        Font body = HudFonts.get(Weight.LIGHT, 12.6 * k);
        List<String> lines = new ArrayList<>();
        List<Integer> paraEnd = new ArrayList<>();
        List<String> paras = new ArrayList<>();
        if (first) {
            paras.add("Uma falha em cascata derrubou toda a energia da Estação JEFLI. Sem energia, o suporte de vida parou: "
                    + "o ar de cada setor está acabando e há brechas no casco deixando o oxigênio escapar.");
            paras.add("Você é o engenheiro de manutenção. Religue os painéis, sele as brechas, reanime os tripulantes presos "
                    + "(cada um pede uma célula de energia) e leve as demais células ao Núcleo. Drones avariados dão choque no "
                    + "escuro, mas se acalmam quando o setor é religado. O mapa traça o caminho até o próximo passo.");
        }
        paras.add(ctx.level().briefing());
        for (String p : paras) {
            lines.addAll(HudStyle.wrap(g, body, p, cw - 2 * pad));
            paraEnd.add(lines.size());
        }
        double lh = 18.5 * k;
        double ch = pad * 1.2 + lines.size() * lh + (paras.size() - 1) * 6 * k + 22 * k;
        HudStyle.glass(g, cx, y, cw, ch, 16 * k, HudStyle.CYAN, 0.92);
        double ly = y + pad + 10 * k;
        int pi = 0;
        for (int i = 0; i < lines.size(); i++) {
            drawInteractiveLine(g, lines.get(i), cx + pad, ly, body, new Color(222, 238, 244), k);
            ly += lh;
            if (pi < paraEnd.size() && i + 1 == paraEnd.get(pi)) { ly += 6 * k; pi++; }
        }
        String info = st.energyTotal() + " células de energia  ·  " + st.totalPanels() + " setores a religar";
        if (ctx.level().parSeconds() > 0) {
            info += String.format("  ·  3 estrelas em %d:%02d", ctx.level().parSeconds() / 60, ctx.level().parSeconds() % 60);
        }
        HudStyle.text(g, info, cx + pad, y + ch - 12 * k, HudFonts.get(Weight.MEDIUM, 11 * k), HudStyle.AMBER);
        y += ch + 14 * k;

        // tripulação desta fase: um retrato por personagem, cada um com a cor do seu traje
        y = drawCrewRow(g, st, w, y, k);

        // controles
        y = drawControls(g, w, y, k);

        double pulse = 0.65 + 0.35 * Math.sin(System.nanoTime() / 3.0e8);
        Font pf = HudFonts.get(Weight.BOLD, 15 * k, 0.06f);
        HudStyle.textCentered(g, "Pressione ENTER para começar", w / 2.0, Math.min(h - 18 * k, y + 20 * k), pf,
                HudStyle.alpha(HudStyle.AMBER, 255 * pulse));
        if (pointerIn) drawPointerHalo(g, k);
    }

    /** Linha de texto que reage ao ponteiro: as letras próximas acendem e se elevam como estrelas. */
    private void drawInteractiveLine(Graphics2D g, String line, double x, double y, Font f, Color c, double k) {
        double lw = HudStyle.width(g, f, line);
        double reach = 90 * k;
        if (!pointerIn || py < y - 26 * k || py > y + 18 * k || px < x - reach || px > x + lw + reach) {
            HudStyle.text(g, line, x, y, f, c);
            return;
        }
        g.setFont(f);
        double cx = x;
        for (int i = 0; i < line.length(); i++) {
            String ch = line.substring(i, i + 1);
            double cw = HudStyle.width(g, f, ch);
            double d = Math.hypot(px - (cx + cw / 2), py - (y - 5 * k));
            double near = Math.max(0, 1 - d / reach);
            if (near > 0.02 && !ch.isBlank()) {
                double lift = near * near * 5 * k;
                HudStyle.drawGlow(g, cx + cw / 2, y - 5 * k - lift, 13 * k * (0.6 + near), new Color(150, 235, 255), near * 0.8);
                g.setColor(HudStyle.mix(c, Color.WHITE, near));
                g.drawString(ch, (float) cx, (float) (y - lift));
                if (near > 0.55) HudStyle.sparkle(g, cx + cw / 2, y - 13 * k - lift, 3.2 * k * near, new Color(255, 255, 255, (int) (200 * near)));
            } else {
                g.setColor(new Color(0, 0, 0, 120));
                g.drawString(ch, (float) cx, (float) (y + 1.2));
                g.setColor(c);
                g.drawString(ch, (float) cx, (float) y);
            }
            cx += cw;
        }
    }

    private double drawCrewRow(Graphics2D g, GameState st, int w, double y, double k) {
        List<CrewMember> crew = new ArrayList<>();
        for (Actor a : st.actors()) if (a instanceof CrewMember c) crew.add(c);
        if (crew.isEmpty()) return y;
        HudStyle.textCentered(g, "TRIPULAÇÃO PRESA A BORDO", w / 2.0, y + 8 * k, HudFonts.get(Weight.MEDIUM, 9.5 * k, 0.24f), HudStyle.SUB);
        y += 16 * k;
        double slot = 150 * k, total = slot * crew.size();
        double x0 = (w - total) / 2.0;
        for (int i = 0; i < crew.size(); i++) {
            CrewMember c = crew.get(i);
            double cx = x0 + slot * i + slot / 2;
            double r = 17 * k;
            boolean hover = pointerIn && Math.hypot(px - cx, py - (y + r)) < r * 1.7;
            Color suit = HudStyle.rgb(c.suitRgb());
            HudStyle.drawGlow(g, cx - slot * 0.22, y + r, r * (hover ? 3.4 : 2.4), suit, hover ? 0.85 : 0.45);
            drawHelmet(g, cx - slot * 0.22, y + r, r, suit);
            double tx = cx - slot * 0.22 + r + 8 * k;
            HudStyle.text(g, c.name(), tx, y + r - 1 * k, HudFonts.get(Weight.BOLD, 13 * k), HudStyle.TEXT);
            HudStyle.text(g, c.role(), tx, y + r + 12 * k, HudFonts.get(Weight.LIGHT, 9.5 * k), HudStyle.alpha(suit, 255));
        }
        return y + 2 * 17 * k + 14 * k;
    }

    /** Retrato de capacete com o traje na cor do personagem. */
    static void drawHelmet(Graphics2D g, double cx, double cy, double r, Color suit) {
        Ellipse2D disc = new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2);
        g.setColor(new Color(24, 34, 52));
        g.fill(disc);
        java.awt.Shape old = g.getClip();
        g.setClip(disc);
        g.setColor(suit);
        g.fill(new Ellipse2D.Double(cx - r * 1.1, cy + r * 0.45, r * 2.2, r * 1.2));
        g.setClip(old);
        g.setColor(new Color(238, 242, 248));
        g.fill(new Ellipse2D.Double(cx - r * 0.62, cy - r * 0.72, r * 1.24, r * 1.24));
        g.setColor(new Color(12, 18, 32));
        g.fill(new Ellipse2D.Double(cx - r * 0.42, cy - r * 0.46, r * 0.84, r * 0.66));
        g.setColor(HudStyle.alpha(suit, 215));
        g.fill(new Ellipse2D.Double(cx - r * 0.3, cy - r * 0.36, r * 0.6, r * 0.42));
        g.setColor(HudStyle.alpha(suit, 240));
        g.setStroke(new BasicStroke((float) Math.max(1.5, r * 0.07)));
        g.draw(disc);
    }

    private double drawControls(Graphics2D g, int w, double y, double k) {
        String[][] keys = {
            {"W A S D", "mover"}, {"SHIFT", "correr"}, {"SETAS", "girar"}, {"E", "usar"},
            {"M", "mapa"}, {"H", "ocultar interface"}, {"N", "música"}, {"ESC", "sair"},
        };
        Font kf = HudFonts.get(Weight.BOLD, 10 * k), df = HudFonts.get(Weight.REGULAR, 10.5 * k);
        double[] widths = new double[keys.length];
        double total = 0, gap = 16 * k;
        for (int i = 0; i < keys.length; i++) {
            widths[i] = Math.max(17 * k, HudStyle.width(g, kf, keys[i][0]) + 10 * k) + 6 * k + HudStyle.width(g, df, keys[i][1]);
            total += widths[i] + gap;
        }
        // duas fileiras de quatro
        for (int row = 0; row < 2; row++) {
            double rowW = 0;
            for (int i = row * 4; i < row * 4 + 4; i++) rowW += widths[i] + gap;
            double x = (w - (rowW - gap)) / 2.0, yy = y + row * 24 * k;
            for (int i = row * 4; i < row * 4 + 4; i++) {
                double cw = HudStyle.keyChip(g, keys[i][0], x, yy, 10 * k, HudStyle.CYAN);
                HudStyle.text(g, keys[i][1], x + cw + 6 * k, yy + 14 * k, df, HudStyle.SUB);
                x += widths[i] + gap;
            }
        }
        return y + 48 * k;
    }

    private void drawPointerHalo(Graphics2D g, double k) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(px, py), (float) (26 * k), new float[]{0f, 1f},
                new Color[]{new Color(180, 240, 255, 70), new Color(180, 240, 255, 0)}));
        g.fill(new Ellipse2D.Double(px - 26 * k, py - 26 * k, 52 * k, 52 * k));
    }

    // ===================================================================== vitória
    void drawVictory(Graphics2D g, GameState st, HudContext ctx, int w, int h, double k) {
        double dt = tick();
        sky.update(dt);
        sky.draw(g, w, h, k, px, py, true);
        g.setColor(new Color(2, 20, 16, 120));
        g.fillRect(0, 0, w, h);

        boolean last = !ctx.hasNext();
        String head = last ? "ESTAÇÃO JEFLI ONLINE" : "FASE " + (ctx.index() + 1) + " CONCLUÍDA";
        double size = (last ? 38 : 42) * k;
        title2 = ensure(title2, head, size, Math.max(1.7, 2.1 * k), new Color(130, 255, 190), new Color(230, 255, 240), 23, w, h);
        lastW = w; lastH = h;
        double tx = (w - title2.width()) / 2.0, ty = last ? 40 * k : h / 2.0 - 140 * k;
        title2.update(dt, tx, ty, px, py, k);
        if (clicked) { title2.burst(tx, ty, clickX, clickY, k); sky.burst(clickX, clickY, k); clicked = false; }
        title2.draw(g, tx, ty, 1.0);
        double y = ty + title2.height() + 6 * k;

        int secs = (int) st.elapsed();
        if (last) {
            HudStyle.textCentered(g, "Você religou todos os setores. A Estação JEFLI voltou à vida!", w / 2.0, y + 8 * k,
                    HudFonts.get(Weight.LIGHT, 14 * k), HudStyle.TEXT);
            y += 30 * k;
            double total = 0;
            int starSum = 0;
            double cw = Math.min(w - 40 * k, 560 * k), cx = (w - cw) / 2.0;
            double rowH = 28 * k;
            double ch = ctx.count() * rowH + 20 * k;
            HudStyle.glass(g, cx, y, cw, ch, 16 * k, HudStyle.GREEN, 0.9);
            double ry = y + 10 * k + 19 * k;
            for (int i = 0; i < ctx.count(); i++) {
                total += ctx.times()[i];
                starSum += ctx.stars()[i];
                HudStyle.text(g, (i + 1) + ".  " + ctx.titles()[i], cx + 18 * k, ry, HudFonts.get(Weight.REGULAR, 13 * k), HudStyle.TEXT);
                int ts = (int) ctx.times()[i];
                HudStyle.text(g, String.format("%02d:%02d", ts / 60, ts % 60), cx + cw - 150 * k, ry, HudFonts.get(Weight.MEDIUM, 12.5 * k), HudStyle.SUB);
                drawStars(g, cx + cw - 56 * k, ry - 4.5 * k, 7 * k, ctx.stars()[i]);
                ry += rowH;
            }
            y += ch + 24 * k;
            int tt = (int) total;
            HudStyle.textCentered(g, String.format("Tempo total  %02d:%02d     ·     Estrelas  %d/%d", tt / 60, tt % 60, starSum, ctx.count() * 3),
                    w / 2.0, y, HudFonts.get(Weight.BOLD, 16 * k), HudStyle.GREEN);
            y += 34 * k;
            y = drawCrewThanks(g, st, w, y, k);
            HudStyle.textCentered(g, "ENTER: jogar a campanha de novo     ESC: sair", w / 2.0, Math.min(h - 18 * k, y + 14 * k),
                    HudFonts.get(Weight.BOLD, 14 * k, 0.04f), HudStyle.AMBER);
        } else {
            HudStyle.textCentered(g, "Missão cumprida: " + ctx.level().title() + ".", w / 2.0, y + 10 * k, HudFonts.get(Weight.LIGHT, 15 * k), HudStyle.TEXT);
            y += 46 * k;
            drawStars(g, w / 2.0, y, 19 * k, ctx.stars()[ctx.index()]);
            y += 40 * k;
            HudStyle.textCentered(g, String.format("Tempo %02d:%02d    ·    3 estrelas até %d:%02d", secs / 60, secs % 60,
                    ctx.level().parSeconds() / 60, ctx.level().parSeconds() % 60), w / 2.0, y, HudFonts.get(Weight.MEDIUM, 13 * k), HudStyle.SUB);
            y += 26 * k;
            y = drawCrewThanks(g, st, w, y, k);
            HudStyle.textCentered(g, "ENTER: próxima fase  —  " + ctx.nextTitle(), w / 2.0, y + 18 * k,
                    HudFonts.get(Weight.BOLD, 14.5 * k, 0.04f), HudStyle.AMBER);
        }
        if (pointerIn) drawPointerHalo(g, k);
    }

    /** Os tripulantes salvos nesta fase, lado a lado, cada um na cor do seu traje. */
    private double drawCrewThanks(Graphics2D g, GameState st, int w, double y, double k) {
        List<CrewMember> crew = new ArrayList<>();
        for (Actor a : st.actors()) if (a instanceof CrewMember c) crew.add(c);
        if (crew.isEmpty()) return y;
        double slot = 96 * k, x0 = (w - slot * crew.size()) / 2.0, r = 15 * k;
        for (int i = 0; i < crew.size(); i++) {
            CrewMember c = crew.get(i);
            double cx = x0 + slot * i + slot / 2;
            Color suit = HudStyle.rgb(c.suitRgb());
            HudStyle.drawGlow(g, cx, y + r, r * 2.6, suit, 0.5);
            drawHelmet(g, cx, y + r, r, suit);
            HudStyle.textCentered(g, c.name(), cx, y + r * 2 + 14 * k, HudFonts.get(Weight.MEDIUM, 11.5 * k), HudStyle.TEXT);
        }
        return y + r * 2 + 22 * k;
    }

    /** Estrelas desenhadas como polígonos (não depende de glifos da fonte). */
    static void drawStars(Graphics2D g, double cx, double cy, double r, int filled) {
        double gap = r * 2.6;
        for (int i = 0; i < 3; i++) {
            double x = cx + (i - 1) * gap;
            Path2D star = new Path2D.Double();
            for (int p = 0; p < 10; p++) {
                double ang = -Math.PI / 2 + p * Math.PI / 5;
                double rad = p % 2 == 0 ? r : r * 0.45;
                double sx = x + Math.cos(ang) * rad, sy = cy + Math.sin(ang) * rad;
                if (p == 0) star.moveTo(sx, sy); else star.lineTo(sx, sy);
            }
            star.closePath();
            if (i < filled) HudStyle.drawGlow(g, x, cy, r * 2.2, new Color(255, 212, 80), 0.55);
            g.setColor(i < filled ? new Color(255, 212, 80) : new Color(255, 255, 255, 40));
            g.fill(star);
            g.setColor(i < filled ? new Color(255, 245, 190) : new Color(255, 255, 255, 80));
            g.setStroke(new BasicStroke((float) Math.max(1, r * 0.1)));
            g.draw(star);
        }
    }
}
