#!/usr/bin/env python3
"""Trækker ren tekst ud af Wikipedia-filen og tæller ord. Skal kun køres én gang pr. dump.

Skriver kilder/wiki/*.txt.gz (én sætning pr. linje, tom linje mellem artikler)
og kilder/wiki_ord.txt (ord antal).
"""
import bz2, gzip, html, os, re, shutil
from collections import Counter
from multiprocessing import Pool
from pathlib import Path

HER = Path(__file__).resolve().parent
DUMP, INDEKS = HER / "kilder/dawiki.xml.bz2", HER / "kilder/dawiki-index.txt.bz2"
UD = HER / "kilder/wiki"
SIDE = re.compile(r"<page>(.*?)</page>", re.S)
TEKST = re.compile(r"<text[^>]*>(.*?)</text>", re.S)
ORD = re.compile(r"[a-zæøåéèêëáàâäöüóôíñç]+(?:[-'][a-zæøåéèêëáàâäöüóôíñç]+)*")
SAETNING = re.compile(r"(?<=[.!?:])\s+(?=[A-ZÆØÅ\"»])")
SLUT = re.compile(r"\n=+\s*(?:se også|referencer|noter|kilder|eksterne henvisninger|eksterne links|litteratur|"
                  r"henvisninger|fodnoter|diskografi|filmografi|bibliografi)[^\n]*=+", re.I)


def gentag(moenster, ny, t):
    for _ in range(12):
        t, n = moenster.subn(ny, t)
        if not n:
            break
    return t


KOMMENTAR = re.compile(r"<!--.*?-->", re.S)
REF = re.compile(r"<ref[^>]*/>|<(ref|math|gallery|nowiki|timeline|code|pre|syntaxhighlight|score)\b[^>]*>.*?</\1>", re.S | re.I)
SKABELON = re.compile(r"\{\{[^{}]*\}\}")
TABEL = re.compile(r"\{\|(?:(?!\{\||\|\}).)*\|\}", re.S)
FIL = re.compile(r"\[\[(?:fil|file|billede|image|kategori|category)\s*:(?:[^\[\]]|\[\[[^\[\]]*\]\])*\]\]", re.I)
LINK = re.compile(r"\[\[(?:[^\[\]|]*\|)?([^\[\]|]*)\]\]")
EKSTERN = re.compile(r"\[https?://\S*\s*([^\]]*)\]")


def rens(t):
    t = html.unescape(t)
    t = REF.sub(" ", KOMMENTAR.sub(" ", t))
    m = SLUT.search(t)
    if m:
        t = t[:m.start()]
    t = gentag(SKABELON, "", t)
    t = gentag(TABEL, "", t)
    t = LINK.sub(r"\1", FIL.sub("", t))
    t = EKSTERN.sub(r"\1", t)
    t = re.sub(r"<[^>]+>", " ", t).replace("'''", "").replace("''", "")
    for linje in t.split("\n"):
        linje = html.unescape(linje).strip()
        # kun løbende tekst, ikke overskrifter, lister og tabelrester
        if len(linje) < 40 or linje[0] in "=*#|!:;{}[" or "{{" in linje or "||" in linje:
            continue
        yield from SAETNING.split(re.sub(r"\s+", " ", linje))


def behandl(opgave):
    nr, blokke = opgave
    antal, artikler = Counter(), 0
    with DUMP.open("rb") as f, gzip.open(UD / f"{nr:03}.txt.gz", "wt", encoding="utf-8", compresslevel=3) as ud:
        for start, slut in blokke:
            f.seek(start)
            xml = bz2.decompress(f.read(slut - start)).decode("utf-8")
            for side in SIDE.findall(xml):
                m = TEKST.search(side)
                if "<ns>0</ns>" not in side or "<redirect" in side or not m:
                    continue
                saetninger = list(rens(m.group(1)))
                if saetninger:
                    artikler += 1
                    ud.write("\n".join(saetninger) + "\n\n")
                    antal.update(ORD.findall("\n".join(saetninger).lower()))
    return antal, artikler


def main():
    with bz2.open(INDEKS, "rt", encoding="utf-8") as f:
        starter = sorted({int(l.split(":", 1)[0]) for l in f})
    # sidste blok slutter ved filens slutning; den indeholder også den afsluttende XML
    blokke = list(zip(starter, starter[1:] + [DUMP.stat().st_size]))
    dele = 120
    opgaver = [(i, blokke[i::dele]) for i in range(dele)]
    shutil.rmtree(UD, ignore_errors=True)
    UD.mkdir()
    antal, artikler = Counter(), 0
    with Pool(min(8, os.cpu_count() or 1)) as pool:
        for a, n in pool.imap_unordered(behandl, opgaver):
            antal.update(a)
            artikler += n
    with (HER / "kilder/wiki_ord.txt").open("w", encoding="utf-8") as f:
        for o, n in antal.most_common():
            if n >= 2:
                f.write(f"{o} {n}\n")
    print(f"{artikler} artikler, {sum(antal.values())} ord, {len(antal)} forskellige")


if __name__ == "__main__":
    main()
