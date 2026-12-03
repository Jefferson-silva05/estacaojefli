package pcub3d.tests;

import java.io.ByteArrayInputStream;
import java.io.File;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import pcub3d.audio.MusicEngine;

/** Renderiza trechos da trilha em WAV (sem placa de som) para ouvir/analisar. Uso: MusicPreview [pasta] */
public final class MusicPreview {
    public static void main(String[] args) throws Exception {
        String out = args.length > 0 ? args[0] : "preview";
        new File(out).mkdirs();
        write(out + "/musica_triste.wav", 0.0, 0.0, 24);
        write(out + "/musica_esperanca.wav", 0.5, 0.5, 24);
        write(out + "/musica_alegre.wav", 1.0, 1.0, 24);
        write(out + "/musica_progressao.wav", 0.0, 1.0, 60);   // sobe de 0 a 1 em 60 s
        System.out.println("WAVs gerados em " + out);
    }

    /** Gera 'seconds' s com o humor indo de m0 a m1 linearmente (começando já assentado em m0). */
    static void write(String path, double m0, double m1, int seconds) throws Exception {
        MusicEngine e = new MusicEngine();
        e.setMood(m0);
        float[] buf = new float[1024 * 2];
        // aquece 20 s para o humor suavizado convergir
        e.render(new float[2], 1);
        for (int i = 0; i < 44100 * 20 / 1024; i++) e.render(buf, 1024);
        int blocks = MusicEngine.SAMPLE_RATE * seconds / 1024;
        byte[] pcm = new byte[blocks * 1024 * 4];
        int o = 0;
        for (int b = 0; b < blocks; b++) {
            e.setMood(m0 + (m1 - m0) * b / (double) blocks);
            e.render(buf, 1024);
            for (int i = 0; i < buf.length; i++) {
                int v = (int) Math.max(-32768, Math.min(32767, Math.round(buf[i] * 32767)));
                pcm[o++] = (byte) v;
                pcm[o++] = (byte) (v >> 8);
            }
        }
        AudioFormat fmt = new AudioFormat(MusicEngine.SAMPLE_RATE, 16, 2, true, false);
        AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, pcm.length / 4);
        AudioSystem.write(ais, AudioFileFormat.Type.WAVE, new File(path));
    }
}
