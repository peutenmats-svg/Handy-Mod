package de.lightness.handy;

/** G.711 µ-law: halbiert die Datenmenge der Stimme (8 KB/s). */
public final class MuLaw {
    private static final int BIAS = 0x84, CLIP = 32635;

    public static byte encode(int sample) {
        int sign = sample < 0 ? 0x80 : 0;
        int s = Math.min(Math.abs(sample), CLIP) + BIAS;
        int exp = 7;
        for (int mask = 0x4000; (s & mask) == 0 && exp > 0; mask >>= 1) exp--;
        return (byte) ~(sign | (exp << 4) | ((s >> (exp + 3)) & 0x0F));
    }

    public static short decode(byte value) {
        int u = ~value & 0xFF;
        int s = ((((u & 0x0F) << 3) + BIAS) << ((u >> 4) & 7)) - BIAS;
        return (short) ((u & 0x80) != 0 ? -s : s);
    }
}
