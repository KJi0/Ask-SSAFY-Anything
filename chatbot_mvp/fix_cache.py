import json
from pathlib import Path

cache_path = Path("data/_processed/qa_pairs.json")
cache = json.loads(cache_path.read_text(encoding="utf-8"))

manifest = cache.get("manifest", [])

# 이미 딕셔너리면 변환 불필요
if isinstance(manifest, dict):
    print("이미 새 형식입니다. 변환 불필요.")
else:
    new_manifest = {
        item["path"]: {"size": item["size"], "mtime": item["mtime"]}
        for item in manifest
    }
    cache["manifest"] = new_manifest
    cache_path.write_text(json.dumps(cache, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"변환 완료: {len(new_manifest)}개 파일")