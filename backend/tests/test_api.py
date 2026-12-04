import os

import pytest
from fastapi.testclient import TestClient

from app import main

client = TestClient(main.app)


def test_health_is_public():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_agent_run_requires_backend_token(monkeypatch):
    monkeypatch.setenv("APP_API_TOKEN", "test-token")
    response = client.post(
        "/v1/agent-runs",
        json={"prompt": "Составь план", "agentIds": ["creator"], "conversationId": "c-1"},
    )
    assert response.status_code == 401


def test_rejects_unknown_agent(monkeypatch):
    monkeypatch.setenv("APP_API_TOKEN", "test-token")
    response = client.post(
        "/v1/agent-runs",
        headers={"Authorization": "Bearer test-token"},
        json={"prompt": "Составь план", "agentIds": ["hacker"], "conversationId": "c-1"},
    )
    assert response.status_code == 422


def test_rejects_blank_prompt(monkeypatch):
    monkeypatch.setenv("APP_API_TOKEN", "test-token")
    response = client.post(
        "/v1/agent-runs",
        headers={"Authorization": "Bearer test-token"},
        json={"prompt": "   ", "agentIds": ["creator"], "conversationId": "c-1"},
    )
    assert response.status_code == 422


@pytest.mark.asyncio
async def test_orchestration_calls_director_specialists_and_synthesizer(monkeypatch):
    calls = []

    async def fake_call_model(messages):
        calls.append(messages)
        return f"Ответ {len(calls)}"

    monkeypatch.setattr(main, "call_model", fake_call_model)
    request = main.AgentRunRequest(
        prompt="Подготовь план и текст публикации",
        agentIds=["creator", "publisher"],
        conversationId="conversation-1",
    )

    result = await main.orchestrate(request)

    assert result.status == "completed"
    assert result.summary == "Ответ 4"
    assert len(result.artifacts) == 2
    assert len(calls) == 4  # director plan + two specialists + director synthesis

 
def test_readiness_reports_missing_provider_without_leaking_secrets(monkeypatch):
    monkeypatch.setenv("APP_API_TOKEN", "private-app-token")
    monkeypatch.delenv("LLM_API_KEY", raising=False)
    monkeypatch.delenv("LLM_MODEL", raising=False)

    response = client.get("/ready")

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "not_ready"
    assert body["checks"] == {"app_auth": True, "model_provider": False}
    assert "private-app-token" not in response.text


def test_readiness_reports_ready_when_required_settings_exist(monkeypatch):
    monkeypatch.setenv("APP_API_TOKEN", "private-app-token")
    monkeypatch.setenv("LLM_BASE_URL", "https://api.groq.com/openai/v1")
    monkeypatch.setenv("LLM_API_KEY", "private-provider-key")
    monkeypatch.setenv("LLM_MODEL", "test-model")

    response = client.get("/ready")

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ready"
    assert body["checks"] == {"app_auth": True, "model_provider": True}
    assert "private-provider-key" not in response.text


def test_agent_run_rate_limit_returns_retry_after(monkeypatch):
    monkeypatch.setenv("APP_API_TOKEN", "test-token")
    main._request_timestamps.clear()

    async def fake_orchestrate(request):
        return main.AgentRunResponse(status="completed", summary="Тестовый ответ")

    monkeypatch.setattr(main, "orchestrate", fake_orchestrate)
    payload = {
        "prompt": "Проверь ограничение запросов",
        "agentIds": ["creator"],
        "conversationId": "rate-limit-test",
    }
    headers = {"Authorization": "Bearer test-token"}

    for _ in range(main.RATE_LIMIT_MAX_REQUESTS):
        response = client.post("/v1/agent-runs", headers=headers, json=payload)
        assert response.status_code == 200

    limited = client.post("/v1/agent-runs", headers=headers, json=payload)
    assert limited.status_code == 429
    assert int(limited.headers["Retry-After"]) > 0
