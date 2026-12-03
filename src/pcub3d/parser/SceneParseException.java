package pcub3d.parser;

/** Erro de leitura ou validação de um arquivo .cub (mensagem sempre em português e clara). */
public class SceneParseException extends Exception {
    private static final long serialVersionUID = 1L;

    private final int line;

    public SceneParseException(String message) {
        this(message, -1);
    }

    public SceneParseException(String message, int line) {
        super(line > 0 ? "Linha " + line + ": " + message : message);
        this.line = line;
    }

    public SceneParseException(String message, Throwable cause) {
        super(message, cause);
        this.line = -1;
    }

    /** Linha do arquivo onde o erro ocorreu, ou -1 se não se aplica. */
    public int line() {
        return line;
    }
}
