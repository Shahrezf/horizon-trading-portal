# ai-service (FastAPI, Python 3.12)

Version 1 is a **contract stub** (task T17): `POST /v1/explain` returns a valid
`AdvisorResponse` with `source: "stub"` so the backend can integrate early.
Version 2 adds indicator maths (pandas) and the fallback chain.

## Run and test

```bash
cd ai-service
python -m venv .venv && source .venv/bin/activate   # Windows: .venv\Scripts\activate
pip install -r requirements.txt -r requirements-dev.txt
uvicorn app.main:app --reload    # http://localhost:8000/docs
pytest
ruff check . && ruff format --check .
```

## Contract

`app/schemas.py` mirrors `docs/contracts/advisor-v1.schema.json`. Change both in
the same PR.

## Fallback chain (agreed for v2)

1. FastAPI tries the indicator model; on error it calls the LLM itself and sets
   `source: "llm"`.
2. Spring Boot calls this service with a **5-second timeout**. On timeout or error
   it returns a template explanation built from cached indicators with
   `source: "template"` and logs it (TC020, TC027).
