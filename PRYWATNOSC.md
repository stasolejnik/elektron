# Polityka prywatności eLektronu

Ostatnia aktualizacja: grudzień 2026

eLektron to nieoficjalna aplikacja z planem lekcji, zastępstwami i ogłoszeniami Zespołu Szkół
Elektronicznych w Bydgoszczy. Ten dokument opisuje, jakie dane aplikacja zapisuje na telefonie,
z jakimi serwerami się łączy i co im przekazuje.

## W skrócie

- Nie zakładasz konta i nie podajesz żadnych danych osobowych.
- Aplikacja nie zawiera reklam, analityki ani mechanizmów śledzenia.
- Ustawienia, notatki i przystanki są zapisane tylko na Twoim telefonie.
- Aplikacja nie korzysta z lokalizacji telefonu.
- Wersja z GitHuba używa Firebase Cloud Messaging wyłącznie do pushy, bez przesyłania klasy ani danych osobowych.
- Kod aplikacji jest publiczny, więc każdy może sprawdzić, co robi.

## Dane zapisane na telefonie

| Dane | Po co | W kopii zapasowej Androida |
|---|---|---|
| **Ustawienia:** klasa, grupy zajęciowe, ukryte dni i pojedyncze lekcje (klasa, data i numer lekcji, bez przyczyny), wygląd, nazwy i kolory przedmiotów, własne nazwy nauczycieli, powiadomienia, układ paska, ekran startowy, Przejazdy (przystanki, widoczność karty) | działanie aplikacji | tak, jeśli masz ją włączoną |
| **Historia przystanków:** pięć ostatnich Twoich przystanków i pięć ostatnich przystanków przy szkole | szybszy wybór | tak, razem z ustawieniami |
| **Ostatnie obsłużone przypomnienie o lekcji** | Identyfikator klasy, numer lekcji i czas rozpoczęcia chronią przed ponownym pokazaniem tego samego przypomnienia. | nie |
| **Notatki do lekcji** i ustawienia ich przypomnień | Twoje notatki. Przy otwartym edytorze Android zachowuje szkic i numer edytowanej wersji, żeby starszy szkic nie nadpisał zmian. | tak |
| **Ulubione ogłoszenia** z pobraną treścią | czytanie offline | tak |
| **Wycofane zastępstwa:** identyfikator wpisu, data, numer lekcji, klasa, grupa i nieobecny nauczyciel | sprawdzenie powiadomień po przerwaniu synchronizacji, do czasu obsługi powiadomień | nie |
| **Znane zastępstwa, ogłoszenia i informacje szkoły:** identyfikatory wpisów, a przy informacjach klasa i treść | ochrona przed ponownym powiadomieniem | nie |
| **Kopia danych ze strony szkoły:** plan, zastępstwa, informacje szkoły, ogłoszenia, plany nauczycieli i sal | działanie bez internetu | nie |
| **Ostatni wynik Przejazdów:** linie, godziny i przystanki | wynik widoczny od razu po otwarciu | nie |
| **Raport ostatniej awarii** i informacje o odświeżaniu widżetów | diagnostyka, opisana [niżej](#raporty-błędów) | nie |

Aplikacja nie wysyła tych danych automatycznie. Kopię zapasową Androida (Google) obejmują tylko dane oznaczone
w tabeli, i to wyłącznie wtedy, gdy masz ją włączoną w telefonie. Podręczna kopia danych szkoły jest z niej
wykluczona, żeby po przywróceniu aplikacja pobrała aktualne dane.

## Połączenia z internetem

### Strony szkoły

Aplikacja pobiera publicznie dostępne informacje z plan.zse.bydgoszcz.pl, zastepstwa.zse.bydgoszcz.pl,
zse.bydgoszcz.pl i zse.edu.bydgoszcz.pl: plan lekcji, listę klas, zastępstwa, informacje szkoły i ogłoszenia.
Po otwarciu ogłoszenia albo dodaniu go do ulubionych pobiera też jego pełną treść do czytania offline.
Po wybraniu „Pokaż więcej” w Ogłoszeniach pobiera strony starszych ogłoszeń, aby ustalić daty publikacji.
Serwery szkoły widzą, jak przy każdej stronie internetowej, adres IP i wersję aplikacji.

- **Plany nauczycieli i sal** są pobierane z plan.zse.bydgoszcz.pl po otwarciu planu nauczyciela albo sali,
  a przy wolnych salach - plany wszystkich sal. Aplikacja zapisuje je w pamięci podręcznej telefonu i przez
  dobę korzysta z zapisanej kopii. Potem sprawdza, czy się zmieniły: wysyła zapytanie warunkowe (serwer
  odpowiada „bez zmian” bez przesyłania planu) albo, przy wolnych salach, jedno zapytanie o datę zmiany
  listy planów.
- **Obrazki w informacjach szkoły** (np. skrócony plan zajęć) są pobierane przy wyświetleniu karty,
  wyłącznie z serwerów szkoły.
- **Zdjęcia w ogłoszeniach** są pobierane wyłącznie z serwerów szkoły. Okładki są pobierane już na stronie
  głównej i liście ogłoszeń, pozostałe zdjęcia po otwarciu ogłoszenia. Obrazy z innych
  stron nie są pobierane - zostaje ich opis i odnośnik. Zdjęcia trafiają do pamięci podręcznej.

### Firebase Cloud Messaging (tylko wersja z GitHuba)

Firebase służy wyłącznie do powiadomień push o zastępstwach, ogłoszeniach i informacjach szkoły.
Wiadomość o zastępstwie może zawierać dane wpisu z publicznej strony szkoły. Przy wycofaniu wpisu
wystarcza sygnał z datą i identyfikatorem dnia. Aplikacja pobiera stronę i sama decyduje, czy pokazać
powiadomienie, na podstawie Twojej klasy, grup i ustawień. Ukryte przez Ciebie daty nie trafiają do watchera ani Firebase. Telefon subskrybuje ogólne tematy wspólne dla
wszystkich użytkowników, więc nie jest przesyłana wybrana klasa ani żadne dane osobowe. Google przetwarza
przy tym techniczny identyfikator instalacji aplikacji, zgodnie z
[zasadami prywatności Google](https://policies.google.com/privacy).

### GitHub (tylko wersja z GitHuba)

Aplikacja pobiera z api.github.com publiczną listę wydań eLektronu, żeby sprawdzić, czy jest nowsza wersja
(domyślnie tylko wydania stabilne, kanał „Beta” obejmuje też wersje testowe). Automatyczne sprawdzanie
odbywa się przy otwieraniu aplikacji oraz, po włączeniu powiadomienia o nowej wersji, w tle. Aplikacja
korzysta z wyniku przez 12 godzin. Możesz też sprawdzić aktualizacje ręcznie w Ustawieniach → Aktualizacje.
Po naciśnięciu **Aktualizuj** aplikacja pobiera z GitHuba plik APK nowej wersji, zapisuje go tymczasowo w pamięci
podręcznej i otwiera instalator systemu - instalację zawsze zatwierdzasz sam. GitHub widzi adres IP i wersję
aplikacji; inne dane nie są wysyłane. Zasady GitHuba:
[docs.github.com/site-policy/privacy-policies](https://docs.github.com/site-policy/privacy-policies).

### BUSearch (Przejazdy)

Dopóki nie wybierzesz przystanków, Przejazdy nie łączą się z BUSearch.

- **Wybór przystanku:** aplikacja pobiera publiczny katalog przystanków z api.busearch.pl i zapisuje go w pamięci
  podręcznej. Wyszukiwanie nazw i wybór przystanku odbywają się na telefonie - nie są przesyłane wpisywane frazy,
  wybrany przystanek ani lokalizacja telefonu.
- **Wyszukiwanie połączeń** (po otwarciu zakładki Przejazdy, odświeżeniu albo przy karcie na stronie głównej)
  wysyła do planera BUSearch:
  - w drodze do szkoły: identyfikator Twojego przystanku i, jeśli w pobliżu są inne przystanki,
    jego współrzędne (środek przystanku, bez lokalizacji telefonu), stały punkt
    szkoły albo współrzędne wybranego przystanku przy szkole oraz czas wyjazdu (teraz albo do 90 minut przed
    najbliższą lekcją; godzina wynika z planu, ale plan ani klasa nie są wysyłane);
  - w drodze ze szkoły: identyfikatory przystanków przy szkole (w promieniu 1 km albo wybranego przystanku),
    identyfikator Twojego przystanku i czas wyjazdu.
- **Opóźnienia na żywo:** dla kursów odjeżdżających w ciągu około 30 minut aplikacja co minutę pobiera tablicę
  odjazdów przystanku i linii.
- **Pozycja pojazdu:** po dotknięciu kursu aplikacja co 10 sekund, dopóki okno z mapą jest otwarte, pobiera
  pozycję pojazdu i jego przystanki, a raz (i ponownie, gdy pojazd zmieni trasę) - przebieg trasy pojazdu.
  Wysyłany jest tylko identyfikator pojazdu.
- **Widżet Przejazdy** automatycznie sprawdza połączenia tylko w dni z lekcjami, także przy zamkniętej aplikacji.
  Robi to od 6:00 do 21:00 i w porze dojazdu. W inne dni połączenia sprawdzisz ręcznie. Odświeża się
  w porze dojazdu (2 godziny przed lekcjami i do godziny po nich) najwyżej co 5 minut, poza nią najwyżej co
  15 minut, i tylko gdy zapisany wynik jest nieaktualny. Wysyła wtedy to samo co wyszukiwanie w zakładce.
  Bez widżetu Przejazdy nie łączą się z planerem w tle.

Twój przystanek jest więc przekazywany dostawcy tylko przy wyszukiwaniu połączeń. W zakładce nowe sprawdzenie
odbywa się najwyżej co 10 minut (opóźnienia co minutę), gdy karta albo zakładka jest na ekranie. Czas dojścia
ze szkoły do przystanku jest szacowany na telefonie z odległości, bez zewnętrznego planera tras pieszych.
Serwery BUSearch widzą adres IP i wersję aplikacji.

### OpenStreetMap

Widok mapy (wybór przystanku, pozycja pojazdu) pobiera fragmenty mapy z tile.openstreetmap.org. Serwer widzi
adres IP, wersję aplikacji i oglądany obszar mapy; klasa, notatki i nazwa wybranego przystanku nie są do niego
wysyłane. Fragmenty mapy są przechowywane w pamięci podręcznej. Zasady:
[osmfoundation.org/wiki/Privacy_Policy](https://osmfoundation.org/wiki/Privacy_Policy).

### Odnośniki

Odnośniki (np. do strony ogłoszenia albo do keepandroidopen.org w jednorazowym komunikacie o weryfikacji twórców
Androida) otwierają się w przeglądarce dopiero po dotknięciu. Aplikacja sama nie łączy się z tymi stronami.

### Wersja z F-Droid

Łączy się ze stronami szkoły, a po wybraniu przystanków także z BUSearch i, po otwarciu mapy, z OpenStreetMap.
Nie zawiera Firebase ani sprawdzania aktualizacji z GitHuba.

## Udostępnianie i eksport

Wyszukiwanie nauczycieli korzysta z listy zapisanej na telefonie. Wpisywane hasła i własne nazwy
nauczycieli nie są wysyłane do szkoły ani do serwera powiadomień. Własne nazwy mogą być widoczne
w widżetach i powiadomieniach, również na ekranie blokady. Udostępniany plan, zastępstwa i plik
kalendarza korzystają z nazwisk przekazanych przez szkołę.

Przycisk udostępniania w planie przekazuje plan dnia albo tygodnia (klasę, godziny, przedmioty, sale, nauczycieli
i zastępstwa) albo plik kalendarza z lekcjami do aplikacji, którą sam wybierzesz w systemowym oknie udostępniania.
Udostępnianie zastępstw działa tak samo. Twoje notatki nie są dodawane do udostępnianych treści.

Plik kalendarza (.ics) powstaje na telefonie. Aplikacja niczego przy tym nie wysyła - plik trafia tam, gdzie go
otworzysz, udostępnisz albo zapiszesz. Każdy eksport ma osobny plik w pamięci podręcznej aplikacji.
Po zapisie lub anulowaniu aplikacja usuwa plik roboczy. Przy kolejnym eksporcie usuwa też pliki
starsze niż doba. Android może wcześniej zwolnić pamięć podręczną.

## Notatki do lekcji

Notatki i ustawienia ich przypomnień są zapisywane na telefonie, oddzielnie od podręcznej kopii danych szkoły,
więc czyszczenie danych podręcznych ich nie usuwa. Nie są wysyłane do szkoły, Firebase ani GitHuba. Przypomnienia
działają na telefonie i są domyślnie wyłączone, a treść notatki jest ukrywana na ekranie blokady zgodnie
z ustawieniami systemu.

## Raporty błędów

Gdy aplikacja zamknie się z powodu błędu, zapisuje raport ostatniej awarii. Taki sam raport (bez awarii) tworzy
przycisk **Zgłoś problem** w Ustawieniach. Raport zawiera:

- wersję aplikacji, model telefonu i wersję Androida;
- techniczny opis błędu (przy awarii);
- stan ustawień ważnych dla działania aplikacji: zgodę na powiadomienia, oszczędzanie baterii, dokładne alarmy,
  rodzaj połączenia z internetem i ograniczenia pracy w tle;
- w „Zgłoś problem” także wybraną klasę, czas i błąd ostatniej synchronizacji oraz stan motywu „Szkło”;
- informacje o odświeżaniu widżetów: godziny alarmów odświeżenia, stan oszczędzania energii w tych chwilach,
  liczbę widżetów na ekranie i ostatni stan pokazany przez widżety planu (np. „lekcja 3 trwa”);
- ostatnie logi samej aplikacji, czyli komunikaty techniczne, np. o błędach połączenia ze stroną szkoły.
  Gdy aplikacja nie może odczytać uszkodzonego pliku notatek lub ulubionych, w logach zapisuje
  sam komunikat o błędzie bez treści pliku. Filtr pomija logi Przejazdów, także ostrzeżenia i błędy. Do raportu trafia najwyżej 150 ostatnich linii, do 48 000 znaków.

**Aplikacja nigdy nie wysyła raportu sama.** Możesz go skopiować, wysłać e-mailem, zgłosić na GitHubie albo
pominąć; raport awarii jest potem usuwany.

## Usuwanie danych

- **Ustawienia → Powiadomienia → Notatki do lekcji → Usuwaj starsze niż** ma domyślną wartość „Nigdy”.
  Po potwierdzeniu aplikacja usuwa lokalnie ze wszystkich klas notatki starsze niż wybrany próg
  (0, 1, 3, 7, 14 lub 30 dni). Liczy się data lekcji według czasu w Polsce. Usunięcia nie można cofnąć.
- **Ustawienia → Dane → Wyczyść dane podręczne** usuwa podręczną kopię danych szkoły. Ustawienia, notatki
  i ulubione zostają.
- **Ustawienia → Dane → Usuń wszystkie dane** usuwa wszystkie dane aplikacji (aplikacja wraca do stanu jak po
  instalacji), a w wersji z GitHuba wcześniej usuwa też identyfikator instalacji używany do pushy.
- Odinstalowanie aplikacji usuwa wszystkie jej dane z telefonu.

Kopię zapasową Androida zarządzasz w ustawieniach telefonu (konto Google).

## Uprawnienia

| Uprawnienie | Do czego |
|---|---|
| Internet i stan sieci | Pobieranie danych ze stron szkoły, pushy i Przejazdów; synchronizacja w tle czeka na połączenie. |
| Powiadomienia | Informowanie o nowych zastępstwach, ogłoszeniach i informacjach szkoły oraz przypomnienia. |
| Powiadomienia na żywo na pasku stanu | Odliczanie trwającej lekcji (Android 16, za Twoją zgodą). |
| Alarmy o dokładnej godzinie | Punktualne przypomnienia o lekcjach i notatkach oraz odświeżanie widżetów przy dzwonku. |
| Uruchamianie po starcie telefonu | Przywrócenie przypomnień, synchronizacji i widżetów po ponownym uruchomieniu. |
| Instalowanie aplikacji (tylko wersja z GitHuba) | Otwarcie instalatora pobranej aktualizacji; instalację zawsze zatwierdzasz sam. |

Aplikacja nie prosi o dostęp do lokalizacji, kontaktów, aparatu, mikrofonu ani plików.

## Dzieci

Aplikacja jest przeznaczona dla uczniów, także niepełnoletnich. Nie wymaga konta, nie prosi o imię, nazwisko,
adres e-mail ani numer telefonu i nie tworzy profili użytkowników.

## Zmiany polityki

Każda zmiana połączeń albo zapisywanych danych jest opisywana w tym dokumencie i w
[historii zmian](CHANGELOG.md). Data na górze wskazuje ostatnią aktualizację.

## Kod źródłowy i kontakt

eLektron jest wolnym oprogramowaniem: [github.com/stasolejnik/elektron](https://github.com/stasolejnik/elektron).

- Kontakt: **[elektron@tuta.com](mailto:elektron@tuta.com)**
- Zgłoszenia błędów: [github.com/stasolejnik/elektron/issues](https://github.com/stasolejnik/elektron/issues)
