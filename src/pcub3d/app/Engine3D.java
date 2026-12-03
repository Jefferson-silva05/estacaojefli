package pcub3d.app;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.Random;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.Timer;

import pcub3d.audio.MusicEngine;
import pcub3d.model.GameState;
import pcub3d.model.PlayerCommand;
import pcub3d.model.Scene;
import pcub3d.parser.SceneParseException;
import pcub3d.render.HudContext;
import pcub3d.render.HudRenderer;
import pcub3d.render.RaycasterEngine;
import pcub3d.render.TextureManager;

/**
 * Coordena a execução: janela, laço principal (~60 FPS), atualização do estado e renderização.
 * Encerra de forma limpa com ESC ou ao fechar a janela, liberando texturas e a janela gráfica.
 */
public final class Engine3D {
    /** Resolução interna do 3D: 640x400 (antes 480x300), ampliada com filtro suave para a janela. */
    public static final int RES_W = 640;
    public static final int RES_H = 400;
    /** Tamanho inicial da janela (960x600), proporcional ao 3D. */
    private static final double WINDOW_SCALE = 1.5;
    private static final String TITLE = "Estação JEFLI — Blackout Orbital";

    private final Campaign campaign;
    private final MusicEngine music = new MusicEngine();
    private final int[] stars;
    private final double[] times;
    private final String[] titles;
    private int levelIndex;
    private Scene scene;
    private TextureManager textures;
    private int lastEnergy;
    private int lastOxygen;
    private int lastDelivered;
    private int lastPanels;
    private int lastBreaches;
    private int lastBlackouts;
    private int lastDoors;
    private boolean lastLow;
    private int lastCrew;
    private int lastZaps;
    private Object lastDialogue;
    private final RaycasterEngine raycaster = new RaycasterEngine(RES_W, RES_H);
    private final HudRenderer hud = new HudRenderer();
    private final InputHandler input = new InputHandler();
    private final BufferedImage frameImage = new BufferedImage(RES_W, RES_H, BufferedImage.TYPE_INT_RGB);
    private final int[] pixels = ((DataBufferInt) frameImage.getRaster().getDataBuffer()).getData();
    private final Random random = new Random();

    private GameState state;
    private JFrame frame;
    private Timer timer;
    private long lastNanos;
    private double fps = 60;
    private double shake;
    private boolean closed;
    /** Canto da imagem do jogo dentro do painel (para converter a posição do mouse em coordenadas do HUD). */
    private volatile int viewOx, viewOy;

