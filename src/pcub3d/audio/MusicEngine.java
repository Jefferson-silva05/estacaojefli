package pcub3d.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Trilha sonora adaptativa, 100% sintetizada em tempo real (nenhum arquivo de áudio).
 *
 * <p>Tema da Estação JEFLI: ficção científica "synthwave". O "humor" vai de 0.0 (estação apagada: zumbido grave,
 * ventilação, pings de sonar e acordes tensos) a 1.0 (estação religada: pulso de baixo, arpejos brilhantes,
 * bumbo constante e bleeps de dados). Conforme o humor sobe: o andamento acelera (64 a 120 bpm), a harmonia vai
 * de lá menor para dó maior (tonalidades relativas: mesmas notas, outro sentimento) e o timbre fica mais brilhante.
 * A "tensão" (oxigênio baixo) abafa o som e adiciona um batimento cardíaco. Há efeitos sonoros para coleta,
 * entrega ao núcleo, religação de painel, selagem de brecha, eclusa, alarme e reinício.
 *
 * <p>{@link #render(float[], int)} gera áudio sem tocar nada (usado nos testes);
 * {@link #start()} abre a placa de som numa thread própria. Se não houver áudio, falha em silêncio.
 */
public final class MusicEngine implements AutoCloseable {
    public static final int SAMPLE_RATE = 44100;
    private static final double TWO_PI = Math.PI * 2;

    // progressões (graus em semitons sobre a tônica): triste (lá menor) e alegre (dó maior)
    // cada acorde: {raiz, terça, quinta} em semitons relativos a lá (A = 0)
    private static final int[][] SAD = {
        {0, 3, 7},      // Am
        {-4, 0, 3},     // F
        {5, 8, 12},     // Dm
        {7, 11, 14},    // E (tensão)
    };
    private static final int[][] HOPE = {
        {0, 3, 7},      // Am
        {-4, 0, 3},     // F
        {3, 7, 10},     // C
        {-2, 2, 5},     // G
    };
    private static final int[][] JOY = {
        {3, 7, 10},     // C
        {-2, 2, 5},     // G
        {0, 3, 7},      // Am
        {-4, 0, 3},     // F
    };
    // melodia pentatônica de dó maior (relativa a lá): C D E G A
    private static final int[] PENTA = {3, 5, 7, 10, 12, 15, 17, 19};

    private final Random rnd = new Random(7);
    private volatile double moodTarget;
    private volatile boolean muted;
    private volatile boolean paused;
    private volatile int keyOffset;
    private volatile double tension;       // 0..1: oxigênio baixo
    private volatile boolean running;

    private double mood;               // suavizado
    private double bpm = 62;
    private double beatPos;            // posição em batidas (acumulada)
    private long lastBeat = -1;
    private int bar = -1;
    private int[][] progression = SAD;
    private double masterGain = 0.0;   // fade in/out
    private double windLp1, windLp2, gustPh, humPh, tensionSmooth;
    private double padLfo;
    private final double[] padFreq = new double[3];
    private final double[] padPh = new double[3];
    private final double[] padPh2 = new double[3];
    private double bassFreq, bassPh;

    private final List<Voice> voices = new ArrayList<>();
    private final Reverb reverb = new Reverb();
    private double lpL, lpR;          // filtros do mestre (passa-baixa)

    private Thread thread;
    private SourceDataLine line;

    /** Ajusta o humor desejado (0 triste … 1 alegre); a transição é suave (vários segundos). */
    public void setMood(double m) { moodTarget = Math.max(0, Math.min(1, m)); }
    public double mood() { return mood; }
    public void setMuted(boolean m) { muted = m; }
    public boolean isMuted() { return muted; }
    public void toggleMuted() { muted = !muted; }
    public void setPaused(boolean p) { paused = p; }
    /** Transposição da tonalidade (em semitons) — cada fase usa uma tônica diferente. */
    public void setKeyOffset(int semitones) { keyOffset = semitones; }

    /** Tensão por falta de oxigênio (0 a 1): abafa a música e liga o batimento cardíaco. */
    public void setTension(double t) { tension = Math.max(0, Math.min(1, t)); }

    /** Som curto de coleta de célula de energia (dois bleeps elétricos). */
    public void sfxPickup() { synchronized (voices) { addBeep(1318, 0.07, 0.07, 0); addBeep(1976, 0.07, 0.10, 0.07); addBell(84, 0.10, 1.0); } }
    /** Cilindro de oxigênio: sopro de ar e nota suave. */
    public void sfxOxygen() { synchronized (voices) { addHiss(0.10, 0.5, 0); addBell(67, 0.14, 1.6); } }
    /** Entrega ao núcleo: carga de energia subindo e acorde. */
    public void sfxDeliver() {
        synchronized (voices) {
            voices.add(new Sweep(90, 1100, 0.9, 0.12));
            addBell(60, 0.2, 2.4); addBell(64, 0.2, 2.4); addBell(67, 0.2, 2.4); addBell(72, 0.2, 3.0);
        }
    }
    /** Painel de energia acionado: varredura de energia subindo e acorde aberto. */
    public void sfxPower() {
        synchronized (voices) {
            voices.add(new Sweep(60, 900, 1.3, 0.16));
            addBellDelayed(69, 0.16, 2.6, 0.9); addBellDelayed(76, 0.14, 2.8, 1.0);
        }
    }
    /** Brecha selada: chiado que se fecha e batida surda. */
    public void sfxSeal() { synchronized (voices) { addHiss(0.16, 0.7, 0); addKick(0.35); addBellDelayed(55, 0.12, 1.4, 0.25); } }
    /** Eclusa pressurizando e abrindo. */
    public void sfxAirlock() { synchronized (voices) { addHiss(0.13, 1.1, 0); addBeep(880, 0.06, 0.12, 0.05); addBeep(660, 0.06, 0.12, 0.25); } }
    /** Alarme de oxigênio baixo (bipes duplos). */
    public void sfxAlarm() { synchronized (voices) { for (int i = 0; i < 3; i++) { addBeep(740, 0.09, 0.14, i * 0.32); addBeep(740, 0.09, 0.14, i * 0.32 + 0.17); } } }
    /** Tripulante reanimado: arpejo ascendente de alívio. */
    public void sfxRescue() {
        synchronized (voices) {
            addBeep(880, 0.07, 0.08, 0); addBeep(1175, 0.07, 0.08, 0.09); addBeep(1568, 0.08, 0.14, 0.18);
            addBell(79, 0.16, 1.8); addBellDelayed(84, 0.14, 2.0, 0.2);
        }
    }
    /** Choque de drone: estalo elétrico descendente. */
    public void sfxZap() { synchronized (voices) { voices.add(new Sweep(2600, 90, 0.35, 0.14)); addHiss(0.16, 0.3, 0); addKick(0.3); } }
    /** Início de uma fala (JEFLI ou tripulante): dois bleeps suaves de "voz" eletrônica. */
    public void sfxTalk() { synchronized (voices) { addBeep(1046, 0.035, 0.04, 0); addBeep(1397, 0.035, 0.04, 0.07); } }
    /** Reinício por falta de ar: tom descendente. */
    public void sfxRespawn() { synchronized (voices) { voices.add(new Sweep(700, 55, 1.0, 0.16)); addHiss(0.10, 0.8, 0.2); } }
    /** Fanfarra de fase concluída. */
    public void sfxLevelDone() {
        synchronized (voices) {
            int[] n = {72, 76, 79, 84};
            for (int i = 0; i < n.length; i++) addBellDelayed(n[i], 0.22, 2.6, i * 0.14);
        }
    }

    // ------------------------------------------------------------------ ciclo de vida
    /** Abre a saída de áudio e começa a tocar. Retorna false (sem exceção) se não houver áudio. */
    public boolean start() {
        if (running) return true;
        try {
            AudioFormat fmt = new AudioFormat(SAMPLE_RATE, 16, 2, true, false);
            line = AudioSystem.getSourceDataLine(fmt);
            line.open(fmt, SAMPLE_RATE / 4 * 4);   // ~250 ms de buffer
            line.start();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            line = null;
            return false;
        }
        running = true;
        thread = new Thread(this::loop, "musica-estacao");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        thread.start();
        return true;
    }

    private void loop() {
        final int frames = 1024;
        float[] mix = new float[frames * 2];
        byte[] out = new byte[frames * 4];
        while (running) {
            render(mix, frames);
            for (int i = 0; i < frames * 2; i++) {
                int v = (int) Math.max(-32768, Math.min(32767, Math.round(mix[i] * 32767)));
                out[i * 2] = (byte) v;
                out[i * 2 + 1] = (byte) (v >> 8);
            }
            line.write(out, 0, out.length);
        }
    }

    @Override
    public void close() {
        running = false;
        if (thread != null) {
            try { thread.join(400); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        }
        if (line != null) {
            line.stop();
            line.close();
            line = null;
        }
    }

    // ------------------------------------------------------------------ síntese
    /** Gera {@code frames} amostras estéreo intercaladas (L,R) em [-1, 1]. */
    public synchronized void render(float[] out, int frames) {
        double dt = 1.0 / SAMPLE_RATE;
        double tgt = moodTarget;
        double gainTarget = (muted ? 0.0 : (paused ? 0.35 : 1.0));
        for (int i = 0; i < frames; i++) {
            // suavizações (constante de tempo ~3 s para o humor, ~0.4 s para volume)
            mood += (tgt - mood) * (dt / 3.0);
            masterGain += (gainTarget - masterGain) * (dt / 0.4);
            double m = mood;

            // andamento e pulso
            double targetBpm = 64 + 56 * m;
            bpm += (targetBpm - bpm) * (dt / 2.0);
            beatPos += bpm / 60.0 * dt;
            long beat = (long) Math.floor(beatPos);
            if (beat != lastBeat) {
                lastBeat = beat;
                onBeat(beat);
            }
            double beatFrac = beatPos - beat;
            double secPerBeat = 60.0 / bpm;

            double l = 0, r = 0;
            double rootMidi = 45 + keyOffset;          // lá 2 (A2) como referência

            int[] chord = progression[(int) (Math.floorMod(bar, 4))];

            // ---- pad (acorde sustentado, com portamento curto entre acordes) --------
            padLfo += dt * (0.18 + 0.1 * m);
            double bright = 0.15 + 0.85 * m;           // quanto de harmônicos
            double glide = 1 - Math.exp(-dt / 0.06);
            double pad = 0;
            for (int k = 0; k < 3; k++) {
                double target = midiToHz(rootMidi + 12 + chord[k]);
                padFreq[k] = padFreq[k] == 0 ? target : padFreq[k] + (target - padFreq[k]) * glide;
                double vib = 1 + 0.0035 * (1 - m) * Math.sin(TWO_PI * (padLfo * 5.1 + k));
                padPh[k] += TWO_PI * padFreq[k] * vib * dt;
                padPh2[k] += TWO_PI * padFreq[k] * 1.004 * vib * dt;
                double ph = padPh[k];
                pad += Math.sin(ph) + 0.6 * Math.sin(padPh2[k])
                     + 0.5 * bright * Math.sin(2 * ph) + 0.22 * bright * bright * Math.sin(3 * ph)
                     + 0.28 * m * Math.sin(2 * padPh2[k]);
            }
            pad *= (0.06 + 0.018 * (1 - m)) * (0.8 + 0.2 * Math.sin(TWO_PI * padLfo * 0.5));
            l += pad * 0.9; r += pad;

            // ---- baixo ---------------------------------------------------------------
            double bassTarget = midiToHz(rootMidi - 12 + chord[0]);
            bassFreq = bassFreq == 0 ? bassTarget : bassFreq + (bassTarget - bassFreq) * glide;
            bassPh += TWO_PI * bassFreq * dt;
            double barPhase = (beatPos / 4.0) % 1.0;
            double bassEnv;
            if (m < 0.45) {
                bassEnv = Math.min(1, barPhase * 8) * (1 - 0.35 * barPhase);   // nota longa
            } else {
                double eighth = (beatPos * 2) % 1.0;                          // oitavos
                bassEnv = Math.exp(-eighth * 4.0);
            }
            double bass = (0.5 * Math.sin(bassPh) + 0.2 * Math.sin(bassPh * 2)) * bassEnv * (0.16 + 0.04 * m);
            l += bass; r += bass;

            // ---- zumbido do reator e ventilação (somem quando a estação é religada) ---
            double wMix = Math.max(0, 1 - m * 1.6);
            if (wMix > 0.001) {
                double n = rnd.nextDouble() * 2 - 1;
                windLp1 += (n - windLp1) * 0.02;
                windLp2 += (windLp1 - windLp2) * 0.08;
                gustPh += dt * 0.11;
                double gust = 0.55 + 0.45 * Math.sin(TWO_PI * gustPh + 1.3 * Math.sin(TWO_PI * gustPh * 0.33));
                double w = windLp2 * 1.1 * gust * wMix;                       // ventilação
                humPh += TWO_PI * 55.0 * dt;
                double hum = (0.6 * Math.sin(humPh) + 0.25 * Math.sin(humPh * 2.003) + 0.1 * Math.sin(humPh * 3.01))
                        * (0.8 + 0.2 * Math.sin(TWO_PI * 0.13 * gustPh * 9)) * 0.06 * wMix;   // zumbido grave
                l += w + hum; r += w * 0.8 + hum;
            }

            // ---- vozes agendadas (arpejo, melodia, pássaros, percussão, sfx) --------
            synchronized (voices) {
                for (int v = voices.size() - 1; v >= 0; v--) {
                    Voice vo = voices.get(v);
                    if (vo.delay > 0) { vo.delay -= dt; continue; }
                    double s = vo.next(dt);
                    l += s * vo.panL; r += s * vo.panR;
                    if (vo.done()) voices.remove(v);
                }
            }
            // ---- reverb (mais "ar" quando triste) -----------------------------------
            double wet = 0.20 + 0.22 * (1 - m);
            double rv = reverb.process((l + r) * 0.5);
            l = l * (1 - wet * 0.5) + rv * wet;
            r = r * (1 - wet * 0.5) + rv * wet * 0.97;

            // ---- mestre: ganho, filtro passa-baixa mais fechado quando triste -------
            tensionSmooth += (tension - tensionSmooth) * (dt / 0.8);
            double cut = (0.10 + 0.85 * m) * (1 - 0.55 * tensionSmooth);
            double lpMix = Math.min(0.95, 0.88 - 0.78 * m + 0.4 * tensionSmooth);   // apagado = abafado; religado = aberto
            lpL += (l - lpL) * cut;
            lpR += (r - lpR) * cut;
            double ml = (lpL * lpMix + l * (1 - lpMix)) * masterGain;
            double mr = (lpR * lpMix + r * (1 - lpMix)) * masterGain;
            // saturação suave para nunca estourar
            out[2 * i] = (float) Math.tanh(ml * 1.3);
            out[2 * i + 1] = (float) Math.tanh(mr * 1.3);
        }
    }

    /** Chamado a cada batida; decide acordes e notas conforme o humor. */
    private void onBeat(long beat) {
        double m = mood;
        int beatInBar = (int) Math.floorMod(beat, 4);
        if (beatInBar == 0) {
            bar++;
            // escolhe a progressão ao começar o compasso (mudança harmônica só na barra)
            progression = m < 0.28 ? SAD : (m < 0.62 ? HOPE : JOY);
        }
        int[] chord = progression[Math.floorMod(bar, 4)];
        double rootMidi = 45 + keyOffset;
        double dur = 60.0 / bpm;

        // arpejo: esparso e grave quando triste; contínuo e agudo quando alegre
        boolean arpHit;
        double arpOct;
        if (m < 0.3) { arpHit = (beatInBar % 2 == 0); arpOct = 12; }
        else if (m < 0.65) { arpHit = true; arpOct = 24; }
        else { arpHit = true; arpOct = 24; }
        synchronized (voices) {
            if (arpHit && m > 0.04) {
                int idx = Math.floorMod((int) beat, chord.length);
                addPluck(rootMidi + arpOct + chord[idx], 0.10 + 0.07 * m, dur * (2.2 - 1.0 * m), 0);
            } else if (arpHit) {
                addPluck(rootMidi + 24 + chord[Math.floorMod((int) beat, chord.length)], 0.07, dur * 3.0, 0);
            }
            if (m >= 0.3) {   // segundo arpejo no contratempo
                int idx2 = Math.floorMod((int) beat + 1, chord.length);
                addPluck(rootMidi + 24 + chord[idx2] + (m > 0.7 ? 12 : 0), 0.07 * m, dur * 1.2, dur * 0.5);
            }
            // melodia pentatônica a partir de humor médio
            if (m >= 0.45 && (beatInBar == 0 || beatInBar == 2 || (m > 0.8 && rnd.nextDouble() < 0.5))) {
                int p = PENTA[rnd.nextInt(PENTA.length)];
                addPluck(rootMidi + 12 + p + 12, 0.11 * (m - 0.3), dur * 1.6, rnd.nextDouble() < 0.4 ? dur * 0.5 : 0);
            }
            // melodia triste: nota solitária e lenta
            if (m < 0.45 && beatInBar == 0 && rnd.nextDouble() < 0.7) {
                int[] sadPent = {0, 3, 7, 10, 12};
                int p = sadPent[rnd.nextInt(sadPent.length)];
                addSoft(rootMidi + 24 + p, 0.09 * (1 - m), dur * 3.5);
            }
            // percussão: bumbo a cada tempo quando a estação está viva (synthwave) e chimbal leve
            if (m > 0.5) {
                if (m > 0.75 || beatInBar == 0) addKick(0.28 * (m - 0.35));
                addShaker(0.032 * m, dur * 0.5);
                if (m > 0.72) addShaker(0.022 * m, dur * 0.5 + dur * 0.5);
            }
            // sonar: ping espaçado e agudo enquanto a estação está apagada
            if (m < 0.35 && beatInBar == 0 && (bar % 2 == 0)) {
                addBell(rootMidi + 48 + chord[2], 0.05 * (1 - m), 3.6);
            }
            // bleeps de dados quando a estação volta à vida
            if (m > 0.62 && rnd.nextDouble() < (m - 0.55) * 0.55) {
                addBlip(0.05 + 0.04 * (m - 0.6), rnd.nextDouble() * dur);
            }
            // batimento cardíaco quando falta oxigênio
            if (tension > 0.25) {
                double hb = 0.10 + 0.30 * tension;
                addKickDelayed(hb, 0);
                addKickDelayed(hb * 0.7, dur * 0.28);
            }
        }
    }

    // ------------------------------------------------------------------ fábrica de vozes
    private void addPluck(double midi, double amp, double decay, double delay) {
        double pan = 0.5 + (rnd.nextDouble() - 0.5) * 0.5;
        voices.add(new Pluck(midiToHz(midi), amp, decay, delay, pan, mood));
    }
    private void addSoft(double midi, double amp, double len) {
        voices.add(new Soft(midiToHz(midi), amp, len, 0.5 + (rnd.nextDouble() - 0.5) * 0.3));
    }
    private void addBell(double midi, double amp, double decay) { addBellDelayed(midi, amp, decay, 0); }
    private void addBellDelayed(double midi, double amp, double decay, double delay) {
        Bell b = new Bell(midiToHz(midi), amp, decay);
        b.delay = delay;
        voices.add(b);
    }
    private void addKick(double amp) { voices.add(new Kick(amp)); }
    private void addShaker(double amp, double delay) {
        Shaker s = new Shaker(amp, rnd);
        s.delay = delay;
        voices.add(s);
    }
    private void addBlip(double amp, double delay) {
        Blip b = new Blip(amp, 1800 + rnd.nextDouble() * 2200, rnd.nextBoolean());
        b.delay = delay;
        voices.add(b);
    }
    private void addBeep(double hz, double amp, double len, double delay) {
        Beep b = new Beep(hz, amp, len);
        b.delay = delay;
        voices.add(b);
    }
    private void addHiss(double amp, double len, double delay) {
        Hiss h = new Hiss(amp, len, rnd);
        h.delay = delay;
        voices.add(h);
    }
    private void addKickDelayed(double amp, double delay) {
        Kick k = new Kick(amp);
        k.delay = delay;
        voices.add(k);
    }

    static double midiToHz(double midi) { return 440.0 * Math.pow(2.0, (midi - 69.0) / 12.0); }

    // ------------------------------------------------------------------ vozes
    private abstract static class Voice {
        double delay;
        double panL = 0.7, panR = 0.7;
        double age;
        abstract double next(double dt);
        abstract boolean done();
        void pan(double p) { panL = Math.cos(p * Math.PI / 2) * 1.0; panR = Math.sin(p * Math.PI / 2) * 1.0; }
    }

    /** Nota dedilhada (harpa/kalimba): ataque instantâneo, decaimento exponencial. */
    private static final class Pluck extends Voice {
        final double hz, amp, decay, h2, h3;
        double ph;
        Pluck(double hz, double amp, double decay, double delay, double pan, double mood) {
            this.hz = hz; this.amp = amp; this.decay = Math.max(0.15, decay); this.delay = delay; pan(pan);
            this.h2 = 0.18 + 0.75 * mood;      // mais harmônicos = timbre mais brilhante quando alegre
            this.h3 = 0.04 + 0.45 * mood;
        }
        @Override double next(double dt) {
            age += dt;
            ph += TWO_PI * hz * dt;
            double env = Math.exp(-age / (decay * 0.45)) * Math.min(1, age * 400);
            double s = Math.sin(ph) + h2 * Math.sin(ph * 2) * Math.exp(-age * 4) + h3 * Math.sin(ph * 3.01) * Math.exp(-age * 7);
            return s * env * amp;
        }
        @Override boolean done() { return age > decay * 2.2; }
    }

    /** Nota longa e suave com vibrato leve (melodia triste). */
    private static final class Soft extends Voice {
        final double hz, amp, len;
        double ph;
        Soft(double hz, double amp, double len, double pan) { this.hz = hz; this.amp = amp; this.len = len; pan(pan); }
        @Override double next(double dt) {
            age += dt;
            double vib = 1 + 0.004 * Math.sin(TWO_PI * 5.2 * age) * Math.min(1, age);
            ph += TWO_PI * hz * vib * dt;
            double env = Math.min(1, age / 0.35) * Math.exp(-Math.max(0, age - len * 0.4) / (len * 0.35));
            return (Math.sin(ph) + 0.25 * Math.sin(ph * 2)) * env * amp;
        }
        @Override boolean done() { return age > len * 1.6; }
    }

    private static final class Bell extends Voice {
        final double hz, amp, decay;
        double ph1, ph2;
        Bell(double hz, double amp, double decay) { this.hz = hz; this.amp = amp; this.decay = decay; pan(0.5); }
        @Override double next(double dt) {
            age += dt;
            ph1 += TWO_PI * hz * dt;
            ph2 += TWO_PI * hz * 2.76 * dt;
            double env = Math.exp(-age * 3.2 / decay) * Math.min(1, age * 600);
            return (Math.sin(ph1) + 0.3 * Math.sin(ph2) * Math.exp(-age * 6)) * env * amp;
        }
        @Override boolean done() { return age > decay * 1.8; }
    }

    private static final class Kick extends Voice {
        final double amp;
        double ph;
        Kick(double amp) { this.amp = amp; pan(0.5); }
        @Override double next(double dt) {
            age += dt;
            double f = 48 + 90 * Math.exp(-age * 28);
            ph += TWO_PI * f * dt;
            return Math.sin(ph) * Math.exp(-age * 9) * amp;
        }
        @Override boolean done() { return age > 0.45; }
    }

    private static final class Shaker extends Voice {
        final double amp;
        final Random rnd;
        double hp;
        Shaker(double amp, Random rnd) { this.amp = amp; this.rnd = rnd; pan(0.35 + rnd.nextDouble() * 0.3); }
        @Override double next(double dt) {
            age += dt;
            double n = rnd.nextDouble() * 2 - 1;
            double high = n - hp;
            hp += (n - hp) * 0.35;
            return high * Math.exp(-age * 48) * amp;
        }
        @Override boolean done() { return age > 0.14; }
    }

    /** Bleep de dados: apito eletrônico curto com glissando e trinado rápido (onda quase quadrada). */
    private static final class Blip extends Voice {
        final double base, amp;
        final boolean rising;
        double ph;
        Blip(double amp, double base, boolean rising) { this.amp = amp; this.base = base; this.rising = rising; pan(0.2 + Math.random() * 0.6); }
        @Override double next(double dt) {
            age += dt;
            double p = Math.min(1, age / 0.16);
            double step = Math.floor(age * 28) % 3;                       // arpejo de 3 degraus
            double f = base * (rising ? 0.8 + 0.5 * p : 1.3 - 0.5 * p) * (1 + 0.12 * step);
            ph += TWO_PI * f * dt;
            double env = Math.min(1, age * 300) * Math.exp(-age * 9);
            double sq = Math.tanh(3.0 * Math.sin(ph));                     // quadrada suavizada
            return age > 0.24 ? 0 : sq * env * amp;
        }
        @Override boolean done() { return age > 0.26; }
    }

    /** Bipe curto (alarmes, terminais). */
    private static final class Beep extends Voice {
        final double hz, amp, len;
        double ph;
        Beep(double hz, double amp, double len) { this.hz = hz; this.amp = amp; this.len = len; pan(0.5); }
        @Override double next(double dt) {
            age += dt;
            ph += TWO_PI * hz * dt;
            double env = Math.min(1, age * 500) * (age < len ? 1 : Math.exp(-(age - len) * 60));
            return Math.tanh(2.0 * Math.sin(ph)) * env * amp;
        }
        @Override boolean done() { return age > len + 0.1; }
    }

    /** Chiado de ar (eclusa, brecha): ruído filtrado com envelope. */
    private static final class Hiss extends Voice {
        final double amp, len;
        final Random rnd;
        double lp, hp;
        Hiss(double amp, double len, Random rnd) { this.amp = amp; this.len = len; this.rnd = rnd; pan(0.5); }
        @Override double next(double dt) {
            age += dt;
            double n = rnd.nextDouble() * 2 - 1;
            lp += (n - lp) * 0.5;
            hp += (lp - hp) * 0.04;
            double band = lp - hp;
            double env = Math.min(1, age * 40) * Math.exp(-age * 3.0 / len);
            return band * env * amp * 2.2;
        }
        @Override boolean done() { return age > len * 1.6; }
    }

    /** Varredura de energia (sobe ou desce de frequência), com leve distorção. */
    private static final class Sweep extends Voice {
        final double f0, f1, len, amp;
        double ph;
        Sweep(double f0, double f1, double len, double amp) { this.f0 = f0; this.f1 = f1; this.len = len; this.amp = amp; pan(0.5); }
        @Override double next(double dt) {
            age += dt;
            double p = Math.min(1, age / len);
            double f = f0 * Math.pow(f1 / f0, p);
            ph += TWO_PI * f * dt;
            double env = Math.sin(Math.PI * Math.min(1, age / len) * 0.5 + 0.0) * Math.exp(-Math.max(0, age - len * 0.7) * 5);
            return (Math.tanh(1.8 * Math.sin(ph)) * 0.7 + 0.3 * Math.sin(ph * 2)) * env * amp;
        }
        @Override boolean done() { return age > len + 0.6; }
    }

    // ------------------------------------------------------------------ reverb (Schroeder)
    private static final class Reverb {
        private final float[][] comb = {new float[1687], new float[1601], new float[2053], new float[2251]};
        private final int[] ci = new int[4];
        private final float[][] ap = {new float[556], new float[441]};
        private final int[] ai = new int[2];
        private final double[] damp = new double[4];

        double process(double in) {
            double sum = 0;
            for (int c = 0; c < comb.length; c++) {
                float[] b = comb[c];
                double y = b[ci[c]];
                damp[c] += (y - damp[c]) * 0.35;
                b[ci[c]] = (float) (in + damp[c] * 0.82);
                ci[c] = (ci[c] + 1) % b.length;
                sum += y;
            }
            double x = sum * 0.25;
            for (int a = 0; a < ap.length; a++) {
                float[] b = ap[a];
                double y = b[ai[a]];
                double z = x + y * 0.5;
                b[ai[a]] = (float) z;
                x = y - z * 0.5;
                ai[a] = (ai[a] + 1) % b.length;
            }
            return x;
        }
    }
}
