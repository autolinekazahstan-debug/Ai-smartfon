from __future__ import annotations

import asyncio
import hmac
import os
import time
from collections import deque
from typing import Any

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field, field_validator

app = FastAPI(title="AI Agent Team API", version="0.1.0")

AGENT_ROLES = {
    "creator": "Креатор: идеи, сценарии, тексты и контент-планы",
    "publisher": "Публикатор: подготовка публикаций и адаптация материалов под каналы",
    "researcher": "Исследователь: поиск подходов, проверка фактов и сравнение источников",
    "analyst": "Аналитик: метрики, расчёты, таблицы и выводы",
    "designer": "Дизайнер: визуальные концепции, композиция, интерфейсы и графические задания",
    "marketer": "Маркетолог: аудитории, позиционирование, продвижение и рекламные гипотезы",
    "developer": "Программист: архитектура, код, отладка и тестирование",
}
ALLOWED_AGENTS = set(AGENT_ROLES) | {"director"}
MAX_PROMPT_LENGTH = 12_000
RATE_LIMIT_MAX_REQUESTS = 10
RATE_LIMIT_WINDOW_SECONDS = 60
_request_timestamps: deque[float] = deque()
_rate_limit_lock = asyncio.Lock()


class AgentRunRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=MAX_PROMPT_LENGTH)
    agentIds: list[str] = Field(min_length=1, max_length=8)
    conversationId: str = Field(min_length=1, max_length=128)

    @field_validator("prompt")
    @classmethod
    def prompt_must_not_be_blank(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("prompt must not be blank")
        return value.strip()

    @field_validator("agentIds")
    @classmethod
    def validate_agents(cls, value: list[str]) -> list[str]:
        normalized = list(dict.fromkeys(item.strip().lower() for item in value))
        unknown = [item for item in normalized if item not in ALLOWED_AGENTS]
        if unknown:
            raise ValueError(f"Unsupported agent IDs: {', '.join(unknown)}")
        return normalized


class AgentArtifact(BaseModel):
    title: str
    description: str
    type: str = "text"
    url: str | None = None


class AgentRunResponse(BaseModel):
    status: str
    summary: str
    artifacts: list[AgentArtifact] = Field(default_factory=list)


def authenticate(authorization: str | None = Header(default=None)) -> None:
    expected = os.getenv("APP_API_TOKEN", "").strip()
    if not expected and os.getenv("ALLOW_INSECURE_DEV", "").lower() != "true":
        raise HTTPException(status_code=503, detail="Backend authentication is not configured")
    if expected:
        supplied = authorization.removeprefix("Bearer ").strip() if authorization else ""
        if not hmac.compare_digest(supplied, expected):
            raise HTTPException(status_code=401, detail="Unauthorized")


def provider_settings() -> tuple[str, str, str]:
    base_url = os.getenv("LLM_BASE_URL", "https://api.groq.com/openai/v1").rstrip("/")
    api_key = os.getenv("LLM_API_KEY", "").strip()
    model = os.getenv("LLM_MODEL", "").strip()
    if not base_url.startswith("https://"):
        raise HTTPException(status_code=503, detail="Model provider must use HTTPS")
    if not api_key or not model:
        raise HTTPException(status_code=503, detail="Model provider is not configured")
    return base_url, api_key, model


async def call_model(messages: list[dict[str, str]]) -> str:
    base_url, api_key, model = provider_settings()
    timeout = httpx.Timeout(75.0, connect=15.0)
    payload: dict[str, Any] = {
        "model": model,
        "messages": messages,
        "temperature": 0.35,
    }
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            response = await client.post(
                f"{base_url}/chat/completions",
                headers={
                    "Authorization": f"Bearer {api_key}",
                    "Content-Type": "application/json",
                    "Accept": "application/json",
                },
                json=payload,
            )
            response.raise_for_status()
            data = response.json()
            content = data["choices"][0]["message"]["content"]
            if not isinstance(content, str) or not content.strip():
                raise ValueError("Model returned an empty response")
            return content.strip()
    except httpx.TimeoutException as exc:
        raise HTTPException(status_code=504, detail="Model provider timed out") from exc
    except httpx.HTTPStatusError as exc:
        # Never forward provider response bodies; they can contain internal details.
        raise HTTPException(status_code=502, detail=f"Model provider returned HTTP {exc.response.status_code}") from exc
    except (httpx.HTTPError, KeyError, IndexError, TypeError, ValueError) as exc:
        raise HTTPException(status_code=502, detail="Invalid response from model provider") from exc


async def enforce_rate_limit() -> None:
    """Small single-instance MVP guard; use a shared store for multi-instance deployments."""
    now = time.monotonic()
    async with _rate_limit_lock:
        while _request_timestamps and now - _request_timestamps[0] >= RATE_LIMIT_WINDOW_SECONDS:
            _request_timestamps.popleft()
        if len(_request_timestamps) >= RATE_LIMIT_MAX_REQUESTS:
            retry_after = max(1, int(RATE_LIMIT_WINDOW_SECONDS - (now - _request_timestamps[0])))
            raise HTTPException(
                status_code=429,
                detail="Слишком много запросов. Попробуйте немного позже.",
                headers={"Retry-After": str(retry_after)},
            )
        _request_timestamps.append(now)


async def orchestrate(request: AgentRunRequest) -> AgentRunResponse:
    selected = [agent for agent in request.agentIds if agent != "director"]
    if not selected:
        selected = ["researcher"]

    plan = await call_model([
        {
            "role": "system",
            "content": (
                "Ты ИИ-директор команды. Составь короткий план выполнения запроса пользователя. "
                "Учитывай только переданные роли специалистов. Не утверждай, что внешние действия "
                "уже выполнены. Не выдумывай факты и источники."
            ),
        },
        {
            "role": "user",
            "content": (
                f"Задача пользователя:\n{request.prompt}\n\n"
                f"Доступные специалисты:\n"
                + "\n".join(f"- {agent}: {AGENT_ROLES[agent]}" for agent in selected)
            ),
        },
    ])

    async def run_specialist(agent_id: str) -> tuple[str, str]:
        result = await call_model([
            {
                "role": "system",
                "content": (
                    f"Ты специалист команды AI Agent Team. Твоя роль: {AGENT_ROLES[agent_id]}. "
                    "Выполни свою часть задачи. Отделяй проверенные факты от предположений. "
                    "Если данных не хватает, прямо укажи ограничения. Не заявляй о публикации, "
                    "отправке сообщений, покупке или изменении внешних систем без инструмента и разрешения."
                ),
            },
            {
                "role": "user",
                "content": f"Запрос пользователя:\n{request.prompt}\n\nПлан директора:\n{plan}",
            },
        ])
        return agent_id, result

    specialist_results = await asyncio.gather(*(run_specialist(agent) for agent in selected))
    work_log = "\n\n".join(
        f"### {AGENT_ROLES[agent_id]}\n{result}"
        for agent_id, result in specialist_results
    )
    summary = await call_model([
        {
            "role": "system",
            "content": (
                "Ты главный ИИ-директор. Собери ответы специалистов в единый понятный результат на русском. "
                "Сохраняй важные ограничения, отмечай неподтверждённое. Не утверждай, что реальные внешние "
                "действия выполнены, если специалисты лишь подготовили инструкции или черновики."
            ),
        },
        {
            "role": "user",
            "content": (
                f"Исходная задача:\n{request.prompt}\n\nПлан:\n{plan}\n\n"
                f"Ответы специалистов:\n{work_log}"
            ),
        },
    ])

    artifacts = [
        AgentArtifact(
            title=AGENT_ROLES[agent_id].split(":")[0],
            description=result,
            type="text",
        )
        for agent_id, result in specialist_results
    ]
    return AgentRunResponse(status="completed", summary=summary, artifacts=artifacts)


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok", "service": "ai-agent-team-backend"}

 
@app.get("/ready")
async def readiness() -> dict[str, Any]:
    """Report whether the service can accept real agent runs without exposing secrets."""
    base_url = os.getenv("LLM_BASE_URL", "https://api.groq.com/openai/v1").rstrip("/")
    checks = {
        "app_auth": bool(os.getenv("APP_API_TOKEN", "").strip())
        or os.getenv("ALLOW_INSECURE_DEV", "").lower() == "true",
        "model_provider": (
            base_url.startswith("https://")
            and bool(os.getenv("LLM_API_KEY", "").strip())
            and bool(os.getenv("LLM_MODEL", "").strip())
        ),
    }
    is_ready = all(checks.values())
    return {
        "status": "ready" if is_ready else "not_ready",
        "service": "ai-agent-team-backend",
        "checks": checks,
    }


@app.post("/v1/agent-runs", response_model=AgentRunResponse)
async def create_agent_run(
    request: AgentRunRequest,
    _: None = Depends(authenticate),
    __: None = Depends(enforce_rate_limit),
) -> AgentRunResponse:
    return await orchestrate(request)
