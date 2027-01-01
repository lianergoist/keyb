#!/usr/bin/env python3
"""Bygger en dansk ordliste i .combined-formatet (AOSP/HeliBoard/Fossify-prototypen).

Ordhyppigheder kommer fra FrequencyWords, og kun ord, som Stavekontrolden
godkender, kommer med. Kræver libhunspell (på Ubuntu: libhunspell-1.7-0).

    python3 byg_ordliste.py [--min-antal 3] [--ud da_proeve.combined]
"""
import argparse, ctypes, ctypes.util, gzip, math, os, re, time
from multiprocessing import Pool
from pathlib import Path

HER = Path(__file__).resolve().parent
ORD = re.compile(r"[a-zæøåéèêëáàâäöüóôíñç]+(?:[-'][a-zæøåéèêëáàâäöüóôíñç]+)*")
ENKELTBOGSTAVER = {"i", "å", "ø"}
MAX_LAENGDE = 32
F_MIN, F_MAX = 15, 240


class Stavekontrol:
    def __init__(self, aff, dic):
        navn = ctypes.util.find_library("hunspell-1.7") or "libhunspell-1.7.so.0"
        self.lib = ctypes.CDLL(navn)
        self.lib.Hunspell_create.restype = ctypes.c_void_p
        self.lib.Hunspell_create.argtypes = [ctypes.c_char_p, ctypes.c_char_p]
        self.lib.Hunspell_spell.argtypes = [ctypes.c_void_p, ctypes.c_char_p]
        for f in (aff, dic):
            if not f.is_file():
                raise SystemExit(f"Mangler {f}")
        self.h = self.lib.Hunspell_create(str(aff).encode(), str(dic).encode())
        if not self.ok("ikke") or self.ok("xqzjk"):
            raise SystemExit("Stavekontrolden blev ikke indlæst korrekt")

    def ok(self, ord_):
        return self.lib.Hunspell_spell(self.h, ord_.encode()) != 0

    def skrivemaade(self, ord_):
        """Kilden har kun små bogstaver; find den form, ordbogen kender."""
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


def start_proces():
    global stave
    stave = Stavekontrol(HER / "kilder/da_DK.aff", HER / "kilder/da_DK.dic")


def tjek(par):
    return par[0], stave.skrivemaade(par[0]), par[1]


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--hyppighed", type=Path, default=HER / "kilder/da_full.txt", help="linjer med: ord antal")
    p.add_argument("--min-antal", type=int, default=3)
    p.add_argument("--ud", type=Path, default=HER / "da_proeve.combined")
    a = p.parse_args()

    spaerret = {l.strip().lower() for l in (HER / "spaerrede_ord.txt").read_text("utf-8").splitlines()
                if l.strip() and not l.startswith("#")}
    antal, afvist, kandidater, laest = {}, [], [], 0
    with a.hyppighed.open(encoding="utf-8") as f:
        for linje in f:
            ord_, _, n = linje.rstrip("\n").rpartition(" ")
            laest += 1
            if not n.isdigit() or int(n) < a.min_antal or len(ord_) > MAX_LAENGDE:
                continue
            if not ORD.fullmatch(ord_) or (len(ord_) == 1 and ord_ not in ENKELTBOGSTAVER):
                continue
            kandidater.append((ord_, int(n)))

    start_proces()  # fejler tydeligt her, hvis ordbogen ikke kan indlæses
    with Pool(min(6, os.cpu_count() or 1), start_proces) as pool:
        for ord_, form, n in pool.imap(tjek, kandidater, chunksize=500):
            if form is None:
                afvist.append((ord_, n))
            else:
                antal[form] = antal.get(form, 0) + n

    lo, hi = math.log(a.min_antal), math.log(max(antal.values()))
    raekker = sorted(antal.items(), key=lambda x: (-x[1], x[0]))
    aaben = gzip.open if a.ud.suffix == ".gz" else open
    with aaben(a.ud, "wt", encoding="utf-8", newline="\n") as ud:
        ud.write(f"dictionary=main:da,locale=da,description=Dansk prøveliste,date={int(time.time())},version=1\n")
        for ord_, n in raekker:
            f = round(F_MIN + (F_MAX - F_MIN) * (math.log(n) - lo) / (hi - lo))
            # spærrede ord er kendte, men foreslås ikke
            ud.write(f" word={ord_},f={f}" + (",possibly_offensive=true" if ord_.lower() in spaerret else "") + "\n")
    (HER / "afviste_ord.txt").write_text("".join(f"{o} {n}\n" for o, n in afvist), "utf-8")
    print(f"{laest} linjer læst, {len(raekker)} ord skrevet til {a.ud}, {len(afvist)} afvist af stavekontrollen")


if __name__ == "__main__":
    main()
