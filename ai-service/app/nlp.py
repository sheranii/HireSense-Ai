"""spaCy wrapper with a graceful regex fallback when the model is unavailable."""
from __future__ import annotations

import logging
import re
from functools import lru_cache

log = logging.getLogger("hiresense.ai.nlp")


@lru_cache(maxsize=1)
def get_nlp():
    try:
        import spacy

        return spacy.load("en_core_web_sm")
    except Exception as exc:  # model not installed or incompatible
        log.warning("spaCy model unavailable, using regex fallback: %s", exc)
        return None


def engine_name() -> str:
    return "ai-spacy" if get_nlp() is not None else "ai-regex"


def sentences(text: str) -> list[str]:
    text = (text or "").strip()
    if not text:
        return []
    nlp = get_nlp()
    if nlp is not None:
        try:
            doc = nlp(text[:20_000])
            return [s.text.strip() for s in doc.sents if s.text.strip()]
        except Exception:
            pass
    parts = re.split(r"(?<=[.!?])\s+|\n+", text)
    return [p.strip() for p in parts if p.strip()]


def noun_chunks(text: str, limit: int = 20) -> list[str]:
    nlp = get_nlp()
    if nlp is None or not text.strip():
        return []
    try:
        doc = nlp(text[:20_000])
        chunks = [c.text.strip() for c in doc.noun_chunks if 1 < len(c.text.strip()) <= 60]
        seen: list[str] = []
        for c in chunks:
            if c.lower() not in {s.lower() for s in seen}:
                seen.append(c)
            if len(seen) >= limit:
                break
        return seen
    except Exception:
        return []
