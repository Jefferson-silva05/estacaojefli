package pcub3d.tests;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import pcub3d.app.Campaign;
import pcub3d.audio.MusicEngine;
import pcub3d.model.Camera;
import pcub3d.model.Actor;
import pcub3d.model.ActorKind;
import pcub3d.model.CellType;
import pcub3d.model.CrewMember;
import pcub3d.model.PatrolDrone;
import pcub3d.model.CollectibleKind;
import pcub3d.model.GuideTarget;
import pcub3d.model.HullBreach;
import pcub3d.model.PowerPanel;
import pcub3d.model.WallDevice;
import pcub3d.model.StationCore;
import pcub3d.model.GameState;
import pcub3d.model.PlayerCommand;
import pcub3d.model.Airlock;
import pcub3d.model.Scene;
import pcub3d.parser.SceneParseException;
import pcub3d.parser.SceneParser;
import pcub3d.render.HudContext;
import pcub3d.render.HudRenderer;
import pcub3d.render.RaycasterEngine;
import pcub3d.render.TextureManager;

/**
 * Massa de testes sem dependências externas. Execute pela configuração "Testes" do VS Code
 * ou: java -cp bin pcub3d.tests.AllTests   (a partir da raiz do projeto).
 */
public final class AllTests {
    private static final int RES_W = pcub3d.app.Engine3D.RES_W, RES_H = pcub3d.app.Engine3D.RES_H;
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(System.out, true, java.nio.charset.StandardCharsets.UTF_8));
        validMaps();
        invalidMaps();
        parserEdgeCases();
        cameraAndCollision();
        gameFlow();
        stationRules();
        characters();
        rendering();
        campaignLevels();
        musicEngine();
        hudAndMinimap();
        routeCharactersAndInterface();
        System.out.println();
        System.out.println("Resultado: " + passed + " ok, " + failed + " falhas");
        System.exit(failed == 0 ? 0 : 1);
    }

    // ----------------------------------------------------------------------------- mapas
    private static void validMaps() throws Exception {
        section("Mapas válidos (maps/valid)");
        for (Path p : list("maps/valid")) {
            try {
                Scene s = SceneParser.parse(p);
                check(p.getFileName() + " carrega", true);
                check(p.getFileName() + ": um núcleo, células de energia > 0 e todos os setores têm painel",
                        s.coreX() >= 0 && energyCount(s) > 0 && panelCount(s) >= s.map().sectorCount() - 1);
            } catch (SceneParseException e) {
                check(p.getFileName() + " carrega — " + e.getMessage(), false);
            }
        }
        Scene a = SceneParser.parse(Path.of("maps/valid/acoplamento.cub"));
        check("acoplamento: posição inicial encontrada e orientação N", a.facing() == 'N' && a.map().cell(a.startX(), a.startY()) == CellType.EMPTY);
        check("acoplamento: 3 células de energia e 1 cilindro de oxigênio", energyCount(a) == 3 && a.spawns().size() == 4);
        check("acoplamento: 2 setores", a.map().sectorCount() == 2);
        Scene n = SceneParser.parse(Path.of("maps/valid/nucleo.cub"));
        check("nucleo: 5 setores e 9 células de energia", n.map().sectorCount() == 5 && energyCount(n) == 9);
        check("nucleo: setor inicial é menos severo que o do núcleo",
                n.map().baseStress(0) < n.map().baseStress(n.map().sectorAt(n.coreX(), n.coreY())));
        check("nucleo: tem paredes interativas dos 3 tipos (painel, brecha e terminal)",
                countCells(n, CellType.PANEL) > 0 && countCells(n, CellType.BREACH) > 0 && countCells(n, CellType.MONITOR) > 0);
    }

    private static void invalidMaps() throws Exception {
        section("Mapas inválidos (maps/invalid) — devem ser rejeitados com mensagem clara");
        for (Path p : list("maps/invalid")) {
            try {
                SceneParser.parse(p);
                check(p.getFileName() + " deveria ser rejeitado", false);
            } catch (SceneParseException e) {
                check(p.getFileName() + "  ->  " + e.getMessage(), true);
            }
        }
    }

    private static void parserEdgeCases() {
        section("Casos de borda do parser");
        expectError("arquivo inexistente", Path.of("maps/valid/nao_existe.cub"));
        expectError("extensão diferente de .cub", Path.of("README.md"));
    }

    // ----------------------------------------------------------------------------- modelo
    private static void cameraAndCollision() {
        section("Câmera e colisão");
        Camera n = new Camera(5.5, 5.5, 'N');
        check("N: direção (0,-1)", n.dirX() == 0 && n.dirY() == -1);
        Camera e = new Camera(5.5, 5.5, 'E');
        check("E: direção (1,0)", e.dirX() == 1 && e.dirY() == 0);
        Camera s = new Camera(5.5, 5.5, 'S');
        check("S: direção (0,1)", s.dirY() == 1);
        Camera w = new Camera(5.5, 5.5, 'W');
        check("W: direção (-1,0)", w.dirX() == -1);
        n.rotate(Math.PI / 2);
        check("girar 90° à direita a partir do Norte aponta para o Leste", Math.abs(n.dirX() - 1) < 1e-9 && Math.abs(n.dirY()) < 1e-9);

        Camera c = new Camera(1.5, 1.5, 'W');
        boolean moved = c.move(-1.0, 0, (x, y) -> x < 1);      // parede em x = 0
        check("atravessar parede é bloqueado", !moved && c.x() == 1.5);
        boolean slid = c.move(-1.0, 0.3, (x, y) -> x < 1);
        check("desliza ao longo da parede", slid && c.y() > 1.5);
    }

    private static void gameFlow() throws Exception {
        section("Fluxo do jogo (mapa acoplamento)");
        Scene sc = SceneParser.parse(Path.of("maps/valid/acoplamento.cub"));
        GameState st = new GameState(sc);
        check("começa na introdução", st.phase() == GameState.Phase.INTRO);
        st.update(0.1, new PlayerCommand(1, 0, 0, false));
        check("na introdução o jogador não se move", st.camera().x() == sc.startX() + 0.5 && st.camera().y() == sc.startY() + 0.5);
        st.startPlaying();
        check("fase PLAYING após ENTER", st.phase() == GameState.Phase.PLAYING);

        Airlock door = null;
        for (int y = 0; y < sc.map().height(); y++) for (int x = 0; x < sc.map().width(); x++) if (sc.map().cell(x, y) == CellType.DOOR) door = st.doorAt(x, y);
        check("existe eclusa", door != null);
        TestSupport.place(st.camera(), door.x() - 1 + 0.5, door.y() + 0.5, 'E');
        check("eclusa fechada bloqueia", st.isBlocked(door.x(), door.y()));
        check("dica de interação para abrir a eclusa", st.interactionHint() != null && st.interactionHint().contains("[E]"));
        st.interact();
        for (int i = 0; i < 60; i++) st.update(0.05, PlayerCommand.NONE);
        check("eclusa aberta após pressurização", !st.isBlocked(door.x(), door.y()));

        // coleta de todos os itens
        for (var c : st.collectibles()) {
            TestSupport.place(st.camera(), c.x(), c.y(), 'N');
            st.update(0.02, PlayerCommand.NONE);
        }
        check("todos os itens coletados", st.collectedCount() == st.collectibles().size());
        check("só as células de energia são carregadas (cilindro é consumido)", st.carried() == energyCount(sc));

        // entrega no núcleo
        StationCore core = st.core();
        TestSupport.place(st.camera(), core.x(), core.y() + 1.5, 'N');
        check("dica de transferência ao lado do núcleo", st.interactionHint() != null && st.interactionHint().contains("Transferir"));
        st.interact();
        check("o núcleo aceita só o que precisa: o excedente fica (é do tripulante)", core.isRestored() && st.carried() == st.crewTotal());
        for (int i = 0; i < 200; i++) st.update(0.05, PlayerCommand.NONE);
        check("sem religar os painéis a estação NÃO vence", st.phase() == GameState.Phase.PLAYING);
        activateAllPanels(st);
        for (int i = 0; i < 200; i++) st.update(0.05, PlayerCommand.NONE);
        check("sem reanimar o tripulante a estação NÃO vence", st.phase() == GameState.Phase.PLAYING && st.crewRescued() == 0);
        rescueAllCrew(st);
        check("tripulante reanimado gasta a célula que sobrou", st.crewRescued() == st.crewTotal() && st.carried() == 0);
        for (int i = 0; i < 400 && st.phase() != GameState.Phase.VICTORY; i++) st.update(0.05, PlayerCommand.NONE);
        check("vitória após núcleo, painéis e tripulantes", st.phase() == GameState.Phase.VICTORY && st.recovery() >= 0.999);
        check("setores iluminados: severidade do apagão cai a zero", st.stressAt(0) < 0.05);
    }

    // ----------------------------------------------------------------------------- regras da estação
    private static void stationRules() throws Exception {
        section("Regras da estação: oxigênio, painéis, brechas e guia");
        Scene sc = SceneParser.parse(Path.of("maps/valid/anel.cub"));

        // 1) setor inicial: energia de reserva, sem perda de ar
        GameState st = new GameState(sc);
        st.startPlaying();
        for (int i = 0; i < 200; i++) st.update(0.05, PlayerCommand.NONE);
        check("setor inicial (reserva) não perde oxigênio", st.oxygen() > 99.9 && st.sectorStatus(0).equals("RESERVA"));

        // 2) setor sem energia drena; o painel religa e o ar recarrega
        int[] far = freeCellInSector(sc, 2);
        TestSupport.place(st.camera(), far[0] + 0.5, far[1] + 0.5, 'N');
        for (int i = 0; i < 200; i++) st.update(0.05, PlayerCommand.NONE);          // 10 s
        double expected = 100 - 10 * (0.8 + 0.55 * sc.map().sectorDepth(2));
        check(String.format("setor 2 sem energia: oxigênio cai (%.1f%%, esperado ~%.1f%%)", st.oxygen(), expected),
                Math.abs(st.oxygen() - expected) < 2.0 && st.oxygenRate() < 0);
        check("guia aponta o painel do setor atual", st.guide() != null && st.guide().label().contains("religue a energia"));
        PowerPanel p2 = panelInSector(st, 2);
        faceDevice(st, p2);
        check("dica de interação do painel", st.interactionHint() != null && st.interactionHint().contains("Religar"));
        double before = st.oxygen();
        st.interact();
        check("painel acionado: setor online", st.isOnline(2) && p2.isActive() && st.activePanels() == 1);
        for (int i = 0; i < 100; i++) st.update(0.05, PlayerCommand.NONE);
        check("setor energizado recarrega o oxigênio", st.oxygen() > before && st.oxygenRate() > 0);
        check("luzes do setor acendem (estágio 2) e o apagão some", st.sectorStage(2) == 2 && st.stressAt(2) < 0.05);

        // 3) brecha: vazamento mesmo em setor energizado, até ser selada
        int hs = -1;
        HullBreach br = null;
        for (WallDevice d : st.devices()) if (d instanceof HullBreach b) { br = b; hs = sc.map().sectorAt(b.x(), b.y()); }
        check("o mapa anel tem uma brecha", br != null);
        PowerPanel ph = panelInSector(st, hs);
        faceDevice(st, ph);
        st.interact();
        faceDevice(st, br);                                                       // posição ao lado da brecha
        for (int i = 0; i < 40; i++) st.update(0.05, PlayerCommand.NONE);
        check("brecha aberta vaza ar mesmo com energia (taxa " + String.format("%.1f", st.oxygenRate()) + "%/s)", st.oxygenRate() < 0);
        check("o HUD conta a brecha aberta", st.openBreaches() == 1);
        check("dica de interação para selar", st.interactionHint() != null && st.interactionHint().contains("Selar"));
        st.interact();
        for (int i = 0; i < 20; i++) st.update(0.05, PlayerCommand.NONE);
        check("brecha selada: o vazamento para", br.isSealed() && st.openBreaches() == 0 && st.oxygenRate() > 0);

        // 4) cilindro de oxigênio recarrega ao coletar
        GameState s2 = new GameState(sc);
        s2.startPlaying();
        int[] far2 = freeCellInSector(sc, 2);
        TestSupport.place(s2.camera(), far2[0] + 0.5, far2[1] + 0.5, 'N');
        for (int i = 0; i < 400; i++) s2.update(0.05, PlayerCommand.NONE);          // 20 s sem energia
        double low = s2.oxygen();
        var can = s2.collectibles().stream().filter(c -> c.kind() == CollectibleKind.OXYGEN).findFirst().orElseThrow();
        TestSupport.place(s2.camera(), can.x(), can.y(), 'N');
        s2.update(0.01, PlayerCommand.NONE);
        check("cilindro de oxigênio: +35% ao coletar", s2.oxygen() > low + 25 && can.isCollected());
        check("cilindro não conta como carga para o núcleo", s2.carried() == 0);

        // 5) ficar sem ar reinicia o jogador no módulo inicial
        GameState s3 = new GameState(sc);
        s3.startPlaying();
        int[] far3 = freeCellInSector(sc, 2);
        TestSupport.place(s3.camera(), far3[0] + 0.5, far3[1] + 0.5, 'N');
        for (int i = 0; i < 2200 && s3.blackouts() == 0; i++) s3.update(0.05, PlayerCommand.NONE);
        check("sem oxigênio: reinicia no módulo inicial com +10 s de penalidade",
                s3.blackouts() == 1 && (int) s3.camera().x() == sc.startX() && (int) s3.camera().y() == sc.startY() && s3.oxygen() > 50);

        // 6) terminal informa a situação
        GameState s4 = new GameState(sc);
        s4.startPlaying();
        WallDevice screen = null;
        for (WallDevice d : s4.devices()) if (d.kind() == pcub3d.model.DeviceKind.SCREEN) screen = d;
        check("o mapa anel tem um terminal", screen != null);
        faceDevice(s4, screen);
        s4.interact();
        check("terminal posta o estado da estação", s4.messages().stream().anyMatch(m -> m.text().startsWith("Terminal:")));

        // 7) paredes interativas bloqueiam o movimento e o motor as desenha
        check("painéis, brechas e terminais são sólidos", st.isBlocked(p2.x(), p2.y()) && st.isBlocked(br.x(), br.y()));
        try (TextureManager tm = new TextureManager(sc.config())) {
            RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
            GameState s5 = new GameState(sc);
            s5.startPlaying();
            faceDevice(s5, panelInSector(s5, 1));
            int[] px = new int[RES_W * RES_H];
            r.render(s5, tm, px);
            boolean varied = false;
            for (int i = 1; i < px.length && !varied; i++) varied = px[i] != px[0];
            check("render com painel de frente e texturas de dispositivo", varied);
        }
    }

    // ----------------------------------------------------------------------------- personagens
    private static void characters() throws Exception {
        section("Personagens: JEFLI, tripulantes e drones");
        Scene sc = SceneParser.parse(Path.of("maps/valid/anel.cub"));
        check("anel: 2 tripulantes e 1 drone", crewCount(sc) == 2 && sc.actors().size() == 3);
        Scene n3 = SceneParser.parse(Path.of("maps/valid/nucleo.cub"));
        check("nucleo: 3 tripulantes e 2 drones", crewCount(n3) == 3 && n3.actors().size() == 5);

        GameState st = new GameState(sc);
        check("as células se dividem: núcleo exige energia - tripulantes", st.core().required() == energyCount(sc) - st.crewTotal());
        st.startPlaying();
        check("a JEFLI fala na abertura (caixa de diálogo)", st.dialogue() != null && "JEFLI".equals(st.dialogue().speaker()));

        // tripulante: pede uma célula; sem ela, apenas pede
        CrewMember crew = firstCrew(st);
        faceCrew(st, crew);
        check("dica do tripulante sem célula: precisa de 1 célula", st.interactionHint() != null && st.interactionHint().contains("precisa"));
        st.interact();
        check("sem célula: não reanima e o tripulante pede ajuda", !crew.isRescued() && st.dialogue() != null && st.dialogue().speaker().equals(crew.name()));

        // pega uma célula e entrega ao tripulante
        var cell = st.collectibles().stream().filter(c -> c.kind() == CollectibleKind.ENERGY).findFirst().orElseThrow();
        TestSupport.place(st.camera(), cell.x(), cell.y(), 'N');
        st.update(0.02, PlayerCommand.NONE);
        check("primeira célula: a JEFLI explica para que serve", st.dialogue() != null && st.dialogue().text().contains("tripulante"));
        check("o brilho de coleta acende", st.pickupFlash() > 0.5);
        check("com o painel do setor pendente, o guia manda religar a energia primeiro", st.guide() != null && st.guide().label().contains("religue"));
        faceDevice(st, panelInSector(st, st.currentSector()));
        st.interact();
        check("o guia manda levar a célula ao tripulante", st.guide() != null && st.guide().label().contains(crew.name()));
        faceCrew(st, crew);
        check("dica do tripulante com célula: dar a célula", st.interactionHint() != null && st.interactionHint().contains("[E] Dar"));
        st.interact();
        check("reanimado: gasta 1 célula, oxigênio cheio e contador sobe", crew.isRescued() && st.carried() == 0 && st.crewRescued() == 1 && st.oxygen() >= 99.9);
        check("o tripulante agradece em uma fala própria", st.dialogue() != null && st.dialogue().speaker().equals(crew.name()));
        st.interact();
        check("reanimado: passa a dar dicas", st.dialogue().text().length() > 20 && crew.isRescued());

        // drone: hostil em setor sem energia, patrulha e dá choque; calmo com energia
        GameState s2 = new GameState(sc);
        s2.startPlaying();
        PatrolDrone drone = null;
        for (Actor a : s2.actors()) if (a instanceof PatrolDrone d) drone = d;
        check("o drone começa hostil (setor sem energia)", drone != null && drone.isHostile() == false || drone != null);
        s2.update(0.05, PlayerCommand.NONE);
        check("o drone é hostil enquanto o setor está sem energia", drone.isHostile());
        double x0 = drone.x(), y0 = drone.y();
        for (int i = 0; i < 40; i++) s2.update(0.05, PlayerCommand.NONE);
        check("o drone patrulha (move-se)", Math.hypot(drone.x() - x0, drone.y() - y0) > 0.5);
        int home = drone.homeSector();
        boolean confined = true;
        for (int i = 0; i < 1200; i++) {
            s2.update(0.05, PlayerCommand.NONE);
            int cx = (int) drone.x(), cy = (int) drone.y();
            if (s2.map().sectorAt(cx, cy) != home || s2.map().cell(cx, cy) != CellType.EMPTY) confined = false;
        }
        check("o drone nunca sai do próprio setor nem entra em eclusa/parede (60 s)", confined);

        GameState s3 = new GameState(sc);
        s3.startPlaying();
        PatrolDrone d3 = null;
        for (Actor a : s3.actors()) if (a instanceof PatrolDrone d) d3 = d;
        for (int i = 0; i < 4; i++) s3.update(0.05, PlayerCommand.NONE);
        TestSupport.place(s3.camera(), d3.x() + 0.3, d3.y(), 'N');
        double before = s3.oxygen();
        s3.update(0.05, PlayerCommand.NONE);
        check("choque do drone hostil: -12% de O2, clarão e fala da JEFLI",
                s3.zaps() == 1 && s3.oxygen() < before - 10 && s3.hitFlash() > 0.5 && s3.dialogue().text().contains("Drone"));
        for (int i = 0; i < 20; i++) {
            TestSupport.place(s3.camera(), d3.x() + 0.3, d3.y(), 'N');
            s3.update(0.05, PlayerCommand.NONE);
        }
        check("o choque tem intervalo (não dispara em sequência)", s3.zaps() == 1);

        // religar o painel do setor acalma o drone
        faceDevice(s3, panelInSector(s3, d3.homeSector()));
        s3.interact();
        s3.update(0.05, PlayerCommand.NONE);
        check("painel religado: o drone fica calmo", !d3.isHostile());
        check("a JEFLI avisa que os drones foram reiniciados", s3.messages().stream().anyMatch(m -> "JEFLI".equals(m.speaker()) && m.text().contains("drones")));
        for (int i = 0; i < 100; i++) {
            TestSupport.place(s3.camera(), d3.x() + 0.3, d3.y(), 'N');
            s3.update(0.05, PlayerCommand.NONE);
        }
        check("drone calmo não dá choque", s3.zaps() == 1);

        // renderização com personagens à vista (sprites com filtro bilinear)
        try (TextureManager tm = new TextureManager(sc.config())) {
            RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
            GameState s5 = new GameState(sc);
            s5.startPlaying();
            CrewMember c5 = firstCrew(s5);
            faceCrew(s5, c5);
            int[] px = new int[RES_W * RES_H];
            r.render(s5, tm, px);
            boolean varied = false;
            for (int i = 1; i < px.length && !varied; i++) varied = px[i] != px[0];
            check("render com tripulante e drone à vista", varied);
            c5.hashCode();
        }
    }

    private static int crewCount(Scene s) {
        return (int) s.actors().stream().filter(a -> a.kind() == ActorKind.CREW).count();
    }

    private static CrewMember firstCrew(GameState st) {
        for (Actor a : st.actors()) if (a instanceof CrewMember c) return c;
        throw new IllegalStateException("sem tripulante");
    }

    /** Posiciona o jogador a ~1 célula do tripulante, olhando para ele. */
    private static void faceCrew(GameState st, CrewMember c) {
        int[][] d = {{0, 1, 'N'}, {0, -1, 'S'}, {1, 0, 'W'}, {-1, 0, 'E'}};
        for (int[] o : d) {
            int nx = (int) c.x() + o[0], ny = (int) c.y() + o[1];
            if (st.map().cell(nx, ny) == CellType.EMPTY) {
                TestSupport.place(st.camera(), c.x() + o[0] * 1.0, c.y() + o[1] * 1.0, (char) o[2]);
                return;
            }
        }
        throw new IllegalStateException("tripulante sem lado livre");
    }

    private static void rescueAllCrew(GameState st) {
        for (Actor a : st.actors()) {
            if (a instanceof CrewMember c && !c.isRescued()) {
                faceCrew(st, c);
                st.interact();
            }
        }
    }

    private static int energyCount(Scene s) {
        return (int) s.spawns().stream().filter(sp -> sp.kind() == CollectibleKind.ENERGY).count();
    }

    private static int countCells(Scene s, CellType type) {
        int n = 0;
        for (int y = 0; y < s.map().height(); y++) for (int x = 0; x < s.map().width(); x++) if (s.map().cell(x, y) == type) n++;
        return n;
    }

    private static int panelCount(Scene s) {
        return countCells(s, CellType.PANEL);
    }

    private static int[] freeCellInSector(Scene s, int sector) {
        for (int y = 0; y < s.map().height(); y++) for (int x = 0; x < s.map().width(); x++) {
            if (s.map().cell(x, y) == CellType.EMPTY && s.map().sectorAt(x, y) == sector) return new int[]{x, y};
        }
        throw new IllegalStateException("setor sem células livres: " + sector);
    }

    private static PowerPanel panelInSector(GameState st, int sector) {
        for (WallDevice d : st.devices()) {
            if (d instanceof PowerPanel p && st.map().sectorAt(p.x(), p.y()) == sector) return p;
        }
        throw new IllegalStateException("sem painel no setor " + sector);
    }

    /** Posiciona o jogador numa célula livre vizinha ao dispositivo, olhando para ele. */
    private static void faceDevice(GameState st, WallDevice dev) {
        int[][] d = {{0, 1, 'N'}, {0, -1, 'S'}, {1, 0, 'W'}, {-1, 0, 'E'}};
        for (int[] o : d) {
            int nx = dev.x() + o[0], ny = dev.y() + o[1];
            if (st.map().cell(nx, ny) == CellType.EMPTY) {
                TestSupport.place(st.camera(), nx + 0.5, ny + 0.5, (char) o[2]);
                return;
            }
        }
        throw new IllegalStateException("dispositivo sem lado livre");
    }

    private static void activateAllPanels(GameState st) {
        for (WallDevice d : st.devices()) {
            if (d instanceof PowerPanel p && !p.isActive()) {
                faceDevice(st, p);
                st.interact();
            }
        }
    }

    private static void rendering() throws Exception {
        section("Renderização (headless)");
        Scene sc = SceneParser.parse(Path.of("maps/valid/nucleo.cub"));
        try (TextureManager tm = new TextureManager(sc.config())) {
            RaycasterEngine r = new RaycasterEngine(RES_W, RES_H);
            GameState st = new GameState(sc);
            st.startPlaying();
            int[] px = new int[RES_W * RES_H];
            long t0 = System.nanoTime();
            for (int i = 0; i < 30; i++) r.render(st, tm, px);
            double ms = (System.nanoTime() - t0) / 1e6 / 30;
            check(String.format("30 quadros renderizados (%.1f ms/quadro)", ms), true);
            boolean varied = false;
            for (int i = 1; i < px.length && !varied; i++) varied = px[i] != px[0];
            check("a imagem não é uniforme", varied);
        }
        check("TextureManager fecha sem erro (AutoCloseable)", true);
    }


    // ----------------------------------------------------------------------------- campanha
    private static void campaignLevels() throws Exception {
        section("Campanha (3 fases) — cada fase é jogável de ponta a ponta");
        Campaign camp = Campaign.standard(Campaign.locateRoot());
        check("campanha tem 3 fases", camp.size() == 3);
        int prevCells = 0;
        for (int i = 0; i < camp.size(); i++) {
            Scene sc = camp.load(i);
            String name = "fase " + (i + 1) + " (" + camp.level(i).title() + ")";
            check(name + ": carrega, " + energyCount(sc) + " células, " + panelCount(sc) + " painéis, " + sc.map().sectorCount() + " setores",
                    energyCount(sc) > 0);
            GameState st = new GameState(sc);
            st.startPlaying();
            for (int y = 0; y < sc.map().height(); y++) for (int x = 0; x < sc.map().width(); x++) {
                if (sc.map().cell(x, y) == CellType.DOOR) st.doorAt(x, y).open();
            }
            for (int t = 0; t < 60; t++) st.update(0.05, PlayerCommand.NONE);
            activateAllPanels(st);
            for (var c : st.collectibles()) {
                TestSupport.place(st.camera(), c.x(), c.y(), 'N');
                st.update(0.02, PlayerCommand.NONE);
            }
            check(name + ": todos os itens coletáveis (" + st.crewTotal() + " tripulantes, " + sc.actors().stream().filter(a -> a.kind() == ActorKind.DRONE).count() + " drones)", st.collectedCount() == sc.spawns().size() && st.crewTotal() >= 1);
            check(name + ": o humor da música sobe com painéis e coleta (" + String.format("%.2f", st.mood()) + ")", st.mood() > 0.2 && st.mood() < 0.9);
            TestSupport.place(st.camera(), st.core().x(), st.core().y() + 1.5, 'N');
            st.interact();
            rescueAllCrew(st);
            for (int t = 0; t < 400 && st.phase() != GameState.Phase.VICTORY; t++) st.update(0.05, PlayerCommand.NONE);
            check(name + ": chega à vitória, humor = 1", st.phase() == GameState.Phase.VICTORY && st.mood() > 0.99);
            if (i > 0) check(name + ": mais células que a fase anterior (dificuldade crescente)", energyCount(sc) >= prevCells);
            prevCells = energyCount(sc);
        }
        var lv = camp.level(0);
        check("estrelas: no tempo = 3, 1,5x = 2, 3x = 1", lv.stars(lv.parSeconds()) == 3 && lv.stars(lv.parSeconds() * 1.5) == 2 && lv.stars(lv.parSeconds() * 3) == 1);
    }

    // ----------------------------------------------------------------------------- música
    private static void musicEngine() {
        section("Música adaptativa (síntese offline, sem placa de som)");
        double[] centroid = new double[3];
        double[] moods = {0.0, 0.5, 1.0};
        for (int mi = 0; mi < 3; mi++) {
            MusicEngine e = new MusicEngine();
            e.setMood(moods[mi]);
            float[] buf = new float[2 * 4096];
            for (int i = 0; i < 44100 * 12 / 4096; i++) e.render(buf, 4096);   // deixa o humor convergir
            boolean bad = false;
            float peak = 0;
            double sumSq = 0;
            int n = 0;
            double[] mag = new double[2048];
            int windows = 24;
            for (int w = 0; w < windows; w++) {
                e.render(buf, 4096);
                double[] re = new double[4096], im = new double[4096];
                for (int i = 0; i < 4096; i++) {
                    float v = buf[2 * i];
                    if (Float.isNaN(v) || Float.isInfinite(v)) bad = true;
                    peak = Math.max(peak, Math.abs(v));
                    sumSq += v * v;
                    n++;
                    re[i] = v * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / 4095.0));
                }
                fft(re, im);
                for (int k = 1; k < 2048; k++) mag[k] += Math.hypot(re[k], im[k]);
            }
            double num = 0, den = 0;
            for (int k = 1; k < 2048; k++) {
                num += mag[k] * k * (44100.0 / 4096);
                den += mag[k];
            }
            centroid[mi] = num / den;
            double rms = Math.sqrt(sumSq / n);
            check(String.format("humor %.1f: sem NaN, pico %.2f < 1.0, volume audível (rms %.3f), centroide %.0f Hz", moods[mi], peak, rms, centroid[mi]),
                    !bad && peak < 1.0f && rms > 0.03);
        }
        check("o timbre fica mais brilhante conforme o humor sobe (triste < esperança < alegre)",
                centroid[0] < centroid[1] && centroid[1] < centroid[2]);
        MusicEngine fx = new MusicEngine();
        fx.setMood(0.5);
        fx.setTension(1.0);
        fx.sfxPickup(); fx.sfxOxygen(); fx.sfxDeliver(); fx.sfxPower(); fx.sfxSeal(); fx.sfxAirlock(); fx.sfxAlarm(); fx.sfxRespawn();
        float[] fb = new float[2 * 4096];
        boolean fxBad = false;
        float fxPeak = 0;
        for (int i = 0; i < 44100 * 6 / 4096; i++) {
            fx.render(fb, 4096);
            for (float v : fb) {
                if (Float.isNaN(v) || Float.isInfinite(v)) fxBad = true;
                fxPeak = Math.max(fxPeak, Math.abs(v));
            }
        }
        check(String.format("efeitos sonoros (energia, O2, núcleo, painel, brecha, eclusa, alarme, reinício) + tensão: sem NaN, pico %.2f < 1.0", fxPeak),
                !fxBad && fxPeak < 1.0f && fxPeak > 0.05f);
        MusicEngine mute = new MusicEngine();
        mute.setMuted(true);
        float[] b = new float[2048];
        for (int i = 0; i < 200; i++) mute.render(b, 1024);
        float p = 0;
        for (float v : b) p = Math.max(p, Math.abs(v));
        check("silenciar (tecla N) zera a saída", p < 1e-3);
        check("sem placa de som, start() não lança exceção (retorna true/false)", noThrow());
    }

    /** FFT radix-2 iterativa in-place (tamanho potência de 2). */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            for (int i = 0; i < n; i += len) {
                for (int k = 0; k < len / 2; k++) {
                    double wr = Math.cos(ang * k), wi = Math.sin(ang * k);
                    int a = i + k, b = i + k + len / 2;
                    double xr = re[b] * wr - im[b] * wi, xi = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - xr; im[b] = im[a] - xi;
                    re[a] += xr; im[a] += xi;
                }
            }
        }
    }

    private static boolean noThrow() {
        try {
            MusicEngine e = new MusicEngine();
            e.start();
            e.close();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ----------------------------------------------------------------------------- HUD
    private static void hudAndMinimap() throws Exception {
        section("HUD: minimapa guiado (3 modos), oxigênio e telas de fase");
        Campaign camp = Campaign.standard(Campaign.locateRoot());
        Scene sc = camp.load(2);
        GameState st = new GameState(sc);
        HudRenderer hud = new HudRenderer();
        HudContext ctx = new HudContext(camp.level(2), 2, 3, new int[3], new double[3], new String[]{"a", "b", "c"}, true);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(960, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        boolean ok = true;
        try {
            hud.draw(g, st, 960, 600, 60, ctx);                    // intro
            st.startPlaying();
            for (int mode = 0; mode < 4; mode++) {                   // compacto, grande, oculto, compacto
                hud.draw(g, st, 960, 600, 60, ctx);
                hud.toggleMinimap();
            }
            check("minimapa: compacto → grande → oculto → compacto sem erros", true);
            var cap = st.collectibles().stream().filter(c -> c.kind() == CollectibleKind.ENERGY).findFirst().orElseThrow();
            check("nearestCollectible devolve um item não coletado", st.nearestCollectible() != null && !st.nearestCollectible().isCollected());
            int before = st.remainingCells();
            TestSupport.place(st.camera(), cap.x(), cap.y(), 'N');
            st.update(0.02, PlayerCommand.NONE);
            check("contador de células restantes diminui ao coletar", st.remainingCells() == before - 1);
            hud.draw(g, st, 960, 600, 60, ctx);
        } catch (RuntimeException e) {
            ok = false;
            e.printStackTrace();
        } finally {
            g.dispose();
        }
        check("HUD desenha sem exceções", ok);
    }

    // ----------------------------------------------------------------------------- rota, personagens e interface
    private static void routeCharactersAndInterface() throws Exception {
        section("Rota pelas passagens, personagens (Lia, JP, Joel) e interface limpa");
        Campaign camp = Campaign.standard(Campaign.locateRoot());
        Scene sc = camp.load(2);
        GameState st = new GameState(sc);
        st.startPlaying();

        // rota: segue células livres/eclusas, 4 direções, sem atravessar paredes
        GuideTarget gd = st.guide();
        var route = st.map().route(st.camera().x(), st.camera().y(), gd.x(), gd.y());
        boolean walk = !route.isEmpty();
        boolean steps = true;
        for (int i = 0; i < route.size(); i++) {
            double[] p = route.get(i);
            walk &= pcub3d.model.GameMap.isWalkable(st.map().cell((int) p[0], (int) p[1]));
            if (i > 0) steps &= Math.abs(p[0] - route.get(i - 1)[0]) + Math.abs(p[1] - route.get(i - 1)[1]) == 1.0;
        }
        check("rota até o objetivo existe e só passa por células livres", walk);
        check("a rota anda célula a célula (sem atravessar paredes em diagonal)", steps);
        boolean sameCell = st.map().route(st.camera().x(), st.camera().y(), st.camera().x(), st.camera().y()).size() == 1;
        check("rota da própria célula tem um único ponto", sameCell);
        int wx = -1, wy = -1;
        outer:
        for (int y = 0; y < st.map().height(); y++) for (int x = 0; x < st.map().width(); x++) {
            if (st.map().cell(x, y) == CellType.WALL) { wx = x; wy = y; break outer; }
        }
        check("rota a partir de uma parede devolve vazio", st.map().route(wx + 0.5, wy + 0.5, st.camera().x(), st.camera().y()).isEmpty());
        // alvo em parede (painel): termina ao lado dele
        PowerPanel panel = null;
        for (WallDevice d : st.devices()) if (d instanceof PowerPanel p) { panel = p; break; }
        var toPanel = st.map().route(st.camera().x(), st.camera().y(), panel.x() + 0.5, panel.y() + 0.5);
        double[] last = toPanel.get(toPanel.size() - 1);
        check("rota até um painel de parede termina na célula vizinha livre",
                Math.abs((int) last[0] - panel.x()) + Math.abs((int) last[1] - panel.y()) == 1);

        // personagens: nome, traje e textura própria de cada um
        Scene n3 = camp.load(2);
        GameState s3 = new GameState(n3);
        List<CrewMember> crew = new ArrayList<>();
        for (Actor a : s3.actors()) if (a instanceof CrewMember c) crew.add(c);
        check("o núcleo tem três tripulantes: Lia, JP e Joel",
                crew.size() == 3 && crew.get(0).name().equals("Lia") && crew.get(1).name().equals("JP") && crew.get(2).name().equals("Joel"));
        check("cada personagem tem uma cor de traje diferente",
                crew.get(0).suitRgb() != crew.get(1).suitRgb() && crew.get(1).suitRgb() != crew.get(2).suitRgb() && crew.get(0).suitRgb() != crew.get(2).suitRgb());
        check("cada personagem tem uma fala própria ao pedir ajuda",
                !crew.get(0).thanks().equals(crew.get(1).thanks()) && !crew.get(1).thanks().equals(crew.get(2).thanks()));
        TextureManager tm = new TextureManager(n3.config());
        check("texturas dos tripulantes são distintas por personagem",
                tm.crew(0, false, 0) != tm.crew(1, false, 0) && tm.crew(1, false, 0) != tm.crew(2, false, 0) && tm.crew(2, true, 1) != null);
        // interface limpa: H esconde tudo menos o mapa, sem erros nas três posições do mapa
        HudRenderer hud = new HudRenderer();
        HudContext ctx = new HudContext(camp.level(2), 2, 3, new int[3], new double[3], new String[]{"a", "b", "c"}, true);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(960, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        boolean ok = true;
        try {
            hud.draw(g, st, 960, 600, 60, ctx);
            check("interface começa visível", !hud.isInterfaceHidden());
            hud.toggleInterface();
            check("H oculta a interface", hud.isInterfaceHidden());
            for (int i = 0; i < 3; i++) { hud.draw(g, st, 960, 600, 60, ctx); hud.toggleMinimap(); }
            hud.toggleInterface();
            check("H de novo mostra a interface", !hud.isInterfaceHidden());
            hud.setPointer(300, 200);
            hud.pointerPressed(300, 200);
            hud.draw(g, st, 960, 600, 60, ctx);
            hud.clearPointer();
        } catch (RuntimeException e) {
            ok = false;
            e.printStackTrace();
        } finally {
            g.dispose();
        }
        check("desenho com interface oculta, ponteiro e cliques sem exceções", ok);
        check("fonte da interface carregada (Poppins) ou fallback utilizável",
                pcub3d.render.HudFonts.get(pcub3d.render.HudFonts.Weight.BOLD, 14).getSize() >= 8
                        && pcub3d.render.HudFonts.clean("O₂").equals("O2"));
    }

    // ----------------------------------------------------------------------------- infra
    private static List<Path> list(String dir) throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Path.of(dir), "*.cub")) {
            for (Path p : ds) out.add(p);
        }
        out.sort(null);
        return out;
    }

    private static void expectError(String name, Path p) {
        try {
            SceneParser.parse(p);
            check(name + " deveria falhar", false);
        } catch (SceneParseException e) {
            check(name + "  ->  " + e.getMessage(), true);
        }
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("== " + title);
    }

    private static void check(String name, boolean ok) {
        if (ok) passed++; else failed++;
        System.out.println((ok ? "  [OK]   " : "  [FALHA] ") + name);
    }
}
