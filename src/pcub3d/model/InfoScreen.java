package pcub3d.model;

/** Terminal de informações ('M'): mostra o estado da estação (oxigênio, setores e células pendentes). */
public final class InfoScreen extends WallDevice {
    InfoScreen(int x, int y) {
        super(x, y);
    }

    @Override
    public int textureState() { return 0; }

    @Override
    public DeviceKind kind() { return DeviceKind.SCREEN; }

    @Override
    public String hint(GameState st) {
        return "[E] Ler o terminal da estação";
    }

    @Override
    public void activate(GameState st) {
        st.postMessage(String.format("Terminal: O₂ %d%% · setores online %d/%d · células pendentes %d.",
                (int) Math.round(st.oxygen()), st.activePanels(), st.totalPanels(), st.remainingCells()));
        GuideTarget g = st.guide();
        if (g != null) st.postMessage("Próximo objetivo: " + g.label() + ".");
    }
}
