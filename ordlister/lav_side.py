#!/usr/bin/env python3
"""Laver downloadsiden for ordlisterne lokalt, i mappen side/.

    python3 lav_side.py                          # listerne her i mappen -> side/
    python3 lav_side.py /anden/mappe --ud /tmp/side
    python3 lav_side.py --udelad da,sv           # tager ikke disse sprog med

Læser <mappe>/*_v*.combined (eller .combined.gz) og skriver side/index.html og
side/ordlister/<sprog>.combined.gz og kopierer privacy.html (privatlivspolitikken). Er der flere lister for et sprog, bruges den nyeste.
Listerne ændres ikke. Indholdet af side/ kan lægges på en hvilken som helst webserver.
"""
import argparse
import gzip
import multiprocessing
import os
import re
import shutil
import sys
import time
from concurrent.futures import ProcessPoolExecutor
from html import escape
from pathlib import Path

# Appen gemmer højst så mange ord fra en liste.
HOEJST_ORD = 300000
HER = Path(__file__).resolve().parent


def aabn(sti):
    with open(sti, 'rb') as f:
        gzippet = f.read(2) == b'\x1f\x8b'
    return gzip.open(sti, 'rb') if gzippet else open(sti, 'rb')


def laes(sti):
    """Returnerer oplysninger om en liste, eller None, hvis appen ikke ville kunne læse den."""
    with aabn(sti) as f:
        hoved = f.readline().decode('utf-8', 'replace').strip()
        felter = dict(d.split('=', 1) for d in hoved.split(',') if '=' in d)
        sprog = felter.get('locale', '').replace('-', '_')
        if 'dictionary' not in felter or not re.fullmatch(r'[A-Za-z]{2,3}(_[A-Za-z0-9#_]+)?', sprog):
            return None
        ord_ = sum(1 for linje in f if linje.lstrip().startswith(b'word='))
    if not ord_:
        return None
    dato = felter.get('date', '')
    region = sprog.partition('_')[2]
    # Beskrivelsen er sprogets eget navn og en version, f.eks. "Dansk v1".
    navn = re.sub(r' v[\d.]+$', '', felter.get('description', '')) or sprog
    return {'sti': sti, 'sprog': sprog, 'ord': min(ord_, HOEJST_ORD),
            'navn': f'{navn} ({region})' if region and '(' not in navn else navn,
            'dato': int(dato) if dato.isdigit() else 0}


def skriv(sti, indhold):
    """Skriver ved siden af og omdøber, så besøgende aldrig ser en halv fil."""
    ny = sti.with_name(sti.name + '.ny')
    ny.write_text(indhold, encoding='utf-8')
    os.chmod(ny, 0o644)
    os.replace(ny, sti)


def pak(liste, ud):
    ny = ud.with_name(ud.name + '.ny')
    with aabn(liste['sti']) as ind, open(ny, 'wb') as raa, \
            gzip.GzipFile(filename='', mode='wb', fileobj=raa, compresslevel=9, mtime=0) as g:
        shutil.copyfileobj(ind, g, 1 << 20)
    os.chmod(ny, 0o644)
    os.replace(ny, ud)


def t(dansk, engelsk):
    return f'<span lang="da">{dansk}</span><span lang="en">{engelsk}</span>'


def raekke(liste, ud):
    mb = f'{max(ud.stat().st_size / 1e6, 0.1):.1f}'
    antal = f'{liste["ord"]:,}'
    return f'''<li><a href="ordlister/{escape(ud.name)}" download>
<strong lang="{escape(liste['sprog'].replace('_', '-'))}" dir="auto">{escape(liste['navn'])}</strong>
<span class="info">{t(antal.replace(',', '.') + ' ord, ' + mb.replace('.', ',') + ' MB',
                      antal + ' words, ' + mb + ' MB')}</span>
<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 4v11m-5-5 5 5 5-5M5 20h14"/></svg>
</a></li>'''


def side(raekker):
    return SIDE.replace('@@LISTER@@', '\n'.join(raekker))


