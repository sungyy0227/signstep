"""Build the Phase 20C sign interpreter evaluation set.

Reuses normalised exterior photos of the 17D set (pilot selection) and adds new downloads, which are
normalised with the same rules as the Android app (prepare_eval_set.normalise). Labels come from a JSON
label file; this script only checks, copies and hashes. Photos stay in git-ignored artifacts.

python server/tools/build_interpret_set.py --labels <labels.json> --phase17d artifacts/phase-17d/set \
    --originals artifacts/phase-20/originals --out artifacts/phase-20/set
"""
import argparse, hashlib, json, sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from prepare_eval_set import normalise  # noqa: E402


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--labels", required=True)
    p.add_argument("--phase17d", required=True)
    p.add_argument("--originals", required=True)
    p.add_argument("--out", required=True)
    a = p.parse_args()
    labels = json.loads(Path(a.labels).read_text(encoding="utf-8"))
    out = Path(a.out)
    (out / "photos").mkdir(parents=True, exist_ok=True)
    old = {c["id"]: c for c in json.loads((Path(a.phase17d) / "manifest.json").read_text(encoding="utf-8"))["cases"]}
    provenance_path = Path(a.originals) / "provenance.json"
    provenance = json.loads(provenance_path.read_text(encoding="utf-8")) if provenance_path.exists() else {}
    cases, hashes = [], {}
    for item in labels["cases"]:
        cid = item["id"]
        if item["source"] == "phase-17d":
            bytes_ = (Path(a.phase17d) / old[cid]["image"]).read_bytes()
            attribution = old[cid].get("attribution")
        else:
            bytes_, _, _ = normalise(Path(a.originals) / f"{item.get('original', cid)}.jpg")
            attribution = provenance.get(item.get("original", cid))
        digest = hashlib.sha256(bytes_).hexdigest()
        if digest in hashes:
            raise SystemExit(f"{cid}: same bytes as {hashes[digest]}")
        hashes[digest] = cid
        (out / "photos" / f"{cid}.jpg").write_bytes(bytes_)
        cases.append({
            "id": cid,
            "image": f"photos/{cid}.jpg",
            "sha256": digest,
            "source": "downloaded" if item["source"] != "synthetic" else "synthetic",
            "expectedStatus": item["expectedStatus"],
            "expectedCategory": item.get("expectedCategory"),
            "expectedDescriptions": item.get("expectedDescriptions", []),
            "tags": item.get("tags", []),
            "note": item.get("note", ""),
            "attribution": attribution,
        })
    manifest = {"schema": "interpret-eval-v1", "labelReview": labels.get("labelReview"), "cases": cases}
    (out / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"{len(cases)} cases written to {out}")


if __name__ == "__main__":
    main()
