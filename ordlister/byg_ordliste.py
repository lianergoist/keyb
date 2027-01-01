#!/usr/bin/env python3
"""Bygger en ordliste med ordpar i .combined-formatet.   python3 byg_ordliste.py en

Samme opskrift som den danske liste: 70 % undertekster, 30 % Wikipedia, ordpar fra
Wikipedia, og kun ord, som stavekontrollen kender. Kør først udtraek_wikipedia.py.
"""
import argparse, ctypes, ctypes.util, gzip, math, re, time
from collections import Counter, defaultdict
from multiprocessing import get_context

from sprog import HER, KILDER, ORD, SPROG

MAX_LAENGDE = 32
PROCESSER = 5
ordnumre, stave = {}, None
# ord, der ender på apostrof (un po'); ellers er en afsluttende apostrof en stump
MED_APOSTROF = {"it": {"po'", "va'", "fa'", "di'", "sta'", "da'", "be'"}}
# 's er både "is/has" og ejefald; kun disse fordeles, resten er ejefald, som Wikipedia tæller
S_ORD = set("it he she that there what let here who where how when one everything everyone nobody somebody "
            "something nothing everybody someone".split())


class Stavekontrol:
    def __init__(self, sprog):
        lib = ctypes.CDLL(ctypes.util.find_library("hunspell-1.7") or "libhunspell-1.7.so.0")
        lib.Hunspell_create.restype = ctypes.c_void_p
        lib.Hunspell_create.argtypes = [ctypes.c_char_p, ctypes.c_char_p]
        lib.Hunspell_spell.argtypes = [ctypes.c_void_p, ctypes.c_char_p]
        self.lib, self.boeger, self.sprog = lib, [], sprog
        for navn in SPROG[sprog]["ordboeger"]:
            aff, dic = KILDER / sprog / f"{navn}.aff", KILDER / sprog / f"{navn}.dic"
            kode = re.search(rb"^(?:\xef\xbb\xbf)?SET\s+(\S+)", aff.read_bytes(), re.M).group(1).decode()
            self.boeger.append((lib.Hunspell_create(str(aff).encode(), str(dic).encode()), kode))
            if not dic.is_file() or self.ok("xqzjk"):
                raise SystemExit(f"{navn} blev ikke indlæst korrekt")

    def ok(self, ord_):
        for h, kode in self.boeger:
            try:
                if self.lib.Hunspell_spell(h, ord_.encode(kode)):
                    return True
            except UnicodeEncodeError:
                pass
        return False

    def skrivemaade(self, ord_):
        if ord_ in MED_APOSTROF.get(self.sprog, ()):
            return ord_
        stor = ord_[0].upper() + ord_[1:]
        for form in (ord_, stor):
            if self.ok(form):
                return form
        if "'" in ord_:  # l'europe -> l'Europe
            a, b = ord_.split("'", 1)
            if b and self.ok(f"{a}'{b[0].upper()}{b[1:]}"):
                return f"{a}'{b[0].upper()}{b[1:]}"
        if self.sprog == "no" and len(ord_) > 3 and ord_[-1] == "s":  # ordbogen mangler ejefald
            for form in (ord_[:-1], stor[:-1]):
                if self.ok(form):
                    return form + "s"
        if self.ok(ord_ + "."):
            return ord_
        if len(ord_) <= 5 and self.ok(ord_.upper()):
            return ord_.upper()
        return None


def tjek(ord_):
    return ord_, stave.skrivemaade(ord_)


def laes_antal(sti, mindst, enkelt):
    antal, total = {}, 0
    with sti.open(encoding="utf-8") as f:
        for linje in f:
            ord_, _, n = linje.rstrip("\n").replace("’", "'").rpartition(" ")
            if n.isdigit():
                total += int(n)
                if int(n) >= mindst and len(ord_) <= MAX_LAENGDE and (len(ord_) > 1 or ord_ in enkelt):
                    antal[ord_] = antal.get(ord_, 0) + int(n)
    return antal, total


