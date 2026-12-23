#!/usr/bin/env python3
"""Build deterministic language-pack zips from typing-packs/<code>/.

Writes dist/typing-packs/<code>.zip with stored (uncompressed) entries named by
basename (<code>.hextm model plus optional sidecars) and fixed zip metadata,
so repeat runs produce identical bytes.
"""

import hashlib
import json
import shutil
import sys
import zipfile
from pathlib import Path

FIXED_TIME = (1980, 1, 1, 0, 0, 0)
FIXED_MODE = 0o644 << 16


def root_dir() -> Path:
    return Path(__file__).resolve().parent.parent


def pack_dirs(root: Path):
    source = root / "typing-packs"
    if not source.is_dir():
        raise SystemExit(f"missing directory: {source}")
    codes = sorted(p.name for p in source.iterdir() if p.is_dir())
    if not codes:
        raise SystemExit(f"no packs under {source}")
    for code in codes:
        files = sorted(p for p in (source / code).iterdir() if p.is_file())
        if not files:
            raise SystemExit(f"empty pack directory: {source / code}")
        allowed = {f"{code}.hextm", f"{code}.valid", f"{code}.capitals", f"{code}.spellings"}
        names = {p.name for p in files}
        unknown = sorted(names - allowed)
        if unknown:
            raise SystemExit(f"unexpected files in {source / code}: {', '.join(unknown)}")
        if f"{code}.hextm" not in names:
            raise SystemExit(f"missing model {code}.hextm in {source / code}")
        yield code, files


def build(root: Path, out_dir: Path):
    out_dir.mkdir(parents=True, exist_ok=True)
    results = []
    for code, files in pack_dirs(root):
        zip_path = out_dir / f"{code}.zip"
        with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_STORED) as zf:
            for path in files:
                info = zipfile.ZipInfo(filename=path.name, date_time=FIXED_TIME)
                info.compress_type = zipfile.ZIP_STORED
                info.create_system = 3
                info.external_attr = FIXED_MODE
                zf.writestr(info, path.read_bytes())
        data = zip_path.read_bytes()
        results.append({
            "code": code,
            "asset": zip_path.name,
            "sizeBytes": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
        })
    return results


REQUIRED_FIELDS = ("code", "name", "asset", "sizeBytes", "sha256", "url", "engine")


def verify(results, index_path: Path):
    try:
        index = json.loads(index_path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as exc:
        print(f"verify: cannot read {index_path}: {exc}", file=sys.stderr)
        return 1
    if not isinstance(index, list):
        print(f"verify: {index_path} must contain a JSON list", file=sys.stderr)
        return 1
    built = {r["code"]: r for r in results}
    expected = {}
    for entry in index:
        if not isinstance(entry, dict):
            print(f"verify: bad entry in {index_path}: not an object", file=sys.stderr)
            return 1
        missing = [field for field in REQUIRED_FIELDS if field not in entry]
        if missing:
            print(f"verify: bad entry in {index_path}: missing {', '.join(missing)}", file=sys.stderr)
            return 1
        code = entry["code"]
        if not isinstance(code, str) or not code:
            print(f"verify: bad entry in {index_path}: invalid code", file=sys.stderr)
            return 1
        if code in expected:
            print(f"verify: duplicate entry for {code} in {index_path}", file=sys.stderr)
            return 1
        for field in ("name", "asset", "sha256", "url", "engine"):
            if not isinstance(entry[field], str) or not entry[field]:
                print(f"verify: bad entry for {code} in {index_path}: invalid {field}", file=sys.stderr)
                return 1
        if not isinstance(entry["sizeBytes"], int) or isinstance(entry["sizeBytes"], bool) or entry["sizeBytes"] <= 0:
            print(f"verify: bad entry for {code} in {index_path}: invalid sizeBytes", file=sys.stderr)
            return 1
        expected[code] = entry
    ok = True
    # Packs without a local typing-packs/<code>/ source are hosted remotely: their fields are
    # validated above, but there is nothing local to rebuild and compare against.
    unindexed = sorted(set(built) - set(expected))
    if unindexed:
        print(f"verify: built packs missing from index: {', '.join(unindexed)}", file=sys.stderr)
        ok = False
    for code in sorted(set(built) & set(expected)):
        b, e = built[code], expected[code]
        if b["sha256"] != e.get("sha256"):
            print(f"verify: {code} sha256 mismatch: built {b['sha256']} index {e.get('sha256')}", file=sys.stderr)
            ok = False
        if b["sizeBytes"] != e.get("sizeBytes"):
            print(f"verify: {code} size mismatch: built {b['sizeBytes']} index {e.get('sizeBytes')}", file=sys.stderr)
            ok = False
        if e.get("asset") != b["asset"]:
            print(f"verify: {code} asset mismatch: built {b['asset']} index {e.get('asset')}", file=sys.stderr)
            ok = False
    if not ok:
        return 1
    remote = sorted(set(expected) - set(built))
    detail = f" ({len(remote)} remote-only skipped: {', '.join(remote)})" if remote else ""
    print(f"verify: {len(results)} local packs match {index_path}{detail}")
    return 0


def main(argv):
    root = root_dir()
    out_dir = root / "dist" / "typing-packs"
    verify_path = None
    args = list(argv)
    while args:
        arg = args.pop(0)
        if arg == "--verify":
            if not args:
                print("--verify needs a JSON path", file=sys.stderr)
                return 2
            verify_path = Path(args.pop(0))
        elif arg in ("-h", "--help"):
            print(__doc__.strip())
            print("usage: build-typing-packs.py [--verify typing-packs.json]")
            return 0
        else:
            print(f"unknown argument: {arg}", file=sys.stderr)
            return 2
    if verify_path is not None:
        # Fresh build into a temporary directory so verification never reuses stale output.
        temp_dir = root / "dist" / "typing-packs.verify"
        shutil.rmtree(temp_dir, ignore_errors=True)
        results = build(root, temp_dir)
        status = verify(results, verify_path)
        shutil.rmtree(temp_dir, ignore_errors=True)
        return status
    results = build(root, out_dir)
    for r in results:
        print(json.dumps(r))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
