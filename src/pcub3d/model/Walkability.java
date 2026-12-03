package pcub3d.model;

/** Consulta de bloqueio de células, usada na colisão da câmera. */
@FunctionalInterface
public interface Walkability {
    boolean isBlocked(int cellX, int cellY);
}
