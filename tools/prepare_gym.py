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


# Que músculo cada exercício do Repique realmente trabalha. A lista do Repique guarda só o grupo
# ("Pernas"), e o parceiro achado no openGym às vezes descreve outro movimento, então um dia de
# posterior aparecia como quadríceps e a terra aparecia como dorsal. A primeira regra cujo padrão
# bate com o nome (sem acento, em minúsculas) manda: (padrão, parte do corpo, alvo, apoios).
MUSCLES = [
    (r"panturrilha|gemeo", "lower legs", "calves", []),
    (r"caminhada do fazendeiro|farmer", "lower arms", "forearms", ["traps", "core"]),
    (r"escalador|mountain climber", "waist", "abs", ["hip flexors", "cardiovascular system"]),
    (r"encolhimento", "back", "traps", ["upper back"]),
    (r"pullover", "back", "lats", ["pectorals", "triceps"]),
    (r"crucifixo inverso|voador inverso|abertura com elastico|remada alta|face pull", "shoulders", "delts", ["upper back", "traps"]),
    (r"flexora|stiff|romeno|bom dia|good morning|posterior de coxa", "upper legs", "hamstrings", ["glutes", "spine"]),
    (r"terra sumo", "upper legs", "glutes", ["quads", "hamstrings", "spine"]),
    (r"levantamento terra", "back", "spine", ["glutes", "hamstrings", "traps"]),
    (r"aducao|adutor", "upper legs", "adductors", []),
    (r"abducao|abdutor|caminhada lateral", "upper legs", "abductors", ["glutes"]),
    (r"gluteo|elevacao pelvica|ponte|coice|pull through|kettlebell swing", "upper legs", "glutes", ["hamstrings"]),
    (r"agachamento|afundo|leg press|extensora|passada|avanco|bulgaro|hack|sissy", "upper legs", "quads", ["glutes", "hamstrings"]),
]


