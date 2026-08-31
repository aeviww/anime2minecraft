package dev.mashiro.yozora.render;

import java.util.HashMap;
import java.util.Map;

public final class Anim {
	private static final Map<String, float[]> VALUES = new HashMap<>();

	private static long lastMillis = System.currentTimeMillis();
	private static float delta;

	private Anim() {
	}

	public static void beginFrame() {
		long now = System.currentTimeMillis();
		delta = Math.clamp((now - lastMillis) / 1000f, 0f, 0.2f);
		lastMillis = now;
	}

	public static float delta() {
		return delta;
	}

	public static float towards(String key, float target, float speed) {
		float[] holder = VALUES.computeIfAbsent(key, ignored -> new float[]{target});
		float step = Math.clamp(delta * speed, 0f, 1f);
		holder[0] += (target - holder[0]) * step;
		if (Math.abs(target - holder[0]) < 0.002f) {
			holder[0] = target;
		}
		return holder[0];
	}

	public static float value(String key) {
		float[] holder = VALUES.get(key);
		return holder == null ? 0f : holder[0];
	}

	public static void set(String key, float value) {
		VALUES.computeIfAbsent(key, ignored -> new float[]{value})[0] = value;
	}

	public static float ease(float value) {
		float clamped = Math.clamp(value, 0f, 1f);
		return clamped * clamped * (3f - 2f * clamped);
	}

	public static float easeOut(float value) {
		float clamped = Math.clamp(value, 0f, 1f);
		float inverted = 1f - clamped;
		return 1f - inverted * inverted * inverted;
	}

	public static float pulse(long periodMs) {
		long period = Math.max(1L, periodMs);
		double phase = (System.currentTimeMillis() % period) / (double) period * Math.PI * 2.0;
		return (float) ((Math.sin(phase) + 1.0) * 0.5);
	}

	public static float lerp(float from, float to, float ratio) {
		return from + (to - from) * Math.clamp(ratio, 0f, 1f);
	}

	public static int fade(int argb, float alpha) {
		int base = (argb >>> 24) & 0xFF;
		int scaled = Math.round(base * Math.clamp(alpha, 0f, 1f));
		return (argb & 0x00FFFFFF) | (scaled << 24);
	}

	public static int mix(int from, int to, float ratio) {
		float amount = Math.clamp(ratio, 0f, 1f);
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int a = (from >>> shift) & 0xFF;
			int b = (to >>> shift) & 0xFF;
			int value = Math.round(a + (b - a) * amount);
			result |= (value & 0xFF) << shift;
		}
		return result;
	}
}
