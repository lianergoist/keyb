#!/usr/bin/env python3
"""Henter kilder, bygger og måler en ordliste for et af sprogene i sprog_flere.py.

    python3 byg_flere.py hent|tekst|byg|maal|alt <sprog>

Samme opskrift som byg_ordliste.py (undertekster + Wikipedia + stavekontrol), men med flere skriftsystemer.
Forskelle: hele undertekster fra OPUS i stedet for færdige ordtællinger, ordpar fra begge kilder, og
ord uden for en mangelfuld stavekontrol godkendes på hyppighed.
"""
import argparse, bz2, gzip, math, re, shutil, subprocess, sys, time, unicodedata
from collections import Counter, defaultdict
from multiprocessing import get_context

import byg_ordliste as gl
import udtraek_wikipedia as uw
from sprog import HER, KILDER
from sprog_flere import FLERE, MED_STORE, OMRAADER

PROCESSER, MAX_LAENGDE, FILM_MB = 2, 32, 300
STYKKER, BYTES = 100, 5 * 2**20
fork = get_context("fork")

NAVNERUM = re.compile(r"\[\[\s*:?[^\[\]|:\n]{2,25}:(?!\s)(?:[^\[\]]|\[\[[^\[\]]*\]\])*\]\]")
DELE = re.compile(r"(?<=[.!?:।॥؟։។…])\s+")
TEGN = str.maketrans({"’": "'", "‘": "'", "ʼ": "'", "`": "'", "´": "'", "׳": "'", "״": '"', "־": " ", "‑": "-", "‐": "-",
                      "\u00a0": " ", "\u200b": "", "\u200e": "", "\u200f": "", "\ufeff": "", "\u00ad": "", "\u2060": ""})
ARABISK = re.compile("[\u064b-\u0652\u0670\u0640]")
CHILLU = [(a + "\u0d4d", b) for a, b in zip("ണനരലള", "ൺൻർൽൾ")]
CHILLU_RE = re.compile("([ണനരലള])\u0d4d\u200d")
CHILLU_D = {a[0]: b for a, b in CHILLU}
_hr, _cs = ("èæðÈÆÐ", "čćđČĆĐ"), ("ìèøùÌÈØÙ", "ěčřůĚČŘŮ")
# undertekster gemt i et forkert tegnsæt; kun tegn, som sproget ikke selv bruger
TEGNFEJL = {k: str.maketrans(*v) for k, v in {
    "hr": _hr, "sr": _hr, "sr_ZZ": _hr, "sl": _hr, "cs": _cs, "sk": ("è¾òÈ", "čľňČ"), "hu": ("õûÕÛ", "őűŐŰ"),
    "ro": ("ãºþªÞÃ", "ășțȘȚĂ"), "tr": ("ýþðÝÞÐ", "ışğİŞĞ"), "is": ("đūĐŪ", "ðþÐÞ")}.items()}
UZ = [(a, b) for a, b in zip("oʻ gʻ sh ch yo yu ya ye ts a b d e f g h i j k l m n o p q r s t u v x y z ʼ".split(),
                             "ў ғ ш ч ё ю я е ц а б д е ф г ҳ и ж к л м н о п қ р с т у в х й з ъ".split())]
CYR = "абвгдђежзијклљмнњопрстћуфхцчџш"
LAT = "a b v g d đ e ž z i j k l lj m n nj o p r s t ć u f h c č dž š".split()
TIL_LAT = {ord(c): l for c, l in zip(CYR, LAT)} | {ord(c.upper()): l.capitalize() for c, l in zip(CYR, LAT)}
TIL_CYR = {l: c for c, l in zip(CYR, LAT)} | {l.capitalize(): c.upper() for c, l in zip(CYR, LAT)} | \
          {l.upper(): c.upper() for c, l in zip(CYR, LAT)}
LAT_RE = re.compile("|".join(sorted(map(re.escape, TIL_CYR), key=len, reverse=True)))


