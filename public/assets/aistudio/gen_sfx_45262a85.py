import math
import os
import random
import struct
import wave

SAMPLE_RATE = 48000
TARGET_PEAK = 10 ** (-3.0 / 20.0)  # -3 dB
OUT_DIR = "sovereign_sfx_wav"


def env_adsr(t: float, dur: float, a: float, d: float, s: float, r: float) -> float:
    if t < a:
        return t / max(a, 1e-6)
    if t < a + d:
        return 1.0 - (1.0 - s) * ((t - a) / max(d, 1e-6))
    if t < dur - r:
        return s
    return max(0.0, (dur - t) / max(r, 1e-6))


def render_samples(kind: str, var_idx: int, dur_ms: int) -> list[float]:
    rng = random.Random(hash((kind, var_idx)) & 0xFFFFFFFF)
    n = int(SAMPLE_RATE * dur_ms / 1000.0)
    out = [0.0] * n
    detune = rng.uniform(-0.025, 0.025)
    lp_state = 0.0
    phase1 = rng.uniform(0, 2 * math.pi)
    phase2 = rng.uniform(0, 2 * math.pi)

    for i in range(n):
        t = i / SAMPLE_RATE
        dur = dur_ms / 1000.0
        noise = rng.uniform(-1.0, 1.0)

        # Лёгкий low-pass для тёплого тела
        alpha = 0.18 if kind == "stop" else 0.09
        lp_state += alpha * (noise - lp_state)

        sample = 0.0
        if kind == "time":
            tick = noise * math.exp(-t * 420.0) * 0.9
            f1 = 1760.0 * (1.0 + detune)
            f2 = 2640.0 * (1.0 - detune * 0.5)
            ping = (0.6 * math.sin(2 * math.pi * f1 * t + phase1) + 0.4 * math.sin(2 * math.pi * f2 * t + phase2))
            ping *= env_adsr(t, dur, 0.004, 0.03, 0.25, dur * 0.55)
            sample = tick + 0.45 * ping + 0.15 * lp_state

        elif kind == "note":
            tap = lp_state * math.exp(-t * 160.0) * 1.4
            latch_t = max(0.0, t - dur * 0.42)
            latch = math.sin(2 * math.pi * 620.0 * (1.0 + detune) * latch_t + phase2) * math.exp(-latch_t * 240.0)
            if t < dur * 0.42:
                latch = 0.0
            sample = tap + 0.65 * latch

        elif kind == "timer":
            step_t = dur * 0.48
            if t < step_t:
                f = 740.0 * (1.0 + detune)
                tone = math.sin(2 * math.pi * f * t + phase1)
                env = env_adsr(t, step_t, 0.005, 0.02, 0.6, 0.04)
            else:
                lt = t - step_t
                f = 1110.0 * (1.0 + detune)
                tone = 0.75 * math.sin(2 * math.pi * f * lt + phase2) + 0.25 * math.sin(2 * math.pi * f * 2 * lt)
                env = env_adsr(lt, dur - step_t, 0.005, 0.03, 0.5, 0.06)
            sample = tone * env + 0.08 * lp_state

        elif kind == "retry":
            sweep_f = 320.0 + (980.0 - 320.0) * (t / max(dur, 1e-6))
            whoosh = math.sin(phase1 + 2 * math.pi * sweep_f * t * 0.35) * (0.4 + 0.6 * noise * 0.3)
            lock_t = max(0.0, t - dur * 0.68)
            lock = math.sin(2 * math.pi * 880.0 * (1.0 + detune) * lock_t) * math.exp(-lock_t * 220.0) if t >= dur * 0.68 else 0.0
            env = env_adsr(t, dur, 0.01, 0.04, 0.45, 0.06)
            sample = whoosh * env * 0.65 + lock * 0.7

        elif kind == "stop":
            thud = lp_state * math.exp(-t * 85.0) * 2.2
            cut = 1.0 if t < dur * 0.85 else max(0.0, (dur - t) / max(dur * 0.15, 1e-6))
            sample = thud * cut

        elif kind == "wake":
            f = (520.0 + 420.0 * (t / max(dur, 1e-6))) * (1.0 + detune)
            chime = 0.7 * math.sin(2 * math.pi * f * t + phase1) + 0.3 * math.sin(2 * math.pi * f * 1.5 * t + phase2)
            env = env_adsr(t, dur, 0.012, 0.05, 0.55, 0.09)
            sample = chime * env + 0.06 * lp_state

        out[i] = sample

    # Жёсткий тримминг краёв по порогу и нормализация в -3 dB
    peak = max((abs(x) for x in out), default=1e-9)
    scale = TARGET_PEAK / max(peak, 1e-9)
    return [max(-1.0, min(1.0, x * scale)) for x in out]


def write_wav(path: str, samples: list[float]) -> None:
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)  # 16-bit PCM
        wf.setframerate(SAMPLE_RATE)
        frames = bytearray()
        for s in samples:
            frames += struct.pack("<h", int(s * 32767.0))
        wf.writeframes(bytes(frames))


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    specs = [
        ("time", 3, (120, 180)),
        ("note", 3, (100, 160)),
        ("timer", 3, (180, 260)),
        ("retry", 3, (150, 240)),
        ("stop", 2, (90, 140)),
        ("wake", 3, (200, 320)),
    ]
    rng = random.Random(510)
    for kind, count, (lo, hi) in specs:
        for idx in range(1, count + 1):
            dur_ms = rng.randint(lo, hi)
            samples = render_samples(kind, idx, dur_ms)
            out_path = os.path.join(OUT_DIR, f"sfx_{kind}_{idx:02d}.wav")
            write_wav(out_path, samples)
    print(f"Готово: {OUT_DIR}/")


if __name__ == "__main__":
    main()