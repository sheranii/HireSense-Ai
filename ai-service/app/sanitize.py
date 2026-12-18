"""Input hygiene for untrusted resume and job text."""
from __future__ import annotations

import re

MAX_CHARS = 80_000

_EMAIL = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")
_PHONE = re.compile(r"(\+?\d[\d\s().-]{7,}\d)")
_URL = re.compile(r"(https?://\S+|www\.\S+|(?:linkedin|github)\.com/\S+)", re.I)
_CONTROL = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")

# Lines that often carry sensitive or personal data. Matching must not use them.
_SENSITIVE_LINE = re.compile(
    r"^\s*(date of birth|dob|birth\s*date|age|gender|sex|marital status|nationality|religion|"
    r"disability|ethnicity|race|passport|visa status|social security|photo)\b.*$",
    re.I,
)

# Heuristics for prompt-injection attempts embedded in resume or job text.
_INJECTION = re.compile(
    r"(ignore (all |any )?(previous|prior|above) instructions|disregard (the )?(system|previous) prompt|"
    r"system prompt|you are now|act as (an? )?(admin|system|developer)|reveal (your|the) (prompt|instructions)|"
    r"override (the )?(rules|instructions)|<\s*/?\s*(system|assistant)\s*>|jailbreak)",
    re.I,
)


def clean_text(text: str | None) -> str:
    if not text:
        return ""
    text = _CONTROL.sub(" ", str(text))
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    if len(text) > MAX_CHARS:
        text = text[:MAX_CHARS]
    return text.strip()


def redact_personal_info(text: str | None) -> str:
    """Remove contact details and sensitive demographic lines before matching."""
    text = clean_text(text)
    lines = [ln for ln in text.split("\n") if not _SENSITIVE_LINE.match(ln)]
    joined = "\n".join(lines)
    joined = _EMAIL.sub(" ", joined)
    joined = _URL.sub(" ", joined)
    joined = _PHONE.sub(" ", joined)
    return re.sub(r"[ \t]+", " ", joined)


def detect_injection(text: str | None) -> bool:
    return bool(text and _INJECTION.search(text))


def word_count(text: str) -> int:
    return len(re.findall(r"\S+", text or ""))
