"""Indstillinger pr. sprog."""
import re
from pathlib import Path

HER = Path(__file__).resolve().parent
KILDER = HER / "kilder"
BOGSTAV = r"[a-zß-öø-ɏ]"
ORD = re.compile(rf"{BOGSTAV}+(?:[-']{BOGSTAV}+)*'?")

SPROG = {
    "en": dict(navn="English", ordboeger=["en_US", "en_GB"], enkelt="ai", stort=20,
               slut="see also|references|notes|external links|further reading|bibliography|sources|footnotes|citations|"
                    "discography|filmography|works cited|explanatory notes|general sources"),
    "de": dict(navn="Deutsch", ordboeger=["de_DE_frami"], enkelt="", stort=2,
               slut="siehe auch|literatur|weblinks|einzelnachweise|quellen|anmerkungen|filmografie|diskografie|"
                    "werke|schriften|belege"),
    "fr": dict(navn="Français", ordboeger=["fr"], enkelt="aàyô", stort=20,
               slut="voir aussi|notes et références|références|notes|bibliographie|liens externes|annexes|"
                    "discographie|filmographie|articles connexes"),
    "es": dict(navn="Español", ordboeger=["es_ES"], enkelt="aeouy", stort=20,
               slut="véase también|referencias|notas|bibliografía|enlaces externos|filmografía|discografía|"
                    "notas y referencias|fuentes"),
    "no": dict(navn="Norsk bokmål", locale="nb", ordboeger=["nb_NO"], enkelt="iå", stort=20,
               slut="se også|referanser|litteratur|eksterne lenker|kilder|noter|fotnoter|diskografi|filmografi|bibliografi"),
    "sv": dict(navn="Svenska", ordboeger=["sv_SE"], enkelt="iåö", stort=20,
               slut="se även|referenser|noter|källor|externa länkar|litteratur|diskografi|filmografi|bibliografi|"
                    "vidare läsning|fotnoter"),
    "nl": dict(navn="Nederlands", ordboeger=["nl_NL"], enkelt="u", stort=20,
               slut="zie ook|bronnen|referenties|externe links?|literatuur|noten|voetnoten|discografie|filmografie|"
                    "bibliografie|bronvermelding"),
    "it": dict(navn="Italiano", ordboeger=["it_IT"], enkelt="aeioèé", stort=20,
               slut="note|bibliografia|voci correlate|altri progetti|collegamenti esterni|filmografia|discografia"),
    "pt": dict(navn="Português", ordboeger=["pt_PT", "pt_BR"], enkelt="aeoéàó", stort=20,
               slut="ver também|referências|notas|bibliografia|ligações externas|filmografia|discografia|"
                    "notas e referências|leitura adicional"),
    "pl": dict(navn="Polski", ordboeger=["pl_PL"], enkelt="aiouwz", stort=20,
               slut="zobacz też|przypisy|bibliografia|linki zewnętrzne|uwagi|filmografia|dyskografia|literatura"),
}
