# Polityka prywatności - eLektron

Ostatnia aktualizacja: listopad 2026

eLektron to nieoficjalna aplikacja z planem lekcji, zastępstwami i ogłoszeniami
Zespołu Szkół Elektronicznych w Bydgoszczy. Poniżej opisujemy, jakie dane przetwarza.

## W skrócie

- Nie zakładasz konta i nie podajesz żadnych danych osobowych.
- Aplikacja nie zawiera reklam, analityki ani śledzenia.
- Twoje ustawienia są zapisane tylko na Twoim telefonie.

## Dane zapisane na telefonie

- **Ustawienia:** wybrana klasa, grupy zajęciowe, motyw, ustawienia powiadomień, układ dolnego
  paska, ekran startowy oraz ustawienia Przejazdów (przystanki i widoczność karty na stronie głównej).
- **Kopia danych ze strony szkoły:** plan lekcji, zastępstwa i ogłoszenia (żeby aplikacja
  działała bez internetu).
- **Ulubione ogłoszenia:** wybrane wpisy i pobrana treść artykułów, przechowywane lokalnie również po czyszczeniu danych podręcznych.
- **Raport ostatniej awarii** (tylko jeśli aplikacja się zamknęła z powodu błędu): wersja
  aplikacji, model telefonu, wersja Androida, techniczny opis błędu, stan ustawień ważnych dla
  działania aplikacji (czy powiadomienia są włączone, oszczędzanie baterii, dokładne alarmy,
  rodzaj połączenia z internetem) i ostatnie logi samej aplikacji (komunikaty techniczne, np.
  o błędach połączenia ze stroną szkoły - bez danych osobowych). Przy następnym uruchomieniu możesz go skopiować, wysłać e-mailem do dewelopera,
  zgłosić na GitHubie albo pominąć - w każdym przypadku raport jest potem usuwany.
  Aplikacja nigdy nie wysyła go sama. Taki sam raport (bez awarii) tworzy przycisk
  **Zgłoś problem** w Ustawieniach.

Aplikacja nie wysyła tych danych automatycznie. Przycisk udostępniania w planie pozwala przekazać plan dnia lub tygodnia
(klasę, godziny, przedmioty, sale, nauczycieli i zastępstwa) albo plik kalendarza z lekcjami do aplikacji, którą sam
wybierzesz w systemowym oknie udostępniania.

Ustawienia oraz wybrane ulubione ogłoszenia wraz z pobraną treścią mogą trafić do kopii zapasowej Androida
(Google), jeśli masz ją włączoną w telefonie - zwykła baza podręczna danych ze strony szkoły jest z niej
wykluczona. Wszystkie te dane usuniesz w aplikacji: **Ustawienia → Dane → Usuń wszystkie dane** (aplikacja wraca
do stanu jak po instalacji). Usuwa je też odinstalowanie aplikacji.

## Połączenia z internetem

- **Strony szkoły** (plan.zse.bydgoszcz.pl, zastepstwa.zse.bydgoszcz.pl,
  zse.bydgoszcz.pl i zse.edu.bydgoszcz.pl): aplikacja pobiera z nich publicznie dostępne
  informacje. Po otwarciu ogłoszenia lub dodaniu go do ulubionych pobiera także treść artykułu do czytania offline. Serwery szkoły widzą, jak przy każdej stronie internetowej, adres IP
  i wersję aplikacji.
