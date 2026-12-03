package pcub3d.tests;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.nio.file.Path;
import javax.imageio.ImageIO;

import pcub3d.model.Actor;
import pcub3d.model.CellType;
import pcub3d.model.CrewMember;
import pcub3d.model.PatrolDrone;
import pcub3d.model.CollectibleKind;
import pcub3d.model.DeviceKind;
import pcub3d.model.GameState;
import pcub3d.model.HullBreach;
import pcub3d.model.PlayerCommand;
import pcub3d.model.PowerPanel;
import pcub3d.model.Scene;
import pcub3d.model.WallDevice;
import pcub3d.parser.SceneParser;
import pcub3d.render.HudRenderer;
import pcub3d.render.RaycasterEngine;
import pcub3d.render.TextureManager;

/** Gera imagens PNG de pré-visualização da Estação JEFLI (sem janela). Uso: RenderPreview [pastaSaida] */
public final class RenderPreview {
    private static final int RES_W = pcub3d.app.Engine3D.RES_W, RES_H = pcub3d.app.Engine3D.RES_H;

    public static void main(String[] args) throws Exception {
        String out = args.length > 0 ? args[0] : "preview";
        new File(out).mkdirs();
        Scene sc = SceneParser.parse(Path.of("maps/valid/anel.cub"));
        try (TextureManager tm = new TextureManager(sc.config())) {
            RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
            HudRenderer hud = new HudRenderer();
            GameState st = new GameState(sc);
            shot(out, "00_intro", st, tm, r, hud);
            st.startPlaying();
            st.update(0.1, PlayerCommand.NONE);
            shot(out, "01_inicio_reserva", st, tm, r, hud);

            // painel do módulo inicial (ainda apagado) e eclusa
            PowerPanel p0 = panel(st, 0);
            face(st, p0);
            st.update(0.1, PlayerCommand.NONE);
            shot(out, "02_painel_apagado", st, tm, r, hud);
            st.interact();
            for (int i = 0; i < 50; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "03_painel_online", st, tm, r, hud);

            // eclusa para o salão
            int[] door = find(sc, CellType.DOOR, 0);
            TestSupport.place(st.camera(), door[0] - 1 + 0.5, door[1] + 0.5, 'E');
            st.update(0.1, PlayerCommand.NONE);
            shot(out, "04_eclusa", st, tm, r, hud);
            st.interact();
            for (int i = 0; i < 40; i++) st.update(0.05, PlayerCommand.NONE);

            // salão (setor 1) ainda sem energia, com brecha
            HullBreach br = null;
            for (WallDevice d : st.devices()) if (d instanceof HullBreach b) br = b;
            TestSupport.place(st.camera(), door[0] + 1.5, door[1] + 0.5, 'E');
            for (int i = 0; i < 20; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "05_setor_apagado", st, tm, r, hud);
            face(st, br);
            for (int i = 0; i < 20; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "06_brecha", st, tm, r, hud);
            st.interact();
            for (int i = 0; i < 10; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "07_brecha_selada", st, tm, r, hud);

            // religa o painel do salão
            PowerPanel p1 = panel(st, 1);
            face(st, p1);
            st.interact();
            for (int i = 0; i < 50; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "08_salao_energizado", st, tm, r, hud);
            TestSupport.place(st.camera(), sc.coreX() + 0.5, sc.coreY() + 3.0, 'N');
            st.update(0.1, PlayerCommand.NONE);
            shot(out, "09_perto_nucleo_inerte", st, tm, r, hud);

            // células e entrega parcial
            int got = 0;
            for (var c : st.collectibles()) {
                if (c.kind() != CollectibleKind.ENERGY || got >= 3) continue;
                TestSupport.place(st.camera(), c.x(), c.y(), 'N');
                st.update(0.02, PlayerCommand.NONE);
                got++;
            }
            TestSupport.place(st.camera(), sc.coreX() + 0.5, sc.coreY() + 2.0, 'N');
            st.interact();
            for (int i = 0; i < 80; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "10_nucleo_parcial", st, tm, r, hud);

            // terminal
            for (WallDevice d : st.devices()) if (d.kind() == DeviceKind.SCREEN) { face(st, d); st.update(0.05, PlayerCommand.NONE); st.interact(); }
            shot(out, "11_terminal", st, tm, r, hud);

            // mapa grande
            hud.toggleMinimap();
            shot(out, "12_mapa_grande", st, tm, r, hud);
            hud.toggleMinimap(); hud.toggleMinimap();

            // tudo religado
            for (var c : st.collectibles()) {
                TestSupport.place(st.camera(), c.x(), c.y(), 'N');
                st.update(0.02, PlayerCommand.NONE);
            }
            TestSupport.place(st.camera(), sc.coreX() + 0.5, sc.coreY() + 2.0, 'N');
            st.interact();
            for (WallDevice d : st.devices()) if (d instanceof PowerPanel p && !p.isActive()) { face(st, p); st.interact(); }
            for (Actor a : st.actors()) if (a instanceof CrewMember c && !c.isRescued()) { faceActor(st, c, 1.3); st.interact(); }
            TestSupport.place(st.camera(), sc.coreX() + 0.5, sc.coreY() + 3.0, 'N');
            for (int i = 0; i < 400 && st.recovery() < 0.999; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "13_estacao_online", st, tm, r, hud);
            for (int i = 0; i < 100; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "14_vitoria", st, tm, r, hud);
        }

        // personagens: tripulante pedindo ajuda, reanimado; drone hostil e calmo
        try (TextureManager tm = new TextureManager(sc.config())) {
            RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
            HudRenderer hud = new HudRenderer();
            GameState st = new GameState(sc);
            st.startPlaying();
            for (int i = 0; i < 5; i++) st.update(0.05, PlayerCommand.NONE);
            CrewMember crew = null;
            PatrolDrone drone = null;
            for (Actor a : st.actors()) {
                if (a instanceof CrewMember c && crew == null) crew = c;
                if (a instanceof PatrolDrone d) drone = d;
            }
            faceActor(st, crew, 2.2);
            for (int i = 0; i < 6; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "16_tripulante_espera", st, tm, r, hud);
            faceActor(st, crew, 1.2);
            st.interact();
            for (int i = 0; i < 40; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "17_tripulante_pede_celula", st, tm, r, hud);
            var cell = st.collectibles().stream().filter(c -> c.kind() == CollectibleKind.ENERGY).findFirst().orElseThrow();
            TestSupport.place(st.camera(), cell.x(), cell.y(), 'N');
            st.update(0.02, PlayerCommand.NONE);
            faceActor(st, crew, 1.2);
            st.interact();
            for (int i = 0; i < 30; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "18_tripulante_reanimado", st, tm, r, hud);

            // drone hostil (setor do salão sem energia): o jogador observa de longe, olhando para ele
            GameState s2 = new GameState(sc);
            s2.startPlaying();
            PatrolDrone dr = null;
            for (Actor a : s2.actors()) if (a instanceof PatrolDrone d) dr = d;
            for (int i = 0; i < 14; i++) {
                TestSupport.place(s2.camera(), dr.x() - 3.0, dr.y(), 'E');
                s2.update(0.05, PlayerCommand.NONE);
            }
            TestSupport.place(s2.camera(), dr.x() - 3.0, dr.y(), 'E');
            shot(out, "19_drone_hostil", s2, tm, r, hud);
            // painel do salão religado: o drone se acalma
            face(s2, panel(s2, 1));
            s2.interact();
            for (int i = 0; i < 40; i++) s2.update(0.05, PlayerCommand.NONE);
            TestSupport.place(s2.camera(), dr.x() - 3.0, dr.y(), 'E');
            shot(out, "20_drone_calmo", s2, tm, r, hud);
        }

        // oxigênio baixo, no laboratório (setor 2) sem energia
        try (TextureManager tm = new TextureManager(sc.config())) {
            RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
            HudRenderer hud = new HudRenderer();
            GameState st = new GameState(sc);
            st.startPlaying();
            int[] far = free(sc, 2);
            TestSupport.place(st.camera(), far[0] + 0.5, far[1] + 0.5, 'N');
            for (int i = 0; i < 480 && !st.isOxygenLow(); i++) st.update(0.05, PlayerCommand.NONE);
            for (int i = 0; i < 10; i++) st.update(0.05, PlayerCommand.NONE);
            shot(out, "15_oxigenio_baixo", st, tm, r, hud);
        }
    }

