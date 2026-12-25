# Architecture — AI Agent Team / AI-smartfon

Last verified against `main`: 2026-12-26.

This document separates implemented behavior from the product vision. The current repository contains one Android application module and a separate Python/FastAPI backend.

## System overview

- **Android client:** Kotlin, Jetpack Compose and Material 3. `MainActivity` currently owns most navigation, UI state, speech callbacks, local routing, task updates and backend integration.
- **Local domain state:** `AgentCore.kt` defines `AgentTask`, `AgentMessage`, `AgentMemory`, `AgentDirector`, `AgentWorkStatus` and `AgentPresence`.
- **Local memory:** conversation messages and task cards are serialized as JSON in Android SharedPreferences. The current cap is 250 messages per agent and 300 tasks overall.
- **Local routing:** `AgentDirector.route()` is deterministic keyword matching. It is an offline fallback, not an LLM and not an autonomous worker.
- **Remote client:** `AgentBackendClient` sends HTTPS requests to the configured backend. The app-to-backend bearer token is stored using Android Keystore-backed EncryptedSharedPreferences. Model-provider credentials are not stored in the APK.
- **Backend:** Python 3.12, FastAPI and Pydantic. It validates agent IDs and request size, checks bearer authentication, applies a simple in-memory rate limit, calls an OpenAI-compatible model provider over HTTPS and returns a summary plus specialist artifacts.

## Main request flow

```mermaid
flowchart TD
    A[User text or Android speech recognition] --> B[MainActivity]
    B --> C{Remote backend configured?}
    C -->|No| D[AgentDirector keyword routing]
    D --> E[Save local message and task cards]
    E --> F[Show local-mode notice]
    C -->|Yes| G[AgentBackendClient HTTPS]
    G --> H[FastAPI auth and request validation]
    H --> I[Rate limit]
    I --> J[Director creates plan]
    J --> K[Selected specialists run in parallel]
    K --> L[Director synthesizes result]
    L --> M[Summary + text artifacts]
    M --> N[Android stores result and task cards]
    N --> O[Compose chat / task center]
```

When the Director routes a request to multiple specialists, the backend performs one planning model call, one model call per selected specialist in parallel, and one synthesis model call. With two specialists, that is four provider calls for one user request. The current implementation returns text artifacts; it does not itself publish content or operate external accounts.

## Android client details

### UI and navigation

The Compose UI contains the specialist gallery, specialist profile/workspace, chat, task center and backend settings. The current implementation is concentrated in a large `MainActivity.kt`; the repository does not yet contain separate `AgentOrchestrator`, feature modules or a dedicated ViewModel layer.

Specialist identity and visual state are primarily represented in the UI. `AgentPresence` provides IDLE/LISTENING/SPEAKING labels. These labels are driven by Android speech/TTS callbacks; they do not prove a remote agent is autonomously running in the background.

### Voice

- Speech input uses Android's `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` with `ru-RU`.
- Speech output uses Android `TextToSpeech` configured for Russian.
- The current voice input path is not an offline ASR engine owned by this app. Availability and network/offline behavior depend on the installed Android speech recognition provider.
- Kazakh speech recognition and a set of per-agent voice profiles are not implemented in the current source.

### Local persistence

`AgentMemory` stores chat history and task cards in SharedPreferences. It is local to the app installation; there is no database schema, cloud sync, backend conversation store, account identity or cross-device synchronization yet. Task statuses are bookkeeping controlled by the UI. They do not represent execution telemetry from a worker process.

### Remote configuration and transport

`AgentBackendSettingsStore` stores the HTTPS base URL, enable flag and app-to-backend token in encrypted preferences. `AgentBackendClient` rejects non-HTTPS URLs, disables redirects and sets explicit connect/read timeouts. Its callbacks run on a worker thread; the Compose caller posts results to the main thread.

The client calls:
- `GET /ready` to check backend configuration;
- `POST /v1/agent-runs` to submit a prompt, selected agent IDs and conversation ID.

## Backend details

### Request and security boundaries

- `APP_API_TOKEN` authenticates the Android client to the backend.
- `LLM_API_KEY`, `LLM_MODEL` and optional `LLM_BASE_URL` are server-side environment variables.
- Provider requests require HTTPS.
- Prompt length is capped at 12,000 characters; agent IDs are validated against an allowlist; up to eight agent IDs are accepted.
- The current in-memory limiter allows 10 requests per 60-second window per process. It is an MVP guard, not a distributed rate limiter.
- Provider response bodies are not forwarded to clients on errors.
- `/ready` reports booleans only and does not return credentials.

### Orchestration

The backend currently runs a sequential director plan, parallel specialist calls using `asyncio.gather`, then a director synthesis call. Specialist outputs are returned as text artifacts. There is no tool execution layer, durable job queue, cancellation endpoint, streaming response, retry policy, user account system or durable server-side task store.

The current API uses one configured OpenAI-compatible provider. A live model-provider key and a deployed HTTPS backend are required for remote AI runs. Without those, the app remains in deterministic local mode.

## Integrations and non-goals of the current build

- Telegram integration is currently an Android share-sheet handoff, not reading chats, sending through a bot API, or managing a Telegram account.
- Content generation, research and specialist collaboration through real models require the remote backend and configured provider.
- The repository does not currently implement a production database, OAuth, multi-user isolation, payments, autonomous scheduled agents or a tool execution framework.
- No mock LLM is currently implemented. The local keyword router is the offline fallback and must not be described as a mock model.

## Current automated coverage

- Android JVM tests cover keyword routing, task status derivation, agent presence labels and backend URL/config validation.
- Backend pytest tests cover public health, bearer authentication, invalid agents/prompts, orchestration call structure with a mocked provider, readiness without secret leakage and the single-process rate limit.
- GitHub Actions runs backend tests and Android debug build/unit tests separately in one workflow.
- Automated checks do not validate the visual reference on a physical phone, Android speech-recognition provider availability, actual remote model quality, real Telegram publishing or production hosting.

## Priority engineering sequence

1. Split `MainActivity` into ViewModels and UI screens without changing the approved visual direction.
2. Define explicit domain interfaces for agent execution, repository persistence and speech input/output.
3. Add a local deterministic demo executor with explicit “demo/local” labeling; do not call it an LLM mock.
4. Add durable backend jobs, cancellation/status retrieval and persistent conversation/task storage before claiming long-running multi-agent execution.
5. Add per-user authorization and tenant isolation before exposing the backend to multiple users.
6. Add structured artifact types and safe, allowlisted external tool adapters. Telegram publishing must require a real bot integration and explicit confirmation.
7. Add tests for network failures, timeouts, cancellation, malformed responses, persistence migration and UI state restoration.
