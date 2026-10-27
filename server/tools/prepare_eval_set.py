"""Prepare a field-mission evaluation set for tools/evaluate.ts.

build: normalise photos like Android PhotoNormalizer, reject duplicates against earlier
       pilots, write manifest.json (labelReview null) and a local review.html.
apply: merge the reviewer's exported label-review.json into manifest.json (method "human").
record-ai-review: record that the current labels were confirmed by an AI vision review the user
       asked for (method "ai-vision-by-user-request"). It is never recorded as human approval.

Never calls a model. Labels written by build are drafts until a person reviews them.
Requires Pillow (see requirements-eval.txt).
"""

from __future__ import annotations

import argparse
import base64
import hashlib
import html
import io
import json
import re
import sys
from datetime import date
from pathlib import Path

from PIL import Image, ImageOps

MAX_SIDE, MIN_SIDE, MAX_BYTES = 1280, 280, 2 * 1024 * 1024
NEAR_DUPLICATE_BITS = 10  # dHash Hamming distance at or below this is treated as the same photo
LABELS = ("MATCH", "NO_MATCH", "INSUFFICIENT")
MISSIONS_KO = {
    "cafe": "커피 한 잔을 사 마실 수 있는 카페 찾기. 원두만 파는 가게·자판기는 제외",
    "bakery": "빵을 살 수 있는 가게 찾기. 빵 판매가 보이지 않는 식당 메뉴는 제외",
    "bbq": "테이블에서 고기를 직접 구워 먹는 한국식 고깃집 찾기. 간판 글자 없이 불판·고기 메뉴·식사 테이블로도 판단 가능. 정육 겸 식당(식육식당)은 포함, 생고기만 파는 정육점·버거·치킨·돈가스·국밥·냉면집은 제외",
    "pharmacy": "약을 살 수 있는 약국 찾기. 병원·화장품 가게만으로는 제외",
    "hanbok-rental": "한복을 빌릴 수 있는 가게 찾기. 대여 근거가 필요하고 한복 진열·판매만으로는 제외",
}


