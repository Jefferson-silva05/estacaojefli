#!/usr/bin/env python3
"""
Gera os mapas .cub da Estação JEFLI (3 fases válidas + massa de mapas inválidos) a partir de grades "escavadas".
Uso: python3 tools/build_maps.py

Legenda do mapa: 0 livre | 1 parede | N S E W início | G eclusa | P célula de energia | A cilindro de oxigênio
                 R núcleo de energia | X painel de energia | B brecha no casco | M terminal (X, B, M são paredes)
                 T tripulante (pede 1 célula de energia) | D drone de manutenção (hostil sem energia)
"""
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
VALID = os.path.join(ROOT, "maps", "valid")
INVALID = os.path.join(ROOT, "maps", "invalid")
os.makedirs(VALID, exist_ok=True)
os.makedirs(INVALID, exist_ok=True)

HEADER_BASE = """\
# Estação JEFLI: Blackout Orbital
# Paredes por orientação cardeal e por estágio de energia do setor:
# sem energia (NO..) / energia de reserva (_MID) / energia plena (_LIVE)
NO assets/textures/wall_north.png
SO assets/textures/wall_south.png
WE assets/textures/wall_west.png
EA assets/textures/wall_east.png
NO_MID assets/textures/wall_north_mid.png
SO_MID assets/textures/wall_south_mid.png
WE_MID assets/textures/wall_west_mid.png
EA_MID assets/textures/wall_east_mid.png
NO_LIVE assets/textures/wall_north_live.png
SO_LIVE assets/textures/wall_south_live.png
WE_LIVE assets/textures/wall_west_live.png
EA_LIVE assets/textures/wall_east_live.png
# Eclusa e paredes interativas (painel de energia, brecha no casco, terminal)
DOOR assets/textures/door_airlock.png
PANEL_OFF assets/textures/panel_off.png
PANEL_ON assets/textures/panel_on.png
BREACH_LEAK assets/textures/breach_leak.png
BREACH_SEALED assets/textures/breach_sealed.png
SCREEN assets/textures/screen_info.png
# Personagens: tripulantes Lia (CREW_), JP (CREW_B_) e Joel (CREW_C_), com 2 quadros esperando ajuda + 2 reanimado; drone com 2 hostil + 2 calmo
CREW_0 assets/textures/crew_0.png
CREW_1 assets/textures/crew_1.png
CREW_2 assets/textures/crew_2.png
CREW_3 assets/textures/crew_3.png
CREW_B_0 assets/textures/crew_b_0.png
CREW_B_1 assets/textures/crew_b_1.png
CREW_B_2 assets/textures/crew_b_2.png
CREW_B_3 assets/textures/crew_b_3.png
CREW_C_0 assets/textures/crew_c_0.png
CREW_C_1 assets/textures/crew_c_1.png
CREW_C_2 assets/textures/crew_c_2.png
CREW_C_3 assets/textures/crew_c_3.png
DRONE_0 assets/textures/drone_0.png
DRONE_1 assets/textures/drone_1.png
DRONE_2 assets/textures/drone_2.png
DRONE_3 assets/textures/drone_3.png
# Núcleo de Energia (4 estágios), célula de energia e cilindro de oxigênio
CORE_0 assets/textures/core_0.png
CORE_1 assets/textures/core_1.png
CORE_2 assets/textures/core_2.png
CORE_3 assets/textures/core_3.png
CELL_E assets/textures/cell_energy.png
CELL_O assets/textures/canister_oxygen.png
# Chão e teto: setor sem energia -> setor energizado
"""


def make_header(f, c, fl, cl):
    """Cabeçalho completo com a paleta (chão/teto apagado e energizado) de cada fase."""
    return HEADER_BASE + "F %s\nC %s\nF_LIVE %s\nC_LIVE %s\n" % (f, c, fl, cl)


HEADER = make_header("26,30,40", "32,36,48", "92,106,122", "176,188,204")


def grid(w, h):
    return [["1"] * w for _ in range(h)]


def carve(g, x0, x1, y0, y1, ch="0"):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            g[y][x] = ch


def finalize(g):
    """Paredes sem nenhuma célula livre ao redor viram espaço vazio (' ')."""
    h, w = len(g), len(g[0])
    free = lambda c: c not in ("1", " ", "X", "B", "M")
    out = [row[:] for row in g]
    for y in range(h):
        for x in range(w):
            if g[y][x] != "1":
                continue
            near = False
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and free(g[ny][nx]):
                        near = True
            if not near:
                out[y][x] = " "
    rows = ["".join(r).rstrip() for r in out]
    while rows and not rows[0].strip():
        rows.pop(0)
    while rows and not rows[-1].strip():
        rows.pop()
    lead = min(len(r) - len(r.lstrip(" ")) for r in rows if r.strip())
    return [r[lead:] for r in rows]


def write(path, header, rows):
    with open(path, "w", encoding="utf-8") as f:
        f.write(header)
        f.write("\n")
        f.write("\n".join(rows))
        f.write("\n")


def place(g, items):
    for (x, y, c) in items:
        g[y][x] = c


