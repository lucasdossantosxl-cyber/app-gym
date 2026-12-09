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


BOOT = """<div id="boot" aria-hidden="true">
  <svg viewBox="26 18 62 68" fill="none" class="db">
    <path d="M38,75 V34 H55 A11.5,11.5 0 0 1 55,57 H38" stroke="#C6F25A" stroke-width="10" stroke-linecap="round" stroke-linejoin="round"/>
    <path d="M52,58 L67,75" stroke="#C6F25A" stroke-width="10" stroke-linecap="round"/>
    <circle cx="76" cy="31" r="5.5" fill="#fff"/>
  </svg>
</div>"""
SPLASH = """<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@color/repique_splash"/>
    <item android:drawable="@drawable/repique_mark" android:gravity="center" android:width="132dp" android:height="132dp"/>
</layer-list>
"""
# The system splash masks its icon with a circle: keep the dot of the mark inside it.
SPLASH_ICON = """<?xml version="1.0" encoding="utf-8"?>
<inset xmlns:android="http://schemas.android.com/apk/res/android" android:drawable="@drawable/repique_mark" android:inset="14%"/>
"""
# The name outside paths, addresses and identifiers: "Documents/openGym" and repository links stay.
NAME = re.compile(r"(?<![A-Za-z0-9_/.@-])openGym(?![A-Za-z0-9_/]|\.[A-Za-z]|-[<0-9])")
INTRO = """      <div className="muted" style={{ marginBottom: 34 }}>Seu diário de treino. Rotinas, séries e evolução ficam neste aparelho, sem conta e sem internet.</div>
      <Button variant="primary" onClick={() => chooseLocalMode()}>Começar</Button>
      <div className="dim small" style={{ marginTop: 26, lineHeight: 1.5 }}>
        Faça uma cópia de segurança de vez em quando em Configurações, Dados e backup.
      </div>
"""
ICON = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/repique_lime"/>
    <foreground android:drawable="@drawable/repique_mark_ink"/>
</adaptive-icon>
"""


ABOUT = """        Repique · interface do openGym v{__APP_VERSION__}, de Duarte Santos e colaboradores · {t('free & open source (AGPL v3)')}<br />
        <a href="https://github.com/lucasdossantosxl-cyber/app-gym" target="_blank" rel="noopener"><span>Código-fonte do Repique</span></a><br />
        <a href="https://github.com/DuarteSantos8/openGym" target="_blank" rel="noopener"><span>Código-fonte do openGym</span></a><br />
        Fotos dos exercícios: free-exercise-db, em domínio público. As mídias do Gym visual não fazem parte deste app.
"""


def swap(path, old, new, count=1):
    text = path.read_text()
    assert text.count(old) == count, (path.name, old[:60], text.count(old))
    path.write_text(text.replace(old, new))


def honest(front):
    """After the rename, keep every statement true: who made what, and where each link leads."""
    settings = front / "src/views/Settings.jsx"
    text = settings.read_text()
    start = text.index("        Repique v{__APP_VERSION__} · {t('free & open source (AGPL v3)')}<br />")
    end = text.index("      </div>", start)
    assert "Gym visual" in text[start:end]
    settings.write_text(text[:start] + ABOUT + text[end:])
    # Donations go to the author of the interface, so the section says so.
    swap(settings, """title={t('Support Repique')} footer={play ? undefined : t('Repique is free: no ads, no subscriptions, no tracking. A coffee keeps it that way.')}""",
         """title="Apoiar o openGym" footer="A interface de treino do Repique vem do openGym, de Duarte Santos. Estes links apoiam o projeto original.\"""")
    # The release notes are the other project's.
    text = settings.read_text()
    text, rows = re.subn(r"      <Section>\n        <Row icon=\"sparkles\"[^\n]*\n          onClick=\{\(\) => openWhatsNew\(\)\} />\n      </Section>\n", "", text)
    assert rows == 1
    # Watches, assistants and the self-hosted server belong to the openGym ecosystem, not to this app.
    old = ".filter(g => g.ids.length).map(g => ("
    assert text.count(old) == 1
    settings.write_text(text.replace(old, ".filter(g => g.ids.length && g.title !== 'Connections').map(g => ("))
    # Problems with this build are reported to Repique, not to the openGym maintainers.
    report = front / "src/lib/bug-report.js"
    swap(report, "return `https://github.com/${repo}/issues/new?${q}`",
         "return 'https://github.com/lucasdossantosxl-cyber/app-gym/issues/new?' + new URLSearchParams({ title: 'Problema no Repique ' + (version || '') })")
    # No Gym visual media ships here, so its credit line would be wrong on printed plans.
    text = (front / "src/lib/print-pictures.js").read_text()
    text, credits = re.subn(r"export const MEDIA_CREDIT = '[^']*'", "export const MEDIA_CREDIT = ''", text)
    assert credits == 1
    (front / "src/lib/print-pictures.js").write_text(text)


