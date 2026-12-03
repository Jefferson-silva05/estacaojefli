package pcub3d.model;

/** Intenção de movimento do jogador no quadro atual (valores de -1 a 1). */
public record PlayerCommand(double forward, double strafe, double turn, boolean run) {
    public static final PlayerCommand NONE = new PlayerCommand(0, 0, 0, false);
}
