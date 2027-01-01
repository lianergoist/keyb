# De øvrige sprog

Bygget med `byg_flere.py` (ét sprog), `byg_varianter.py` (en_US, en_GB, pt_BR, pt_PT, de_CH) og `koer_flere.py` (det hele, med en oversigt til sidst).
Indstillinger pr. sprog står i `sprog_flere.py`. Log og status ligger i `log/`.

    python3 byg_flere.py alt is      # hent, tekst, byg og maal
    python3 byg_flere.py byg is      # kun byg igen, fx efter rettelser i spaerrede/

Opskriften er den samme som i README.md, med disse forskelle:

- Undertekster hentes som hele sætninger fra OPUS OpenSubtitles v2024, højst ca. 300 MB tekst pr. sprog. Linjer i forkert tegnsæt eller på
  et andet sprog sorteres fra.
- Ordpar tælles i både undertekster og Wikipedia.
- Har et sprog få undertekster, vægter Wikipedia mere, og halvdelen af Tatoeba-sætningerne tages med. Den anden halvdel er testtekst.
- Dækker stavekontrollen under 85 % af Wikipedias ord, godkendes ord også på hyppighed.
- Thai, lao og khmer deles i ord med ICU.
- Serbisk omskrives mellem kyrillisk og latinsk, så begge lister bygger på al teksten.

Ordbøgerne (`kilder/<sprog>/ordbog.*`) slettes efter kørslen; trinnet `hent` henter dem igen. Til fi, eu, hy, kk, ml, uz og tl skal disse pakker
først installeres: `python3-libvoikko voikko-fi hunspell-eu hunspell-hy hunspell-kk hunspell-ml hunspell-uz myspell-tl`.

`spaerrede/` for de nye sprog er skrevet af Claude og ikke set efter af modersmålstalende.

## Kilder og licens

- Wikipedia, CC BY-SA 4.0 (hentet januar 2027; de sidste sprog fra udgaven 1. december 2026 via spejlet mirror.accum.se).
- [OPUS OpenSubtitles v2024](https://opus.nlpl.eu/), fra [OpenSubtitles](https://www.opensubtitles.org/).
- [Tatoeba](https://tatoeba.org), CC BY 2.0 FR.
- Stavekontrol: [LibreOffice](https://github.com/LibreOffice/dictionaries), Debian/Ubuntu-pakkerne ovenfor, ismatsamadov/hunspell-az (GPL 2), gamag/ka_GE.spell (GPL 3),
  syafiqhadzir/hunspell-ms (GPL 3) og wooorm/dictionaries (mk). Hver ordbog har sin egen licens; se kilden.
