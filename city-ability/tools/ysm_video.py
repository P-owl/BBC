"""YSM 모션 미리보기 영상 — 게임 층 구조(자세 되풀이 + 동작 섞기)를 그대로 흉내 내서 MP4 로.
  python tools/ysm_video.py <출력.mp4> --base stance_al --seq al_1@0.5,al_2@0.85,... [--slow 0.25] [--len 4] [--dir 폴더]
화면: 왼쪽 = 플레이어 카메라(뒤), 가운데 = 비스듬히 앞, 오른쪽 = 옆. 시간 · 지금 동작 이름 표시.
"""
import json, math, os, subprocess, sys, tempfile
import numpy as np
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import ysm_rig as Y
import motion_check

YSM = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'bbc', 'ysm_motions')


class M:
    def __init__(self, name, d):
        p = os.path.join(d, name + '.json')
        if not os.path.exists(p): p = os.path.join(YSM, name + '.json')
        self.name = name
        self.m = json.load(open(p, encoding='utf-8'))
        self.L = self.m['length']; self.loop = self.m.get('loop', False)
        self.bi = self.m.get('blend_in', 0.1); self.bo = self.m.get('blend_out', 0.15)
        self.ch = {}
        for b, c in self.m['bones'].items():
            for k in ('rot', 'pos'):
                if k in c: self.ch[(b, k)] = sorted((float(t), v) for t, v in c[k].items())

    def at(self, t):
        if self.loop and self.L > 0: t = t % self.L
        else: t = min(t, self.L)
        return {key: motion_check._cr(kk, t) for key, kk in self.ch.items()}


def smooth(x): x = max(0.0, min(1.0, x)); return x * x * (3 - 2 * x)


def blend(pose, add, w):
    for key, v in add.items():
        cur = pose.get(key, [0.0, 0.0, 0.0])
        if key[1] == 'rot' and w < 1:
            v = [c + ((x - c + 180) % 360 - 180) for x, c in zip(v, cur)]
        pose[key] = [c + (x - c) * w for c, x in zip(cur, v)]


def frame_pose(t, base, seq):
    """seq: [(시작 시각, M)] — 앞 동작은 새 동작이 들어오는 동안(blend_in) 빠짐, 마지막은 끝에서 blend_out"""
    pose = {}
    if base: blend(pose, base.at(t), 1.0)
    cur = None
    for i, (t0, m) in enumerate(seq):
        if t < t0: break
        cur = i
    if cur is not None:
        t0, m = seq[cur]
        lt = t - t0
        if cur > 0:   # 앞 동작이 빠지는 중
            pt0, pm = seq[cur - 1]
            fade = smooth(lt / max(0.02, m.bi))
            if fade < 1 and (pm.loop or pm.m.get('hold') or t - pt0 < pm.L):
                blend(pose, pm.at(t - pt0), 1.0 if pm.loop or pm.m.get('hold') or t - pt0 < pm.L - pm.bo else smooth((pm.L - t + pt0) / pm.bo))   # 새 동작이 위에 덮임 (YsmLayers 와 같음)
        w = smooth(lt / max(0.02, m.bi)) if cur == 0 or True else 1
        if not (m.loop or m.m.get('hold')) and lt > m.L - m.bo: w *= smooth((m.L - lt) / m.bo)
        if lt < m.L or m.loop or m.m.get('hold'): blend(pose, m.at(lt), w)
        return pose, (m.name if lt < m.L else '')
    return pose, ''


def render(pose, label, t, views=((180, 'camera'), (30, 'front-L'), (315, 'front-R'), (90, 'left')), cell=(330, 330)):
    p = {}
    for (b, k), v in pose.items(): p.setdefault(b, {})[k] = v
    W = Y.fk(p)
    img = Image.new('RGB', (cell[0] * len(views), cell[1] + 22), (238, 238, 232))
    d = ImageDraw.Draw(img)
    for i, (yw, nm) in enumerate(views):
        x0 = i * cell[0]
        Y.draw(img, W, x0 + cell[0] // 2, 22 + cell[1] - 40, 7.6, yw, box=(x0, 22, x0 + cell[0], 22 + cell[1]))
        d.text((x0 + 6, 26), nm, fill=(90, 90, 90))
    d.text((6, 4), f'{t:5.2f}s  {label}', fill=(0, 0, 0))
    return img


LIFT = []   # [(시작, 끝, 높이 px)] 서버가 띄우는 높이 (미리보기 전용)
def make(out, base_name, seq_spec, length, slow=1.0, d=None, fps=30):
    d = d or YSM
    base = M(base_name, d) if base_name else None
    seq = []
    for s in seq_spec:
        nm, t0 = s.split('@')
        seq.append((float(t0), M(nm, d)))
    tmp = tempfile.mkdtemp()
    n = int(length * fps / slow)
    for i in range(n + 1):
        t = i / fps * slow
        pose, lab = frame_pose(t, base, seq)
        for a_, b_, h_ in LIFT:
            if a_ < t < b_:
                u = (t - a_) / (b_ - a_); q = list(pose.get(('AllBody', 'pos'), [0, 0, 0])); q[1] += 4 * h_ * u * (1 - u); pose[('AllBody', 'pos')] = q
        render(pose, lab + (f'  (x{slow})' if slow != 1 else ''), t, **({'cell': (330, 460)} if LIFT else {})).save(os.path.join(tmp, f'{i:05d}.png'))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-framerate', str(fps), '-i', os.path.join(tmp, '%05d.png'),
                    '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '20', '-pix_fmt', 'yuv420p', out], check=True)
    return out


if __name__ == '__main__':
    a = sys.argv[1:]
    if '--weapon' in a: Y.WEAPON = Y.WEAPONS[a[a.index('--weapon') + 1]]
    out = a[0]
    base = a[a.index('--base') + 1] if '--base' in a else None
    seq = a[a.index('--seq') + 1].split(',') if '--seq' in a else []
    L = float(a[a.index('--len') + 1]) if '--len' in a else 3.0
    slow = float(a[a.index('--slow') + 1]) if '--slow' in a else 1.0
    dd = a[a.index('--dir') + 1] if '--dir' in a else None
    if '--lift' in a: LIFT += [tuple(float(x) for x in q.split(':')) for q in a[a.index('--lift') + 1].split(',')]
    print(make(out, base, seq, L, slow, dd))
