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
