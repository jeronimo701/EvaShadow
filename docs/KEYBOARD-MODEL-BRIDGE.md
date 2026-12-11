# Fairy Keyboard local-model bridge (v1)

Host: ru.nanospora.evashadow2, explicit class ru.nanospora.evashadow2.KeyboardModelService.
Client package: ru.nanospora.fairykeyboard. Declare the host in package-visibility queries
and request ru.nanospora.evashadow2.permission.KEYBOARD_MODELS. Both apps must be signed
with the same certificate. The host additionally checks the Messenger-supplied UID and
accepts only the intended package, even if other apps use that certificate. Clients
should independently check the certificate and use an explicit component.

Send a Message with replyTo, an opaque id (1-96 chars; unique within a client), and:

| what | operation | Bundle fields besides id |
|---|---|---|
| 1 | Transcribe | pcm: ParcelFileDescriptor, headerless 16 kHz mono signed PCM16 little-endian, 120 s maximum, close writer at EOF |
| 2 | Apply style | text: String, option: exact DictationPolish.Mode name |
| 3 | Translate | text: String, option: RU_TO_EN or EN_TO_RU |
| 4 | Cancel | none; matches id, UID and callback if supplied; no reply |
| 5 | Remember | text: explicit selection or dictated text (1-4000 UTF-16 units); option: stable notebook save ID (13-digit epoch milliseconds, hyphen, 32 lowercase hex) |
| 6 | Read selected model readiness | none; successful answer also carries Boolean asr and textModel |

Response what=100, fields id, status and text, all strings. Status values are ok,
unchanged, unavailable, failed, invalid, or busy. For failure statuses, text is
empty; the client must leave the original text untouched. Translation has the
host's own 540 UTF-16 code-unit limit and source language validation. The transport
bounds text at 8000 UTF-16 code units and audio at 3,840,000 bytes. Requests run
offline in the existing Shadow process and use the existing selected models
without copying, exporting or downloading weights. The service does not open the
microphone, read the focused app, retain payloads or expose filesystem paths.

Remember only on a direct user action. Reuse the same save ID for a retry of the
same note (the IPC id can be fresh). Success returns ok and no text; the caller
must not alter the editor. Shadow hands the text to the already installed
signature-protected notebook provider without opening an activity or saving audio.
A stopped, missing, or untrusted notebook returns unavailable. A cancelled
request may already have written its note; a retry with the same ID is idempotent.

To manage the one common model store, launch
ru.nanospora.evashadow2.KeyboardModelSettingsActivity explicitly from a user
action in the keyboard Settings. It requires the same signature permission and
opens the existing host model settings (speech, styles/translation and chat).
The activity does not accept model links or request downloads itself. Status
booleans report installation only, not whether runtime inference will succeed.

Client acceptance: absent/old host, wrong signer, and exact-package checks; press
dictation, style, and translate with networking disabled; existing and missing
models; cancel, lost focus, invalid/empty audio, and password editor. Do not
apply responses to a new or changed editor session.
