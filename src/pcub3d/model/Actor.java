package pcub3d.model;

/**
 * Personagem do cenário (classe base). Cada tipo decide como se comporta a cada quadro
 * ({@link CrewMember} fica parado esperando ajuda; {@link PatrolDrone} patrulha).
 */
public abstract class Actor {
    protected double x;
    protected double y;

    protected Actor(int cellX, int cellY) {
        this.x = cellX + 0.5;
        this.y = cellY + 0.5;
    }

    /** Cria o personagem correspondente ao ponto de partida. */
    static Actor create(ActorSpawn s, GameMap map, int crewIndex) {
        return switch (s.kind()) {
            case CREW -> new CrewMember(s.x(), s.y(), crewIndex);
            case DRONE -> new PatrolDrone(s.x(), s.y(), map);
        };
    }

    public double x() { return x; }
    public double y() { return y; }
    public abstract ActorKind kind();

    /** Atualiza o comportamento (chamado a cada quadro durante o jogo). */
    abstract void update(GameState st, double dt);
}
