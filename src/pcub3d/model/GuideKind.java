package pcub3d.model;

/** Tipo do objetivo indicado pelo mapa (define a cor da rota). */
public enum GuideKind {
    /** Cilindro de oxigênio. */
    OXYGEN,
    /** Painel de energia a religar. */
    PANEL,
    /** Tripulante que precisa de uma célula. */
    CREW,
    /** Núcleo de energia. */
    CORE,
    /** Célula de energia a coletar. */
    CELL
}
