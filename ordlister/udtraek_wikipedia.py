#!/usr/bin/env python3
"""Trækker ren tekst ud af det hentede Wikipedia-udsnit.   python3 udtraek_wikipedia.py en

Skriver kilder/<sprog>/wiki/*.txt.gz (én sætning pr. linje, tom linje mellem artikler)
og kilder/<sprog>/wiki_ord.txt (ord antal).
"""
import bz2, gzip, html, os, re, shutil, sys
from collections import Counter
from multiprocessing import Pool

from sprog import KILDER, ORD, SPROG

STROEM = b"BZh91AY&SY"  # hver bz2-strøm i en multistream-fil begynder sådan
SIDE = re.compile(r"<page>(.*?)</page>", re.S)
TEKST = re.compile(r"<text[^>]*>(.*?)</text>", re.S)
SAETNING = re.compile(r"(?<=[.!?:])\s+(?=[A-ZÀ-ÖØ-ÞĄĆĘŁŃŚŹŻ\"»«„“¿¡])")
KOMMENTAR = re.compile(r"<!--.*?-->", re.S)
REF = re.compile(r"<ref[^>]*/>|<(ref|math|gallery|nowiki|timeline|code|pre|syntaxhighlight|score)\b[^>]*>.*?</\1>", re.S | re.I)
SKABELON = re.compile(r"\{\{[^{}]*\}\}")
TABEL = re.compile(r"\{\|(?:(?!\{\||\|\}).)*\|\}", re.S)
FIL = re.compile(r"\[\[(?:file|image|category|datei|bild|kategorie|fichier|catégorie|archivo|imagen|categoría|fil|bilde|kategori|bestand|afbeelding|"
                 r"categorie|immagine|categoria|ficheiro|ficheiro|imagem|plik|grafika|kategoria)\s*:"
                 r"(?:[^\[\]]|\[\[[^\[\]]*\]\])*\]\]", re.I)
LINK = re.compile(r"\[\[(?:[^\[\]|]*\|)?([^\[\]|]*)\]\]")
EKSTERN = re.compile(r"\[https?://\S*\s*([^\]]*)\]")


def gentag(moenster, ny, t):
    for _ in range(12):
        t, n = moenster.subn(ny, t)
        if not n:
            break
    return t


def rens(t, slut):
    t = html.unescape(t)
    t = REF.sub("", KOMMENTAR.sub("", t))
    m = slut.search(t)
    if m:
        t = t[:m.start()]
    # ¤ viser, at der manglede noget, så ordene omkring ikke bliver til et falsk ordpar
    t = gentag(SKABELON, "¤", t)
    t = gentag(TABEL, "", t)
    t = LINK.sub(r"\1", FIL.sub("", t))
    t = EKSTERN.sub(r"\1", t)
    t = re.sub(r"<[^>]+>", " ", t).replace("'''", "").replace("''", "").replace("’", "'")
    for linje in t.split("\n"):
        linje = html.unescape(linje).strip("¤ \t")
        if len(linje) < 40 or linje[0] in "=*#|!:;{}[" or "{{" in linje or "||" in linje:
            continue
        yield from SAETNING.split(re.sub(r"\s+", " ", linje))


def behandl(opgave):
    sprog, fil = opgave
    slut = re.compile(rf"\n=+\s*(?:{SPROG[sprog]['slut']})\s*=+", re.I)
    antal, artikler = Counter(), 0
    data = fil.read_bytes()
    starter = [m.start() for m in re.finditer(re.escape(STROEM), data)]
    with gzip.open(KILDER / sprog / "wiki" / f"{fil.stem}.txt.gz", "wt", encoding="utf-8", compresslevel=3) as ud:
        # stykket er klippet midt i en strøm i begge ender; kun de hele strømme bruges
        for start, ende in zip(starter, starter[1:]):
            xml = bz2.decompress(data[start:ende]).decode("utf-8")
            for side in SIDE.findall(xml):
                m = TEKST.search(side)
                if "<ns>0</ns>" not in side or "<redirect" in side or not m:
                    continue
                saetninger = list(rens(m.group(1), slut))
                if saetninger:
                    artikler += 1
                    ud.write("\n".join(saetninger) + "\n\n")
                    antal.update(ORD.findall("\n".join(saetninger).lower()))
    return antal, artikler


def main():
    sprog = sys.argv[1]
    filer = sorted((KILDER / sprog / "dump").glob("*.bz2"))
    shutil.rmtree(KILDER / sprog / "wiki", ignore_errors=True)
    (KILDER / sprog / "wiki").mkdir()
    antal, artikler = Counter(), 0
    with Pool(min(8, os.cpu_count() or 1)) as pool:
        for a, n in pool.imap_unordered(behandl, [(sprog, f) for f in filer]):
            antal.update(a)
            artikler += n
    with (KILDER / sprog / "wiki_ord.txt").open("w", encoding="utf-8") as f:
        f.writelines(f"{o} {n}\n" for o, n in antal.most_common() if n >= 3)
    print(f"{sprog}: {artikler} artikler, {sum(antal.values())} ord, {len(antal)} forskellige")


if __name__ == "__main__":
    main()