SIDE = '''<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Rpix Keyboard</title>
<script>
(function () {
  var l = null;
  try { l = localStorage.getItem('sprog'); } catch (e) {}
  document.documentElement.lang = l || (/^da/i.test(navigator.language) ? 'da' : 'en');
})();
</script>
<style>
:root { color-scheme: light dark; --bg: #f6f5fc; --card: #fff; --text: #1b1f3b; --soft: #5b5e7c;
  --line: #dfdcf2; --accent: #4b34c9; }
@media (prefers-color-scheme: dark) {
  :root { --bg: #12143a; --card: #1e2150; --text: #eceaff; --soft: #aeacd2; --line: #34386f;
    --accent: #b9aeff; }
}
* { box-sizing: border-box; }
body { margin: 0; background: var(--bg); color: var(--text); font: 1rem/1.55 system-ui, sans-serif; }
html[lang=da] span[lang=en], html[lang=en] span[lang=da] { display: none; }
main { max-width: 42rem; margin: 0 auto; padding: 1.25rem 1.25rem 4rem; }
.valg { display: flex; justify-content: flex-end; gap: .25rem; }
.valg button { min-height: 2.75rem; padding: 0 .75rem; border: 0; background: none; color: var(--soft);
  font: inherit; cursor: pointer; }
html[lang=da] [data-l=da], html[lang=en] [data-l=en] { color: var(--accent); font-weight: 600; }
header { display: flex; align-items: center; gap: 1rem; margin: 1rem 0 1.25rem; }
header svg { width: 4rem; height: 4rem; flex: none; }
h1 { margin: 0; font-size: 1.9rem; line-height: 1.15; }
h2 { margin: 2.5rem 0 .75rem; font-size: 1.2rem; }
ul { list-style: none; margin: 0; padding: 0; border: 1px solid var(--line); border-radius: 1rem;
  background: var(--card); overflow: hidden; }
ul li + li { border-top: 1px solid var(--line); }
li a { display: flex; align-items: center; flex-wrap: wrap; gap: 0 1rem; position: relative;
  min-height: 3.5rem; padding: .6rem 3.5rem .6rem 1.1rem; color: inherit; text-decoration: none; }
li a:hover { background: var(--bg); }
li strong { flex: 1 1 9rem; font-weight: 600; }
.info { color: var(--soft); font-size: .9rem; font-variant-numeric: tabular-nums; }
li svg { position: absolute; right: 1.1rem; width: 1.4rem; fill: none; stroke: var(--accent);
  stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; }
ol { margin: 0; padding-left: 1.3rem; }
ol li + li { margin-top: .4rem; }
.kilder { color: var(--soft); font-size: .9rem; }
.kilder a { color: var(--accent); }
a:focus-visible, button:focus-visible { outline: 3px solid #ff8a3d; outline-offset: -3px; }
</style>
</head>
<body>
<main>
<div class="valg"><button type="button" data-l="da">Dansk</button><button type="button" data-l="en">English</button></div>
<header>
<svg viewBox="0 0 64 64" aria-hidden="true"><defs><linearGradient id="g" x2="1" y2="1"><stop stop-color="#1b1f3b"/><stop offset="1" stop-color="#4b34c9"/></linearGradient></defs><rect width="64" height="64" rx="15" fill="url(#g)"/><rect x="9" y="17" width="46" height="31" rx="6" fill="#12143a" stroke="#b9aeff" stroke-width="2.5"/><g fill="#8e7bff"><rect x="14" y="22" width="6" height="5.5" rx="1.5"/><rect x="21.5" y="22" width="6" height="5.5" rx="1.5"/><rect x="29" y="22" width="6" height="5.5" rx="1.5"/><rect x="36.5" y="22" width="6" height="5.5" rx="1.5"/><rect x="44" y="22" width="6" height="5.5" rx="1.5"/><rect x="14" y="29.7" width="6" height="5.5" rx="1.5"/><rect x="21.5" y="29.7" width="6" height="5.5" rx="1.5"/><rect x="29" y="29.7" width="6" height="5.5" rx="1.5"/><rect x="36.5" y="29.7" width="6" height="5.5" rx="1.5"/><rect x="44" y="29.7" width="6" height="5.5" rx="1.5"/><rect x="14" y="37.5" width="6" height="5.5" rx="1.5"/><rect x="21.5" y="37.5" width="21" height="5.5" rx="1.5"/></g><rect x="44" y="37.5" width="6" height="5.5" rx="1.5" fill="#ff8a3d"/></svg>
<h1>Rpix Keyboard</h1>
</header>
<p>''' + t('Hent en ordliste til dit sprog, så tastaturet kan foreslå ord, mens du skriver.',
           'Download a word list for your language, so that the keyboard can suggest words as you type.') + '''</p>
<h2>''' + t('Ordlister', 'Word lists') + '''</h2>
<ul>
@@LISTER@@
</ul>
<h2>''' + t('Sådan gør du', 'How to use them') + '''</h2>
<ol>
<li>''' + t('Tryk på dit sprog ovenfor for at hente filen. Den skal ikke pakkes ud.',
            'Tap your language above to download the file. It does not have to be unpacked.') + '''</li>
<li>''' + t('Åbn indstillingerne for Rpix Keyboard, og tryk på <b>Ordlister</b>. Punktet vises kun, når <b>Vis forslag</b> er slået til.',
            'Open the settings of Rpix Keyboard and tap <b>Word lists</b>. It is only there when suggestions are turned on.') + '''</li>
<li>''' + t('Vælg <b>Indlæs ordliste</b>, og find filen blandt dine downloads.',
            'Choose <b>Load word list</b> and find the file in your downloads.') + '''</li>
</ol>
<h2>''' + t('Kilder og licens', 'Sources and license') + '''</h2>
<div class="kilder">
<p>''' + t('Ordlisterne er bearbejdet ud fra kilderne nedenfor og deles under',
           'The word lists are adapted from the sources below and shared under') + ''' <a href="https://creativecommons.org/licenses/by-sa/4.0/">CC BY-SA 4.0</a>.</p>
<p>''' + t('Hyppigheder, ordpar og navne:', 'Frequencies, word pairs and names:') + ''' <a href="https://www.wikipedia.org/">Wikipedia</a>, ''' + t('forfatterne', 'the authors') + ''', CC BY-SA 4.0;
<a href="https://github.com/hermitdave/FrequencyWords">FrequencyWords</a>, CC BY-SA 4.0;
<a href="https://opus.nlpl.eu/">OPUS OpenSubtitles v2024</a>, ''' + t('fra', 'from') + ''' <a href="https://www.opensubtitles.org/">OpenSubtitles</a>;
<a href="https://tatoeba.org/">Tatoeba</a>, <a href="https://creativecommons.org/licenses/by/2.0/fr/">CC BY 2.0 FR</a>.</p>
<p>''' + t('Stavekontrol, hver med sin egen licens:', 'Spell checking, each with its own license:') + ''' <a href="https://github.com/LibreOffice/dictionaries">LibreOffice</a>,
''' + t('ordbøger fra Debian og Ubuntu', 'dictionaries from Debian and Ubuntu') + ''', <a href="https://github.com/ismatsamadov/hunspell-az">hunspell-az</a>,
<a href="https://github.com/gamag/ka_GE.spell">ka_GE.spell</a>, <a href="https://github.com/syafiqhadzir/hunspell-ms">hunspell-ms</a>,
<a href="https://github.com/wooorm/dictionaries">wooorm/dictionaries</a>.</p>
<p><a href="privacy.html">''' + t('Privatlivspolitik', 'Privacy policy') + '''</a></p>
</div>
</main>
<script>
document.querySelectorAll('[data-l]').forEach(function (b) {
  b.addEventListener('click', function () {
    document.documentElement.lang = b.dataset.l;
    try { localStorage.setItem('sprog', b.dataset.l); } catch (e) {}
  });
});
</script>
</body>
</html>
'''