# ------------------------------------------------------------------ Fase 1: Módulo de Acoplamento
def acoplamento():
    """2 setores, 1 eclusa, 3 células de energia (1 para o tripulante, 2 para o núcleo) e 1 cilindro de O2."""
    g = grid(19, 13)
    carve(g, 2, 9, 2, 9)               # módulo de acoplamento (início) com o núcleo
    carve(g, 11, 16, 3, 8)             # sala de coleta
    g[5][10] = "G"
    g[7][13] = "1"                     # pilar
    place(g, [(5, 5, "R"), (3, 8, "N"),
              (6, 1, "X"),             # painel do módulo inicial (parede norte)
              (3, 1, "M"),             # terminal
              (14, 2, "X"),            # painel da sala de coleta
              (8, 8, "T"),             # tripulante do módulo inicial
              (8, 3, "P"), (16, 4, "P"), (15, 7, "P"), (16, 8, "A")])
    return g


# ------------------------------------------------------------------ Fase 2: Anel Habitacional
def anel():
    """3 setores em linha, brecha no salão, 2 tripulantes, 1 drone, 6 células (2 + 4 para o núcleo) e 2 cilindros de O2."""
    g = grid(32, 20)
    carve(g, 2, 8, 12, 17)             # módulo inicial
    carve(g, 10, 20, 3, 17)            # salão do núcleo
    carve(g, 22, 29, 3, 17)            # laboratório leste
    g[14][9] = "G"
    g[9][21] = "G"
    for (x, y) in [(13, 8), (17, 8), (13, 12), (17, 12)]:
        g[y][x] = "1"                  # colunas do salão
    carve(g, 25, 25, 3, 8, "1")        # divisórias do laboratório
    carve(g, 25, 25, 11, 17, "1")
    place(g, [(4, 16, "N"), (15, 6, "R"),
              (5, 11, "X"), (1, 15, "M"),          # módulo inicial
              (17, 2, "X"), (9, 7, "B"),           # salão: painel e brecha
              (30, 10, "X"),                       # laboratório: painel
              (3, 13, "P"), (11, 4, "P"), (19, 15, "P"), (23, 16, "P"), (28, 4, "P"), (27, 10, "P"),
              (11, 16, "T"), (27, 16, "T"),        # tripulantes: salão e laboratório
              (15, 10, "D"),                       # drone patrulhando o salão
              (13, 16, "A"), (28, 15, "A")])
    return g


# ------------------------------------------------------------------ Fase 3: Núcleo Central
def nucleo():
    """5 setores, 2 brechas, 3 tripulantes, 2 drones, 9 células (3 + 6 para o núcleo) e 3 cilindros de O2."""
    g = grid(46, 34)
    carve(g, 17, 27, 12, 22)           # hub com o núcleo
    carve(g, 16, 28, 3, 10)            # ala norte
    carve(g, 29, 41, 12, 22)           # ala leste
    carve(g, 3, 15, 12, 22)            # ala oeste
    carve(g, 17, 27, 24, 30)           # módulo inicial (sul)
    g[11][22] = "G"                    # hub -> norte
    g[17][28] = "G"                    # hub -> leste
    g[17][16] = "G"                    # hub -> oeste
    g[23][22] = "G"                    # hub -> início
    for x in (20, 24):
        g[6][x] = "1"                  # pilares da ala norte
    carve(g, 9, 9, 12, 15, "1")        # divisórias da ala oeste
    carve(g, 9, 9, 19, 22, "1")
    carve(g, 35, 35, 12, 15, "1")      # divisórias da ala leste
    carve(g, 35, 35, 19, 22, "1")
    # pilares do hub: painel, parede comum, terminal e brecha
    place(g, [(19, 14, "X"), (25, 14, "1"), (19, 20, "M"), (25, 20, "B")])
    place(g, [(22, 17, "R"), (22, 29, "N"),
              (22, 31, "X"), (28, 27, "M"),        # módulo inicial
              (22, 2, "X"),                        # ala norte
              (42, 17, "X"), (42, 14, "B"),        # ala leste: painel e brecha
              (2, 17, "X"),                        # ala oeste
              (22, 27, "P"), (21, 21, "P"), (18, 5, "P"), (27, 9, "P"), (31, 14, "P"),
              (40, 20, "P"), (33, 21, "P"), (4, 13, "P"), (12, 21, "P"),
              (26, 5, "T"), (38, 18, "T"), (6, 18, "T"),      # tripulantes: alas norte, leste e oeste
              (32, 17, "D"), (12, 17, "D"),                   # drones das alas leste e oeste
              (26, 13, "A"), (22, 4, "A"), (40, 13, "A")])
    return g


PALETTES = {
    "acoplamento": ("26,30,40", "32,36,48", "96,112,128", "180,192,206"),
    "anel":        ("28,30,42", "34,36,50", "90,110,126", "172,190,206"),
    "nucleo":      ("30,26,38", "36,32,46", "86,102,124", "168,184,204"),
}
for _name, _fn in (("acoplamento", acoplamento), ("anel", anel), ("nucleo", nucleo)):
    write(os.path.join(VALID, _name + ".cub"), make_header(*PALETTES[_name]), finalize(_fn()))


