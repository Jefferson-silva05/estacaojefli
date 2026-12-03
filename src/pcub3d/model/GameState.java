package pcub3d.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Estado dinâmico da partida na Estação JEFLI: jogador, eclusas, itens, paredes interativas,
 * energia por setor, oxigênio, Núcleo de Energia e fase do jogo. Não depende de AWT/Swing (camada Model).
 *
 * <p>Regras principais:
 * <ul>
 *   <li>Cada setor fica sem energia até que seu painel ({@link PowerPanel}) seja acionado; o setor inicial
 *       começa com energia de reserva (sem perda de ar).</li>
 *   <li>Em setor sem energia o oxigênio cai (mais rápido em setores mais distantes); em setor energizado ele recarrega.
 *       Brechas no casco ({@link HullBreach}) abertas vazam ar por perto.</li>
 *   <li>Tripulantes ({@link CrewMember}) pedem UMA célula cada; os drones ({@link PatrolDrone}) dão choque em setor sem energia.</li>
 *   <li>Vence quem reanimar todos os tripulantes, carregar o núcleo e religar todos os painéis.</li>
 * </ul>
 */
public final class GameState {
    public enum Phase { INTRO, PLAYING, VICTORY }

    /** Mensagem temporária mostrada no HUD. */
    public static final class Message {
        private final String text;
        private final String speaker;
        private double ttl;

        Message(String text, double ttl, String speaker) {
            this.text = text;
            this.ttl = ttl;
            this.speaker = speaker;
        }

        public String text() { return text; }
        public double ttl() { return ttl; }
        /** Quem fala (JEFLI ou um tripulante), ou null para mensagens simples do sistema. */
        public String speaker() { return speaker; }
    }

    public static final double MAX_OXYGEN = 100.0;

    private static final double WALK_SPEED = 3.0;
    private static final double RUN_FACTOR = 1.7;
    private static final double TURN_SPEED = 2.3;
    private static final double PICKUP_RADIUS = 0.55;
    private static final double CORE_REACH = 2.3;
    private static final double DOOR_REACH = 1.7;
    private static final double DEVICE_REACH = 1.6;
    private static final double RECOVERY_RATE = 0.22;      // fração/s da animação de religação

    private static final double OXYGEN_RECHARGE = 6.0;     // %/s em setor energizado
    private static final double BASE_DRAIN = 0.8;          // %/s em setor sem energia
    private static final double DRAIN_PER_DEPTH = 0.55;    // %/s extra por eclusa de distância
    private static final double LEAK_MAX = 11.0;           // %/s junto a uma brecha aberta
    private static final double LEAK_RADIUS = 6.0;
    private static final double CANISTER_BONUS = 35.0;
    private static final double LOW_OXYGEN = 30.0;
    private static final double RESPAWN_OXYGEN = 60.0;
    private static final double RESPAWN_PENALTY = 10.0;    // segundos somados ao tempo
    private static final double GLOW_RATE = 0.65;          // fração/s do acendimento das luzes de um setor
    private static final double RESERVE_GLOW = 0.55;       // brilho do setor inicial (energia de reserva)
    private static final double GUIDE_DELIVER_AT = 3;      // com quantas células o guia manda ir ao núcleo

    private final Scene scene;
    private final GameMap map;
    private final Camera camera;
    private final Airlock[][] doorGrid;
    private final List<Airlock> doors = new ArrayList<>();
    private final WallDevice[][] deviceGrid;
    private final List<WallDevice> devices = new ArrayList<>();
    private final List<Collectible> collectibles = new ArrayList<>();
    private final StationCore core;
    private final boolean[][] explored;
    private final List<Message> messages = new ArrayList<>();
    private final boolean[] online;        // setor com painel acionado
    private final double[] glow;           // 0..1 animado: luzes do setor
    private final int energyTotal;
    private final List<Actor> actors = new ArrayList<>();
    private final int crewTotal;

    private Phase phase = Phase.INTRO;
    private int carriedEnergy;
    private double oxygen = MAX_OXYGEN;
    private double oxygenRate;             // %/s atual (positivo = recarregando)
    private boolean lowWarned;
    private int blackouts;
    private int doorsOpened;
    private int crewRescued;
    private int zaps;
    private double pickupFlash;
    private double hitFlash;
    private boolean firstEnergySaid;
    private boolean firstOxygenSaid;
    private double elapsed;
    private double recoveryShown;          // 0..1, animado
    private double victoryTimer;
    private double bumpTimer;
    private double clock;                  // relógio visual (animações)
    private int exploredVersion;           // incrementa quando o minimapa descobre células novas

