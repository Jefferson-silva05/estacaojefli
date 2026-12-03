package pcub3d.render;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.font.TextAttribute;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Fontes da interface. Carrega a Poppins (pasta assets/fonts, licença OFL) para o visual ser igual em qualquer
 * computador; se os arquivos não estiverem lá, cai para uma sans-serif do sistema. Instâncias em cache
 * (derivar fonte a cada quadro seria caro).
 */
public final class HudFonts {
    public enum Weight { LIGHT, REGULAR, MEDIUM, BOLD }

    private static final String DIR = "assets/fonts/";
    private static final String[] FILES = {"Poppins-Light.ttf", "Poppins-Regular.ttf", "Poppins-Medium.ttf", "Poppins-Bold.ttf"};
    private static final Font[] BASE = new Font[4];
    private static final Map<Long, Font> CACHE = new HashMap<>();
    private static boolean loaded;

    private HudFonts() { }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        for (int i = 0; i < FILES.length; i++) {
            try {
                File f = new File(DIR + FILES[i]);
                if (f.isFile()) {
                    BASE[i] = Font.createFont(Font.TRUETYPE_FONT, f);
                    ge.registerFont(BASE[i]);
                }
            } catch (Exception | Error e) {
                BASE[i] = null;
            }
        }
    }

    /** Fonte no peso e tamanho (px) dados; {@code tracking} é o espaçamento entre letras (fração do corpo, 0 = normal). */
    public static synchronized Font get(Weight w, double size, float tracking) {
        load();
        float sz = (float) Math.max(8, Math.round(size * 2) / 2.0);
        long key = ((long) w.ordinal() << 48) ^ ((long) Math.round(sz * 2) << 16) ^ Math.round(tracking * 1000);
        Font cached = CACHE.get(key);
        if (cached != null) return cached;
        Font base = BASE[w.ordinal()];
        Font f;
        if (base != null) {
            f = base.deriveFont(sz);
        } else {
            int style = w == Weight.BOLD || w == Weight.MEDIUM ? Font.BOLD : Font.PLAIN;
            f = new Font(Font.SANS_SERIF, style, Math.round(sz));
        }
        if (tracking != 0f) {
            Map<TextAttribute, Object> attrs = new HashMap<>();
            attrs.put(TextAttribute.TRACKING, tracking);
            f = f.deriveFont(attrs);
        }
        CACHE.put(key, f);
        return f;
    }

    public static Font get(Weight w, double size) { return get(w, size, 0f); }

    /** Troca símbolos que a fonte não tem (subscrito, setas) por equivalentes simples. */
    public static String clean(String s) {
        if (s == null) return "";
        return s.replace('₂', '2').replace("➜", "->");
    }
}