def muscles(row):
    """A primeira regra que reconhece o nome corrige a parte do corpo e o músculo alvo."""
    name = normalized(row["n"])
    for pattern, part, target, support in MUSCLES:
        if re.search(pattern, name):
            row.update(bp=part, tg=target, mg=target, sm=[m for m in support if m != target])
            return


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
        muscles(row)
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
# A marca na tela de abertura do sistema. O recorte circular do Android come as bordas, por isso o
# grupo "moldura" já entra encolhido; "marca" cresce ao abrir e o "ponto" dá um toque, uma vez só.
# A animação acaba exatamente na marca parada que a tela web mostra em seguida, então, mesmo cortada
# no meio por uma abertura rápida, nunca aparece um desenho pela metade.
SPLASH_ICON = """<?xml version="1.0" encoding="utf-8"?>
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable">
        <vector android:width="108dp" android:height="108dp"
            android:viewportWidth="108" android:viewportHeight="108">
            <group android:name="moldura" android:pivotX="54" android:pivotY="54"
                android:scaleX="0.72" android:scaleY="0.72">
                <group android:name="marca" android:pivotX="54" android:pivotY="54">
                    <path android:pathData="M38,75 V34 H55 A11.5,11.5 0 0 1 55,57 H38"
                        android:strokeColor="#C6F25A" android:strokeWidth="10"
                        android:strokeLineCap="round" android:strokeLineJoin="round" />
                    <path android:pathData="M52,58 L67,75"
                        android:strokeColor="#C6F25A" android:strokeWidth="10"
                        android:strokeLineCap="round" />
                    <group android:name="ponto" android:pivotX="81.5" android:pivotY="31">
                        <path android:pathData="M76,25.5 a5.5,5.5 0 1 1 0,11 a5.5,5.5 0 1 1 0,-11 z"
                            android:fillColor="#FFFFFF" />
                    </group>
                </group>
            </group>
        </vector>
    </aapt:attr>
    <target android:name="marca">
        <aapt:attr name="android:animation">
            <set xmlns:android="http://schemas.android.com/apk/res/android">
                <objectAnimator android:propertyName="scaleX" android:valueFrom="0.84"
                    android:valueTo="1" android:duration="300" android:interpolator="@android:interpolator/decelerate_quint" />
                <objectAnimator android:propertyName="scaleY" android:valueFrom="0.84"
                    android:valueTo="1" android:duration="300" android:interpolator="@android:interpolator/decelerate_quint" />
            </set>
        </aapt:attr>
    </target>
    <target android:name="ponto">
        <aapt:attr name="android:animation">
            <set xmlns:android="http://schemas.android.com/apk/res/android">
                <objectAnimator android:propertyName="scaleX" android:valueFrom="1" android:valueTo="1.35"
                    android:startOffset="300" android:duration="140" android:interpolator="@android:interpolator/decelerate_cubic" />
                <objectAnimator android:propertyName="scaleY" android:valueFrom="1" android:valueTo="1.35"
                    android:startOffset="300" android:duration="140" android:interpolator="@android:interpolator/decelerate_cubic" />
                <objectAnimator android:propertyName="scaleX" android:valueFrom="1.35" android:valueTo="1"
                    android:startOffset="440" android:duration="220" android:interpolator="@android:interpolator/overshoot" />
                <objectAnimator android:propertyName="scaleY" android:valueFrom="1.35" android:valueTo="1"
                    android:startOffset="440" android:duration="220" android:interpolator="@android:interpolator/overshoot" />
            </set>
        </aapt:attr>
    </target>
</animated-vector>
"""
# The name outside paths, addresses and identifiers: "Documents/openGym" and repository links stay.
NAME = re.compile(r"(?<![A-Za-z0-9_/.@-])openGym(?![A-Za-z0-9_/]|\.[A-Za-z]|-[<0-9])")
INTRO = """      <div className="muted" style={{ marginBottom: 20, lineHeight: 1.5 }}>Seu diário de treino, do jeito simples:
        monte a semana, registre as séries e veja a evolução.</div>
      <div className="intro-pts">
        <div className="intro-pt"><span className="intro-ic"><Icon name="dumbbell" /></span>
          <div><b>Exercícios em português</b><span>Com foto, músculo trabalhado e o passo a passo.</span></div></div>
        <div className="intro-pt"><span className="intro-ic"><Icon name="calendar" /></span>
          <div><b>A semana do seu jeito</b><span>Rotinas em dias fixos ou em rodízio, com descanso.</span></div></div>
        <div className="intro-pt"><span className="intro-ic"><Icon name="lock" /></span>
          <div><b>Tudo neste aparelho</b><span>Sem conta, sem anúncios e sem internet.</span></div></div>
      </div>
      <Button variant="primary" onClick={() => chooseLocalMode()}>Começar</Button>
      <div className="dim small" style={{ marginTop: 22, lineHeight: 1.5 }}>
        Já treina em outro app? Depois é só importar em Configurações, Dados e backup.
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
    # Pedir café e nota na loja é do outro projeto, não deste: a seção inteira sai do aplicativo.
    # O crédito ao openGym fica onde a licença pede: na tela Sobre, no README e no NOTICE.
    text = settings.read_text()
    text, gone = re.subn(r"      \{/\* Support: the project's own donation pages.*?\n      </Section>\n", "", text, flags=re.S)
    assert gone == 1
    settings.write_text(text)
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
    text = text.replace("    <LanguageChip />\n", "")
    text = text.replace("import BrandLogo from '../components/BrandLogo.jsx'",
                        "import BrandLogo from '../components/BrandLogo.jsx'\nimport Icon from '../components/Icon.jsx'")
    intro.write_text(text)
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
    html = html.replace("#boot svg{width:112px;", "#boot svg{width:96px;")
    # A tela do sistema já mostra a marca inteira: aqui ela só respira, sem nascer outra vez.
    html = html.replace("@keyframes boot-rep{50%{transform:translateY(-26px)}}",
                        "@keyframes boot-rep{50%{opacity:.62;transform:scale(.965)}}")
    assert "boot-rep{50%{opacity:.62" in html
    page.write_text(html)

    for old in [*(front / "public/app-icons").glob("*.png"), front / "public/icon-180.png", front / "public/icon-512.png"]:
        old.unlink(missing_ok=True)

    # Native splash: one vector for every density and orientation, in place of the other logo's bitmaps.
    res = front / "android/app/src/main/res"
    for old in res.glob("drawable*/splash.png"):
        old.unlink()
    shutil.copyfile(ROOT / "app/src/main/res/drawable/ic_logo.xml", res / "drawable/repique_mark.xml")
    (res / "drawable/splash.xml").write_text(SPLASH)
    (res / "values/repique.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources><color name="repique_splash">#000000</color><color name="repique_lime">#C6F25A</color></resources>\n')
    styles = res / "values/styles.xml"
    text = styles.read_text()
    assert "#FF0C0E12" in text
    styles.write_text(text.replace('<item name="windowSplashScreenBackground">#FF0C0E12</item>',
        '<item name="windowSplashScreenBackground">@color/repique_splash</item>\n'
        '        <item name="windowSplashScreenAnimationDuration">660</item>\n'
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


VERAO = """  {
    id: 'verao', title: 'Verão', icon: 'sun', tint: 'var(--orange)',
    from: [12, 1], to: [2, 28],
    colors: 'orange', colorsTitle: 'Cores de verão', colorsNote: 'Um laranja de fim de tarde enquanto o verão aparece. A sua cor volta depois.',
    workoutTitle: 'Também durante o treino', workoutNote: 'Um sol no canto do cabeçalho e melancias na tela de fim. Nunca nas suas séries.',
    during: 'Sol, coqueiro, ondas e uma melancia escondida, de dezembro a fevereiro. Nunca nas suas séries.',
    back: 'Volta em dezembro, junto com o calor.',
  },
