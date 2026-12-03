package pcub3d.model;

/** Painel de energia ('X'): ao ser acionado, religa o setor onde está (luzes, oxigênio e paredes acendem). */
public final class PowerPanel extends WallDevice {
    private boolean active;

    PowerPanel(int x, int y) {
        super(x, y);
    }

    public boolean isActive() { return active; }

    @Override
    public int textureState() { return active ? 1 : 0; }

    @Override
    public DeviceKind kind() { return DeviceKind.PANEL; }

    @Override
    public String hint(GameState st) {
        String sector = st.map().sectorName(st.map().sectorAt(x(), y()));
        return active ? sector + ": energia online" : "[E] Religar a energia do " + sector;
    }

    @Override
    public void activate(GameState st) {
        if (active) {
            st.postMessage("Este setor já está com energia.");
            return;
        }
        active = true;
        st.onPanelActivated(this);
    }
}
