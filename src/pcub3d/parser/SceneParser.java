package pcub3d.parser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import pcub3d.model.ActorKind;
import pcub3d.model.ActorSpawn;
import pcub3d.model.CellType;
import pcub3d.model.CollectibleKind;
import pcub3d.model.GameMap;
import pcub3d.model.Orientation;
import pcub3d.model.Scene;
import pcub3d.model.SceneConfig;
import pcub3d.model.Spawn;

/**
 * Lê e valida arquivos de cena .cub.
 *
 * <p>Cabeçalho (texturas e cores):
 * <pre>
 *   NO/SO/WE/EA &lt;img&gt;          paredes (estado seco)         [obrigatório]
 *   NO_MID.. / NO_LIVE..        paredes (recuperação / vivo)  [opcional, grupo completo]
 *   DOOR &lt;img&gt;                 eclusa                        [se o mapa tiver G]
 *   CORE_0..CORE_3 &lt;img&gt;       estágios do Núcleo de Energia [obrigatório]
 *   CELL_E / CELL_O &lt;img&gt;      célula de energia / cilindro O2 [se o mapa tiver P / A]
 *   CREW_0..3 / CREW_B_0..3 / CREW_C_0..3   tripulantes Lia / JP / Joel (as variantes B e C são opcionais)
 *   PANEL_OFF/PANEL_ON, BREACH_LEAK/BREACH_SEALED, SCREEN        [se o mapa tiver X / B / M]
 *   F r,g,b   C r,g,b           chão e teto (sem energia)     [obrigatório]
 *   F_LIVE r,g,b  C_LIVE r,g,b  chão e teto (energizado)      [opcional]
 * </pre>
 * Mapa: {@code 0} livre, {@code 1} parede, {@code N S E W} início (exatamente um),
 * {@code G} eclusa, {@code P} célula de energia, {@code A} cilindro de oxigênio,
 * {@code R} Núcleo de Energia (exatamente um), e paredes interativas {@code X} painel de energia,
 * {@code B} brecha no casco, {@code M} terminal. Espaço em branco = vazio fora da estação.
 */
public final class SceneParser {
    private static final String MAP_CHARS = "01NSEWGPARXBMTD ";
    private static final Set<String> WALL_KEYS = new HashSet<>();
    private static final Set<String> TEXTURE_KEYS = new HashSet<>();
    private static final Set<String> COLOR_KEYS = Set.of("F", "C", "F_LIVE", "C_LIVE");
    private static final String[] IMAGE_EXT = {".png", ".jpg", ".jpeg", ".bmp", ".gif"};

    static {
        for (Orientation o : Orientation.values()) {
            for (String suffix : SceneConfig.STAGE_SUFFIX) {
                WALL_KEYS.add(o.key() + suffix);
            }
        }
        TEXTURE_KEYS.addAll(WALL_KEYS);
        TEXTURE_KEYS.addAll(List.of("DOOR", "CORE_0", "CORE_1", "CORE_2", "CORE_3", "CELL_E", "CELL_O",
                "PANEL_OFF", "PANEL_ON", "BREACH_LEAK", "BREACH_SEALED", "SCREEN",
                "CREW_0", "CREW_1", "CREW_2", "CREW_3",
                "CREW_B_0", "CREW_B_1", "CREW_B_2", "CREW_B_3", "CREW_C_0", "CREW_C_1", "CREW_C_2", "CREW_C_3",
                "DRONE_0", "DRONE_1", "DRONE_2", "DRONE_3"));
    }

    private SceneParser() { }

