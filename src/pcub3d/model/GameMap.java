package pcub3d.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * Grade do mapa. Permite consultas sobre paredes, portas e espaços livres e
 * calcula os setores da estação (regiões separadas pelas eclusas).
 */
public final class GameMap {
    private final int width;
    private final int height;
    private final CellType[][] cells;      // [y][x]
    private final int[][] sector;          // [y][x], -1 = sem setor
    private int sectorCount;
    private int[] sectorDepth;             // nº de eclusas até o setor inicial

    public GameMap(CellType[][] cells, int startX, int startY) {
        this.height = cells.length;
        this.width = cells[0].length;
        this.cells = new CellType[height][width];
        for (int y = 0; y < height; y++) {
            this.cells[y] = Arrays.copyOf(cells[y], width);
        }
        this.sector = new int[height][width];
        computeSectors(startX, startY);
    }

    public int width() { return width; }
    public int height() { return height; }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    public CellType cell(int x, int y) {
        return inBounds(x, y) ? cells[y][x] : CellType.VOID;
    }

    /** Paredes de qualquer tipo (comuns, vazio e paredes interativas). */
    public boolean isWall(int x, int y) {
        return isWallLike(cell(x, y)) || cell(x, y) == CellType.VOID;
    }

    /** Terreno que sempre bloqueia (paredes, vazio e base do núcleo). */
    public boolean isSolidTerrain(int x, int y) {
        CellType t = cell(x, y);
        return isWallLike(t) || t == CellType.VOID || t == CellType.CORE;
    }

    /** Parede comum ou parede interativa (painel, brecha, terminal). */
    public static boolean isWallLike(CellType t) {
        return t == CellType.WALL || t == CellType.PANEL || t == CellType.BREACH || t == CellType.MONITOR;
    }

    /** Parede interativa (painel, brecha ou terminal). */
    public static boolean isDevice(CellType t) {
        return t == CellType.PANEL || t == CellType.BREACH || t == CellType.MONITOR;
    }

    // ---------------------------------------------------------------- setores
    private static boolean walkable(CellType t) {
        return t == CellType.EMPTY || t == CellType.DOOR || t == CellType.CORE;
    }

