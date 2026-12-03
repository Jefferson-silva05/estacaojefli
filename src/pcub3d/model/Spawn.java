package pcub3d.model;

/** Ponto de surgimento de uma cápsula, lido do mapa. */
public record Spawn(CollectibleKind kind, int x, int y) { }
