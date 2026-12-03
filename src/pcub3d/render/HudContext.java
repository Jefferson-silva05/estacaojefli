package pcub3d.render;

import pcub3d.model.LevelInfo;

/**
 * Informações da campanha que o HUD precisa para desenhar (fase atual, estrelas, tempos, música).
 *
 * @param level      fase atual
 * @param index      índice da fase (0-based)
 * @param count      total de fases
 * @param stars      estrelas por fase (0 = ainda não concluída)
 * @param times      tempo (s) por fase concluída
 * @param titles     nomes de todas as fases
 * @param musicOn    música ligada?
 */
public record HudContext(LevelInfo level, int index, int count, int[] stars, double[] times,
                         String[] titles, boolean musicOn) {

    /** Contexto de uma partida avulsa (um único mapa). */
    public static HudContext single(String title) {
        LevelInfo li = new LevelInfo("", title, "Religue os painéis, recolha as células de energia e leve-as ao Núcleo.", 0, 0);
        return new HudContext(li, 0, 1, new int[1], new double[1], new String[]{title}, true);
    }

    public boolean hasNext() { return index + 1 < count; }
    public String nextTitle() { return hasNext() ? titles[index + 1] : ""; }
}
