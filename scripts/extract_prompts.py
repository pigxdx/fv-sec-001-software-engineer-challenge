#!/usr/bin/env python3
"""Extract verbatim <USER_REQUEST> prompts from Antigravity transcript.jsonl files."""

import json
import re
import sys
from pathlib import Path

PROMPT_RE = re.compile(r"<USER_REQUEST>\r?\n(.*?)\r?\n</USER_REQUEST>", re.DOTALL)
FALLBACK_RE = re.compile(r"<USER_REQUEST>(.*?)</USER_REQUEST>", re.DOTALL)


def extract_from_file(path: Path) -> list[str]:
    prompts: list[str] = []
    with path.open("r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            entry = json.loads(line)
            if entry.get("type") != "USER_INPUT":
                continue
            content = entry.get("content", "")
            matches = PROMPT_RE.findall(content)
            if not matches:
                matches = FALLBACK_RE.findall(content)
            prompts.extend(matches)
    return prompts


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print(f"Usage: {argv[0]} <transcript.jsonl> [more.jsonl ...]", file=sys.stderr)
        return 2

    all_prompts: list[str] = []
    for raw_path in argv[1:]:
        all_prompts.extend(extract_from_file(Path(raw_path)))

    print("# Prompts")
    for idx, prompt in enumerate(all_prompts, start=1):
        print()
        print(f"## Prompt {idx}")
        print()
        print(prompt)

    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
