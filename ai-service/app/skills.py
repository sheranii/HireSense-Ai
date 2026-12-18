"""Curated skill taxonomy used by the parser, ATS analyzer and matcher.

Each entry: canonical name -> (category, aliases). Aliases are matched as
whole words/phrases, case-insensitive, so "java" never matches "javascript".
"""
from __future__ import annotations

SKILLS: dict[str, tuple[str, tuple[str, ...]]] = {
    "Java": ("Backend", ("java 17", "java 21", "core java")),
    "Spring Boot": ("Backend", ("spring", "springboot")),
    "Python": ("Backend", ("python3",)),
    "FastAPI": ("Backend", ("fast api",)),
    "Node.js": ("Backend", ("node", "nodejs")),
    "SQL": ("Database", ("sql queries", "mysql", "sql server")),
    "PostgreSQL": ("Database", ("postgres",)),
    "MongoDB": ("Database", ("mongo",)),
    "Redis": ("Database", ("redis cache",)),
    "React": ("Frontend", ("reactjs", "react.js")),
    "TypeScript": ("Frontend", ("ts",)),
    "JavaScript": ("Frontend", ("js", "es6")),
    "HTML": ("Frontend", ("html5",)),
    "CSS": ("Frontend", ("css3",)),
    "Tailwind CSS": ("Frontend", ("tailwind",)),
    "Docker": ("DevOps", ("containers",)),
    "Kubernetes": ("DevOps", ("k8s",)),
    "AWS": ("Cloud", ("amazon web services",)),
    "Git": ("Tools", ("github", "gitlab")),
    "Linux": ("DevOps", ("unix",)),
    "Machine Learning": ("AI/ML", ("ml",)),
    "scikit-learn": ("AI/ML", ("sklearn",)),
    "spaCy": ("AI/ML", ("nlp", "natural language processing")),
    "TensorFlow": ("AI/ML", ("tf",)),
    "PyTorch": ("AI/ML", ("torch",)),
    "REST APIs": ("Backend", ("rest", "restful", "api design")),
    "Microservices": ("Architecture", ("micro services",)),
    "Data Structures": ("CS Fundamentals", ("dsa", "algorithms")),
    "System Design": ("Architecture", ("distributed systems",)),
    "CI/CD": ("DevOps", ("github actions", "jenkins")),
    "Kafka": ("Backend", ("event streaming",)),
    "GraphQL": ("Backend", ("graphql api",)),
    "Testing": ("Quality", ("junit", "pytest", "jest")),
    "Figma": ("Design", ("ui design",)),
    "Communication": ("Soft Skills", ("collaboration",)),
    "Problem Solving": ("Soft Skills", ("analytical thinking",)),
    "Leadership": ("Soft Skills", ("mentoring",)),
    "Agile": ("Process", ("scrum", "kanban")),
}

# Generic skills that are useful to recognise in resumes and job posts even if
# the taxonomy grows later.
EXTRA_SKILLS = ("Go", "Rust", "C++", "C#", ".NET", "Kotlin", "Swift", "Django", "Flask", "Express",
                "Vue", "Angular", "Next.js", "Terraform", "Ansible", "Azure", "GCP", "Spark", "Airflow",
                "Pandas", "NumPy", "OpenCV", "Elasticsearch", "RabbitMQ", "OAuth", "JWT", "gRPC")


def build_patterns() -> list[tuple[str, list[str]]]:
    patterns: list[tuple[str, list[str]]] = []
    for name, (_, aliases) in SKILLS.items():
        patterns.append((name, [name.lower(), *aliases]))
    for extra in EXTRA_SKILLS:
        if extra not in SKILLS:
            patterns.append((extra, [extra.lower()]))
    return patterns


PATTERNS = build_patterns()
