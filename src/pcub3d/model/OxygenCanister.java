package pcub3d.model;

/** Cilindro de oxigênio (branco/azul): ao ser coletado, recarrega parte do oxigênio do jogador. */
public final class OxygenCanister extends Collectible {
    public OxygenCanister(int cellX, int cellY) {
        super(cellX, cellY);
    }

    @Override
    public CollectibleKind kind() {
        return CollectibleKind.OXYGEN;
    }
}
