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
    "agachamento": "0043", "remada-curvada": "0027", "flexao": "0662",
}
# Repique records the muscle group a lift belongs to, not the muscles it works; openGym's
# taxonomy needs both, and the body map draws the target.
GROUP = {
    "Peito": ("chest", "pectorals"), "Costas": ("back", "lats"), "Ombros": ("shoulders", "delts"),
    "Bíceps": ("upper arms", "biceps"), "Tríceps": ("upper arms", "triceps"),
    "Pernas": ("upper legs", "quads"), "Glúteos": ("upper legs", "glutes"),
    "Panturrilha": ("lower legs", "calves"), "Abdômen": ("waist", "abs"),
    "Antebraço": ("lower arms", "forearms"), "Cardio": ("cardio", "cardiovascular system"),
}
EQUIPMENT = {
    "Halteres": "dumbbell", "Polia": "cable", "Peso corporal": "body weight", "Barra": "barbell",
    "Máquina": "leverage machine", "Smith": "smith machine", "Elástico": "resistance band",
    "Kettlebell": "kettlebell", "Cardio": "body weight",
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


def generated(path, index=0):
    line = [s for s in path.read_text().splitlines() if s.startswith("export ")][index]
    return json.loads(ast.literal_eval(line.split("JSON.parse(", 1)[1][:-1]))


def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n")


def swap(path, old, new, count=1):
    text = path.read_text()
    assert text.count(old) == count, (path.name, old[:60], text.count(old))
    path.write_text(text.replace(old, new))


def js_data(path, declaration, data):
    """Rewrite one of the generated catalogue modules, in the shape its builder emits."""
    text = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
    literal = text.replace("\\", "\\\\").replace("'", "\\'")
    lines = path.read_text().splitlines()
    at = next(i for i, s in enumerate(lines) if s.startswith(declaration))
    lines[at] = f"{declaration}JSON.parse('{literal}')"
    path.write_text("\n".join(lines) + "\n")


def steps_of(how):
    return [s.strip() for s in re.split(r"(?<=[.:])\s+", how) if s.strip()]


def twin_of(item, by_name):
    """The openGym row describing the same lift, when exactly one of them carries the name."""
    if item["id"] in KNOWN:
        return KNOWN[item["id"]]
    candidates = set()
    for name in (item["name"], *item.get("aliases", ())):
        candidates |= by_name.get(normalized(name), set())
    return next(iter(candidates)) if len(candidates) == 1 else None


def catalogue(front):
    """The exercise list is Repique's own: its names, photos and instructions, in Portuguese.

    openGym's 5.632 entries are translated by machine and carry no media we may ship, so the
    list opened on drills and yoga poses with grey body outlines. Of them only the rows the app
    itself names (ladders, starter plans, substitutions, imports from other apps) stay, after
    Repique's own.
    """
    lib = front / "src/lib"
    rows = generated(lib / "exercises-data.js")
    names = generated(front / "src/exercise-names/pt-BR.js")
    assert len({r["id"] for r in rows}) == len(rows) == 5632
    by_id = {r["id"]: r for r in rows}
    aliases = generated(lib / "exercises-data.js", 1)
    by_name = defaultdict(set)
    for row in rows:
        for name in (row["n"], names.get(row["id"], "")):
            if name:
                by_name[normalized(name)].add(row["id"])

    pics = front / "public/repique-media"
    pics.mkdir(exist_ok=True)
    built, photos, mapping, taken = [], {}, {}, set()
    for item in json.loads((ASSETS / "exercises.json").read_text()):
        ref = item["id"]
        # Keeping the openGym id of the same lift leaves history recorded before this build intact.
        twin = twin_of(item, by_name)
        new_id = twin if twin and twin not in taken else "rq-" + ref
        taken.add(new_id)
        mapping[ref] = new_id
        part, target = GROUP[item["group"]]
        row = {"id": new_id, "n": item["name"], "bp": part, "eq": EQUIPMENT[item["equipment"]],
               "tg": target, "mg": target, "sm": [], "cat": "strength", "st": steps_of(item["how"])}
        if twin:
            # The muscles openGym's catalogue describes, which Repique's own does not record.
            source = by_id[twin]
            row.update(bp=source["bp"], tg=source["tg"], mg=source.get("mg", source["tg"]),
                       sm=list(source.get("sm", ())))
            for flag in ("mk", "hd", "ds"):
                if flag in source:
                    row[flag] = source[flag]
        if item["cardio"]:
            row.update(bp="cardio", cat="cardio")
            row.pop("mk", None)
        built.append(row)
        photo = item.get("photo") or ref
        if all((ASSETS / "ex" / f"{photo}_{i}.jpg").is_file() for i in (0, 1)):
            for i in (0, 1):
                shutil.copyfile(ASSETS / "ex" / f"{photo}_{i}.jpg", pics / f"{photo}_{i}.jpg")
            photos[new_id] = photo
    built.sort(key=lambda r: normalized(r["n"]))

    # Rows the app names itself: skill ladders, starter plans, substitutions, imports, the tour.
    cited = set()
    for path in sorted((front / "src").rglob("*")):
        if path.suffix in (".js", ".jsx", ".mjs") and ".test." not in path.name and "locales" not in path.parts:
            cited |= set(re.findall(r"'(\d{4,5})'", path.read_text()))
    kept = sorted((by_id[i] for i in cited & set(by_id) - taken), key=lambda r: normalized(names[r["id"]]))
    final = built + kept
    ids = {r["id"] for r in final}
    assert len(ids) == len(final) and len(built) == len(mapping)

    # Portuguese names are written as sentences; CSS title-casing them reads like a shop sign.
    swap(front / "src/lib/i18n-core.js", "export const SENTENCE_CASE_LANGS = ['ru', 'uk']",
         "export const SENTENCE_CASE_LANGS = ['ru', 'uk', 'pt', 'pt-BR']")
    # An English sentence under a Portuguese name reads as a leftover. The steps under "Como fazer"
    # are in Portuguese for every exercise here, so nothing is lost by dropping the fallback.
    swap(front / "src/lib/i18n-core.js", "  return (enDescs && enDescs[ex.id]) || ex.desc || ''",
         "  return (baseLang(lang) === 'en' ? enDescs && enDescs[ex.id] : '') || ex.desc || ''")
    # The catalogue is in Portuguese; repeating every name in English doubles the length of a row.
    swap(front / "src/store/useStore.js", "  s.weighIn = false",
         "  s.enParens = { pt: false, 'pt-BR': false }\n  s.weighIn = false")

    js_data(lib / "exercises-data.js", "export const EXDB=", final)
    js_data(lib / "exercises-data.js", "export const EXALIAS=",
            {k: v for k, v in aliases.items() if v in ids and k not in ids})
    js_data(front / "src/exercise-names/pt-BR.js", "export default ",
            {r["id"]: r["n"] for r in built} | {r["id"]: names[r["id"]] for r in kept})
    save(lib / "repique-ids.json", mapping)
    save(lib / "repique-photos.json", photos)

    # Use the MIT-licensed body outlines for thumbnail targets without a Repique demonstration.
    shapes = json.loads((lib / "body-paths.js").read_text().split("export default ", 1)[1])["male"]
    out = front / "public/repique-muscles"
    out.mkdir(exist_ok=True)
    for target in sorted({r["tg"] for r in final}):
        assert re.fullmatch(r"[a-z -]+", target), target
        part = PART.get(target)
        face = shapes["front"] if part in shapes["front"]["p"] else shapes["back"]
        svg = ET.Element("svg", xmlns="http://www.w3.org/2000/svg", viewBox=face["vb"])
        for muscle, paths in face["p"].items():
            for d in paths:
                ET.SubElement(svg, "path", d=d, fill="#d85647" if muscle == part else "#a6a7aa")
        ET.ElementTree(svg).write(out / (target + ".svg"), encoding="utf-8")
    print(f"{len(final)} exercises: {len(built)} from Repique ({len(photos)} with photos), {len(kept)} from openGym")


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


ABOUT = """        Repique v{__APP_VERSION__} · {t('free & open source (AGPL v3)')}<br />
        Interface de treino do openGym 1.4.6, de Duarte Santos e colaboradores<br />
        <a href="https://github.com/lucasdossantosxl-cyber/app-gym" target="_blank" rel="noopener"><span>Código-fonte do Repique</span></a><br />
        <a href="https://github.com/DuarteSantos8/openGym" target="_blank" rel="noopener"><span>Código-fonte do openGym</span></a><br />
        Fotos dos exercícios: free-exercise-db, em domínio público. As mídias do Gym visual não fazem parte deste app.
"""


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
        changed = changed.replace("Repique · Repique v{__APP_VERSION__}", "Repique v{__APP_VERSION__} · interface do openGym 1.4.6")
        if changed != text:
            path.write_text(changed)
    # The launcher icons of the other brand are not offered, and its release notes are not ours.
    (front / "src/components/AppIconRow.jsx").write_text("export default function AppIconRow() { return null }\n")
    notes = front / "src/lib/whats-new.js"
    name = "takeWhatsNew(S, version, store = storage()) {"
    swap(notes, name, name + "\n  return false")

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


def version_name():
    """A versão que o Android grava no APK. A interface mostra a mesma, não a do openGym."""
    return re.search(r'versionName = "([^"]+)"', (ROOT / "app/build.gradle.kts").read_text()).group(1)


UPDATE_HELPERS = """
// O Repique publica cada versão com a etiqueta "android-<execução>-<tentativa>" e grava no APK o
// código "execução + 100" (app/src/main/java/br/com/meutreino/Updates.kt). É esse número, e não um
// semver, que diz se a publicação do GitHub é mais nova do que o aplicativo instalado.
export const buildOf = tag => {
  const found = /^android-(\\d{1,7})-\\d+$/.exec(String(tag || '').trim())
  return found ? Number(found[1]) + 100 : null
}
/** O nome da versão como a publicação a chama ("Repique 3.4.0"), só para mostrar na tela. */
export const versionNameOf = release => (/(\\d+\\.\\d+\\.\\d+)/.exec(String(release?.name || '')) || [])[1] || null
/** O código da versão instalada, perguntado ao Android (RepiquePlugin). Sem resposta, nada é oferecido. */
export const RELEASE_BUILD = { n: 0 }
export async function installedBuild() {
  if (!MOBILE) return Infinity
  try {
    const { registerPlugin } = await import('@capacitor/core')
    const info = await registerPlugin('Repique').appInfo()
    return Number(info?.versionCode) || Infinity
  } catch { return Infinity }
}
"""


def updates(front):
    """O aviso de versão nova é do Repique: publicação, etiqueta e versão instalada são as deste app."""
    update = front / "src/lib/update.js"
    swap(update, "env.VITE_UPDATE_REPO || 'DuarteSantos8/openGym'",
         "env.VITE_UPDATE_REPO || 'lucasdossantosxl-cyber/app-gym'")
    swap(update, "export const RELEASES_PAGE = `https://github.com/${REPO}/releases/latest`",
         "export const RELEASES_PAGE = `https://github.com/${REPO}/releases/latest`\n" + UPDATE_HELPERS)
    swap(update, """  const latestVersion = String(latest.tag_name || '').replace(/^v/, '')
  if (!latestVersion) return { hasUpdate: false, latestVersion: __APP_VERSION__, apkUrl: null, hashUrl: null }
  const hasUpdate = compareSemver(latestVersion, __APP_VERSION__) > 0""",
         """  const build = buildOf(latest.tag_name)
  const latestVersion = versionNameOf(latest) || ''
  if (!build) return { hasUpdate: false, latestVersion: __APP_VERSION__, apkUrl: null, hashUrl: null }
  const hasUpdate = build > (await installedBuild())
  if (hasUpdate) RELEASE_BUILD.n = build""")
    # O aviso na tela inicial não depende do nome da publicação: sem ele, diz só que há versão nova.
    swap(front / "src/lib/whats-new.js", "  if (!v || compareSemver(v, base(current)) <= 0) return false",
         "  if (!v) return false   // quem chama já comparou as versões (lib/update.js)")
    swap(front / "src/components/WhatsNew.jsx",
         "    if (!info?.hasUpdate || !takeUpdateNudge(info.latestVersion, __APP_VERSION__)) return\n"
         "    useUI.getState().toast(t('Repique {0} is out', info.latestVersion), { action: t('Update'), onAction: goAbout, ms: 8000 })",
         "    const { RELEASE_BUILD } = await import('../lib/update.js')\n"
         "    if (!info?.hasUpdate || !takeUpdateNudge(info.latestVersion || 'b' + RELEASE_BUILD.n, __APP_VERSION__)) return\n"
         "    const said = info.latestVersion ? t('Repique {0} is out', info.latestVersion) : 'Há uma versão nova do Repique'\n"
         "    useUI.getState().toast(said, { action: t('Update'), onAction: goAbout, ms: 8000 })")
    # Uma publicação sem o nome da versão no título ainda atualiza: a tela só não mostra o número.
    settings = front / "src/views/Settings.jsx"
    swap(settings, "t('Update to Repique v{0}', updateInfo.latestVersion)",
         "(updateInfo.latestVersion ? t('Update to Repique v{0}', updateInfo.latestVersion) : 'Baixar a versão nova')")
    swap(settings, "      const version = updateInfo.latestVersion",
         "      const version = updateInfo.latestVersion ? 'Repique v' + updateInfo.latestVersion : 'a versão nova'")
    # A publicação traz o mesmo APK com dois nomes (meu-treino.apk é o nome antigo): baixa o do Repique.
    swap(update, "  const apk = assets.find(a => /\\.apk$/i.test(a.name)",
         "  const apk = assets.find(a => a.name === 'repique.apk') || assets.find(a => /\\.apk$/i.test(a.name)")
    # Este APK se atualiza sozinho, como o do openGym: o canal tem outro nome, a capacidade é a mesma.
    swap(front / "src/lib/channel.js", "  return (await getChannel()) === 'sideload'",
         "  return ['sideload', 'repique'].includes(await getChannel())")
    swap(front / "src/views/Settings.jsx", "      const own = channel === 'sideload'",
         "      const own = channel === 'sideload' || channel === 'repique'")
    swap(front / "src/components/WhatsNew.jsx", "    if (await getChannel() !== 'sideload') return",
         "    if (!['sideload', 'repique'].includes(await getChannel())) return")
    # A versão que a interface mostra é a do Repique, a mesma que o APK grava.
    package = front / "package.json"
    data = json.loads(package.read_text())
    data["version"] = version_name()
    package.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n")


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
    catalogue(front)
    brand(front)
    updates(front)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve())