class Sprog:
    def __init__(self, kode):
        self.kode, k = kode, FLERE[kode]
        self.k, self.skrift = k, k["skrift"]
        self.store = self.skrift in MED_STORE
        self.wiki = k.get("wiki", kode)
        self.film = k.get("film", kode)
        self.mappe = KILDER / kode
        tegn = "".join(chr(c) for a, b in OMRAADER[self.skrift] for c in range(a, b + 1)
                       if unicodedata.category(chr(c))[0] in "LM")
        if kode == "uz":
            tegn += "ʻʼ"
        self.klasse = "[" + re.escape(tegn) + "]"
        led = "'-" + {"ca": "·", "fa": "\u200c", "he": '"'}.get(kode, "")
        if self.skrift in ("deva", "bengali", "kannada", "telugu", "malayalam", "tamil"):
            led += "\u200c\u200d"
        led = "[" + "".join(re.escape(c) for c in led) + "]"
        K = self.klasse
        ekstra = "'n(?!\\w)|" if kode == "af" else ""
        self.ord = re.compile(rf"(?<!\w)(?:{ekstra}{K}+(?:{led}{K}+)*)(?!\w|{K})")
        self.deler = None

    def lav(self, t):
        if self.kode in ("tr", "az"):
            t = t.replace("İ", "i").replace("I", "ı")
        return t.lower().replace("i\u0307", "i")

    def stor(self, o):
        if not self.store:
            return o
        f = "İ" if self.kode in ("tr", "az") and o[0] == "i" else o[0].upper()
        return f + o[1:] if len(f) == 1 else o

    def norm(self, t):
        t = unicodedata.normalize("NFC", t.translate(TEGN))
        k = self.kode
        if k in ("ar", "fa"):
            t = ARABISK.sub("", t)
            if k == "fa":
                t = t.replace("ي", "ی").replace("ك", "ک")
        elif k == "ro":
            t = t.replace("ş", "ș").replace("ţ", "ț").replace("Ş", "Ș").replace("Ţ", "Ț")
        elif k == "uz":
            t = re.sub(r"(?<=[OoGg])'(?=\w|\W|$)", "ʻ", t)
            t = re.sub(r"(?<=\w)'(?=\w)", "ʼ", t)
        elif k == "ml":
            t = CHILLU_RE.sub(lambda m: CHILLU_D[m[1]], t)
        elif k == "hy":
            t = re.sub("[՛՜՞]", "", t).replace("եւ", "և")
        elif k == "sr":
            t = LAT_RE.sub(lambda m: TIL_CYR[m[0]], t) if not re.search("[а-я]", t) else t
        elif k == "sr_ZZ":
            t = t.translate(TIL_LAT)
        elif k == "ca":
            t = t.replace("ŀ", "l·").replace("l··", "l·").replace("l•l", "l·l")
        if self.skrift == "kyril":
            t = t.replace("\u0301", "")
        return self.opdel(t) if self.k.get("del_ord") else t

    def opdel(self, t):
        """Thai, lao og khmer: sæt mellemrum mellem ordene (et oprindeligt mellemrum bliver til to)."""
        import icu
        if self.deler is None:
            self.deler = icu.BreakIterator.createWordInstance(icu.Locale(self.k["del_ord"]))
            self.stykke = re.compile(self.klasse + "+")
        def del_(m):
            s, p, ud = m[0], 0, []
            self.deler.setText(s)
            for e in self.deler:
                ud.append(s[p:e])
                p = e
            return " ".join(ud)
        return self.stykke.sub(del_, t.replace(" ", "  "))


# ---------- hent ----------
def curl(url, ud, *flere):
    subprocess.run(["curl", "-fsSL", "--retry", "5", "--retry-delay", "20", "--connect-timeout", "30",
                    *flere, "-o", str(ud), url], check=True)


