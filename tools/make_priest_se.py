"""신부 · 체술 · 타락 효과음 (직접 합성한 소리 — 게임 소리를 쓰지 않음). python3 tools/make_priest_se.py
palm 장타 (낮은 쿵 + 짧은 공기 파열) · palm_big 쌍장 · key 흑건 (가는 쇳소리 휙) · rock 바위 부서짐 · mud 진흙 (낮게 끓음) · dark 어둠이 차오름 (거꾸로 부푸는 소리)"""
import numpy as np, subprocess, os, json, tempfile, wave
SR = 44100
OUT = os.path.join(os.path.dirname(__file__), '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'sounds', 'priest_se')
rng = np.random.default_rng(7)
def t(sec): return np.arange(int(SR * sec)) / SR
def env(n, a, d): x = np.arange(n) / SR; return np.minimum(1, x / max(a, 1e-4)) * np.exp(-x / d)
def lp(x, k):
    y = np.convolve(x, np.ones(k) / k, mode='same'); return y
def hp(x, k): return x - lp(x, k)
def save(name, x):
    x = x / (np.max(np.abs(x)) + 1e-9) * 0.9
    fd, tmp = tempfile.mkstemp(suffix='.wav'); os.close(fd)
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '5', os.path.join(OUT, name + '.ogg')], check=True)
    os.remove(tmp)

def palm(big):
    T = t(0.55 if big else 0.35); n = len(T)
    f = (70 if big else 95) * np.exp(-T * 9) + 40
    body = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.002, 0.09 if big else 0.06)
    crack = hp(rng.standard_normal(n), 6) * env(n, 0.0005, 0.012)
    air = lp(rng.standard_normal(n), 30) * env(n, 0.003, 0.08 if big else 0.05)
    return body * 1.2 + crack * (0.9 if big else 0.6) + air * 0.6
def key():
    T = t(0.4); n = len(T)
    sweep = np.sin(2 * np.pi * np.cumsum(5200 - 2600 * T / 0.4) / SR) * env(n, 0.01, 0.07)
    whoosh = hp(lp(rng.standard_normal(n), 3), 40) * np.sin(np.pi * np.clip(T / 0.3, 0, 1)) ** 2
    return sweep * 0.35 + whoosh * 0.8
def rock():
    T = t(0.9); n = len(T); x = np.zeros(n)
    for _ in range(14):
        s = int(rng.uniform(0, 0.5) * SR); L = int(0.08 * SR)
        g = lp(rng.standard_normal(L), int(rng.uniform(4, 20))) * env(L, 0.001, 0.02)
        x[s:s + L] += g[:n - s] * rng.uniform(0.4, 1)
    boom = np.sin(2 * np.pi * np.cumsum(55 * np.exp(-T * 3) + 30) / SR) * env(n, 0.003, 0.25)
    return x + boom * 1.3
def mud():
    T = t(0.8); n = len(T)
    base = lp(rng.standard_normal(n), 120) * 6
    bub = np.zeros(n)
    for _ in range(9):
        s = int(rng.uniform(0, 0.6) * SR); L = int(0.07 * SR); fr = rng.uniform(140, 260)
        tt = np.arange(L) / SR
        g = np.sin(2 * np.pi * (fr + 900 * tt) * tt) * np.exp(-tt / 0.02)
        bub[s:s + L] += g[:n - s]
    return (base + bub * 0.5) * env(n, 0.05, 0.4)
def dark():
    T = t(1.6); n = len(T)
    drone = sum(np.sin(2 * np.pi * f * T + p) for f, p in ((48, 0), (51.5, 1), (96, 2)))
    hiss = lp(rng.standard_normal(n), 8)
    swell = (T / T[-1]) ** 2.2
    cut = np.where(T > T[-1] - 0.04, np.exp(-(T - (T[-1] - 0.04)) / 0.01), 1)
    return (drone * 0.5 + hiss * 0.3) * swell * cut

os.makedirs(OUT, exist_ok=True)
for name, x in (('palm', palm(False)), ('palm_big', palm(True)), ('key', key()), ('rock', rock()), ('mud', mud()), ('dark', dark())):
    save(name, x)
print('ok')
