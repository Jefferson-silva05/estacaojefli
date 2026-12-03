package pcub3d.model;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;

/**
 * Configurações da cena lidas do .cub: caminhos de textura (já validados) e cores.
 * Chaves de textura: NO SO WE EA (setor sem energia), *_MID (reserva) e *_LIVE (energia plena),
 * DOOR, CORE_0..CORE_3, CELL_E, CELL_O, PANEL_OFF/ON, BREACH_LEAK/SEALED, SCREEN.
 */
public final class SceneConfig {
    public static final String[] STAGE_SUFFIX = {"", "_MID", "_LIVE"};

    private final Map<String, Path> textures;
    private final int floorDry;
    private final int ceilingDry;
    private final int floorLive;
    private final int ceilingLive;

    public SceneConfig(Map<String, Path> textures, int floorDry, int ceilingDry, int floorLive, int ceilingLive) {
        this.textures = Collections.unmodifiableMap(textures);
        this.floorDry = floorDry;
        this.ceilingDry = ceilingDry;
        this.floorLive = floorLive;
        this.ceilingLive = ceilingLive;
    }

    public boolean has(String key) {
        return textures.containsKey(key);
    }

    public Path texture(String key) {
        return textures.get(key);
    }

    /** Textura de parede para a orientação e estágio (0 sem energia, 1 reserva, 2 energia plena), com fallback. */
    public Path wall(Orientation o, int stage) {
        for (int s = Math.min(stage, 2); s >= 0; s--) {
            Path p = textures.get(o.key() + STAGE_SUFFIX[s]);
            if (p != null) return p;
        }
        return textures.get(o.key());
    }

    public int floorDry() { return floorDry; }
    public int ceilingDry() { return ceilingDry; }
    public int floorLive() { return floorLive; }
    public int ceilingLive() { return ceilingLive; }
}
