#!/usr/bin/env python3
"""PLAN.md 24: does a long note that leaves out long silences keep all the speech? The app's chain and Skip in Java (tests/SK.java).

  python3 tests/skip.py AMI_DIR NOISE_DIR SPEECH_DIR [HOLD_MS]

AMI_DIR: ES2002a, ES2002b, IS1009a: Array1-01 and Headset-0..3 .wav (groups.inf.ed.ac.uk, CC BY 4.0).
NOISE_DIR: MS-SNSD noise_train. SPEECH_DIR: 16 kHz mono s16le .raw speech (drowe67/radae wav/). Needs numpy.
"""
import os, sys, subprocess, tempfile, wave
from concurrent.futures import ThreadPoolExecutor
import numpy as np

FS, C = 16000, 640
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "out_skip")
SRC = [os.path.join(ROOT, "tests/Skip.java")] + [os.path.join(ROOT, "app/src/pl/littlekanban", f + ".java") for f in ("VoiceClip", "VoiceChain", "Denoiser", "Vad", "Limiter", "Compressor")]


def wav(p):
    with wave.open(p) as w: return np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(float)


def cdb(x):
    n = len(x) // C
    return 10 * np.log10((x[:n * C].reshape(n, C) ** 2).mean(axis=1) + 1)


def sk(x, hold):
    with tempfile.TemporaryDirectory() as d:
        p = os.path.join(d, "i.raw"); np.clip(x, -32767, 32767).astype("<i2").tofile(p)
        r = subprocess.run(["java", f"-Dskip.hold={hold}", "-cp", OUT, "pl.littlekanban.SK", p], check=True, capture_output=True, text=True)
    return np.array([c == "1" for c in r.stdout.strip()])


def noise(nd, kind, n, rng):
    fs = sorted(f for f in os.listdir(nd) if f.startswith(kind + "_"))
    x = np.concatenate([wav(os.path.join(nd, f)) for f in fs]); x = np.resize(np.roll(x, -rng.integers(0, len(x))), n)
    return x / np.sqrt((x ** 2).mean())


def pink(n, rng):
    f = np.fft.rfft(rng.standard_normal(n)); f[1:] /= np.sqrt(np.arange(1, len(f))); x = np.fft.irfft(f, n)
    return x / np.sqrt((x ** 2).mean())


def cases(ad, nd, sd):
    rng = np.random.default_rng(24); out = []; kinds = ["AirConditioner", "CopyMachine", "Typing", "Restaurant"]; k = 0
    for mt, starts in (("ES2002a", [2, 6, 10, 14]), ("ES2002b", [5, 15, 25, 35]), ("IS1009a", [1, 4, 7, 10])):
        arr = wav(os.path.join(ad, mt + ".Array1-01.wav")); hs = [wav(os.path.join(ad, f"{mt}.Headset-{j}.wav")) for j in range(4)]
        for st in starts:
            a, n = st * 60 * FS, 3 * 60 * FS; n = min(n, len(arr) - a) // C * C; x = arr[a:a + n]
            E = np.array([cdb(h[a:a + n]) for h in hs]); sp = (E >= np.percentile(E, 10, axis=1)[:, None] + 10).any(axis=0)
            out.append(("meeting", f"{mt} min {st}", x, sp))
            lv = np.sqrt((x[np.repeat(sp, C)[:len(x)]] ** 2).mean()); kind = kinds[k % 4]; k += 1
            out.append(("meeting + noise", f"{mt} min {st}, {kind}", x + noise(nd, kind, n, rng) * lv * 10 ** (-15 / 20), sp))
    for f in sorted(os.listdir(sd)):
        if not f.endswith(".raw"): continue
        s = np.fromfile(os.path.join(sd, f), "<i2").astype(float); e = cdb(s); loud = e > np.percentile(e, 95) - 35
        cuts = [i for i in range(5, len(loud) - 5) if not loud[i - 5:i + 1].any()]          # 240 ms of quiet in its own speech: a pause
        pieces, last = [], 0
        for i in cuts:
            if i - last > 25: pieces.append(s[last * C:i * C]); last = i
        pieces.append(s[last * C:])
        for room in ("quiet room", "office"):
            parts, mask = [np.zeros(2 * FS)], [np.zeros(2 * FS // C, bool)]
            for p in pieces:
                pe = cdb(p); parts.append(p); mask.append(pe > np.percentile(e, 95) - 30)
                g = int(rng.uniform(2, 20) * FS) // C * C; parts.append(np.zeros(g)); mask.append(np.zeros(g // C, bool))
            x = np.concatenate(parts); m = np.concatenate(mask); x = x[:len(m) * C]
            lv = np.sqrt((x[np.repeat(m, C)] ** 2).mean())
            nz = pink(len(x), rng) * lv * 10 ** (-30 / 20) if room == "quiet room" else noise(nd, "AirConditioner", len(x), rng) * lv * 10 ** (-15 / 20)
            out.append((f"dictation, {room}", f[:-4], x + nz, m))
    return out


if __name__ == "__main__":
    ad, nd, sd = sys.argv[1:4]; hold = int(sys.argv[4]) if len(sys.argv) > 4 else 3000
    os.makedirs(OUT, exist_ok=True)
    subprocess.run(["javac", "-nowarn", "--release", "11", "-encoding", "UTF-8", "-d", OUT] + SRC + [os.path.join(ROOT, "tests/SK.java")], check=True, capture_output=True)
    cs = cases(ad, nd, sd)
    with ThreadPoolExecutor(4) as ex: ms = list(ex.map(lambda c: sk(c[2], hold), cs))
    groups = {}
    for (g, name, x, sp), keep in zip(cs, ms):
        n = min(len(keep), len(sp)); sp, keep = sp[:n], keep[:n]
        groups.setdefault(g, []).append((name, keep[sp].mean(), keep.mean(), int((sp & ~keep).sum())))
    print(f"HOLD {hold} ms. Speech kept: share of the 40 ms chunks with speech that are coded (rule: at least 99.5 % in every piece). Time kept: share of the whole.\n")
    print("| Input | Pieces | Speech kept, lowest piece | Speech kept, all | Time kept | Pieces under 99.5 % |\n|---|---|---|---|---|---|")
    for g, rs in groups.items():
        sk_ = [r[1] for r in rs]; bad = [f"{r[0]} ({100 * r[1]:.1f} %, {r[3]} chunks)" for r in rs if r[1] < 0.995]
        print(f"| {g} | {len(rs)} | {100 * min(sk_):.2f} % | {100 * np.mean(sk_):.2f} % | {100 * np.mean([r[2] for r in rs]):.0f} % | {'; '.join(bad) or 'none'} |")