    /** Campanha completa: carrega a primeira fase. */
    public Engine3D(Campaign campaign) throws IOException, SceneParseException {
        this.campaign = campaign;
        this.stars = new int[campaign.size()];
        this.times = new double[campaign.size()];
        this.titles = new String[campaign.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = campaign.level(i).title();
        enterLevel(0, campaign.load(0));
    }

    /** Troca de fase: libera as texturas antigas, carrega as novas e reinicia o estado. */
    private void enterLevel(int index, Scene newScene) throws IOException {
        TextureManager old = textures;
        this.levelIndex = index;
        this.scene = newScene;
        this.textures = new TextureManager(newScene.config());
        if (old != null) old.close();
        this.state = new GameState(newScene);
        this.lastEnergy = 0;
        this.lastOxygen = 0;
        this.lastDelivered = 0;
        this.lastPanels = 0;
        this.lastBreaches = state.openBreaches();
        this.lastBlackouts = 0;
        this.lastDoors = 0;
        this.lastLow = false;
        this.lastCrew = 0;
        this.lastZaps = 0;
        this.lastDialogue = null;
        music.setKeyOffset(campaign.level(index).keyOffset());
        music.setMood(0);
    }

    private void goToLevel(int index) {
        try {
            enterLevel(index, campaign.load(index));
            input.clear();
        } catch (IOException | SceneParseException e) {
            System.err.println("[ERRO] não foi possível carregar a fase " + (index + 1) + ": " + e.getMessage());
        }
    }

    /** Cria a janela e inicia o laço principal. */
    public void start() {
        GamePanel panel = new GamePanel();
        panel.setPreferredSize(new Dimension((int) (RES_W * WINDOW_SCALE), (int) (RES_H * WINDOW_SCALE)));
        panel.setBackground(Color.BLACK);
        panel.setFocusable(true);
        panel.setFocusTraversalKeysEnabled(false);
        panel.addKeyListener(input);
        // o mouse não move o personagem: só faz o texto de estrelas das telas de título reagir
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { hud.setPointer(e.getX() - viewOx, e.getY() - viewOy); }
            @Override public void mouseDragged(MouseEvent e) { hud.setPointer(e.getX() - viewOx, e.getY() - viewOy); }
            @Override public void mouseExited(MouseEvent e) { hud.clearPointer(); }
            @Override public void mousePressed(MouseEvent e) { hud.pointerPressed(e.getX() - viewOx, e.getY() - viewOy); }
        };
        panel.addMouseListener(mouse);
        panel.addMouseMotionListener(mouse);

        frame = new JFrame(TITLE);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });
        frame.setContentPane(panel);
        frame.pack();
        frame.setMinimumSize(new Dimension(640, 400));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        panel.requestFocusInWindow();

        music.start();   // sem placa de som, segue em silêncio
        lastNanos = System.nanoTime();
        timer = new Timer(1000 / 60, e -> tick(panel));
        timer.setCoalesce(true);
        timer.start();
    }

    private void tick(JPanel panel) {
        long now = System.nanoTime();
        double dt = Math.min(0.05, (now - lastNanos) / 1e9);
        lastNanos = now;
        if (dt > 0) fps = fps * 0.95 + (1.0 / dt) * 0.05;

        Integer key;
        while ((key = input.pollPress()) != null) {
            switch (key) {
                case KeyEvent.VK_ESCAPE -> { shutdown(); return; }
                case KeyEvent.VK_ENTER, KeyEvent.VK_SPACE -> {
                    if (state.phase() == GameState.Phase.INTRO) state.startPlaying();
                    else if (state.phase() == GameState.Phase.VICTORY) advance();
                }
                case KeyEvent.VK_E -> state.interact();
                case KeyEvent.VK_M -> hud.toggleMinimap();
                case KeyEvent.VK_H -> { if (state.phase() == GameState.Phase.PLAYING) hud.toggleInterface(); }
                case KeyEvent.VK_N -> music.toggleMuted();
                case KeyEvent.VK_F3 -> hud.toggleFps();
                default -> { }
            }
        }

        PlayerCommand cmd = state.phase() == GameState.Phase.PLAYING ? input.command() : PlayerCommand.NONE;
        state.update(dt, cmd);
        if (state.consumeBump()) shake = 0.18;
        if (shake > 0) shake = Math.max(0, shake - dt);
        updateAudio();

        raycaster.render(state, textures, pixels);
        panel.repaint();
    }

    /** ENTER na tela de fase concluída: próxima fase ou, no fim, recomeça a campanha. */
    private void advance() {
        if (levelIndex + 1 < campaign.size()) {
            goToLevel(levelIndex + 1);
        } else {
            java.util.Arrays.fill(stars, 0);
            java.util.Arrays.fill(times, 0);
            goToLevel(0);
        }
    }

    /** Sincroniza a trilha com o estado do jogo e dispara os efeitos sonoros. */
    private void updateAudio() {
        GameState.Phase ph = state.phase();
        switch (ph) {
            case INTRO -> music.setMood(0);
            case PLAYING -> music.setMood(state.mood());
            case VICTORY -> music.setMood(1);
        }
        music.setTension(ph == GameState.Phase.PLAYING && state.isOxygenLow() ? 1.0 - state.oxygenFraction() / 0.30 : 0.0);
        int energy = state.collectedOfKind(pcub3d.model.CollectibleKind.ENERGY);
        int oxygen = state.collectedOfKind(pcub3d.model.CollectibleKind.OXYGEN);
        if (energy > lastEnergy) music.sfxPickup();
        if (oxygen > lastOxygen) music.sfxOxygen();
        lastEnergy = energy;
        lastOxygen = oxygen;
        if (state.core().delivered() > lastDelivered) music.sfxDeliver();
        lastDelivered = state.core().delivered();
        if (state.activePanels() > lastPanels) music.sfxPower();
        lastPanels = state.activePanels();
        if (state.openBreaches() < lastBreaches) music.sfxSeal();
        lastBreaches = state.openBreaches();
        if (state.doorsOpened() > lastDoors) music.sfxAirlock();
        lastDoors = state.doorsOpened();
        if (state.blackouts() > lastBlackouts) music.sfxRespawn();
        lastBlackouts = state.blackouts();
        if (state.crewRescued() > lastCrew) music.sfxRescue();
        lastCrew = state.crewRescued();
        if (state.zaps() > lastZaps) music.sfxZap();
        lastZaps = state.zaps();
        Object dlg = state.dialogue();
        if (dlg != null && dlg != lastDialogue) music.sfxTalk();
        lastDialogue = dlg;
        boolean low = ph == GameState.Phase.PLAYING && state.isOxygenLow();
        if (low && !lastLow) music.sfxAlarm();
        lastLow = low;
        if (ph == GameState.Phase.VICTORY && stars[levelIndex] == 0) {
            times[levelIndex] = state.elapsed();
            stars[levelIndex] = Math.max(1, campaign.level(levelIndex).parSeconds() <= 0 ? 3
                    : campaign.level(levelIndex).stars(state.elapsed()));
            music.sfxLevelDone();
        }
    }

    /** Encerramento limpo: para o laço, libera texturas e fecha a janela. */
    public void shutdown() {
        if (closed) return;
        closed = true;
        if (timer != null) timer.stop();
        music.close();
        textures.close();
        if (frame != null) frame.dispose();
        System.exit(0);
    }

    /** Painel que escala a imagem 3D mantendo a proporção e desenha o HUD por cima. */
    private final class GamePanel extends JPanel {
        private static final long serialVersionUID = 1L;

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0.create();
            int pw = getWidth(), ph = getHeight();
            double scale = Math.min((double) pw / RES_W, (double) ph / RES_H);
            int w = (int) (RES_W * scale), h = (int) (RES_H * scale);
            int ox = (pw - w) / 2, oy = (ph - h) / 2;
            viewOx = ox;
            viewOy = oy;
            if (shake > 0) {
                ox += (int) ((random.nextDouble() - 0.5) * 10 * shake / 0.18);
                oy += (int) ((random.nextDouble() - 0.5) * 10 * shake / 0.18);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(frameImage, ox, oy, w, h, null);
            g.translate(ox, oy);
            g.setClip(0, 0, w, h);
            hud.draw(g, state, w, h, fps, new HudContext(campaign.level(levelIndex), levelIndex, campaign.size(),
                    stars, times, titles, !music.isMuted()));
            g.dispose();
        }
    }
}