def saml_apostroffer(film, sprog):
    """Underteksterne har delt don't i don + 't og j'ai i j' + ai. Fordel delenes antal på hele
    ord i samme forhold som i hver anden Tatoeba-sætning (de øvrige bruges til test)."""
    med, sum_film = Counter(), sum(film.values())
    with (KILDER / sprog / "tatoeba.txt").open(encoding="utf-8") as f:
        for i, linje in enumerate(f):
            if i % 2:
                med.update(o for o in ORD.findall(linje.lower().replace("’", "'")) if "'" in o[1:-1])
    if sprog == "nl":  # foto's og zo'n mangler helt i underteksterne; brug deres andel i Tatoeba
        tatoeba_total = sum(1 for l in (KILDER / sprog / "tatoeba.txt").open(encoding="utf-8") for _ in ORD.finditer(l.lower())) / 2
        for o, n in med.items():
            if n >= 2:
                film[o] = int(n * sum_film / tatoeba_total)
        med.clear()
    if sprog == "it":  # underteksterne har mest skrevet po' uden apostrof
        film["po'"] = film.get("po'", 0) + film.pop("po", 0)
    grupper = defaultdict(list)
    for o, n in med.items():
        a, b = o.split("'", 1)
        del_ = "'" + b if sprog == "en" else a + "'"
        if n >= 2 and del_ in film:
            grupper[del_].append((o, n, a if sprog == "en" else b))
    hele = {}
    for del_, liste in grupper.items():
        if del_ == "'s":
            liste = [x for x in liste if x[2] in S_ORD]
        total = sum(n for _, n, _ in liste)
        for o, n, rest in liste:
            andel = int(film[del_] * n / total)
            hele[o] = hele.get(o, 0) + andel
            if rest in film:
                film[rest] = max(film[rest] - andel, film[rest] // 50)
    for o, n in hele.items():
        film[o] = film.get(o, 0) + n
    for o in [o for o in film if not ORD.fullmatch(o) or (o.endswith("'") and o not in MED_APOSTROF.get(sprog, ()))]:
        del film[o]


def tael_par(filer):
    """Tæller hvert par højst én gang pr. artikel, og skrivemåder midt i sætninger."""
    antal, former, n_ord = Counter(), Counter(), len(ordnumre)
    for sti in filer:
        with gzip.open(sti, "rt", encoding="utf-8") as f:
            artikel = set()
            for linje in f:
                if linje == "\n":
                    antal.update(artikel)
                    artikel = set()
                    continue
                prev, midt = None, False
                for raa in linje.split():
                    t = raa.lower()
                    kerne = t.rstrip(".,;:!?)\"»«”“…¤")
                    nr = ordnumre.get(kerne)
                    if prev is not None and nr is not None:
                        artikel.add(prev * n_ord + nr)
                    prev = nr if kerne == t else None
                    if midt and nr is not None:
                        former[raa[:len(kerne)]] += 1
                    midt = raa[-1].isalpha() or raa[-1] == ","
            antal.update(artikel)
    return {k: v for k, v in antal.items() if v >= 2}, former


def laes_liste(navn, sprog):
    sti = HER / navn / f"{sprog}.txt"
    return {l.strip().lower() for l in sti.read_text("utf-8").splitlines() if l.strip() and l[0] != "#"} if sti.is_file() else set()


def main():
    global ordnumre, stave
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("sprog", choices=SPROG)
    p.add_argument("--wiki-andel", type=float, default=0.3)
    p.add_argument("--stort-forhold", type=float, help="så mange gange oftere skal ordet stå med stort på Wikipedia")
    p.add_argument("--max-ord", type=int, default=250_000)
    p.add_argument("--max-par", type=int, default=190_000)
    p.add_argument("--par-pr-ord", type=int, default=15)
    p.add_argument("--min-par", type=int, default=6)
    p.add_argument("--version", default="1", help="fx 1.1; bruges i navnet og filnavnet")
    p.add_argument("--ud")
    a = p.parse_args()
    s, mappe = SPROG[a.sprog], KILDER / a.sprog
    forhold = a.stort_forhold or s["stort"]
    spaerret, smaa, udelad = (laes_liste(n, a.sprog) for n in ("spaerrede", "smaa", "udelad"))

    film, film_total = laes_antal(mappe / "film.txt", 5, s["enkelt"])
    saml_apostroffer(film, a.sprog)
    wiki, wiki_total = laes_antal(mappe / "wiki_ord.txt", 8, s["enkelt"])
    andel = {o: (1 - a.wiki_andel) * film.get(o, 0) / film_total + a.wiki_andel * wiki.get(o, 0) / wiki_total
             for o in film.keys() | wiki.keys() if o not in udelad}
    andel = {o: v for o, v in andel.items() if v > 0}
    kandidater = sorted(andel, key=lambda o: (-andel[o], o))

    stave = Stavekontrol(a.sprog)
    former, afvist = {}, []
    with get_context("fork").Pool(PROCESSER) as pool:  # fork, så processerne arver ordbogen
        for ord_, form in pool.imap(tjek, kandidater, chunksize=500):
            if form is None:
                afvist.append(ord_)
            else:
                former[ord_] = form
    # navne, som ordbogen mangler; de beholdes kun, hvis Wikipedia næsten altid skriver dem med stort
    # titler som "The" og "You" er ikke navne: udelad de almindeligste engelske ord
    with (KILDER / "en/film.txt").open(encoding="utf-8") as f:
        engelsk = {next(f).split()[0] for _ in range(700)}
    navne_maaske = {o for o in afvist if wiki.get(o, 0) >= 30 and len(o) > 2 and "'" not in o and o not in engelsk}
    former = {o: former.get(o, o) for o in kandidater if o in former or o in navne_maaske}
    (HER / f"afviste_{a.sprog}.txt").write_text(
        "".join(f"{o} {film.get(o, 0)} {wiki.get(o, 0)}\n" for o in afvist[:50_000]), "utf-8")

    ordnumre = {o: i for i, o in enumerate(former)}
    filer = sorted((mappe / "wiki").glob("*.txt.gz"))
    par, skrevet = Counter(), defaultdict(dict)
    with get_context("fork").Pool(PROCESSER) as pool:
        for del_, f in pool.imap_unordered(tael_par, [filer[i::20] for i in range(20)]):
            par.update(del_)
            for form, n in f.items():
                v = skrevet[form.lower()]
                v[form] = v.get(form, 0) + n
    if not par:
        raise SystemExit("Fandt ingen ordpar")
    for o, v in skrevet.items():
        form = max(v, key=lambda x: (v[x], x))
        if form != o and v[form] >= 3 and v[form] > forhold * v.get(o, 0) and o not in smaa:
            former[o] = form
    for o in laes_liste("store", a.sprog) & former.keys():
        former[o] = o[0].upper() + o[1:]
    med = [o for o in former if o not in navne_maaske or former[o] != o]
    med = set(med[:a.max_ord])

    navne, naeste, forrige = list(former), defaultdict(list), Counter()
    for k, n in par.items():
        x, y = divmod(k, len(navne))
        forrige[x] += n
        if n >= a.min_par and navne[x] in med and navne[y] in med and navne[x] not in spaerret and navne[y] not in spaerret:
            naeste[x].append((n, y))
    valgte = [(n, x, y) for x, l in naeste.items() for n, y in sorted(l, key=lambda z: (-z[0], z[1]))[:a.par_pr_ord]]
    valgte.sort(key=lambda z: (-z[0], z[1], z[2]))
    naeste = defaultdict(list)
    for n, x, y in valgte[:a.max_par]:
        naeste[x].append((n, y))

    hoejest, lavest = math.log(andel[navne[0]]), math.log(min(andel[o] for o in med))
    lokal = s.get("locale", a.sprog)
    ud_sti = a.ud or HER / f"{a.sprog}_v{a.version}.combined"
    with open(ud_sti, "w", encoding="utf-8", newline="\n") as ud:
        ud.write(f"dictionary=main:{lokal},locale={lokal},description={s['navn']} v{a.version},date={int(time.time())},version=1\n")
        for i, o in enumerate(navne):
            if o not in med:
                continue
            f = round(15 + 225 * (math.log(andel[o]) - lavest) / (hoejest - lavest))
            ud.write(f" word={former[o]},f={f}" + (",possibly_offensive=true" if o in spaerret else "") + "\n")
            for n, y in naeste[i]:
                pf = max(1, round(255 + 254 * math.log(n / forrige[i]) / math.log(1000)))
                ud.write(f"  bigram={former[navne[y]]},f={pf}\n")
    print(f"{a.sprog}: {len(med)} ord (heraf {len(med & navne_maaske)} navne fra Wikipedia) og {min(len(valgte), a.max_par)} ordpar, {len(afvist)} afvist -> {ud_sti}")


if __name__ == "__main__":
    main()
