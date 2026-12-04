# AI Agent Team backend API

This document defines the first server contract expected by the Android client.

## Responsibilities

The backend is the trusted boundary for model providers and integrations. It owns:
- provider API credentials and model selection;
- director planning and specialist orchestration;
- authorization, quotas, audit records and rate limits;
- Telegram and other external integrations.

The Android application must never contain provider API keys.

## Endpoint

`POST /v1/agent-runs`

Transport: HTTPS only. The Android client sends JSON and expects JSON. The Android client uses a 15-second connection timeout and a 300-second response timeout to allow director planning, parallel specialist calls, and final synthesis.

### Request

```json
{
  "prompt": "Prepare a launch plan and draft a Telegram announcement",
  "agentIds": ["creator", "marketer", "publisher"],
  "conversationId": "conversation-uuid"
}
```

### Successful response

```json
{
  "status": "completed",
  "summary": "The launch plan and announcement draft are ready.",
  "artifacts": [
    {
      "title": "Telegram announcement",
      "description": "Draft text for review before publishing",
      "type": "text",
      "url": "https://files.example.com/artifacts/announcement"
    }
  ]
}
```

Artifact URLs are optional. If present, the Android client accepts HTTPS URLs only. Publishing or sending messages must require a separate explicit user-approved action; a task response must not silently publish content.

`GET /ready` reports whether app authentication and the model provider are configured. It returns only boolean readiness checks and never exposes secret values. A healthy process (`/health`) is not necessarily ready to execute model-backed tasks (`/ready`).

## Error responses

Use standard HTTP status codes. Return a JSON body with a safe, user-facing message, but do not include provider secrets, stack traces, internal prompts or private infrastructure details. The Android client currently surfaces the HTTP status code and does not display the response body for failed requests.

Suggested meanings:
- `400`: invalid request;
- `401` / `403`: missing or insufficient user authorization;
- `429`: rate limit reached;
- `5xx`: temporary server failure.

## Security requirements

1. Require HTTPS and authenticated user sessions before exposing this endpoint publicly.
2. Keep model-provider keys and Telegram bot tokens server-side, in a secret manager or protected environment.
3. Validate prompt size, agent IDs and conversation ownership.
4. Apply per-user rate limits and request timeouts. The current MVP applies a process-wide limit of 10 agent runs per 60 seconds; it is a single-instance guard, not a substitute for per-user quotas or a shared limiter in multi-instance production.
5. Treat model output and artifact links as untrusted data.
6. Do not execute code, publish content, send Telegram messages or spend money without a separate permission check and explicit confirmation.
7. Do not log raw access tokens or provider credentials.

## Current implementation boundary

The repository now contains an HTTPS-only Android transport and request/response models. It does not yet contain a deployed backend, user authentication, a live model provider, or autonomous remote agents. Until a backend URL and authentication design are configured, the app continues to use its local offline dispatcher.
