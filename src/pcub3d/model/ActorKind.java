package pcub3d.model;

/** Tipos de personagem do cenário. */
public enum ActorKind {
    /** Tripulante sobrevivente ('T'): precisa de uma célula de energia para ser reanimado. */
    CREW,
    /** Drone de manutenção ('D'): hostil em setor sem energia, calmo em setor energizado. */
    DRONE
}
