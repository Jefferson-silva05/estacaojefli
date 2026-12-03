package pcub3d.model;

import java.util.List;

/** Resultado do parsing: tudo o que o jogo precisa para criar uma partida (coreX/coreY = Núcleo de Energia). */
public record Scene(SceneConfig config, GameMap map, int startX, int startY, char facing,
                    List<Spawn> spawns, int coreX, int coreY, List<ActorSpawn> actors) {
    public Scene {
        spawns = List.copyOf(spawns);
        actors = List.copyOf(actors);
    }
}
