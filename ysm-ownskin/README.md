# YSM Own Skin

Yes Steve Model(YSM)은 처음 들어온 사람에게 YSM 기본 모델을 입힙니다. 이 모드는 그 대신 **자기 마인크래프트 스킨으로 시작**하게 합니다.

- Fabric 1.21.1 · Fabric API 필요 · **서버에만** 넣으면 됨 (클라이언트에 넣어도 무해)
- YSM 이 없으면 아무것도 하지 않음

## 동작
접속하고 2초 뒤(YSM 이 접속 처리를 끝낸 다음) 플레이어 기록을 확인합니다.

| 기록 | 동작 |
|---|---|
| 없음 + `mode: first_join` (기본) | 처음 들어온 한 번만 YSM 모델을 끔 → 자기 스킨. 이후 YSM 메뉴에서 고른 건 그대로 둠 |
| 없음 + `mode: always` | 들어올 때마다 YSM 모델을 끔 |
| `/ownskin vanilla` 로 지정 | 들어올 때마다 자기 스킨 |
| `/ownskin set` 으로 모델 지정 | 들어올 때마다 그 모델 · 텍스처 |
| `/ownskin ysm` 으로 YSM 사용 | 손대지 않음 (YSM 메뉴에서 자유롭게) |

> YSM 은 '모델 끔' 상태에서는 YSM 메뉴에서 모델을 골라도 보이지 않습니다. 자기 스킨으로 시작한 뒤 YSM 모델을 쓰려면 **`/ownskin ysm`** 을 한 번 입력하세요. 처음 들어올 때 채팅으로도 안내합니다.

## 명령
- `/ownskin vanilla` — 나를 자기 스킨으로 (설정에 따라 OP 아니어도 가능)
- `/ownskin vanilla <대상>` — 대상을 자기 스킨으로 (OP)
- `/ownskin ysm` — 나는 YSM 모델을 쓰겠음: 모델 다시 켜고 이후 손대지 않음 (설정에 따라 OP 아니어도 가능)
- `/ownskin ysm <대상>` — 대상에게 같은 처리 (OP)
- `/ownskin set <대상> <모델> <텍스처>` — 대상의 모델 지정 · 유지 (OP, 모델·텍스처 자동 완성은 YSM 것을 그대로 씀)
- `/ownskin clear <대상>` — 기록 지우고 YSM 모델 다시 켬 (OP)
- `/ownskin reload` — 설정 다시 읽기 (OP)

## 설정 `config/ysm_ownskin.json`
```json
{ "mode": "first_join", "delayTicks": 40, "allowSelfVanilla": true, "notify": true }
```
기록은 월드 폴더의 `ysm_ownskin.json` 에 저장됩니다.

## 다른 모드에서 쓰기
`net.powl.ysmownskin.YsmOwnSkin.vanilla(player)` · `set(player, model, texture)` · `free(player)` · `clear(player)`
또는 명령 `/ownskin ...` 을 서버 권한으로 실행.
