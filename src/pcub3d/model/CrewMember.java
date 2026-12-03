package pcub3d.model;

/**
 * Tripulante sobrevivente: está com o traje sem energia e pede UMA célula de energia. Ao receber,
 * recarrega todo o oxigênio do jogador e passa a dar dicas úteis. Todos precisam ser reanimados para vencer.
 * Cada personagem (Lia, JP e Joel) tem nome, função, fala própria e uma cor de traje diferente.
 */
public final class CrewMember extends Actor {
    private static final String[] NAMES = {"Lia", "JP", "Joel"};
    private static final String[] ROLES = {"engenheira de bordo", "piloto", "técnico de sistemas"};
    /** Cor do traje (RGB): Lia laranja, JP azul, Joel violeta. Combina com as texturas crew_*. */
    private static final int[] SUIT = {0xEE7830, 0x3A78F0, 0x9C58E4};

    private static final String[][] TIPS = {
        {   // Lia
            "Os drones só atacam em setores sem energia. Religue o painel e eles se acalmam.",
            "Brechas no casco vazam ar mesmo com energia. Sele-as pelo painel de reparo (E).",
            "O núcleo fica no centro da estação. Ele precisa das células que sobrarem.",
        },
        {   // JP
            "Já levei choque de drone, não recomendo. Com o setor energizado eles ficam mansinhos.",
            "Se o ar acabar, a JEFLI leva você de volta ao início. Pegue os cilindros azuis no caminho!",
            "Aperte M: o mapa mostra o caminho pelos corredores até o próximo objetivo.",
        },
        {   // Joel
            "O núcleo só aceita as células que sobram depois de reanimar toda a tripulação.",
            "Cada setor tem o seu painel de energia. Enquanto ele estiver apagado, o ar vai caindo.",
            "Brechas abertas vazam oxigênio mesmo com a luz acesa. Sele todas, uma a uma.",
        },
    };
    private static final String[][] ASKS = {
        {
            "Meu traje está sem energia... traga-me uma célula de energia, por favor!",
            "Estou presa aqui sem suporte de vida. Uma célula de energia me salvaria!",
        },
        {
            "Ei, engenheiro! Meu traje apagou de vez. Tem uma célula de energia aí pra mim?",
            "Preso aqui sem ar e sem sinal... uma célula de energia, por favor!",
        },
        {
            "Sistemas do traje em zero por cento. Preciso de uma célula de energia para reiniciar.",
            "Estou sem suporte de vida. Uma célula de energia resolve, se puder trazer.",
        },
    };
    private static final String[] THANKS = {
        "Você me salvou! Pegue o ar reserva do meu traje.",
        "Foi por pouco! Valeu, engenheiro. Leve o ar reserva do meu traje!",
        "Traje reiniciado. Obrigado. Leve o ar reserva do meu traje.",
    };

    private final int index;
    private final int variant;
    private boolean rescued;
    private int talks;

    CrewMember(int cellX, int cellY, int index) {
        super(cellX, cellY);
        this.index = index;
        this.variant = Math.floorMod(index, NAMES.length);
    }

    public String name() { return NAMES[variant]; }
    /** Função a bordo (texto de apresentação). */
    public String role() { return ROLES[variant]; }
    /** Qual dos personagens é (0 Lia, 1 JP, 2 Joel): escolhe textura, cor e falas. */
    public int variant() { return variant; }
    /** Cor do traje, em RGB (0xRRGGBB). */
    public int suitRgb() { return SUIT[variant]; }
    public static int suitRgb(int variant) { return SUIT[Math.floorMod(variant, SUIT.length)]; }
    public static String nameOf(int variant) { return NAMES[Math.floorMod(variant, NAMES.length)]; }
    public static String roleOf(int variant) { return ROLES[Math.floorMod(variant, ROLES.length)]; }
    public static int variantCount() { return NAMES.length; }
    public boolean isRescued() { return rescued; }
    /** Agradecimento ao ser reanimado. */
    public String thanks() { return THANKS[variant]; }

    @Override
    public ActorKind kind() { return ActorKind.CREW; }

    /** Dica de interação para o HUD. */
    public String hint(GameState st) {
        if (rescued) return "[E] Falar com " + name();
        return st.carried() > 0 ? "[E] Dar uma célula de energia a " + name()
                                : name() + " precisa de 1 célula de energia";
    }

    /** Fala com o tripulante (tecla E). */
    void interact(GameState st) {
        if (!rescued) {
            if (st.carried() <= 0) {
                String[] asks = ASKS[variant];
                st.say(name(), asks[Math.floorMod(index + talks++, asks.length)]);
                return;
            }
            rescued = true;
            st.onCrewRescued(this);
        } else {
            String[] tips = TIPS[variant];
            st.say(name(), tips[Math.floorMod(talks++, tips.length)]);
        }
    }

    @Override
    void update(GameState st, double dt) { }
}