def normalise(src: Path) -> tuple[bytes, Image.Image, list[int]]:
    """Mirror Android PhotoNormalizer: EXIF orientation, ≤1280 long side, ≥280 canvas, JPEG 90."""
    with Image.open(src) as im:
        original = list(im.size)
        im = ImageOps.exif_transpose(im).convert("RGB")
        scale = min(1.0, MAX_SIDE / max(im.size))
        im = im.resize(
            (max(1, int(im.width * scale)), max(1, int(im.height * scale))),
            Image.LANCZOS,
        )
        canvas = Image.new("RGB", (max(MIN_SIDE, im.width), max(MIN_SIDE, im.height)), "white")
        canvas.paste(im, ((canvas.width - im.width) // 2, (canvas.height - im.height) // 2))
    out = io.BytesIO()
    # No exif/icc arguments: Pillow then writes only JFIF APP0, which the Worker accepts.
    canvas.save(out, "JPEG", quality=90, progressive=False, optimize=False)
    data = out.getvalue()
    if len(data) > MAX_BYTES:
        raise ValueError(f"{src.name}: normalised JPEG exceeds 2 MiB")
    return data, canvas, original


def dhash(im: Image.Image) -> int:
    g = im.convert("L").resize((9, 8), Image.LANCZOS)
    px = list(g.getdata())
    return sum(
        1 << (r * 8 + c) for r in range(8) for c in range(8) if px[r * 9 + c] > px[r * 9 + c + 1]
    )


def load_mission_text(missions_ts: Path) -> dict[str, str]:
    text = missions_ts.read_text(encoding="utf-8")
    return {
        m.group(1) or m.group(2): m.group(3)
        for m in re.finditer(r'(?:"([\w-]+)"|(\w+)):\s*\n?\s*"([^"]+)"', text)
    }


def build(args: argparse.Namespace) -> None:
    selection = json.loads(Path(args.selection).read_text(encoding="utf-8"))
    provenance = json.loads(Path(args.provenance).read_text(encoding="utf-8"))
    originals, out = Path(args.originals), Path(args.out)
    excluded = set(Path(args.exclude_ids).read_text(encoding="utf-8").split()) if args.exclude_ids else set()
    reference: list[tuple[str, int, str]] = []
    for d in args.reference or []:
        for f in sorted(Path(d).rglob("*")):
            if f.suffix.lower() in (".jpg", ".jpeg", ".png"):
                with Image.open(f) as im:
                    reference.append((str(f), dhash(ImageOps.exif_transpose(im)), hashlib.sha256(f.read_bytes()).hexdigest()))
    problems: list[str] = []
    cases, hashes, sources, thumbs = [], {}, {}, {}
    for s in selection:
        p = provenance[s["source"]]
        key = p.get("page") or p.get("downloaded")
        if s["source"] in excluded:
            problems.append(f"{s['id']}: source {s['source']} was used or screened in an earlier pilot")
        if key in sources:
            problems.append(f"{s['id']}: same source page as {sources[key]}")
        sources[key] = s["id"]
        src = originals / p["file"]
        raw_sha = hashlib.sha256(src.read_bytes()).hexdigest()
        data, im, original = normalise(src)
        h = dhash(im)
        for ref, rh, rsha in reference:
            if rsha == raw_sha or bin(h ^ rh).count("1") <= NEAR_DUPLICATE_BITS:
                problems.append(f"{s['id']}: near-duplicate of earlier pilot image {ref}")
        for other, oh in hashes.items():
            if bin(h ^ oh).count("1") <= NEAR_DUPLICATE_BITS:
                problems.append(f"{s['id']}: near-duplicate of {other}")
        hashes[s["id"]] = h
        dest = out / s["split"] / f"{s['id']}.jpg"
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
        thumb = im.copy()
        thumb.thumbnail((480, 480))
        buf = io.BytesIO()
        thumb.save(buf, "JPEG", quality=70)
        thumbs[s["id"]] = "data:image/jpeg;base64," + base64.b64encode(buf.getvalue()).decode()
        cases.append(
            {
                "id": s["id"],
                "split": s["split"],
                "storeId": s["storeId"],
                "missionId": s["missionId"],
                "expected": s["expected"],
                "capture": s["capture"],
                "contextual": s["contextual"],
                **({"boundary": s["boundary"]} if s.get("boundary") else {}),
                "source": "downloaded",
                "image": f"{s['split']}/{s['id']}.jpg",
                "sha256": hashlib.sha256(data).hexdigest(),
                "draftBasis": s["basis"],
                **({"contextCue": s["contextCue"]} if s.get("contextCue") else {}),
                **({"change": s["change"]} if s.get("change") else {}),
                "attribution": {
                    "title": p["title"],
                    "page": key,
                    "license": p["license"],
                    "author": p.get("artist") or p.get("creator") or "",
                    "originalSize": original,
                    "originalSha256": raw_sha,
                },
            }
        )
    if problems:
        sys.exit("duplicate check failed:\n- " + "\n- ".join(problems))
    manifest = {"schema": "field-eval-v1", "labelReview": None, "labelDraftBy": "AI 초안(사람 검토 전)", "cases": cases}
    (out / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    removed = json.loads(Path(args.removed).read_text(encoding="utf-8")) if args.removed else []
    if removed:
        manifest["removedFromPreviousDraft"] = removed
        (out / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    missions = load_mission_text(Path(args.missions))
    (out / "review.html").write_text(review_page(cases, missions, thumbs, removed), encoding="utf-8")
    counts: dict[str, int] = {}
    for c in cases:
        k = f"{c['split']}/{c['expected']}"
        counts[k] = counts.get(k, 0) + 1
    print(json.dumps({"cases": len(cases), "counts": counts, "out": str(out)}, ensure_ascii=False))


def apply(args: argparse.Namespace) -> None:
    set_dir = Path(args.set)
    manifest = json.loads((set_dir / "manifest.json").read_text(encoding="utf-8"))
    review = json.loads(Path(args.review).read_text(encoding="utf-8"))
    reviewer = str(review.get("reviewer", "")).strip()
    reviewed_at = str(review.get("reviewedAt", ""))
    if not reviewer or not re.fullmatch(r"\d{4}-\d{2}-\d{2}", reviewed_at):
        sys.exit("검토자 이름과 검토 날짜(YYYY-MM-DD)가 필요합니다.")
    decisions = review.get("decisions", {})
    missing = [c["id"] for c in manifest["cases"] if c["id"] not in decisions]
    if missing:
        sys.exit("검토하지 않은 사례가 있습니다: " + ", ".join(missing))
    kept = []
    for c in manifest["cases"]:
        d = decisions[c["id"]]
        if d["action"] == "exclude":
            continue
        if d["action"] == "relabel":
            if d.get("label") not in LABELS:
                sys.exit(f"{c['id']}: 잘못된 라벨")
            c["draftExpected"], c["expected"] = c["expected"], d["label"]
        elif d["action"] != "agree":
            sys.exit(f"{c['id']}: 알 수 없는 결정 {d['action']}")
        if d.get("note"):
            c["reviewNote"] = d["note"]
        kept.append(c)
    manifest["cases"] = kept
    manifest["labelReview"] = {"method": "human", "reviewer": reviewer, "reviewedAt": reviewed_at}
    manifest["labelDraftBy"] = "AI 초안 → 사람 검토 반영"
    (set_dir / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"kept": len(kept), "excluded": len(decisions) - len(kept), "reviewer": reviewer}, ensure_ascii=False))


LABEL_KO = {"MATCH": "맞음(승인)", "NO_MATCH": "다른 곳(오답)", "INSUFFICIENT": "근거 부족(보류)"}
CHANGE_KO = {"added": "추가", "relabel": "라벨 변경", "moved": "세트 이동", "metadata": "설명·분류 수정", "kept": "의견과 달리 유지"}
CHANGE_ORDER = ["added", "relabel", "moved", "metadata", "kept"]
CUE_KO = {"brand+visual": "브랜드+시각 단서", "menu-text": "메뉴 글자 단서", "visual": "시각 단서"}


def record_ai_review(args: argparse.Namespace) -> None:
    set_dir = Path(args.set)
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", args.date) or not args.reviewer.strip() or not args.requested_by.strip():
        sys.exit("검토자, 요청자, 날짜(YYYY-MM-DD)가 필요합니다.")
    manifest = json.loads((set_dir / "manifest.json").read_text(encoding="utf-8"))
    if manifest.get("labelReview"):
        sys.exit("이미 검토 기록이 있습니다. 덮어쓰지 않습니다.")
    manifest["labelReview"] = {
        "method": "ai-vision-by-user-request",
        "reviewer": args.reviewer,
        "reviewedAt": args.date,
        "requestedBy": args.requested_by,
        **({"note": args.note} if args.note else {}),
    }
    manifest["labelDraftBy"] = "AI 초안 → 사용자 요청에 따른 AI 비전 검토 반영(사람 승인 아님)"
    (set_dir / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"labelReview": manifest["labelReview"], "cases": len(manifest["cases"])}, ensure_ascii=False))


