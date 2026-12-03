package pcub3d.model;

/** Tipos de célula da grade do mapa. */
public enum CellType {
    /** Espaço em branco fora da estação (não navegável). */
    VOID,
    /** Espaço livre ('0', posição inicial, células de energia e cilindros de O₂). */
    EMPTY,
    /** Parede comum ('1'). */
    WALL,
    /** Eclusa ('G'): porta que pressuriza e desliza para cima. */
    DOOR,
    /** Base do Núcleo de Energia ('R'): bloqueia o movimento. */
    CORE,
    /** Parede com painel de energia ('X'): religa o setor. */
    PANEL,
    /** Parede com brecha no casco ('B'): vaza ar até ser selada. */
    BREACH,
    /** Parede com terminal de informações ('M'). */
    MONITOR
}
