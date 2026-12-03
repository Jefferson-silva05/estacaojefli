package pcub3d.tests;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import javax.imageio.ImageIO;

import pcub3d.app.Campaign;
import pcub3d.model.GameState;
import pcub3d.model.PlayerCommand;
import pcub3d.model.PowerPanel;
import pcub3d.model.Scene;
import pcub3d.model.WallDevice;
import pcub3d.render.HudContext;
import pcub3d.render.HudRenderer;
import pcub3d.render.RaycasterEngine;
import pcub3d.render.TextureManager;

/** Gera imagens da abertura e do minimapa de cada fase (sem janela). Uso: LevelPreview [pasta] */
public final class LevelPreview {
    private static final int RES_W = pcub3d.app.Engine3D.RES_W, RES_H = pcub3d.app.Engine3D.RES_H;

    public static void main(String[] args) throws Exception {
        String out = args.length > 0 ? args[0] : "preview";
        new File(out).mkdirs();
        Campaign camp = Campaign.standard(Campaign.locateRoot());
        String[] titles = camp.levels().stream().map(l -> l.title()).toArray(String[]::new);
        int[] stars = {3, 2, 0};
        double[] times = {61, 190, 0};
        for (int lv = 0; lv < camp.size(); lv++) {
            Scene sc = camp.load(lv);
            try (TextureManager tm = new TextureManager(sc.config())) {
                RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
                HudRenderer hud = new HudRenderer();
                HudContext ctx = new HudContext(camp.level(lv), lv, camp.size(), stars, times, titles, true);
                GameState st = new GameState(sc);
                shot(out, "fase" + (lv + 1) + "_intro", st, tm, r, hud, ctx);
                st.startPlaying();
                // liga metade dos painéis para o mapa mostrar setores em estados diferentes
                int n = 0;
                for (WallDevice d : st.devices()) {
                    if (d instanceof PowerPanel p && n++ % 2 == 0) {
                        int[][] dd = {{0, 1, 'N'}, {0, -1, 'S'}, {1, 0, 'W'}, {-1, 0, 'E'}};
                        for (int[] o : dd) {
                            if (st.map().cell(p.x() + o[0], p.y() + o[1]) == pcub3d.model.CellType.EMPTY) {
                                TestSupport.place(st.camera(), p.x() + o[0] + 0.5, p.y() + o[1] + 0.5, (char) o[2]);
                                st.interact();
                                break;
                            }
                        }
                    }
                }
                TestSupport.place(st.camera(), sc.startX() + 0.5, sc.startY() + 0.5, sc.facing());
                for (int i = 0; i < 40; i++) st.update(0.05, PlayerCommand.NONE);
                shot(out, "fase" + (lv + 1) + "_minimapa_compacto", st, tm, r, hud, ctx);
                hud.toggleMinimap();
                shot(out, "fase" + (lv + 1) + "_minimapa_grande", st, tm, r, hud, ctx);
            }
        }
    }

    private static void shot(String dir, String name, GameState st, TextureManager tm, RaycasterEngine r,
                             HudRenderer hud, HudContext ctx) throws Exception {
        BufferedImage img = new BufferedImage(RES_W, RES_H, BufferedImage.TYPE_INT_RGB);
        int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        r.render(st, tm, px);
        BufferedImage big = new BufferedImage(960, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, 960, 600, null);
        hud.draw(g, st, 960, 600, 60, ctx);
        g.dispose();
        ImageIO.write(big, "png", new File(dir, name + ".png"));
    }
}