    private void computeSectors(int startX, int startY) {
        for (int[] row : sector) Arrays.fill(row, -1);
        int next = 0;
        // a região do jogador é sempre o setor 0
        if (cells[startY][startX] == CellType.EMPTY) {
            fill(startX, startY, next++);
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (cells[y][x] == CellType.EMPTY && sector[y][x] < 0) {
                    fill(x, y, next++);
                }
            }
        }
        sectorCount = next;
        // setor das portas = setor de um vizinho livre
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (cells[y][x] == CellType.DOOR || cells[y][x] == CellType.CORE || isDevice(cells[y][x])) {
                    sector[y][x] = firstNeighborSector(x, y);
                }
            }
        }
        // profundidade (nº de portas) por setor — BFS no grafo de setores
        sectorDepth = new int[Math.max(1, sectorCount)];
        Arrays.fill(sectorDepth, -1);
        if (sectorCount > 0) {
            sectorDepth[0] = 0;
            Deque<Integer> q = new ArrayDeque<>();
            q.add(0);
            while (!q.isEmpty()) {
                int s = q.poll();
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        if (cells[y][x] != CellType.DOOR) continue;
                        int a = neighborSector(x - 1, y), b = neighborSector(x + 1, y);
                        int c = neighborSector(x, y - 1), d = neighborSector(x, y + 1);
                        int[] ends = a >= 0 && b >= 0 ? new int[]{a, b} : new int[]{c, d};
                        if (ends[0] < 0 || ends[1] < 0) continue;
                        int other = ends[0] == s ? ends[1] : (ends[1] == s ? ends[0] : -1);
                        if (other >= 0 && sectorDepth[other] < 0) {
                            sectorDepth[other] = sectorDepth[s] + 1;
                            q.add(other);
                        }
                    }
                }
            }
            for (int i = 0; i < sectorDepth.length; i++) {
                if (sectorDepth[i] < 0) sectorDepth[i] = 0;
            }
        }
    }

    private int neighborSector(int x, int y) {
        return inBounds(x, y) && cells[y][x] == CellType.EMPTY ? sector[y][x] : -1;
    }

    private int firstNeighborSector(int x, int y) {
        int[][] d = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] o : d) {
            int s = neighborSector(x + o[0], y + o[1]);
            if (s >= 0) return s;
        }
        return 0;
    }

    private void fill(int sx, int sy, int id) {
        Deque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sx, sy});
        sector[sy][sx] = id;
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int[][] d = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
            for (int[] o : d) {
                int nx = c[0] + o[0], ny = c[1] + o[1];
                if (inBounds(nx, ny) && cells[ny][nx] == CellType.EMPTY && sector[ny][nx] < 0) {
                    sector[ny][nx] = id;
                    q.add(new int[]{nx, ny});
                }
            }
        }
    }

    public int sectorCount() { return sectorCount; }

    /** Setor da célula (0 se fora de qualquer região). */
    public int sectorAt(int x, int y) {
        if (!inBounds(x, y) || sector[y][x] < 0) return 0;
        return sector[y][x];
    }

    public int sectorDepth(int sectorId) {
        return sectorId >= 0 && sectorId < sectorDepth.length ? sectorDepth[sectorId] : 0;
    }

    public String sectorName(int sectorId) {
        return "SETOR " + (char) ('A' + Math.min(25, Math.max(0, sectorId)));
    }

    /** Severidade base do setor sem energia (0 a 1): cresce com o número de eclusas atravessadas. */
    public double baseStress(int sectorId) {
        return switch (Math.min(2, sectorDepth(sectorId))) {
            case 0 -> 0.35;
            case 1 -> 0.65;
            default -> 1.0;
        };
    }

    // ---------------------------------------------------------------- rota
    /**
     * Caminho mais curto (busca em largura, 4 direções) pelas passagens livres e eclusas, do ponto (fx, fy) até
     * (tx, ty). Se o destino for uma parede interativa (painel, brecha), o caminho termina na célula livre ao lado.
     * Devolve os centros das células do caminho, da origem ao fim (a origem entra como primeiro ponto),
     * ou uma lista vazia se não houver caminho.
     */
    public List<double[]> route(double fx, double fy, double tx, double ty) {
        int sx = (int) Math.floor(fx), sy = (int) Math.floor(fy);
        int gx = (int) Math.floor(tx), gy = (int) Math.floor(ty);
        if (!inBounds(sx, sy) || !inBounds(gx, gy) || !walkable(cells[sy][sx])) return Collections.emptyList();
        int[][] prev = new int[height][width];
        for (int[] row : prev) Arrays.fill(row, -2);
        prev[sy][sx] = -1;
        Deque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sx, sy});
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int endX = -1, endY = -1;
        boolean goalWalkable = walkable(cells[gy][gx]);
        while (!q.isEmpty()) {
            int[] c = q.poll();
            boolean atGoal = goalWalkable ? (c[0] == gx && c[1] == gy)
                                          : (Math.abs(c[0] - gx) + Math.abs(c[1] - gy) == 1);
            if (atGoal) { endX = c[0]; endY = c[1]; break; }
            for (int i = 0; i < 4; i++) {
                int nx = c[0] + d[i][0], ny = c[1] + d[i][1];
                if (!inBounds(nx, ny) || prev[ny][nx] != -2 || !walkable(cells[ny][nx])) continue;
                prev[ny][nx] = i;
                q.add(new int[]{nx, ny});
            }
        }
        if (endX < 0) return Collections.emptyList();
        List<double[]> out = new ArrayList<>();
        int cx = endX, cy = endY;
        while (true) {
            out.add(new double[]{cx + 0.5, cy + 0.5});
            int dir = prev[cy][cx];
            if (dir < 0) break;
            cx -= d[dir][0];
            cy -= d[dir][1];
        }
        Collections.reverse(out);
        return out;
    }

    public static boolean isWalkable(CellType t) {
        return walkable(t);
    }
}
