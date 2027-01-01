#!/usr/bin/env python3
"""Henter et udsnit af Wikipedia: 100 stykker à 5 MB, jævnt fordelt over hele filen.

    python3 hent_wikipedia.py en de fr es

Artiklerne ligger ca. efter alder, så begyndelsen alene ville give mest gamle artikler.
Henter højst to stykker ad gangen af hensyn til Wikimedias server. Kan genoptages.
"""
import subprocess, sys
from concurrent.futures import ThreadPoolExecutor

from sprog import KILDER

STYKKER, BYTES = 100, 5 * 2**20


def hent(sprog):
    url = f"https://dumps.wikimedia.org/{sprog}wiki/latest/{sprog}wiki-latest-pages-articles-multistream.xml.bz2"
    hoved = subprocess.run(["curl", "-fsSIL", "--retry", "3", url], capture_output=True, text=True, check=True).stdout
    stoerrelse = max(int(l.split(":")[1]) for l in hoved.lower().splitlines() if l.startswith("content-length"))
    stykker = min(STYKKER, stoerrelse // BYTES)  # små udgaver hentes næsten helt, uden overlap
    mappe = KILDER / sprog / "dump"
    mappe.mkdir(exist_ok=True)
    kald = []
    for i in range(stykker):
        fil, start = mappe / f"{i:03}.bz2", i * (stoerrelse - BYTES) // (stykker - 1)
        if not fil.is_file() or fil.stat().st_size != BYTES:
            kald += ["--next"] * bool(kald) + ["-fsSL", "--retry", "3", "-r", f"{start}-{start + BYTES - 1}", "-o", str(fil), url]
    if kald:
        subprocess.run(["curl", *kald], check=True)
    forkerte = [f.name for f in mappe.iterdir() if f.stat().st_size != BYTES]
    if forkerte or len(list(mappe.iterdir())) != stykker:
        raise SystemExit(f"{sprog}: ufuldstændig, kør igen {forkerte[:5]}")
    print(f"{sprog}: {stykker} stykker af {stoerrelse / 1e9:.1f} GB", flush=True)


if __name__ == "__main__":
    with ThreadPoolExecutor(2) as pool:
        list(pool.map(hent, sys.argv[1:]))
