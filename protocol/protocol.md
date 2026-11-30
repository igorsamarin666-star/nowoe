# PhoneBridge Protocol v1
Транспорт: WSS (TLS) на ПК, порт 48800, путь `/pb`. Кадры: JSON UTF-8.
Конверт: `{"v":1,"id":"uuid","type":"...","ts":unix_ms,"payload":{}}`
Ответ на запрос: тот же `id` + `"re":true`.

## Сопряжение (QR: host, port, certSha256, secret)
- phone→pc `pair.request` {deviceId, name, secretProof(HMAC(secret, nonce))}
- pc показывает код; оба подтверждают → pc→phone `pair.result` {ok, token}
- Дальше каждое соединение: phone→pc `hello` {deviceId, token}

## Сообщения
| type | направление | payload |
|---|---|---|
| ping/pong | оба | {} |
| call.incoming | phone→pc | {callId, number, name?} |
| call.state | phone→pc | {callId, state: ringing/active/ended/missed, durationSec?} |
| call.action | pc→phone | {callId, action: answer/reject/end} |
| call.dial | pc→phone | {number} |
| contacts.sync | phone→pc | {items:[{id,name,numbers[]}], full:bool} |
| history.sync | phone→pc | {items:[{id,number,name?,dir: in/out/missed,ts,durationSec}], cursor} |
| notify | phone→pc | {title, text} |
| voice.capabilities | phone→pc | {hybrid:bool, voip:bool, mute:bool} |

Ошибки: `{"type":"error","payload":{"code":"...","message":"..."}}`.
Реконнект: экспоненциальная пауза 1→30 с; при потере связи `call.state` пересылается заново.