def hent(sp):
    m = sp.mappe
    m.mkdir(exist_ok=True)
    (HER / "testtekst" / sp.kode).mkdir(exist_ok=True)
    bog = sp.k["ordbog"]
    if bog and bog != "voikko":
        for e in ("aff", "dic"):
            if bog[0] == "/":
                shutil.copyfile(f"{bog}.{e}", m / f"ordbog.{e}")
            else:
                curl(f"{bog}.{e}", m / f"ordbog.{e}")
    if sp.kode == "ms":  # første linje skal være antallet af ord
        d = (m / "ordbog.dic").read_bytes()
        (m / "ordbog.dic").write_bytes(d.lstrip(b"#"))
    t = sp.k["tatoeba"]
    try:
        curl(f"https://downloads.tatoeba.org/exports/per_language/{t}/{t}_sentences.tsv.bz2", m / "t.bz2")
        linjer = [l.split("\t")[2] for l in bz2.decompress((m / "t.bz2").read_bytes()).decode().splitlines()]
        (m / "t.bz2").unlink()
    except Exception as e:
        print(f"{sp.kode}: ingen Tatoeba ({e})")
        linjer = []
    (m / "tatoeba.txt").write_text("\n".join(linjer) + "\n", "utf-8")
    hent_film(sp)
    hent_wiki(sp)


def hent_film(sp):
    """Højst ca. FILM_MB tekst, jævnt fordelt: hver k'te linje."""
    ud = sp.mappe / "film_raa.gz"
    if not sp.film:
        return
    url = f"https://object.pouta.csc.fi/OPUS-OpenSubtitles/{sp.k.get('film_version', 'v2024')}/mono/{sp.film}.txt.gz"
    k = max(1, math.ceil(laengde(url) / 1e6 * 2.8 / FILM_MB))
    subprocess.run(["bash", "-o", "pipefail", "-c",
                    'curl -fsSL --retry 5 "$1" | zcat | LC_ALL=C awk -v k="$2" "NR%k==0" | gzip -3 > "$3"',
                    "_", url, str(k), str(ud)], check=True)


def laengde(url):
    h = subprocess.run(["curl", "-fsSIL", "--retry", "5", url], capture_output=True, text=True, check=True).stdout
    return max(int(l.split(":")[1]) for l in h.lower().splitlines() if l.startswith("content-length"))


def hent_wiki(sp):
    # Wikimedias officielle spejl i Sverige er meget hurtigere end deres egen server, som er reserve
    w = f"{sp.wiki}wiki"
    url = f"https://mirror.accum.se/mirror/wikimedia.org/dumps/{w}/20261201/{w}-20261201-pages-articles-multistream.xml.bz2"
    try:
        laengde(url)
    except (subprocess.CalledProcessError, ValueError):
        url = f"https://dumps.wikimedia.org/{w}/latest/{w}-latest-pages-articles-multistream.xml.bz2"
    dump = sp.mappe / "dump"
    shutil.rmtree(dump, ignore_errors=True)
    dump.mkdir()
    n = laengde(url)
    if n <= STYKKER * BYTES:  # små udgaver hentes helt
        curl(url, dump / "hel.bz2")
        return
    kald = []
    for i in range(STYKKER):
        start = i * (n - BYTES) // (STYKKER - 1)
        kald += ["--next"] * bool(kald) + ["-fsSL", "--retry", "5", "-r", f"{start}-{start + BYTES - 1}",
                                           "-o", str(dump / f"{i:03}.bz2"), url]
    subprocess.run(["curl", *kald], check=True)
    if [f for f in dump.iterdir() if f.stat().st_size != BYTES] or len(list(dump.iterdir())) != STYKKER:
        raise SystemExit("Wikipedia blev ikke hentet helt")


# ---------- tekst ----------
def saetninger(t):
    t = NAVNERUM.sub("", t)
    for linje in uw.rens(t, re.compile(r"(?!)")):
        yield from DELE.split(linje)


