package pcub3d.model;

/**
 * Drone de manutenção avariado. Em setor SEM energia patrulha rápido e dá choque (tira oxigênio);
 * quando o painel do setor é religado ele reinicia: fica calmo, lento e inofensivo.
 * Patrulha em linha reta pelo eixo mais livre, sem sair do próprio setor nem atravessar eclusas.
 */
public final class PatrolDrone extends Actor {
    private static final double HOSTILE_SPEED = 1.15;
    private static final double CALM_SPEED = 0.35;
    private static final double ZAP_RADIUS = 0.8;
    private static final double ZAP_COOLDOWN = 3.0;

    private final GameMap map;
    private final int homeSector;
    private final boolean horizontal;
    private int dir = 1;
    private double cooldown;
    private boolean hostile = true;

    PatrolDrone(int cellX, int cellY, GameMap map) {
        super(cellX, cellY);
        this.map = map;
        this.homeSector = map.sectorAt(cellX, cellY);
        this.horizontal = run(cellX, cellY, 1, 0) + run(cellX, cellY, -1, 0) >= run(cellX, cellY, 0, 1) + run(cellX, cellY, 0, -1);
    }

    /** Quantas células livres do mesmo setor há na direção dada. */
    private int run(int cx, int cy, int dx, int dy) {
        int n = 0;
        for (int i = 1; i < 60; i++) {
            int x = cx + dx * i, y = cy + dy * i;
            if (map.cell(x, y) != CellType.EMPTY || map.sectorAt(x, y) != homeSector) break;
            n++;
        }
        return n;
    }

    @Override
    public ActorKind kind() { return ActorKind.DRONE; }

    public boolean isHostile() { return hostile; }
    public int homeSector() { return homeSector; }
    /** Quadro de animação (0 ou 1). */
    public int frame(double clock) { return ((int) (clock * (hostile ? 7 : 3))) & 1; }

    @Override
    void update(GameState st, double dt) {
        hostile = !st.isOnline(homeSector);
        double speed = hostile ? HOSTILE_SPEED : CALM_SPEED;
        double nx = x + (horizontal ? dir * speed * dt : 0);
        double ny = y + (horizontal ? 0 : dir * speed * dt);
        double px = nx + (horizontal ? dir * 0.4 : 0), py = ny + (horizontal ? 0 : dir * 0.4);
        int cx = (int) Math.floor(px), cy = (int) Math.floor(py);
        if (map.cell(cx, cy) != CellType.EMPTY || map.sectorAt(cx, cy) != homeSector) {
            dir = -dir;
        } else {
            x = nx;
            y = ny;
        }
        cooldown -= dt;
        if (hostile && cooldown <= 0) {
            Camera cam = st.camera();
            if (Math.hypot(cam.x() - x, cam.y() - y) < ZAP_RADIUS) {
                cooldown = ZAP_COOLDOWN;
                st.onDroneZap(this);
            }
        }
    }
}
