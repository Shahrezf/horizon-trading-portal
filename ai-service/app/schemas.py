"""Advisor contract v1. Mirrors docs/contracts/advisor-v1.schema.json (NFR-10).

Any change here is a contract change: bump the version and update the JSON schema
and the Spring Boot client in the same pull request.
"""

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field

CONTRACT_VERSION = "v1"
DISCLAIMER = "Practice tool only. This is an educational explanation, not financial advice."


class PricePoint(BaseModel):
    ts: datetime
    close: float = Field(gt=0)
    volume: float | None = Field(default=None, ge=0)


class AdvisorRequest(BaseModel):
    request_id: str = Field(min_length=1, max_length=64)
    asset_symbol: str = Field(min_length=1, max_length=16, examples=["BTC"])
    question: str = Field(min_length=1, max_length=500)
    prices: list[PricePoint] = Field(default_factory=list, max_length=1000)


class Indicator(BaseModel):
    name: Literal["momentum", "sma_crossover", "rsi", "volume", "volatility"]
    value: float | None
    signal: Literal["bullish", "bearish", "neutral", "unknown"]
    label: str


class AdvisorResponse(BaseModel):
    contract_version: Literal["v1"] = CONTRACT_VERSION
    request_id: str
    asset_symbol: str
    explanation: str
    indicators: list[Indicator]
    source: Literal["model", "llm", "template", "stub"]
    disclaimer: str = DISCLAIMER