    public GameState(Scene scene) {
        this.scene = scene;
        this.map = scene.map();
        this.camera = new Camera(scene.startX() + 0.5, scene.startY() + 0.5, scene.facing());
        this.doorGrid = new Airlock[map.height()][map.width()];
        this.deviceGrid = new WallDevice[map.height()][map.width()];
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                CellType t = map.cell(x, y);
                if (t == CellType.DOOR) {
                    Airlock d = new Airlock(x, y);
                    doorGrid[y][x] = d;
                    doors.add(d);
                } else if (GameMap.isDevice(t)) {
                    WallDevice dev = WallDevice.create(t, x, y);
                    deviceGrid[y][x] = dev;
                    devices.add(dev);
                }
            }
        }
        int energy = 0;
        for (Spawn s : scene.spawns()) {
            collectibles.add(Collectible.create(s));
            if (s.kind() == CollectibleKind.ENERGY) energy++;
        }
        this.energyTotal = energy;
        int crew = 0;
        for (ActorSpawn a : scene.actors()) {
            actors.add(Actor.create(a, map, crew));
            if (a.kind() == ActorKind.CREW) crew++;
        }
        this.crewTotal = crew;
        // as células se dividem: uma para cada tripulante e o restante para o núcleo
        this.core = new StationCore(scene.coreX(), scene.coreY(), energy - crew);
        this.explored = new boolean[map.height()][map.width()];
        int sectors = Math.max(1, map.sectorCount());
        this.online = new boolean[sectors];
        this.glow = new double[sectors];
        this.glow[0] = RESERVE_GLOW;
        markExplored();
    }

    // ------------------------------------------------------------------ acesso
    public Scene scene() { return scene; }
    public GameMap map() { return map; }
    public Camera camera() { return camera; }
    public StationCore core() { return core; }
    public Phase phase() { return phase; }
    public List<Collectible> collectibles() { return Collections.unmodifiableList(collectibles); }
    public List<WallDevice> devices() { return Collections.unmodifiableList(devices); }
    public List<Message> messages() { return Collections.unmodifiableList(messages); }
    /** Células de energia que o jogador está carregando. */
    public int carried() { return carriedEnergy; }
    public int carriedEnergy() { return carriedEnergy; }
    public double elapsed() { return elapsed; }
    public double clock() { return clock; }
    /** Religação da estação (0 a 1, animada): metade núcleo, metade painéis. */
    public double recovery() { return recoveryShown; }
    public boolean isExplored(int x, int y) { return map.inBounds(x, y) && explored[y][x]; }
    public int exploredVersion() { return exploredVersion; }
    /** Células de energia ainda no mapa (não coletadas). */
    public int remainingCells() {
        int n = 0;
        for (Collectible c : collectibles) if (c.kind() == CollectibleKind.ENERGY && !c.isCollected()) n++;
        return n;
    }
    public int energyTotal() { return energyTotal; }

    // --- personagens ---
    public List<Actor> actors() { return Collections.unmodifiableList(actors); }
    public int crewTotal() { return crewTotal; }
    public int crewRescued() { return crewRescued; }
    /** Choques de drone recebidos até agora (usado para disparar o efeito sonoro). */
    public int zaps() { return zaps; }
    /** Brilho de coleta (0 a 1), decai em 0,35 s. */
    public double pickupFlash() { return Math.min(1, pickupFlash / 0.35); }
    /** Clarão vermelho do choque de um drone (0 a 1), decai em 0,5 s. */
    public double hitFlash() { return Math.min(1, hitFlash / 0.5); }
    /** Fala mais recente ainda visível (JEFLI ou tripulante), ou null. */
    public Message dialogue() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).speaker() != null) return messages.get(i);
        }
        return null;
    }

    // --- oxigênio ---
    public double oxygen() { return oxygen; }
    public double oxygenFraction() { return oxygen / MAX_OXYGEN; }
    /** Variação atual do oxigênio em %/s (negativa = perdendo ar). */
    public double oxygenRate() { return oxygenRate; }
    public boolean isOxygenLow() { return oxygen < LOW_OXYGEN; }
    public int blackouts() { return blackouts; }
    /** Eclusas abertas pelo jogador até agora (usado para disparar o efeito sonoro). */
    public int doorsOpened() { return doorsOpened; }
    /** Itens de um tipo já coletados. */
    public int collectedOfKind(CollectibleKind kind) {
        int n = 0;
        for (Collectible c : collectibles) if (c.kind() == kind && c.isCollected()) n++;
        return n;
    }

    // --- energia por setor ---
    /** Setor com suprimento de ar: o inicial (reserva) ou aquele cujo painel foi acionado. */
    public boolean isPowered(int sector) { return sector == 0 || (sector > 0 && sector < online.length && online[sector]); }
    /** Setor com painel acionado (energia plena). */
    public boolean isOnline(int sector) { return sector >= 0 && sector < online.length && online[sector]; }
    /** Brilho animado das luzes do setor (0 apagado, ~0,55 reserva, 1 energia plena). */
    public double glowAt(int sector) { return sector >= 0 && sector < glow.length ? glow[sector] : 0; }

    /** Estágio de textura das paredes do setor: 0 sem energia, 1 reserva/religando, 2 energia plena. */
    public int sectorStage(int sector) {
        double g = glowAt(sector);
        return g < 0.34 ? 0 : (g < 0.75 ? 1 : 2);
    }

    public String sectorStatus(int sector) {
        if (isOnline(sector)) return "ONLINE";
        return sector == 0 ? "RESERVA" : "SEM ENERGIA";
    }

    public int totalPanels() {
        int n = 0;
        for (WallDevice d : devices) if (d instanceof PowerPanel) n++;
        return n;
    }

    public int activePanels() {
        int n = 0;
        for (WallDevice d : devices) if (d instanceof PowerPanel p && p.isActive()) n++;
        return n;
    }

    public int openBreaches() {
        int n = 0;
        for (WallDevice d : devices) if (d instanceof HullBreach b && !b.isSealed()) n++;
        return n;
    }

    /**
     * Humor da trilha sonora (0 = estação morta, 1 = estação viva): mistura a religação (75%)
     * com a fração de células de energia já recolhidas (25%).
     */
    public double mood() {
        double collected = energyTotal == 0 ? 0 : (double) (energyTotal - remainingCells()) / energyTotal;
        return Math.min(1.0, 0.75 * recoveryShown + 0.25 * collected);
    }

    /** Item não coletado mais próximo do jogador (qualquer tipo), ou null. */
    public Collectible nearestCollectible() {
        return nearest(null);
    }

    private Collectible nearest(CollectibleKind kind) {
        Collectible best = null;
        double bd = Double.MAX_VALUE;
        for (Collectible c : collectibles) {
            if (c.isCollected() || (kind != null && c.kind() != kind)) continue;
            double d = Math.hypot(c.x() - camera.x(), c.y() - camera.y());
            if (d < bd) { bd = d; best = c; }
        }
        return best;
    }

    public Airlock doorAt(int x, int y) {
        return map.inBounds(x, y) ? doorGrid[y][x] : null;
    }

    public WallDevice deviceAt(int x, int y) {
        return map.inBounds(x, y) ? deviceGrid[y][x] : null;
    }

    /** Verdadeiro (e consome o sinal) quando o jogador bateu na parede neste quadro. */
    public boolean consumeBump() {
        if (bumpTimer > 0) {
            bumpTimer = 0;
            return true;
        }
        return false;
    }

    /** Itens coletados (de qualquer tipo). */
    public int collectedCount() {
        int n = 0;
        for (Collectible c : collectibles) if (c.isCollected()) n++;
        return n;
    }

    public int currentSector() {
        return map.sectorAt((int) camera.x(), (int) camera.y());
    }

    /**
     * Severidade de "apagão" (0 a 1) em um setor: alta em setor escuro e distante, baixa quando as luzes estão acesas.
     * Controla névoa, vinheta e tom do ambiente.
     */
    public double stressAt(int sector) {
        return map.baseStress(sector) * (1.0 - glowAt(sector));
    }

    // ------------------------------------------------------------------ regras
    public boolean isBlocked(int x, int y) {
        if (map.isSolidTerrain(x, y)) return true;
        Airlock d = doorAt(x, y);
        return d != null && d.isBlocking();
    }

    /** Sai da introdução e começa a partida. */
    public void startPlaying() {
        if (phase == Phase.INTRO) {
            phase = Phase.PLAYING;
            say("JEFLI", "Aqui é a JEFLI, a IA da estação, em energia de reserva. Religue o painel deste módulo e procure sobreviventes.");
        }
    }

    public void update(double dt, PlayerCommand cmd) {
        clock += dt;
        for (Airlock d : doors) d.update(dt);
        updateGlow(dt);
        if (pickupFlash > 0) pickupFlash = Math.max(0, pickupFlash - dt);
        if (hitFlash > 0) hitFlash = Math.max(0, hitFlash - dt);

        double target = recoveryTarget();
        if (recoveryShown < target) {
            recoveryShown = Math.min(target, recoveryShown + RECOVERY_RATE * dt);
        }

        for (int i = messages.size() - 1; i >= 0; i--) {
            Message m = messages.get(i);
            m.ttl -= dt;
            if (m.ttl <= 0) messages.remove(i);
        }
        if (bumpTimer > 0) bumpTimer = Math.max(0, bumpTimer - dt);

        if (phase != Phase.PLAYING) return;

        elapsed += dt;
        move(dt, cmd);
        collectNearby();
        for (Actor a : actors) a.update(this, dt);
        markExplored();
        updateOxygen(dt);

        if (core.isRestored() && allPanelsActive() && crewRescued >= crewTotal && recoveryShown >= 0.999) {
            victoryTimer += dt;
            if (victoryTimer > 2.0) phase = Phase.VICTORY;
        }
    }

    private boolean allPanelsActive() {
        return activePanels() >= totalPanels();
    }

    private double recoveryTarget() {
        int panels = totalPanels();
        double panelFraction = panels == 0 ? core.fraction() : (double) activePanels() / panels;
        if (crewTotal == 0) return 0.5 * core.fraction() + 0.5 * panelFraction;
        return (core.fraction() + panelFraction + (double) crewRescued / crewTotal) / 3.0;
    }

    private void updateGlow(double dt) {
        for (int s = 0; s < glow.length; s++) {
            double target = online[s] ? 1.0 : (s == 0 ? RESERVE_GLOW : 0.0);
            if (glow[s] < target) glow[s] = Math.min(target, glow[s] + GLOW_RATE * dt);
            else if (glow[s] > target) glow[s] = Math.max(target, glow[s] - GLOW_RATE * dt);
        }
    }

    private void move(double dt, PlayerCommand cmd) {
        if (cmd.turn() != 0) camera.rotate(cmd.turn() * TURN_SPEED * dt);
        double speed = WALK_SPEED * (cmd.run() ? RUN_FACTOR : 1.0) * dt;
        double dx = (camera.dirX() * cmd.forward() + camera.planeX() / Camera.PLANE_LENGTH * cmd.strafe()) * speed;
        double dy = (camera.dirY() * cmd.forward() + camera.planeY() / Camera.PLANE_LENGTH * cmd.strafe()) * speed;
        if (dx != 0 || dy != 0) {
            boolean ok = camera.move(dx, dy, this::isBlocked);
            if (!ok) bumpTimer = 0.2;
        }
    }

    private void collectNearby() {
        for (Collectible c : collectibles) {
            if (c.isCollected()) continue;
            double dx = c.x() - camera.x(), dy = c.y() - camera.y();
            if (dx * dx + dy * dy <= PICKUP_RADIUS * PICKUP_RADIUS) {
                c.collect();
                pickupFlash = 0.35;
                if (c.kind() == CollectibleKind.ENERGY) {
                    carriedEnergy++;
                    if (!firstEnergySaid && crewTotal > 0) {
                        firstEnergySaid = true;
                        say("JEFLI", "Célula de energia! Cada tripulante precisa de uma; as demais abastecem o núcleo.");
                    } else {
                        postMessage("Célula de energia coletada. Levando " + carriedEnergy + ".");
                    }
                } else {
                    oxygen = Math.min(MAX_OXYGEN, oxygen + CANISTER_BONUS);
                    if (!firstOxygenSaid) {
                        firstOxygenSaid = true;
                        say("JEFLI", "Cilindro de oxigênio: +" + (int) CANISTER_BONUS + "% de O₂. Ele recarrega o ar na hora.");
                    } else {
                        postMessage("Cilindro de oxigênio: +" + (int) CANISTER_BONUS + "% de O₂.");
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ oxigênio
    private void updateOxygen(double dt) {
        int s = currentSector();
        double rate = isPowered(s)
                ? OXYGEN_RECHARGE
                : -(BASE_DRAIN + DRAIN_PER_DEPTH * map.sectorDepth(s));
        rate -= leakAt(s);
        oxygenRate = rate;
        oxygen = Math.max(0, Math.min(MAX_OXYGEN, oxygen + rate * dt));

        if (oxygen < LOW_OXYGEN && !lowWarned) {
            lowWarned = true;
            say("JEFLI", "Alerta: oxigênio baixo! Religue a energia do setor ou pegue um cilindro.");
        } else if (oxygen > LOW_OXYGEN + 15) {
            lowWarned = false;
        }
        if (oxygen <= 0) respawn();
    }

    /** Vazamento (%/s) causado pela brecha aberta mais próxima, no mesmo setor do jogador. */
    private double leakAt(int sector) {
        double leak = 0;
        for (WallDevice d : devices) {
            if (!(d instanceof HullBreach b) || b.isSealed() || map.sectorAt(b.x(), b.y()) != sector) continue;
            double dist = Math.hypot(b.x() + 0.5 - camera.x(), b.y() + 0.5 - camera.y());
            if (dist < LEAK_RADIUS) leak = Math.max(leak, LEAK_MAX * (1.0 - dist / LEAK_RADIUS));
        }
        return leak;
    }

    /** O ar acabou: o suporte de vida reinicia o jogador no módulo inicial, com uma pequena penalidade de tempo. */
    private void respawn() {
        camera.place(scene.startX() + 0.5, scene.startY() + 0.5, scene.facing());
        oxygen = RESPAWN_OXYGEN;
        lowWarned = false;
        blackouts++;
        elapsed += RESPAWN_PENALTY;
        say("JEFLI", "Oxigênio esgotado. Reiniciei você no módulo inicial (+" + (int) RESPAWN_PENALTY + " s).");
    }

    private void markExplored() {
        int cx = (int) camera.x(), cy = (int) camera.y();
        for (int y = cy - 3; y <= cy + 3; y++) {
            for (int x = cx - 3; x <= cx + 3; x++) {
                if (map.inBounds(x, y) && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= 10 && !explored[y][x]) {
                    explored[y][x] = true;
                    exploredVersion++;
                }
            }
        }
    }

    // ------------------------------------------------------------ interações
    /** Eclusa que o jogador está encarando (ou null). */
    private Airlock facingDoor() {
        for (double d = 0.3; d <= DOOR_REACH; d += 0.05) {
            int x = (int) Math.floor(camera.x() + camera.dirX() * d);
            int y = (int) Math.floor(camera.y() + camera.dirY() * d);
            if (map.cell(x, y) == CellType.DOOR) return doorAt(x, y);
            if (map.isWall(x, y)) return null;
        }
        return null;
    }

    /** Parede interativa que o jogador está encarando de perto (ou null). */
    private WallDevice facingDevice() {
        for (double d = 0.3; d <= DEVICE_REACH; d += 0.05) {
            int x = (int) Math.floor(camera.x() + camera.dirX() * d);
            int y = (int) Math.floor(camera.y() + camera.dirY() * d);
            WallDevice dev = deviceAt(x, y);
            if (dev != null) return dev;
            if (map.isWall(x, y)) return null;
        }
        return null;
    }

    /** Tripulante à frente do jogador, a até ~1,9 célula (ou null). */
    private CrewMember facingCrew() {
        CrewMember best = null;
        double bd = 1.9;
        for (Actor a : actors) {
            if (!(a instanceof CrewMember c)) continue;
            double dx = c.x() - camera.x(), dy = c.y() - camera.y();
            double d = Math.hypot(dx, dy);
            if (d > bd) continue;
            double dot = d < 1e-6 ? 1 : (dx * camera.dirX() + dy * camera.dirY()) / d;
            if (dot > 0.55) { bd = d; best = c; }
        }
        return best;
    }

    /** Quantas células o núcleo ainda aceita. */
    private int coreNeeds() {
        return Math.max(0, core.required() - core.delivered());
    }

    private boolean nearCore() {
        double dx = core.x() - camera.x(), dy = core.y() - camera.y();
        return dx * dx + dy * dy <= CORE_REACH * CORE_REACH;
    }

    /** Texto de dica de interação para o HUD (ou null). */
    public String interactionHint() {
        if (phase != Phase.PLAYING) return null;
        Airlock door = facingDoor();
        if (door != null && door.isClosed()) return "[E] Abrir a eclusa";
        WallDevice dev = facingDevice();
        if (dev != null) {
            String h = dev.hint(this);
            if (h != null) return h;
        }
        CrewMember crew = facingCrew();
        if (crew != null) return crew.hint(this);
        if (nearCore() && !core.isRestored()) {
            return carriedEnergy > 0 ? "[E] Transferir " + Math.min(carriedEnergy, coreNeeds()) + " célula(s) para o núcleo"
                                     : "O núcleo precisa de células de energia";
        }
        return null;
    }

    /** Ação do jogador (tecla E). */
    public void interact() {
        if (phase != Phase.PLAYING) return;
        Airlock door = facingDoor();
        if (door != null && door.isClosed()) {
            door.open();
            doorsOpened++;
            postMessage("Eclusa pressurizando... aguarde a abertura.");
            return;
        }
        WallDevice dev = facingDevice();
        if (dev != null && dev.hint(this) != null) {
            dev.activate(this);
            return;
        }
        CrewMember crew = facingCrew();
        if (crew != null) {
            crew.interact(this);
            return;
        }
        if (nearCore() && !core.isRestored()) {
            if (carriedEnergy == 0) {
                postMessage("Colete células de energia pelos setores e volte aqui.");
                return;
            }
            int n = Math.min(carriedEnergy, coreNeeds());     // o excedente fica com você (é dos tripulantes)
            core.deliver(n);
            carriedEnergy -= n;
            int pct = (int) Math.round(core.fraction() * 100);
            if (core.isRestored()) {
                say("JEFLI", pendingGoals() == 0
                        ? "Núcleo em plena carga! A Estação JEFLI voltou a funcionar."
                        : "Núcleo carregado! Ainda falta: " + pendingText() + ".");
            } else {
                postMessage("Transferência concluída: " + n + " célula(s). Núcleo em " + pct + "%.");
            }
        }
    }

    /** Chamado por {@link PowerPanel} ao ser acionado. */
    void onPanelActivated(PowerPanel p) {
        int sector = map.sectorAt(p.x(), p.y());
        if (sector >= 0 && sector < online.length) online[sector] = true;
        boolean calmed = false;
        for (Actor a : actors) if (a instanceof PatrolDrone d && d.homeSector() == sector) calmed = true;
        say("JEFLI", map.sectorName(sector) + " online. Suporte de vida restabelecido."
                + (calmed ? " Os drones deste setor foram reiniciados e não são mais hostis." : ""));
        if (!allPanelsActive()) postMessage("Setores online: " + activePanels() + "/" + totalPanels() + ".");
        else if (pendingGoals() > 0) postMessage("Todos os setores online! Ainda falta: " + pendingText() + ".");
    }

    /** Chamado por {@link CrewMember} ao receber a célula: gasta 1 célula, recarrega o ar e agradece. */
    void onCrewRescued(CrewMember c) {
        carriedEnergy = Math.max(0, carriedEnergy - 1);
        crewRescued++;
        oxygen = MAX_OXYGEN;
        pickupFlash = 0.35;
        say(c.name(), c.thanks());
        postMessage("Tripulantes reanimados: " + crewRescued + "/" + crewTotal + ". Oxigênio recarregado.");
        if (crewRescued >= crewTotal) say("JEFLI", "Todos os tripulantes estão a salvo. Obrigada, engenheiro.");
    }

    /** Chamado por {@link PatrolDrone} ao dar choque no jogador. */
    void onDroneZap(PatrolDrone d) {
        oxygen = Math.max(0, oxygen - 12);
        hitFlash = 0.5;
        zaps++;
        double dx = camera.x() - d.x(), dy = camera.y() - d.y();
        double len = Math.hypot(dx, dy);
        if (len > 1e-6) camera.move(dx / len * 0.7, dy / len * 0.7, this::isBlocked);
        say("JEFLI", "Drone avariado! Religue a energia do setor para acalmá-lo.");
    }

    /** O que ainda falta para vencer (0 = tudo pronto). */
    private int pendingGoals() {
        return (core.isRestored() ? 0 : 1) + (allPanelsActive() ? 0 : 1) + (crewRescued >= crewTotal ? 0 : 1);
    }

    private String pendingText() {
        List<String> parts = new ArrayList<>();
        if (!core.isRestored()) parts.add("carregar o núcleo");
        if (!allPanelsActive()) parts.add("religar os painéis");
        if (crewRescued < crewTotal) parts.add("reanimar tripulantes");
        return String.join(", ", parts);
    }

    // ------------------------------------------------------------------ guia
    /**
     * Próximo objetivo sugerido (para o minimapa): ar baixo → cilindro; setor sem energia → seu painel;
     * células a recolher ou entregar; painéis restantes. Null se não houver nada a indicar.
     */
    public GuideTarget guide() {
        if (phase != Phase.PLAYING) return null;
        if (oxygen < LOW_OXYGEN + 10) {
            Collectible c = nearest(CollectibleKind.OXYGEN);
            if (c != null) return new GuideTarget(c.x(), c.y(), "pegue um cilindro de oxigênio", GuideKind.OXYGEN, -1);
        }
        int sector = currentSector();
        PowerPanel here = nearestPanel(sector, true);
        if (here != null) {
            return new GuideTarget(here.x() + 0.5, here.y() + 0.5, "religue a energia do " + map.sectorName(sector), GuideKind.PANEL, -1);
        }
        Collectible cell = nearest(CollectibleKind.ENERGY);
        if (carriedEnergy > 0) {
            CrewMember need = nearestUnrescuedCrew();
            if (need != null) return new GuideTarget(need.x(), need.y(), "leve uma célula a " + need.name(), GuideKind.CREW, need.suitRgb());
            if (!core.isRestored()) return new GuideTarget(core.x(), core.y(), "leve as células ao núcleo", GuideKind.CORE, -1);
        }
        if (cell != null) return new GuideTarget(cell.x(), cell.y(), "colete uma célula de energia", GuideKind.CELL, -1);
        PowerPanel any = nearestPanel(-1, false);
        if (any != null) {
            return new GuideTarget(any.x() + 0.5, any.y() + 0.5,
                    "religue a energia do " + map.sectorName(map.sectorAt(any.x(), any.y())), GuideKind.PANEL, -1);
        }
        return null;
    }

    private CrewMember nearestUnrescuedCrew() {
        CrewMember best = null;
        double bd = Double.MAX_VALUE;
        for (Actor a : actors) {
            if (!(a instanceof CrewMember c) || c.isRescued()) continue;
            double d = Math.hypot(c.x() - camera.x(), c.y() - camera.y());
            if (d < bd) { bd = d; best = c; }
        }
        return best;
    }

    /** Painel inativo mais próximo; com restrict=true considera só os do setor dado. */
    private PowerPanel nearestPanel(int onlySector, boolean restrict) {
        PowerPanel best = null;
        double bd = Double.MAX_VALUE;
        for (WallDevice d : devices) {
            if (!(d instanceof PowerPanel p) || p.isActive()) continue;
            if (restrict && map.sectorAt(p.x(), p.y()) != onlySector) continue;
            double dist = Math.hypot(p.x() + 0.5 - camera.x(), p.y() + 0.5 - camera.y());
            if (dist < bd) { bd = dist; best = p; }
        }
        return best;
    }

    public void postMessage(String text) {
        messages.add(new Message(text, 4.0, null));
        while (messages.size() > 5) messages.remove(0);
    }

    /** Fala de um personagem (JEFLI ou tripulante): aparece numa caixa de diálogo com retrato. */
    public void say(String speaker, String text) {
        messages.add(new Message(text, 6.5, speaker));
        while (messages.size() > 5) messages.remove(0);
    }
}
