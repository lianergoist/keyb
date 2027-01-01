# Dansk ordliste

`da_v3.combined` (206.000 ord, 189.000 ordpar) kan indlæses i tastaturets indstillinger for ord-forslag.
`da_v2.1.combined` (250.000 ord) er bygget uden COR:
`python3 byg_ordliste.py --ingen-cor --navn "Dansk v2.1" --ud da_v2.1.combined`

    python3 udtraek_wikipedia.py                 # kun når Wikipedia-filen er ny
    python3 byg_ordliste.py                      # bygger da_v3.combined
    python3 sammenlign.py da_v3.combined         # måler den på testtekst/

- `spaerrede_ord.txt`: ord, der ikke må foreslås. Ret frit, og byg igen.
- `smaa_ord.txt`: ord, der altid skrives med lille. Ret frit, og byg igen (v3 er bygget før denne fil).
- `engelske_ord.txt`: engelske ord, der holdes helt ude. Ret frit, og byg igen.
- `afviste_ord.txt`: ord, som stavekontrollen afviste (antal i undertekster og på Wikipedia).
- `sammenligning/`: HeliBoards lister, bruges kun til måling og indgår ikke i listen.

`kilder/dawiki.xml.bz2` og `kilder/dawiki-index.txt.bz2` er
`dawiki-latest-pages-articles-multistream.xml.bz2` og `...-multistream-index.txt.bz2` fra
https://dumps.wikimedia.org/dawiki/latest/ (udgaven fra 2026-12-01).

## Kilder

- Hyppigheder: [FrequencyWords](https://github.com/hermitdave/FrequencyWords) (2018, OpenSubtitles), CC BY-SA 4.0.
- Hyppigheder og ordpar: [dansk Wikipedia](https://da.wikipedia.org), forfatterne, CC BY-SA 4.0.
- Godkendte ord og store bogstaver: [Det Centrale Ordregister](https://ordregister.dk), COR₁ 1.5.1.0
  (licens ikke fundet på siden; spørg cor.adm@dsn.dk før deling) og COR.EXT 1.0 (CC0).
- Stavekontrol: [Stavekontrolden](https://www.stavekontrolden.dk), © Foreningen for frit tilgængelige
  sprogværktøjer, GPL 2.0 / LGPL 2.1 / MPL 1.1. Bruges til at godkende ord og vælge store bogstaver.
- Testtekst: Tatoeba og UD Danish DDT. Indgår ikke i listen.

Ordlisten er afledt af FrequencyWords og Wikipedia og skal deles under CC BY-SA 4.0 med kreditering.
