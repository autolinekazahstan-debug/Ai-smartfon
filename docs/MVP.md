# MVP scope — AI Agent Team

Last verified against `main`: 2026-12-26.

## Product promise

A mobile workspace where a user can assign a task to a specialist or to the Director, see which specialists were selected, and review the returned work. The app must clearly distinguish local task bookkeeping from real remote model execution.

## Implemented now

- Compose specialist gallery, profiles, chat and task center.
- Local Russian speech input through Android `RecognizerIntent` and Russian Android TTS output.
- Local keyword-based routing to specialist IDs.
- Local chat/task persistence in SharedPreferences.
- Optional HTTPS backend settings and encrypted app-to-backend token storage.
- FastAPI backend with bearer authentication, allowlisted specialist IDs, prompt bounds, simple rate limiting and OpenAI-compatible provider calls.
- Director planning, parallel specialist calls and final synthesis.
- Android and backend automated tests.

## Not yet implemented

- Offline/local LLM or mock LLM.
- Kazakh speech recognition and per-agent voice identities.
- Durable server-side conversations and task state.
- Streaming output, background job queue, cancellation and retries.
- Real Telegram Bot API publishing or chat access.
- External tools that let agents actually change third-party systems.
- Multi-user accounts, OAuth, tenant isolation and production-grade authorization.
- Production hosting and provider configuration.

## MVP acceptance criteria

1. User can open each specialist profile and start a conversation.
2. Local mode clearly states that a task was recorded/routed locally, not executed by an AI worker.
3. Remote mode refuses non-HTTPS endpoints and reports connection/provider errors without claiming success.
4. Remote task results and specialist text artifacts are saved to local history.
5. App-to-backend token is not exposed in UI after saving and model-provider keys never enter the APK.
6. Task status labels are not presented as proof of background execution.
7. Android and backend tests pass; debug APK installs and the main flows are manually checked on a physical device.

## Recommended next milestone: reliable remote task lifecycle

- Extract request submission and UI state into a ViewModel.
- Add a backend run ID and explicit states: queued, running, completed, failed, cancelled.
- Persist task/run records on the backend.
- Add status polling and cancellation.
- Add idempotency to prevent duplicate submissions after retries.
- Preserve the current local mode as a clearly labeled offline fallback.
