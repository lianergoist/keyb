#!/usr/bin/env python3
"""Sammenligner ordlister på tekst, de ikke er bygget af.

Regner forslag ud som SuggestionFinder i tastaturet (uden lærte ord) og viser, hvor
ofte det rigtige ord er blandt de tre første forslag efter 0-3 bogstaver.

    python3 sammenlign.py en [--del lige|ulige] liste.combined ...
"""
import argparse, heapq, re
from collections import Counter, defaultdict
from functools import lru_cache
from multiprocessing import Pool
from pathlib import Path

from sprog import ORD

HER = Path(__file__).resolve().parent
LOFT, PAR_BONUS = 300_000, 80


def laes(sti):
    ord_, par, nu = {}, defaultdict(dict), None
    with open(sti, encoding="utf-8") as f:
        for l in f:
            d = dict(x.split("=", 1) for x in l.strip().split(",") if "=" in x)
            v = int(d["f"]) if d.get("f", "").isdigit() else 0
            if "word" in d:
                nu = d["word"]
                if not v or d.get("not_a_word") == "true" or d.get("possibly_offensive") == "true":
                    nu = None
                else:
                    ord_[nu] = v
            elif "bigram" in d and nu:
                par[nu][d["bigram"]] = v
    c, sum_, graense = Counter(ord_.values()), 0, 1
    for f in range(255, 0, -1):
        sum_ += c[f]
        if sum_ > LOFT:
            graense = f + 1
            break
    ord_ = {o: f for o, f in ord_.items() if f >= graense}
    samlet = defaultdict(dict)
    for p, n in par.items():
        if p in ord_:
            for o, f in n.items():
                samlet[p.lower()][o] = max(f, samlet[p.lower()].get(o, 0))
    return ord_, samlet


def bedste(score):
    ud = []
    for o in heapq.nsmallest(12, score, key=lambda o: (-score[o], o)):
        if o.lower() not in ud:
            ud.append(o.lower())
    return ud[:3]


def maal(arg):
    sprog, sti, valg = arg
    ordliste, par = laes(sti)
    top = defaultdict(list)
    for o in sorted(ordliste, key=lambda o: (-ordliste[o], o)):
        for n in range(1, 4):
            if len(o) >= n and len(top[o[:n].lower()]) < 30:
                top[o[:n].lower()].append(o)
    kendte = {o.lower() for o in ordliste}

    @lru_cache(None)
    def forslag(prev, start):
        n = par.get(prev, {})
        if not start:
            return bedste({o: PAR_BONUS + f + ordliste.get(o, 0) // 2 for o, f in n.items()})
        s = {o: ordliste[o] for o in top[start]}
        for o in n:
            if o.lower().startswith(start):
                s[o] = max(s.get(o, 0), ordliste.get(o, 0) + PAR_BONUS)
        return bedste(s)

    ud = [f"\n{Path(sti).name}: {len(ordliste)} ord, {sum(map(len, par.values()))} ordpar efter import"]
    for t in sorted((HER / "testtekst" / sprog).glob("*.txt")):
        linjer = t.read_text("utf-8").replace("’", "'").lower().splitlines()
        if valg:
            linjer = linjer[valg == "ulige"::2]
        ramt, ialt, kendt, alle = [0] * 4, [0] * 4, 0, 0
        for l in linjer:
            prev, slut = None, -9
            for m in ORD.finditer(l):
                o = m.group()
                p = prev if m.start() == slut + 1 and l[slut] == " " else None
                alle += 1
                kendt += o in kendte
                for n in range(4):
                    if len(o) > n and (n or p):
                        ialt[n] += 1
                        ramt[n] += o in forslag(p, o[:n])
                prev, slut = o, m.end()
        ud.append(f"  {t.stem:10} {alle:7} ord | kendt {kendt / alle:6.1%} | top 3 efter 0-3 bogstaver: "
                  + " ".join(f"{r / max(i, 1):5.1%}" for r, i in zip(ramt, ialt)))
    return "\n".join(ud)


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("sprog")
    p.add_argument("--del", dest="valg", choices=["lige", "ulige"])
    p.add_argument("lister", nargs="+")
    a = p.parse_args()
    with Pool(min(5, len(a.lister))) as pool:
        print("\n".join(pool.map(maal, [(a.sprog, s, a.valg) for s in a.lister])))
