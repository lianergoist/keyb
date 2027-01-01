# Ordlister til ord-forslag på ti sprog

`*_v1.combined` (es er v1.1; en, de, fr, es, no = norsk bokmål, sv, nl, it, pt, pl) indlæses i tastaturets
indstillinger for ord-forslag. Samme opskrift som `dansk/`, version 2.1.

    python3 hent_wikipedia.py en          # 100 stykker à 5 MB, jævnt fordelt over hele Wikipedia-filen
    python3 udtraek_wikipedia.py en
    python3 byg_ordliste.py en            # bygger en_v1.combined
    python3 sammenlign.py en en_v1.combined

Ret frit i `spaerrede/` (foreslås aldrig), `smaa/` (altid lille), `store/` (altid stort) og
`udelad/` (helt ude), og byg igen. `kilder/heliboard/` bruges kun til måling.

## Kilder og licens

Ordlisterne er afledt af disse og skal deles under CC BY-SA 4.0 med kreditering:

- Hyppigheder: [FrequencyWords](https://github.com/hermitdave/FrequencyWords) (2018, OpenSubtitles), CC BY-SA 4.0.
- Hyppigheder, ordpar og navne: Wikipedia på de ti sprog, forfatterne, CC BY-SA 4.0 (hentet 2026-12-25).
- Fordeling af sammentrukne ord (don't, j'ai, c'è) og hyppighed af hollandske ord med apostrof: [Tatoeba](https://tatoeba.org), CC BY 2.0 FR.

Stavekontrol fra [LibreOffice](https://github.com/LibreOffice/dictionaries), bruges til at godkende ord:

- en_US (SCOWL, se `kilder/en/README_en_US.txt`) og en_GB (LGPL)
- de_DE_frami (GPL 2 eller 3)
- fr, Olivier R. (MPL 2.0)
- es_ES (GPL 3, LGPL 3 eller MPL 1.1)
- nb_NO (se `kilder/no/README.txt`), sv_SE (LGPL 3), nl_NL, OpenTaal (BSD eller CC BY 3.0)
- it_IT, pt_PT, pt_BR og pl_PL (se `kilder/<sprog>/README*`)

Testtekst, indgår ikke i listerne: de Tatoeba-sætninger, der ikke bruges ovenfor, og Universal
Dependencies (EWT, GSD, Sequoia, AnCora, Bokmaal, Talbanken, Alpino, ISDT, Bosque, PDB).

## Downloadsiden

    python3 lav_side.py

Scriptet tager `*_v*.combined` her i mappen, ikke i `dansk/`, og laver siden i `side/` med de pakkede
lister i `side/ordlister/`. Læg indholdet af `side/` på webserveren. Åbn `side/index.html` for at se den lokalt.