def wiki_del(opgave):
    sp, fil, start, ende, nr = opgave
    with fil.open("rb") as f:
        f.seek(start)
        data = f.read(ende - start)
    starter = [m.start() for m in re.finditer(re.escape(uw.STROEM), data)]
    if fil.name == "hel.bz2":
        starter.append(len(data))
    antal, set_, artikler = Counter(), Counter(), 0
    store = re.compile(r"[^\W\d_a-zß-öø-ÿ]\w*") if sp.store else None
    with gzip.open(sp.mappe / "wiki" / f"{nr:03}.txt.gz", "wt", encoding="utf-8", compresslevel=3) as ud:
        for a, b in zip(starter, starter[1:]):
            try:
                xml = bz2.decompress(data[a:b]).decode("utf-8", "replace")
            except (OSError, ValueError):
                continue
            for side in uw.SIDE.findall(xml):
                m = uw.TEKST.search(side)
                if "<ns>0</ns>" not in side or "<redirect" in side or not m or len(m[1]) > 400_000:
                    continue
                gemt = []
                for s in saetninger(m[1]):
                    # robotskrevne artikler: samme sætning med andre tal og navne tælles højst tre gange
                    n = hash(re.sub(r"\d+", "0", "".join(w for w in s.split(" ") if not w[:1].isupper())))
                    set_[n] += 1
                    if set_[n] <= 3:
                        gemt.append(sp.norm(s))
                if gemt:
                    artikler += 1
                    tekst = "\n".join(gemt)
                    ud.write(tekst + "\n\n")
                    antal.update(sp.ord.findall(sp.lav(tekst)))
    return antal, artikler


def wiki_opgaver(sp):
    for i, f in enumerate(sorted((sp.mappe / "dump").glob("*.bz2"))):
        n = f.stat().st_size
        if f.name != "hel.bz2":
            yield sp, f, 0, n, i
            continue
        data = f.read_bytes()  # del ved strømgrænser i stykker à ca. 5 MB
        starter = [m.start() for m in re.finditer(re.escape(uw.STROEM), data)]
        graenser = [starter[0]]
        for x in starter:
            if x - graenser[-1] >= BYTES:
                graenser.append(x)
        for j, (a, b) in enumerate(zip(graenser, graenser[1:] + [n])):
            yield sp, f, a, b, j


wiki_kendt = set()


def film_del(opgave):
    """Linjer i forkert tegnsæt eller på et andet sprog sorteres fra: mindst halvdelen af ordene skal kendes fra Wikipedia."""
    sp, linjer = opgave
    gemt = []
    for l in linjer:
        l = sp.norm(l.translate(TEGNFEJL.get(sp.kode, {})))
        o = sp.ord.findall(sp.lav(l))
        if o and 2 * sum(x in wiki_kendt for x in o) >= len(o):
            gemt.append(l)
    tekst = "\n".join(gemt)
    return tekst, Counter(sp.ord.findall(sp.lav(tekst)))


def film_bidder(sp):
    linjer, n = [], 0
    if (sp.mappe / "film_raa.gz").is_file():
        with gzip.open(sp.mappe / "film_raa.gz", "rt", encoding="utf-8", errors="replace") as f:
            for l in f:
                linjer.append(l.rstrip("\n"))
                if len(linjer) == 100_000:
                    n += 1
                    yield sp, linjer
                    linjer = []
    if n < 10:  # få undertekster: brug også hver anden Tatoeba-sætning (de øvrige er testtekst)
        linjer += (sp.mappe / "tatoeba.txt").read_text("utf-8").splitlines()[1::2]
    yield sp, linjer


def gem_antal(sti, antal):
    with sti.open("w", encoding="utf-8") as f:
        f.writelines(f"{o} {n}\n" for o, n in antal.most_common() if n >= 2)


