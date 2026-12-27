package de.lightness.handy.client;

import de.lightness.handy.MuLaw;
import de.lightness.handy.Net;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Mikrofon und Lautsprecher. Das Mikrofon ist nur während eines Anrufs an. */
final class Voice {
    private static final AudioFormat FORMAT = new AudioFormat(8000, 16, 1, true, false);
    private static volatile boolean running;
    private static volatile BlockingQueue<byte[]> incoming;
    static volatile boolean muted;
    static volatile String error = "";

    static void start() {
        stop();
        running = true;
        muted = false;
        error = "";
        BlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(10);
        incoming = queue;
        thread("handy-mikro", () -> record(queue));
        thread("handy-ton", () -> play(queue));
    }

    static void stop() {
        running = false;
        incoming = null; // alte Threads merken das und hören auf
    }

    static void receive(byte[] data) {
        BlockingQueue<byte[]> q = incoming;
        if (q != null && !q.offer(data)) {
            q.poll();
            q.offer(data);
        }
    }

    private static void thread(String name, Runnable r) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
    }

    private static void record(BlockingQueue<byte[]> session) {
        try (TargetDataLine mic = AudioSystem.getTargetDataLine(FORMAT)) {
            mic.open(FORMAT, Net.VOICE_BYTES * 8);
            mic.start();
            byte[] pcm = new byte[Net.VOICE_BYTES * 2];
            while (running && incoming == session) {
                if (mic.read(pcm, 0, pcm.length) < pcm.length || muted) continue;
                byte[] out = new byte[Net.VOICE_BYTES];
                for (int i = 0; i < out.length; i++) {
                    out[i] = MuLaw.encode((short) ((pcm[2 * i] & 0xFF) | (pcm[2 * i + 1] << 8)));
                }
                Minecraft.getInstance().execute(() -> {
                    if (incoming == session && ClientPlayNetworking.canSend(Net.VoiceUp.TYPE)) {
                        ClientPlayNetworking.send(new Net.VoiceUp(out));
                    }
                });
            }
        } catch (Exception e) {
            error = "Mikrofon nicht gefunden";
        }
    }

    private static void play(BlockingQueue<byte[]> session) {
        try (SourceDataLine speaker = AudioSystem.getSourceDataLine(FORMAT)) {
            speaker.open(FORMAT, Net.VOICE_BYTES * 8);
            speaker.start();
            while (running && incoming == session) {
                byte[] data = session.poll(100, TimeUnit.MILLISECONDS);
                if (data == null) continue;
                byte[] pcm = new byte[data.length * 2];
                for (int i = 0; i < data.length; i++) {
                    short s = MuLaw.decode(data[i]);
                    pcm[2 * i] = (byte) s;
                    pcm[2 * i + 1] = (byte) (s >> 8);
                }
                speaker.write(pcm, 0, pcm.length);
            }
        } catch (Exception e) {
            error = "Kein Lautsprecher gefunden";
        }
    }
}
