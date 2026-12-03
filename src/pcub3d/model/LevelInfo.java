package pcub3d.model;

/**
 * Metadados de uma fase da campanha (dados puros, sem AWT).
 *
 * @param file       caminho do .cub
 * @param title      nome da fase
 * @param briefing   frase de missão mostrada na tela de abertura
 * @param parSeconds tempo de referência para 3 estrelas
 * @param keyOffset  transposição da música (semitons) — cada fase tem sua tonalidade
 */
public record LevelInfo(String file, String title, String briefing, int parSeconds, int keyOffset) {
    /** 3 estrelas até o tempo de referência, 2 até 1,6x e 1 depois disso. */
    public int stars(double seconds) {
        if (seconds <= parSeconds) return 3;
        if (seconds <= parSeconds * 1.6) return 2;
        return 1;
    }
}
