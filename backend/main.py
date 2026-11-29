from fastapi import FastAPI

app = FastAPI(
    title="Todak API",
    version="Kor01",
    description="Todak Android app backend API",
)


@app.get("/", tags=["system"])
def read_root() -> dict[str, str]:
    return {
        "name": "Todak API",
        "version": "Kor01",
        "docs": "/docs",
        "health": "/health",
    }


@app.get("/health", tags=["system"])
def health_check() -> dict[str, str]:
    return {"status": "ok"}
