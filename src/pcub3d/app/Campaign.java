package pcub3d.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import pcub3d.model.LevelInfo;
import pcub3d.model.Scene;
import pcub3d.parser.SceneParseException;
import pcub3d.parser.SceneParser;

/** Sequência de fases (cada uma é um arquivo .cub). Carrega e valida os mapas pelo {@link SceneParser}. */
public final class Campaign {
    private final List<LevelInfo> levels;
    private final Path root;

    public Campaign(List<LevelInfo> levels, Path root) {
        this.levels = List.copyOf(levels);
        this.root = root;
    }

    /** As 3 fases da Estação JEFLI, em ordem crescente de tamanho e dificuldade. */
    public static Campaign standard(Path root) {
        return new Campaign(List.of(
            new LevelInfo("maps/valid/acoplamento.cub", "Módulo de Acoplamento",
                "Aprenda o básico: religue o painel, reanime a tripulante com uma célula e alimente o núcleo com as outras duas.", 90, 0),
            new LevelInfo("maps/valid/anel.cub", "Anel Habitacional",
                "Três setores, uma brecha e um drone avariado. Reanime 2 tripulantes, sele o vazamento e acalme o drone religando o painel.", 210, 2),
            new LevelInfo("maps/valid/nucleo.cub", "Núcleo Central",
                "O hub da estação: cinco setores, 3 tripulantes, 2 drones e brechas. Planeje a rota com o mapa.", 420, -2)
        ), root);
    }

    /** Campanha de um único mapa (quando o jogador passa um .cub na linha de comando). */
    public static Campaign single(Path map) {
        String name = map.getFileName().toString().replaceFirst("\\.cub$", "");
        return new Campaign(List.of(new LevelInfo(map.toString(), name,
                "Religue os painéis, recolha as células de energia e leve-as ao Núcleo.", 0, 0)), map.toAbsolutePath().getParent());
    }

    public int size() { return levels.size(); }
    public LevelInfo level(int i) { return levels.get(i); }
    public List<LevelInfo> levels() { return levels; }

    public Scene load(int i) throws SceneParseException {
        Path f = Path.of(levels.get(i).file());
        if (!f.isAbsolute() && !Files.isRegularFile(f) && root != null) f = root.resolve(f);
        return SceneParser.parse(f);
    }

    /** Procura a raiz do projeto (pasta que contém maps/valid) a partir do diretório atual e de seus pais. */
    public static Path locateRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 4 && dir != null; i++) {
            if (Files.isDirectory(dir.resolve("maps/valid"))) return dir;
            dir = dir.getParent();
        }
        return Path.of("").toAbsolutePath();
    }
}
