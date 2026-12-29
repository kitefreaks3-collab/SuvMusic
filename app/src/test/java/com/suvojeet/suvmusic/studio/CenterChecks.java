package com.suvojeet.suvmusic.studio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public class CenterChecks {
    private static byte[] signal(int hz, int phase) {
        ByteBuffer b = ByteBuffer.allocate(4800 * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 4800; i++) {
            short s = (short) (Math.sin(2 * Math.PI * hz * i / 48000) * 12000);
            b.putShort(s).putShort((short) (s * phase));
        }
        return b.array();
    }
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError();
    }
    private static double process(int hz, int phase, int channels, int amount) {
        byte[] original = signal(hz, phase);
        ByteBuffer buf = ByteBuffer.wrap(original.clone()).order(ByteOrder.LITTLE_ENDIAN);
        new CenterReducer().process(buf, channels, 48000, amount);
        check(buf.position() == 0 && buf.limit() == original.length);
        if (channels == 1 || phase == -1 || amount == 0) check(Arrays.equals(buf.array(), original));
        double energy = 0;
        for (int i = 2400; i < 4800; i++) {
            int sample = buf.getShort(i * 4);
            energy += sample * sample;
        }
        return energy;
    }
    public static void main(String[] args) {
        double reference = process(1000, 1, 2, 0);
        check(process(1000, 1, 2, 100) < reference * .1);
        check(process(40, 1, 2, 100) > reference * .8);
        process(1000, -1, 2, 100);
        process(1000, 1, 1, 100);
        System.out.println("Karaoke: bypass, buffer bounds, centre, bass, sides, mono passed");
    }
}
