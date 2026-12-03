package pcub3d.model;

/**
 * Parede interativa (classe base). Cada tipo de dispositivo decide o que o jogador vê (dica de interação),
 * o que acontece ao usá-lo (tecla E) e qual variação de textura o motor deve desenhar.
 * Subclasses: {@link PowerPanel}, {@link HullBreach}, {@link InfoScreen}.
 */
public abstract class WallDevice {
    private final int x;
    private final int y;

    protected WallDevice(int x, int y) {
        this.x = x;
        this.y = y;
    }

    /** Cria o dispositivo correspondente ao tipo de célula (ou null se a célula não for um dispositivo). */
    public static WallDevice create(CellType type, int x, int y) {
        return switch (type) {
            case PANEL -> new PowerPanel(x, y);
            case BREACH -> new HullBreach(x, y);
            case MONITOR -> new InfoScreen(x, y);
            default -> null;
        };
    }

    public int x() { return x; }
    public int y() { return y; }

    /** Variação de textura: 0 = estado inicial/alerta, 1 = estado resolvido. */
    public abstract int textureState();

    /** Chave do tipo de textura (usada pelo TextureManager). */
    public abstract DeviceKind kind();

    /** Dica mostrada no HUD quando o jogador encara o dispositivo (ou null). */
    public abstract String hint(GameState st);

    /** Usa o dispositivo (tecla E). */
    public abstract void activate(GameState st);
}
