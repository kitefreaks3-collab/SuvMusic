package com.suvojeet.suvmusic.studio;

import java.io.*;
import java.nio.*;
import java.util.Arrays;

public class WaveChecks {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    private static byte[] sample(int frames, int frequency, int phase) throws IOException {
        byte[] data = new byte[44 + frames * 4];
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes("US-ASCII")).putInt(data.length - 8).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16)
            .putShort((short)1).putShort((short)2).putInt(48000).putInt(192000)
            .putShort((short)4).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(frames*4);
        for (int i = 0; i < frames; i++) {
            short value = (short) (Math.sin(2 * Math.PI * frequency * i / 48000) * 8000);
            b.putShort(value).putShort((short)(value * phase));
        }
        return data;
    }
    private static ByteBuffer export(byte[] input, WaveLab.Part part) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int[] last = {0};
        new WaveLab().export(new ByteArrayInputStream(input), out, part, n -> {
            check(n >= last[0] && n <= 100);
            last[0] = n;
        });
        check(out.size() == input.length && last[0] == 100);
        check(Arrays.equals(Arrays.copyOf(input, 44), Arrays.copyOf(out.toByteArray(), 44)));
        return ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static void verify(int frames, int hz, int phase, WaveLab.Part expected) throws IOException {
        byte[] wav = sample(frames, hz, phase);
        ByteBuffer input = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer[] outputs = new ByteBuffer[4];
        for (WaveLab.Part p : WaveLab.Part.values()) outputs[p.ordinal()] = export(wav, p);
        double e = 0, ref = 0;
        for (int i = 44; i < wav.length; i+=2) {
            int total = 0;
            for (ByteBuffer part : outputs) total += part.getShort(i);
            check(Math.abs(total - input.getShort(i)) <= 2);
            int v = outputs[expected.ordinal()].getShort(i);
            e += v*v;
            ref += input.getShort(i) * input.getShort(i);
        }
        if (frames > 24000) check(e > .8 * ref);
    }
    public static void main(String[] args) throws IOException {
        verify(48013, 1000, 1, WaveLab.Part.CENTRE);
        verify(48000, 50, 1, WaveLab.Part.BASS);
        verify(48000, 1000, -1, WaveLab.Part.BACKING);
        verify(37, 440, 1, WaveLab.Part.CENTRE);
        byte[] ok = sample(500, 400, 1);
        for (byte[] bad : new byte[][] {new byte[60], Arrays.copyOf(ok, 200), ok.clone()}) {
            if (bad.length == ok.length) bad[22] = 1;
            try { export(bad, WaveLab.Part.BASS); throw new AssertionError(); }
            catch (IOException expected) { /* rejected before completion */ }
        }
        System.out.println("WAV: masks, amplitude sum, progress, tail, malformed, truncated and mono checks passed");
    }
}
