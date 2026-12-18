"""Hybrid job matching and skill gap analysis.

Weights (documented in docs/architecture.md):
  overall = 0.65 * skill_score + 0.35 * text_score
Personal data is redacted before any text similarity is computed.
"""
from __future__ import annotations

import math
import re
from typing import Any

from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity

from .sanitize import clean_text, detect_injection, redact_personal_info
from .skills import PATTERNS

SKILL_WEIGHT = 0.65
TEXT_WEIGHT = 0.35

_ALIAS_MAP: dict[str, list[str]] = {}
for _name, _aliases in PATTERNS:
    _ALIAS_MAP[_name.lower()] = [a.lower() for a in _aliases]


def _contains(text_lower: str, term: str) -> bool:
    if not term:
        return False
    pattern = r"(?<![a-z0-9+#])" + re.escape(term.lower()) + r"(?![a-z0-9+#])"
    return re.search(pattern, text_lower) is not None


def _skill_in_text(text_lower: str, name: str, aliases: str | list | tuple | None = None) -> bool:
    candidates = [name]
    if aliases:
        if isinstance(aliases, str):
            candidates += [a.strip() for a in aliases.split("|") if a.strip()]
        else:
            candidates += [str(a).strip() for a in aliases if str(a).strip()]
    candidates += _ALIAS_MAP.get(name.lower(), [])
    return any(_contains(text_lower, c) for c in candidates)


def tfidf_similarity(resume_text: str, job_text: str) -> float:
    """Cosine similarity of TF-IDF vectors (unigrams + bigrams). Returns 0..1."""
    a = redact_personal_info(resume_text)
    b = redact_personal_info(job_text)
    if not a.strip() or not b.strip():
        return 0.0
    try:
        vectorizer = TfidfVectorizer(
            lowercase=True,
            stop_words="english",
            ngram_range=(1, 2),
            sublinear_tf=True,
            max_features=20_000,
            token_pattern=r"(?u)\b[a-zA-Z][a-zA-Z0-9+#.]{1,}\b",
        )
        matrix = vectorizer.fit_transform([a, b])
        sim = float(cosine_similarity(matrix[0], matrix[1])[0][0])
        return max(0.0, min(1.0, sim)) if math.isfinite(sim) else 0.0
    except ValueError:
        return 0.0  # empty vocabulary (e.g. only stop words)


