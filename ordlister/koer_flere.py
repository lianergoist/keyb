#!/usr/bin/env python3
"""Bygger alle lister i sprog_flere.py ét ad gangen og skriver en oversigt til sidst.   python3 koer_flere.py

Log og status ligger i log/. Lister, der er færdige ifølge log/, springes over, så den kan startes igen, hvis den bliver afbrudt.
"""
import re, shutil, subprocess, sys, time
from pathlib import Path

from sprog import HER, KILDER
from sprog_flere import FLERE

LOG = HER / "log"
VARIANTER = ["en_US", "en_GB", "pt_BR", "pt_PT", "de_CH"]


def koer(kode, kald, frist):
    for forsoeg in range(2):
        with (LOG / f"{kode}.log").open("a") as f:
            try:
                if subprocess.run([sys.executable, *kald], stdout=f, stderr=f, cwd=HER, timeout=frist).returncode == 0:
                    return True
            except subprocess.TimeoutExpired:
                f.write("afbrudt: tog for lang tid\n")
        time.sleep(60)
    return False


def main():
    LOG.mkdir(exist_ok=True)
    start, fejl = time.time(), []
    opgaver = [(k, ["byg_flere.py", "alt", k]) for k in FLERE] + [(v, ["byg_varianter.py", v]) for v in VARIANTER]
    for kode, kald in opgaver:
        faerdig = LOG / f"{kode}.ok"
        if faerdig.exists() and (HER / f"{kode}_v1.combined").exists():
            continue
        if shutil.disk_usage(HER).free < 8e9:
            fejl.append(f"{kode}: sprunget over, under 8 GB ledig disk")
            continue
        (LOG / f"{kode}.log").unlink(missing_ok=True)
        if koer(kode, kald, 5400):
            faerdig.touch()
        else:
            sidste = ((LOG / f"{kode}.log").read_text(errors="replace").strip().splitlines() or ["?"])[-1]
            fejl.append(f"{kode}: {sidste[:200]}")
            shutil.rmtree(KILDER / kode / "dump", ignore_errors=True)
        print(kode, "fejlede" if fejl and fejl[-1].startswith(kode + ":") else "ok", flush=True)

    linjer, svage = [], []
    for kode, _ in opgaver:
        if not (LOG / f"{kode}.ok").exists():
            continue
        log = (LOG / f"{kode}.log").read_text(errors="replace")
        ord_ = sum(1 for l in (HER / f"{kode}_v1.combined").open(encoding="utf-8") if l.startswith(" word="))
        kendt = re.findall(r"kendt\s+([\d.]+)%.*?:\s+([\d.% ]+)", log)
        linjer.append(f"  {kode:6} {ord_:>7} ord" + (f"   kender {kendt[-1][0]} % af ordene i testteksten" if kendt else ""))
        grunde = [g for g, ja in (("mangelfuld eller ingen stavekontrol", "SVAG" in log), ("under 30.000 ord", ord_ < 30_000),
                                  ("kender under 90 % af testteksten", kendt and float(kendt[-1][0]) < 90)) if ja]
        if grunde:
            svage.append(f"  {kode:6} {', '.join(grunde)}")
    if not fejl:  # ordbøgerne må slettes, når alt er færdigt
        for k in FLERE:
            for e in ("aff", "dic"):
                (KILDER / k / f"ordbog.{e}").unlink(missing_ok=True)
    tekst = f"""Ordlisterne er færdige: {len(linjer)} af {len(opgaver)} lykkedes. Kørslen tog {(time.time() - start) / 3600:.1f} timer.
De ligger i {HER} som <sprog>_v1.combined.

FEJLEDE
{chr(10).join('  ' + f for f in fejl) or '  Ingen'}

SVAGE LISTER (bør ses efter af en, der kan sproget)
{chr(10).join(svage) or '  Ingen'}

ALLE LISTER
{chr(10).join(linjer)}

{'Ordbøgerne er slettet igen. Vil du bygge forfra, så se README_flere.md.' if not fejl else 'Ordbøgerne er ikke slettet, fordi noget fejlede. Kør koer_flere.py igen for at prøve de sidste.'}
"""
    (LOG / "resultat.txt").write_text(tekst, "utf-8")
    print(tekst)


if __name__ == "__main__":
    main()
