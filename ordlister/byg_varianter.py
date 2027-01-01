#!/usr/bin/env python3
"""Landevarianter, hvor stavningen er forskellig: en_US, en_GB, pt_BR, pt_PT og de_CH.   python3 byg_varianter.py en_US

Bruger de gamle kilder og byg_ordliste.py med kun landets egen stavekontrol. de_CH er de_v1 med ss for ß.
"""
import re, shutil, sys, tempfile
from pathlib import Path

import byg_ordliste as gl

V = {"en_US": ("en", ["en_US"], "English (US)", None), "en_GB": ("en", ["en_GB"], "English (UK)", None),
     "pt_BR": ("pt", ["pt_BR"], "Português (Brasil)", "film_br.txt"),
     "pt_PT": ("pt", ["pt_PT"], "Português (Portugal)", "film_pt.txt")}


def schweizisk():
    ord_, nu = {}, None
    linjer = (gl.HER / "de_v1.combined").read_text("utf-8").replace("ß", "ss").split("\n")
    hoved = linjer[0].replace("main:de", "main:de_CH").replace("locale=de", "locale=de_CH").replace("Deutsch", "Deutsch (Schweiz)")
    for l in linjer[1:]:
        if l.startswith(" word="):
            o, rest = l[6:].split(",", 1)
            nu = ord_.setdefault(o, [rest, {}])  # listen er sorteret, så den hyppigste form kommer først
        elif l.startswith("  bigram="):
            o, f = l[9:].split(",f=")
            nu[1][o] = max(int(f), nu[1].get(o, 0))
    with open(gl.HER / "de_CH_v1.combined", "w", encoding="utf-8", newline="\n") as ud:
        ud.write(hoved + "\n")
        for o, (rest, par) in ord_.items():
            ud.write(f" word={o},{rest}\n")
            for b, f in sorted(par.items(), key=lambda x: -x[1])[:15]:
                ud.write(f"  bigram={b},f={f}\n")
    print(f"de_CH: {len(ord_)} ord")


def main(v):
    if v == "de_CH":
        return schweizisk()
    sprog, boeger, navn, film = V[v]
    gl.PROCESSER = 2
    gl.SPROG[sprog] = gl.SPROG[sprog] | dict(ordboeger=boeger, navn=navn, locale=v)
    if film:
        gammel = gl.laes_antal
        gl.laes_antal = lambda sti, *a: gammel(sti.with_name(film) if sti.name == "film.txt" else sti, *a)
    afvist = gl.HER / f"afviste_{sprog}.txt"  # byg_ordliste overskriver den; bevar den gamle
    with tempfile.TemporaryDirectory() as t:
        kopi = Path(t) / "afviste"
        shutil.copy2(afvist, kopi)
        sys.argv = ["byg_ordliste.py", sprog, "--ud", str(gl.HER / f"{v}_v1.combined")]
        try:
            gl.main()
        finally:
            shutil.copy2(afvist, gl.HER / f"afviste_{v}.txt")
            shutil.copy2(kopi, afvist)


if __name__ == "__main__":
    main(sys.argv[1])
