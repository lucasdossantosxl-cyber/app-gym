"""Stage the pinned openGym UI with Repique's own exercise media and Android bridge."""
import ast
import json
import re
import shutil
import subprocess
import sys
import unicodedata
from collections import defaultdict
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
OVERLAY = ROOT / "gym"

# Verified correspondences for common lifts whose Portuguese names differ across the two catalogues.
KNOWN = {
    "supino-reto": "0025", "supino-inclinado": "0047", "supino-declinado": "0033",
    "agachamento-livre": "0043", "remada-curvada": "0027", "flexao": "0662",
}
PART = {
    "abs": "abs", "quads": "quadriceps", "hamstrings": "hamstring", "pectorals": "chest",
    "lats": "upper-back", "upper back": "upper-back", "glutes": "gluteal", "traps": "trapezius",
    "triceps": "triceps", "biceps": "biceps", "calves": "calves", "forearms": "forearm",
    "delts": "deltoids", "front delts": "deltoids", "rear delts": "deltoids", "side delts": "deltoids",
    "spine": "lower-back", "adductors": "adductors", "abductors": "gluteal",
    "serratus anterior": "serratus", "levator scapulae": "trapezius",
}


def normalized(value):
    return " ".join("".join(c for c in unicodedata.normalize("NFKD", value.casefold())
                            if not unicodedata.combining(c)).split())


def generated(path):
    line = next(s for s in path.read_text().splitlines() if s.startswith("export "))
    return json.loads(ast.literal_eval(line.split("JSON.parse(", 1)[1][:-1]))


def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n")


def stage_media(front):
    lib = front / "src/lib"
    rows = generated(lib / "exercises-data.js")
    names = generated(front / "src/exercise-names/pt-BR.js")
    assert len({r["id"] for r in rows}) == len(rows) == 5632
    by_name = defaultdict(set)
    ids = {r["id"] for r in rows}
    for row in rows:
        for name in (row["n"], names.get(row["id"], "")):
            if name:
                by_name[normalized(name)].add(row["id"])
    photos, mapping = {}, {}
    pics = front / "public/repique-media"
    pics.mkdir(exist_ok=True)
    for item in json.loads((ASSETS / "exercises.json").read_text()):
        ref = item["id"]
        candidates = by_name.get(normalized(item["name"]), set())
        target = KNOWN.get(ref) or (next(iter(candidates)) if len(candidates) == 1 else None)
        if not target:
            continue
        assert target in ids, ref
        mapping[ref] = target
        if item.get("photo", ref) == ref and all((ASSETS / "ex" / f"{ref}_{i}.jpg").is_file() for i in (0, 1)):
            for i in (0, 1):
                shutil.copyfile(ASSETS / "ex" / f"{ref}_{i}.jpg", pics / f"{ref}_{i}.jpg")
            photos[target] = ref
    save(lib / "repique-ids.json", mapping)
    save(lib / "repique-photos.json", photos)
    # Use the MIT-licensed body outlines for thumbnail targets without a Repique demonstration.
    shapes = json.loads((lib / "body-paths.js").read_text().split("export default ", 1)[1])["male"]
    out = front / "public/repique-muscles"
    out.mkdir(exist_ok=True)
    for target in sorted({r["tg"] for r in rows}):
        assert re.fullmatch(r"[a-z -]+", target), target
        part = PART.get(target)
        face = shapes["front"] if part in shapes["front"]["p"] else shapes["back"]
        svg = ET.Element("svg", xmlns="http://www.w3.org/2000/svg", viewBox=face["vb"])
        for muscle, paths in face["p"].items():
            for d in paths:
                ET.SubElement(svg, "path", d=d, fill="#d85647" if muscle == part else "#a6a7aa")
        ET.ElementTree(svg).write(out / (target + ".svg"), encoding="utf-8")
    print(f"{len(rows)} exercises, {len(mapping)} legacy IDs, {len(photos)} Repique demonstrations")


def prepare_android_plugins(front):
    # The pinned npm packages build standalone with AGP 8. In Repique they are library
    # subprojects of the same AGP 9 build. Keep their source sets and dependencies.
    modules = front / "node_modules"
    builds = [modules / "@capacitor/android/capacitor/build.gradle"]
    for scope in ("@capacitor", "@capacitor-mlkit", "@aparajita"):
        builds.extend((modules / scope).glob("*/android/build.gradle"))
    plugin_classpath = re.compile(
        r"""^[ \t]*classpath ['"](?:com\.android\.tools\.build:gradle|org\.jetbrains\.kotlin:kotlin-gradle-plugin):[^'"]+['"][ \t]*\n""",
        re.MULTILINE,
    )
    app_metadata = re.compile(r"^[ \t]*(?:versionCode|versionName|targetSdkVersion)\b[^\n]*\n", re.MULTILINE)
    for build in builds:
        script = build.read_text()
        script = plugin_classpath.sub("", script)
        # Version metadata and the target SDK belong to the final app.
        script = app_metadata.sub("", script)
        script = script.replace("compileSdkVersion =", "compileSdk =")
        build.write_text(script)


def prepare(src):
    front = src / "frontend"
    prepare_android_plugins(front)
    subprocess.run(["git", "apply", "--check", str(OVERLAY / "opengym.patch")], cwd=src, check=True)
    subprocess.run(["git", "apply", str(OVERLAY / "opengym.patch")], cwd=src, check=True)
    for name in ("CatalogMedia.jsx", "RepiqueSettings.jsx"):
        shutil.copyfile(OVERLAY / name, front / "src/components" / name)
    shutil.copyfile(OVERLAY / "legacy.mjs", front / "src/lib/repique-legacy.mjs")
    target = front / "public/licenses/opengym"
    target.mkdir(parents=True, exist_ok=True)
    for name in ("NOTICE.md", "LICENSE"):
        shutil.copyfile(OVERLAY / name, target / name)
    stage_media(front)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve())
