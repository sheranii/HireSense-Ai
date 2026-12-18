from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)

RESUME = """Jane Doe
jane@example.com

SUMMARY
Backend engineer focused on reliable APIs.

SKILLS
Java, Spring Boot, PostgreSQL

EXPERIENCE
Backend Engineer, Acme GmbH 2021 - 2024
- Built REST APIs in Java and Spring Boot

EDUCATION
BSc Computer Science, Example University
"""


def test_health_endpoint():
    r = client.get("/health")
    assert r.status_code == 200
    body = r.json()
    assert body["status"] == "ok"
    assert body["engine"] in {"ai-spacy", "ai-regex"}


def test_parse_endpoint():
    r = client.post("/api/v1/resume/parse", json={"text": RESUME})
    assert r.status_code == 200
    data = r.json()
    assert data["contact"]["email"] == "jane@example.com"
    assert "Java" in data["skills"]


def test_analyze_endpoint():
    r = client.post("/api/v1/resume/analyze", json={"text": RESUME, "job_description": "Java Spring Boot developer"})
    assert r.status_code == 200
    data = r.json()
    assert 0 <= data["ats_score"] <= 100
    assert "breakdown" in data and "recommendations" in data


def test_match_and_skill_gap_endpoints():
    payload = {
        "resume_text": RESUME,
        "job_text": "Java Spring Boot backend role",
        "job_skills": [{"name": "Java", "weight": 3.0, "required": True}, {"name": "Kubernetes", "weight": 1.0, "required": False}],
        "candidate_skills": [{"name": "Java"}],
    }
    r = client.post("/api/v1/match", json=payload)
    assert r.status_code == 200
    assert r.json()["overall_score"] > 0

    r = client.post("/api/v1/skill-gap", json={**payload, "job_title": "Backend Engineer"})
    assert r.status_code == 200
    assert [m["name"] for m in r.json()["missing_skills"]] == ["Kubernetes"]


def test_interview_endpoint():
    r = client.post("/api/v1/interview/questions", json={
        "resume_text": RESUME, "job_title": "Backend Engineer",
        "skills": ["Java"], "missing_skills": ["Docker"], "projects": []})
    assert r.status_code == 200
    body = r.json()
    assert body["provider"] in {"template", "openai"}
    assert len(body["questions"]) >= 10


def test_validation_rejects_oversized_payload():
    r = client.post("/api/v1/resume/parse", json={"text": "x" * 100_001})
    assert r.status_code == 422