- **Firebase Cloud Messaging (Google)** - tylko w wersji z GitHuba (w wersji z F-Droid
  Firebase nie ma): służy wyłącznie do powiadomień push o nowych zastępstwach,
  ogłoszeniach i informacjach szkoły (sam sygnał z datą - aplikacja pobiera wtedy stronę zastępstw). Telefon subskrybuje ogólne tematy powiadomień wspólne dla wszystkich
  użytkowników - nie jest przesyłana wybrana klasa ani żadne dane osobowe. Google przetwarza
  przy tym techniczny identyfikator instalacji aplikacji, zgodnie
  z [zasadami prywatności Google](https://policies.google.com/privacy).
  O tym, które powiadomienia pokazać, decyduje aplikacja na telefonie, na podstawie
  Twoich ustawień.
- **GitHub (sprawdzanie aktualizacji)** - tylko w wersji z GitHuba: najwyżej co kilka
  godzin aplikacja pobiera z api.github.com publiczną listę wydań eLektrona, żeby sprawdzić,
  czy jest nowsza wersja (domyślnie tylko wydania stabilne; kanał „Beta” w Ustawieniach obejmuje
  też wersje testowe). Po naciśnięciu **Aktualizuj** pobiera z GitHuba plik APK nowej
  wersji (zapisywany tymczasowo w pamięci podręcznej aplikacji) i otwiera instalator systemu -
  instalację zawsze zatwierdzasz sam. GitHub widzi przy tym adres IP i wersję aplikacji; nie są
  wysyłane żadne inne dane. Po włączeniu **Powiadamiaj o nowej wersji** (domyślnie wyłączone)
  to samo sprawdzenie odbywa się także w tle, przy synchronizacji, najwyżej co 12 godzin.
  Zasady GitHuba: https://docs.github.com/site-policy/privacy-policies

- **Plany nauczycieli i sal:** po otwarciu planu nauczyciela albo sali (i przy wolnych salach - plany wszystkich sal)
  aplikacja pobiera je z plan.zse.bydgoszcz.pl i zapisuje na telefonie w pamięci podręcznej na dobę.
- **Eksport do kalendarza:** plik .ics powstaje na telefonie; aplikacja niczego nie wysyła - plik trafia tam,
  gdzie go otworzysz, udostępnisz albo zapiszesz.
- **Obrazki w informacjach szkoły:** gdy szkoła doda obrazek do informacji na stronie zastępstw (np. skrócony plan zajęć), aplikacja pobiera go przy wyświetleniu karty (strona główna, Zastępstwa, Ogłoszenia), wyłącznie z serwerów szkoły.
- **Zdjęcia w ogłoszeniach:** po otwarciu ogłoszenia pobierane są zdjęcia umieszczone w jego treści, wyłącznie z serwerów szkoły (obrazy z innych stron nie są pobierane - zostaje opis i link). Zdjęcia korzystają z pamięci podręcznej. Pełny tekst jest pobierany ze strony ogłoszenia przy pierwszym otwarciu (i ponownie, gdy zapisała go starsza wersja aplikacji).

- **BUSearch (Przejazdy - dojazd do szkoły i powrót):** dopóki nie wybierzesz przystanku, Przejazdy
  nie łączą się z BUSearch, a połączenia wyszukują dopiero po wyborze Twojego przystanku i przystanku
  przy szkole. Po otwarciu wyboru przystanku aplikacja
  pobiera publiczny katalog z api.busearch.pl. Katalog jest zapisywany w pamięci podręcznej;
  wyszukiwanie nazw i wybór celu odbywają się lokalnie. Przy samym wyborze celu nie są
  przesyłane wpisywane frazy, wybrany przystanek ani lokalizacja telefonu. Serwer widzi adres IP i wersję aplikacji.
  Po otwarciu zakładki Przejazdy, ręcznym odświeżeniu lub oglądaniu karty na
  stronie głównej wysyła do planera BUSearch:
  - w drodze ze szkoły: identyfikatory stanowisk przystanków w promieniu 1 km od szkoły
    albo stanowisk wybranego przystanku przy szkole, współrzędne Twojego przystanku i czas
    rozpoczęcia podróży;
  - w drodze do szkoły: współrzędne Twojego przystanku (środek przystanku, nie lokalizację
    telefonu), stały punkt szkoły albo współrzędne wybranego przystanku przy szkole i czas
    rozpoczęcia podróży (teraz albo do 90 minut przed najbliższą lekcją - godzina lekcji wynika
    z planu, ale plan ani klasa nie są wysyłane).

  Dla kursów odjeżdżających w ciągu około 30 minut aplikacja pobiera też co minutę tablicę
  odjazdów stanowiska i linii (numer stanowiska i linii), żeby pokazać opóźnienie na żywo.
  Po dotknięciu kursu aplikacja pobiera z BUSearch pozycję pojazdu i jego przystanki
  (wysyłany jest tylko identyfikator pojazdu z tablicy odjazdów) co 10 sekund, dopóki okno
  z mapą jest otwarte, oraz raz przebieg trasy kursu z planera BUSearch (wysyłany jest pierwszy
  i ostatni przystanek kursu z godziną z rozkładu, bez Twojego przystanku); mapa pobiera wtedy
  fragmenty z tile.openstreetmap.org.
  Twój przystanek jest więc przekazywany dostawcy tylko przy wyszukiwaniu połączeń. Historia
  pięciu ostatnich Twoich przystanków i pięciu ostatnich przystanków przy szkole jest
  zapisywana wyłącznie lokalnie wraz z ustawieniami; może
  wejść do systemowej kopii zapasowej Androida. Ostatni wynik wyszukiwania połączeń (linie,
  godziny i przystanki) jest zapisywany w pamięci podręcznej aplikacji, poza kopią zapasową,
  żeby po ponownym otwarciu był widoczny od razu; nowe sprawdzenie odbywa się najwyżej co
  10 minut (opóźnienia co minutę), gdy karta lub zakładka jest na ekranie. Widżet Przejazdy
  na ekranie głównym sprawdza połączenia także przy zamkniętej aplikacji, w ciągu dnia
  (6:00-21:00 i w porze dojazdu): w porze dojazdu (2 godziny przed lekcjami i do godziny po nich)
  najwyżej co 5 minut, poza nią najwyżej co 15 minut, i tylko gdy zapisany wynik jest nieaktualny; wysyła wtedy to samo co wyszukiwanie w zakładce. Bez widżetu
  Przejazdy nie łączą się z planerem w tle. Funkcja nie korzysta z GPS.
- **Dojście ze szkoły do przystanku** jest szacowane na telefonie z odległości (bez zewnętrznego
  planera tras pieszych); nic nie jest w tym celu wysyłane.
- **OpenStreetMap:** wybranie widoku mapy pobiera jej fragmenty z tile.openstreetmap.org.
  Serwer widzi adres IP, wersję aplikacji i oglądany obszar mapy. GPS, klasa, notatki i
  nazwa wybranego celu nie są do niego wysyłane. Fragmenty mapy są przechowywane lokalnie
  w pamięci podręcznej. Zasady prywatności: https://osmfoundation.org/wiki/Privacy_Policy
- **Odnośniki** (np. do strony ogłoszenia albo do keepandroidopen.org w jednorazowym komunikacie
  o weryfikacji twórców Androida) otwierają się w przeglądarce dopiero po dotknięciu - aplikacja sama
  nie łączy się z tymi stronami.

**Wersja z F-Droid** łączy się ze stronami szkoły i, po otwarciu wyboru przystanku,
również z katalogiem i planerem BUSearch oraz, po otwarciu mapy, z OpenStreetMap. Nie zawiera Firebase ani sprawdzania aktualizacji z GitHuba.

## Notatki do lekcji

Notatki i ustawienie ich przypomnień są zapisywane lokalnie na telefonie, oddzielnie od danych podręcznych szkoły. Nie są wysyłane do szkoły, Firebase ani GitHuba; mogą wejść do systemowej kopii zapasowej Androida, tak jak ustawienia. Czyszczenie danych podręcznych ich nie usuwa. Przypomnienia działają lokalnie i są domyślnie wyłączone. Treść notatki jest ukrywana na ekranie blokady zgodnie z ustawieniami systemu.

Udostępnianie zastępstw przekazuje wybrane informacje do aplikacji wskazanej przez użytkownika w systemowym oknie udostępniania. Własne notatki nie są dodawane do udostępnianego planu ani zastępstw.

## Uprawnienia

- **Internet i stan sieci:** pobieranie danych ze stron szkoły, powiadomień push i przejazdów;
  synchronizacja w tle czeka na połączenie.
- **Powiadomienia:** informowanie o nowych zastępstwach i ogłoszeniach oraz przypomnienia
  (możesz je wyłączyć w ustawieniach aplikacji albo telefonu).
- **Alarmy o dokładnej godzinie:** punktualne przypomnienia o lekcjach i notatkach.
- **Uruchamianie po starcie telefonu:** przywrócenie przypomnień i synchronizacji po ponownym
  uruchomieniu.
- **Instalowanie aplikacji** (tylko wersja z GitHuba): otwarcie instalatora pobranej aktualizacji.
  Instalację zawsze zatwierdzasz sam.

## Dzieci

Aplikacja jest przeznaczona dla uczniów, także niepełnoletnich. Nie wymaga konta, nie prosi
o imię, nazwisko, adres e-mail ani numer telefonu i nie tworzy profili użytkowników.

## Kod źródłowy i kontakt

eLektron jest wolnym oprogramowaniem - każdy może sprawdzić, co robi aplikacja:
https://github.com/stasolejnik/elektron

Kontakt z deweloperem: **elektron@tuta.com**
Zgłoszenia błędów: https://github.com/stasolejnik/elektron/issues
