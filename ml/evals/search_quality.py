"""Measures how well the guidance search works. Run it after changing guidance, questions or model:

uv run python -m evals.search_quality
"""

import json
from pathlib import Path

from app.embeddings import Embedder

ROOT = Path(__file__).parents[2]
GUIDANCE = ROOT / "backend/src/main/resources/guidance"
SHOWN = 6  # as many passages as the backend looks up


def passages() -> list[tuple[str, str]]:
    """The same pieces as in GuidanceLibrary.java: one per section, with the title in front."""
    result = []
    for file in sorted(GUIDANCE.glob("*.md")):
        head, *sections = file.read_text().split("\n## ")
        title = head.splitlines()[0].removeprefix("# ")
        for section in sections:
            heading, _, body = section.partition("\n")
            result.append((heading, f"{title}: {heading}\n{body.strip()}"))
    return result


def measure() -> dict:
    questions = json.loads((Path(__file__).parent / "questions.json").read_text())
    embedder = Embedder()
    pieces = passages()
    similar = (
        embedder.embed([q["question"] for q in questions], "query")
        @ embedder.embed([text for _, text in pieces], "passage").T
    )
    covered, other, first, found, missed = [], [], 0, 0, []
    for question, scores in zip(questions, similar, strict=True):
        order = scores.argsort()[::-1]
        if question["expect"] is None:
            other.append((float(scores.max()), question["question"]))
            continue
        covered.append((float(scores.max()), question["question"]))
        wanted = {question["expect"], question.get("or")}
        names = [pieces[i][0] for i in order[:SHOWN]]
        first += names[0] in wanted
        if wanted & set(names):
            found += 1
        else:
            missed.append((question["question"], names))
    return {
        "covered": sorted(covered),
        "other": sorted(other, reverse=True),
        "first": first / len(covered),
        "found": found / len(covered),
        "missed": missed,
    }


if __name__ == "__main__":
    result = measure()
    print(f"Right section first: {result['first']:.0%}, among the first {SHOWN}: {result['found']:.0%}")
    for question, names in result["missed"]:
        print("  missed:", question, "->", names)
    print("Lowest scores of questions that the guidance covers:")
    for score, question in result["covered"][:6]:
        print(f"  {score:.3f} {question}")
    print("Highest scores of questions that it does not cover:")
    for score, question in result["other"][:6]:
        print(f"  {score:.3f} {question}")
