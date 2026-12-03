package pcub3d.render;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import pcub3d.model.DeviceKind;
import pcub3d.model.Orientation;
import pcub3d.model.SceneConfig;

/**
 * Carrega e mantém em memória as texturas do jogo: paredes por orientação e por estágio de energia do setor
 * (0 sem energia, 1 reserva, 2 energia plena), paredes interativas (painel, brecha, terminal), eclusa,
 * itens e o Núcleo de Energia (com transição contínua entre os 4 estágios conforme a religação da estação).
 */
public final class TextureManager implements AutoCloseable {
    private final Map<Orientation, Texture[]> stages = new EnumMap<>(Orientation.class);
    private final Map<String, Texture> devices = new HashMap<>();
    private final Texture[] cores = new Texture[4];
    /** Tripulantes por personagem (0 Lia, 1 JP, 2 Joel): 0-1 esperando ajuda, 2-3 reanimado. */
    private final Texture[][] crew = new Texture[3][4];
    private static final String[] CREW_PREFIX = {"CREW_", "CREW_B_", "CREW_C_"};
    private final Texture[] drones = new Texture[4];   // 0-1 hostil, 2-3 calmo
    private Texture currentCore;
    private final Texture door;
    private final Texture energyCell;
    private final Texture oxygenCanister;
    private double builtLevel = -1;
    private boolean closed;

    public TextureManager(SceneConfig cfg) throws IOException {
        for (Orientation o : Orientation.values()) {
            Texture[] st = new Texture[3];
            Path last = null;
            for (int s = 0; s < 3; s++) {
                Path p = cfg.wall(o, s);
                st[s] = (last != null && last.equals(p)) ? st[s - 1] : Texture.load(p);
                last = p;
            }
            stages.put(o, st);
        }
        for (int i = 0; i < 4; i++) cores[i] = Texture.load(cfg.texture("CORE_" + i));
        for (String key : new String[]{"PANEL_OFF", "PANEL_ON", "BREACH_LEAK", "BREACH_SEALED", "SCREEN"}) {
            if (cfg.has(key)) devices.put(key, Texture.load(cfg.texture(key)));
        }
        for (int i = 0; i < 4; i++) {
            for (int v = 0; v < 3; v++) {
                String key = CREW_PREFIX[v] + i;
                if (cfg.has(key)) crew[v][i] = Texture.load(cfg.texture(key));
            }
            if (cfg.has("DRONE_" + i)) drones[i] = Texture.load(cfg.texture("DRONE_" + i));
        }
        door = cfg.has("DOOR") ? Texture.load(cfg.texture("DOOR")) : null;
        energyCell = cfg.has("CELL_E") ? Texture.load(cfg.texture("CELL_E")) : null;
        oxygenCanister = cfg.has("CELL_O") ? Texture.load(cfg.texture("CELL_O")) : null;
        setRecovery(0.0);
    }

    /** Textura da parede na orientação dada e no estágio de energia do setor (0 a 2). */
    public Texture wall(Orientation o, int stage) {
        return stages.get(o)[Math.max(0, Math.min(2, stage))];
    }

    /** Textura da parede interativa no estado dado (0 inicial/alerta, 1 resolvido); null se não definida. */
    public Texture device(DeviceKind kind, int state) {
        String key = switch (kind) {
            case PANEL -> state == 0 ? "PANEL_OFF" : "PANEL_ON";
            case BREACH -> state == 0 ? "BREACH_LEAK" : "BREACH_SEALED";
            case SCREEN -> "SCREEN";
        };
        return devices.get(key);
    }

    /** Tripulante (Lia): esperando ajuda (rescued=false) ou reanimado; frame 0 ou 1 (animação). */
    public Texture crew(boolean rescued, int frame) { return crew(0, rescued, frame); }

    /** Tripulante do personagem dado (0 Lia, 1 JP, 2 Joel); sem a variante no mapa, usa o traje da Lia. */
    public Texture crew(int variant, boolean rescued, int frame) {
        int idx = (rescued ? 2 : 0) + (frame & 1);
        Texture t = crew[Math.floorMod(variant, crew.length)][idx];
        return t != null ? t : crew[0][idx];
    }

    /** Drone: hostil (vermelho) ou calmo (ciano); frame 0 ou 1 (animação). */
    public Texture drone(boolean hostile, int frame) { return drones[(hostile ? 0 : 2) + (frame & 1)]; }

    public Texture door() { return door; }
    public Texture energyCell() { return energyCell; }
    public Texture oxygenCanister() { return oxygenCanister; }
    public Texture core() { return currentCore; }

    /** Atualiza o estágio visual do núcleo (crossfade contínuo) quando a religação muda de forma perceptível. */
    public void setRecovery(double level) {
        level = Math.max(0, Math.min(1, level));
        if (Math.abs(level - builtLevel) < 0.004 && builtLevel >= 0) return;
        builtLevel = level;
        double t = level * 3.0;
        int a = Math.min(3, (int) Math.floor(t));
        int b = Math.min(3, a + 1);
        Texture old = currentCore;
        currentCore = (a == b || t - a < 0.01) ? cores[a] : crossfade(cores[a], cores[b], t - a);
        if (old != null && old != currentCore && !isStage(old)) old.dispose();
    }

    private boolean isStage(Texture t) {
        for (Texture c : cores) if (c == t) return true;
        return false;
    }

    private static Texture crossfade(Texture a, Texture b, double t) {
        int w = a.width(), h = a.height();
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y * w + x] = mix(a.argb(x, y), b.argb(x, y), t);
            }
        }
        return new Texture(w, h, out);
    }

    private static int mix(int p, int q, double t) {
        if (t <= 0) return p;
        if (t >= 1) return q;
        int pa = p >>> 24, qa = q >>> 24;
        // pixel totalmente transparente não contribui com cor (evita halos escuros no crossfade)
        if (pa == 0 && qa > 0) p = (q & 0x00FFFFFF);
        else if (qa == 0 && pa > 0) q = (p & 0x00FFFFFF);
        int a = lerp(pa, qa, t);
        int r = lerp((p >> 16) & 255, (q >> 16) & 255, t);
        int g = lerp((p >> 8) & 255, (q >> 8) & 255, t);
        int b = lerp(p & 255, q & 255, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerp(int a, int b, double t) {
        return (int) (a + (b - a) * t + 0.5);
    }

    /** Libera todas as texturas. Pode ser chamado mais de uma vez. */
    @Override
    public void close() {
        if (closed) return;
        closed = true;
        for (Texture[] st : stages.values()) {
            Texture prev = null;
            for (Texture t : st) {
                if (t != null && t != prev) t.dispose();
                prev = t;
            }
        }
        for (Texture t : devices.values()) t.dispose();
        for (Texture t : cores) if (t != null) t.dispose();
        for (Texture[] row : crew) for (Texture t : row) if (t != null) t.dispose();
        for (Texture t : drones) if (t != null) t.dispose();
        if (currentCore != null) currentCore.dispose();
        if (door != null) door.dispose();
        if (energyCell != null) energyCell.dispose();
        if (oxygenCanister != null) oxygenCanister.dispose();
        stages.clear();
        devices.clear();
    }
}
