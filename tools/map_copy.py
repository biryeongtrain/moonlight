"""Validate the two editorial CSVs and optionally stage their text in the game."""
import argparse
import csv
import json
from pathlib import Path
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src/main/java/kim/biryeong/moonlight"
ART = ROOT / "src/main/resources/assets/moonlight/textures/item"
LITERAL = re.compile(r'"(?:[^"\\\n]|\\.)*"')


def rows(path, key):
    with path.open(encoding="utf-8-sig", newline="") as f:
        table = csv.DictReader(f, strict=True)
        data = {}
        for row in table:
            if None in row or None in row.values() or not row[key] or row[key] in data:
                raise ValueError(f"{path}:{table.line_num} 열 수 또는 중복 키 확인")
            data[row[key]] = row
        return data


def literal(text):
    if not text.strip() or any(ord(c) < 32 and c != "\n" for c in text):
        raise ValueError(f"빈 문구 또는 제어 문자 확인 {text!r}")
    return json.dumps(text, ensure_ascii=False)


def puzzle(source, records):
    rooms = [str(i) for i in range(1, 12)]
    if set(records) != set(rooms):
        raise ValueError("방 번호 1~11이 한 번씩 필요합니다.")
    fields = {"NAMES": ["방 이름"], "VERSE": ["문제판 문구"],
              "HINT": ["힌트 1", "힌트 2", "힌트 3"], "LABEL": ["장치 이름"]}
    changed = set()
    artwork = {}
    for field, columns in fields.items():
        block = re.search(r"\b" + field + r"\s*=\s*\{(.*?)\n\s*\};", source, re.S)
        body = block[1]
        flat = field in ("NAMES", "VERSE")
        groups = list(LITERAL.finditer(body)) if flat else list(
            re.finditer(r'\{(?:' + LITERAL.pattern + r'|[^"{}])*\}', body))
        if len(groups) != 12:
            raise ValueError(f"{field} 방 개수 확인")
        updates = []
        values = [""]
        for key, group in zip(rooms, groups[1:]):
            cells = [records[key][c] for c in columns]
            if field == "LABEL":
                cells = [s.strip() for s in cells[0].split("|")]
            tokens = list(LITERAL.finditer(group[0]))
            if len(tokens) != len(cells):
                raise ValueError(f"{key}번 방 {field} 항목 수 확인")
            if flat:
                values.append(cells[0])
            for token, text in zip(tokens, cells):
                if "\n" in text or "\r" in text:
                    raise ValueError(f"{key}번 방 {field}는 한 줄로 입력하세요.")
                if json.loads(token[0]) != text:
                    if flat:
                        changed.add(int(key))
                    updates.append((group.start()+token.start(), group.start()+token.end(), literal(text)))
        for start, end, replacement in reversed(updates):
            body = body[:start] + replacement + body[end:]
        source = source[:block.start(1)] + body + source[block.end(1):]
        if flat:
            artwork[field.lower()] = values
    return source, dict(artwork, rooms=sorted(changed))


def messages(sources):
    # Only visible literals, never command names or identifiers.
    for name in ("Stage", "Round", "Diagram", "Moonlight", "Clues", "Observatory"):
        content = sources[name]
        if name == "Moonlight":
            content = content.split("var board =")[0]
        for index, token in enumerate(m for m in LITERAL.finditer(content)
                                      if re.search("[가-힣月]", m[0])):
            if name == "Stage" and index == 0:
                continue
            if name == "Moonlight" and content[:token.start()].rstrip().endswith(("case", "Commands.literal(", "RunCommand(")):
                continue
            yield f"{name}-{index:02}", name, token


def edit_messages(sources, table):
    original = list(messages(sources))
    if set(table) != {key for key, _, _ in original}:
        raise ValueError("상황 문구의 ID가 코드와 다릅니다.")
    for key, name, token in reversed(original):
        row = table[key]
        old = json.loads(token[0])
        new = row["수정 문구"].strip()
        if old.strip() != row["원문"].strip() and old.strip() != new:
            raise ValueError(f"{key} 원문 불일치. 최신 파일을 확인하세요.")
        if not new or old.strip() == new:
            continue
        if re.findall(r"%\S*?f|%", old) != re.findall(r"%\S*?f|%", new):
            raise ValueError(f"{key} 각도 서식을 그대로 두세요.")
        text = old.replace(old.strip(), new)
        src = sources[name]
        sources[name] = src[:token.start()] + literal(text) + src[token.end():]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    folder = ROOT / "docs/copy"
    parser.add_argument("--rooms", type=Path, default=folder / "rooms.csv")
    parser.add_argument("--messages", type=Path, default=folder / "messages.csv")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    files = {k: JAVA / (k + ".java") for k in ("Puzzle", "Stage", "Round", "Diagram", "Moonlight", "Clues")}
    files["Gallery"] = JAVA / "Gallery.java"
    files["Observatory"] = ROOT / "tools/observatory.json"
    before = {k: f.read_text(encoding="utf8") for k, f in files.items()}
    result = before.copy()
    result["Puzzle"], art = puzzle(before["Puzzle"], rows(args.rooms, "방 번호"))
    table = rows(args.messages, "ID")
    edit_messages(result, table)
    changes = {files[k]: v.encode("utf8") for k, v in result.items() if v != before[k]}
    print(f"11개 방, 상황 문구 {len(table)}개. 변경할 소스 {len(changes)}개, 문제판 {art['rooms']}")
    if not args.apply:
        return
    if files["Observatory"] in changes:
        with tempfile.TemporaryDirectory() as tmp:
            subprocess.run(["node", str(ROOT / "tools/observatory.cjs"), "--stage", tmp],
                           input=result["Observatory"], text=True, check=True)
            for asset in Path(tmp).rglob("*"):
                if asset.is_file():
                    changes[ART.parent.parent / asset.relative_to(tmp)] = asset.read_bytes()
    if any(files[k] in changes for k in ("Puzzle", "Round", "Clues", "Moonlight")):
        with tempfile.TemporaryDirectory() as tmp:
            subprocess.run(["node", str(ROOT / "tools/guide.cjs"), "--stage", tmp],
                           input=json.dumps({k: result[k] for k in ("Round","Clues","Puzzle","Moonlight","Gallery")}), text=True, check=True)
            for asset in Path(tmp).rglob("*"):
                if asset.is_file():
                    changes[ART.parent.parent / asset.relative_to(tmp)] = asset.read_bytes()
    if art["rooms"]:
        with tempfile.TemporaryDirectory() as tmp:
            subprocess.run(["node", str(ROOT / "tools/inlays.cjs"), "--poems", tmp],
                           input=json.dumps(art), text=True, check=True)
            for room in art["rooms"]:
                name = f"poem{room}.png"
                changes[ART / name] = (Path(tmp) / name).read_bytes()
    for path, data in changes.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)


if __name__ == "__main__":
    main()
