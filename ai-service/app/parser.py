"""Resume parser: turns raw resume text into structured sections."""
from __future__ import annotations

import re
from typing import Any

from . import nlp as nlp_utils
from .sanitize import clean_text
from .skills import PATTERNS

_EMAIL = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")
_PHONE = re.compile(r"(\+?\d[\d\s().-]{7,}\d)")
_LINK = re.compile(r"(https?://[^\s,;]+|(?:www\.)?(?:linkedin|github)\.com/[^\s,;]+)", re.I)
_YEARS = re.compile(r"(19|20)\d{2}")
_RANGE = re.compile(r"((?:19|20)\d{2})\s*(?:-|–|—|to)\s*((?:19|20)\d{2}|present|current)", re.I)
_DEGREE = re.compile(r"\b(b\.?sc|b\.?tech|b\.?e\.?|bachelor|m\.?sc|m\.?tech|master|mba|ph\.?d|doctorate|diploma|associate)\b", re.I)
_INSTITUTION = re.compile(r"\b(university|college|institute|school|academy|polytechnic)\b", re.I)

_HEADINGS: dict[str, re.Pattern[str]] = {
    "experience": re.compile(r"^(professional |work |relevant |employment )?(experience|employment( history)?|work history)$", re.I),
    "education": re.compile(r"^(education|academic background|qualifications|academic qualifications)$", re.I),
    "projects": re.compile(r"^(projects?|personal projects?|key projects?|selected projects?|portfolio)$", re.I),
    "skills": re.compile(r"^(technical skills?|skills?|core skills?|key skills?|technologies|tech stack|competencies)$", re.I),
    "summary": re.compile(r"^(professional summary|summary|profile|professional profile|objective|career objective|about( me)?)$", re.I),
    "certifications": re.compile(r"^(certifications?|licenses?( & certifications?)?|courses?|training)$", re.I),
    "achievements": re.compile(r"^(achievements?|awards?( & honors?)?|honors?|accomplishments?|publications?)$", re.I),
}


def extract_skills(text: str) -> list[str]:
    """Return canonical skill names found in the text, using whole-word matching."""
    lower = (text or "").lower()
    found: list[str] = []
    for name, aliases in PATTERNS:
        for alias in aliases:
            pattern = r"(?<![a-z0-9+#])" + re.escape(alias) + r"(?![a-z0-9+#])"
            if re.search(pattern, lower):
                found.append(name)
                break
    return found


def skills_with_evidence(text: str) -> list[dict[str, Any]]:
    lower = (text or "").lower()
    out = []
    for name, aliases in PATTERNS:
        for alias in aliases:
            pattern = r"(?<![a-z0-9+#])" + re.escape(alias) + r"(?![a-z0-9+#])"
            if re.search(pattern, lower):
                out.append({"name": name, "matched_alias": alias})
                break
    return out


def _heading_key(line: str) -> str | None:
    plain = re.sub(r"^[#>*\-\u2022\s]+", "", line).strip()
    plain = re.sub(r"[:\s]+$", "", plain)
    if not plain or len(plain) > 45:
        return None
    for key, pattern in _HEADINGS.items():
        if pattern.match(plain):
            return key
    return None


def split_sections(text: str) -> dict[str, list[str]]:
    sections: dict[str, list[str]] = {"header": []}
    current = "header"
    for raw in text.split("\n"):
        line = raw.strip()
        if not line:
            continue
        key = _heading_key(line)
        if key:
            current = key
            sections.setdefault(current, [])
            # "Skills: Java, Python" style heading with inline content
            inline = re.sub(r"^[^:]{2,40}:\s*", "", line)
            if inline != line and inline.strip() and not _heading_key(inline):
                sections[current].append(inline.strip())
            continue
        sections.setdefault(current, []).append(line)
    return sections


def _bullets(lines: list[str]) -> list[str]:
    return [re.sub(r"^[\-\u2022*\u25aa\u25e6>]\s*", "", ln).strip() for ln in lines if ln.strip()]


def _entries(lines: list[str]) -> list[list[str]]:
    entries: list[list[str]] = []
    current: list[str] = []
    for ln in lines:
        is_bullet = bool(re.match(r"^[\-\u2022*\u25aa\u25e6]\s+", ln.strip()))
        if not is_bullet and current and not ln.strip().startswith(("|", ",")):
            entries.append(current)
            current = []
        current.append(ln)
    if current:
        entries.append(current)
    return entries


