"""Indstillinger for de sprog, der bygges med byg_flere.py (de ti første ligger i sprog.py)."""
LO = "https://raw.githubusercontent.com/LibreOffice/dictionaries/master/"
GH = "https://raw.githubusercontent.com/"
APT = "/usr/share/hunspell/"

# navn, skrift, stavekontrol (uden .aff/.dic), ord på ét bogstav, evt. tatoeba/wiki/film-kode
def s(navn, skrift, ordbog, enkelt="", tatoeba=None, **k):
    return dict(navn=navn, skrift=skrift, ordbog=ordbog, enkelt=enkelt, tatoeba=tatoeba, **k)

FLERE = {
    "da": s("Dansk", "latin", LO + "da_DK/da_DK", "iå", "dan"),
    "zu": s("isiZulu", "latin", None, "", "zul", film=None, behold="no we ne na nge yo lo so wo zo be sa".split()),
    "af": s("Afrikaans", "latin", LO + "af_ZA/af_ZA", ["u", "'n"], "afr"),
    "sw": s("Kiswahili", "latin", LO + "sw_TZ/sw_TZ", "", "swh"),
    "lo": s("ລາວ", "lao", LO + "lo_LA/lo_LA", "", "lao", film=None, del_ord="lo"),
    "km": s("ខ្មែរ", "khmer", None, "", "khm", del_ord="km"),
    "ky": s("Кыргызча", "kyril", None, "", "kir", film=None),
    "ne": s("नेपाली", "deva", LO + "ne_NP/ne_NP", "रनम", "npi"),
    "mr": s("मराठी", "deva", LO + "mr_IN/mr_IN", "वन", "mar", film=None),  # undertekstfilen er ødelagt
    "kn": s("ಕನ್ನಡ", "kannada", LO + "kn_IN/kn_IN", "ಈಆ", "kan", film=None),  # som mr
    "mn": s("Монгол", "kyril", LO + "mn_MN/mn_MN", "", "mon"),
    "tl": s("Filipino", "latin", APT + "tl", "o", "tgl", svag=True),
    "is": s("Íslenska", "latin", LO + "is/is", "áíóæ", "isl"),
    "ka": s("ქართული", "georgisk", GH + "gamag/ka_GE.spell/HEAD/dictionaries/ka_GE", "", "kat"),
    "hy": s("Հայերեն", "armensk", APT + "hy_AM", "ևէ", "hye"),
    "kk": s("Қазақша", "kyril", APT + "kk_KZ", "", "kaz"),
    "ml": s("മലയാളം", "malayalam", APT + "ml_IN", "ഈആ", "mal", film_version="v2018"),
    "te": s("తెలుగు", "telugu", LO + "te_IN/te_IN", "ఈఆఏ", "tel", film_version="v2018"),
    "ta": s("தமிழ்", "tamil", LO + "ta_IN/ta_IN", "ஓ", "tam", film_version="v2018"),
    "hi": s("हिन्दी", "deva", LO + "hi_IN/hi_IN", "वन", "hin", film_version="v2018"),
    "bn": s("বাংলা", "bengali", LO + "bn_BD/bn_BD", "ওএ", "ben", film_version="v2018"),
    "uz": s("Oʻzbekcha", "latin", APT + "uz_UZ", "u", "uzb", behold="may ha bank boy van son it men bet tom".split()),
    "az": s("Azərbaycanca", "latin", GH + "ismatsamadov/hunspell-az/HEAD/libreoffice/az_AZ/az_AZ", "o", "aze"),
    "be": s("Беларуская", "kyril", LO + "be_BY/be-official", "іўузаяожб", "bel"),
    "lv": s("Latviešu", "latin", LO + "lv_LV/lv_LV", "", "lvs"),
    "lt": s("Lietuvių", "latin", LO + "lt_LT/lt", "oįų", "lit"),
    "et": s("Eesti", "latin", LO + "et_EE/et_EE", "", "est"),
    "mk": s("Македонски", "kyril", GH + "wooorm/dictionaries/main/dictionaries/mk/index", "иавосеѝ", "mkd"),
    "gl": s("Galego", "latin", LO + "gl/gl_ES", "aeoáéóà", "glg"),
    "eu": s("Euskara", "latin", APT + "eu_ES", "", "eus"),
    "eo": s("Esperanto", "latin", LO + "eo/eo", "", "epo"),
    "hr": s("Hrvatski", "latin", LO + "hr_HR/hr_HR", "aiousk", "hrv"),
    "sl": s("Slovenščina", "latin", LO + "sl_SI/sl_SI", "aiouvszkh", "slv"),
    "sk": s("Slovenčina", "latin", LO + "sk_SK/sk_SK", "aikosuvz", "slk"),
    "ms": s("Bahasa Melayu", "latin", GH + "syafiqhadzir/hunspell-ms/HEAD/ms_MY", "", "zsm", svag=True),
    "bg": s("Български", "kyril", LO + "bg_BG/bg_BG", "ивсаяоуек", "bul"),
    "th": s("ไทย", "thai", LO + "th_TH/th_TH", "ณ", "tha", del_ord="th"),
    "el": s("Ελληνικά", "graesk", LO + "el_GR/el_GR", "οηαωήό", "ell"),
    "ro": s("Română", "latin", LO + "ro/ro_RO", "aoei", "ron"),
    "fi": s("Suomi", "latin", "voikko", "", "fin"),
    "tr": s("Türkçe", "latin", LO + "tr_TR/tr_TR", "o", "tur"),
    "he": s("עברית", "hebraisk", LO + "he_IL/he_IL", "", "heb"),
    "sr": s("Српски", "kyril", LO + "sr/sr", "иуаоск", "srp"),
    "sr_ZZ": s("Srpski (latinica)", "latin", LO + "sr/sr-Latn", "iuaosk", "srp", wiki="sr", film="sr"),
    "hu": s("Magyar", "latin", LO + "hu_HU/hu_HU", "aesőó", "hun"),
    "id": s("Bahasa Indonesia", "latin", LO + "id/id_ID", "", "ind"),
    "cs": s("Čeština", "latin", LO + "cs_CZ/cs_CZ", "aikosuvz", "ces"),
    "ca": s("Català", "latin", LO + "ca/dictionaries/ca", "aeioéó", "cat"),
    "vi": s("Tiếng Việt", "latin", LO + "vi/vi_VN", "aàáảạeèéêôồốổơờởợừýyỷíìịo", "vie"),
    "fa": s("فارسی", "arabisk", LO + "fa_IR/fa-IR", "و", "pes"),
    "ar": s("العربية", "arabisk", LO + "ar/ar", "و", "ara"),
    "uk": s("Українська", "kyril", LO + "uk_UA/uk_UA", "яівузайоєб", "ukr"),
    "ru": s("Русский", "kyril", LO + "ru_RU/ru_RU", "яивскоуаб", "rus"),
}
OMRAADER = {
    "latin": [(0x41, 0x5A), (0x61, 0x7A), (0xC0, 0xD6), (0xD8, 0xF6), (0xF8, 0x24F), (0x259, 0x259), (0x1E00, 0x1EFF)],
    "kyril": [(0x400, 0x481), (0x48A, 0x52F)], "graesk": [(0x370, 0x3FF), (0x1F00, 0x1FFF)],
    "armensk": [(0x531, 0x556), (0x561, 0x587)], "georgisk": [(0x10D0, 0x10FF)], "hebraisk": [(0x5D0, 0x5EA)],
    "arabisk": [(0x620, 0x6FF)], "deva": [(0x900, 0x97F)], "bengali": [(0x980, 0x9FF)], "tamil": [(0xB80, 0xBFF)],
    "telugu": [(0xC00, 0xC7F)], "kannada": [(0xC80, 0xCFF)], "malayalam": [(0xD00, 0xD7F)],
    "thai": [(0xE00, 0xE7F)], "lao": [(0xE80, 0xEFF)], "khmer": [(0x1780, 0x17FF)],
}
MED_STORE = {"latin", "kyril", "graesk", "armensk"}
