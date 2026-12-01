# Estação JEFLI: Blackout Orbital

Jogo de exploração em primeira pessoa desenvolvido em Java 17, com renderização 3D por Raycasting/DDA, programação orientada a objetos e mapas configuráveis no formato `.cub`.

O jogador assume o papel de um engenheiro responsável por restaurar a Estação JEFLI, recuperar os tripulantes e reativar o Núcleo de Energia antes que o oxigênio se esgote.

![Estação JEFLI](docs/screenshots/v6_intro_estrelas.png)

## Sumário

- [Visão geral](#visão-geral)
- [Funcionalidades](#funcionalidades)
- [Tecnologias](#tecnologias)
- [Pré-requisitos](#pré-requisitos)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Como executar](#como-executar)
- [Controles](#controles)
- [Formato do mapa (.cub)](#formato-do-mapa-cub)
- [Arquitetura](#arquitetura)
- [Colisão](#colisão)
- [Testes](#testes)

## Visão geral

A Estação JEFLI sofreu uma falha crítica de energia. Setores foram desligados, o oxigênio está vazando e os sistemas de segurança se tornaram uma ameaça. O jogador deve explorar a estação, religar os painéis, selar brechas no casco, recuperar tripulantes e entregar células de energia ao Núcleo Central.

A campanha é dividida em três fases: **Módulo de Acoplamento**, **Anel Habitacional** e **Núcleo Central**. Cada fase amplia a área explorável e introduz novos desafios.

## Funcionalidades

- Navegação em primeira pessoa com movimentação, corrida e rotação da câmera.
- Renderização 3D por Raycasting/DDA, com texturas orientadas conforme a face da parede atingida.
- Campanha com três fases independentes e progressão entre setores.
- Setores com estados de energia: sem energia, reserva e energia plena.
- Painéis interativos para restaurar a energia dos setores.
- Brechas no casco que provocam vazamento de oxigênio e podem ser seladas.
- Terminais que exibem o estado da estação e o próximo objetivo.
- Coleta e distribuição de células de energia entre tripulantes e Núcleo.
- Tripulantes reanimáveis, com diálogos, dicas e recuperação de oxigênio.
- Drones que patrulham setores sem energia e se tornam inofensivos quando o setor é religado.
- Cilindros de oxigênio para recuperar o suprimento de ar.
- Eclusas entre setores, com abertura deslizante.
- Sistema de oxigênio por setor e reinício no módulo inicial quando o ar acaba.
- Minimapa com exploração, estado de energia dos setores, rota até o próximo objetivo e distância.
- Interface ocultável, fonte Poppins incorporada e elementos visuais animados.
- Trilha sonora sintetizada em tempo real e adaptativa ao progresso e ao nível de oxigênio.
- Leitura e validação dos arquivos `.cub`, com mensagens de erro específicas.

## Tecnologias

| Tecnologia | Uso |
|---|---|
| Java 17 ou superior | Linguagem principal do projeto |
| Swing / AWT | Janela e recursos gráficos |
| Raycasting e DDA | Geração da visão 3D e percurso dos raios pela grade |
| Arquivos `.cub` | Configuração das cenas e dos mapas |
| Imagens PNG | Texturas de paredes, dispositivos, personagens e itens |
| Python, Pillow e NumPy | Geração procedural de texturas e mapas |
| VS Code + Extension Pack for Java | Ambiente de desenvolvimento e execução |

## Pré-requisitos

- **JDK 17 ou superior**.
- **Visual Studio Code**.
- Extensão **Extension Pack for Java** (`vscjava.vscode-java-pack`) para executar pelas configurações de depuração.
- **Python 3**, Pillow e NumPy apenas para regenerar os assets.

Para verificar a instalação do Java:

```bash
java -version
javac -version
```

## Estrutura do repositório

```text
.
├── src/pcub3d/
│   ├── app/       # Main, Engine3D, InputHandler e Campaign
│   ├── model/     # Câmera, mapa, estado, dispositivos, personagens e itens
│   ├── parser/    # SceneParser e SceneParseException
│   ├── render/    # Raycasting, texturas, HUD e minimapa
│   └── audio/     # MusicEngine
├── tests/pcub3d/tests/
│   └──            # AllTests e suporte aos testes
├── tools/
│   ├── generate_textures.py
│   └── build_maps.py
├── maps/
│   ├── valid/     # Mapas válidos das fases
│   └── invalid/   # Mapas inválidos usados na validação
├── assets/
│   ├── textures/  # Texturas do jogo
│   └── fonts/     # Fonte Poppins incorporada
├── docs/
│   └── screenshots/
├── run.sh
├── run.bat
├── test.sh
├── test.bat
└── README.md
```

## Como executar

### 1. Clonar o repositório

```bash
git clone <URL_DO_REPOSITORIO>
cd <PASTA_DO_REPOSITORIO>
```

### 2. Compilar

A compilação é realizada pela configuração de execução do VS Code ou pelos scripts do projeto.

### 3. Executar

**Linux / macOS**

```bash
./run.sh
```

**Windows**

```bat
run.bat
```

Para executar um mapa específico, informe seu caminho como argumento:

```bash
./run.sh maps/valid/anel.cub
```

### Execução pela IDE

1. Abra a pasta raiz do projeto no VS Code.
2. Aguarde o carregamento do Java.
3. Abra a área de execução e depuração (`Ctrl+Shift+D`).
4. Pressione **F5** e selecione a configuração **"▶ Estação JEFLI (campanha: 3 fases)"**.

As configurações disponíveis incluem a campanha completa, fases individuais, demonstração de mapa inválido e execução dos testes.

## Controles

| Tecla | Ação |
|---|---|
| `W` / `A` / `S` / `D` | Andar e deslocar de lado |
| `↑` / `↓` | Movimentar para frente e para trás |
| `SHIFT` | Correr |
| `←` / `→` | Girar a câmera |
| `E` | Usar o elemento à frente: painel, brecha, terminal, eclusa ou Núcleo |
| `M` | Alternar o minimapa: compacto, grande ou oculto |
| `H` | Ocultar ou mostrar a interface |
| `N` | Ligar ou desligar a música |
| `ESC` | Encerrar a aplicação |

## Formato do mapa (.cub)

O arquivo `.cub` reúne as configurações visuais e a estrutura do mapa. As configurações indicam as texturas das paredes, suas variantes de energia, dispositivos, personagens e itens.

Exemplo esquemático:

```text
NO assets/textures/wall_north.png
SO assets/textures/wall_south.png
WE assets/textures/wall_west.png
EA assets/textures/wall_east.png
NO_MID ... EA_LIVE ...
DOOR / PANEL_OFF / PANEL_ON / BREACH_LEAK / BREACH_SEALED / SCREEN
CORE_0..3 / CELL_E / CELL_O
CREW_0..3 / CREW_B_0..3 / CREW_C_0..3
DRONE_0..3
F 26,30,40
C 32,36,48
F_LIVE ...
C_LIVE ...

1111111
1N0000X
```

### Identificadores de configuração

| Identificador | Significado |
|---|---|
| `NO` | Textura da parede Norte |
| `SO` | Textura da parede Sul |
| `WE` | Textura da parede Oeste |
| `EA` | Textura da parede Leste |
| `NO_MID` a `EA_MID` | Variantes das paredes no estado de reserva |
| `NO_LIVE` a `EA_LIVE` | Variantes das paredes no estado de energia plena |
| `DOOR` | Textura da eclusa |
| `PANEL_OFF` / `PANEL_ON` | Texturas do painel desligado / ligado |
| `BREACH_LEAK` / `BREACH_SEALED` | Texturas da brecha aberta / selada |
| `SCREEN` | Textura do terminal |
| `CORE_0` a `CORE_3` | Estágios visuais do Núcleo |
| `CELL_E` / `CELL_O` | Célula de energia / cilindro de oxigênio |
| `CREW_0..3` | Quadros de animação do traje padrão |
| `CREW_B_0..3` / `CREW_C_0..3` | Quadros de animação dos outros trajes |
| `DRONE_0..3` | Quadros de animação dos drones |
| `F` | Cor RGB do chão |
| `C` | Cor RGB do teto |
| `F_LIVE` / `C_LIVE` | Cores do chão / teto quando o setor está energizado |

As variantes `_MID` e `_LIVE` são opcionais, mas devem ser fornecidas em grupos completos quando utilizadas. As variantes `CREW_B` e `CREW_C` também são opcionais; sem elas, utiliza-se o traje padrão. Cada orientação de parede utiliza sua textura correspondente à face atingida pelo raio.

### Símbolos do mapa

| Símbolo | Significado |
|---|---|
| `0` | Espaço livre |
| `1` | Parede |
| `N` / `S` / `E` / `W` | Posição e orientação inicial do jogador |
| `G` | Eclusa entre setores |
| `P` | Célula de energia |
| `A` | Cilindro de oxigênio |
| `R` | Núcleo de Energia |
| `X` | Painel de energia |
| `B` | Brecha no casco |
| `M` | Terminal |
| `T` | Tripulante |
| `D` | Drone de manutenção |
| espaço | Vazio fora da estação |

### Regras de validação

O `SceneParser` verifica, entre outras condições:

- Arquivo existente e extensão `.cub`.
- Chaves desconhecidas, duplicadas ou sem valor.
- Valores RGB numéricos e dentro do intervalo de 0 a 255.
- Existência e formato válido dos arquivos de textura.
- Presença das texturas obrigatórias e integridade dos grupos opcionais `_MID` e `_LIVE`.
- Texturas específicas de dispositivos e personagens quando os respectivos elementos aparecem no mapa.
- Caractere inválido, ausência ou excesso de jogador e de Núcleo.
- Existência de células de energia e quantidade suficiente para os tripulantes, mantendo células para o Núcleo.
- Ausência de linhas vazias no meio do mapa.
- Fechamento do mapa: células livres não podem encostar em vazio ou na borda.
- Posicionamento correto das eclusas.
- Acessibilidade de itens, personagens, Núcleo e paredes interativas a partir da posição inicial.

Os **33 casos corrompidos** estão em `maps/invalid/`, com um caso para cada regra de validação. As falhas são reportadas com mensagens claras por meio de `SceneParseException`.

## Arquitetura

A aplicação utiliza Programação Orientada a Objetos e uma organização inspirada em **MVC**. O modelo mantém os dados e as regras do jogo; o parser lê e valida os arquivos; a renderização constrói a imagem; e a camada de aplicação coordena entrada, atualização e execução.

### Organização por camadas

| Camada / pacote | Componentes e responsabilidades |
|---|---|
| `app` | `Main`, `Engine3D`, `InputHandler` e `Campaign`; inicialização, entrada e laço principal |
| `model` | `Camera`, `GameMap`, `GameState`, dispositivos, personagens, itens e estruturas da cena |
| `parser` | `SceneParser` e `SceneParseException`; leitura e validação do `.cub` |
| `render` | `RaycasterEngine`, `TextureManager`, `Texture`, `HudRenderer` e `HudContext` |
| `audio` | `MusicEngine`; geração e controle da trilha sonora |

Principais classes do projeto:

| Classe | Responsabilidade |
|---|---|
| `Main` | Inicia a aplicação |
| `Engine3D` | Coordena janela, atualização, renderização e execução principal |
| `InputHandler` | Interpreta os comandos do teclado |
| `Campaign` | Coordena a campanha de três fases |
| `SceneParser` | Lê e valida o arquivo `.cub` |
| `SceneParseException` | Representa erros de leitura e validação |
| `Scene` / `SceneConfig` | Reúnem mapa e configurações carregadas |
| `Camera` | Encapsula posição, direção e plano de visão |
| `GameMap` | Representa a grade, os setores e as rotas |
| `GameState` | Mantém o estado e as regras do jogo |
| `WallDevice` | Classe abstrata dos dispositivos de parede |
| `PowerPanel` | Representa o painel que religa a energia |
| `HullBreach` | Representa a brecha que provoca vazamento de oxigênio |
| `InfoScreen` | Representa o terminal de informações |
| `Actor` | Classe abstrata dos personagens móveis |
| `CrewMember` | Representa os tripulantes |
| `PatrolDrone` | Representa os drones de manutenção |
| `Airlock` | Controla a eclusa |
| `StationCore` | Controla a entrega de células e a restauração do Núcleo |
| `Collectible` | Classe abstrata dos itens coletáveis |
| `EnergyCell` | Representa uma célula de energia |
| `OxygenCanister` | Representa um cilindro de oxigênio |
| `RaycasterEngine` | Executa os cálculos de Raycasting/DDA |
| `TextureManager` | Carrega, mantém e libera as texturas |
| `HudRenderer` | Desenha a interface e o minimapa |
| `MusicEngine` | Sintetiza e adapta a música ao estado do jogo |

O diagrama UML resume as principais relações entre os componentes:

```mermaid
classDiagram
    class Engine3D { +start() +shutdown() }
    class InputHandler { +command() PlayerCommand }
    class SceneParser { +parse(Path) Scene }
    class Scene
    class GameState {
        +update(dt, cmd)
        +interact()
        +oxygen() double
        +guide() GuideTarget
    }
    class Camera { -x -y -dirX -dirY -planeX -planeY +rotate() +move() +place() }
    class GameMap { +cell(x,y) CellType +sectorAt(x,y) int }
    class WallDevice { <<abstract>> +hint() +activate() +textureState() +kind() }
    class PowerPanel
    class HullBreach
    class InfoScreen
    class Airlock { +open() +isBlocking() }
    class StationCore { +deliver(n) +isRestored() }
    class Actor { <<abstract>> +x() +y() +kind() #update() }
    class CrewMember { +hint() +isRescued() }
    class PatrolDrone { +isHostile() +homeSector() }
    class Collectible { <<abstract>> +kind() +collect() }
    class EnergyCell
    class OxygenCanister
    class RaycasterEngine { +render(state, textures, pixels) }
    class TextureManager { +wall(o, stage) +device(kind, state) +close() }
    class HudRenderer { +draw() }
    class MusicEngine { +setMood() +setTension() +render() }

    Engine3D --> SceneParser
    Engine3D --> InputHandler
    Engine3D --> GameState
    Engine3D --> RaycasterEngine
    Engine3D --> HudRenderer
    Engine3D --> MusicEngine
    SceneParser --> Scene
    GameState o-- Camera
    GameState o-- GameMap
    GameState o-- StationCore
    GameState o-- "*" WallDevice
    GameState o-- "*" Airlock
    GameState o-- "*" Actor
    Actor <|-- CrewMember
    Actor <|-- PatrolDrone
    GameState o-- "*" Collectible
    WallDevice <|-- PowerPanel
    WallDevice <|-- HullBreach
    WallDevice <|-- InfoScreen
    Collectible <|-- EnergyCell
    Collectible <|-- OxygenCanister
    RaycasterEngine --> TextureManager
```

Conceitos de POO aplicados:

- **Encapsulamento:** `Camera` mantém seu estado interno, alterado por métodos públicos; `GameState` concentra as regras do jogo.
- **Herança e polimorfismo:** `WallDevice` (`PowerPanel`, `HullBreach`, `InfoScreen`), `Actor` (`CrewMember`, `PatrolDrone`) e `Collectible` (`EnergyCell`, `OxygenCanister`) permitem tratar objetos especializados por suas classes-base.
- **Tratamento de exceções:** `SceneParseException` informa arquivo, linha e motivo do erro; a aplicação apresenta a falha e encerra com segurança.
- **Gerenciamento de recursos:** `TextureManager` e `MusicEngine` implementam `AutoCloseable`, permitindo liberação determinística e idempotente.
- **MVC:** separação entre modelo (`model`), visão (`render` e `audio`) e controle/aplicação (`app`).

## Colisão

O jogador não pode atravessar paredes ou elementos sólidos do cenário. A movimentação utiliza colisão com deslizamento ao longo das paredes, permitindo continuar avançando no eixo livre quando o outro eixo encontra um obstáculo.

## Testes

A suíte principal está em `tests/pcub3d/tests/AllTests.java`. Ela não utiliza dependências externas e realiza **143 verificações**, cobrindo:

- Mapas válidos e rejeição de todos os mapas inválidos com mensagens de erro.
- Câmera, movimentação e colisão.
- Fluxo de jogo: eclusas, coleta, entrega e vitória condicionada aos painéis religados.
- Regras da estação: oxigênio por setor, painéis, brechas, cilindros, reinício por falta de ar, terminais e guia.
- Renderização em modo headless.
- Tripulantes: solicitação e recebimento de células e divisão das células entre tripulantes e Núcleo.
- Drones: patrulha, choque, comportamento hostil, reinicialização e confinamento ao setor.
- As três fases jogáveis de ponta a ponta.
- Música: estabilidade numérica, mudança de timbre, efeitos e silenciamento.
- HUD e minimapa.

Para executar os testes:

```bash
./test.sh
```

No Windows:

```bat
test.bat
```

Pelo VS Code, selecione **✔ Testes (AllTests)** nas configurações de execução.
