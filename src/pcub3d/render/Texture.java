package pcub3d.render;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/** Textura carregada: pixels ARGB em um vetor linear, com acesso por coordenadas. */
public final class Texture {
    private final int width;
    private final int height;
    private int[] pixels;
    /** Cadeia de mipmaps (nível 0 = textura original), criada sob demanda. */
    private int[][] mips;
    private int[] mipW;
    private int[] mipH;

    public Texture(int width, int height, int[] pixels) {
        if (pixels.length != width * height) {
            throw new IllegalArgumentException("Tamanho de pixels incompatível com a textura.");
        }
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    /** Carrega uma imagem do disco; o arquivo é fechado ao final (sem vazamento de descritor). */
    public static Texture load(Path path) throws IOException {
        BufferedImage img = ImageIO.read(path.toFile());
        if (img == null) {
            throw new IOException("Formato de imagem não reconhecido: " + path);
        }
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        img.flush();
        return new Texture(w, h, px);
    }

    public int width() { return width; }
    public int height() { return height; }

    /** Pixel ARGB; coordenadas fora da textura são "enroladas". */
    public int argb(int x, int y) {
        x = Math.floorMod(x, width);
        y = Math.floorMod(y, height);
        return pixels[y * width + x];
    }

    public int[] pixels() { return pixels; }

    /** Quantidade de níveis de mipmap (1 = só a imagem original). */
    public int mipCount() {
        ensureMips();
        return mips.length;
    }

    /** Pixels do nível de mipmap dado (0 = original). */
    public int[] mipPixels(int level) {
        ensureMips();
        return mips[level];
    }

    public int mipWidth(int level) { ensureMips(); return mipW[level]; }
    public int mipHeight(int level) { ensureMips(); return mipH[level]; }

    /** Monta os mipmaps por média de blocos 2x2, para paredes distantes não "brilharem" (serrilhado). */
    private void ensureMips() {
        if (mips != null) return;
        int n = 1, w = width, h = height;
        while (w > 1 && h > 1 && n < 12) { w >>= 1; h >>= 1; n++; }
        mips = new int[n][];
        mipW = new int[n];
        mipH = new int[n];
        mips[0] = pixels;
        mipW[0] = width;
        mipH[0] = height;
        for (int l = 1; l < n; l++) {
            int pw = mipW[l - 1], ph = mipH[l - 1];
            int nw = Math.max(1, pw >> 1), nh = Math.max(1, ph >> 1);
            int[] src = mips[l - 1];
            int[] dst = new int[nw * nh];
            for (int y = 0; y < nh; y++) {
                int y0 = Math.min(ph - 1, y * 2), y1 = Math.min(ph - 1, y * 2 + 1);
                for (int x = 0; x < nw; x++) {
                    int x0 = Math.min(pw - 1, x * 2), x1 = Math.min(pw - 1, x * 2 + 1);
                    int a = src[y0 * pw + x0], b = src[y0 * pw + x1], c = src[y1 * pw + x0], d = src[y1 * pw + x1];
                    int al = ((a >>> 24) + (b >>> 24) + (c >>> 24) + (d >>> 24) + 2) >> 2;
                    int r = (((a >> 16) & 255) + ((b >> 16) & 255) + ((c >> 16) & 255) + ((d >> 16) & 255) + 2) >> 2;
                    int g = (((a >> 8) & 255) + ((b >> 8) & 255) + ((c >> 8) & 255) + ((d >> 8) & 255) + 2) >> 2;
                    int bl = ((a & 255) + (b & 255) + (c & 255) + (d & 255) + 2) >> 2;
                    dst[y * nw + x] = (al << 24) | (r << 16) | (g << 8) | bl;
                }
            }
            mips[l] = dst;
            mipW[l] = nw;
            mipH[l] = nh;
        }
    }

    /** Libera a memória dos pixels (desalocação determinística). */
    public void dispose() {
        pixels = new int[0];
        mips = null;
        mipW = null;
        mipH = null;
    }
}
