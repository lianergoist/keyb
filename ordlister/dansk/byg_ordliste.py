#!/usr/bin/env python3
"""Bygger en dansk ordliste med ordpar i .combined-formatet (AOSP/HeliBoard/Fossify-prototypen).

Hyppigheder blandes fra undertekster (FrequencyWords) og Wikipedia, og ordpar kommer
fra Wikipedia. Kun ord, som Det Centrale Ordregister (COR) eller Stavekontrolden kender,
kommer med. Store bogstaver følger COR og ellers Wikipedia.
Kør først udtraek_wikipedia.py. Kræver libhunspell (på Ubuntu: libhunspell-1.7-0).

    python3 byg_ordliste.py [--wiki-andel 0.3] [--ud da_v3.combined]
"""
import argparse, ctypes, ctypes.util, gzip, math, os, re, time
from collections import Counter, defaultdict
from multiprocessing import Pool, get_context
from pathlib import Path

HER = Path(__file__).resolve().parent
KILDER = HER / "kilder"
ORD = re.compile(r"[a-zæøåéèêëáàâäöüóôíñç]+(?:[-'][a-zæøåéèêëáàâäöüóôíñç]+)*")
ENKELTBOGSTAVER = {"i", "å", "ø"}
MAX_LAENGDE = 32
PROCESSER = min(6, os.cpu_count() or 1)


class Stavekontrol:
    def __init__(self):
        aff, dic = KILDER / "da_DK.aff", KILDER / "da_DK.dic"
        for f in (aff, dic):
            if not f.is_file():
                raise SystemExit(f"Mangler {f}")
        self.lib = ctypes.CDLL(ctypes.util.find_library("hunspell-1.7") or "libhunspell-1.7.so.0")
        self.lib.Hunspell_create.restype = ctypes.c_void_p
        self.lib.Hunspell_create.argtypes = [ctypes.c_char_p, ctypes.c_char_p]
        self.lib.Hunspell_spell.argtypes = [ctypes.c_void_p, ctypes.c_char_p]
        self.h = self.lib.Hunspell_create(str(aff).encode(), str(dic).encode())
        if not self.ok("ikke") or self.ok("xqzjk"):
            raise SystemExit("Stavekontrolden blev ikke indlæst korrekt")

    def ok(self, ord_):
        return self.lib.Hunspell_spell(self.h, ord_.encode()) != 0

    def skrivemaade(self, ord_):
        """Kilderne tælles med små bogstaver; find den form, ordbogen kender."""
        if self.ok(ord_):
            return ord_
        if self.ok(ord_.capitalize()):
            return ord_.capitalize()
        if self.ok(ord_ + "."):  # forkortelser som kl. og nr.
            return ord_
        if len(ord_) <= 5 and self.ok(ord_.upper()):
            return ord_.upper()
        return None


stave = None
ordnumre = {}


def start_stavning():
    global stave
    stave = Stavekontrol()


def tjek(ord_):
    return ord_, stave.skrivemaade(ord_)


def laes_antal(sti, mindst):
    antal, total = {}, 0
    with sti.open(encoding="utf-8") as f:
        for linje in f:
            ord_, _, n = linje.rstrip("\n").rpartition(" ")
            if not n.isdigit() or not ORD.fullmatch(ord_):
                continue
            total += int(n)
            if int(n) >= mindst and len(ord_) <= MAX_LAENGDE and (len(ord_) > 1 or ord_ in ENKELTBOGSTAVER):
                antal[ord_] = int(n)
    return antal, total


def laes_cor():
    """Ord med små bogstaver -> den skrivemåde, COR bruger. Små bogstaver vinder, hvis begge findes."""
    cor = {}
    for navn, kolonne in (("cor1.5.1.0.tsv", 4), ("corext1.0.tsv", -1)):
        with (KILDER / navn).open(encoding="utf-8") as f:
            for linje in f:
                form = linje.rstrip("\n").split("\t")[kolonne].rstrip(".")
                if form and cor.get(form.lower()) != form.lower():
                    cor[form.lower()] = form
    return cor


def i_cor(ord_, cor):
    return ord_ in cor or ord_.replace("é", "e") in cor  # én, dér, allé


def tael_par(filer):
    """Tæller hvert par højst én gang pr. artikel, så skabelontekst og lister ikke fylder for meget."""
    antal, former, n_ord = Counter(), Counter(), len(ordnumre)
    for sti in filer:
        with gzip.open(sti, "rt", encoding="utf-8") as f:
            artikel = set()
            for linje in f:
                if linje == "\n":
                    antal.update(artikel)
                    artikel = set()
                    continue
                prev = None
                midt = False
                for raa in linje.split():
                    t = raa.lower()
                    # tegnsætning mellem to ord bryder parret, ligesom i tastaturet
                    kerne = t.rstrip(".,;:!?)\"»«”'…")
                    nr = ordnumre.get(kerne)
                    if prev is not None and nr is not None:
                        artikel.add(prev * n_ord + nr)
                    prev = nr if kerne == t else None
                    if midt and nr is not None:  # store bogstaver tæller kun midt i en sætning
                        former[raa[:len(kerne)]] += 1
                    midt = raa[-1].isalpha() or raa[-1] == ","
            antal.update(artikel)
    return {k: v for k, v in antal.items() if v >= 2}, former