def tekst(sp):
    m = sp.mappe
    for d in ("wiki", "film"):
        shutil.rmtree(m / d, ignore_errors=True)
        (m / d).mkdir()
    antal, artikler = Counter(), 0
    global wiki_kendt
    with fork.Pool(PROCESSER) as pool:
        for a, n in pool.imap_unordered(wiki_del, wiki_opgaver(sp)):
            antal.update(a)
            artikler += n
            if len(antal) > 6_000_000:  # hold hukommelsen nede
                antal = Counter({o: c for o, c in antal.items() if c > 1})
        gem_antal(m / "wiki_ord.txt", antal)
        wiki_kendt = {o for o, n in antal.most_common(500_000) if n >= 4}
        print(f"{sp.kode}: wiki {artikler} artikler, {sum(antal.values())} ord", flush=True)
    antal = Counter()
    with fork.Pool(PROCESSER) as pool:  # ny pool, så processerne arver wiki_kendt
        for i, (t, a) in enumerate(pool.imap(film_del, film_bidder(sp))):
            with gzip.open(m / "film" / f"{i:03}.txt.gz", "wt", encoding="utf-8", compresslevel=3) as ud:
                ud.write(t + "\n")
            antal.update(a)
        gem_antal(m / "film.txt", antal)
    print(f"{sp.kode}: undertekster {sum(antal.values())} ord", flush=True)
    test = [l for l in (m / "tatoeba.txt").read_text("utf-8").splitlines()[0::2] if l][:20_000]
    if test:
        (HER / "testtekst" / sp.kode / "tatoeba.txt").write_text("\n".join(map(sp.norm, test)) + "\n", "utf-8")
    shutil.rmtree(m / "dump", ignore_errors=True)
    (m / "film_raa.gz").unlink(missing_ok=True)


# ---------- byg ----------
VI = {x + b: a + y for x, y, aa, bb in (("o", "a", "òóỏõọ", "àáảãạ"), ("o", "e", "òóỏõọ", "èéẻẽẹ"), ("u", "y", "ùúủũụ", "ỳýỷỹỵ"))
      for a, b in zip(aa, bb)}
VI_GL = {v: k for k, v in VI.items()}


class Stave(gl.Stavekontrol):
    def __init__(self, sp):
        self.sp, self.voikko, self.boeger = sp, None, []
        bog = sp.k["ordbog"]
        if bog == "voikko":
            import libvoikko
            self.voikko = libvoikko.Voikko("fi")
        elif bog:
            gl.SPROG[sp.kode] = {"ordboeger": ["ordbog"]}
            super().__init__(sp.kode)

    def ok(self, o):
        if self.voikko:
            return self.voikko.spell(o)
        if o == "xqzjk" and self.sp.kode == "uk":  # ordbogen ser bort fra latinske bogstaver
            return False
        return super().ok(o)

    def form(self, o):
        """Den skrivemåde, ordbogen kender, eller None."""
        if self.sp.kode == "uz":  # ordbogen er kyrillisk
            c = re.sub("(^|[aouieʻ])e", r"\1э", o)
            for a, b in UZ:
                c = c.replace(a, b)
            return o if self.ok(c) else self.sp.stor(o) if self.ok(c[0].upper() + c[1:]) else None
        if self.sp.kode == "ml":  # ordbogen bruger den gamle skrivemåde af slutkonsonanter
            gammel = "".join({b: a + "\u200d" for a, b in CHILLU}.get(c, c) for c in o)
            if self.ok(gammel):
                return o
        if self.sp.kode == "vi":  # både hòa og hoà er rigtige
            n = re.sub("(o)([àáảãạ])|(o)([èéẻẽẹ])|(u)([ỳýỷỹỵ])", lambda m: VI[m[0]], o)
            g = re.sub("[òóỏõọ][ae]|[ùúủũụ]y", lambda m: VI_GL[m[0]], o)
            if self.ok(n) or self.ok(g):
                return o
        for f in dict.fromkeys((o, self.sp.stor(o))):
            for v in dict.fromkeys((f, f.replace("'", "’"), f.replace("ʻ", "'").replace("ʼ", "'"), f.replace("ʻ", "‘").replace("ʼ", "’"),
                                    f.replace("\u200c", ""), unicodedata.normalize("NFC", f).replace("য\u09bc", "\u09df")
                                    .replace("ড\u09bc", "\u09dc").replace("ঢ\u09bc", "\u09dd"))):
                if self.ok(v):
                    return f
        if self.sp.store and len(o) <= 5 and self.ok(o.upper()) and "'" not in o:
            return o.upper()
        return None