def match(payload: dict[str, Any]) -> dict[str, Any]:
    resume_text = clean_text(payload.get("resume_text", ""))
    job_text = clean_text(payload.get("job_text", ""))
    job_skills = payload.get("job_skills") or []
    candidate_skills = payload.get("candidate_skills") or []
    projects = payload.get("projects") or []

    resume_lower = redact_personal_info(resume_text).lower()
    job_lower = job_text.lower()
    cand_names = {str(s.get("name", "")).lower() for s in candidate_skills if isinstance(s, dict)}

    matched: list[dict[str, Any]] = []
    missing: list[dict[str, Any]] = []
    total_w = 0.0
    matched_w = 0.0
    for js in job_skills:
        if not isinstance(js, dict):
            continue
        name = str(js.get("name", "")).strip()
        if not name:
            continue
        try:
            weight = float(js.get("weight", 1.0) or 1.0)
        except (TypeError, ValueError):
            weight = 1.0
        weight = max(0.1, min(3.0, weight))
        required = js.get("required", True)
        required = True if required is None else bool(required)
        total_w += weight
        listed = name.lower() in cand_names
        in_text = _skill_in_text(resume_lower, name, js.get("aliases"))
        entry: dict[str, Any] = {"name": name, "required": required, "weight": weight}
        if listed or in_text:
            matched_w += weight
            if listed and in_text:
                entry["evidence"] = "Listed in candidate skills and found in the resume text"
            elif listed:
                entry["evidence"] = "Listed in candidate skills"
            else:
                entry["evidence"] = "Found in resume text"
            matched.append(entry)
        else:
            entry["evidence"] = "Not found in the resume or candidate skills"
            missing.append(entry)

    skill_score = (matched_w / total_w * 100.0) if total_w > 0 else 0.0
    sim = tfidf_similarity(resume_text, job_text)
    text_score = sim * 100.0
    overall = SKILL_WEIGHT * skill_score + TEXT_WEIGHT * text_score

    # Show which projects support the job requirements.
    relevant_projects: list[dict[str, Any]] = []
    job_skill_names = [str(js.get("name")) for js in job_skills if isinstance(js, dict) and js.get("name")]
    for p in projects:
        if isinstance(p, dict):
            blob = " ".join(str(p.get(k, "")) for k in ("name", "description", "technologies")).lower()
            pname = str(p.get("name") or "Project")
        elif isinstance(p, str):
            blob, pname = p.lower(), p
        else:
            continue
        hits = [s for s in job_skill_names if _contains(blob, s)]
        if hits:
            relevant_projects.append({"name": pname, "skills": hits})

    # Non-skill keywords shared with the job add explanation depth.
    stop = {"with", "that", "this", "from", "will", "your", "have", "been", "they", "them", "their", "about", "into", "role", "team"}
    job_terms = [w for w in re.findall(r"[a-z][a-z+.#-]{3,}", redact_personal_info(job_text).lower()) if w not in stop]
    resume_terms = set(re.findall(r"[a-z][a-z+.#-]{3,}", resume_lower))
    shared_terms = sorted({w for w in job_terms if w in resume_terms} - {n.lower() for n in job_skill_names})[:10]

    needs_review: list[str] = []
    if missing:
        needs_review.append("Confirm whether these missing skills are truly absent: " + ", ".join(m["name"] for m in missing))
    else:
        needs_review.append("All listed job skills were found. Verify depth of experience during the interview.")
    if text_score < 25:
        needs_review.append("Low text similarity: the resume may not describe work relevant to this role, or uses different wording.")
    if total_w == 0:
        needs_review.append("The job has no weighted skills, so the score relies on text similarity only.")
    if detect_injection(resume_text) or detect_injection(job_text):
        needs_review.append("Unusual instruction-like text was detected and ignored. Review the document manually.")
    needs_review.append("This score is advisory. A human recruiter must review the application and make the decision.")

    matched_names = [m["name"] for m in matched]
    missing_names = [m["name"] for m in missing]
    summary = (
        f"Matched {len(matched)} of {len(job_skills)} listed job skills ({skill_score:.0f}% by weight) "
        f"with {text_score:.0f}% TF-IDF text similarity."
    )

    return {
        "engine": "ai-hybrid-tfidf",
        "overall_score": round(overall, 2),
        "skill_score": round(skill_score, 2),
        "text_score": round(text_score, 2),
        "semantic_score": None,
        "matched_skills": matched,
        "missing_skills": missing,
        "explanation": {
            "method": "ai-hybrid-tfidf",
            "weights": {"skills": SKILL_WEIGHT, "text": TEXT_WEIGHT},
            "summary": summary,
            "matched_skills": matched_names,
            "missing_skills": missing_names,
            "shared_keywords": shared_terms,
            "relevant_projects": relevant_projects,
            "needs_manual_review": needs_review,
            "privacy": "Names, contact details, links and sensitive personal lines were removed before matching.",
            "disclaimer": "Advisory score from a hybrid keyword and TF-IDF model. It is not a hiring decision.",
        },
        "needs_review": True,
    }