def review_page(cases: list[dict], missions: dict[str, str], thumbs: dict[str, str], removed: list[dict] | None = None) -> str:
    # Thumbnails are embedded so the page works when opened as a single file; the link opens the sent JPEG.
    e = html.escape
    cards = []
    # Changed and added cases come first so the reviewer sees the corrections before the unchanged rest.
    rank = lambda c: CHANGE_ORDER.index(c["change"]["kind"]) if c.get("change") else len(CHANGE_ORDER)
    for c in sorted(cases, key=rank):
        a = c["attribution"]
        chips = [
            f'<span class="chip split-{c["split"]}">{c["split"]}</span>',
            f'<span class="chip">{"안내대로 촬영" if c["capture"] == "guided" else "일부만 촬영"}</span>',
        ]
        if c["contextual"]:
            chips.append('<span class="chip">목표 단어 없이 주변 단서</span>')
        if c.get("boundary"):
            chips.append(f'<span class="chip warn">경계: {e(c["boundary"])}</span>')
        if c.get("contextCue"):
            chips.append(f'<span class="chip">{e(CUE_KO.get(c["contextCue"], c["contextCue"]))}</span>')
        ch = c.get("change")
        change_html = (
            f'<p class="change"><b>{e(CHANGE_KO[ch["kind"]])}</b> · Codex(AI 의견): {e(ch["codex"].removeprefix("Codex: "))}<br>판단: {e(ch["decision"])}</p>'
            if ch
            else ""
        )
        options = "".join(f'<option value="{k}">{e(v)}</option>' for k, v in LABEL_KO.items())
        cards.append(
            f"""<article class="card{' changed' if ch else ''}" data-id="{e(c['id'])}" data-split="{c['split']}" data-expected="{c['expected']}" data-changed="{'1' if ch else ''}">
<a href="{e(c['image'])}" target="_blank"><img src="{thumbs[c['id']]}" alt="{e(c['id'])}" loading="lazy"></a>
<div class="body">
<h2>{e(c['id'])}</h2>
<div class="chips">{''.join(chips)}</div>
{change_html}<p class="mission"><b>미션 {e(c['missionId'])}</b> — {e(MISSIONS_KO[c['missionId']])}<br><small lang="en">{e(missions.get(c['missionId'], ''))}</small></p>
<p class="draft">AI 초안 라벨: <b class="lab lab-{c['expected']}">{e(LABEL_KO[c['expected']])}</b></p>
<p class="basis">근거: {e(c['draftBasis'])}</p>
<p class="src">점포 {e(c['storeId'])} · <a href="{e(a['page'])}" target="_blank" rel="noopener">출처</a> · {e(a['license'])} · {e(a['author'][:40])}</p>
<fieldset><legend>검토</legend>
<label><input type="radio" name="d-{e(c['id'])}" value="agree"> 동의</label>
<label><input type="radio" name="d-{e(c['id'])}" value="relabel"> 라벨 수정 <select disabled>{options}</select></label>
<label><input type="radio" name="d-{e(c['id'])}" value="exclude"> 세트에서 제외</label>
<input class="note" type="text" placeholder="메모(선택)">
</fieldset>
</div></article>"""
        )
    changed = [c for c in cases if c.get("change")]
    kinds = {k: sum(1 for c in changed if c["change"]["kind"] == k) for k in CHANGE_ORDER}
    rows = "".join(
        f'<tr><td>{e(c["id"])}</td><td>{e(CHANGE_KO[c["change"]["kind"]])}</td><td>{e(c["split"])} · {e(LABEL_KO[c["expected"]])}</td><td>{e(c["change"]["decision"])}</td></tr>'
        for c in sorted(changed, key=rank)
    ) + "".join(f'<tr><td>{e(r["id"])}</td><td>세트에서 제거</td><td>-</td><td>{e(r["reason"])}</td></tr>' for r in removed or [])
    summary = ", ".join(f"{CHANGE_KO[k]} {n}" for k, n in kinds.items() if n) + (f", 제거 {len(removed)}" if removed else "")
    changes_section = (
        f'<section id="changes"><h2>이전 초안 대비 변경 ({e(summary)})</h2><p class="notice">Codex 검토는 AI 의견이며 사람 승인이 아닙니다. 변경·추가된 카드는 주황 테두리로 맨 앞에 있습니다.</p><table><tr><th>사례</th><th>변경</th><th>현재 세트·라벨</th><th>판단·이유</th></tr>{rows}</table></section>'
        if changed or removed
        else ""
    )
    return f"""<!doctype html>
<html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>현장 미션 라벨 검토</title>
<style>
:root{{--bg:#f6f6f4;--card:#fff;--ink:#1c1c1c;--muted:#666;--line:#ddd;--accent:#1d5fbf;--warn:#a65b00;--ok:#1f7a3a;--no:#b3261e;--hold:#7a5c00}}
@media (prefers-color-scheme:dark){{:root{{--bg:#141414;--card:#1f1f1f;--ink:#eee;--muted:#aaa;--line:#333;--accent:#7fb0ff;--warn:#f0a050;--ok:#6fd08c;--no:#ff8a80;--hold:#e6c35c}}}}
*{{box-sizing:border-box}}body{{margin:0;font:15px/1.5 system-ui,"Malgun Gothic",sans-serif;background:var(--bg);color:var(--ink)}}
header{{position:sticky;top:0;z-index:2;background:var(--card);border-bottom:1px solid var(--line);padding:12px 16px}}
h1{{font-size:18px;margin:0 0 4px}}.notice{{color:var(--muted);margin:0 0 8px;font-size:13px}}
.bar{{display:flex;flex-wrap:wrap;gap:8px;align-items:center}}.bar input,.bar select,.bar button{{font:inherit;padding:6px 10px;border:1px solid var(--line);border-radius:6px;background:var(--card);color:var(--ink)}}
.bar button{{background:var(--accent);color:#fff;border:0;cursor:pointer}}#counts{{font-size:13px;color:var(--muted);margin-top:6px}}
main{{display:grid;grid-template-columns:repeat(auto-fill,minmax(320px,1fr));gap:16px;padding:16px}}
.card{{background:var(--card);border:1px solid var(--line);border-radius:10px;overflow:hidden}}.card.done{{outline:2px solid var(--ok)}}
.card img{{width:100%;height:240px;object-fit:contain;background:#000;display:block}}.body{{padding:10px 12px}}
h2{{font-size:15px;margin:0 0 6px}}.chips{{display:flex;flex-wrap:wrap;gap:4px}}.chip{{font-size:12px;border:1px solid var(--line);border-radius:999px;padding:1px 8px}}
.chip.warn{{color:var(--warn);border-color:var(--warn)}}.card.changed{{border:2px solid var(--warn)}}.change{{font-size:13px;background:color-mix(in srgb,var(--warn) 12%,transparent);padding:6px 8px;border-radius:6px;margin:8px 0}}
#changes{{padding:12px 16px;margin:0}}#changes h2{{font-size:16px}}#changes table{{border-collapse:collapse;font-size:13px;width:100%}}#changes td,#changes th{{border:1px solid var(--line);padding:4px 6px;text-align:left;vertical-align:top}}.split-holdout{{font-weight:700}}
.mission small{{color:var(--muted)}}.basis,.src{{font-size:13px;color:var(--muted)}}.src a{{color:var(--accent)}}
.lab-MATCH{{color:var(--ok)}}.lab-NO_MATCH{{color:var(--no)}}.lab-INSUFFICIENT{{color:var(--hold)}}
fieldset{{border:1px solid var(--line);border-radius:6px;display:flex;flex-direction:column;gap:4px}}.note{{font:inherit;padding:4px 6px;border:1px solid var(--line);border-radius:4px;background:var(--card);color:var(--ink)}}
textarea{{width:100%;min-height:80px;font:12px monospace}}
</style></head><body>
<header>
<h1>현장 미션 평가 사진 라벨 검토</h1>
<p class="notice">인터넷 공개 사진(사용자 촬영 아님)입니다. 모델 결과는 아직 없습니다. 라벨은 AI 초안이며, 검토 결과를 내보내 적용하기 전에는 holdout 과금 평가를 실행하지 않습니다. 판단 기준: 사진만 보고 미션 장소라는 근거가 충분하면 맞음, 다른 곳이라는 근거가 충분하면 다른 곳, 어느 쪽도 충분하지 않으면 근거 부족.</p>
<div class="bar">
<label>검토자 <input id="reviewer" placeholder="이름"></label>
<label>날짜 <input id="reviewedAt" type="date" value="{date.today().isoformat()}"></label>
<select id="filter"><option value="">전체</option><option value="holdout">holdout만</option><option value="dev">dev만</option><option value="todo">미검토만</option><option value="changed">변경·추가만</option></select>
<button id="agreeAll" type="button" style="background:var(--muted)">미검토를 모두 동의로</button>
<button id="export" type="button">검토 결과 내보내기</button>
</div>
<div id="counts"></div>
</header>
{changes_section}
<main>{''.join(cards)}</main>
<section style="padding:0 16px 24px"><p class="notice">내보내기가 막히면 아래 내용을 label-review.json으로 저장하세요.</p><textarea id="out" readonly></textarea></section>
<script>
const KEY='field-eval-review-v1';
const $=id=>document.getElementById(id);
const reviewer=$('reviewer'),reviewedAt=$('reviewedAt'),filter=$('filter'),counts=$('counts'),agreeAll=$('agreeAll'),exportBtn=$('export'),out=$('out');
const cards=[...document.querySelectorAll('.card')];
let saved={{}};try{{saved=JSON.parse(localStorage.getItem(KEY)||'{{}}')}}catch(e){{}}
function state(card){{const r=card.querySelector('input[type=radio]:checked');const s=card.querySelector('select');
return r?{{action:r.value,label:r.value==='relabel'?s.value:undefined,note:card.querySelector('.note').value||undefined}}:null}}
function finalLabel(card){{const d=state(card);if(!d)return card.dataset.expected;if(d.action==='exclude')return null;return d.action==='relabel'?d.label:card.dataset.expected}}
function refresh(){{const all={{}};const c={{}};let todo=0;
cards.forEach(card=>{{const d=state(card);card.querySelector('select').disabled=!(d&&d.action==='relabel');card.classList.toggle('done',!!d);
if(d)all[card.dataset.id]=d;else todo++;const l=finalLabel(card);if(l){{const k=card.dataset.split+' '+l;c[k]=(c[k]||0)+1}}}});
try{{localStorage.setItem(KEY,JSON.stringify({{reviewer:reviewer.value,decisions:all}}))}}catch(e){{}}
counts.textContent='미검토 '+todo+'건 · 반영 후 분포: '+Object.entries(c).sort().map(([k,v])=>k+' '+v).join(', ')+' · holdout 요건: 30장 이상, 각 라벨 10장 이상(맞음은 안내대로 촬영 10장), 주변 단서 5장, 경계 사례 1장';
applyFilter()}}
function applyFilter(){{const f=filter.value;cards.forEach(card=>{{card.hidden=f==='todo'?!!state(card):f==='changed'?!card.dataset.changed:(f&&card.dataset.split!==f)}})}}
cards.forEach(card=>{{const d=(saved.decisions||{{}})[card.dataset.id];if(d){{const r=card.querySelector(`input[value="${{d.action}}"]`);if(r)r.checked=true;if(d.label)card.querySelector('select').value=d.label;if(d.note)card.querySelector('.note').value=d.note}}
card.addEventListener('change',refresh);card.querySelector('.note').addEventListener('input',refresh)}});
if(saved.reviewer)reviewer.value=saved.reviewer;
reviewer.addEventListener('input',refresh);filter.addEventListener('change',applyFilter);
agreeAll.addEventListener('click',()=>{{cards.forEach(card=>{{if(!state(card))card.querySelector('input[value=agree]').checked=true}});refresh()}});
exportBtn.addEventListener('click',()=>{{
const decisions={{}};const missing=[];cards.forEach(card=>{{const d=state(card);if(d)decisions[card.dataset.id]=d;else missing.push(card.dataset.id)}});
if(!reviewer.value.trim()){{alert('검토자 이름을 입력하세요.');return}}
if(missing.length){{alert('미검토 사례 '+missing.length+'건이 있습니다: '+missing.slice(0,5).join(', '));return}}
const json=JSON.stringify({{reviewer:reviewer.value.trim(),reviewedAt:reviewedAt.value,decisions}},null,2);out.value=json;
const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([json],{{type:'application/json'}}));a.download='label-review.json';a.click()}});
refresh();
</script></body></html>
"""


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    sub = ap.add_subparsers(dest="cmd", required=True)
    b = sub.add_parser("build")
    b.add_argument("--selection", required=True)
    b.add_argument("--provenance", required=True)
    b.add_argument("--originals", required=True)
    b.add_argument("--out", required=True)
    b.add_argument("--missions", default=str(Path(__file__).resolve().parent.parent / "src" / "missions.ts"))
    b.add_argument("--exclude-ids", help="whitespace-separated source keys used or screened in earlier pilots")
    b.add_argument("--reference", nargs="*", help="folders of earlier pilot images for near-duplicate checks")
    b.add_argument("--removed", help="JSON list of {id, reason} dropped since the previous draft, shown first in the review page")
    a = sub.add_parser("apply")
    a.add_argument("--set", required=True)
    a.add_argument("--review", required=True)
    r = sub.add_parser("record-ai-review")
    r.add_argument("--set", required=True)
    r.add_argument("--reviewer", required=True)
    r.add_argument("--requested-by", required=True)
    r.add_argument("--date", required=True)
    r.add_argument("--note")
    args = ap.parse_args()
    {"build": build, "apply": apply, "record-ai-review": record_ai_review}[args.cmd](args)


if __name__ == "__main__":
    main()