def _parse_education(lines: list[str]) -> list[dict[str, Any]]:
    out = []
    for block in _entries(lines)[:6]:
        joined = " ".join(b.strip() for b in block).strip()
        if not joined:
            continue
        years = _RANGE.search(joined)
        year_list = _YEARS.findall(joined)
        degree_m = _DEGREE.search(joined)
        institution = joined
        if "," in joined:
            parts = [p.strip() for p in joined.split(",")]
            inst_parts = [p for p in parts if _INSTITUTION.search(p)]
            if inst_parts:
                institution = inst_parts[0]
        elif not _INSTITUTION.search(institution):
            institution = joined[:120]
        else:
            m = re.search(r"([A-Z][A-Za-z&.\s]+(?:University|College|Institute|School|Academy|Polytechnic))", joined)
            if m:
                institution = m.group(1).strip()
        out.append({
            "institution": institution[:160],
            "degree": degree_m.group(0) if degree_m else None,
            "field": None,
            "start_year": years.group(1) if years else (year_list[0] if year_list else None),
            "end_year": years.group(2) if years else (year_list[-1] if len(year_list) > 1 else None),
            "details": joined[:300],
        })
    return out


def _split_title_company(line: str) -> tuple[str, str]:
    # Remove date ranges first so "Title, Company 2021 - 2024" does not split on the dash.
    cleaned = _RANGE.sub("", line)
    cleaned = re.sub(r"[\s(\[]*((?:19|20)\d{2})[\s)\]]*$", "", cleaned).strip(" ,-–|")
    for sep in (" at ", " | ", ", ", " – ", " - "):
        if sep in cleaned:
            left, right = cleaned.split(sep, 1)
            if left.strip() and right.strip():
                return left.strip()[:120], right.strip()[:120]
    return cleaned.strip()[:120], ""


def _parse_experience(lines: list[str]) -> list[dict[str, Any]]:
    out = []
    for block in _entries(lines)[:6]:
        head = block[0].strip()
        title, company = _split_title_company(head)
        dates = _RANGE.search(head) or _RANGE.search(" ".join(block[:2]))
        highlights = [b[:500] for b in _bullets(block[1:])][:8]
        out.append({
            "title": title,
            "company": company,
            "start_date": dates.group(1) if dates else None,
            "end_date": dates.group(2) if dates else None,
            "highlights": highlights,
        })
    return out


def _parse_projects(lines: list[str]) -> list[dict[str, Any]]:
    out = []
    for block in _entries(lines)[:6]:
        head = re.sub(r"^[\-\u2022*\u25aa\u25e6]\s*", "", block[0]).strip()
        name, desc = head, ""
        for sep in (" – ", " - ", ": ", " | "):
            if sep in head:
                name, desc = head.split(sep, 1)
                break
        body = desc + " " + " ".join(_bullets(block[1:]))
        body = re.sub(r"\s+", " ", body).strip()
        out.append({
            "name": name.strip()[:140] or "Project",
            "description": body[:600],
            "technologies": extract_skills(head + " " + body),
        })
    return out


def parse_resume(raw_text: str) -> dict[str, Any]:
    text = clean_text(raw_text)
    sections = split_sections(text)

    contact = {
        "email": (m.group(0) if (m := _EMAIL.search(text)) else None),
        "phone": (m.group(1).strip() if (m := _PHONE.search(text)) else None),
        "links": list(dict.fromkeys(_LINK.findall(text)))[:5],
    }

    summary_lines = sections.get("summary", [])
    if not summary_lines:
        header_body = [ln for ln in sections.get("header", [])[1:] if len(ln.split()) > 6]
        summary_lines = header_body[:2]
    summary = " ".join(summary_lines).strip()[:800] or None

    taxonomy_skills = extract_skills(text)
    extra_skills: list[str] = []
    for line in sections.get("skills", []):
        for token in re.split(r"[,;|/\u2022]| {2,}", line):
            tok = token.strip(" .-").strip()
            if 1 < len(tok) <= 40 and len(tok.split()) <= 5 and not re.match(r"(?i)^(and|or|with|using|strong|experience|years?)\b", tok):
                if tok.lower() not in {s.lower() for s in taxonomy_skills + extra_skills}:
                    extra_skills.append(tok)
    skills = taxonomy_skills + extra_skills[:15]

    certifications = [c[:200] for c in _bullets(sections.get("certifications", []))][:12]
    achievements = [a[:300] for a in _bullets(sections.get("achievements", []))][:12]

    return {
        "engine": nlp_utils.engine_name(),
        "contact": contact,
        "summary": summary,
        "skills": skills,
        "education": _parse_education(sections.get("education", [])),
        "experience": _parse_experience(sections.get("experience", [])),
        "projects": _parse_projects(sections.get("projects", [])),
        "certifications": certifications,
        "achievements": achievements,
        "section_flags": {
            "summary": bool(sections.get("summary")),
            "skills": bool(sections.get("skills")),
            "education": bool(sections.get("education")),
            "experience": bool(sections.get("experience")),
            "projects": bool(sections.get("projects")),
        },
    }