LEARNING_TOPICS: dict[str, list[str]] = {
    "Java": ["Core language: collections, streams, generics", "Concurrency basics and the JVM memory model", "Build a REST API with Spring Boot and JUnit tests"],
    "Spring Boot": ["Dependency injection and auto-configuration", "REST controllers, validation and error handling", "Spring Data JPA and transactions"],
    "Python": ["Syntax, data structures and comprehensions", "Virtual environments, typing and packaging", "Build a small CLI or API project with tests"],
    "FastAPI": ["Pydantic models and request validation", "Dependency injection and routers", "Async endpoints and OpenAPI docs"],
    "PostgreSQL": ["Schema design, keys and normalisation", "Joins, indexes and EXPLAIN plans", "Transactions and isolation levels"],
    "Docker": ["Images, layers and Dockerfiles", "Volumes, networks and Compose", "Containerise a small web service"],
    "Kubernetes": ["Pods, deployments and services", "ConfigMaps, secrets and probes", "Deploy a demo app with manifests"],
    "React": ["Components, props and state", "Hooks and effects", "Data fetching, forms and testing"],
    "TypeScript": ["Types, interfaces and generics", "Narrowing and utility types", "Type a small React or Node project"],
    "Machine Learning": ["Supervised learning workflow and metrics", "Train/test split, cross-validation, overfitting", "Train and evaluate a model with scikit-learn"],
    "AWS": ["Core services: compute, storage, networking", "IAM roles and least privilege", "Deploy a small service with infrastructure as code"],
    "System Design": ["Requirements, estimation and API design", "Caching, queues and consistency trade-offs", "Write a design doc for a familiar system"],
    "Data Structures": ["Arrays, maps, stacks, queues, trees, graphs", "Complexity analysis", "Solve 20 curated problems with explanations"],
    "REST APIs": ["Resources, verbs and status codes", "Pagination, filtering and versioning", "Design and document an API with OpenAPI"],
    "SQL": ["SELECT, joins and aggregation", "Subqueries and window functions", "Optimise a slow query with indexes"],
}


def skill_gap(payload: dict[str, Any]) -> dict[str, Any]:
    resume_text = clean_text(payload.get("resume_text", ""))
    resume_lower = redact_personal_info(resume_text).lower()
    job_title = str(payload.get("job_title", "this role"))
    job_skills = [s for s in (payload.get("job_skills") or []) if isinstance(s, dict) and s.get("name")]
    candidate_skills = {str(s).lower() for s in (payload.get("candidate_skills") or []) if isinstance(s, str)}
    for cs in payload.get("candidate_skills") or []:
        if isinstance(cs, dict) and cs.get("name"):
            candidate_skills.add(str(cs["name"]).lower())

    missing: list[dict[str, Any]] = []
    for js in job_skills:
        name = str(js["name"]).strip()
        if name.lower() in candidate_skills or _skill_in_text(resume_lower, name, js.get("aliases")):
            continue
        missing.append({"name": name, "required": bool(js.get("required", True)), "weight": float(js.get("weight", 1.0) or 1.0)})
    missing.sort(key=lambda m: (not m["required"], -m["weight"]))

    learning_path = []
    roadmap = []
    projects = []
    for idx, m in enumerate(missing, start=1):
        skill = m["name"]
        topics = LEARNING_TOPICS.get(skill, [
            f"{skill}: core concepts and terminology",
            f"{skill}: hands-on practice with small exercises",
            f"{skill}: common patterns, testing and pitfalls",
        ])
        learning_path.append({
            "skill": skill,
            "priority": "HIGH" if m["required"] else "MEDIUM",
            "topics": topics,
            "resource_hint": f"Official {skill} documentation, a free introductory course, and one small practice project.",
        })
        weeks = "1-2" if idx <= 2 else "2-3"
        roadmap.append({
            "phase": idx,
            "weeks": weeks,
            "focus": f"Build working knowledge of {skill}",
            "topics": topics[:2],
            "outcome": f"A small tested demo using {skill}, with a README that explains design choices and trade-offs.",
        })
        if len(projects) < 3:
            projects.append({
                "title": f"Portfolio project: {skill} for {job_title}",
                "description": f"Build a small, tested feature with {skill} that relates to the {job_title} role. "
                               "Document the problem, design, trade-offs and verification. Add the result to your resume.",
                "skills": [skill],
            })

    if not roadmap:
        roadmap.append({
            "phase": 1,
            "weeks": "1",
            "focus": "Deepen existing strengths and prepare interview stories",
            "topics": ["System design for the role", "Mock interviews", "Portfolio polish"],
            "outcome": "Ready for interviews with concrete, measurable project stories.",
        })
        projects.append({
            "title": "Portfolio deep-dive",
            "description": "Upgrade your strongest project with tests, monitoring and an architecture note.",
            "skills": [],
        })

    return {
        "engine": "ai-skill-gap",
        "job_title": job_title,
        "missing_skills": missing,
        "learning_path": learning_path,
        "roadmap": roadmap,
        "projects": projects,
    }
