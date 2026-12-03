package pcub3d.render;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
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
 * Camada de interface sobre a imagem 3D: painéis de status, minimapa guiado, mensagens, diálogos e telas de título.
 * Tudo, menos o minimapa (tecla M), pode ser escondido de uma vez com a tecla H para deixar a tela limpa.
 */
public final class HudRenderer {
    private static final Color CYAN = HudStyle.CYAN;
    private static final Color AMBER = HudStyle.AMBER;
    private static final Color TEXT = HudStyle.TEXT;
    private static final Color SUB = HudStyle.SUB;

    private final MinimapRenderer minimap = new MinimapRenderer();
    private final TitleScreens screens = new TitleScreens();
    private boolean hideInterface;
    private long toastNanos = Long.MIN_VALUE;
    private boolean showFps = false;
    /** Borda direita do minimapa compacto: mensagens e dicas nunca passam por baixo dele. */
    private double safeLeft = 0;

    /** Alterna o minimapa: compacto → grande → oculto. */
    public void toggleMinimap() { minimap.toggle(); }
    public void toggleFps() { showFps = !showFps; }

    /** Esconde / mostra todas as informações da tela (menos o minimapa, que tem a tecla M). */
    public void toggleInterface() {
        hideInterface = !hideInterface;
        toastNanos = System.nanoTime();
    }
    public boolean isInterfaceHidden() { return hideInterface; }

    /** Ponteiro do mouse (coordenadas do HUD); usado pelo texto de estrelas das telas de título. */
    public void setPointer(double x, double y) { screens.setPointer(x, y); }
    public void clearPointer() { screens.clearPointer(); }
    public void pointerPressed(double x, double y) { screens.click(x, y); }

    public void draw(Graphics2D g, GameState st, int w, int h, double fps) {
        draw(g, st, w, h, fps, HudContext.single("Estação JEFLI"));
    }

    public void draw(Graphics2D g, GameState st, int w, int h, double fps, HudContext ctx) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        double k = h / 600.0;