def main():
    p = argparse.ArgumentParser(description='Laver downloadsiden ud fra ordlisterne.')
    p.add_argument('mappe', nargs='?', default=HER, type=Path, help='mappen med ordlisterne')
    p.add_argument('--ud', default=HER / 'side', type=Path, help='hvor siden skrives')
    p.add_argument('--udelad', default='', help='sprogkoder adskilt af komma, f.eks. da,sv')
    a = p.parse_args()
    udelad = {s.strip().replace('-', '_') for s in a.udelad.split(',') if s.strip()}
    nyeste = {}
    # Kun selve mappen: kilder/ indeholder andres lister.
    stier = []
    for sti in sorted(a.mappe.iterdir()):
        if not sti.is_file() or not re.search(r'_v[\d.]+\.combined(\.gz)?$', sti.name):
            continue
        if time.time() - sti.stat().st_mtime < 120:
            print(f'Springer over, måske ved at blive skrevet: {sti.name}. Kør igen om lidt.')
            continue
        stier.append(sti)
    pulje = ProcessPoolExecutor(min(3, os.cpu_count() or 1),
                                mp_context=multiprocessing.get_context('fork'))
    for sti, liste in zip(stier, pulje.map(laes, stier)):
        if liste is None:
            print(f'Springer over, ikke en gyldig liste: {sti}')
        elif liste['sprog'] in udelad:
            print(f'Udeladt: {sti.name}')
        else:
            gammel = nyeste.get(liste['sprog'])
            if gammel:
                print(f'Flere lister for {liste["sprog"]}, bruger den nyeste: '
                      f'{gammel["sti"].name}, {sti.name}')
            if not gammel or liste['dato'] >= gammel['dato']:
                nyeste[liste['sprog']] = liste
    if not nyeste:
        sys.exit(f'Ingen ordlister i {a.mappe}')
    ud = a.ud / 'ordlister'
    ud.mkdir(parents=True, exist_ok=True)
    raekker = []
    filer = set()
    lister = sorted(nyeste.values(), key=lambda l: l['navn'].casefold())
    stier = [ud / (re.sub(r'[^A-Za-z0-9_]', '_', l['sprog']) + '.combined.gz') for l in lister]
    list(pulje.map(pak, lister, stier))
    for liste, fil in zip(lister, stier):
        filer.add(fil.name)
        raekker.append(raekke(liste, fil))
        print(f'{liste["navn"]}: {liste["sti"].name} -> {fil.name}')
    skriv(a.ud / 'index.html', side(raekker))
    skriv(a.ud / 'privacy.html', (HER / 'privacy.html').read_text(encoding='utf-8'))
    for fil in sorted(ud.iterdir()):
        if fil.name not in filer:
            print(f'Ligger der stadig, men er ikke på siden: {fil}')
    print(f'Færdig: {len(filer)} sprog i {a.ud}')


if __name__ == '__main__':
    main()