stave, ordnumre, sprog = None, {}, None


def tjek(o):
    return o, stave.form(o)


def laes_antal(sti, sp, mindst):
    """Sti -> antal pr. ord og det samlede antal."""
    antal, total = {}, 0
    with sti.open(encoding="utf-8") as f:
        for linje in f:
            o, _, n = linje.rstrip("\n").rpartition(" ")
            n = int(n)
            total += n
            if n >= mindst and len(o) <= MAX_LAENGDE and (len(o) > 1 or o in sp.k["enkelt"]) \
                    and unicodedata.category(o[0])[0] != "M" and not re.search(r"(.)\1\1", o):
                antal[o] = n
    return antal, total


def uden_accent(o):
    return "".join(c for c in unicodedata.normalize("NFD", o) if not unicodedata.combining(c)).replace("đ", "d").replace("ł", "l").replace("ı", "i")


def saml_accenter(film, wiki):
    """Undertekster uden accenter (ro 'in' for 'în'): læg antallet over til den form, Wikipedia bruger."""
    bedst = {}
    for o, n in wiki.items():
        a = uden_accent(o)
        if a != o and n > wiki.get(bedst.get(a), 0):
            bedst[a] = o
    flyttet = 0
    for a, o in bedst.items():
        if a in film and wiki[o] >= 20 and wiki[o] > 20 * wiki.get(a, 0):
            film[o] = film.get(o, 0) + film.pop(a)
            flyttet += 1
    return flyttet


def tael_par(opgave):
    """Ordpar (højst én gang pr. artikel, for undertekster pr. linje) og skrivemåder midt i sætninger."""
    filer, film = opgave
    sp, antal, former, n_ord = sprog, Counter(), Counter(), len(ordnumre)
    for sti in filer:
        with gzip.open(sti, "rt", encoding="utf-8") as f:
            artikel = set()
            for linje in f:
                if linje == "\n" or film:
                    antal.update(artikel)
                    artikel = set()
                prev, slut, foerste = None, -9, True
                for m in sp.ord.finditer(linje):
                    raa = m[0]
                    nr = ordnumre.get(sp.lav(raa))
                    if m.start() == slut + 1 and linje[slut] == " ":
                        if prev is not None and nr is not None:
                            artikel.add(prev * n_ord + nr)
                        if nr is not None and sp.store:
                            former[raa] += 1
                    prev, slut = nr, m.end()
            antal.update(artikel)
    return film, {k: v for k, v in antal.items() if v >= 2}, {k: v for k, v in former.items() if v >= 2}


