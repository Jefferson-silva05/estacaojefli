package pcub3d.model;

/** Brecha no casco ('B'): enquanto aberta, vaza ar nas proximidades e o oxigênio cai mais rápido. */
public final class HullBreach extends WallDevice {
    private boolean sealed;

    HullBreach(int x, int y) {
        super(x, y);
    }

    public boolean isSealed() { return sealed; }

    @Override
    public int textureState() { return sealed ? 1 : 0; }

    @Override
    public DeviceKind kind() { return DeviceKind.BREACH; }

    @Override
    public String hint(GameState st) {
        return sealed ? null : "[E] Selar a brecha no casco (vazamento de ar)";
    }

    @Override
    public void activate(GameState st) {
        if (sealed) return;
        sealed = true;
        st.say("JEFLI", "Brecha selada. O vazamento de ar parou.");
    }
}