# ------------------------------------------------------------------ mapas inválidos
def inv(name, header=HEADER, mutate=None, rows=None):
    g = acoplamento()
    if mutate:
        mutate(g)
    r = rows if rows is not None else finalize(g)
    if callable(r):
        r = r(finalize(g))
    write(os.path.join(INVALID, name + ".cub"), header, r)


def no_line(h, prefix):
    return "".join(l + "\n" for l in h.splitlines() if not l.startswith(prefix + " "))


inv("mapa_aberto_vazio", rows=lambda r: [row[:6] + " " + row[7:] if i == 0 else row for i, row in enumerate(r)])
inv("mapa_aberto_borda", rows=lambda r: [("0" + row[1:]) if i == 3 else row for i, row in enumerate(r)])
inv("rgb_fora_da_faixa", header=HEADER.replace("F 26,30,40", "F 300,0,0"))
inv("rgb_formato_invalido", header=HEADER.replace("C 32,36,48", "C 10,20"))
inv("rgb_nao_numerico", header=HEADER.replace("F 26,30,40", "F 10,abc,30"))
inv("rgb_negativo", header=HEADER.replace("C 32,36,48", "C -5,20,30"))
inv("textura_inexistente", header=HEADER.replace("wall_north.png", "nao_existe.png"))
inv("textura_formato_invalido", header=HEADER.replace("wall_south.png", "wall_south.txt"))
inv("textura_nucleo_ausente", header=no_line(HEADER, "CORE_2"))
inv("textura_leste_ausente", header=no_line(HEADER, "EA"))
inv("grupo_mid_incompleto", header=no_line(HEADER, "EA_MID"))
inv("sem_textura_eclusa", header=no_line(HEADER, "DOOR"))
inv("sem_textura_painel", header=no_line(HEADER, "PANEL_ON"))
inv("sem_textura_tripulante", header=no_line(HEADER, "CREW_1"))
inv("sem_textura_drone", header=no_line(HEADER, "DRONE_0"), mutate=lambda g: place(g, [(6, 8, "D")]))
inv("mais_tripulantes_que_celulas", mutate=lambda g: place(g, [(7, 8, "T"), (8, 7, "T")]))
inv("sem_textura_brecha", header=no_line(HEADER, "BREACH_LEAK"),
    mutate=lambda g: g.__setitem__(slice(None), g) or place(g, [(9, 1, "B")]))
inv("cor_ausente", header=no_line(HEADER, "C"))
inv("chave_duplicada", header=HEADER + "F 1,2,3\n")
inv("chave_desconhecida", header=HEADER + "ZZ assets/textures/wall_north.png\n")
inv("chave_sem_valor", header=HEADER.replace("F 26,30,40", "F"))
inv("caractere_invalido", rows=lambda r: [row.replace("P", "Z", 1) for row in r])
inv("sem_jogador", rows=lambda r: [row.replace("N", "0") for row in r])
inv("dois_jogadores", rows=lambda r: [row.replace("A", "S") for row in r])
inv("sem_nucleo", rows=lambda r: [row.replace("R", "0") for row in r])
inv("dois_nucleos", rows=lambda r: [row.replace("P", "R", 1) for row in r])
inv("sem_celula_energia", rows=lambda r: [row.replace("P", "0") for row in r])
inv("linha_vazia_no_mapa", rows=lambda r: r[:4] + [""] + r[4:])
inv("sem_mapa", rows=[])


def eclusa_no_meio(g):
    g[6][6] = "G"


inv("eclusa_mal_posicionada", mutate=eclusa_no_meio)


# bolsão selado acima da sala de coleta: precisa de espaço no grid -> mapa próprio
def item_inalcancavel_map():
    g = acoplamento()
    g[1][11] = "P"
    for x in (10, 11, 12):
        g[0][x] = "1"
    g[1][10] = "1"
    g[1][12] = "1"
    return g


write(os.path.join(INVALID, "item_inalcancavel.cub"), HEADER, finalize(item_inalcancavel_map()))


def tripulante_inalcancavel_map():
    g = item_inalcancavel_map()
    g[1][11] = "T"
    g[8][16] = "0"
    return g


write(os.path.join(INVALID, "tripulante_inalcancavel.cub"), HEADER, finalize(tripulante_inalcancavel_map()))


# painel dentro de um bloco de paredes, sem nenhum lado livre alcançável
def painel_inacessivel_map():
    g = grid(24, 13)
    carve(g, 2, 9, 2, 9)
    carve(g, 11, 16, 3, 8)
    g[5][10] = "G"
    place(g, [(5, 5, "R"), (3, 8, "N"), (8, 3, "P"), (16, 4, "P"), (20, 6, "X")])   # (20,6) isolado
    g[6][19] = "1"; g[6][21] = "1"; g[5][20] = "1"; g[7][20] = "1"
    return g


rows_pi = finalize(painel_inacessivel_map())
write(os.path.join(INVALID, "painel_inacessivel.cub"), HEADER, rows_pi)

print("Mapas gerados em", os.path.abspath(VALID), "e", os.path.abspath(INVALID))