def byg(sp, version="1", ud_sti=None, film_par=True):
    global stave, ordnumre, sprog
    sprog, m = sp, sp.mappe
    spaerret, smaa, udelad, store = (gl.laes_liste(n, sp.kode) for n in ("spaerrede", "smaa", "udelad", "store"))
    wiki, wiki_total = laes_antal(m / "wiki_ord.txt", sp, 3)
    mindst = 8 if wiki_total > 2e7 else 5 if wiki_total > 5e6 else 3
    wiki = {o: n for o, n in wiki.items() if n >= mindst}
    film, film_total = laes_antal(m / "film.txt", sp, 5 if (m / "film.txt").stat().st_size > 3e6 else 2)
    flyttet = saml_accenter(film, wiki) if sp.skrift in ("latin", "graesk") and sp.kode != "vi" else 0
    film_andel = 0.7 * min(1, math.sqrt(film_total / 5e6))
    f_, w_ = film_andel / max(film_total, 1), (1 - film_andel) / max(wiki_total, 1)
    andel = {o: f_ * film.get(o, 0) + w_ * wiki.get(o, 0) for o in film.keys() | wiki.keys() if o not in udelad}
    andel = {o: v for o, v in andel.items() if v > 0}
    kandidater = sorted(andel, key=lambda o: (-andel[o], o))[:600_000]

    stave = Stave(sp)
    former, afvist = {}, []
    if sp.k["ordbog"]:
        with fork.Pool(PROCESSER) as pool:
            for o, form in pool.imap(tjek, kandidater, chunksize=500):
                if form is None and o not in sp.k["enkelt"]:
                    afvist.append(o)
                else:
                    former[o] = form or o
    else:
        afvist = kandidater
    wt = sum(wiki.values())
    daekning = sum(wiki.get(o, 0) for o in former) / max(wt, 1)
    svag = daekning < 0.85 or sp.k.get("svag", False)  # mangelfuld eller ingen ordbog: godkend også på hyppighed

    # engelske ord, der er lige så hyppige på engelsk som her, er fremmede
    eng, et = {}, 0
    if sp.skrift == "latin":
        with (KILDER / "en/film.txt").open(encoding="utf-8") as f:
            for i, l in enumerate(f):
                o, n = l.split()
                et += int(n)
                if i < 15_000:
                    eng[o] = int(n)
    def fremmed(o):
        return o not in sp.k.get("behold", ()) and o in eng and eng[o] / et > andel[o] / 2
    graense = max(mindst, min(30, round(wiki_total / 1e6)))
    def hyppig(o):
        if len(o) < 2 or fremmed(o):
            return False
        return wiki.get(o, 0) >= graense or (film.get(o, 0) >= 10 and wiki.get(o, 0) >= 2) or film.get(o, 0) >= 100
    maaske = set()
    if svag:
        maaske = {o for o in afvist if hyppig(o)}
    elif sp.store:
        maaske = {o for o in afvist if wiki.get(o, 0) >= 30 and len(o) > 2 and "'" not in o and not fremmed(o)}
    else:
        maaske = {o for o in afvist if wiki.get(o, 0) >= 50 and len(o) > 1}
    former = {o: former.get(o, o) for o in kandidater if o in former or o in maaske}
    former = dict(list(former.items())[:300_000])
    (HER / f"afviste_{sp.kode}.txt").write_text(
        "".join(f"{o} {film.get(o, 0)} {wiki.get(o, 0)}\n" for o in afvist if o not in former)[:900_000], "utf-8")

    ordnumre = {o: i for i, o in enumerate(former)}
    wf, ff = sorted((m / "wiki").glob("*.gz")), sorted((m / "film").glob("*.gz"))
    opg = [(wf[i::20], False) for i in range(20)] + ([(ff[i::20], True) for i in range(20)] if film_par else [])
    par, skrevet = {False: Counter(), True: Counter()}, defaultdict(dict)
    with fork.Pool(PROCESSER) as pool:
        for er_film, d, f in pool.imap_unordered(tael_par, [o for o in opg if o[0]]):
            par[er_film].update(d)
            for form, n in f.items():
                v = skrevet[sp.lav(form)]
                v[form] = v.get(form, 0) + n
    for o, v in skrevet.items():
        form = max(v, key=lambda x: (v[x], x))
        if form != o and o in former and v[form] >= 3 and v[form] > 20 * v.get(o, 0) and o not in smaa:
            # STORE BOGSTAVER kun for korte forkortelser
            if form[1:] == o[1:] or len(o) <= 5:
                former[o] = form
    for o in store & former.keys():
        former[o] = sp.stor(o)
    if sp.store and not svag:  # ellers kun navne, dvs. ord som næsten altid står med stort
        med = [o for o in former if o not in maaske or former[o] != o]
    else:
        med = list(former)
    med = set(med[:250_000])

    navne = list(former)
    vaegt = {False: 1.0, True: 0.0}
    sum_w, sum_f = sum(par[False].values()), sum(par[True].values())
    if sum_f and sum_w:  # samme blanding af de to kilder som for ordene
        vaegt = {False: (1 - film_andel) / sum_w, True: film_andel / sum_f}
    n_par, forrige, naeste = defaultdict(float), Counter(), defaultdict(list)
    min_par = 6 if sum_w + sum_f > 1e7 else 4 if sum_w + sum_f > 2e6 else 3
    for er_film, c in par.items():
        for k, n in c.items():
            forrige[k // len(navne)] += n * vaegt[er_film]
    for k in par[False].keys() | par[True].keys():
        a, b = par[False].get(k, 0), par[True].get(k, 0)
        x, y = divmod(k, len(navne))
        if a + b >= min_par and navne[x] in med and navne[y] in med and not {navne[x], navne[y]} & spaerret:
            naeste[x].append((a * vaegt[False] + b * vaegt[True], y))
    valgte = [(n, x, y) for x, l in naeste.items() for n, y in sorted(l, key=lambda z: (-z[0], z[1]))[:15] if n > 0]
    valgte.sort(key=lambda z: (-z[0], z[1], z[2]))
    naeste = defaultdict(list)
    for n, x, y in valgte[:190_000]:
        naeste[x].append((n, y))

    orden = [(i, o) for i, o in enumerate(navne) if o in med]
    hoejest, lavest = math.log(andel[orden[0][1]]), math.log(min(andel[o] for o in med))
    ud_sti = ud_sti or HER / f"{sp.kode}_v{version}.combined"
    kladde = str(ud_sti) + ".kladde"
    with open(kladde, "w", encoding="utf-8", newline="\n") as ud:
        ud.write(f"dictionary=main:{sp.kode},locale={sp.kode},description={sp.k['navn']} v{version},date={int(time.time())},version=1\n")
        for i, o in orden:
            f = round(15 + 225 * (math.log(andel[o]) - lavest) / (hoejest - lavest))
            ud.write(f" word={former[o]},f={f}" + (",possibly_offensive=true" if o in spaerret else "") + "\n")
            for n, y in naeste[i]:
                pf = max(1, min(255, round(255 + 254 * math.log(n / forrige[i]) / math.log(1000))))
                ud.write(f"  bigram={former[navne[y]]},f={pf}\n")
    shutil.move(kladde, ud_sti)
    print(f"{sp.kode}: {len(med)} ord, {min(len(valgte), 190_000)} ordpar | ordbog dækker {daekning:.0%}"
          f"{' (SVAG: også godkendt på hyppighed)' if svag else ''} | undertekstvægt {film_andel:.2f} | accenter {flyttet}", flush=True)


def maal(sp, *stier):
    import sammenlign as sa
    sa.ORD = sp.ord
    if not (HER / "testtekst" / sp.kode / "tatoeba.txt").is_file():
        print(f"{sp.kode}: ingen testtekst")
    for s in stier or [HER / f"{sp.kode}_v1.combined"]:
        print(sa.maal((sp.kode, str(s), None)), flush=True)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("trin", choices=["hent", "tekst", "byg", "maal", "alt"])
    p.add_argument("sprog", choices=FLERE)
    a = p.parse_args()
    sp = Sprog(a.sprog)
    for navn, trin in (("hent", hent), ("tekst", tekst), ("byg", byg), ("maal", maal)):
        if a.trin in (navn, "alt"):
            t0 = time.time()
            trin(sp)
            print(f"{sp.kode}: {navn} tog {time.time() - t0:.0f} s", flush=True)