def brand(front):
    """openGym's name and logo are not part of its licence. Show Repique's own in every screen."""
    shutil.copyfile(OVERLAY / "BrandLogo.jsx", front / "src/components/BrandLogo.jsx")
    for path in sorted((front / "src").rglob("*")):
        if path.suffix not in (".js", ".jsx", ".mjs") or ".test." in path.name or path.name == "update.js":
            continue
        text = path.read_text()
        changed = NAME.sub("Repique", text).replace(" · opengym.ch", "")
        changed = changed.replace("Repique · Repique v", "Repique · interface openGym v")
        if changed != text:
            path.write_text(changed)
    # The launcher icons of the other brand are not offered, and its release notes are not ours.
    (front / "src/components/AppIconRow.jsx").write_text("export default function AppIconRow() { return null }\n")
    notes = front / "src/lib/whats-new.js"
    text = notes.read_text()
    for name in ("takeWhatsNew(S, version, store = storage()) {", "takeUpdateNudge(latest, current, now = Date.now(), store = storage()) {"):
        assert name in text, name
        text = text.replace(name, name + "\n  return false", 1)
    notes.write_text(text)

    honest(front)
    # Repique fala português e funciona no aparelho: a abertura não oferece o servidor do outro projeto.
    intro = front / "src/views/MobileOnboarding.jsx"
    text = intro.read_text()
    start = text.index("""      <div className="muted" style={{ marginBottom: 34 }}>{t('How do you want to use Repique?')}</div>""")
    last = """<Button icon="gear" onClick={() => openCfAccess()}>{t('Connection settings')}</Button>\n"""
    end = text.index(last, start) + len(last)
    text = text[:start] + INTRO + text[end:]
    assert text.count("    <LanguageChip />\n") == 1
    intro.write_text(text.replace("    <LanguageChip />\n", ""))
    store = front / "src/store/useStore.js"
    text = store.read_text()
    fallback = "  } catch (e) { /* ignore */ }\n  return 'en'\n}"
    assert text.count(fallback) == 1
    store.write_text(text.replace(fallback, fallback.replace("'en'", "'pt-BR'")))

    page = front / "index.html"
    html = page.read_text()
    html, boots = re.subn(r'<div id="boot" aria-hidden="true">.*?</div>', lambda _: BOOT, html, count=1, flags=re.S)
    assert boots == 1
    html = html.replace("<title>openGym</title>", "<title>Repique</title>")
    html = html.replace('"apple-mobile-web-app-title" content="openGym"', '"apple-mobile-web-app-title" content="Repique"')
    html = html.replace("#boot svg{width:112px;", "#boot svg{width:96px;animation:boot-in .3s ease-out both;")
    html = html.replace("@keyframes boot-rep{50%{transform:translateY(-26px)}}",
                        "@keyframes boot-rep{50%{opacity:.6}}@keyframes boot-in{from{opacity:0;transform:scale(.86)}}")
    assert "boot-in" in html
    page.write_text(html)

    gift = front / "src/seasonal/christmas.jsx"
    text, gifts = re.subn(r'<img src="app-icons/christmas\.png"[^>]*/>', '<span className="xm-gift-img" />', gift.read_text())
    assert gifts == 1
    gift.write_text(text)
    for old in [*(front / "public/app-icons").glob("*.png"), front / "public/icon-180.png", front / "public/icon-512.png"]:
        old.unlink(missing_ok=True)

    # Native splash: one vector for every density and orientation, in place of the other logo's bitmaps.
    res = front / "android/app/src/main/res"
    for old in res.glob("drawable*/splash.png"):
        old.unlink()
    shutil.copyfile(ROOT / "app/src/main/res/drawable/ic_logo.xml", res / "drawable/repique_mark.xml")
    (res / "drawable/splash.xml").write_text(SPLASH)
    (res / "values/repique.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources><color name="repique_splash">#0B0D0C</color><color name="repique_lime">#C6F25A</color></resources>\n')
    styles = res / "values/styles.xml"
    text = styles.read_text()
    assert "#FF0C0E12" in text
    styles.write_text(text.replace('<item name="windowSplashScreenBackground">#FF0C0E12</item>',
        '<item name="windowSplashScreenBackground">@color/repique_splash</item>\n'
        '        <item name="windowSplashScreenAnimatedIcon">@drawable/repique_splash_icon</item>'))
    (res / "drawable/repique_splash_icon.xml").write_text(SPLASH_ICON)

    # One launcher entry with Repique's icon. The other brand's icon set is left out of the package.
    for old in [*res.glob("mipmap*/ic_launcher*"), res / "drawable/ic_launcher_monochrome.xml"]:
        old.unlink(missing_ok=True)
    shutil.copyfile(ROOT / "app/src/main/res/drawable/ic_logo_ink.xml", res / "drawable/repique_mark_ink.xml")
    (res / "mipmap-anydpi-v26/ic_launcher.xml").write_text(ICON)
    manifest = res.parent / "AndroidManifest.xml"
    text = manifest.read_text()
    text, removed = re.subn(r'[ \t]*<activity-alias\s+android:name="\.Icon(?!Default")\w+".*?</activity-alias>\n', "", text, flags=re.S)
    assert removed >= 7 and text.count('android:name=".Icon') == 1, removed
    manifest.write_text(text.replace('android:roundIcon="@mipmap/ic_launcher_round"', 'android:roundIcon="@mipmap/ic_launcher"'))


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
    brand(front)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve())
