"""HireSense AI microservice - FastAPI entrypoint."""
from __future__ import annotations

import logging
import os
from typing import Any

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from . import ats, interview, matching, nlp, parser
from .sanitize import clean_text

logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"), format="%(asctime)s %(levelname)s %(name)s - %(message)s")
log = logging.getLogger("hiresense.ai")

app = FastAPI(
    title="HireSense AI Service",
    version="1.0.0",
    description="Resume parsing, ATS compatibility analysis, hybrid job matching, skill gap and interview preparation.",
)

MAX_TEXT = 100_000


class ResumeRequest(BaseModel):
    text: str = Field(default="", max_length=MAX_TEXT)


class AnalyzeRequest(BaseModel):
    text: str = Field(default="", max_length=MAX_TEXT)
    job_description: str | None = Field(default=None, max_length=40_000)


class JobSkill(BaseModel):
    name: str = Field(max_length=80)
    weight: float = 1.0
    required: bool = True
    aliases: str | list[str] | None = None


class CandidateSkill(BaseModel):
    name: str = Field(max_length=80)
    proficiency: str | None = None
    source: str | None = None


class MatchRequest(BaseModel):
    resume_text: str = Field(default="", max_length=MAX_TEXT)
    job_text: str = Field(default="", max_length=MAX_TEXT)
    job_skills: list[JobSkill] = Field(default_factory=list, max_length=50)
    candidate_skills: list[CandidateSkill] = Field(default_factory=list, max_length=100)
    projects: list[Any] = Field(default_factory=list, max_length=20)


class SkillGapRequest(BaseModel):
    resume_text: str = Field(default="", max_length=MAX_TEXT)
    job_title: str = Field(default="", max_length=200)
    job_description: str = Field(default="", max_length=MAX_TEXT)
    job_skills: list[JobSkill] = Field(default_factory=list, max_length=50)
    candidate_skills: list[Any] = Field(default_factory=list, max_length=100)


class InterviewRequest(BaseModel):
    resume_text: str = Field(default="", max_length=MAX_TEXT)
    job_title: str = Field(default="", max_length=200)
    job_description: str = Field(default="", max_length=MAX_TEXT)
    skills: list[str] = Field(default_factory=list, max_length=40)
    missing_skills: list[str] = Field(default_factory=list, max_length=40)
    projects: list[Any] = Field(default_factory=list, max_length=20)


@app.exception_handler(Exception)
async def unhandled_exception_handler(request: Request, exc: Exception) -> JSONResponse:
    log.exception("Unhandled error on %s %s", request.method, request.url.path)
    return JSONResponse(status_code=500, content={"detail": "Internal AI service error"})


@app.get("/health")
def health() -> dict[str, Any]:
    return {
        "status": "ok",
        "spacy_model": nlp.engine_name() == "ai-spacy",
        "engine": nlp.engine_name(),
        "interview_provider": interview.provider_name(),
    }


@app.post("/api/v1/resume/parse")
def parse_resume(req: ResumeRequest) -> dict[str, Any]:
    return parser.parse_resume(req.text)


@app.post("/api/v1/resume/analyze")
def analyze_resume(req: AnalyzeRequest) -> dict[str, Any]:
    return ats.analyze_resume(req.text, req.job_description)


@app.post("/api/v1/match")
def match(req: MatchRequest) -> dict[str, Any]:
    return matching.match(req.model_dump())


@app.post("/api/v1/skill-gap")
def skill_gap(req: SkillGapRequest) -> dict[str, Any]:
    return matching.skill_gap(req.model_dump())


@app.post("/api/v1/interview/questions")
def interview_questions(req: InterviewRequest) -> dict[str, Any]:
    payload = req.model_dump()
    # Extra guard: cap very large resumes before any provider sees them.
    payload["resume_text"] = clean_text(payload.get("resume_text", ""))[:12_000]
    return interview.generate_questions(payload)