        if (st.phase() == GameState.Phase.PLAYING || st.phase() == GameState.Phase.VICTORY) {
            drawFlashes(g, st, w, h);
            if (!hideInterface) {
                drawStatus(g, st, w, k);
                drawLevelBadge(g, ctx, w, k, st.clock());
            }
            minimap.draw(g, st, w, h, k);
            safeLeft = minimap.safeLeft();
            if (!hideInterface) {
                drawMessages(g, st, w, h, k);
                drawDialogue(g, st, w, h, k);
                drawKeyLegend(g, ctx, w, h, k);
                drawCrosshair(g, w, h, k);
                String hint = st.interactionHint();
                if (hint != null) drawHint(g, hint, w, h, k);
                if (showFps) {
                    HudStyle.textRight(g, String.format("%.0f FPS", fps), w - 14 * k, 66 * k + 62 * k, HudStyle.ui(Weight.REGULAR, 10 * k), SUB);
                }
            }
            drawToast(g, w, h, k);
        }
        if (st.phase() == GameState.Phase.INTRO) screens.drawIntro(g, st, ctx, w, h, k);
        if (st.phase() == GameState.Phase.VICTORY) screens.drawVictory(g, st, ctx, w, h, k);
    }

    // ------------------------------------------------------------------- status
    private void drawStatus(Graphics2D g, GameState st, int w, double k) {
        int sector = st.currentSector();
        String status = st.sectorStatus(sector);
        Color sc = switch (status) {
            case "ONLINE" -> new Color(110, 245, 255);
            case "RESERVA" -> AMBER;
            default -> new Color(255, 96, 80);
        };

        // painel esquerdo: setor, estado de energia e oxigênio
        double px = 14 * k, py = 14 * k, pw = 284 * k, ph = 90 * k;
        HudStyle.glass(g, px, py, pw, ph, 14 * k, sc, 1);
        HudStyle.text(g, st.map().sectorName(sector), px + 16 * k, py + 26 * k, HudStyle.ui(Weight.BOLD, 14.5 * k), TEXT);
        Font cf = HudFonts.get(Weight.BOLD, 8.6 * k, 0.16f);
        double cw = HudStyle.width(g, cf, status) + 18 * k;
        double cx = px + pw - 14 * k - cw, cy = py + 11 * k;
        HudStyle.pill(g, cx, cy, cw, 17 * k, HudStyle.alpha(sc, 36), HudStyle.alpha(sc, 170));
        HudStyle.dot(g, cx + 8 * k, cy + 8.5 * k, 2.2 * k, sc);
        g.setFont(cf);
        g.setColor(sc);
        g.drawString(status, (float) (cx + 14 * k), (float) (cy + 12.2 * k));
        g.setColor(new Color(255, 255, 255, 26));
        g.setStroke(new BasicStroke(1f));
        g.draw(new Line2D.Double(px + 14 * k, py + 36 * k, px + pw - 14 * k, py + 36 * k));

        double o2 = st.oxygenFraction();
        boolean low = st.isOxygenLow();
        double blink = low ? 0.55 + 0.45 * Math.sin(st.clock() * 8) : 1.0;
        Color oc = low ? new Color(255, 90, 80) : (o2 < 0.55 ? AMBER : new Color(120, 235, 255));
        Color occ = HudStyle.alpha(oc, 255 * blink);
        HudStyle.text(g, "OXIGÊNIO", px + 16 * k, py + 55 * k, HudStyle.label(9 * k), SUB);
        String pct = (int) Math.round(st.oxygen()) + "%";
        Font vf = HudStyle.ui(Weight.BOLD, 17 * k);
        double vw = HudStyle.width(g, vf, pct);
        double vr = px + pw - 16 * k;
        HudStyle.textRight(g, pct, vr, py + 58 * k, vf, occ);
        double rate = st.oxygenRate();
        if (Math.abs(rate) > 0.05) {                          // seta de tendência (desenhada, sem depender da fonte)
            double ax = vr - vw - 12 * k, ay = py + 51.5 * k, s = 4.2 * k;
            Path2D tri = new Path2D.Double();
            if (rate > 0) { tri.moveTo(ax, ay - s); tri.lineTo(ax + s, ay + s * 0.7); tri.lineTo(ax - s, ay + s * 0.7); }
            else { tri.moveTo(ax, ay + s); tri.lineTo(ax + s, ay - s * 0.7); tri.lineTo(ax - s, ay - s * 0.7); }
            tri.closePath();
            g.setColor(rate > 0 ? HudStyle.GREEN : HudStyle.RED);
            g.fill(tri);
        }
        if (low) HudStyle.drawGlow(g, px + pw / 2, py + 68 * k, pw * 0.55, HudStyle.RED, 0.22 * blink);
        HudStyle.segBar(g, px + 16 * k, py + 66 * k, pw - 32 * k, 10 * k, o2, occ, k);

        // painel direito: religação da estação
        double rw = 304 * k, rh = 114 * k;
        double rx = w - rw - 14 * k, ry = 14 * k;
        HudStyle.glass(g, rx, ry, rw, rh, 14 * k, CYAN, 1);
        HudStyle.text(g, "ENERGIA DA ESTAÇÃO", rx + 16 * k, ry + 25 * k, HudFonts.get(Weight.BOLD, 10.2 * k, 0.12f), CYAN);
        int secs = (int) st.elapsed();
        HudStyle.textRight(g, String.format("%02d:%02d", secs / 60, secs % 60), rx + rw - 16 * k, ry + 25 * k, HudStyle.ui(Weight.MEDIUM, 11.5 * k), SUB);
        int cpct = (int) Math.round(st.recovery() * 100);
        double barW = rw - 32 * k - 40 * k;
        HudStyle.segBar(g, rx + 16 * k, ry + 34 * k, barW, 9 * k, st.recovery(), new Color(110, 235, 255), k);
        HudStyle.textRight(g, cpct + "%", rx + rw - 16 * k, ry + 43 * k, HudStyle.ui(Weight.BOLD, 12 * k), CYAN);

        double c1 = rx + 16 * k, c2 = rx + rw * 0.36, c3 = rx + rw * 0.69;
        Font lf = HudStyle.label(8.4 * k), vf2 = HudStyle.ui(Weight.BOLD, 15 * k);
        boolean coreDone = st.core().isRestored();
        HudStyle.text(g, "NÚCLEO", c1, ry + 62 * k, lf, SUB);
        HudStyle.text(g, st.core().delivered() + "/" + st.core().required(), c1, ry + 80 * k, vf2, coreDone ? HudStyle.GREEN : TEXT);
        HudStyle.text(g, "TRIPULAÇÃO", c2, ry + 62 * k, lf, SUB);
        drawCrewDots(g, st, c2, ry + 75 * k, k, vf2);
        HudStyle.text(g, "SETORES", c3, ry + 62 * k, lf, SUB);
        boolean allOn = st.activePanels() >= st.totalPanels();
        HudStyle.text(g, st.activePanels() + "/" + st.totalPanels(), c3, ry + 80 * k, vf2, allOn ? HudStyle.GREEN : TEXT);

        g.setColor(new Color(255, 255, 255, 26));
        g.draw(new Line2D.Double(rx + 14 * k, ry + 89 * k, rx + rw - 14 * k, ry + 89 * k));
        MinimapRenderer.drawItem(g, rx + 22 * k, ry + 100 * k, 3.6 * k, AMBER, true);
        Font sf = HudStyle.ui(Weight.REGULAR, 10.8 * k);
        HudStyle.text(g, "Carregando", rx + 32 * k, ry + 104 * k, sf, SUB);
        HudStyle.text(g, String.valueOf(st.carried()), rx + 32 * k + HudStyle.width(g, sf, "Carregando ") + 2 * k, ry + 104 * k,
                HudStyle.ui(Weight.BOLD, 11.5 * k), st.carried() > 0 ? AMBER : TEXT);
        String left = "Células no mapa  " + st.remainingCells();
        HudStyle.textRight(g, left, rx + rw - 16 * k, ry + 104 * k, sf, SUB);
    }

    /** Um ponto por tripulante, na cor do traje: cheio = reanimado, vazado = ainda preso. */
    private void drawCrewDots(Graphics2D g, GameState st, double x, double baseline, double k, Font vf) {
        if (st.crewTotal() == 0) {
            HudStyle.text(g, "—", x, baseline + 5 * k, vf, SUB);
            return;
        }
        double r = 5.2 * k, gap = 15 * k, cx = x + r, cy = baseline - 1 * k;
        for (Actor a : st.actors()) {
            if (!(a instanceof CrewMember c)) continue;
            Color suit = HudStyle.rgb(c.suitRgb());
            if (c.isRescued()) {
                HudStyle.drawGlow(g, cx, cy, r * 2.4, suit, 0.55);
                HudStyle.dot(g, cx, cy, r, suit);
            } else {
                g.setColor(HudStyle.alpha(suit, 215));
                g.setStroke(new BasicStroke((float) Math.max(1.4, 1.6 * k)));
                g.draw(new Ellipse2D.Double(cx - r + 0.7, cy - r + 0.7, 2 * r - 1.4, 2 * r - 1.4));
            }
            cx += gap;
        }
        Font nf = HudStyle.ui(Weight.MEDIUM, 10.5 * k);
        HudStyle.text(g, st.crewRescued() + "/" + st.crewTotal(), cx + 2 * k, baseline + 3.5 * k, nf, SUB);
    }

    // ------------------------------------------------------------------- mensagens
    private void drawMessages(Graphics2D g, GameState st, int w, int h, double k) {
        Font f = HudStyle.ui(Weight.REGULAR, 12.5 * k);
        boolean big = minimap.isBig();
        boolean boxVisible = !big && st.dialogue() != null;
        double y = h - 96 * k;
        List<GameState.Message> list = new ArrayList<>();
        for (GameState.Message m : st.messages()) {
            // as falas aparecem na caixa de diálogo; com o mapa grande viram uma linha comum
            if (m.speaker() == null || big) list.add(m);
        }
        int keep = boxVisible ? 1 : (big ? 2 : 4);
        if (list.size() > keep) list = new ArrayList<>(list.subList(list.size() - keep, list.size()));
        for (int i = list.size() - 1; i >= 0; i--) {
            GameState.Message m = list.get(i);
            String text = HudFonts.clean(m.speaker() != null ? m.speaker() + ": " + m.text() : m.text());
            double a = Math.min(1.0, m.ttl());
            double tw = HudStyle.width(g, f, text);
            double bw = tw + 34 * k, bh = 26 * k;
            double bx = Math.max((w - bw) / 2.0, safeLeft + 10 * k), by = y - 17 * k;
            AlphaComposite old = (AlphaComposite) g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
            HudStyle.glass(g, bx, by, bw, bh, bh, CYAN, 0.9);
            HudStyle.dot(g, bx + 13 * k, by + bh / 2, 2.6 * k, CYAN);
            HudStyle.text(g, text, bx + 23 * k, by + bh / 2 + 4.4 * k, f, TEXT);
            g.setComposite(old);
            y -= 31 * k;
        }
    }

    // ------------------------------------------------------------------- personagens: diálogo e clarões
    /** Caixa de diálogo com retrato (JEFLI ou tripulante na cor do traje) e texto que acende letra a letra, como estrelas. */
    private void drawDialogue(Graphics2D g, GameState st, int w, int h, double k) {
        GameState.Message m = st.dialogue();
        if (m == null || minimap.isBig()) return;
        boolean ai = "JEFLI".equals(m.speaker());
        CrewMember who = null;
        for (Actor a : st.actors()) if (a instanceof CrewMember c && c.name().equals(m.speaker())) who = c;
        Color accent = ai ? CYAN : (who != null ? HudStyle.rgb(who.suitRgb()) : AMBER);
        double a = Math.min(1.0, m.ttl() / 0.6);
        double boxW = Math.min(590 * k, w - safeLeft - 40 * k);
        double pr = 26 * k;
        double tx0 = 16 * k + pr * 2 + 14 * k;
        double maxW = boxW - tx0 - 18 * k;
        Font tf = HudStyle.ui(Weight.REGULAR, 13 * k);
        String full = HudFonts.clean(m.text());
        List<String> lines = HudStyle.wrap(g, tf, full, maxW);
        double lh = 18 * k;
        double bh = Math.max(76 * k, 46 * k + lines.size() * lh + 8 * k);
        double bx = Math.max(safeLeft + 12 * k, (w - boxW) / 2.0), by = h - 120 * k - bh;

        AlphaComposite old = (AlphaComposite) g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
        HudStyle.glass(g, bx, by, boxW, bh, 16 * k, accent, 1.05);

        double pcx = bx + 16 * k + pr, pcy = by + 16 * k + pr;
        drawPortrait(g, ai, who, pcx, pcy, pr, st.clock(), accent, k);

        double tx = bx + tx0;
        String name = ai ? "JEFLI" : m.speaker();
        String role = ai ? "IA da estação" : (who != null ? who.role() : "tripulante");
        Font nf = HudStyle.ui(Weight.BOLD, 12.8 * k);
        HudStyle.text(g, name, tx, by + 22 * k, nf, accent);
        HudStyle.text(g, role, tx + HudStyle.width(g, nf, name) + 9 * k, by + 22 * k, HudStyle.ui(Weight.LIGHT, 10.2 * k), SUB);

        int shown = Math.max(0, Math.min(full.length(), (int) ((6.5 - m.ttl()) * 60)));
        int remaining = shown;
        double ty = by + 42 * k;
        for (String line : lines) {
            if (remaining <= 0) break;
            int n = Math.min(line.length(), remaining);
            String part = line.substring(0, n);
            HudStyle.text(g, part, tx, ty, tf, TEXT);
            if (shown < full.length() && remaining <= line.length() + 1) {           // ponta do texto: letras "acendem" como estrelas
                int hot = 14;
                for (int i = Math.max(0, n - hot); i < n; i++) {
                    String ch = line.substring(i, i + 1);
                    if (ch.isBlank()) continue;
                    double heat = 1.0 - (n - 1 - i) / (double) hot;
                    double cx = tx + HudStyle.width(g, tf, line.substring(0, i));
                    double cw = HudStyle.width(g, tf, ch);
                    HudStyle.drawGlow(g, cx + cw / 2, ty - 5 * k, 12 * k * (0.4 + heat), accent, 0.55 * heat);
                    g.setFont(tf);
                    g.setColor(HudStyle.mix(TEXT, Color.WHITE, heat));
                    g.drawString(ch, (float) cx, (float) ty);
                }
                double ex = tx + HudStyle.width(g, tf, part);
                double tw = 0.6 + 0.4 * Math.sin(st.clock() * 16);
                HudStyle.sparkle(g, ex + 6 * k, ty - 5.5 * k, 5.5 * k * tw, Color.WHITE);
            }
            remaining -= line.length() + 1;
            ty += lh;
        }
        g.setComposite(old);
    }

    /** Retrato circular: orbe holográfico para a JEFLI; capacete com o traje na cor do personagem; anel com satélite em órbita. */
    private void drawPortrait(Graphics2D g, boolean ai, CrewMember who, double cx, double cy, double r, double clock, Color accent, double k) {
        Ellipse2D.Double disc = new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2);
        if (ai) {
            g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) r, new float[]{0f, 0.7f, 1f},
                    new Color[]{new Color(180, 255, 250), new Color(40, 170, 200), new Color(8, 50, 80)}));
            g.fill(disc);
            g.setStroke(new BasicStroke((float) Math.max(1.5, r * 0.08), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 2; i++) {
                double rr = r * (0.62 + 0.2 * i);
                g.setColor(new Color(220, 255, 255, 200));
                g.draw(new Arc2D.Double(cx - rr, cy - rr, rr * 2, rr * 2, (clock * (70 + 40 * i)) % 360 * (i == 0 ? 1 : -1), 110, Arc2D.OPEN));
            }
            double pr = r * (0.22 + 0.04 * Math.sin(clock * 4));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(cx - pr, cy - pr, pr * 2, pr * 2));
            g.setColor(new Color(120, 255, 235, 230));
            g.setStroke(new BasicStroke((float) Math.max(1.2, r * 0.07)));
            g.draw(disc);
        } else {
            TitleScreens.drawHelmet(g, cx, cy, r, who != null ? HudStyle.rgb(who.suitRgb()) : accent);
        }
        // anel de órbita com um satélite (a nave está em órbita!)
        double orr = r + 6 * k;
        g.setColor(HudStyle.alpha(accent, 55));
        g.setStroke(new BasicStroke(1f));
        g.draw(new Ellipse2D.Double(cx - orr, cy - orr, orr * 2, orr * 2));
        double ang = clock * 1.4;
        double sx = cx + Math.cos(ang) * orr, sy = cy + Math.sin(ang) * orr;
        HudStyle.drawGlow(g, sx, sy, 7 * k, accent, 0.9);
        HudStyle.dot(g, sx, sy, 1.9 * k, Color.WHITE);
    }

    /** Clarões de tela: âmbar ao coletar/reanimar e vermelho no choque do drone. */
    private void drawFlashes(Graphics2D g, GameState st, int w, int h) {
        double pf = st.pickupFlash(), hf = st.hitFlash();
        if (pf <= 0 && hf <= 0) return;
        float rad = (float) (Math.max(w, h) * 0.75);
        if (pf > 0) {
            g.setPaint(new RadialGradientPaint(new Point2D.Double(w / 2.0, h / 2.0), rad, new float[]{0.45f, 1f},
                    new Color[]{new Color(255, 205, 80, 0), new Color(255, 205, 80, (int) (110 * pf))}));
            g.fillRect(0, 0, w, h);
        }
        if (hf > 0) {
            g.setColor(new Color(255, 40, 30, (int) (70 * hf)));
            g.fillRect(0, 0, w, h);
            g.setPaint(new RadialGradientPaint(new Point2D.Double(w / 2.0, h / 2.0), rad, new float[]{0.3f, 1f},
                    new Color[]{new Color(255, 40, 30, 0), new Color(255, 40, 30, (int) (170 * hf))}));
            g.fillRect(0, 0, w, h);
        }
    }

    private void drawHint(Graphics2D g, String text, int w, int h, double k) {
        text = HudFonts.clean(text);
        String key = null;
        if (text.startsWith("[") && text.indexOf(']') > 0) {
            key = text.substring(1, text.indexOf(']'));
            text = text.substring(text.indexOf(']') + 1).trim();
        }
        Font f = HudStyle.ui(Weight.MEDIUM, 14 * k);
        double tw = HudStyle.width(g, f, text);
        double chip = key != null ? Math.max(26 * k, 24 * k) + 10 * k : 0;
        double bw = tw + chip + 34 * k, bh = 36 * k;
        double bx = Math.max((w - bw) / 2.0, safeLeft + 14 * k), by = h - 66 * k;
        HudStyle.glass(g, bx, by, bw, bh, 14 * k, AMBER, 1);
        double x = bx + 17 * k;
        if (key != null) {
            double cw = HudStyle.keyChip(g, key, x, by + (bh - 17 * k) / 2, 10 * k, AMBER);
            x += cw + 10 * k;
        }
        HudStyle.text(g, text, x, by + bh / 2 + 5 * k, f, new Color(255, 240, 205));
    }

    private void drawCrosshair(Graphics2D g, int w, int h, double k) {
        double r = Math.max(2, 2 * k);
        g.setColor(new Color(220, 255, 250, 170));
        g.fill(new Ellipse2D.Double(w / 2.0 - r, h / 2.0 - r, 2 * r, 2 * r));
        g.setColor(new Color(220, 255, 250, 60));
        g.setStroke(new BasicStroke((float) Math.max(1, k)));
        double rr = 9 * k;
        g.draw(new Ellipse2D.Double(w / 2.0 - rr, h / 2.0 - rr, rr * 2, rr * 2));
    }

    // ------------------------------------------------------------------- selo da fase / teclas / aviso
    private void drawLevelBadge(Graphics2D g, HudContext ctx, int w, double k, double clock) {
        String t = "FASE " + (ctx.index() + 1) + "/" + ctx.count() + "   ·   " + ctx.level().title();
        Font f = HudFonts.get(Weight.MEDIUM, 11.3 * k, 0.06f);
        double tw = HudStyle.width(g, f, t), bh = 28 * k, bw = tw + 58 * k;
        double bx = (w - bw) / 2.0, by = 14 * k;
        HudStyle.glass(g, bx, by, bw, bh, bh, CYAN, 0.85);
        // ícone de órbita: planeta com um satélite percorrendo a elipse
        double ox = bx + 19 * k, oy = by + bh / 2;
        AffineTransform old = g.getTransform();
        g.translate(ox, oy);
        g.rotate(-0.45);
        g.setColor(HudStyle.alpha(CYAN, 110));
        g.setStroke(new BasicStroke((float) Math.max(1, 1.1 * k)));
        g.draw(new Ellipse2D.Double(-9 * k, -3.6 * k, 18 * k, 7.2 * k));
        HudStyle.dot(g, Math.cos(clock * 1.6) * 9 * k, Math.sin(clock * 1.6) * 3.6 * k, 1.9 * k, Color.WHITE);
        g.setTransform(old);
        HudStyle.dot(g, ox, oy, 3.2 * k, new Color(90, 170, 255));
        HudStyle.text(g, t, bx + 38 * k, by + bh / 2 + 4 * k, f, TEXT);
    }

    /** Legenda de teclas no canto: M mapa, H interface, N música. */
    private void drawKeyLegend(Graphics2D g, HudContext ctx, int w, int h, double k) {
        String[][] items = {{"M", "mapa"}, {"H", "ocultar interface"}, {"N", "música " + (ctx.musicOn() ? "ligada" : "desligada")}};
        Font f = HudStyle.ui(Weight.REGULAR, 10 * k);
        double gap = 13 * k, total = 0;
        double[] widths = new double[items.length];
        for (int i = 0; i < items.length; i++) {
            widths[i] = 20 * k + 5 * k + HudStyle.width(g, f, items[i][1]);
            total += widths[i] + gap;
        }
        double x = w - 14 * k - (total - gap), y = h - 28 * k;
        for (int i = 0; i < items.length; i++) {
            double cw = HudStyle.keyChip(g, items[i][0], x, y, 9 * k, SUB);
            HudStyle.text(g, items[i][1], x + cw + 5 * k, y + 12.4 * k, f, HudStyle.alpha(SUB, 220));
            x += widths[i] + gap;
        }
    }

    /** Aviso curto ao ocultar/mostrar a interface (some sozinho). */
    private void drawToast(Graphics2D g, int w, int h, double k) {
        if (toastNanos == Long.MIN_VALUE) return;
        double age = (System.nanoTime() - toastNanos) / 1e9;
        if (age > 2.4) return;
        double a = age < 0.15 ? age / 0.15 : Math.max(0, Math.min(1, (2.4 - age) / 0.6));
        String t = hideInterface ? "Interface oculta" : "Interface visível";
        String sub = hideInterface ? "pressione H para mostrar" : "pressione H para ocultar";
        Font f = HudStyle.ui(Weight.BOLD, 12 * k), sf = HudStyle.ui(Weight.REGULAR, 11 * k);
        double bw = HudStyle.width(g, f, t) + HudStyle.width(g, sf, sub) + 58 * k, bh = 30 * k;
        double bx = (w - bw) / 2.0, by = h - 58 * k;
        AlphaComposite old = (AlphaComposite) g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
        HudStyle.glass(g, bx, by, bw, bh, bh, CYAN, 0.95);
        HudStyle.keyChip(g, "H", bx + 9 * k, by + (bh - 18 * k) / 2, 10 * k, CYAN);
        double x = bx + 42 * k;
        HudStyle.text(g, t, x, by + bh / 2 + 4.3 * k, f, TEXT);
        HudStyle.text(g, sub, x + HudStyle.width(g, f, t) + 10 * k, by + bh / 2 + 4.3 * k, sf, SUB);
        g.setComposite(old);
    }
}
