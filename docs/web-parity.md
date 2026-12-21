# Fluence web parity

Baseline: [fluence main at 5417826](https://github.com/neerajsa/fluence/tree/5417826789cf8bf670d59d19fd5673714313bbc5).
The Android :app module uses Compose Navigation, ViewModels/StateFlow, OkHttp,
kotlinx.serialization, and Media3. Next.js owns AI, lifecycle/retention, reports,
history, review scheduling, and persistence. The app holds transient practice
state; it does not call OpenAI or Supabase directly.

The bundled [launch manifest](../app/src/main/assets/scenario-model-manifest.json)
mirrors the audited web catalog and offered models until there is a bootstrap
API. The [wire fixture](../app/src/test/resources/wire-v1.json) is synthetic,
based on the web Zod contracts (including the session-detail route in
[web PR #16](https://github.com/neerajsa/fluence/pull/16)), and exercised by JVM tests.
Review both when the upstream routes or UI change.

| Feature | Status | Web/API mapping and scope |
| --- | --- | --- |
| Catalog and launch | V1 | Cafe, airport, clinic, or custom; difficulty 1–10, model controls, English/Korean defaults. `POST /api/sessions`. Sends supportive by default like the current web form; strict/chaos still exist in the schema but the web picker was removed. |
| Practice transcript | V1 | Opening and each voice exchange, scenario details, translation toggles, corrections and request errors. `POST /api/sessions/{id}/turns`. No typed submission. No automatic replay of an ambiguous upload. |
| Voice and playback | V1 | Foreground 16 kHz mono PCM WAV; pending clip stays in memory until sent or discarded. Media3 plays local preview and returned assistant/learner assets at 1×, 0.75×, or 0.5×. Server lifecycle can expire retained audio. |
| 30 seconds / 10 turns | V1 | Stop capture by sample count; gate post-limit recording/upload and serialize UI actions. The server remains authoritative. The audited server's count check is not atomic across clients. |
| Progressive hints | V1 | On-demand goal, ideas, structure, model; support phrases and reset after successful turn. `POST /api/sessions/{id}/hint`. |
| Per-turn feedback and pronunciation | V1 | Request on demand and render scores, highlights, insight, drill, replay and any server-supplied audio assessment. `POST /api/turns/{id}/feedback`. WAV is compatible with the server's pronunciation input gate; no live AI verification. |
| Vocabulary | V1 | Show grouped bilingual session vocabulary; save individual entries from practice or a report, or add the whole pack from the report. Reports opened from History and the Mistake Log both load the pack from `GET /api/sessions/{id}` without delaying the report. If detail is unavailable, History keeps its cached pack and the Mistake Log shows the report without vocabulary. `POST /api/review/items` enrolls idempotently with the session ID and original token glosses. |
| Reports | V1 | `POST /api/sessions/{id}/complete`, poll `GET /api/report/{id}` while visible, render score/rubric, strengths, growth areas, next steps and examples. |
| Host and identity | V1 | Editable persistent base URL and optional encrypted per-origin access key. Persistent, host-scoped `fluence_guest_id` respects path, expiry and Secure. Guest identity is not authentication; keep the host private and use HTTPS outside local mock. |
| Session history | Available | `GET /api/sessions` lists the current guest's sessions in server order. Open pending or completed report cards via `GET /api/report/{id}`, without completing the session again. Resume an unfinished session using the guest-scoped `GET /api/sessions/{id}`: restore the opening, prior turns, available audio, feedback and vocabulary, and continue under the same 10-turn cap. If the session has since finished, open its report instead. If detail is unavailable (including on older servers returning 404/405), History stays usable and shows an inline notice. |
| Streaks | Later | Streaks are not included in the current history API. |
| Gloss and romanization | Partial | Tap a word to see its server-provided gloss in conversation, hints, session vocabulary, and reports. Text without a supplied gloss stays plain; Android does not generate glosses or romanization. |
| Vocabulary review (Leitner SRS) | V1 | Load the due batch and counts with `GET /api/review/queue`. Reveal vocabulary meanings or mistake corrections, then send Again/Good to `POST /api/review/items/{id}/grade`. Show the box and interval returned by the server; do not schedule on-device. |
| Mistake log | V1 | List recurring corrections, their frequency, explanations and most recent report with `GET /api/mistakes`. Add a mistake to SRS with `POST /api/mistakes/{id}/review`. The server owns mistake promotion and retention. |
| Lesson mode | Pending upstream | Add optional warm-up and refresher surfaces after the settled server routes and feature availability ship. Android must not implement lesson or refresher generation. |
| Realtime conversation | Planned upstream | Separate mode after the web media/session contract ships. Keep token issuance, budgets and post-session processing on the server. |

Physical-device follow-up: verify permission denial, audio routes and interruptions,
and a trusted HTTPS deployment with its access-key middleware. Emulator capture
against mock does not validate live transcription or pronunciation quality.