    private static PowerPanel panel(GameState st, int sector) {
        for (WallDevice d : st.devices()) if (d instanceof PowerPanel p && st.map().sectorAt(p.x(), p.y()) == sector) return p;
        throw new IllegalStateException("sem painel no setor " + sector);
    }

    private static int[] find(Scene sc, CellType t, int skip) {
        for (int y = 0; y < sc.map().height(); y++) for (int x = 0; x < sc.map().width(); x++) if (sc.map().cell(x, y) == t) return new int[]{x, y};
        throw new IllegalStateException();
    }

    private static int[] free(Scene sc, int sector) {
        for (int y = sc.map().height() - 1; y >= 0; y--) for (int x = sc.map().width() - 1; x >= 0; x--) {
            if (sc.map().cell(x, y) == CellType.EMPTY && sc.map().sectorAt(x, y) == sector) return new int[]{x, y};
        }
        throw new IllegalStateException();
    }

    /** Posiciona o jogador a ~1,2 célula do dispositivo, olhando para ele. */
    private static void face(GameState st, WallDevice dev) {
        int[][] d = {{0, 1, 'N'}, {0, -1, 'S'}, {1, 0, 'W'}, {-1, 0, 'E'}};
        for (int[] o : d) {
            int nx = dev.x() + o[0], ny = dev.y() + o[1];
            if (st.map().cell(nx, ny) == CellType.EMPTY) {
                TestSupport.place(st.camera(), nx + 0.5 + o[0] * 0.3, ny + 0.5 + o[1] * 0.3, (char) o[2]);
                return;
            }
        }
    }

    /** Posiciona o jogador a 'dist' células do personagem (no lado livre), olhando para ele. */
    private static void faceActor(GameState st, Actor a, double dist) {
        int[][] d = {{0, 1, 'N'}, {0, -1, 'S'}, {1, 0, 'W'}, {-1, 0, 'E'}};
        for (int[] o : d) {
            int nx = (int) Math.floor(a.x() + o[0] * dist), ny = (int) Math.floor(a.y() + o[1] * dist);
            if (st.map().cell(nx, ny) == CellType.EMPTY) {
                TestSupport.place(st.camera(), a.x() + o[0] * dist, a.y() + o[1] * dist, (char) o[2]);
                return;
            }
        }
    }

    private static void shot(String dir, String name, GameState st, TextureManager tm, RaycasterEngine r, HudRenderer hud) throws Exception {
        BufferedImage img = new BufferedImage(RES_W, RES_H, BufferedImage.TYPE_INT_RGB);
        int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        r.render(st, tm, px);
        BufferedImage big = new BufferedImage(960, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, 960, 600, null);
        hud.draw(g, st, 960, 600, 60);
        g.dispose();
        ImageIO.write(big, "png", new File(dir, name + ".png"));
    }
}
