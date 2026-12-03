package pcub3d.model;

/**
 * Próximo objetivo sugerido ao jogador (posição no mapa + descrição), usado pelo minimapa.
 *
 * @param kind tipo do objetivo (cor da rota)
 * @param rgb  cor própria do objetivo (traje do tripulante) ou -1 para usar a cor do tipo
 */
public record GuideTarget(double x, double y, String label, GuideKind kind, int rgb) {
    public GuideTarget(double x, double y, String label) {
        this(x, y, label, GuideKind.CELL, -1);
    }
}
