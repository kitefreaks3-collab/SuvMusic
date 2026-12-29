package com.suvojeet.suvmusic.studio;

import java.nio.ByteBuffer;

/**
 * Mid/side karaoke effect for interleaved PCM16 stereo. Reduce centre-panned
 * content in the vocal band, keeping bass and side information. This also
 * affects centred instruments. Call only from the audio thread.
 */
public final class CenterReducer {
    private float bass, top, gain;
    private float lowAlpha, highAlpha, step;
    private int lastRate;

    public void reset() {
        bass = top = gain = 0;
    }

    private static short saturate(float value) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(value)));
    }

    public void process(ByteBuffer pcm, int channels, int rate, int percent) {
        if (channels != 2 || rate < 8000 || (percent <= 0 && gain == 0)) {
            reset();
            return;
        }
        if (rate != lastRate) {
            reset();
            lowAlpha = (float) -Math.expm1(-2 * Math.PI * 140 / rate);
            highAlpha = (float) -Math.expm1(-2 * Math.PI * 6800 / rate);
            step = 100f / rate; // Full gain ramp in 10 ms to avoid clicks.
            lastRate = rate;
        }
        float target = Math.max(0, Math.min(100, percent)) * 0.01f;
        for (int i = pcm.position(); i <= pcm.limit() - 4; i += 4) {
            int l = pcm.getShort(i), r = pcm.getShort(i + 2);
            float mid = (l + r) * 0.5f;
            bass += (mid - bass) * lowAlpha;
            top += (mid - top) * highAlpha;
            gain += Math.max(-step, Math.min(step, target - gain));
            float cut = (top - bass) * gain;
            pcm.putShort(i, saturate(l - cut));
            pcm.putShort(i + 2, saturate(r - cut));
        }
    }
}