    /** Lê e valida o arquivo; lança {@link SceneParseException} em qualquer inconsistência. */
    public static Scene parse(Path file) throws SceneParseException {
        if (file == null || !Files.isRegularFile(file)) {
            throw new SceneParseException("Arquivo de cena não encontrado: " + file);
        }
        if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".cub")) {
            throw new SceneParseException("O arquivo de cena deve ter extensão .cub: " + file.getFileName());
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new SceneParseException("Não foi possível ler o arquivo de cena: " + e.getMessage(), e);
        }

        Map<String, String> textureRaw = new LinkedHashMap<>();
        Map<String, int[]> colors = new HashMap<>();
        List<String> mapLines = new ArrayList<>();
        int mapFirstLine = -1;
        boolean mapEnded = false;

        for (int i = 0; i < lines.size(); i++) {
            String raw = stripBom(lines.get(i), i);
            int lineNo = i + 1;
            boolean blank = raw.trim().isEmpty();

            if (!mapLines.isEmpty()) {                     // já dentro do mapa
                if (blank) { mapEnded = true; continue; }
                if (mapEnded) {
                    throw new SceneParseException("linha vazia no meio do mapa (o mapa deve ser o último elemento e contínuo).", lineNo);
                }
                mapLines.add(raw);
                continue;
            }
            if (blank || raw.trim().startsWith("#")) continue;

            String[] parts = raw.trim().split("\\s+", 2);
            String key = parts[0];
            if (parts.length == 2 && (TEXTURE_KEYS.contains(key) || COLOR_KEYS.contains(key))) {
                if (textureRaw.containsKey(key) || colors.containsKey(key)) {
                    throw new SceneParseException("chave '" + key + "' duplicada.", lineNo);
                }
                if (COLOR_KEYS.contains(key)) colors.put(key, parseRgb(parts[1], key, lineNo));
                else textureRaw.put(key, parts[1].trim());
            } else if (isMapLine(raw)) {
                mapLines.add(raw);
                mapFirstLine = lineNo;
            } else if (parts.length == 1 && (TEXTURE_KEYS.contains(key) || COLOR_KEYS.contains(key))) {
                throw new SceneParseException("a chave '" + key + "' está sem valor.", lineNo);
            } else {
                throw new SceneParseException("linha não reconhecida: \"" + raw.trim() + "\".", lineNo);
            }
        }

        // ---- cabeçalho ----------------------------------------------------------------
        for (String req : new String[]{"F", "C"}) {
            if (!colors.containsKey(req)) throw new SceneParseException("cor obrigatória ausente: " + req + ".");
        }
        for (Orientation o : Orientation.values()) {
            if (!textureRaw.containsKey(o.key())) {
                throw new SceneParseException("textura obrigatória ausente: " + o.key() + ".");
            }
        }
        requireGroup(textureRaw, "_MID");
        requireGroup(textureRaw, "_LIVE");
        for (int i = 0; i < 4; i++) {
            if (!textureRaw.containsKey("CORE_" + i)) {
                throw new SceneParseException("textura obrigatória ausente: CORE_" + i + " (estágios do núcleo 0 a 3).");
            }
        }
        if (mapLines.isEmpty()) throw new SceneParseException("o arquivo não contém um mapa.");

        // ---- mapa ---------------------------------------------------------------------
        int h = mapLines.size();
        int w = 0;
        for (String l : mapLines) w = Math.max(w, l.length());
        CellType[][] cells = new CellType[h][w];
        for (CellType[] row : cells) Arrays.fill(row, CellType.VOID);

        int startX = -1, startY = -1, coreX = -1, coreY = -1;
        char facing = 'N';
        int starts = 0, cores = 0, doorCount = 0;
        boolean hasE = false, hasO = false, hasPanel = false, hasBreach = false, hasScreen = false;
        boolean hasCrew = false, hasDrone = false;
        List<Spawn> spawns = new ArrayList<>();
        List<ActorSpawn> actors = new ArrayList<>();

        for (int y = 0; y < h; y++) {
            String l = mapLines.get(y);
            for (int x = 0; x < l.length(); x++) {
                char c = l.charAt(x);
                int lineNo = mapFirstLine + y;
                switch (c) {
                    case ' ' -> cells[y][x] = CellType.VOID;
                    case '0' -> cells[y][x] = CellType.EMPTY;
                    case '1' -> cells[y][x] = CellType.WALL;
                    case 'G' -> { cells[y][x] = CellType.DOOR; doorCount++; }
                    case 'R' -> { cells[y][x] = CellType.CORE; cores++; coreX = x; coreY = y; }
                    case 'X' -> { cells[y][x] = CellType.PANEL; hasPanel = true; }
                    case 'B' -> { cells[y][x] = CellType.BREACH; hasBreach = true; }
                    case 'M' -> { cells[y][x] = CellType.MONITOR; hasScreen = true; }
                    case 'T' -> { cells[y][x] = CellType.EMPTY; actors.add(new ActorSpawn(ActorKind.CREW, x, y)); hasCrew = true; }
                    case 'D' -> { cells[y][x] = CellType.EMPTY; actors.add(new ActorSpawn(ActorKind.DRONE, x, y)); hasDrone = true; }
                    case 'P' -> { cells[y][x] = CellType.EMPTY; spawns.add(new Spawn(CollectibleKind.ENERGY, x, y)); hasE = true; }
                    case 'A' -> { cells[y][x] = CellType.EMPTY; spawns.add(new Spawn(CollectibleKind.OXYGEN, x, y)); hasO = true; }
                    case 'N', 'S', 'E', 'W' -> {
                        cells[y][x] = CellType.EMPTY;
                        starts++; startX = x; startY = y; facing = c;
                    }
                    default -> throw new SceneParseException(
                            "caractere inválido '" + c + "' no mapa (coluna " + (x + 1) + "). Permitidos: 0 1 N S E W G P A R X B M T D e espaço.", lineNo);
                }
            }
        }
        if (starts == 0) throw new SceneParseException("o mapa não possui posição inicial do jogador (N, S, E ou W).");
        if (starts > 1) throw new SceneParseException("o mapa possui " + starts + " posições iniciais; deve haver exatamente uma.");
        if (cores == 0) throw new SceneParseException("o mapa não possui o Núcleo de Energia (R).");
        if (cores > 1) throw new SceneParseException("o mapa possui " + cores + " núcleos (R); deve haver exatamente um.");
        if (!hasE) throw new SceneParseException("o mapa não possui nenhuma célula de energia (P).");
        if (doorCount > 0 && !textureRaw.containsKey("DOOR")) {
            throw new SceneParseException("o mapa usa eclusas (G), mas a textura DOOR não foi definida.");
        }
        if (!textureRaw.containsKey("CELL_E")) {
            throw new SceneParseException("o mapa usa células de energia (P), mas a textura CELL_E não foi definida.");
        }
        if (hasO && !textureRaw.containsKey("CELL_O")) {
            throw new SceneParseException("o mapa usa cilindros de oxigênio (A), mas a textura CELL_O não foi definida.");
        }
        requireTextures(textureRaw, hasPanel, "painéis de energia (X)", "PANEL_OFF", "PANEL_ON");
        requireTextures(textureRaw, hasBreach, "brechas no casco (B)", "BREACH_LEAK", "BREACH_SEALED");
        requireTextures(textureRaw, hasScreen, "terminais (M)", "SCREEN");
        requireTextures(textureRaw, hasCrew, "tripulantes (T)", "CREW_0", "CREW_1", "CREW_2", "CREW_3");
        requireTextures(textureRaw, hasDrone, "drones (D)", "DRONE_0", "DRONE_1", "DRONE_2", "DRONE_3");
        long crewCount = actors.stream().filter(a -> a.kind() == ActorKind.CREW).count();
        long energyCount = spawns.stream().filter(s -> s.kind() == CollectibleKind.ENERGY).count();
        if (energyCount <= crewCount) {
            throw new SceneParseException("o mapa tem " + crewCount + " tripulante(s) (T) e só " + energyCount
                    + " célula(s) de energia (P): é preciso ao menos uma célula a mais que os tripulantes (sobra para o núcleo).");
        }

        validateClosed(cells, h, w);
        validateDoors(cells, h, w);
        validateReachability(cells, h, w, startX, startY, coreX, coreY, spawns, actors);

        // ---- texturas ------------------------------------------------------------------
        Map<String, Path> textures = new LinkedHashMap<>();
        Path baseDir = file.toAbsolutePath().getParent();
        for (Map.Entry<String, String> e : textureRaw.entrySet()) {
            textures.put(e.getKey(), resolveTexture(e.getKey(), e.getValue(), baseDir));
        }

        int floor = pack(colors.get("F"));
        int ceil = pack(colors.get("C"));
        int floorLive = colors.containsKey("F_LIVE") ? pack(colors.get("F_LIVE")) : floor;
        int ceilLive = colors.containsKey("C_LIVE") ? pack(colors.get("C_LIVE")) : ceil;

        SceneConfig config = new SceneConfig(textures, floor, ceil, floorLive, ceilLive);
        GameMap map = new GameMap(cells, startX, startY);
        return new Scene(config, map, startX, startY, facing, spawns, coreX, coreY, actors);
    }

    // ============================================================ helpers de cabeçalho
    private static String stripBom(String s, int index) {
        return index == 0 && !s.isEmpty() && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private static boolean isMapLine(String raw) {
        for (int i = 0; i < raw.length(); i++) {
            if (MAP_CHARS.indexOf(raw.charAt(i)) < 0) {
                // caractere desconhecido numa linha que "parece" mapa: se começa com dígito/espaço, é erro de mapa
                char first = raw.trim().charAt(0);
                return first == '0' || first == '1' || raw.charAt(0) == ' ';
            }
        }
        return true;
    }

    private static int[] parseRgb(String value, String key, int lineNo) throws SceneParseException {
        String[] p = value.split(",", -1);
        if (p.length != 3) {
            throw new SceneParseException("cor " + key + " deve ter o formato R,G,B (recebido: \"" + value.trim() + "\").", lineNo);
        }
        int[] rgb = new int[3];
        for (int i = 0; i < 3; i++) {
            String t = p[i].trim();
            try {
                rgb[i] = Integer.parseInt(t);
            } catch (NumberFormatException ex) {
                throw new SceneParseException("valor RGB não numérico em " + key + ": \"" + t + "\".", lineNo);
            }
            if (rgb[i] < 0 || rgb[i] > 255) {
                throw new SceneParseException("valor RGB fora da faixa 0-255 em " + key + ": " + rgb[i] + ".", lineNo);
            }
        }
        return rgb;
    }

    private static int pack(int[] rgb) {
        return (rgb[0] << 16) | (rgb[1] << 8) | rgb[2];
    }

    private static void requireTextures(Map<String, String> tex, boolean used, String what, String... keys)
            throws SceneParseException {
        if (!used) return;
        for (String k : keys) {
            if (!tex.containsKey(k)) {
                throw new SceneParseException("o mapa usa " + what + ", mas a textura " + k + " não foi definida.");
            }
        }
    }

    private static void requireGroup(Map<String, String> tex, String suffix) throws SceneParseException {
        int found = 0;
        for (Orientation o : Orientation.values()) {
            if (tex.containsKey(o.key() + suffix)) found++;
        }
        if (found != 0 && found != 4) {
            throw new SceneParseException("grupo de texturas *" + suffix + " incompleto: defina as quatro orientações (NO, SO, WE, EA) ou nenhuma.");
        }
    }

    private static Path resolveTexture(String key, String value, Path baseDir) throws SceneParseException {
        String lower = value.toLowerCase(Locale.ROOT);
        boolean okExt = false;
        for (String ext : IMAGE_EXT) {
            if (lower.endsWith(ext)) { okExt = true; break; }
        }
        if (!okExt) {
            throw new SceneParseException("textura " + key + " com formato não suportado: \"" + value + "\" (use PNG, JPG, BMP ou GIF).");
        }
        // procura relativo ao diretório de execução e depois ao do mapa (e seus pais)
        List<Path> candidates = new ArrayList<>();
        Path given = Path.of(value);
        candidates.add(given.toAbsolutePath());
        Path dir = baseDir;
        for (int i = 0; i < 4 && dir != null; i++) {
            candidates.add(dir.resolve(value));
            dir = dir.getParent();
        }
        for (Path c : candidates) {
            if (Files.isRegularFile(c) && Files.isReadable(c)) {
                try {
                    if (ImageIO.read(c.toFile()) == null) {
                        throw new SceneParseException("textura " + key + " não é uma imagem válida: " + value);
                    }
                } catch (IOException e) {
                    throw new SceneParseException("falha ao ler a textura " + key + " (" + value + "): " + e.getMessage(), e);
                }
                return c.normalize();
            }
        }
        throw new SceneParseException("textura " + key + " não encontrada: \"" + value + "\".");
    }

    // ============================================================ validações do mapa
    private static CellType at(CellType[][] cells, int h, int w, int x, int y) {
        return (x < 0 || y < 0 || x >= w || y >= h) ? CellType.VOID : cells[y][x];
    }

    /** Toda célula navegável deve ser cercada por paredes — nunca por vazio ou pela borda do arquivo. */
    private static void validateClosed(CellType[][] cells, int h, int w) throws SceneParseException {
        int[][] d = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!GameMap.isWalkable(cells[y][x])) continue;
                for (int[] o : d) {
                    if (at(cells, h, w, x + o[0], y + o[1]) == CellType.VOID) {
                        throw new SceneParseException("mapa aberto: a célula (" + x + "," + y
                                + ") encosta em espaço vazio ou na borda; o mapa deve ser totalmente cercado por paredes (1).");
                    }
                }
            }
        }
    }

    /** Uma eclusa G precisa estar entre duas paredes opostas, com passagem livre nos outros dois lados. */
    private static void validateDoors(CellType[][] cells, int h, int w) throws SceneParseException {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (cells[y][x] != CellType.DOOR) continue;
                boolean wl = GameMap.isWallLike(at(cells, h, w, x - 1, y)), wr = GameMap.isWallLike(at(cells, h, w, x + 1, y));
                boolean wu = GameMap.isWallLike(at(cells, h, w, x, y - 1)), wd = GameMap.isWallLike(at(cells, h, w, x, y + 1));
                boolean fl = at(cells, h, w, x - 1, y) == CellType.EMPTY, fr = at(cells, h, w, x + 1, y) == CellType.EMPTY;
                boolean fu = at(cells, h, w, x, y - 1) == CellType.EMPTY, fd = at(cells, h, w, x, y + 1) == CellType.EMPTY;
                boolean horizontalPassage = wu && wd && fl && fr;
                boolean verticalPassage = wl && wr && fu && fd;
                if (!horizontalPassage && !verticalPassage) {
                    throw new SceneParseException("eclusa (G) em (" + x + "," + y
                            + ") mal posicionada: deve ficar entre duas paredes, com espaço livre nos outros dois lados.");
                }
            }
        }
    }

    private static boolean touchesReached(boolean[][] seen, int w, int h, int x, int y) {
        int[][] d = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] o : d) {
            int nx = x + o[0], ny = y + o[1];
            if (nx >= 0 && ny >= 0 && nx < w && ny < h && seen[ny][nx]) return true;
        }
        return false;
    }

    /** Todos os itens devem ser alcançáveis; o núcleo e as paredes interativas devem ter um lado acessível. */
    private static void validateReachability(CellType[][] cells, int h, int w, int sx, int sy, int tx, int ty,
                                             List<Spawn> spawns, List<ActorSpawn> actors) throws SceneParseException {
        boolean[][] seen = new boolean[h][w];
        Deque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sx, sy});
        seen[sy][sx] = true;
        int[][] d = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] o : d) {
                int nx = c[0] + o[0], ny = c[1] + o[1];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h || seen[ny][nx]) continue;
                CellType t = cells[ny][nx];
                if (t == CellType.EMPTY || t == CellType.DOOR) {
                    seen[ny][nx] = true;
                    q.add(new int[]{nx, ny});
                }
            }
        }
        for (Spawn s : spawns) {
            if (!seen[s.y()][s.x()]) {
                throw new SceneParseException("item em (" + s.x() + "," + s.y() + ") é inalcançável a partir da posição inicial.");
            }
        }
        for (ActorSpawn a : actors) {
            if (!seen[a.y()][a.x()]) {
                throw new SceneParseException("personagem (" + (a.kind() == ActorKind.CREW ? "T" : "D") + ") em ("
                        + a.x() + "," + a.y() + ") é inalcançável a partir da posição inicial.");
            }
        }
        if (!touchesReached(seen, w, h, tx, ty)) {
            throw new SceneParseException("o Núcleo de Energia (R) em (" + tx + "," + ty + ") é inalcançável a partir da posição inicial.");
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (GameMap.isDevice(cells[y][x]) && !touchesReached(seen, w, h, x, y)) {
                    throw new SceneParseException("a parede interativa (" + cells[y][x] + ") em (" + x + "," + y
                            + ") não tem acesso a partir da posição inicial.");
                }
            }
        }
    }
}
