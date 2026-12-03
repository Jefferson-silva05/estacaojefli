package pcub3d.app;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Path;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import pcub3d.parser.SceneParseException;

/**
 * Ponto de entrada. Uso: {@code java pcub3d.app.Main [mapa.cub]}
 * Sem argumentos, joga a campanha completa (5 fases). Com um .cub, joga somente aquele mapa.
 */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        Campaign campaign = args.length > 0 ? Campaign.single(Path.of(args[0])) : Campaign.standard(Campaign.locateRoot());

        // valida todas as fases antes de abrir a janela: erro no mapa = mensagem clara e saída
        for (int i = 0; i < campaign.size(); i++) {
            try {
                campaign.load(i);
            } catch (SceneParseException e) {
                fail("Erro no mapa (" + campaign.level(i).file() + "):\n" + e.getMessage(), 2);
                return;
            }
        }

        SwingUtilities.invokeLater(() -> {
            try {
                new Engine3D(campaign).start();
            } catch (IOException | SceneParseException e) {
                fail("Falha ao carregar a fase:\n" + e.getMessage(), 3);
            }
        });
    }

    private static void fail(String message, int code) {
        System.err.println("[ERRO] " + message);
        if (!GraphicsEnvironment.isHeadless()) {
            JOptionPane.showMessageDialog(null, message, "Estação JEFLI", JOptionPane.ERROR_MESSAGE);
        }
        System.exit(code);
    }
}