def main():
    global ordnumre
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--wiki-andel", type=float, default=0.3, help="Wikipedias vægt, 0-1")
    p.add_argument("--uden-cor", type=float, default=1.0,
                   help="vægt for ord, der ikke står i COR; under 1 gav ikke bedre forslag i målingen")
    p.add_argument("--stort-forhold", type=float, default=20,
                   help="så mange gange oftere skal et ord i COR skrives med stort på Wikipedia")
    p.add_argument("--max-ord", type=int, default=250_000)
    p.add_argument("--par-pr-ord", type=int, default=15)
    p.add_argument("--min-par", type=int, default=6, help="mindste antal artikler med parret")
    p.add_argument("--ingen-cor", action="store_true", help="brug slet ikke COR (version 2.1)")
    p.add_argument("--navn", default="Dansk v3", help="navnet, tastaturet viser")
    p.add_argument("--ud", type=Path, default=HER / "da_v3.combined")
    a = p.parse_args()

    spaerret = {l.strip().lower() for l in (HER / "spaerrede_ord.txt").read_text("utf-8").splitlines()
                if l.strip() and not l.startswith("#")}
    engelsk = {l.strip() for l in (HER / "engelske_ord.txt").read_text("utf-8").splitlines()}
    smaa = {l.strip() for l in (HER / "smaa_ord.txt").read_text("utf-8").splitlines()}
    cor = {} if a.ingen_cor else laes_cor()
    film, film_total = laes_antal(KILDER / "da_full.txt", 3)
    wiki, wiki_total = laes_antal(KILDER / "wiki_ord.txt", 5)
    andel = {o: (1 - a.wiki_andel) * film.get(o, 0) / film_total + a.wiki_andel * wiki.get(o, 0) / wiki_total
             for o in film.keys() | wiki.keys()
             if o not in engelsk and (a.ingen_cor or i_cor(o, cor) or film.get(o, 0) + wiki.get(o, 0) >= 10)}
    for o in andel:
        if not i_cor(o, cor):
            andel[o] *= a.uden_cor
    kandidater = sorted(andel, key=lambda o: (-andel[o], o))

    start_stavning()  # fejler tydeligt her, hvis ordbogen ikke kan indlæses
    former, afvist = {}, []
    with Pool(PROCESSER, start_stavning) as pool:
        for ord_, form in pool.imap(tjek, kandidater, chunksize=500):
            form = cor.get(ord_, form)
            if form is None:
                afvist.append(ord_)
            elif len(former) < a.max_ord:
                former[ord_] = form
    (HER / "afviste_ord.txt").write_text(
        "".join(f"{o} {film.get(o, 0)} {wiki.get(o, 0)}\n" for o in afvist), "utf-8")

    ordnumre = {o: i for i, o in enumerate(former)}
    filer = sorted((KILDER / "wiki").glob("*.txt.gz"))
    if not filer:
        raise SystemExit("Kør udtraek_wikipedia.py først")
    par, skrivemaader = Counter(), Counter()
    with get_context("fork").Pool(PROCESSER) as pool:  # fork, så processerne arver ordnumre
        for del_, skrevet in pool.imap_unordered(tael_par, [filer[i::PROCESSER] for i in range(PROCESSER)]):
            par.update(del_)
            skrivemaader.update(skrevet)
    if not par:
        raise SystemExit("Fandt ingen ordpar")
    varianter = defaultdict(dict)
    for form, n in skrivemaader.items():
        varianter[form.lower()][form] = n
    for o, v in varianter.items():
        form = max(v, key=lambda x: (v[x], x))
        # Paris, Frank og Island er også almindelige ord i COR, så dér kræves en meget klar overvægt
        kendt_lille = a.ingen_cor or cor.get(o) == o
        mindst, gange = (3 if a.ingen_cor else 30, a.stort_forhold) if kendt_lille else (3, 2)
        if (kendt_lille or o not in cor) and form != o and v[form] >= mindst and v[form] > gange * v.get(o, 0):
            former[o] = o if o in smaa else form
    navne, naeste, forrige_total = list(former), defaultdict(list), Counter()
    for k, n in par.items():
        x, y = divmod(k, len(navne))
        forrige_total[x] += n
        if n >= a.min_par and navne[x] not in spaerret and navne[y] not in spaerret:
            naeste[x].append((n, y))

    hoejest, lavest = math.log(andel[navne[0]]), math.log(andel[navne[-1]])
    antal_par = 0
    aaben = gzip.open if a.ud.suffix == ".gz" else open
    with aaben(a.ud, "wt", encoding="utf-8", newline="\n") as ud:
        ud.write(f"dictionary=main:da,locale=da,description={a.navn},date={int(time.time())},version=3\n")
        for i, o in enumerate(navne):
            f = round(15 + 225 * (math.log(andel[o]) - lavest) / (hoejest - lavest))
            ud.write(f" word={former[o]},f={f}" + (",possibly_offensive=true" if o in spaerret else "") + "\n")
            for n, y in sorted(naeste[i], key=lambda x: (-x[0], x[1]))[:a.par_pr_ord]:
                # 255 = følger altid, 1 = følger sjældnere end hver tusinde gang
                pf = max(1, round(255 + 254 * math.log(n / forrige_total[i]) / math.log(1000)))
                ud.write(f"  bigram={former[navne[y]]},f={pf}\n")
                antal_par += 1
    print(f"{len(navne)} ord og {antal_par} ordpar skrevet til {a.ud}, {len(afvist)} afvist af stavekontrollen")


if __name__ == "__main__":
    main()