"""


def seasons(front):
    """O tema de dezembro é o Verão, não o Natal: nada de neve, trenó ou calendário do Advento.

    O calendário do Advento (lib/advent.js) e as telas que levam a ele perguntam primeiro por
    available('christmas'); sem esse tema na lista, todas respondem que não e nada disso aparece.
    O capítulo do Natal nunca é buscado, então sai do pacote junto com a sua arte.
    """
    chunk = front / "src/seasonal"
    shutil.copyfile(OVERLAY / "seasonal-verao.jsx", chunk / "verao.jsx")
    shutil.copyfile(OVERLAY / "seasonal-verao.css", chunk / "verao.css")
    for name in ("christmas.jsx", "christmas.css", "christmas.test.jsx",
                 "advent-doors.js", "advent-doors.test.js", "snow-globe.js", "snow-globe.test.js"):
        (chunk / name).unlink(missing_ok=True)

    themes = front / "src/lib/seasonal.js"
    text = themes.read_text()
    start = text.index("  {\n    id: 'christmas'")
    end = text.index("  },\n", start) + len("  },\n")
    themes.write_text(text[:start] + VERAO + text[end:])

    swap(front / "src/components/Seasonal.jsx", "  christmas: () => import('../seasonal/christmas.jsx'),",
         "  verao: () => import('../seasonal/verao.jsx'),")
    # A busca das configurações procurava o Natal e o Advento; agora procura o verão.
    pages = front / "src/views/settings-pages.js"
    swap(pages, "const SEASON_KW = { christmas: 'christmas xmas advent calendar snow santa december' }",
         "const SEASON_KW = { verao: 'verao verão summer sol praia melancia dezembro janeiro fevereiro' }")
    text = pages.read_text()
    text, rows = re.subn(r"  \{ page: 'themes', title: '(?:Christmas|Festive colors)'[^\n]*\n", "", text)
    assert rows == 2, rows
    pages.write_text(text)
    # A linha do calendário do Advento sai das configurações com o tema que a abria.
    settings = front / "src/views/Settings.jsx"
    text = settings.read_text()
    text, cut = re.subn(r"      \{/\* Christmas: the advent calendar[^\n]*\n      \{activeSeason\(S\) === 'christmas'.*?</Section>\}\n",
                        "", text, flags=re.S)
    assert cut == 1
    settings.write_text(text)


# As palavras que o Repique diz de outro jeito. A chave é a frase em inglês do openGym; o valor,
# o que aparece na tela em português do Brasil.
WORDS = {
    # "Horário" (herdado do português europeu) soa como hora do dia; o que a aba mostra são os dias.
    'Schedule': 'Dias',
    'Schedule says when, Routines says what. Build your own or grab a starter plan.':
        'Dias diz quando, Rotinas diz o quê. Crie as suas ou pegue um plano inicial.',
    'Tap Schedule to put it on a day.': 'Toque em Dias para colocar a rotina num dia.',
    # O check-in agora começa pelo aplicativo do benefício (components/GymPass.jsx).
    'Your membership codes on Home, and NFC stickers that start a workout.':
        'Wellhub, TotalPass e a carteirinha da academia no Início, e adesivos NFC que começam um treino.',
    # A engrenagem falava do aparelho; quem abre quer ver a sua conta.
    'This phone': 'Meu usuário',
    'All data stays on this phone': 'Seus treinos ficam neste aparelho, sem conta e sem internet',
}


def wording(front):
    """Palavras do Repique no lugar das herdadas do português europeu."""
    locale = front / "src/locales/pt-BR.js"
    text = locale.read_text()
    tail = "\nexport default { ...pt, ...PT_BR_OVERRIDES }"
    assert text.count(tail) == 1
    lines = "".join(f"  {json.dumps(k, ensure_ascii=False)}: {json.dumps(v, ensure_ascii=False)},\n"
                    for k, v in WORDS.items())
    locale.write_text(text.replace(tail, "\nconst REPIQUE = {\n" + lines + "}\n" + tail[:-2] + ", ...REPIQUE }"))


def checkin(front):
    """O check-in do Repique começa pelo aplicativo do benefício; a carteirinha fica logo abaixo."""
    shutil.copyfile(OVERLAY / "GymPass.jsx", front / "src/components/GymPass.jsx")
    view = front / "src/views/CheckIn.jsx"
    swap(view, "import Icon from '../components/Icon.jsx'",
         "import Icon from '../components/Icon.jsx'\nimport GymPass from '../components/GymPass.jsx'")
    swap(view, """        <div className="sub">{cards.length ? t('Show this at the gym') : t('Add your gym card')}</div>
      </div>
    </div>
