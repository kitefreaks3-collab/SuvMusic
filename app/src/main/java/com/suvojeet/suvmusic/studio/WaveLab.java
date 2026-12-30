package com.suvojeet.suvmusic.studio;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.function.IntConsumer;

/**
 * Offline approximation for the user's own PCM WAVs. No model download.
 * The four complementary masks preserve the original stereo sum, up to
 * rounding/clipping. Side information stays in the backing track. Memory is
 * independent of track length. Instances are confined to a single export.
 */
public final class WaveLab {
    public enum Part { BASS, ATTACKS, CENTRE, BACKING }
    private static final int N = 1024, H = N / 2;
    private final double[] real = new double[N], imag = new double[N], window = new double[N];
    private final double[] sine = new double[H], cosine = new double[H], energy = new double[H+1];
    private final double[] previous = new double[H], mid = new double[N], side = new double[N];
    private final int[] reverse = new int[N];

    public WaveLab() {
        for (int i = 0; i < N; i++) {
            reverse[i] = Integer.reverse(i) >>> 22;
            window[i] = Math.sin(Math.PI * (i + .5) / N);
            if (i < H) {
                sine[i] = Math.sin(2 * Math.PI * i / N);
                cosine[i] = Math.cos(2 * Math.PI * i / N);
            }
        }
    }

    private void fft(boolean inverse) {
        for (int i = 0; i < N; i++) {
            int j = reverse[i];
            if (j <= i) continue;
            double t = real[i]; real[i] = real[j]; real[j] = t;
            t = imag[i]; imag[i] = imag[j]; imag[j] = t;
        }
        for (int width = 2; width <= N; width *= 2) {
            int half = width / 2;
            for (int base = 0; base < N; base += width) {
                for (int offset = 0; offset < half; offset++) {
                    int a = base + offset, b = a + half, k = offset * (N / width);
                    double c = cosine[k], s = inverse ? sine[k] : -sine[k];
                    double x = real[b]*c - imag[b]*s;
                    double y = real[b]*s + imag[b]*c;
                    real[b] = real[a] - x; imag[b] = imag[a] - y;
                    real[a] += x; imag[a] += y;
                }
            }
        }
    }

    private void isolate(Part part, int rate) {
        for (int i = 0; i < N; i++) {
            real[i] = mid[i] * window[i]; imag[i] = 0;
        }
        fft(false);
        for (int k = 0; k <= H; k++) {
            double f = (double) k * rate / N;
            double mag = Math.sqrt(real[k]*real[k] + imag[k]*imag[k]);
            double old = energy[k];
            energy[k] = old * .75 + mag * .25;
            double low = Math.min(1, Math.max(0, (215 - f) / 100));
            double attack = Math.max(0, Math.min(1, (mag - 1.6 * old) / (mag + 1)));
            double percussive = (1 - low) * attack;
            double vocal = (1 - low - percussive) * Math.min(1, Math.max(0, (7200 - f) / 2200));
            double mask;
            switch (part) {
                case BASS: mask = low; break;
                case ATTACKS: mask = percussive; break;
                case CENTRE: mask = vocal; break;
                default: mask = 1 - low - percussive - vocal;
            }
            real[k] *= mask; imag[k] *= mask;
            if (k > 0 && k < H) { real[N-k] = real[k]; imag[N-k] = -imag[k]; }
        }
        fft(true);
    }

    private static short clip(double sample) {
        return (short) Math.max(-32768, Math.min(32767, Math.round(sample)));
    }

    private static int leInt(DataInputStream in) throws IOException {
        return Integer.reverseBytes(in.readInt());
    }

    private static int leShort(DataInputStream in) throws IOException {
        return Short.reverseBytes(in.readShort()) & 0xffff;
    }

    private static void skip(DataInputStream in, int count) throws IOException {
        while (count > 0) {
            int n = in.skipBytes(count);
            if (n == 0) throw new IOException("Incomplete WAV header");
            count -= n;
        }
    }

    /** Streams one selected part. Caller owns both streams. Progress may throw on cancellation. */
    public void export(InputStream source, OutputStream dest, Part part, IntConsumer progress) throws IOException {
        DataInputStream in = new DataInputStream(source);
        if (in.readInt() != 0x52494646) throw new IOException("Expected RIFF");
        leInt(in);
        if (in.readInt() != 0x57415645) throw new IOException("Expected WAVE");
        int rate = 0, bytes = 0;
        for (int chunks = 0; chunks < 64; chunks++) {
            int kind = in.readInt(), size = leInt(in);
            if (size < 0) throw new IOException("Invalid chunk");
            if (kind == 0x64617461) { bytes = size; break; }
            if (size > 4194304) throw new IOException("Excessive metadata");
            if (kind == 0x666d7420) {
                if (size < 16 || leShort(in) != 1 || leShort(in) != 2) throw new IOException("PCM stereo required");
                rate = leInt(in);
                leInt(in);
                if (leShort(in) != 4 || leShort(in) != 16) throw new IOException("16-bit required");
                size -= 16;
            }
            skip(in, size + size % 2);
        }
        if (rate < 8000 || rate > 96000 || bytes <= 0 || bytes % 4 != 0 || bytes > 256 * 1024 * 1024)
            throw new IOException("Unsupported WAV length or rate");
        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(0x46464952).putInt(bytes + 36).putInt(0x45564157).putInt(0x20746d66).putInt(16)
            .putShort((short)1).putShort((short)2).putInt(rate).putInt(rate * 4).putShort((short)4)
            .putShort((short)16).putInt(0x61746164).putInt(bytes);
        dest.write(header.array());
        Arrays.fill(previous, 0); Arrays.fill(mid, 0); Arrays.fill(side, 0); Arrays.fill(energy, 0);
        ByteBuffer buffer = ByteBuffer.allocate(H * 4).order(ByteOrder.LITTLE_ENDIAN);
        int frames = bytes / 4;
        for (int pos = 0; pos < frames + H; pos += H) {
            System.arraycopy(mid, H, mid, 0, H);
            System.arraycopy(side, H, side, 0, H);
            int count = Math.max(0, Math.min(frames - pos, H));
            in.readFully(buffer.array(), 0, count * 4);
            for (int i = 0; i < H; i++) {
                int l = i < count ? buffer.getShort(i * 4) : 0;
                int r = i < count ? buffer.getShort(i * 4 + 2) : 0;
                mid[H+i] = .5 * (l+r); side[H+i] = .5 * (l-r);
            }
            isolate(part, rate);
            for (int i = 0; i < H; i++) {
                double centre = previous[i] + real[i] * window[i] / N;
                previous[i] = real[H+i] * window[H+i] / N;
                double width = part == Part.BACKING ? side[i] : 0;
                buffer.putShort(i*4, clip(centre + width));
                buffer.putShort(i*4+2, clip(centre - width));
            }
            if (pos > 0) dest.write(buffer.array(), 0, Math.min(frames - pos + H, H) * 4);
            if (pos % (H * 64) == 0) progress.accept((int)Math.min(99, 100L * pos / frames));
        }
        progress.accept(100);
    }
}
