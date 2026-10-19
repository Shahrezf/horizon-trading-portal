"""Horizon AI service.

Version 1: contract stub only (task T17). Version 2 adds indicator maths and the
model -> LLM -> template fallback chain (FR-10, FR-11).
Only the Spring Boot backend calls this service; it is never exposed to browsers.
"""

from fastapi import FastAPI

from app.schemas import AdvisorRequest, AdvisorResponse, Indicator

app = FastAPI(
    title="Horizon AI Service",
    version="0.1.0",
    description="Educational, practice-only market explanations. Not financial advice.",
)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP", "service": "horizon-ai-service", "contractVersion": "v1"}


@app.post("/v1/explain", response_model=AdvisorResponse)
def explain(req: AdvisorRequest) -> AdvisorResponse:
    """Stub that returns a contract-valid response so the backend can integrate early."""
    return AdvisorResponse(
        request_id=req.request_id,
        asset_symbol=req.asset_symbol.upper(),
        explanation=(
            f"The advisor for {req.asset_symbol.upper()} is not enabled yet. "
            "In version 2 this explains momentum, moving averages, RSI, volume and volatility."
        ),
        indicators=[
            Indicator(name="momentum", value=None, signal="unknown", label="Momentum: n/a"),
        ],
        source="stub",
    )