""", """        <div className="sub">{cards.length ? t('Show this at the gym') : 'Wellhub, TotalPass ou a carteirinha'}</div>
      </div>
    </div>

    <GymPass />
""")
    swap(view, "      {t('Import a photo of your membership card or scan it with the camera. No extra app needed at the gym, just open this screen.')}",
         "      Treina com cartão da academia? Escaneie a carteirinha ou importe uma foto dela, e ela fica aqui.")


def styles(front):
    """As telas que o Repique acrescenta trazem o seu próprio CSS, somado ao da interface."""
    css = front / "src/index.css"
    css.write_text(css.read_text() + "\n" + (OVERLAY / "repique.css").read_text())


def anilhas(front):
    """Montar o peso tocando nas anilhas, pela linha de anilhas embaixo da série."""
    shutil.copyfile(OVERLAY / "Anilhas.jsx", front / "src/components/Anilhas.jsx")
    workout = front / "src/views/Workout.jsx"
    swap(workout, "import CardioEffortChip from '../components/CardioEffortChip.jsx'",
         "import CardioEffortChip from '../components/CardioEffortChip.jsx'\nimport { anilhasSheet } from '../components/Anilhas.jsx'")
    # A linha vira um botão: ela já fala de anilhas, então é por ela que se monta o peso.
    swap(workout, """    return <div className="plateline">
      <Icon name="plate" />
      <span>{text}{L.missing > 0 && <> · <span className="short">{t('{0} short', fmtPlate(L.missing) + ' ' + S.unit)}</span></>}</span>
      {moves.length > 0 && <span className="moves">{moves.join(' ')}</span>}
    </div>""",
         """    const linha = Number(key)
    const montar = Number.isInteger(linha) && String(linha) === key
      ? () => anilhasSheet({
        kind: loadKind, base, unit: S.unit, inv: inventoryFor(S), weight: entry.sets[linha]?.w || 0,
        onPick: peso => onField(linha, 'w', peso),
      })
      : null
    return <div className={'plateline' + (montar ? ' plateline-btn' : '')} role={montar ? 'button' : undefined}
      tabIndex={montar ? 0 : undefined} onClick={montar || undefined}
      onKeyDown={montar ? e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); montar() } } : undefined}>
      <Icon name="plate" />
      <span>{text}{L.missing > 0 && <> · <span className="short">{t('{0} short', fmtPlate(L.missing) + ' ' + S.unit)}</span></>}</span>
      {moves.length > 0 && <span className="moves">{moves.join(' ')}</span>}
      {montar && <Icon name="calculator" className="plateline-ic" />}
    </div>""")


def importar(front):
    """Importar treino escrito: texto colado, .txt, .md, .csv, PDF, JSON de outro app ou QR code."""
    shutil.copyfile(OVERLAY / "ImportarTexto.jsx", front / "src/components/ImportarTexto.jsx")
    shutil.copyfile(OVERLAY / "lib-texto-plano.js", front / "src/lib/texto-plano.js")
    shutil.copyfile(OVERLAY / "lib-texto-plano.test.js", front / "src/lib/texto-plano.test.js")
    shutil.copyfile(OVERLAY / "lib-pdf-texto.js", front / "src/lib/pdf-texto.js")
    # O casador que veio do openGym jogava fora letras com acento ("tríceps" virava "tr ceps"),
    # o que estraga qualquer importação em português, inclusive as planilhas de outros aplicativos.
    swap(front / "src/lib/import-csv.js", r"""  let k = String(name || '').toLowerCase()
    .replace(/[()[\]]/g, ' ')""",
         r"""  let k = String(name || '').toLowerCase()
    .normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .replace(/[()[\]]/g, ' ')""")
    plan = front / "src/views/Plan.jsx"
    swap(plan, "import EmptyState from '../components/EmptyState.jsx'",
         "import EmptyState from '../components/EmptyState.jsx'\nimport { importarTextoSheet } from '../components/ImportarTexto.jsx'")
    # O arquivo de plano continua entrando: a mesma tela o reconhece e segue pelo caminho de sempre.
    swap(plan, """        { icon: 'download', label: t('Import a plan file'), onClick: () => fileRef.current?.click() },""",
         """        { icon: 'download', label: 'Importar treino', sub: 'Texto colado, arquivo do app, .md, .csv, PDF ou JSON de outro aplicativo.', onClick: importarTextoSheet },""")


def nomes(front):
    """Duas rotinas com o mesmo nome ficam iguais em toda lista: a próxima nasce numerada."""
    shutil.copyfile(OVERLAY / "lib-nomes.js", front / "src/lib/repique-nomes.js")
    plan = front / "src/views/Plan.jsx"
    swap(plan, "import { isFavRoutine } from '../lib/routine-favs.js'",
         "import { isFavRoutine } from '../lib/routine-favs.js'\nimport { nomeLivre } from '../lib/repique-nomes.js'")
    swap(plan, """  const r = { id: uid(), name: t('New routine'), emoji: DEFAULT_GLYPH, ex: [] }
  update(s => { s.routines.push(r) })""",
         """  const r = { id: uid(), name: t('New routine'), emoji: DEFAULT_GLYPH, ex: [] }
  update(s => { r.name = nomeLivre(s.routines, r.name); s.routines.push(r) })""")
    sheets = front / "src/sheets.jsx"
    swap(sheets, "import { plateSizesFor,", "import { nomeLivre } from './lib/repique-nomes.js'\nimport { plateSizesFor,")
    swap(sheets, """      const r = { id: uid(), name: t('New routine'), emoji: DEFAULT_GLYPH, ex: [{ id: ex.id, ...cfg }] }
      update(s => { s.routines.push(r) })""",
         """      const r = { id: uid(), name: t('New routine'), emoji: DEFAULT_GLYPH, ex: [{ id: ex.id, ...cfg }] }
      update(s => { r.name = nomeLivre(s.routines, r.name); s.routines.push(r) })""")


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


def avisos(front):
    """A interface pede a permissão de notificação, sem a qual o aviso de versão nova nunca aparece.

    Quem avisa é um trabalho em segundo plano (Updates.kt) e trabalho nenhum tem tela para pedir
    permissão. Pedimos nos dois momentos em que atualizar está na cabeça de quem usa: quando o
    aviso de versão nova aparece na tela inicial e quando a pessoa toca em "Procurar atualizações".
    """
    shutil.copyfile(OVERLAY / "lib-avisos.js", front / "src/lib/avisos.js")
    swap(front / "src/components/WhatsNew.jsx",
         "    useUI.getState().toast(said, { action: t('Update'), onAction: goAbout, ms: 8000 })",
         "    useUI.getState().toast(said, { action: t('Update'), onAction: goAbout, ms: 8000 })\n"
         "    // o próximo aviso chega sem o app estar aberto, se o sistema deixar\n"
         "    import('../lib/avisos.js').then(m => m.pedirAvisos())")
    swap(front / "src/views/Settings.jsx",
         "      if (!info.hasUpdate) { toast(t('You have the latest version.')); forgetDownloadedUpdate() }",
         "      if (!info.hasUpdate) { toast(t('You have the latest version.')); forgetDownloadedUpdate() }\n"
         "      import('../lib/avisos.js').then(m => m.pedirAvisos())")


def abertura(front):
    """A abertura do app: um preto só, a marca que não pisca e nenhuma espera inventada.

    Eram três quase-pretos no primeiro segundo (a tela do sistema, a tela web e o app), a marca
    renascia na passagem de uma para a outra e, pior, lib/boot.js segurava tudo até o fim de uma
    repetição do halter do openGym — uma animação que o Repique não tem. Com o app já pronto, isso
    custava até 1,25 s de tela parada em toda abertura.
    """
    page = front / "index.html"
    swap(page, "background:#0c0e12;transition:opacity .22s ease-out}",
         "background:#000;transition:opacity .24s ease-out,transform .24s ease-out}")
    # A saída dá um passo à frente, como quem entra, em vez de simplesmente sumir.
    swap(page, "#boot.out{opacity:0;pointer-events:none}",
         "#boot.out{opacity:0;transform:scale(1.045);pointer-events:none}")
    swap(page, "#boot .db{animation:boot-rep 1.25s ease-in-out .75s infinite}",
         "#boot .db{animation:boot-rep 1.9s ease-in-out .3s infinite}")

    # A cor de fundo da própria WebView: o quarto quase-preto do primeiro segundo.
    config = front / "capacitor.config.json"
    data = json.loads(config.read_text())
    data["backgroundColor"] = "#000000"
    data["plugins"]["SplashScreen"]["backgroundColor"] = "#000000"
    config.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n")

    boot = front / "src/lib/boot.js"
    swap(boot, """// Never mid-move: the logo first finishes building (about 0.7 s), and once the bar is going up
// and down it leaves when the bar is back on the floor, not halfway through a rep.
const BUILT_MS = 700, REP_DELAY_MS = 750, REP_MS = 1250

export function bootWait(t, reduced) {
  if (reduced || !Number.isFinite(t)) return 0
  if (t < REP_DELAY_MS) return Math.max(0, BUILT_MS - t)
  return (REP_MS - ((t - REP_DELAY_MS) % REP_MS)) % REP_MS
}""",
         """// A marca do Repique chega montada da tela do sistema e aqui só respira: não há construção
// para terminar nem repetição para alinhar, então a tela sai assim que o app pode desenhar.
// Os argumentos continuam porque quem chama mede a animação antes de perguntar.
export function bootWait(_t, _reduced) {
  return 0
}""")
    shutil.copyfile(OVERLAY / "lib-boot.test.js", boot.parent / "boot.test.js")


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
    seasons(front)
    wording(front)
    checkin(front)
    anilhas(front)
    importar(front)
    nomes(front)
    updates(front)
    avisos(front)
    abertura(front)
    styles(front)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve())
