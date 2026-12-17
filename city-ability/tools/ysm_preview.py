"""YSM 모션 미리보기 — Alex 뼈대 상자 그림으로 시간별 컷 (위: 비스듬히 앞, 아래: 옆)
  python tools/ysm_preview.py <모션 이름 또는 json 경로> [--n 10] [--out 파일.png] [--yaw 30] [--t 0.1,0.2,...]
"""
import json, os, sys
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import ysm_rig as Y
import motion_check

YSM = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'bbc', 'ysm_motions')


def sample(m, t):
    pose = {}
    for b, ch in m['bones'].items():
        for c in ('rot', 'pos'):
            if c in ch:
                keys = sorted((float(k), v) for k, v in ch[c].items())
                pose.setdefault(b, {})[c] = motion_check._cr(keys, t)
    return pose


def sheet(m, times, title='', yaws=(30, 90), cell=(150, 230), scale=5.2, labels=None):
    W_, H_ = cell
    img = Image.new('RGB', (W_ * len(times), H_ * len(yaws) + 18), (246, 246, 242))
    d = ImageDraw.Draw(img)
    d.text((4, 3), title, fill=(0, 0, 0))
    for i, t in enumerate(times):
        W = Y.fk(sample(m, t))
        for j, yw in enumerate(yaws):
            x0, y0 = i * W_, 18 + j * H_
            Y.draw(img, W, x0 + W_ // 2, y0 + H_ - 30, scale, yw, box=(x0, y0, x0 + W_, y0 + H_))
        d.text((i * W_ + 4, 18 + 2), (labels[i] if labels else f'{t:.2f}s'), fill=(60, 60, 60))
    return img


def load(nm):
    p = nm if nm.endswith('.json') else os.path.join(YSM, nm + '.json')
    return json.load(open(p, encoding='utf-8'))


if __name__ == '__main__':
    args = sys.argv[1:]
    nm = args[0]
    n = int(args[args.index('--n') + 1]) if '--n' in args else 10
    out = args[args.index('--out') + 1] if '--out' in args else f'/tmp/prev_{os.path.basename(nm).replace(".json", "")}.png'
    m = load(nm)
    L = m['length']
    if '--t' in args: times = [float(x) for x in args[args.index('--t') + 1].split(',')]
    else: times = [L * i / (n - 1) for i in range(n)]
    yaws = tuple(int(x) for x in args[args.index('--yaw') + 1].split(',')) if '--yaw' in args else (30, 90)
    sheet(m, times, os.path.basename(nm), yaws).save(out)
    print(out)
