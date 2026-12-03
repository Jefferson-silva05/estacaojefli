package pcub3d.model;

/** Orientação cardeal de uma face de parede (e chave correspondente no arquivo .cub). */
public enum Orientation {
    NORTH("NO"), SOUTH("SO"), WEST("WE"), EAST("EA");

    private final String key;

    Orientation(String key) {
        this.key = key;
    }

    /** Chave usada no arquivo .cub (NO, SO, WE, EA). */
    public String key() {
        return key;
    }
}
