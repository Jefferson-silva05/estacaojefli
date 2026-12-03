package pcub3d.model;

/** Tipos de item coletável: célula de energia (entregue ao núcleo) e cilindro de oxigênio (recarrega o ar). */
public enum CollectibleKind {
    ENERGY("célula de energia"), OXYGEN("cilindro de oxigênio");

    private final String label;

    CollectibleKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
