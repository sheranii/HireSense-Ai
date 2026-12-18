"""ATS compatibility analyzer.

The score is an estimate produced by transparent rules. It is NOT the result
of any commercial applicant tracking system.
"""
from __future__ import annotations

import re
from typing import Any

from . import nlp as nlp_utils
from .parser import extract_skills, split_sections
from .sanitize import clean_text, word_count

_ACTION_VERBS = re.compile(
    r"\b(built|designed|developed|implemented|led|managed|improved|reduced|increased|created|launched|"
    r"automated|optimized|delivered|migrated|deployed|mentored|architected|analyzed|tested)\b", re.I)
_BULLET_LINE = re.compile(r"^\s*[\-\u2022*\u25aa\u25e6]\s+\S", re.M)


def _dim(label: str, score: int, maximum: int, notes: list[str]) -> dict[str, Any]:
    return {"label": label, "score": max(0, min(maximum, int(score))), "max": maximum, "notes": notes[:6]}


def _rec(title: str, detail: str, priority: str) -> dict[str, str]:
    return {"title": title, "detail": detail, "priority": priority}


def analyze_resume(raw_text: str, job_description: str | None = None) -> dict[str, Any]:
    text = clean_text(raw_text)
    job = clean_text(job_description) if job_description else None
    words = word_count(text)
    sections = split_sections(text)
    flags = {k: bool(sections.get(k)) for k in ("summary", "skills", "education", "experience", "projects")}
    resume_skills = extract_skills(text)
    lower = text.lower()

    # 1. Structure (20)
    structure = 0
    structure_notes: list[str] = []
    for key, weight in (("experience", 5), ("education", 4), ("skills", 4), ("projects", 3), ("summary", 2)):
        if flags[key]:
            structure += weight
        else:
            structure_notes.append(f"No clear '{key}' section heading was detected.")
    if flags["experience"] and flags["education"] and flags["skills"]:
        structure += 2
    if not structure_notes:
        structure_notes.append("All core sections were detected.")
    if structure < 20:
        structure_notes.append("Use standard headings so both humans and parsers can scan the resume quickly.")
    structure = min(20, structure)

    # 2. Relevant keywords (20)
    skill_points = min(14, len(resume_skills) * 2)
    verb_hits = len({m.group(0).lower() for m in _ACTION_VERBS.finditer(text)})
    verb_points = min(6, verb_hits)
    keyword_score = skill_points + verb_points
    keyword_notes = [f"{len(resume_skills)} recognised technical skills detected." if resume_skills
                     else "Few recognised technical skills were found.",
                     f"{verb_hits} distinct action verbs found." if verb_hits
                     else "Use action verbs (built, led, improved) to describe impact."]

    # 3. Section completeness (10)
    completeness = 0
    if flags["summary"] and sum(len(x.split()) for x in sections.get("summary", [])) >= 12:
        completeness += 2
    else:
        completeness += 1 if flags["summary"] else 0
    completeness += 2 if flags["skills"] and len(resume_skills) >= 3 else (1 if flags["skills"] else 0)
    completeness += 2 if flags["education"] else 0
    completeness += 2 if flags["experience"] else 0
    completeness += 2 if flags["projects"] else 0
    completeness = min(10, completeness)
    missing_sections = [k for k, v in flags.items() if not v]
    completeness_notes = (["Missing or thin sections: " + ", ".join(missing_sections)] if missing_sections
                          else ["Core sections are complete."])

    # 4. Readability (15)
    readability = 8
    readability_notes: list[str] = []
    if words < 150:
        readability = 4
        readability_notes.append(f"Resume is short ({words} words). Expand project and experience details.")
    elif words < 300:
        readability = 7
        readability_notes.append(f"Resume has {words} words. Aim for 400-800 words for a full one to two page resume.")
    elif words <= 1000:
        readability = 9
        readability_notes.append(f"Length is in a typical range ({words} words).")
    elif words <= 1300:
        readability = 6
        readability_notes.append(f"Resume is long ({words} words). Trim older or less relevant details.")
    else:
        readability = 4
        readability_notes.append(f"Resume is very long ({words} words). Recruiters scan quickly; keep it to two pages.")

    sents = [s for s in nlp_utils.sentences(text) if s]
    if sents:
        avg_len = sum(len(s.split()) for s in sents) / len(sents)
        if avg_len <= 28:
            readability += 3
            readability_notes.append(f"Average sentence length is {avg_len:.0f} words, which reads well.")
        else:
            readability += 1
            readability_notes.append(f"Average sentence length is {avg_len:.0f} words. Split long sentences.")
    bullets = len(_BULLET_LINE.findall(text))
    if bullets >= 4:
        readability += 3
    elif bullets >= 1:
        readability += 1
        readability_notes.append("Add more bullet points for achievements and responsibilities.")
    else:
        readability_notes.append("No bullet points detected. Bullets make impact statements easier to scan.")
    readability = min(15, readability)

    # 5. Formatting compatibility (15)
    formatting = 15
    formatting_notes: list[str] = []
    pipe_heavy = sum(1 for ln in text.split("\n") if ln.count("|") >= 2)
    if pipe_heavy >= 4:
        formatting -= 4
        formatting_notes.append("Several table-like rows detected. Simple single-column text parses more reliably.")
    if "\ufffd" in text or "??" in text:
        formatting -= 3
        formatting_notes.append("Some characters may not have been extracted correctly. Check special symbols.")
    long_lines = sum(1 for ln in text.split("\n") if len(ln) > 220)
    if long_lines >= 3:
        formatting -= 2
        formatting_notes.append("Some lines are very long. Break dense paragraphs into bullets.")
    if re.search(r"\t{2,}| {5,}\S", text):
        formatting_notes.append("Multiple columns or heavy spacing detected. Verify the text order is correct.")
        formatting -= 1
    if not formatting_notes:
        formatting_notes.append("Plain text extraction looks clean and parser friendly.")
    formatting = max(0, formatting)

    # 6. Job skill alignment (20)
    alignment_notes: list[str] = []
    if not job:
        alignment_score = 10
        alignment_notes.append("No target job selected. Select a job to evaluate skill alignment.")
    else:
        job_skills = extract_skills(job)
        if not job_skills:
            alignment_score = 10
            alignment_notes.append("No technical skills were recognised in the job description.")
        else:
            job_lower = job.lower()
            covered = [s for s in job_skills if s in resume_skills or
                       re.search(r"(?<![a-z0-9+#])" + re.escape(s.lower()) + r"(?![a-z0-9+#])", lower)]
            missing = [s for s in job_skills if s not in covered]
            alignment_score = round(20 * len(covered) / len(job_skills))
            alignment_notes.append(f"{len(covered)} of {len(job_skills)} recognised job skills appear in the resume.")
            if missing:
                alignment_notes.append("Not detected yet: " + ", ".join(missing[:8]))
            # Keywords used in the job text but absent from the resume (non-skill words)
            job_terms = {w for w in re.findall(r"[a-z][a-z+.#-]{3,}", job_lower)
                         if w not in {"with", "that", "this", "from", "will", "your", "have", "been", "they", "them", "their", "about", "into"}}
            missing_terms = sorted(t for t in job_terms if t not in lower)[:5]
            if missing_terms:
                alignment_notes.append("Consider naturally using job terms: " + ", ".join(missing_terms))
        alignment_score = max(0, min(20, alignment_score))

    breakdown = {
        "engine": nlp_utils.engine_name(),
        "structure": _dim("Resume structure", structure, 20, structure_notes),
        "keywords": _dim("Relevant keywords", keyword_score, 20, keyword_notes),
        "completeness": _dim("Section completeness", completeness, 10, completeness_notes),
        "readability": _dim("Readability", readability, 15, readability_notes),
        "formatting": _dim("Formatting compatibility", formatting, 15, formatting_notes),
        "skill_alignment": _dim("Job skill alignment", alignment_score, 20, alignment_notes),
    }
    total = structure + keyword_score + completeness + readability + formatting + alignment_score

    recommendations: list[dict[str, str]] = []
    if missing_sections:
        recommendations.append(_rec("Add missing section headings",
                                   "Add clear headings for: " + ", ".join(missing_sections) + ".", "HIGH"))
    if len(resume_skills) < 6:
        recommendations.append(_rec("List more concrete technical skills",
                                   "Name the languages, frameworks, databases and tools you actually used, with context.", "HIGH"))
    if bullets < 3:
        recommendations.append(_rec("Use achievement bullet points",
                                   "Start each bullet with an action verb and add a measurable result where possible.", "MEDIUM"))
    if words < 300:
        recommendations.append(_rec("Add depth to your experience and projects",
                                   "For each project, describe the problem, your part, the stack and the outcome.", "MEDIUM"))
    if job and alignment_score < 14:
        recommendations.append(_rec("Highlight job-relevant skills",
                                   "Move the skills required by the job into your summary, skills and project bullets.", "HIGH"))
    if pipe_heavy >= 4 or long_lines >= 3:
        recommendations.append(_rec("Simplify the layout",
                                   "Use a single-column layout with short bullet lines and standard headings.", "LOW"))
    if not recommendations:
        recommendations.append(_rec("Tailor for each application",
                                   "Your resume parses well. Adjust the summary and top skills for each target role.", "LOW"))

    return {
        "engine": nlp_utils.engine_name(),
        "ats_score": max(0, min(100, int(total))),
        "breakdown": breakdown,
        "recommendations": recommendations,
        "disclaimer": "Estimated compatibility score from a rule-based analysis. It is not the result of any commercial ATS.",
    }
