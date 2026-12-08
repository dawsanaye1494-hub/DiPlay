# Myanmar voice assistant

DiPlay can run a Burmese voice assistant in the car. The driver taps the microphone on Home, the
DiPlay notification, or the card in **Settings → Vehicle**, speaks Burmese, and the command is
carried out. Replies use the device's Burmese TTS voice, the optional downloaded Burmese voice, or
cloud TTS when it is enabled and available.

## Offline and online

| Path | Engine | Needs |
| --- | --- | --- |
| Offline | freococo Myanmar ASR, ONNX CTC model running through ONNX Runtime | One 78 MB download; no network afterwards |
| Online | Any OpenAI-compatible `/audio/transcriptions` service (OpenAI, Groq, a self-hosted gateway) | Base URL, API key, network |

`AUTO` (the default) prefers the downloaded offline model: it answers in tunnels, costs no data and
keeps the recording on the head unit. Online is used in `AUTO` only when the model is not installed.
`OFFLINE` and `ONLINE` force one engine.

The online service is also used for two optional extras:

- `/chat/completions` answers open questions that the local command grammar does not understand.
- `/audio/speech` is the last speech fallback when neither the device nor the downloaded model can
  speak the reply and cloud TTS is enabled.

## Offline model

- Source: <https://huggingface.co/thura2/freococo-myanmar-asr-onnx>
- Upstream: `freococo/myanmar_asr`, Apache-2.0
- Files: `freococo.onnx` (78,115,082 bytes, SHA-256 `07f445eb…0209a3c`), vocabulary bundled in the APK
- Input: 16 kHz mono float samples in `[-1, 1]`, shape `[1, samples]`; the log-mel front end is in the graph
- Output: one greedy CTC syllable id per frame; collapse repeats, drop id 0, join the vocabulary
- Model card: <https://huggingface.co/thura2/freococo-myanmar-asr-onnx>

The vocabulary has 2,566 Burmese syllable entries and no spaces, which matches Burmese orthography:
the decoded syllables are joined directly.

## Offline Burmese speech output

When available, DiPlay speaks replies using the Android Burmese voice first, then the downloaded
MMS Burmese VITS ONNX model, and finally cloud TTS if it is enabled and configured. The speech model
is optional and is downloaded once from the pinned ONNX export; it is not bundled in the APK.

- Upstream model: [Meta `facebook/mms-tts-mya`](https://huggingface.co/facebook/mms-tts-mya)
- Android export: [Will Wade's Sherpa-ONNX MMS export](https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/tree/4f49fc254f11ddb0e35fbf25b6e48b04463a6779/mya)
- Inference: ONNX Runtime Android, Burmese character tokens, 16 kHz mono audio
- Download: 114,031,620 bytes; SHA-256 `2dd0874209259565df110160dbad655bbb09855d8210882b640f0fc82bd4a42a`
- License: [CC-BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). This voice model is for
  noncommercial use under its license terms.

In Voice settings, download the **Offline Burmese TTS** model while online. After installation,
speech can be synthesized without network access. Delete the model in the same settings panel to
free about 109 MiB of storage.

## Commands understood without a network

| Burmese | English | Action |
| --- | --- | --- |
| သီချင်း ဖွင့်ပါ | play music | media Play |
| ခေတ္တရပ်ပါ | pause | media Pause |
| နောက်တစ်ပုဒ် | next | media Next |
| ရှေ့တစ်ပုဒ် | previous | media Previous |
| အသံ မြှင့်ပါ | volume up | music stream up |
| အသံ လျှော့ပါ | volume down | music stream down |
| အသံ ပိတ်ပါ / ဖွင့်ပါ | mute / unmute | stream mute |
| CarPlay ဖွင့် | open CarPlay | CarPlay screen or Home |
| ဆက်တင် ဖွင့် | settings | DiPlay settings |
| ပင်မစာမျက်နှာ | home | Android Home |
| YouTube ဖွင့်ပါ | open YouTube | launcher app by label |
| ဖုန်းဆက် ၀၉… | call 09… | dialer with the number |
| ဘယ်နှစ်နာရီ / ဘယ်နေ့ | time / date | spoken answer |
| ဘာလုပ်နိုင်လဲ | help | spoken command list |
| မလုပ်တော့ | stop | ends the turn |

Burmese digits are normalised, and keyword matching ignores optional spaces because Burmese speech
models often return a whole phrase without word breaks.

## Privacy

- Offline: the PCM recording never leaves the head unit.
- Online: the recording is uploaded to the service configured in **Voice settings**. The API key is
  stored in the app's private preferences and is not written to diagnostic reports.
- The assistant records only while its screen is in front and stops automatically after about a
  second of silence.

## Build

The feature lives in the `:voice` Android library, with the activity and car actions in `:common`.
ONNX Runtime Android adds about 28 MB to the universal APK.
