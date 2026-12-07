package app.klodik;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** 8-битные звуки, синтезируются на лету (никаких аудиофайлов). */
final class Sfx {
    static boolean on = false;
    private static final int RATE = 22050;
    private static final Map<String, AudioTrack> map = new HashMap<>();
    private static final Random rnd = new Random();
    private static boolean ready;

    static synchronized void init() {
        if (ready) return;
        ready = true;
        try {
            for (int i = 0; i < 5; i++) map.put("blip" + i, track(tone(560 + i * 65, 560 + i * 65, 0.035f, 0.07f, true)));
            map.put("hop", track(tone(330, 880, 0.12f, 0.07f, true)));
            map.put("pop", track(tone(700, 1400, 0.09f, 0.20f, false)));
            map.put("grab", track(tone(900, 420, 0.11f, 0.07f, true)));
            map.put("ouch", track(tone(520, 200, 0.15f, 0.07f, true)));
            map.put("purr", track(purr()));
            for (int i = 0; i < 3; i++) map.put("key" + i, track(clack(1700 + i * 450, 0.018f, 0.16f)));
            map.put("lid", track(clack(900, 0.05f, 0.22f)));
            short[] a = tone(660, 660, 0.07f, 0.18f, false), b = tone(880, 880, 0.07f, 0.18f, false), c = tone(1320, 1320, 0.12f, 0.18f, false);
            short[] t = new short[a.length + b.length + c.length];
            System.arraycopy(a, 0, t, 0, a.length);
            System.arraycopy(b, 0, t, a.length, b.length);
            System.arraycopy(c, 0, t, a.length + b.length, c.length);
            map.put("tada", track(t));
        } catch (Throwable ignored) {
        }
    }

    static void blip() { play("blip" + rnd.nextInt(5)); }
    static void key() { play("key" + rnd.nextInt(3)); }

    static void play(String name) {
        if (!on) return;
        AudioTrack t = map.get(name);
        if (t == null) return;
        try {
            t.stop();
            t.reloadStaticData();
            t.play();
        } catch (Throwable ignored) {
        }
    }

    static void release() {
        for (AudioTrack t : map.values()) try { t.release(); } catch (Throwable ignored) { }
        map.clear();
        ready = false;
    }

    private static AudioTrack track(short[] data) {
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.length * 2)
                .build();
        t.write(data, 0, data.length);
        return t;
    }

    private static short[] tone(float f0, float f1, float dur, float vol, boolean square) {
        int n = (int) (dur * RATE);
        short[] s = new short[n];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n, f = f0 + (f1 - f0) * t;
            ph += 2 * Math.PI * f / RATE;
            double v = Math.sin(ph);
            if (square) v = v >= 0 ? 1 : -1;
            double env = Math.min(1.0, i / (0.004 * RATE)) * Math.min(1.0, (n - i) / (0.02 * RATE));
            s[i] = (short) (v * vol * env * 32767);
        }
        return s;
    }

    private static short[] clack(float f, float dur, float vol) {
        int n = (int) (dur * RATE);
        double[] buf = new double[n];
        Random nr = new Random(42);
        double y1 = 0, y2 = 0, w = 2 * Math.PI * f / RATE, rr = 0.93, c1 = 2 * rr * Math.cos(w), c2 = -rr * rr, peak = 1e-9;
        for (int i = 0; i < n; i++) {
            double x = nr.nextDouble() * 2 - 1, y = x + c1 * y1 + c2 * y2;
            y2 = y1; y1 = y;
            buf[i] = y * Math.exp(-i / (0.15 * n));
            peak = Math.max(peak, Math.abs(buf[i]));
        }
        short[] s = new short[n];
        for (int i = 0; i < n; i++) s[i] = (short) (buf[i] / peak * vol * 32767);
        return s;
    }

    private static short[] purr() {
        int n = (int) (0.45 * RATE);
        short[] s = new short[n];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE, f = 95 + 12 * Math.sin(t * 9);
            ph += 2 * Math.PI * f / RATE;
            double tri = 2 / Math.PI * Math.asin(Math.sin(ph));
            double am = 0.55 + 0.45 * Math.sin(2 * Math.PI * 24 * t);
            double env = Math.min(1.0, i / (0.03 * RATE)) * Math.min(1.0, (n - i) / (0.08 * RATE));
            s[i] = (short) (tri * am * env * 0.30 * 32767);
        }
        return s;
    }
}
