package pcub3d.model;

/** Posição inicial de um personagem no mapa (célula). */
public record ActorSpawn(ActorKind kind, int x, int y) { }
