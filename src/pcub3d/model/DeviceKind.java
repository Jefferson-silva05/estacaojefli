package pcub3d.model;

/** Tipos de parede interativa (cada um tem seu par de texturas no arquivo .cub). */
public enum DeviceKind {
    PANEL("PANEL", CellType.PANEL),
    BREACH("BREACH", CellType.BREACH),
    SCREEN("SCREEN", CellType.MONITOR);

    private final String keyPrefix;
    private final CellType cell;

    DeviceKind(String keyPrefix, CellType cell) {
        this.keyPrefix = keyPrefix;
        this.cell = cell;
    }

    /** Prefixo das chaves do .cub: PANEL_OFF/PANEL_ON, BREACH_LEAK/BREACH_SEALED, SCREEN. */
    public String keyPrefix() { return keyPrefix; }

    public CellType cell() { return cell; }
}
