# Changelog

Wszystkie istotne zmiany w eLektronie. Format oparty na
[Keep a Changelog](https://keepachangelog.com/pl/1.1.0/), numeracja wersji zgodna z
[SemVer](https://semver.org/lang/pl/). W nawiasie `versionCode` z Androida.

## [Niewydane]

- Plan i przypomnienia uwzględniają godzinę zawieszenia zajęć. Skrócone godziny widać też w planach nauczycieli, sal i w „Wolnych salach”.
- Informacja szkoły o części uczniów, jednych zajęciach, innym dniu albo samym początku dnia nie zawiesza już pozostałych lekcji. Aplikacja rozumie też odwołanie skróconych lekcji i zapis „w czwartek i piątek”.
- Zwolnienie jednej grupy nie odwołuje już lekcji pozostałym uczniom. Przypomnienia, widżety, kafelek i Start pokazują ich zajęcia z dopiskiem „Grupa 1 nie ma zajęć”. Start pokazuje też pełną liczbę zastępstw i odróżnia brak danych od braku zastępstw.
- Zastępstwo jednej grupy ma podany jej numer w planie, przypomnieniach, widżetach i na Starcie. Gdy każda grupa ma własne zastępstwo, widać oba.
- Lekcja przeniesiona przez szkołę na inny termin pojawia się w nowym miejscu planu, przypomnień, widżetów i Startu, z dopiskiem „Przeniesiona z 8. lekcji”. Dawniej tylko znikała ze starego.
- Gdy nauczyciel prowadzi swoją lekcję wcześniej, np. „za ostatnią lekcję”, aplikacja nie zapowiada jej drugi raz o zwykłej godzinie, a dzień kończy się o właściwej porze.
- Wpis dla kilku klas naraz, np. „1A-j2,1B-j2 - Uczniowie przychodzą później”, trafia do każdej wymienionej klasy i grupy. Dawniej druga klasa go nie widziała, a pierwsza miała odwołaną całą lekcję.
- Lekcja zostaje w planie i przypomnieniach, gdy szkoła wpisze „Okienko dla uczniów”, a w uwagach poda zajęcia, np. złączenie grup. Zwolnienie części uczniów, np. niechodzących na religię, nie odwołuje lekcji pozostałym.
- Gdy strona z planem nie działa, nadal widzisz zastępstwa swojej klasy i dostajesz o nich powiadomienia. Bez zapisanego planu Start, widżety i kafelek piszą o tym wprost, zamiast „Brak lekcji”.
- Powiadomienie na żywo podaje nową salę albo informację szkoły, np. „Zajęcia Świetlicowe”, zamiast sali z planu.
- Zastępstwo wycofane przez szkołę znika też wtedy, gdy klasa nie ma w tym dniu lekcji.
- 14 października, w Dzień Edukacji Narodowej, plan pokazuje dzień wolny. Nie ma wtedy przypomnień ani odliczania do dzwonka.
- Po lekcjach plan otwiera kolejny dzień nauki, a w wakacje zostaje na bieżącym dniu. Widżety i kafelek pokazują następną lekcję także przed feriami.
- Lekcja otwarta ze strony głównej następnego dnia lub wieczorem pokazuje właściwy dzień planu.
- W planach nauczycieli i sal kolejny plan otwiera się na oglądanym dniu, a „Wstecz” do niego wraca. „Wolne sale” uwzględniają zastępstwa pobrane przy otwartej liście. Oglądany dzień nie przeskakuje po zmianie godzin lekcji. Opiekunów widać też przy salach 302, 303, 306, pc5 i W-5.
- Gdy nie uda się odświeżyć danych, od razu widać powód: w planie na dole ekranu, a na Starcie i w Zastępstwach nad listą. Dawniej komunikat bywał poza ekranem. Ta sama przyczyna błędu planu i zastępstw to teraz jeden komunikat.
- Zakładki reagują na każde dotknięcie. Dawniej przy szybkim przełączaniu drugie dotknięcie przepadało, a dwa szybkie dotknięcia tej samej zakładki jej nie otwierały. Po otwarciu „Więcej” przyciemnia się cały ekran, także pasek stanu.
- Przejazdy odnajdują pomijane kursy z wybranego przystanku i do niego. Po nieudanym wyszukiwaniu „Spróbuj ponownie” i dotknięcie karty na Starcie od razu sprawdzają jeszcze raz.
- Powiadomienia o zastępstwach i notatkach pokazują datę i znikają po lekcji. Przypomnienie otwiera szczegóły lekcji.
- „Pokaż w planie” zamyka powiadomienie o zastępstwie, a otwarcie aplikacji z listy ostatnich nie wraca do starej lekcji. Zmiana samej interpunkcji w informacji szkoły nie wysyła powiadomienia.
- Powiadomienie o informacji szkoły przychodzi także wtedy, gdy zamkniesz aplikację w trakcie odświeżania. Nie powtarza się, gdy informacja na chwilę zniknie ze strony, i nie zawiera samego nagłówka „UWAGA:”.
- **Motyw „Szkło” (eksperymentalny).** Paski, karty, przyciski i okna wyglądają jak szkło, a treść pod paskiem i oknami jest rozmyta. Kolor tła, akcentu i zastępstw zostaje taki, jaki wybierzesz. Włączysz go w Ustawieniach → Wygląd, a suwakiem ustawisz przezroczystość. Rozmycie działa od Androida 13, na starszych telefonach szkło jest pełne.
- **Dotknięcie lekcji w widżecie** otwiera plan na dzień tej lekcji bez okna szczegółów. W Ustawieniach → Widżety → Po dotknięciu lekcji możesz przywrócić otwieranie szczegółów.
- **Automatyczne usuwanie notatek.** W Ustawieniach → Powiadomienia → Notatki do lekcji wybierzesz, z ilu poprzednich dni zachować notatki (0, 1, 3, 7, 14 lub 30). Domyślnie wszystkie zostają.
- **Ukrywanie podpowiedzi.** Ustawienia → Wygląd → Pokazuj podpowiedzi. Po wyłączeniu znikają krótkie wyjaśnienia w całej aplikacji, a stany, błędy, ostrzeżenia i skutki usuwania zostają. Panel „Więcej” jest wtedy tak szeroki, jak wymaga liczba ikon.
- Udostępniany plan pomija ukryte lekcje i oznacza dni wolne, skrócone lekcje oraz zawieszone zajęcia. Udostępnianie wszystkich widocznych zastępstw obejmuje też wpisy bez przypisanej klasy.
- Na Androidzie 17 widżet Plan dnia od razu pokazuje zmianę przezroczystości i motywu oraz aktualny nagłówek. Dawniej były spóźnione o jedno odświeżenie.
- Widżet Przejazdy sprawdza kursy automatycznie tylko w dni z lekcjami. W pozostałe dni możesz go odświeżyć ręcznie. Działa też przy odległym przystanku wybranym przy szkole i nie liczy zapasu do lekcji z następnego dnia.
- Widżet Przejazdy skuteczniej odświeża się w tle na nowszych wersjach Androida.
- Okno pojazdu samo pokaże pozycję, gdy BUSearch zacznie śledzić kurs. Przy braku nowych danych podaje godzinę ostatniej pozycji.
- Zastępstwo dodane w chwili, gdy aplikacja odświeżała dane, nie czeka już na kolejne odświeżenie. Na Androidzie 8-11 pobieranie zastępstw po powiadomieniu ze szkoły poprawnie się ponawia.
- „Pokaż więcej” w Ogłoszeniach lepiej radzi sobie z zapisanymi wpisami, a przerwa techniczna strony szkoły nie wygląda już jak koniec archiwum. Zdjęcia z subdomen szkoły są widoczne w artykułach.
- Starsze ogłoszenia z „Pokaż więcej” nie znikają po odświeżeniu i mają właściwe daty, także po chwilowym braku sieci.
- Ogłoszenie poprawione przez szkołę pobiera się od nowa po otwarciu. Kolumny tabel mają szerokość dopasowaną do treści, a gdy całe słowa się nie mieszczą, tabelę można przesunąć w bok.
- Z treści ogłoszeń nie znikają już odnośniki i obrazki podobne do nawigacji strony, np. „Następny termin”.
- Otwierają się także ogłoszenia bez daty publikacji. Pusta lista podaje przyczynę, np. brak internetu, a karta informacji szkoły sygnalizuje brak obrazka.
- Otwarte ogłoszenie nie zasłania już ekranu wybranego z widżetu. Widżety lepiej reagują na zmianę wielkości czcionki.
- Przy zajęciach w dwóch grupach widać obu nauczycieli, tak jak obie sale.
- Klawiatura nie zasłania już wyników wyszukiwania. W poziomie i przy największych literach jest na nie więcej miejsca.
- W widoku tygodnia przy dużej czcionce jest więcej miejsca na nazwy lekcji. Poprawiliśmy kontrast w jasnym motywie, także kolorowych napisów, i odstępy w poziomie.
- Przy dużych literach mieszczą się tytuły ekranów, podpisy dolnego paska i przełączników, opisy w Ustawieniach i sala w karcie „Potem”. W tygodniu długie nazwy łamią się po kropce lub podkreśleniu. W poziomie widać cały kod QR i oba suwaki wyboru koloru.
- Na małym ekranie i przy dużych literach nazwy lekcji, sal i przystanków na listach są widoczne w całości, bez łamania słów w środku. W tygodniu przy zwykłej wielkości liter mieszczą się też długie nazwy, np. „matematyka”, a przy skróconej lekcji widać także zastępcę. Długie okno z pytaniem, np. o usunięcie danych, można przewinąć do końca.
- Lżejsze przyciski „Pokaż wcześniejsze” i „Pokaż więcej”. Uwagi szkoły w szczegółach lekcji są oddzielone kreską, a przyciski usuwania mają kolor czerwony.
- Czytnik ekranu podaje w tygodniu dni wolne i zawieszone zajęcia oraz pozwala przechodzić między nagłówkami. Szczegóły lekcji, notatki i ogłoszenie przewijane czytnikiem albo klawiaturą zostają na ekranie. Dawniej okno mogło zniknąć i blokować aplikację, także przycisk Wstecz.
- Przy wklejaniu długiej notatki aplikacja wstawia tyle tekstu, ile się mieści, i informuje o limicie.
- Przyciski „Dalej” i „Pomiń” w przewodniku po aplikacji reagują na każde dotknięcie. W poziomie i przy dużych literach widać je w całości, a przewodnik wskazuje właściwe miejsce. Wybór klasy i grup ma krótsze opisy. Przejazdy od razu wyjaśniają, które przystanki wybrać.
- Okno „Google ogranicza otwartość Androida” pojawia się tylko do 15 stycznia 2027.
- Okno „Zgłoś problem” podaje, co jest w raporcie.
- Po przekroczeniu limitu zapytań do GitHuba sprawdzanie aktualizacji podaje właściwy powód zamiast „HTTP 403”. Kartę z nową wersją widać na Starcie od razu, bez przewijania w górę.

## [1.2.0-beta3] - 2026-12-21 (51)

- **Ukrywanie pojedynczej lekcji.** W szczegółach wybierz „Ukryj lekcję”. Start, widżety, dojazdy, przypomnienia i eksport do kalendarza pominą tylko ten termin. Dotknij ukrytego wiersza lub przyciemnionego kafelka, żeby przywrócić lekcję.
- **Własne nazwy nauczycieli.** W Ustawieniach wybierz Plan lekcji → Przedmioty i nauczyciele. Widzisz osoby ze swoich grup, a po wpisaniu nazwiska, skrótu lub własnej nazwy przeszukasz całą szkołę.
- Uwagi pod zastępstwem mają całą szerokość karty. Dopiski dla poszczególnych grup widać w osobnych wierszach.
- Godzina publikacji lub aktualizacji z podpisem autora nie pojawia się już jako informacja szkoły w Zastępstwach, Ogłoszeniach ani powiadomieniach.
- W Przejazdach koniec odświeżania nie przerywa już doładowywania kolejnych kursów.
- Eksport do kalendarza zachowuje wybrany plan po obrocie telefonu w oknie zapisu. Brakujący tydzień korzysta z wcześniejszego planu. Kolejny eksport nie nadpisuje udostępnionego pliku.
- Przy zmianach zastępstw aplikacja ponownie wykorzystuje wczytany plan. Poprawione nazwiska nauczycieli widać bez ponownego pobierania lekcji.
- Po błędzie odczytu ogłoszenie można otworzyć ponownie. Jeśli udało się dodać zakładkę, a pobranie treści się nie powiodło, aplikacja o tym poinformuje.
- W Moich notatkach łatwiej otworzysz lekcję. Przed usunięciem zobaczysz przedmiot i datę. Jeśli notatka w międzyczasie się zmieniła, aplikacja poprosi o ponowne sprawdzenie.
- Przy dużej czcionce przyciski w notatkach i eksporcie planu układają się w kolejnych wierszach.
- Widżet dodasz przyciskiem z plusem. Jeśli telefon na to nie pozwala, zobaczysz krótką instrukcję. W ustawieniach są krótsze podpowiedzi.
- Mniejsze przyciski podglądu planu, zastępstw innych grup i odświeżania planów sal. Przy dużej czcionce data ogłoszenia i informacja o dostępności offline mogą zająć osobne wiersze.
- W Przejazdach i Ogłoszeniach przyciski zachowują rozmiar podczas wczytywania kolejnych wyników.
- Podczas wyszukiwania przystanków prośba o dokładniejszą nazwę pojawia się tylko wtedy, gdy są jeszcze inne wyniki.

## [1.2.0-beta2] - 2026-12-19 (50)

- **Podgląd własnego dnia wolnego.** „Pokaż zwykły plan” odsłania lekcje bez włączania przypomnień. W tygodniu widać przyciemnione lekcje tak jak w święta. Ikona oka zachowuje kolor przy zmianie dnia.
- Plany nauczycieli i sal mają taki sam przełącznik dnia i tygodnia jak plan klasy. Na listach łatwiej znaleźć skrót nauczyciela i numer sali.
- W Planach szkoły po powrocie z planu sali lub nauczyciela zostają wyszukiwany tekst i miejsce na liście. Wolne sale zmieniają dzień także wtedy, gdy ekran pozostaje otwarty przez północ.
- Przejazdy aktualizują kolejność kursów po zakończeniu przewijania. Stopka przewija się razem z listą. Po zmianie trasy lub wpisaniu nowej nazwy przystanku wyniki zaczynają się od góry.
- Przy przełączaniu między dniem a tygodniem plan od razu pokazuje wczytane lekcje. Siatka tygodnia otwiera się na właściwej godzinie bez przeskoku.
- Przypomnienie o lekcji pojawia się raz, nawet jeśli w tej samej chwili aplikacja ponownie ustawia alarm. Po zmianie klasy liczy się plan nowej klasy.
- Jeśli w tabeli szkoły brakuje numeru lekcji, numer się powtarza albo godzina jest błędna, aplikacja zachowuje poprzedni plan.
- Przejazdy przeliczają dzień o północy również po zmianie czasu. Spóźniona odpowiedź nie zmienia już trasy pojazdu na poprzednią. Po zamknięciu ostatniego widoku kursów aplikacja przerywa pobieranie tablic odjazdów.
- Ogłoszenia po wyjściu z Ulubionych od razu pokazują pierwszą stronę wyników.
- Po korekcie zegara telefonu aplikacja ponownie sprawdza plany sal i nauczycieli z datą pobrania w przyszłości.
- Przy dużej liczbie zastępstw aplikacja sprawdza dla lekcji tylko wpisy z tego samego dnia i numeru lekcji.
- Przy dużej czcionce w planie tygodnia widać obie cyfry daty, a skróty miesięcy nie łamią się w połowie.
- Mniej danych w logach diagnostycznych. Błędy odczytu dat i godzin nie zawierają już fragmentów strony szkoły.

## [1.2.0-beta1] - 2026-12-19 (49)

- **Własny dzień wolny** (Plan → Dzień). Dotknięcie oka przy dacie ukrywa lekcje na ten jeden dzień. W planie dnia jest karta „Dzień wolny”, w tygodniu „Wolne”. Przekreślone oko przywraca lekcje razem z notatkami. Ukryty dzień jest pomijany przy przypomnieniach, powiadomieniu na żywo, szukaniu następnej lekcji, dojazdu na nią i eksporcie do kalendarza. Plan klasy w bazie zostaje bez zmian.
- **Powiadomienie o wycofaniu zastępstwa** Twojej klasy i grupy. Jeśli szkoła usunie wpis, powiadomienie zastępuje poprzednie w panelu. Tylko dla lekcji, które jeszcze się nie skończyły, po odczytaniu całego dnia. Brak daty na stronie i poprawka sali nie oznaczają wycofania. Jeśli Android zamknie aplikację po zapisaniu zmian, przy następnej synchronizacji aplikacja sprawdzi, czy wycofanie nadal jest aktualne.
- Zastępstwa od poprzedniego wejścia do zakładki mają plakietki „Nowe” i „Zmienione”. Przy zajęciach łączonych aplikacja sprawdza też plan nieobecnego nauczyciela. Wpis przypisany w uwagach nie pojawia się u pozostałych klas jako nieprzypisany, chyba że pasuje do ich lekcji. Linie informacji szkoły wymieniające klasy widać tylko u tych klas.
- **Czytelniejsze szczegóły lekcji** w planie klasy, sali i nauczyciela. Przy zastępstwie najpierw widać zmianę, a pod nią pierwotny plan. Obok godzin jest czas trwania lekcji. W planie dnia łatwiej znaleźć trwającą lekcję i wpisy z notatką.
- Starszy szkic nie nadpisze nowszej notatki. Gdy w zapisie są dwie wersje tej samej notatki, biblioteka pokazuje najnowszą. Zmiana innych notatek nie usuwa nieczytelnego wpisu.
- Ulubione ogłoszenia zachowują treść do czytania offline przy odtwarzaniu z kopii i po zmianie adresu artykułu w archiwum. Duże listy ulubionych odtwarzają się partiami także na starszym Androidzie.
- Skrócone lekcje dla części klas nie zmieniają godzin całej szkoły. Poprawione rozpoznawanie zaprzeczeń, małych liter w nazwach klas i zawieszenia zajęć od lekcji 0. Zastępstwo znika po dzisiejszym dzwonku, także w dzień skrócony.
- Zmiana samych uwag zastępstwa także uruchamia sprawdzenie przez push. Bez drugiego powiadomienia o tym samym wpisie bez klasy. Gdy nie da się pobrać planu nauczyciela, dotychczasowe przypisanie klasy i grupy pozostaje przy wpisie.
- Plan, przypomnienia, odliczanie i dojazdy według czasu w Polsce także na telefonie w innej strefie.
- Przy dużej czcionce i w poziomie możesz przewinąć nagłówek wyboru klasy oraz komunikat z przyciskiem „Spróbuj ponownie” na ekranie grup. Przewijana jest też paleta kolorów przedmiotu. Po zmianie klasy nie pojawiają się wybory ze szkicu poprzedniej klasy.
- Po restarcie telefonu widżety planują odświeżanie bez czekania na przypomnienia. Jeśli Android zablokuje usunięcie danych, aplikacja ponownie włącza zadania w tle i przelicza przypomnienia.
- Wolne sale po północy przeliczają się także wtedy, gdy poprzednie sprawdzenie jeszcze się kończy. Po zmianie lekcji nie widać wyniku z poprzedniej.
- Przejazdy pokazują zapisane kursy podczas odświeżania bez mignięcia pustej listy.
- Ogłoszenia zachowują treść tabel wstawionych w inne tabele. Poprawione wyświetlanie opisów RSS z zakodowanymi znacznikami HTML i polskich znaków na stronach z odstępami w zapisie kodowania.
- Po zmianie sieci lista ogłoszeń ponownie sprawdza połączenie. Bez internetu „Pokaż więcej” korzysta z lokalnej listy. Gdy Android nie pozwala śledzić zmian sieci, nadal można ręcznie pobrać starsze wpisy. Zmiana stanu sieci i postępu odświeżania nie powtarza wyszukiwania w całym archiwum.
- Aktualizacje z GitHuba po zmianie kanału pokazują wynik bieżącego sprawdzenia. Cofnięcie zegara nie wydłuża odłożenia banera aktualizacji.
- „Zgłoś problem” pomija także ostrzeżenia i błędy Przejazdów. Błąd odczytu uszkodzonego pliku nie dodaje treści notatek ani ulubionych do logów. Raport ogranicza długość logów i poprawnie liczy alarmy widżetów po północy oraz po cofnięciu zegara. Blokada przeglądarki lub poczty przez system nie zamyka aplikacji.
- Skróty po przytrzymaniu ikony mieszczą się w limicie telefonu. Jeśli Android przerwie zmianę ikony, po ponownym uruchomieniu aplikacja przywróci jedną ikonę na liście aplikacji. Przy dużej czcionce można przewinąć okno wyboru ikony.
- Czytnik ekranu na kafelku najbliższej lekcji po zmianie klasy lub braku lekcji nie odczytuje poprzedniej lekcji. Na Androidzie 8 i 9 nie powtarza czasu.
- Długie ogłoszenia wymagają mniej kopiowania tekstu. Głęboko zagnieżdżone fragmenty otwierają się jako tekst. Podgląd i zdjęcie pochodzą z jednego odczytu opisu RSS.
- Przy odświeżaniu aplikacja pomija ponowny zapis tych samych znaczników powiadomień. Mniej ponowień po błędach połączenia i gdy serwer prosi o odczekanie. Wynik sprawdzenia aktualizacji i jego data zapisują się razem.
- Trasa pojazdu z osobnego zapytania BUSearch, odświeżanie z ETag. Pamięć podręczna obrazków według nagłówków serwera, aktualizacja bibliotek i targetSdk 36.

## [1.1.0] - 2026-12-10 (48)

Plany nauczycieli i sal z wolnymi salami, eksport lekcji do kalendarza, skrócone lekcje z informacji szkoły, zastępstwa z klasą w uwagach, ogłoszenia bez internetu, układ na tablety i w poziomie, widżety odliczające czas także przy oszczędzaniu energii, usuwanie wszystkich danych oraz szybsze Przejazdy ze „Szkoły”. Szczegóły: [release-notes/1.1.0.md](release-notes/1.1.0.md). Zmiany od najważniejszych.

- Plany nauczycieli i sal oraz wolne sale: nowa ikona nad planem (obok notatek) otwiera „Plany szkoły” z zakładkami Nauczyciele, Sale i Wolne sale; w szczegółach lekcji sala i nauczyciel prowadzą wprost do swojego planu. Listy z wyszukiwaniem (nauczyciele po nazwisku, sale po numerze z opisem i opiekunami). Plan nauczyciela albo sali na każdy dzień tygodnia: przedmiot, oddziały z grupą („5D gr. 1”, kilka oddziałów naraz), sala albo nauczyciel, godziny, trwająca lekcja wyróżniona; dotknięcie lekcji otwiera plan jej sali (w planie nauczyciela) albo nauczyciela (w planie sali), Wstecz cofa. Po lekcjach widok otwiera się na następnym dniu. Wolne sale: wybór dnia (5 najbliższych dni nauki) i lekcji, domyślnie trwająca albo najbliższa; przy każdej sali, do której lekcji jest wolna („do 5. lekcji”, „do końca dnia”). Sala, do której zastępstwo przenosi zajęcia, liczy się jako zajęta; dzień wolny jest opisany. Plany pobierane ze strony szkoły na żądanie (osobny parser widoków nauczyciela i sali - zwykły parser planu oddziału gubił grupę po oddziale i łączył oddziały), zapisywane na dobę w pamięci podręcznej i dostępne bez internetu z datą pobrania; do wolnych sal najwyżej 6 pobrań naraz z postępem, jedna ponowna próba przy zerwanym połączeniu. Przy dużej czcionce zakładki przewijane, a godziny pod treścią. Wygląd jak w zakładce Plan: karty z numerem sali albo skrótem nauczyciela w kolorze akcentu, nauczyciele w sekcjach alfabetycznych, zaokrąglone wyszukiwanie; komórki tekstowe planu z grupą oddziału („3A_2 221 INF”) rozbierane na oddział, salę i przedmiot. Plan nauczyciela i sali: przełącznik Dzień/Tydzień jak w zakładce Plan (tydzień w tej samej siatce, w kafelku przedmiot i oddział, bez notatek), w widoku dnia podsumowanie („4 lekcje · 12:45–16:25”), okienka między lekcjami („Okienko”, „Sala wolna”); dni i tygodnie przewijane jak w planie ucznia (przeciągnięcie przy końcu listy, strzałki, dotknięcie daty wraca do dnia startowego), trwająca lekcja jak w Planie (obramowanie, „zostało X min”, pasek postępu), „Za X min” przed najbliższą lekcją, nauczyciel z inicjałem sklejonym z nazwiskiem; sala albo nauczyciel, do których prowadzi dotknięcie lekcji, w kolorze akcentu, sale bez numeru bez „s.” („Hala2”), przy sali opiekunowie. Sala otwarta z Wolnych sal pokazuje wybrany dzień z wyróżnioną lekcją. Wolne sale: bez sali do nauczania zdalnego, wybrana lekcja zawsze widoczna na liście numerów, powrót do zakładki bez ponownego wczytywania planów. Wyszukiwanie nauczycieli i sal bez polskich znaków („slezak”).
- Plany szkoły: dotknięcie lekcji w planie nauczyciela albo sali (w dniu i w tygodniu) pokazuje szczegóły jak w zakładce Plan - dzień, numer i godziny lekcji, oddziały, salę, nauczyciela i zastępstwo; sala i nauczyciel prowadzą stamtąd do swojego planu. Dawniej dotknięcie od razu przełączało na plan sali albo nauczyciela (a w tygodniu przy lekcji bez sali nic się nie działo). Zastępstwa oddziałów z planu (ten sam dzień, numer lekcji i oddział z grupą) widać przy lekcjach - karta w kolorze zastępstw, jak w zakładce Plan, z dopiskiem „Zmiana: …” - a w planie sali także zajęcia, które zastępstwo przenosi do tej sali („Zastępstwo w tej sali”). Druga linia lekcji (oddziały, sala, nauczyciel) w zwykłym kolorze, jak w Planie.
- Wolne sale od razu: wynik liczy się najpierw z zapisanych planów sal (ok. 0,3 s zamiast ok. 5 s pobierania wszystkich planów), a w tle aplikacja sprawdza, czy plany się zmieniły („Sprawdzam, czy plany sal się zmieniły…”). Niezmieniony plan nie jest pobierany ponownie: aplikacja wysyła zapytanie warunkowe (ETag), a serwer szkoły odpowiada „bez zmian” (pełne sprawdzenie wszystkich sal to ok. 560 KB mniej).
- Eksport planu do kalendarza: Plan → Udostępnij → „Eksport do kalendarza (.ics)”. Same lekcje z planu klasy z Twoimi grupami i własnymi nazwami przedmiotów - bez zastępstw i notatek. Zakres do końca tygodnia, 4 tygodnie albo do końca roku szkolnego (maturzyści - do ostatniego piątku kwietnia), przy każdym daty i liczba lekcji; opcjonalne przypomnienie 5, 10 albo 15 min przed lekcją. Pomijane są weekendy, święta, przerwy świąteczne, ferie i wakacje. Tygodnie zapisane w aplikacji idą z bazy, dalsze powtarzają ostatni zapisany tydzień. Plik można otworzyć w aplikacji kalendarza, udostępnić albo zapisać. Wydarzenie: przedmiot (przy podziale z grupą), sala, w opisie numer i godziny lekcji, nauczyciel i klasa; godziny w UTC, stały UID (klasa, dzień, numer lekcji) - ponowny import tego samego zakresu nie dubluje wydarzeń w kalendarzach, które obsługują UID. Plik zgodny z RFC 5545 (CRLF, linie łamane po 75 bajtach). Dotychczasowe udostępnianie tekstu dnia albo tygodnia jest w tym samym menu.
- Skrócone lekcje z informacji szkoły: gdy informacja pod datą na stronie zastępstw mówi jednoznacznie o skróconym rozkładzie („według skróconego rozkładu”, „lekcje skrócone”, „do 30 minut”), lekcje tego dnia dostają godziny z rozkładu zajęć skróconych szkoły (lekcje po 30 min od 7:05, jak na obrazku „rozkład zajęć skróconych” ze strony zastępstw); godziny wypisane w samej informacji (co najmniej 3 lekcje, rosnąco) mają pierwszeństwo. „Zawieszone od 9h lekcyjnej”, „odwołane od 7 lekcji”, „zajęcia do 5 lekcji” - lekcje od tego numeru się nie odbywają (bez przypomnień i odliczania, w planie przygaszone). Zaprzeczenia także w formie „nie będzie skróconych lekcji”. Godzin nie zmieniamy, gdy informacja podaje inną długość („do 20 minut”), dotyczy tylko części klas, zaprzecza („nie będą skrócone”) albo zdanie mówi o innym dniu („W piątek …” pod datą czwartku, inna data) - wtedy dzień jest tylko oznaczony albo pominięty. W planie nagłówek dnia „Skrócone lekcje” z wyjaśnieniem i przy lekcjach „skrócona · zwykle 08:55–09:40”; na stronie głównej i w szczegółach lekcji ten sam opis. Nowe godziny działają wszędzie (strona główna, widżety, przypomnienia, powiadomienie na żywo, Przejazdy); eksport do kalendarza zostaje przy zwykłych godzinach planu. Bez zmian w bazie - informacja jest stosowana przy składaniu lekcji.
- Zastępstwa z klasą w uwagach szkoły: wpis bez przypisanej klasy, w którego uwagach szkoła wymienia klasy (np. „4A - lekcja w s. 218; 2C bez zmian”), dostaje kopię dla każdej wymienionej klasy, która ma w zapisanym planie lekcję o tej godzinie. Kopia trafia do planu, na stronę główną, do widżetów i powiadomień jak zwykłe zastępstwo (cała klasa, bez grupy), z dopiskiem „Klasa podana w uwagach szkoły”. Rozpoznawane zapisy klas: „2C”, „4a”, „IV A”, „II B”; nie jest brana pod uwagę klasa, której nie ma na liście klas szkoły, ani litera po cyfrze w godzinach („8h”). Wersja bez klasy zostaje w części „Bez przypisanej klasy” dla innych klas, ale nie dubluje się z kopią dla Twojej klasy. Identyfikator kopii kończy się na `|uwagi` (bez migracji bazy); przy chwilowym braku planu klasy kopia nie powstaje.
- Możliwe zastępstwo: wpis ze strony zastępstw bez przypisanej klasy (np. zajęcia łączone, gdy szkoła podała przedmiot zamiast klasy), którego dzień, numer lekcji i nauczyciel („Za: …”, porównanie nazwiska i inicjału) zgadzają się z lekcją w Twoim planie, jest przy tej lekcji jako „Możliwe zastępstwo: …” - karta zostaje zwykła, z obramowaniem i dopiskiem w kolorze zastępstw. W szczegółach lekcji sekcja „Możliwe zastępstwo” z wyjaśnieniem, a w Zastępstwach taki wpis jest na górze części „Bez przypisanej klasy” z dopiskiem i otwiera lekcję. Tylko dla nauczyciela Twojej grupy (WF w grupach z różnymi nauczycielami); lekcja z własnym zastępstwem, także z klasą z uwag, go nie dostaje. Bez powiadomień, strony głównej i widżetów - to wskazówka, nie pewne zastępstwo.
- Widżety: czas „Do końca lekcji” / „Zostało X min” nie stoi już przy oszczędzaniu energii. Alarm odświeżenia był zwykłym alarmem bez budzenia, a Android przy oszczędzaniu energii odkładał go o rok, gdy aplikacja była chwilę bezczynna (np. ekran wygaszony w trakcie lekcji) - widżet ruszał dopiero po odświeżeniu co 30 min albo po otwarciu aplikacji. Od Androida 12 alarm „także w bezczynności” (nadal bez budzenia telefonu; limit systemu 72 takie alarmy na godzinę, co minutę to 60). Odbiornik alarmu sam planuje następny termin z danych widżetów na ekranie i od razu rysuje widżety (widoki z Glance na wszystkie rozmiary z opcji launchera), zamiast zlecać sesje Glance w WorkManagerze - te trwały ok. 45 s na każdą minutę, na baterii po ok. pół godziny wyczerpywały limit pracy w tle, a gdy sesja nie ruszyła, nie było ani nowego widoku, ani następnego alarmu. Po restarcie i zmianie czasu następny termin też od razu. Limit czasu odbiornika działa naprawdę (9 s; dawniej blok nieprzerywalny). Znalezione w zewnętrznym przeglądzie kodu i potwierdzone na emulatorze.
- Widżet Następna lekcja: wiersze „Potem: …” z kolejną lekcją (a przy notatce albo zastępstwie także czas do końca lekcji) znikały, bo Glance przyjmuje najwyżej 10 elementów w kolumnie i nadmiar obcina („Truncated Column container from 12 to 10 elements” w logu). Lekcja, czas i kolejna lekcja są teraz w osobnych kolumnach.
- Widżet Przejazdy: na wysokim widżecie szósty kurs był ucinany (Glance przyjmuje najwyżej 10 elementów w kolumnie, a 6 kursów z liniami między nimi to 11). Linia i kurs są teraz razem.
- Usuń wszystkie dane (Ustawienia → Dane): aplikacja jak po instalacji - znikają klasa i grupy, notatki, ulubione, przystanki, wygląd, wszystkie ustawienia i zapisane dane szkolne. Przed tym aplikacja usuwa token pushy (wersja z GitHuba), anuluje zadania w tle i zdejmuje powiadomienia, potem system czyści dane i zamyka aplikację; po ponownym otwarciu zaczyna się od wyboru klasy, a zgody (np. na powiadomienia) trzeba dać od nowa. Potwierdzenie z listą tego, co zniknie; gdy system odmówi - wskazówka, jak wyczyścić dane w ustawieniach telefonu. Kafelek „Dane” w Ustawieniach opisuje obie opcje.
- Ogłoszenia bez internetu: pełna lista zapisanych ogłoszeń zamiast samych ulubionych, z informacją „Brak internetu - pokazuję ogłoszenia zapisane na telefonie”. Przy ogłoszeniach z zapisaną pełną treścią (otwierane wcześniej i ulubione) dopisek „Dostępne offline”; pozostałe otwierają się ze skrótem.
- Tablet i ekran w poziomie: przy oknie od 600 dp szerokości w poziomie (telefon obrócony) albo od 840 dp (tablet) pasek boczny zamiast dolnego - dolny zabierał w poziomie ok. 1/4 wysokości. W pasku bocznym wszystkie zakładki (także z „Więcej”), lista przewija się przy niskim oknie; zmiana kolejności przeciąganiem zostaje na dolnym pasku w pionie. Treść ekranów i okno „Plany szkoły” mają najwyżej 840 dp szerokości, wyśrodkowane - dawniej karty rozciągały się na całą szerokość tabletu.
- Plany szkoły płynniej: okno planów jest warstwą w oknie aplikacji zamiast osobnego okna dialogowego, a zakryta treść pod nim nie jest rysowana. W pomiarach na emulatorze czas pracy wątku interfejsu na klatkę przy przewijaniu listy nauczycieli spadł z ok. 28 do ok. 17 ms (mediana). Szczegóły lekcji z zakładki Plan, z których przeszło się do planu sali albo nauczyciela, wracają po zamknięciu planów.
- Przejazdy, tryb „Szkoła”: mniej zapytań do planera. Dawniej każde sprawdzenie pytało wszystkie stanowiska do 1 km od szkoły (ok. 50, często po 2 zapytania), a wiedza, z których są kursy, żyła godzinę w pamięci. Teraz po pełnym sprawdzeniu aplikacja pamięta w pliku (`transit_platforms.json`), z których stanowisk był kurs do danego celu i jakimi liniami. Przez tydzień o podobnej porze dnia (±3 h) pyta tylko stanowiska do 500 m od szkoły i te z kursem, a dalsze stanowisko z samymi liniami, które są już na bliższym, pomija (ten sam pojazd przejeżdża bliżej). Gdy takie skrócone sprawdzenie nic nie znajdzie, od razu dochodzą pozostałe stanowiska. Na emulatorze do Dworca Głównego: 10 zapytań zamiast 55. Pełne sprawdzenie raz na tydzień dla danej pory dnia, kursy sprzed 2 tygodni się nie liczą.
- Przejazdy bez internetu: komunikat „Nie udało się sprawdzić połączeń … Wyświetlam zapisane wyniki” po ok. 2 s zamiast ok. 20 s. W trybie „Szkoła” każde z kilkudziesięciu stanowisk czekało ok. 1,5 s na ten sam błąd (nazwa serwera nie do znalezienia), a dopiero po wszystkich pojawiał się komunikat. Po pierwszym `UnknownHostException` pozostałe stanowiska kończą się błędem bez zapytania; dotyczy też karty na stronie głównej i widżetu.
- Wolne sale: gdy od ostatniego sprawdzenia nie było nowego eksportu planu szkoły (data zmiany listy planów, jedno zapytanie HEAD), plany sal są uznawane za aktualne bez 72 zapytań - eksport zapisuje listę razem ze wszystkimi planami. Raz w tygodniu plany i tak są sprawdzane pojedynczo. Brak sieci już przy liście kończy sprawdzanie od razu (na emulatorze bez DNS dawniej ok. 65 s „Sprawdzam…”).
- Wolne sale przy sieci, która nie odpowiada: po pierwszych przekroczeniach czasu pozostałe sale bez zapytań (dawniej 72 sale × 2 próby po 15 s, ok. 6 min postępu); ponowna próba tylko po zerwanym ponownie użytym połączeniu. Plan nauczyciela albo sali pokazuje od razu zapisaną kopię (choćby sprzed tygodnia), a nowy plan sprawdza w tle - dawniej przy słabej sieci do 30 s ładowania.
- Wolne sale: zastępstwo, które przenosi zajęcia do sali na późniejszą lekcję, kończy „wolna do” przed tą lekcją (dawniej liczył się tylko plan sali). Po północy wybrana jest trwająca albo najbliższa lekcja, a nie wczorajsza.
- Wolne sale: aplikacja otwarta przez północ nie zostaje przy wczorajszej liście dni („Dziś” wskazywało poprzedni dzień).
- Plany nauczycieli i sal przy zmianie strony szkoły: parser sprawdza układ (5 dni, godziny lekcji, co najmniej jeden wiersz) i nie pokazuje planu w nieznanym układzie; zamiast tego komunikat „Strona szkoły z planami nauczycieli i sal zmieniła wygląd. Poprawka pojawi się w aktualizacji aplikacji.” Zapisana wcześniej kopia zostaje z dopiskiem „Strona szkoły zmieniła wygląd - zapisany plan” (dawniej wyglądało to jak brak internetu), a wolne sale piszą, że wynik może być niepełny. Testy na zapisanych prawdziwych stronach planów nauczycieli i sal.
- Skrócone lekcje z informacji szkoły: zaprzeczenie w zdaniu o innym dniu („W piątek lekcje nie będą skrócone” pod datą czwartku) nie kasuje skrócenia; godzina („od 9.40”, „do 10.35”) nie jest brana za numer lekcji; „dla wszystkich klas” nie oznacza części klas.
- Zastępstwa z klasą w uwagach szkoły: klasa z dopiskiem „bez zmian” („2C bez zmian”, „bez zmian dla 2C”, „zgodnie z planem”) nie dostaje kopii zastępstwa - nic się dla niej nie zmienia.
- Informacja szkoły bez samych znaczników publikacji: linia zaczynająca się od „Publikacja”, „Opublikowano”, „Aktualizacja” albo „Zaktualizowano” (także z literówką), w której dalej są tylko dni tygodnia, daty, godziny i słowa pomocnicze („godz.”, „g.”, „dn.”), nie jest treścią - także nowe zapisy, np. „Publikacja, Czwartek” bez godziny. Dawniej ścisły wzorzec przepuszczał kolejne warianty, a taka linia bywała jedyną treścią karty i powiadomienia „Informacja szkoły”. Sprawdzone na wszystkich 85 wariantach z archiwum stron zastępstw; „Aktualizacja planu: od 14:00 lekcje skrócone” zostaje treścią. To samo w watcherze pushy.
- Informacja szkoły bez powtórnych powiadomień po poprawce samego zapisu: zmiana wielkości liter, odstępów albo podziału linii („Uwaga:” w osobnej linii, potem „UWAGA: …” w jednej, 08.12.2026) nie jest nową informacją - w aplikacji i w watcherze (identyfikator ze skrótu treści bez tych różnic; dawny identyfikator nadal liczy się jako wysłany, więc po zmianie nic nie wraca).
- Informacja szkoły: godzina publikacji z przecinkiem po słowie kluczowym („Publikacja, pon. godz. 16:35”) nie była rozpoznawana i trafiała jako jedyna treść karty „Informacja szkoły · jutro” na stronie głównej i w Zastępstwach (a przy włączonych powiadomieniach - do powiadomienia). Wyrażenie dopuszcza teraz dwukropek, przecinek albo średnik („Publikacja; środa 21.41”, 9.12.2026); ta sama poprawka w watcherze pushy.
- Zgłoś problem: raport zawiera diagnostykę widżetów - ile widżetów jest na ekranie, kiedy zaplanowano i kiedy przyszedł ostatni alarm odświeżenia (spóźnienie, liczba alarmów dziś, dokładny czy przybliżony), ostatnie odświeżenie i ewentualny błąd konkretnego widżetu, co ostatnio pokazały widżety planu (np. „lekcja 3 trwa, Do końca lekcji: 2 h 10 min”) oraz jak system traktuje aplikację w tle (grupa czuwania, ograniczenie pracy w tle, oszczędzanie energii). Pozwala rozróżnić, czy przy „czas na widżecie się nie zmienia” nie przychodzi alarm, czy widżet się nie przerysowuje. Bez danych osobowych.
- Zgłoś problem, widżety: historia ostatnich 12 zdarzeń (zaplanowany alarm, alarm ze spóźnieniem, narysowanie) ze stanem zasilania w tej chwili (oszczędzanie energii, Doze, wygaszony ekran), liczba alarmów w ostatniej godzinie, ostatnie przyczyny zakończenia procesu aplikacji (Android 11+, np. zatrzymanie przez użytkownika albo nakładkę producenta) i grupa czuwania „bez ograniczeń”. Dawniej stan oszczędzania był tylko z chwili wysłania raportu.
- Zgłoś problem: raport zawiera też czasy wczytania planów nauczycieli i sal (np. ile trwało pokazanie wolnych sal).
- Usuń wszystkie dane: gdy system odmówi wyczyszczenia, synchronizacja w tle, pushe, przypomnienia notatek i widżety wracają od razu (dawniej dopiero po ponownym uruchomieniu aplikacji).
- Eksport do kalendarza „do końca roku szkolnego” na Androidzie 8-11 po przejrzeniu wielu tygodni planu: grupy lekcji pobierane partiami po 500 (SQLite przyjmuje tam najwyżej 999 parametrów i zapytanie kończyło się błędem, a eksport wyglądał jak bez planu).
- Przejazdy przy dużej czcionce (od 150%): karta kursu układa się w kolumnie - cel na całą szerokość, pod nim „za X min” z opóźnieniem i godziną, a przystanek odjazdu w osobnym wierszu (do 2 linii). Dawniej przy 200% z przystanku odjazdu zostawało „Odja…”, a cel łamał się w środku słowa.
- Plan dnia przy dużej czcionce (od 150%): godziny pod przedmiotem zamiast w kolumnie po prawej, przedmiot oraz sala i nauczyciel do 2 linii na całą szerokość karty, inicjał imienia sklejony z nazwiskiem. Dawniej przy 200% z nauczyciela zostawało „M. K…”. Przy zwykłej czcionce bez zmian.
- Plany szkoły przy dużej czcionce: kolumna z numerem sali albo skrótem nauczyciela rośnie z czcionką, więc przy salach trzycyfrowych nazwy nie są przesunięte względem pozostałych.
- Dostępność (przegląd skanerem na wszystkich głównych ekranach): przyciemnione tło panelu „Więcej” ma nazwę dla TalkBack („Zamknij panel Więcej”; dawniej przycisk bez nazwy), strzałki poprzedni/następny dzień i tydzień w planie mają standardowe 48 dp (dawniej 40 dp), odnośniki do BUSearch i OpenStreetMap w Przejazdach - minimalny obszar dotyku 48 dp.
- Dokumentacja: README, INSTRUKCJA i opis w F-Droid uporządkowane od najbardziej przydatnych funkcji - na początku powiadomienia o zastępstwach i plan z zastępstwami; sekcja Powiadomienia w INSTRUKCJI zaraz po pierwszym uruchomieniu.
- Porządki w kodzie bez zmiany działania: pełne nazwy klas i funkcji zamienione na importy (ok. 1250 miejsc, nazwy z aplikacji i z bibliotek Androida, Javy i Kotlina; zostały tylko tam, gdzie dwie klasy mają tę samą nazwę, np. `DayOfWeek` aplikacji i `java.time`), okno planów szkoły podzielone na pięć plików, a ekran planu na trzy. Testy w jednym pliku z kilkoma klasami wywracały lint - rozdzielone. Lint: przykładowe teksty w podglądach widżetów opisane jako celowe, osmdroid i qrcodegen w katalogu wersji, ikony adaptacyjne bez zbędnego folderu `-v26` (79 ostrzeżeń lintu zamiast 128; zostały głównie nowsze wersje bibliotek).
- Porządki po ostrzeżeniach kompilatora i lintu: `Locale.forLanguageTag("pl-PL")` zamiast przestarzałego konstruktora `Locale`, brakujące `@OptIn` przy `flatMapLatest`, zbędny warunek w planie dnia, opisane wyciszenie `notifyAppWidgetViewDataChanged` na funkcji (lista widżetu na Androidzie 17; adnotacja na samym wyrażeniu wywracała analizę lintu), parametr `modifier` w Compose zgodnie z konwencją (domyślnie `Modifier`, pierwszy z opcjonalnych).
- Testy Przejazdów: ustawienia zapisywane przed utworzeniem ViewModelu - na wolnym runnerze CI zapis po utworzeniu bywał niewidoczny w stanie przez 20 s i test kończył się błędem. Tak samo test kierunku przy symulowanym czasie czeka na przeliczony stan zamiast czytać go od razu.

## [1.0.5] - 2026-11-26 (45)

Zastępstwa bez przypisanej klasy, informacja szkoły zawsze w całości, kolor zastępstw do wyboru, działający widżet Plan dnia na Androidzie 17, czas w widżetach co do minuty oraz poprawki widżetów i Przejazdów. Szczegóły: [release-notes/1.0.5.md](release-notes/1.0.5.md). Zmiany od najważniejszych.

- Zastępstwa bez przypisanej klasy: wpisy zajęć łączonych, przy których szkoła podaje przedmiot zamiast klasy (np. „Wychowanie fizyczne - Zajęcia Świetlicowe”), a których nie da się przypisać żadnej klasie z zapisanego planu, dawniej przepadały. Teraz są zapisywane bez klasy (`classShortName` pusty, przedmiot ze strony w `originalSubject`) i pokazywane w zakładce Zastępstwa w części „Bez przypisanej klasy” pod zastępstwami klasy, do końca swojej lekcji. Nie trafiają do planu, na stronę główną ani do widżetów i nie otwierają lekcji. Powiadomienia o nich osobnym przełącznikiem w Ustawieniach → Powiadomienia (domyślnie wyłączone, klucz `notif_unassigned`); w tytule „(bez klasy)”, bez przycisku „Pokaż w planie”. Gdy wpis da się później przypisać (np. plan pobrał się po zastępstwach), wersja bez klasy znika; przy chwilowym braku planu wcześniej przypisany wpis zostaje bez drugiej kopii bez klasy. W wersji z GitHuba watcher wysyła takie wpisy pushem (pusta klasa, `unassigned` = `1`), a aplikacja sprawdza wtedy stronę - zajęcia łączone przypisane z planu do Twojej klasy i zastępstwa bez klasy przychodzą w kilka minut zamiast przy okresowym sprawdzeniu. Dawniej watcher je pomijał; starsze wersje aplikacji ignorują wpis bez klasy.
- Informacja szkoły (strona główna, Zastępstwa, Ogłoszenia) zawsze w całości, razem z obrazkami - bez zwijania do 2-3 linii i przycisku „Pokaż więcej”. Ważne szczegóły (np. godziny skróconych lekcji) bywały w ukrytej części.
- Wygląd: kolor zastępstw do wyboru (Ustawienia → Wygląd → Zastępstwa) - domyślny pomarańczowy (przy kolorach z tapety kolor z tapety), różowy, fioletowy, niebieski, turkusowy, zielony albo własny z próbnika (odcień i nasycenie, odcienie trybu jasnego i ciemnego liczone jak przy własnym akcencie). Podgląd przykładowego zastępstwa w bieżącym kolorze; kółka w odcieniach bieżącego motywu. Kolor obejmuje plan, stronę główną, zakładkę Zastępstwa i widżety (motyw: `tertiary`, widżety: rola `substitution`), także przy kolorach z tapety. Zapisany razem z akcentem (`AccentSetting.substitution`, `substitutionCustom`). Bez czerwieni - ta jest tylko dla błędów.
- Widżet Plan dnia na Androidzie 17 (np. Xiaomi z HyperOS) pokazywał sam nagłówek bez lekcji, choć dane były. Na Androidzie 17+ widżet jest bez Glance (`DayPlanClassic`): zwykłe `RemoteViews` z listą z `RemoteViewsService` (`DayPlanListService`), którą launcher pobiera sam z usługi aplikacji - lista przewija się palcem, a wygląd, dotknięcia (lekcja, nagłówek, „za Tobą · Pokaż”) i odświeżanie są te same. Lista z usługi osadzona w widżecie Glance nie działa (launcher: „setRemoteAdapter can only be used for AppWidgets”), stąd cały widżet bez Glance. Każde zdarzenie widżetu poza usunięciem (także zmiana języka telefonu i odtworzenie z kopii) rysuje wersja bez Glance - inaczej Glance mógłby nadpisać ją swoją pustą listą. Chwilowy błąd odczytu zostawia ostatni plan („Błąd odczytu · zapisany plan”). Tło widżetu i podświetlonej lekcji to obrazek z `setColorFilter` i `setImageAlpha`: tint tła widoku (`setBackgroundTintList`) launcher Xiaomi pomijał - widżet był biały mimo trybu ciemnego i nie reagował na przezroczystość. Kolory trybu jasnego i ciemnego z dwóch zapamiętanych kontekstów konfiguracji (zamiast dwóch nowych `createConfigurationContext` przy każdym kolorze, ok. 100 na odświeżenie co minutę). Na Androidzie 16 i starszych bez zmian (Glance, biblioteka 1.1.0 -> 1.2.0). Sprawdzone na emulatorze z wymuszoną wersją bez Glance (`widget_dev`): tryb jasny i ciemny niezależnie od systemu, przezroczystość, przewijanie.
- Widżety: „Zostało X min”, „Za X min” i „Do końca lekcji” były spóźnione nawet o minutę względem powiadomienia na żywo. Odświeżenie szło „teraz + 1 min” od chwili rysowania, a liczba minut zmienia się z pełną minutą; do tego alarm odświeżenia nie mógł być wcześniej niż za minutę. Teraz odświeżenie na pełną minutę (`nextFullMinute`), alarm najwcześniej za kilka sekund.
- Widżety po restarcie telefonu: zamiast jasnego prostokąta z kółkiem ładowania (domyślny układ Glance, także w ciemnym motywie) - tło widżetu w kolorze motywu z logo eLektronu, a treść od razu po starcie: aplikacja rysuje widżety sama przy `BOOT_COMPLETED` (`WidgetUpdater.drawNow`), bez czekania na WorkManagera, którego zadania tuż po starcie systemu bywają długo odkładane (np. Pixel z GrapheneOS).
- Przejazdy: spóźniony kurs znikał z listy, gdy zostały 1-2 minuty do przyjazdu - w chwili odjazdu według rozkładu. Wypadał przy dociąganiu kolejnych kursów, przy nowym sprawdzeniu (planer szuka od teraz) i gdy tablica przystanku przestawała go pokazywać tuż przed przyjazdem. Teraz zostaje do faktycznego odjazdu według danych na żywo.
- Komunikat o weryfikacji twórców Androida: od 16 grudnia 2026 (16 dni przed 1 stycznia 2027) przy pierwszym otwarciu aplikacji jednorazowe okno o tym, że Google od 2027 roku stopniowo wymaga rejestracji twórców aplikacji instalowanych spoza Sklepu Play, że twórca eLektronu nie zamierza się do tego stosować (wolne oprogramowanie z publicznym kodem, dane osobowe twórcy, decyzja jednej firmy o tym, co można zainstalować), co to znaczy dla użytkownika (dodatkowe kroki przy instalacji i aktualizacjach, gdy wymóg obejmie Polskę) i odnośnik do keepandroidopen.org. Pokazywane po „Co nowego” i przewodniku, przed prośbą o powiadomienia; data według zegara aplikacji, więc działa też z symulowanym czasem. Tryb dewelopera: „Podgląd komunikatu o Androidzie” i „Symuluj komunikat o Androidzie” (okno przy następnym otwarciu aplikacji). Zapis w `SharedPreferences` `open_android_notice`.
- Przejazdy: przystanek przy szkole trzeba wybrać samemu - nowa instalacja nie zaczyna już od „Szkoła” (wszystkie przystanki w promieniu 1 km, kilkadziesiąt zapytań do planera przy każdym sprawdzeniu). Bez wyboru zakładka, karta na stronie głównej i widżet proszą o wybór i niczego nie pobierają; „Szkoła” zostaje jedną z opcji. Dotychczasowi użytkownicy z ustawionym przystankiem mają „Szkoła” jak dotąd (`TransitPreferences.schoolStopChosen`, klucz `school_stop_chosen` zapisywany przy nowej instalacji).
- Zastępstwa: dzień z informacją szkoły pisał „Brak zastępstw dla Twojej klasy” także wtedy, gdy dzisiejsze zastępstwa były, ale już minęły (po ich lekcjach znikają z zakładki). Teraz „Dzisiejsze zastępstwa już minęły. Są w planie lekcji.”, a gdy zmiany dotyczą tylko innych grup klasy - „Brak zastępstw dla Twoich grup”.
- Nieobsadzony etat z planu VULCAN („techniczny Vacat tech”, „I.Vacat”) jest pokazywany jako „wakat” - w zastępstwach, planie, szczegółach lekcji, powiadomieniach, widżetach i udostępnianiu. Identyfikatory zastępstw bez zmian (bez ponownych powiadomień).
- Powiadomienia push (wersja z GitHuba): po zmianie tokenu FCM (np. przywrócenie kopii zapasowej, odświeżenie przez Google) aplikacja od razu odnawia subskrypcje tematów (`onNewToken`). Dawniej dopiero przy następnym starcie aplikacji, a proces potrafi żyć tygodniami - do tego czasu telefon nie dostawał pushy.
- Widżet Plan dnia jest pierwszy na liście widżetów: w Ustawieniach → Widżety → Dodaj na ekran główny, w kolejności odbiorników w manifeście (lista widżetów launchera) i w opisach.
- Przejazdy pobierają mniej danych: binarna wersja API BUSearch (Protobuf, `/v2/app`) zamiast JSON - z kompresją o ok. 20-45% mniej. Własny mały dekoder (`BusearchProto`) bez nowych bibliotek i bez `protoc`, więc budowanie F-Droid się nie zmienia; wysyłane dane są te same. Tablice odjazdów (opóźnienia na żywo) idą raz zamiast po kilka razy w sekundę przy wczytywaniu: tablica młodsza niż 20 s jest używana ponownie, a trwające pobranie nie jest przerywane przy zmianie listy kursów - kolejne sprawdzenie czeka na to samo pobranie. Anulowane pobranie (zmiana celu) nie kończy pętli odświeżania opóźnień.
- Widżety Plan dnia i Zastępstwa: szersza kolumna numeru lekcji (26 dp) - dwucyfrowy numer („12”) stykał się z nazwą przedmiotu.
- Porządki: usunięte sprawdzenia wersji Androida starszej niż 8.0 (minimalna wersja aplikacji), stan liczbowy bez opakowywania (`mutableIntStateOf`), obrazki dekoracyjne w podglądach widżetów pomijane przez TalkBack.
- Dokumentacja: README - oficjalne źródła aplikacji (wydania na GitHubie i F-Droid), odcisk SHA-256 certyfikatu wersji z GitHuba do sprawdzenia pliku APK pobranego z innej strony i weryfikacja twórców aplikacji przez Google. INSTRUKCJA - przewijanie widżetu Plan dnia, widżet po restarcie telefonu, spóźnione kursy, zastępstwa bez przypisanej klasy, wybór przystanku przy szkole i „wakat”. PRYWATNOSC - obrazki informacji szkoły pobierane przy wyświetleniu karty, odnośniki. DEWELOPER - binarne API BUSearch, widżety po restarcie (`drawNow`), listy w widżetach, push wpisów bez klasy i łączenie changelogów przy wydaniu. Opis w F-Droid - aktualne Przejazdy, kolor zastępstw i zastępstwa bez klasy. Nowe zrzuty ekranu: w README te same 8 ekranów w ramce telefonu, w F-Droid 12 bez ramki (także tydzień, szczegóły lekcji z notatką, mapa pojazdu i wygląd); skrypt ramki `docs/screenshots/ramka.py`.
- Push watcher: wpisy bez klasy (wyżej), działający link do konfiguracji pushy (dawny `PORADNIK_PUSH.md` jest teraz w DEWELOPER.md), nowsze biblioteki (requests 2.34.2, beautifulsoup4 4.15.0, lxml 6.1.3, google-auth 2.63.1) - na 70 stronach z archiwum (1627 wpisów) te same identyfikatory co przed zmianą.

## [1.0.4] - 2026-11-14 (41)

Przejazdy z pozycją pojazdu na żywo, przewodnik po aplikacji, przycisk „Więcej”, polecanie kodem QR, kolejna lekcja na stronie głównej, samodzielnie odświeżany widżet Przejazdy i poprawki po przeglądzie kodu i stron szkoły. Szczegóły: [release-notes/1.0.4.md](release-notes/1.0.4.md). Zmiany od najważniejszych.

- Przejazdy: dotknięcie kursu pokazuje, gdzie jest teraz autobus albo tramwaj - pełnoekranowa mapa (przesuwanie i przybliżanie nie zamyka okna) z pojazdem (plakietka z ikoną autobusu/tramwaju, numerem linii i strzałką kierunku), trasą kursu po ulicach i torach (przejechana część przygaszona) i Twoim przystankiem (pinezka z nazwą), nad nią „Do Twojego przystanku: 3 przystanki · ok. 4 min”. Dane z BUSearch: pozycja i przystanki (`/vehicles/{id}`, `/vehicles/{id}/etas`, identyfikator pojazdu z tablicy odjazdów) co 10 s tylko przy otwartym oknie, przebieg trasy raz z planera (`shape` dla kursu od pierwszego do ostatniego przystanku o jego godzinie z rozkładu; bez niego - odcinki między przystankami). Gdy BUSearch jeszcze nie śledzi kursu - informacja zamiast mapy.
- Mapa pojazdu: na telefonach z wycięciem w ekranie okno zaczynało się pod paskiem stanu, a miało wysokość całego ekranu, więc dół wychodził poza ekran; dół mapy nie wchodzi też pod pasek gestów (wcięcie z okna aplikacji), a parametry okna nie są ustawiane od nowa przy każdym odświeżeniu pozycji (`EdgeToEdgeDialogWindow`). Zamiast „Do Twojego przystanku (…)” - „Do przystanku …”: w drodze ze szkoły to przystanek przy szkole, a nie Twój przystanek przy domu.
- Mapa pojazdu: pozycja nie jest pobierana, gdy aplikacja jest w tle albo ekran jest wygaszony (dawniej co 10 s, dopóki system nie zamknął aplikacji); po powrocie odświeżanie wraca. Obrót ekranu i zmiana motywu nie zamykają już okna.
- Przewodnik po aplikacji na prawdziwych ekranach: przyciemnienie z wycięciem wokół wskazanego elementu (ikony paska w kole, z delikatną falą) i dymek w kolorze akcentu ze strzałką. Sam przechodzi po zakładkach: Start, Plan (dzień/tydzień, notatka przez przytrzymanie lekcji, Moje notatki), Zastępstwa, panel „Więcej”, Przejazdy (przystanek) i Ustawienia (klasa i grupy, powiadomienia, wygląd, widżety, O aplikacji). Wycięcie i dymek nie znikają między krokami: przechodzą do nowego elementu i jadą razem z nim, gdy zakładka albo lista się przesuwa. „Pomiń” albo Wstecz kończą. Po pierwszym uruchomieniu (po wyborze klasy i grup, przed prośbą o powiadomienia) i w Ustawieniach → O aplikacji (`TourState`, `tourTarget`, `TourOverlay`).
- Dolny pasek: przycisk „Więcej” (Ustawienia → Pasek nawigacji; przy nowej instalacji włączony, po aktualizacji do włączenia). Po włączeniu staje na prawym końcu paska z Przejazdami, Ogłoszeniami i Ustawieniami w rozwijanym panelu nad paskiem (wyśrodkowana siatka jak folder na Androidzie). Ikony w panelu przeciąga się jak na pasku (te same animacje); ikonę z paska można upuścić na środek „Więcej” (po chwili panel się otwiera i można ją wstawić w wybrane miejsce), a ikonę z panelu wyciągnąć na pasek. Sam „Więcej” też można przesuwać. Przesuwanie stron palcem idzie w kolejności paska, z zawartością panelu w miejscu „Więcej”. Wyłączenie przywraca ikony z panelu na pasek. TalkBack: akcje „Przenieś do Więcej” i „Przenieś na pasek” (`MoreMenu`, `DockState`).
- Nowe instalacje: Przejazdy (zakładka i karta na stronie głównej) i przycisk „Więcej” włączone od razu (`TransitPreferencesRepository.applyNewInstallDefaults`). Przy aktualizacji nic się nie zmienia - pasek i ustawienia zostają jak były. Bez wybranego przystanku Przejazdy nadal nie łączą się z BUSearch.
- Ustawienia → O aplikacji → „Poleć aplikację”: kod QR z logo aplikacji (bez tła) w środku (link do repozytorium na GitHubie, poziom korekcji H) i przycisk „Udostępnij” z linkiem. Kod tworzy biblioteka QR Code generator (Project Nayuki, MIT; NOTICE).
- Strona główna: opcja „Kolejna lekcja” (Ustawienia → Strona główna, domyślnie wyłączona) - pod najbliższą lekcją karta „Potem” w zwykłym kolorze kart z kolejną odbywającą się lekcją tego dnia (bez okienek i zwolnień, przy zastępstwie z tym, co się zmienia).
- Widżet Przejazdy pobiera kursy sam, bez dotykania: w ciągu dnia (6:00-21:00) i w porze dojazdu, gdy zapisany wynik jest nieaktualny - w porze dojazdu najwyżej co 5 minut, poza nią najwyżej co 15 minut. Zamiast „Dotknij, aby sprawdzić połączenia” - „Sprawdzam połączenia…”, a po błędzie „Nie udało się sprawdzić połączeń. Dotknij, aby spróbować ponownie.” Polityka prywatności i README zaktualizowane.
- Widżet Przejazdy: gdy zapisany wynik nie ma już nadchodzących kursów, widżet pisze „Brak nadchodzących połączeń”, a nie „Sprawdzam połączenia…”, choć nic nie było pobierane.
- Widżet Przejazdy: nowy wygląd - spokojna lista kursów rozłożona na całą wysokość (bez pustego miejsca na dole), cienkie linie między kursami, znaczki linii jak w aplikacji, okrągły przycisk odświeżania. Pod przystankiem „przyjazd 15:02” (ze szkoły) albo „przyjazd 07:40 · zapas 15 min” (do szkoły); ze szkoły przy jednym wybranym przystanku - kierunek pojazdu ze strzałką zamiast powtarzanej nazwy przystanku. Kursy najwyżej 3 godziny naprzód. Domyślny rozmiar 4×3.
- Podgląd widżetu Przejazdy w oknie dodawania: trzy kursy rozłożone na całą wysokość z liniami między nimi, jak w prawdziwym widżecie (dawniej dwa kursy i puste miejsce). Podglądy z przykładową klasą 2A.
- Ustawienia → Widżety: „Dodaj na ekran główny” - systemowe okno dodania widżetu jednym dotknięciem (Następna lekcja, Plan dnia, Zastępstwa, Przejazdy), zamiast szukania eLektronu na liście widżetów.
- Powiadomienie na żywo na telefonach Xiaomi, Redmi i POCO (HyperOS): czas na wyspie jako krótki tekst (`shortCriticalText`, np. „12 min”), jak na realme/OPPO/OnePlus. Powiadomienie było promowane (Live Update), ale wyspa nie pokazywała chronometru.
- Nowy adres kontaktowy: elektron@tuta.com (Zgłoś problem, Ustawienia → O aplikacji, README, polityka prywatności). Dawny adres kontakt.elektron@pm.me przestaje działać.
- Zastępstwa: zwolnienie części klasy bez numeru grupy („dot. uczęszczających na religię, reszta zwolniona do domu”, „pozostali uczniowie…”) nie odwołuje lekcji wszystkim. Kto ma zostać, dostaje przypomnienie, powiadomienie na żywo i powrót w Przejazdach jak zwykle.
- Zastępstwa: wpis z pustym opisem („4 B(1) -” przy złączeniu grup) jest odczytywany (`DESC_RE` z `(.*)`). Dawniej przepadał, a cały dzień był oznaczany jako niepełny, więc odwołane tego dnia wpisy nie znikały. To samo w watcherze, żeby identyfikatory się zgadzały.
- Lista klas: plik bez nauczycieli albo sal (ucięty w trakcie eksportu na serwerze szkoły) nie usuwa brakujących klas i nie odznacza wybranej klasy razem z planem; synchronizacja listy kończy się wtedy błędem i ponawia się później. Pierwsza lista (wybór klasy) działa jak dotąd.
- Lista klas: plik urwany w połowie nauczycieli albo sal nie usuwa ich z aplikacji (nazwiska w planie nie zamieniają się w skróty) - nauczyciele i sale znikają tylko z pełnej listy, która nie skurczyła się o ponad połowę.
- Klasy piąte (maturalne): po ostatnim piątku kwietnia lekcje z planu nie liczą się jako odbywające się - bez przypomnień, powiadomienia na żywo, „następnej lekcji” i powrotu w Przejazdach do końca roku szkolnego (`SchoolCalendar.classFinished`).
- Otwarcie aplikacji pobiera zastępstwa zawsze (najwyżej raz na 2 minuty), także nocą i w dni bez lekcji. Dawniej w tle obowiązujące rzadsze sprawdzanie (45 min, w nocy 2,5 h) dotyczyło też otwarcia aplikacji.
- Przejazdy: odświeżanie przeciągnięciem listy w dół, jak w innych zakładkach (bez przycisku na pasku). „Pokaż więcej” jak w Ogłoszeniach (przycisk na środku, w trakcie kółko „Wczytuję kolejne kursy…”); kolejne kursy także wyraźnym przeciągnięciem w górę na końcu listy (wyższy próg niż dawniej), bez samoczynnego wczytywania przy przewijaniu.
- Przejazdy: bez „Wyjdź o…”, „Wyjdź teraz”, „Pospiesz się” i dopisków o dojściu na karcie (także na stronie głównej i w widżecie). Dojście ze szkoły do przystanku jest szacowane na telefonie z odległości - aplikacja nie łączy się już z planerem tras pieszych FOSSGIS (routing.openstreetmap.de); polityka prywatności i README bez niego.
- Przejazdy, wybór przystanku: przytrzymanie przystanku w „Ostatnich” usuwa go z listy; przy szkole „Szkoła” (wszystkie przystanki najbliżej szkoły) jako pierwszy przystanek na liście, z dopiskiem „wybrane”, zamiast osobnego przycisku „Szkoła - najbliższe przystanki”; sekcja nazywa się „Najbliżej szkoły”, bez opisu na górze.
- Przejazdy: „Odjazd: przystanek” na karcie tylko ze szkoły przy „Szkoła” (kursy z różnych przystanków) - przy jednym wybranym przystanku i w drodze do szkoły to było powtórzenie.
- Przejazdy: krócej i bez zbędnych napisów - czas do odjazdu „za 1 h 17 min” zamiast „za 1 godz. 17 min” (nazwa przystanku nie łamała się wtedy na dwie linie), bez „Wybrane ręcznie. Automatycznie: …” pod kierunkiem i bez podpowiedzi „Wybierz swój przystanek (np. przy domu)…”.
- Przejazdy: źródła danych („Połączenia i opóźnienia na żywo: BUSearch (Szymon Czaja)”, „Mapa: © OpenStreetMap”) przy dolnej krawędzi - widoczne na końcu listy, pod „Pokaż więcej”, a przy krótkiej liście na dole ekranu.
- Przejazdy: zapisany przystanek z numerem słupka i jednym stanowiskiem (np. „Nazwa #1”, zapis sprzed API v2) dostaje nazwę z katalogu bez numeru.
- Ustawienia → Przejazdy: przy „Więcej” opis zakładki „W panelu „Więcej”” zamiast „Na dolnym pasku”. Karta dojazdu na stronie głównej: „Sprawdzono …” przygaszone i z wcięciem jak w zakładce Przejazdy (dawniej jasny tekst przy krawędzi).
- Strona główna: po dzisiejszych lekcjach także jutrzejszy dzień wolny („Jutro wolne · Święto Niepodległości”); następna lekcja za więcej niż tydzień ma datę („Poniedziałek 15.02”), także w widżetach.
- Szczegóły lekcji: przy zajęciach łączonych z inną klasą (np. WF) opis „łączona z 1H” trafia do pola „Grupa” („Grupa 2, łączona z 1H”), a nie pod etykietę „Nauczyciel” - strona szkoły nie podaje przy nich nauczyciela.
- Moje notatki: przedmiot bez sufiksów grup ze strony szkoły i bez powtórzeń („j.angielski” zamiast „j.angielski-1/2 / j.angielski-2/2”), z własną nazwą przedmiotu; tak samo w ostrzeżeniu o zmianie planu i w przypomnieniu o notatce.
- Okno notatki do lekcji wskazywało nieistniejące „Ustawienia → Notatki do lekcji”; teraz „Przypomnienia o notatkach włączysz w Ustawieniach → Powiadomienia”.
- Widżet Następna lekcja: szczegóły lekcji otwiera też duży numer lekcji, nie tylko jej nazwa.
- Plan: „Nauczyciel nieobecny” ze strony planu w kolorze zastępstw zamiast czerwieni zarezerwowanej dla błędów.
- Informacje szkoły: znacznik publikacji z literówką w słowie kluczowym (np. „Atkualizacja godz. 8:00”, najwyżej dwie zmiany liter w słowie z co najmniej 8 liter) nie trafia do treści ani do powiadomienia „Informacja szkoły”; podpis pokazuje poprawione słowo. Tak samo w watcherze.
- Ustawienia: po przejściu do innej zakładki wracają od głównej listy (dawniej od ostatnio otwartej podstrony); włączenie albo wyłączenie zakładki Przejazdy zostawia otwarte ustawienia Przejazdów; okna wyboru (kanał aktualizacji, minuty przypomnień, ikona, ciche godziny, potwierdzenia) nie zamykają się po obróceniu ekranu (`rememberSaveable`). W trybie dewelopera podgląd okna „Co nowego”.
- Nowy rok szkolny: przenumerowana klasa jest wykrywana także po przerwanej synchronizacji. Porównanie idzie z nazwą klasy z ustawień (zapisywaną dopiero po pobranym planie), a nie z nazwą w bazie, którą lista klas zmienia od razu.
- Strona szkoły w nowym układzie (aplikacja wymaga aktualizacji): w tle ponowna próba najwyżej co godzinę zamiast co 15 minut. Ręczne odświeżenie i otwarcie aplikacji sprawdzają od razu.
- Bez internetu: gdy plan i zastępstwa nie odświeżą się razem, na stronie głównej jedno zdanie („Nie udało się odświeżyć planu i zastępstw. …”) zamiast dwóch prawie takich samych. Przejazdy bez wybranego przystanku: wskaźnik odświeżania po przeciągnięciu w dół wraca na miejsce (dawniej zostawał przy krawędzi).
- Prywatność: logi parsera zastępstw w raporcie „Zgłoś problem” nie zawierają nazwisk nauczycieli; polityka prywatności opisuje widżet Przejazdy w tle (w porze dojazdu, najwyżej co 5 minut), pozycję pojazdu i przebieg trasy kursu.
- Ogłoszenia: uszkodzony plik ulubionych jest odkładany obok (`.corrupt`), a ulubione odtwarzają się z bazy - dawniej blokował pobieranie ogłoszeń na stałe. Nieczytelny pojedynczy wpis ulubionych albo notatek jest pomijany zamiast ukrywać wszystkie. Artykuł i powiadomienie z pusha tylko z adresów szkoły (`SchoolEndpoints.isSchoolUrl`).
- Widżety: odświeżenie widżetu Przejazdy nie każe pozostałym widżetom wczytywać danych od nowa (osobna wersja danych); podgląd widżetu Przejazdy bez „wyjdź o…”.
- Ustawienia → Pasek nawigacji: „na prawym końcu paska” zamiast „pasku”.
- Dokumentacja: krótszy README (pobieranie, funkcje, instalacja, prywatność, zgłaszanie problemów), nowa [INSTRUKCJA.md](INSTRUKCJA.md) - jak korzystać z aplikacji i co zrobić, gdy coś nie działa (przewodnik, notatki z okna lekcji i Moje notatki, „Więcej” po aktualizacji, mapa pojazdu, widżety na ekranach głównych bez systemowego dodawania) - i [DEWELOPER.md](DEWELOPER.md): budowanie, struktura, testy, wydania, F-Droid, powiadomienia push (dawny PORADNIK_PUSH.md), zmiany stron szkoły i API BUSearch, zadania na każdy rok. Usunięte stare opisy wydań RC i nieużywany `SchoolEndpoints.Alt`.
- Wydania: każda wersja ma wyższy `versionCode` niż poprzednia (1.0.4 - 41), bo aktualizacja w aplikacji odrzuca plik z tym samym kodem, a „Co nowego” liczy wpisy według kodu (DEWELOPER.md).
- Testy: prawdziwa lista klas, strona zastępstw z literówką i odpowiedzi BUSearch o pojeździe jako dane testowe; test pilnuje, czy w `SchoolCalendar` jest termin ferii zimowych na bieżący rok szkolny.

## [1.0.3] - 2026-11-07 (39)

Krótki opis do wydania na GitHubie: [release-notes/1.0.3.md](release-notes/1.0.3.md).

- Nowe logo i ikony aplikacji: granatowa (domyślna) i cyjanowa (jasna) zamiast „Domyślnej” i „Białe tło” - kto wybrał jasną, ma cyjanową (ten sam alias `.IconLight`). Logo w aplikacji, ikona paska stanu i warstwa motywowana z nowym rysunkiem; przezroczyste logo w README, `docs/` i w F-Droid (`docs/logo-granat.svg`, `docs/logo-cyjan.svg`).
- Przejazdy na BUSearch API v2 (`/v2/cities/bydgoszcz/stops`, `.../journeys`, `.../stops/{id}/departures`) - dawne API działa do końca 2026 r. Identyfikatory przystanków bez zmian, więc zapisane wybory zostają; katalog w nowym pliku podręcznym (`transit_stops_v2.json`, dawny usuwany).
- Przejazdy: brakujące kursy (np. co drugi kurs linii jeżdżącej co 10 min). Planer zwraca tylko kilka najbliższych połączeń, a jego `nextWhenMs` przeskakuje o 15-20 min albo stoi w miejscu (lista potrafiła kończyć się po 2 kursach). Kolejne szukanie startuje minutę po najwcześniejszym odjeździe z odpowiedzi; strona bez kursu z Twojego przystanku - dalej o okno planera; brak `nextWhenMs` to koniec połączeń.
- Przejazdy: przystanki bez numerów słupków. Katalog BUSearch zaczął podawać nazwy „Rycerska #1”…„#8”, więc wybór pokazywał każde stanowisko osobno, z jedną-dwiema liniami; teraz jeden przystanek ze wszystkimi stanowiskami (`baseName`), a zapisane jedno stanowisko („Rycerska #2”) wraca do całego przystanku. Tablica odjazdów pomija kursy kończące się na przystanku (`arrivalOnly`).
- Przejazdy, karta dojazdu: „Na przystanku 07:39 · zapas 16 min” (godzina wysiadki, zapas do lekcji z dojściem) zamiast „W szkole 07:44”, bez etykiety „Ostatni, którym zdążysz”.
- Zastępstwa: na pierwszym planie lekcja na zastępstwie, gdy szkoła podała ją w uwagach („edukacja zdrowotna”, „za nieobecny oddział; matematyka”), pod nią nauczyciel zastępujący i sala; uwagi bez powtórzonej nazwy lekcji. Uwagi organizacyjne („za ostatnią lekcję”, „złączenie grup”) i dotyczące części klasy (grupy, zwolnienia) - jak dotąd nauczyciel. Plan, strona główna, zakładka Zastępstwa, widżety, powiadomienia i udostępnianie.
- Informacje szkoły w ogłoszeniach: na stronie głównej w sekcji „Najnowsze ogłoszenia” (dawniej osobna karta nad następną lekcją) i na górze zakładki Ogłoszenia; przełącznik w Ustawieniach → Strona główna (domyślnie włączony). Powiadomienia o informacjach szkoły domyślnie wyłączone.
- Informacje szkoły: linia „Publikacja dn. DD.MM.RR godz. GG:MM” to znacznik publikacji, a nie treść - dawniej powiadomienie „Informacja szkoły · jutro” z samą godziną publikacji (aplikacja i watcher).
- Okienka i przeniesione lekcje nie liczą się jako lekcje, które się odbywają: bez przypomnienia, „Teraz” w powiadomieniu na żywo i widżecie, z właściwym końcem lekcji i powrotem w Przejazdach. Wpisy bez zastępcy typu „Okienko dla uczniów” i „przeniesiona na 22.10.2026 (0)”. Okienko tylko dla jednej grupy („okienko dla grupy 2/2” przy wpisie bez numeru grupy) dalej liczy się jako lekcja, a zmiana sali („przeniesione do sali 215”) i lekcja przeniesiona na tę godzinę bez zmian. Przeniesiona lekcja nie pojawia się w nowym terminie (np. 0. lekcja) - to tylko informacja w planie.
- Przenumerowane klasy: strona planu innej klasy pod identyfikatorem wybranej klasy nie jest zapisywana, także w tle, gdy listy klas nie ma w żądaniu (lista co 24 h, plan co 6 h) - aplikacja pobiera wtedy listę i prosi o ponowny wybór klasy. Gdy lista klas się nie pobierze, taki plan też nie jest zapisywany (nic nie potwierdza klasy) - spróbuje ponownie przy następnym odświeżeniu. Skrót nazwy klasy zapisywany w ustawieniach (`selected_class_name`), więc to samo działa po przywróceniu kopii zapasowej, w której baza nie wraca.
- Powiadomienie na żywo na telefonach z nakładką ColorOS (realme, OPPO, OnePlus): czas w kapsule na pasku stanu. System promuje powiadomienie (Live Update), ale kapsuła tej nakładki nie pokazuje chronometru - dostaje teraz krótki tekst (`shortCriticalText`, np. „12 min”, od 100 min „2 h”). Na innych telefonach bez zmian (krótki tekst zastąpiłby tam odliczanie co do sekundy). Pasek postępu i ten tekst odświeżają się w chwili zmiany pełnej minuty odliczania, a nie minutę po poprzednim odświeżeniu.
- Powiadomienie na żywo, odliczanie na pasku stanu (Live Updates, Android 16+): diagnostyka w „Zgłoś problem” - czy system pozwala na Live Updates i czy pokazane powiadomienie zostało promowane; log `LiveLesson` mówi też, czy powiadomienie spełnia warunki Live Update (`hasPromotableCharacteristics`). Pomaga ustalić, dlaczego na części telefonów czasu nie widać na pasku stanu.
- Ustawienia → Powiadomienia na Androidzie starszym niż 16 (przy włączonym powiadomieniu na żywo): informacja, że odliczanie na pasku stanu pokazuje Android 16 i nowszy, a na tym telefonie czas widać w samym powiadomieniu.
- Powiadomienie „Wybierz klasę ponownie” (zmiana listy klas, nowy rok szkolny): dotknięcie otwiera aplikację - dawniej nie miało ekranu docelowego i nic nie robiło. Przychodzi kanałem „Zastępstwa” zamiast „Ogłoszenia”, więc wyłączony kanał ogłoszeń go nie ukrywa.
- Przypomnienia o notatkach: bez przypomnień przed lekcjami w dni wolne (święta, przerwy, ferie, wakacje) - liczy się ta sama reguła „lekcja się odbywa” co w przypomnieniach o lekcjach. Dawniej przypomnienie dzień wcześniej przychodziło też przed świętem.
- Dni wolne: wakacje od dnia po zakończeniu zajęć - w najbliższy piątek po 20 czerwca, a gdy czwartek przed nim jest świętem (Boże Ciało), w środę (rozporządzenie MEN w sprawie organizacji roku szkolnego). Dawniej od ostatniego piątku czerwca: np. w 2028 r. (zajęcia do 23.06) dni 26-30 czerwca liczyły się jako dni nauki.
- Przejazdy: zapisy listy kursów atomowe (`update`). Uzupełnienie czasów dojścia nie nadpisuje strony kursów dociągniętej w międzyczasie, a dociągnięta strona nie kasuje czasów dojścia już uzupełnionych (dawniej liczyły się wtedy od nowa). To też przyczyna rzadko padającego testu paginacji (4 zapytania zamiast 3).
- Synchronizacja: żądanie dołącza też do takiej samej pracy, która jeszcze nie ruszyła (dawniej mogło pobrać dane drugi raz).
- Strona główna: błąd zapisu przy „Później” na banerze aktualizacji nie zamyka aplikacji.
- Testy: prawdziwa strona zastępstw jako bajty ISO-8859-2, nowy test źródła ze ścieżką produkcyjną (kodowanie, układ, stopka).
- Nowy widżet **Przejazdy** (4×2, zwężany do 3 kolumn, rozciągany w pionie): najbliższe kursy w kierunku według pory - do połowy dnia lekcji dojazd do szkoły (przystanek wysiadki, „na przystanku 07:40 · zapas 15 min”), potem powrót (przystanek, na którym wsiadasz, „wyjdź o 15:07 · dojście 4 min”, pogrubione „wyjdź teraz”), po prawej „za X min” i godzina odjazdu, odświeżane co minutę. W podtytule Twój przystanek i stan („sprawdzono 15:02”, „sprawdzam…”, „nie udało się odświeżyć”); tyle całych kursów, ile mieści się w wysokości (także przy dużej czcionce). Dane z ostatniego wyniku Przejazdów (zakładka, karta); w porze dojazdu (2 h przed lekcjami, godzina po zajęciach) widżet odświeża je w tle najwyżej co 5 min, gdy wynik ma ponad 10 min albo zostały mniej niż 3 kursy; ikona odświeżania sprawdza od razu, także poza tą porą. Dotknięcie otwiera zakładkę Przejazdy.
- Przejazdy: lista i karta na stronie głównej od najbliższego kursu. Dojazd do szkoły dawniej zaczynał się od kursu z ok. 10 min zapasu (wcześniejsze po „Pokaż wcześniejsze”) - teraz to opcja „Kursy na czas przed lekcją” (Ustawienia → Przejazdy) z wyborem 5, 10, 15, 20 albo 30 min. Powrót ze szkoły według odjazdu, a nie przyjazdu do celu (dawniej „za 14 min” nad „za 11 min”).
- Przejazdy: krótszy opis w Ustawieniach.
- Przejazdy: przystanki zapisane w katalogu BUSearch raz z polskimi znakami, raz bez (np. „ń” i „n” w tej samej nazwie - stanowisko linii nocnej na tym samym rondzie co pozostałe) to jeden przystanek pod nazwą ze znakami; dawniej dwa wpisy w wyborze. Zapisany wybór przechodzi na połączony przystanek.
- Nauczyciele w planie zapisani jak na stronie zastępstw: „J. Kowalski” zamiast „J.Kowalski” (dawniej ta sama osoba raz tak, raz tak w sąsiednich wierszach).
- Grupy WF: „Grupa 1” i „Grupa 2” także w wyborze grup przy przedmiocie, w plakietce planu i w szczegółach lekcji (dawniej „j1”, „j2”), wybór obu - „Grupy 1 i 2”.
- Strona główna w święto, przerwę albo ferie: „Dziś wolne · Święto Niepodległości” nad następną lekcją (dawniej samo „Następna lekcja · Jutro”).
- Przejazdy: opcja „Także inne przystanki przy szkole” (Ustawienia → Przejazdy, przy wybranym przystanku przy szkole) - oprócz wybranego przystanku kursy z przystanków do 1 km od szkoły i na nie; wynik zapisany osobno od wyniku samego przystanku.
- Przejazdy: wiersz odjazdu „Odjazd: <przystanek>” zamiast niegramatycznego „z <przystanek>” (nazw przystanków się nie odmienia).
- Przejazdy: katalog przystanków odświeżany zapytaniem warunkowym (ETag, `If-None-Match`) - bez zmian serwer odpowiada 304 i nie wysyła całego katalogu.
- Synchronizacja w tle: w weekendy i dni bez lekcji zastępstwa sprawdzane co 45 min (dawniej przy każdym uruchomieniu, czyli co 15 min); od 15:00 przed dniem lekcji jak zwykle.
- Dni wolne: ferie zimowe 2027/2028 w kujawsko-pomorskim (17-30.01.2028, gov.pl).
- Plan: zajęcia łączone zapisane przez szkołę jako „5B,5D 105 zaj uni” (od listopada 2026 z numerem sali) - sala 105 i nazwa „zaj uni”; dawniej nazwa „105 zaj uni” bez sali.
- Zastępstwa: zwolnienie tylko części klasy („I gr. - do domu”, „grupa 1/2 zwolniona do domu; grupa 2/2 świetlica”) przy wpisie bez numeru grupy nie odwołuje lekcji całej klasie - reszta ma zajęcia, więc lekcja zostaje z informacją szkoły (przypomnienia, powiadomienie na żywo, widżety, strona główna).
- Powiadomienie o zastępstwie: tytuł „Dziś, 6. lekcja: edukacja zdrowotna”, pod nim zastępca z salą, „Za: przedmiot · nieobecny” i uwagi - każda informacja raz. Dawniej tytuł z salą i nazwiskiem, a rozwinięcie powtarzało „Kiedy”, „Zastępca” i „Gdzie” (przy lekcji z uwag „Gdzie: J. Kowalski · s. 111”).
- Szczegóły lekcji: przy lekcji z uwag osobno „Zastępca” i „Gdzie: s. 111”.
- Przypomnienie przed lekcją z zastępstwem: „Za 10 min: fizyka (zastępstwo)” albo lekcja z uwag („edukacja zdrowotna (zastępstwo)”), bez zastępcy informacja szkoły („Zajęcia Świetlicowe”); dawniej „zastępstwo – J. Kowalski”.
- Powiadomienie na żywo: „Teraz” to lekcja na zastępstwie (jak na stronie głównej i w widżecie), a linia „Zastępstwo za: j.polski · Anna Nowak” nie powtarza zastępcy i sali; dawniej „Teraz: 6. j.polski · J. Kowalski”. Mały napis „Lekcje do 15:30 · 2 h 40 min” zamiast ucinanego „Koniec lekcji o 15:30 · jeszcze …”.
- Widżet Następna lekcja: przy lekcji z uwag zastępca pod nazwą lekcji (dawniej go brakowało), inaczej „Za: <nieobecny>” zamiast „Zastępstwo za Anna Nowak” (bez odmiany nazwiska).
- Plan tygodnia: kafelek zastępstwa z lekcją z uwag pokazuje tę lekcję, zastępcę i salę zamiast „j.polski · edukacja zdrowotna”; nazwy przedmiotów, które nie mieszczą się w kolumnie („e_zdrowotna”, „r_matematyka”, „Zaj.Prakt_1”), lekko maleją zamiast łamać się w środku słowa.
- Informacje szkoły: strzałki pisane znakami („pc2 <-> pc5”) jako „↔”, „→”, „←”; w powiadomieniu dzień jak przy zastępstwach („jutro”, „poniedziałek 12.11”) zamiast samej daty.
- Daty w jednym zapisie z zerem na początku („03.11”, „06.11.2026” zamiast „3.11”, „6.11.2026”) w planie, ogłoszeniach, notatkach, udostępnianiu i Przejazdach; „Sprawdzono 12:49” w zakładce Zastępstwa (dawniej „Zastępstwa sprawdzono: 3.11, 12:49”) i na karcie dojazdu; najbliższe przypomnienie „jutro, 07:50” albo „czwartek, 07:50”.
- Sala zawsze jako „s. 111” bez przerwy wiersza między „s.” a numerem (twarda spacja i łączniki słów - sama twarda spacja nie wystarczała w panelu powiadomień Androida 16), także przy dużej czcionce; tekst do udostępniania bez tych znaków; strona główna „s. 105” zamiast „sala 105” (bez sali same godziny).
- Dolny pasek: podpisy mieszczą się w całości do czcionki systemowej ok. 160% (dawniej „Zastępst…” już przy 130%). Nazwy przystanków łamią się po łączniku („Skłodowskiej-/Curie”), nie w środku słowa.
- Ustawienia → Pasek nawigacji: także Przejazdy (ten sam przełącznik co w Ustawieniach → Przejazdy).
- Teksty: „Witaj w eLektronie”, opisy kanałów powiadomień ze strzałką „→” i bez „RSS”, „Barwy dopasowane do tapety telefonu” zamiast „Material You”, „dotknij” zamiast „stuknij”, bez długich myślników.
- Android 16: compileSdk 36 i oficjalne API Live Update (`canPostPromotedNotifications`, `FLAG_PROMOTED_ONGOING`, `hasPromotableCharacteristics`, `setShortCriticalText`) zamiast refleksji. Tryb dewelopera: „Krótki czas w kapsule na każdym telefonie” do sprawdzania nakładek innych producentów.
- Nowe zrzuty ekranu (jedna chwila na wszystkich, z zastępstwem i widżetem Przejazdy): w README w ramce telefonu, w F-Droid bez ramki; `odjazdy.png` → `przejazdy.png`.
- GitHub Actions w nowych wersjach (checkout v7, setup-java v6, upload-artifact v7, setup-gradle v6, setup-python v7).

## [1.0.2] - 2026-10-24 (38)

Krótki opis do wydania na GitHubie: [release-notes/1.0.2.md](release-notes/1.0.2.md).

- Powiadomienie na żywo: pasek postępu i nowy mały napis z końcem lekcji całego dnia („Koniec lekcji o 14:25 · jeszcze 2 h 10 min”) odświeżane co minutę alarmem bez budzenia telefonu - aktualne zawsze, gdy ekran jest włączony. Dawniej co 5 min, więc w krótkiej przerwie i przed pierwszą lekcją pasek stał daleko w tyle (np. 5% przy połowie przerwy).
- Powiadomienie na żywo na pasku stanu (Live Updates, Android 16+): gdy system ma je wyłączone dla eLektronu, Ustawienia → Powiadomienia mówią o tym i prowadzą do ustawienia. Odliczanie na pasku stanu pokazuje system z chronometru powiadomienia.
- Powiadomienie na żywo nie znika po „Wyczyść wszystko” (FLAG_NO_CLEAR); pojedyncze odsunięcie (Android 14+) nadal ukrywa je do jutra. Raport „Zgłoś problem” zapisuje ukrycia i stan Live Updates.
- Widżety: w trakcie lekcji, przerwy i 30 min przed lekcją odświeżane co minutę (alarm bez budzenia) - „Zostało X min” i pasek zgodne ze stroną główną i powiadomieniem, a nie spóźnione do 5 min.
- Nowość: czas do końca lekcji (Ustawienia → Strona główna, domyślnie wyłączony). Strona główna: karta „Do końca lekcji” z godzinami i minutami, godziną końca i paskiem dnia szkolnego. Widżet Plan dnia: mała linia „Do końca lekcji: 2 h 10 min · do 14:25” pod nagłówkiem, odświeżana co minutę przez cały dzień lekcji (alarm bez budzenia). Jedna reguła (SchoolDayEnd) dla strony głównej, widżetu i powiadomienia na żywo; lekcje, z których klasa jest zwolniona, się nie liczą.
- Grupy: dotknięcie grupy przełącza na nią (jak dotąd). Przy przedmiotach z co najmniej trzema grupami przycisk „Wybierz kilka grup” pozwala zaznaczyć kilka naraz; plan, widżety, powiadomienia, przypomnienia i zastępstwa pokazują wszystkie wybrane. Przy dwóch grupach obie to to samo co „Wszystkie”. Dotychczasowe wybory bez zmian.
- Raport „Zgłoś problem”: odświeżenia co minutę (powiadomienie na żywo, widżety) zapisują się w logu tylko przy zmianie stanu, więc w raporcie (ostatnie 150 linii) zostają błędy synchronizacji i ukrycia powiadomienia.
- Odjazdy → **Przejazdy**. Kierunek według planu: do połowy dnia lekcji (środek między początkiem pierwszej a końcem ostatniej lekcji, które się odbywają; bez lekcji 12:00) dojazd z Twojego przystanku do szkoły, potem powrót ze szkoły; przełącznik „Do szkoły / Ze szkoły” w zakładce (ręczny wybór do następnej zmiany automatycznej). Kierunek i lekcja docelowa przeliczane co minutę przy widocznym ekranie i od razu po zmianie symulowanego czasu (tryb dewelopera).
  - Dojazd: zapytanie planera BUSearch ze środka Twojego przystanku pod szkołę albo pod wybrany przystanek przy szkole (też wysiadka na sąsiednim stanowisku do 400 m, z dojściem), od teraz albo 90 min przed najbliższą lekcją - także za kilka dni (w piątek na poniedziałek, po długim weekendzie). Lista zaczyna się od kursu, który jest w szkole ok. 10 min przed lekcją (z opóźnieniem na żywo); wcześniejsze nad nim po „Pokaż wcześniejsze” albo przeciągnięciu w dół na górze listy, późniejsze po „Pokaż więcej”; lista sama dociąga okna planera do godziny lekcji (najdalej pół godziny po niej, bez lekcji w najbliższych dniach - 3 h od początku szukania; najwyżej 4 dociągnięcia na wyszukiwanie i tylko, gdy przybywa kursów, od nowa po odświeżeniu). Odjazd z Twojego przystanku albo stanowiska tuż obok (do 250 m) - planer startuje ze środka przystanku. Karta: „W szkole 7:20 · zapas 40 min” albo spóźnienie, etykieta „Ostatni, którym zdążysz”.
  - Powrót: „Wyjdź o 14:40 · dojście 5 min”, „Wyjdź teraz”, „Pospiesz się”. Przy „Szkoła” (bez wybranego przystanku) tylko kursy, na które da się dojść przed odjazdem - dawniej np. „za 1 min” z dojściem 17 min; krótszą listę uzupełnia kolejne okno planera.
  - Karta kursu w trzech wierszach: linia → przystanek, na którym wysiadasz (dawniej kierunek pojazdu), skąd z godziną i opóźnieniem, a pod spodem dotarcie do szkoły albo kiedy wyjść; przesiadka pod odjazdem.
  - Opóźnienia na żywo z tablicy odjazdów BUSearch (stanowisko i linia) dla pokazywanych kursów w ciągu 30 min, co minutę przy widocznym ekranie, nie przy symulowanym czasie; kurs spóźniony zostaje na liście do faktycznego odjazdu.
  - Karta na stronie głównej także rano (2 h przed lekcjami do ich początku: „Dojazd do szkoły”).
  - Ustawienia: „Twój przystanek” (dawniej „Dokąd”) i „Przystanek przy szkole” (dawniej „Odjazd z”) - wspólny dla obu kierunków, domyślnie „Szkoła” (najbliższe przystanki), do wyboru dowolny, bez dawnego limitu 1 km, lista od najbliższego szkoły. Zapis ostatniego wyniku w wersji 2 (z kierunkiem). Nadal domyślnie wyłączone.
- Nowość: dni wolne (SchoolCalendar). Strona szkoły pokazuje stały plan także w święta i przerwy, więc dawniej np. 11 listopada przychodziły przypomnienia i powiadomienie na żywo, a strona główna i widżety pokazywały „następną lekcję”. Teraz święta ustawowe (Wielkanoc i Boże Ciało liczone z daty Wielkanocy, Wigilia), zimowa przerwa 23-31.12, wiosenna od czwartku przed Wielkanocą do wtorku po niej, wakacje według rozporządzenia i ferie zimowe w kujawsko-pomorskim 2026/2027 (15-28.02.2027, gov.pl) to dni bez zajęć: bez przypomnień, powiadomienia na żywo, czasu do końca lekcji, dojazdu na lekcję; plan dnia pokazuje kartę „Dzień wolny” z powodem, a zwykły plan ze strony szkoły dopiero po „Pokaż zwykły plan” (przygaszony, bez odliczania); w widoku tygodnia taki dzień jest przygaszony. Dni wolne dyrektora nie są znane.
- Nowy rok szkolny: po pobraniu listy klas wybrana klasa, której nie ma albo której identyfikator dostała inna klasa, jest odznaczana zamiast pobierać plan innej klasy. Ekran wyboru klasy wyjaśnia, co się stało (z nazwą poprzedniej klasy), a powiadomienie prosi o ponowny wybór. Grupy i notatki zostają.
- Nowość: powiadomienia o informacjach szkoły ze strony zastępstw (np. skrócone lekcje, apel) - nowa albo zmieniona treść na dziś i kolejne dni, osobny kanał „Informacje szkoły”, domyślnie włączone (Ustawienia → Powiadomienia). Watcher wysyła na temat zastępstw push typu `notice` przy zmianie informacji, więc powiadomienie przychodzi tak szybko jak o zastępstwie; starsze wersje aplikacji ten typ ignorują.
- Nowe Ustawienia: na górze karta klasy i grup (jak dotąd, osobno), pod nią kategorie (Powiadomienia, Strona główna, Wygląd, Plan lekcji, Przejazdy, Pasek nawigacji, Widżety, Praca w tle, Aktualizacje, Dane, O aplikacji) z ikonami w kolorze akcentu i stanem; każda otwiera własną stronę, wstecz wraca do listy przewiniętej tam, gdzie była. Plakietka GPL v3 w „O aplikacji”.
- Nowość: kolor tła (Ustawienia → Wygląd) - kółka jak przy kolorze akcentu: Klasyczny (dotychczasowy), Grafit (ciemnoszary zamiast czerni), Ciepły, Morski, Leśny i Własny (odcień i nasycenie tła i kart, jak przy własnym kolorze akcentu). Dotyczy też tła widżetów. Czytelność tekstu sprawdzona testem dla każdego odcienia. Klasyczny zostawia dotychczasową paletę bez żadnej zmiany.
- Nowość (wersja z GitHuba): powiadomienie o nowej wersji (Ustawienia → Powiadomienia, domyślnie wyłączone) - sprawdzane przy synchronizacji w tle, GitHub najwyżej co 12 h, jedno powiadomienie na wersję, bez wersji odłożonej przyciskiem „Później”.
- Duży tytuł ekranów (Strona główna, Zastępstwa, Ogłoszenia, Ustawienia, Grupy, Przedmioty) stały, w jednym pasku 64 dp - bez pustego pasa nad nim (dawniej 152 dp) i bez zwijania do małego paska, które przy przewijaniu najpierw zabierało ruch, a dopiero potem przesuwało treść.
- Powiadomienie na żywo: wygaśnięcie po końcu lekcji (setTimeoutAfter) nie ukrywa go już do jutra - system wysyła wtedy ten sam sygnał co odsunięcie, więc lekcja dopisana później tego dnia nie miałaby powiadomienia. Zgoda na dokładne alarmy (Android 12) od razu przelicza przypomnienia i powiadomienie na żywo.
- Przejazdy: nieaktualna wartość ustawień obsłużona po nowszej nie przerywa trwającego zapytania (usuwa sporadyczny błąd testu TransitViewModelTest - dodatkowe zapytanie do planera).
- Informacje szkoły: linie „Publikacja / Opublikowano / Aktualizacja: …” ze strony zastępstw nie są już osobną informacją - ostatnia jest małym podpisem przy dniu w zakładce Zastępstwa. Obrazki ze strony szkoły (np. skrócony plan zajęć) widać w karcie po rozwinięciu. Migracja bazy 4 → 5; informacje zapisane przez 1.0.1 tracą linie publikacji przy odczycie. Testy na pięciu prawdziwych stronach z archiwum watchera.

## [1.0.1] - 2026-10-17 (37)

Stabilna wersja z poprawkami do 1.0.0. Zawiera wszystkie zmiany z 1.0.1-beta1 (niżej) oraz nowości poniżej.
Krótki opis do wydania na GitHubie: [release-notes/1.0.1.md](release-notes/1.0.1.md).

- Nowość: powiadomienia na żywo (Ustawienia → Powiadomienia, domyślnie wyłączone). W dni lekcyjne od 15 min przed pierwszą lekcją do końca ostatniej. Tytuł to etykieta odliczania przy chronometrze: w trakcie lekcji „Do przerwy” (albo „Do okienka”, „Do końca lekcji” przy ostatniej), w przerwie, okienku i przed lekcjami „Do lekcji”. Treść: co trwa albo co będzie z salą i nauczycielem, zastępstwa (najpierw nauczyciel), podgląd notatki, co potem i pasek postępu. Ciche, stałe ID, bez usługi pierwszoplanowej - alarmy jak przy przypomnieniach o lekcjach, treść zmienia się tylko na granicach lekcji, po synchronizacji, zmianie notatki i ustawień; pasek postępu odświeżany alarmem bez budzenia telefonu. „Ukryj na dziś” i odrzucenie (Android 14+) ukrywają je do jutra. Na ekranie blokady wersja bez szczegółów. Na Androidzie 16 prośba o „Live Update” bez zmiany compileSdk/targetSdk. Prośba o zgodę na powiadomienia przy włączaniu. Działa też z symulowanym czasem trybu dewelopera.
- Dokładne alarmy przez USE_EXACT_ALARM (Android 13+, nadawane przy instalacji; SCHEDULE_EXACT_ALARM tylko do Androida 12). Od Androida 14 SCHEDULE_EXACT_ALARM jest domyślnie odmówione, przez co zmiana powiadomienia na żywo przy dzwonku spóźniała się (odliczanie schodziło poniżej zera). Dotyczy też przypomnień o lekcjach i notatkach.
- Nowość: informacje szkoły ze strony zastępstw (np. o oddawaniu krwi) - tekst dopisany pod „Zastępstwa w dniu …”, osobno dla każdego dnia, z zachowanym podziałem na linie. Zapis w bazie (migracja 3 → 4), znika, gdy szkoła usunie go ze strony, działa offline. Zakładka Zastępstwa: karta „Informacja szkoły” na początku dnia (także dnia bez zastępstw), skrót do 3 linii z „Pokaż więcej / Zwiń” (szybkie rozwijanie, zastępstwa pod kartą przesuwają się razem z nią). Strona główna: zwarta karta dla pokazywanego dnia (dziś, po lekcjach następny dzień z lekcjami), zwinięta do 2 linii. Tekst do zaznaczenia, czytany w całości przez TalkBack. Bez powiadomień o samych informacjach.
- Widżet Następna lekcja: „Za X min”, „Zostało X min” i „Lekcja za X min” według tej samej reguły co strona główna (LessonClock) w każdym rozmiarze - bez miejsca na wiersz czasu w nagłówku. Pod lekcją kolejna lekcja (dwie linie, jedna albo wcale); lekcje, z których klasa jest zwolniona, pomijane. Wysokość przydzielana według faktycznych wysokości linii (z powiększeniem czcionki): kolejna lekcja, czas z paskiem, nauczyciel, druga linia tytułu, notatka, duży numer - bez pustej przerwy w średnim widżecie. Odświeżanie w tych samych chwilach co dotąd (granice lekcji i przerw, co 5 min w trakcie lekcji).
- Widżet Plan dnia: przy podświetlonej lekcji „lekcja za X min” w przerwie i „za X min” przed lekcją.
- Widok Dzień w planie: lekcja, z której klasa jest zwolniona, nie ma już ramki, paska i „zostało X min” trwającej lekcji (także kafelek w planie tygodniowym).
- Plan tygodniowy: przewijanie dalekich tygodni (dalej niż 4 tygodnie) nie pobiera planu w kółko - zapis tygodnia +5 nie kasuje już zapisanego tygodnia +4 przy tym samym planie.
- Synchronizacja przy otwarciu aplikacji: powrót na ekran odświeża to, na co przyszła pora (zastępstwa, plan co 6 h, ogłoszenia co godzinę), najwyżej raz na 2 min. Dawniej ekrany pokazywały dane z ostatniej synchronizacji w tle, którą system przy oszczędzaniu baterii odkładał nawet o godziny.
- Widżety i kafelek zmieniają się przy dzwonku razem z powiadomieniem na żywo: odświeżenia na dokładnym alarmie bez budzenia telefonu (przy wygaszonym ekranie - zaraz po jego włączeniu) zamiast zadania WorkManagera z opóźnieniem, które system przesuwał. Termin zerowany po restarcie, aktualizacji i zmianie czasu. Pasek postępu powiadomienia na żywo też na dokładnym alarmie bez budzenia.
- Diagnostyka: raport „Zgłoś problem” zawiera przeliczenia powiadomienia na żywo i odświeżeń widżetów.
- „Co nowego” w wersji stabilnej bez osobnych wpisów wersji testowych.

## [1.0.1-beta1] - 2026-10-11 (36)

Wersja testowa (kanał „Beta”). Szczegóły: [release-notes/1.0.1-beta1.md](release-notes/1.0.1-beta1.md).

- Powiadomienia o zastępstwach: zmiana samych uwag (np. „za ostatnią lekcję”) przy tej samej lekcji, sali i zastępcy aktualizuje powiadomienie. Identyfikator zastępstwa się nie zmienia (zgodność z watcherem push), dochodzi odcisk treści uwag; pierwsza synchronizacja po aktualizacji tylko go zapisuje.
- Ogłoszenia wczytane z archiwum („Pokaż więcej”) od razu trafiają do widzianych - następna synchronizacja nie powiadamia o artykułach sprzed miesięcy.
- Odświeżenie planu na przyszłym tygodniu zapisuje plan także od bieżącego tygodnia: dzisiejszy dzień, widżety i przypomnienia nie zostają ze starą salą, choć plan był oznaczony jako świeży.
- Przypomnienie o lekcji, którego niedokładny alarm się spóźnia, zostaje w kolejce do chwili dostarczenia (najpóźniej 5 min po początku lekcji) - synchronizacja w tle nie zastępuje go następnym.
- Build: cel JVM ustawiony wprost zamiast `jvmToolchain(17)` - projekt buduje się z JDK 17 i nowszym (F-Droid używa JDK 21); CI buduje na JDK 21.
- Widżet Plan dnia: dotknięcie „N lekcji za Tobą · Pokaż” pokazuje minione lekcje u góry listy (do przejścia do następnej lekcji). Launcher nie pozwala ustawić przewinięcia listy widżetu, dlatego przełącznik zamiast przewijania.
- Odjazdy: animacja pojawiania się kolejnych połączeń i wskaźnik wczytywania w przycisku „Pokaż więcej”.
- Widok dnia w planie: przy zastępstwie informacja szkoły (nie numer sali) jest nagłówkiem także wtedy, gdy wpisany jest zastępca; nauczyciel trafia do drugiej linii. Strona główna, plan tygodniowy, zakładka Zastępstwa, widżety i powiadomienia bez zmian (najpierw nauczyciel).
- Odjazdy: przeciągnięcie w górę na końcu listy (nowym gestem) wczytuje kolejne połączenia.
- Ogłoszenia offline (stan sieci z ConnectivityManager, bez wymogu weryfikacji sieci): tylko wpisy z zapisaną treścią i informacja nad listą; bez dociągania archiwum.
- Plan tygodniowy: kółko w nagłówku tylko przy dzisiejszej dacie (dawniej przy dniu wybranym do przewinięcia, także w innych tygodniach).
- Plan tygodniowy: inny tydzień otwiera się od pierwszej lekcji (dawniej po zatrzymaniu przewijał się do lekcji tego samego dnia tygodnia).
- Plan tygodniowy: kafelek zastępstwa pokazuje zastępcę i salę albo informację szkoły zamiast strzałki „↔” przy nazwie przedmiotu.
- Zastępstwa: strona z kilkoma nieczytelnymi wierszami (dane zapisane z ostrzeżeniem) liczy się jak udane pobranie - powiadomienia (także po pushu), stan „sprawdzono” i zwykły odstęp w tle; bez ponawiania tej samej strony i bez pobierania co 15 min w nocy.
- Znacznik powiadomienia zastępstwa obejmuje nieobecnego nauczyciela - dwa zastępstwa tej samej lekcji nie zastępują się w panelu.
- Wpisy bez klasy (zajęcia łączone) z dni bez zapisanego planu lub listy nauczycieli: dzień traktowany jak niekompletny (wpisy zostają, nie wracają jako „nowe”).
- Zmieniony plan usuwa też zapisane dalsze tygodnie klasy (poza zakresem zapisu), żeby nie zostawały ze starym planem.
- Widżety i kafelek: lekcje, z których klasa jest zwolniona, nie są trwającą ani następną lekcją (wybór dnia, odliczanie, przerwa).
- Harmonogram odświeżania widżetów liczy odstęp w strefie czasowej (zmiana czasu letniego/zimowego).
- LessonClock (strona główna, znacznik w widoku dnia) pomija lekcje, z których klasa jest zwolniona.
- Plan tygodniowy: pusty lub wczytywany tydzień jest przewijalny (gest na krawędzi zmienia tydzień); w weekend strona „dziś” to nadchodzący tydzień.
- Ogłoszenia: „Szukaj w starszych” nie zmniejsza liczby wpisów pokazywanych na liście głównej.
- Aktualizacje: lista do 100 wydań (wcześniej 10); zapamiętany wynik sprawdzenia dotyczy jednego kanału.
- Diagnostyka: więcej tagów logów aplikacji w raporcie (bez logów Odjazdów).
- README: informacja o podpisach wydań z F-Droid i z GitHuba.

## [1.0.0] - 2026-10-10 (35)

Pierwsza stabilna wersja eLektrona.

- Zastępstwa zapisane dla całej klasy za lekcję, na którą nie chodzisz („Nie chodzę” w grupach), nie trafiają na stronę główną, do zakładki, widżetu ani powiadomień; są w „Pokaż zastępstwa innych grup”.
- Powiadomienia o zastępstwach: dzień i lekcja w tytule, „Za: przedmiot · nauczyciel”, zwolnienie z lekcji opisane tekstem szkoły. Poprawione zastępstwo zastępuje poprzednie powiadomienie.
- Widżet Zastępstwa pokazuje „Sprawdzono: …”, gdy dane nie są z dziś albo mają ponad 3 godziny; Plan dnia zawsze zaczyna od bieżącej lekcji.
- Przedmiot przy zastępstwach w zakładce i na stronie głównej; ogłoszenia ze strony głównej otwierają się w aplikacji.
- Potwierdzenie zmiany klasy, większe pola przełączników, własne nazwy przedmiotów w „Twoich grupach”, stopka z porą wyświetlania karty Odjazdów.
- Szybsze Odjazdy: ostatni pełny wynik widać od razu po uruchomieniu aplikacji, pierwsze kursy przed odpowiedzią wszystkich stanowisk, a stanowiska bez kursów do celu dostają mniej zapytań. Pobrany rozkład używany do 10 minut.
- Mniejsze zużycie baterii: widżet planu budzi telefon co 5 min tylko w trakcie lekcji, przerwy i 30 min przed lekcją; w nocy (23:00–5:00) zastępstwa i ogłoszenia sprawdzane w tle najwyżej co 2,5 h; zegar ekranów tyka raz na minutę.
- Zastępstwa: wpis bez klasy (zajęcia łączone, np. „Wychowanie fizyczne - Zajęcia Świetlicowe”) jest przypisywany do klasy i grupy z planu tylko przy pewnym dopasowaniu nauczyciela i nie powoduje już stałego błędu; ucięta odpowiedź serwera nie zastępuje zapisanych zastępstw, a zastępowane są tylko dni pokazane na stronie.
- Przypomnienia o notatkach przez alarm systemowy (punktualnie także w trybie uśpienia), WorkManager jako zapas.
- Odjazdy: przystanki o tej samej nazwie w różnych miejscach osobno, zapisany przystanek po zmianie numeracji stanowisk aktualizowany, czas dojścia ponawiany po powrocie internetu.
- Niższy pasek nawigacji; Android 8–11 - kolory widżetów od razu po zmianie trybu ciemnego.
- Poprawki niezawodności: synchronizacja w tle bez zbędnych ponowień, ponawianie odczytu w widżetach, przypomnienia o notatkach po nieudanym wyświetleniu, bez powtórnego dźwięku powiadomień, poprawione wpisy zastępstw w dniach częściowo nieczytelnych, usuwanie nieistniejących klas i nauczycieli, odrzucanie uciętego planu, odczyt dat ogłoszeń w innych wariantach.
- Wybór grupy, której nie ma już w nowym planie, nie ukrywa wszystkich lekcji przedmiotu; uszkodzone ustawienia Odjazdów nie blokują ich na stałe; raport awarii także przy starcie; usuwanie pobranego pliku aktualizacji.
- Podpisy paska nawigacji w jednej linii; niepełne dane zastępstw jako łagodna informacja zamiast czerwonego błędu.
- Poprawki interfejsu: karta „Następna lekcja” otwiera dzień tej lekcji, plan nie zostaje przezroczysty po szybkich skokach, wyszukiwanie ogłoszeń nie gubi znaków, okna i szczegóły lekcji przetrwają obrót ekranu.
- Mniej zbędnych przeliczeń strony głównej; stabilniejsze testy.
- Nowy widok ogłoszeń: cała treść w jednej przewijanej kolumnie, zdjęcia w miejscu z posta i przeglądarka zdjęć z przybliżaniem, bez pustych przerw; treść zapisana przez starsze wersje pobierana od nowa.
- Nowy układ Ustawień: karta klasy na górze, powiadomienia z cichymi godzinami, Odjazdy w jednej sekcji, nagłówki z ikonami i krótkie opisy opcji; kanał aktualizacji „Stabilne” (domyślnie) albo „Beta”.
- Tytuły w kartach i oknach w kolorze tekstu zamiast szarego; strona główna bez pustych przerw; czytelniejsza trwająca lekcja z zastępstwem w widoku Dzień; baner błędu w kolorach karty.
- Ogłoszenia bez nawigacji „Poprzedni / Następny” i bez „Odśwież”; pamięć zdjęć do 50 MB. Zwarty ekran Odjazdów („Odjazd z” i „Dokąd” jak w planerach), Odjazdy jako ekran startowy, religia w szybkim wyborze grup, symulacja czasu w trybie dewelopera.
- Wybór ikony aplikacji (Ustawienia → Wygląd): domyślna albo logo na białym tle (po zmianie aplikacja się zamyka). Skróty po przytrzymaniu ikony z ikoną aplikacji i krótkimi nazwami („Strona główna”, „Ogłoszenia”), skrót Odjazdy przy włączonej zakładce. Skróty przypięte na ekran główny w starszych wersjach trzeba przypiąć ponownie.
- Symulowany czas zawsze widoczny w panelu dewelopera (także po ponownym uruchomieniu), błąd przypisania zastępstw zajęć łączonych nie usuwa wcześniej zapisanych, błąd odczytu ustawień przy starcie nie zamyka aplikacji.
- Widżety z przezroczystym tłem (ponad 40%) w motywie Auto dobierają kolor tekstu do jasności tapety - w trybie jasnym na ciemnej tapecie tekst był nieczytelny. Wybrany motyw jasny lub ciemny zawsze obowiązuje. Widżet Plan dnia przerysowuje wiersze lekcji po zmianie motywu (także trybu ciemnego systemu), przezroczystości czy dnia - wcześniej launcher zostawiał stare wiersze listy.
- Nowy plan nie wypełnia dni przed „Obowiązuje od”, miniatury ogłoszeń tylko z serwerów szkoły, kanał Stabilne nie pokaże wydania Pre-release także po zmianie kanału bez internetu.

Krótki opis do wydania na GitHubie: [release-notes/1.0.0.md](release-notes/1.0.0.md).

## [1.0.0-rc7] - 2026-10-07 (34)

- Niezależna karta Odjazdów na stronie głównej i wybór przystanków w Ustawieniach; karta i zakładka domyślnie wyłączone.
- Czytelniejsze czasy w godzinach i minutach oraz poprawki wyników, paginacji i odświeżania połączeń.
- Zmiana kolejności ikon przez przytrzymanie i przeciąganie; równe pola, okrągłe efekty dotknięcia i obsługa TalkBack.
- Pewniejszy zapis notatek, grup, ustawień i ulubionych oraz zachowanie danych po błędach pobierania.
- Poprawki przypomnień, powiadomień, widżetów i ograniczenie zbędnych obliczeń interfejsu.

Szczegóły: [opis wydania RC7](https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc7).

## [1.0.0-rc6] (33)

Nowa funkcja **Odjazdy ze szkoły** pozwala znaleźć połączenie komunikacji miejskiej
ze szkoły przy Karłowicza 20 do wybranego przystanku w Bydgoszczy.

- Włączenie w Ustawieniach po wybraniu celu; osobna zakładka między Zastępstwami a Ogłoszeniami.
- Wyszukiwanie przystanków i wybór na mapie OpenStreetMap, bez GPS.
- Przystanek początkowy, linia, kierunek, godziny rozkładowe, przyjazd i czas dojścia ulicami oraz ścieżkami.
- Wybór preferowanego przystanku początkowego oraz zmiana celu bezpośrednio w Odjazdach.
- Domyślnie połączenia bezpośrednie; przesiadki można włączyć w Ustawieniach.
- Osobne listy pięciu ostatnich celów i przystanków początkowych.
- Przystanki początkowe uporządkowane od najbliższego szkoły; „Pokaż więcej” dla późniejszych odjazdów.
- Ręczne odświeżanie i informacja o czasie ostatniego sprawdzenia.

## [1.0.0-rc5.1] - 2026-10-04 (25)

Hotfix RC5. Aktualizacja zachowuje notatki, ustawienia i ulubione.

- Stały stan panelu edycji notatek: wpisywanie tekstu i zapisywanie nie uruchamiają ponownie animacji otwierania.
- Usunięte podwójne dopasowanie panelu do klawiatury; ochrona niezapisanych zmian pozostaje.
- Własne notatki w trzech widżetach, osobno od uwag szkoły przy zastępstwach.
- Podgląd dopasowany do dostępnego miejsca i powiększenia czcionki; pełna treść w szczegółach lekcji.
- Odświeżanie widżetów po zapisaniu i usunięciu notatki, bez dodatkowych połączeń sieciowych.
- Porównywanie numerów hotfixów: RC5 rozpoznaje RC5.1 jako nowsze wydanie.

## [1.0.0-rc5] - 2026-10-04 (24)

Piąta wersja kandydująca do 1.0.0.

- Udostępnianie planu dnia i tygodnia z wybranymi grupami i zastępstwami.
- Własne notatki do przyszłych lekcji po przytrzymaniu w planie dnia lub tygodnia, z edycją i usuwaniem.
- Konfigurowalne lokalne przypomnienia o notatkach: dzień wcześniej o wybranej godzinie lub 5, 10, 15, 30, 60 albo 120 minut przed lekcją.
- „Moje notatki” w ustawieniach pozwalają odczytać i usunąć także starsze wpisy; czyszczenie danych podręcznych ich nie usuwa.
- Udostępnianie pojedynczego zastępstwa po przytrzymaniu oraz wszystkich widocznych przyciskiem w pasku.
- Stały wygląd przycisku udostępniania bez migania przy przełączaniu stron.
- Cztery skróty ikony aplikacji: Strona główna, Plan lekcji, Zastępstwa, Ogłoszenia.
- Poprawki granic przewijania planu, dużej czcionki, niezapisanych edycji i obsługi zmian klasy przy przypomnieniach.
- Ulubione ogłoszenia z zapisaniem treści do czytania bez internetu.
- Podgląd treści ogłoszenia w aplikacji z przyciskiem zakładki przy tytule.
- Poprawne odczytywanie treści ze strony szkoły i rozróżnianie błędu odczytu od braku internetu.
- Ogłoszenia zachowują formatowanie tekstu, nagłówki i listy; mniejsze odstępy między akapitami.
- Data i status zapisu przy tytule ogłoszenia, link do strony szkoły pod treścią.
- Zwarty pasek planu z ikoną udostępniania obok przełącznika Dzień/Tydzień.
- Prostszy status przypomnień: najbliższy alarm i jeden komunikat o blokadzie.
- Ulubione pozostają po synchronizacji i czyszczeniu danych podręcznych.
- Usuwanie wszystkich zakładek z potwierdzeniem, liczba ulubionych i zakładka obok tytułu na liście.
- Poprawki komunikatów, ładowania i przełączania między wszystkimi a ulubionymi ogłoszeniami.

Udostępnianie otwiera systemowe okno wyboru aplikacji. Ulubione są zapisywane lokalnie; pobranie pełnej treści wymaga internetu, późniejsze czytanie tekstu nie. Nie dodano cyklicznych połączeń w tle.

Aktualizacja z RC4 zachowuje ustawienia i dane.

## [1.0.0-rc4] - 2026-10-04 (23)

Czwarta wersja kandydująca do 1.0.0: poprawki sieci, pracy w tle i stabilności.

- Mniejsze zużycie transferu dzięki poprawionej pamięci podręcznej sieci.
- Rzadsze pobieranie planu, listy klas i ogłoszeń w tle; zastępstwa nadal co 15 minut.
- Przypomnienia uwzględniają zastępstwa otrzymane przez push.
- Szybsze przerywanie pobierania przy zmianie klasy.
- Mniej zapisów identycznych danych i odświeżeń widżetów.
- Poprawki pamięci planu, dopasowania tekstu i zegarów niewidocznych zakładek.
- Pewniejsze wykrywanie błędnych stron szkoły i pobieranie starszych ogłoszeń.

W tle: zastępstwa co 15 minut, ogłoszenia raz na godzinę, plan co 6 godzin, lista klas raz na dobę. Android może opóźniać pracę. Ręczne odświeżanie działa od razu.

Plik APK jest podpisany tym samym kluczem co poprzednie wydanie. Zainstaluj go jako aktualizację; ustawienia i wybrana klasa zostają.

## [1.0.0-rc3] - 2026-10-03 (22)

Trzecia wersja kandydująca do 1.0.0: szczegóły lekcji z zastępstw i widżetów, jedna wspólna synchronizacja i poprawki stabilności.

### Dodane
- Dotknięcie zastępstwa w zakładce Zastępstwa albo w widżecie Zastępstwa otwiera plan na dzień
  tego zastępstwa i od razu szczegóły tej lekcji (gdy lekcja jest w Twoim planie po wyborze grup;
  zastępstwo innej grupy otwiera sam plan na ten dzień).
- Widżet Następna lekcja: dotknięcie otwiera plan i szczegóły pokazywanej lekcji (także
  jutrzejszej). Widżet Plan dnia: dotknięcie lekcji otwiera jej szczegóły, a nagłówka z nazwą
  dnia zakładkę Plan.

### Zmienione
- Szczegóły lekcji otwierają się od razu w całości (dawniej przy zastępstwie okno otwierało się
  do połowy i trzeba było je rozwijać). Gdy treść się nie mieści, przewija się w oknie.
- Każda synchronizacja (w tle, po wyborze klasy, z przycisków odświeżania) przechodzi przez
  jedno miejsce: równoczesne odświeżenia nie pobierają danych dwa razy i nie dublują powiadomień.

### Naprawione
- Lekcja z nieczytelną godziną na stronie planu jest pomijana (dawniej dostawała 00:00, co psuło
  dzień startowy planu, przypomnienia i „Trwa teraz”). Gdy nieczytelne są wszystkie godziny,
  zapisany plan zostaje, a odświeżenie kończy się komunikatem o zmianie strony szkoły.
- Kodowanie znaków podane w nagłówku w cudzysłowie (`charset="ISO-8859-2"`) jest rozpoznawane.
- Plan lekcji trzyma w pamięci tylko ostatnio oglądane tygodnie (dawniej każdy przewinięty
  tydzień zostawał w pamięci do zamknięcia aplikacji).
- Aktualizacja z GitHuba: komunikat po polsku także przy braku sieci albo miejsca w telefonie;
  brak instalatora plików nie wywraca aplikacji.
- Widżety zostawiają ostatnie dane, gdy odświeżenie chwilowo się nie uda (dawniej komunikat
  „Nie można wczytać widżetu”).
- Brak usług push na telefonie nie wywraca aplikacji przy starcie (wersja z GitHuba).
- Widżet Zastępstwa: dotknięcie wiersza otwiera szczegóły lekcji (dawniej kliknięcie trafiało
  w tło widżetu i otwierało stronę główną). Widżet pokazuje tyle zastępstw, ile mieści się
  w jego wysokości, a resztę jako „+N więcej” (otwiera zakładkę Zastępstwa). Po aktualizacji
  aplikacji widżety przerysowują się od razu.

## [1.0.0-rc2] - 2026-10-03 (21)

Druga wersja kandydująca do 1.0.0: poprawki stabilności, zastępstw dla grup i odświeżania danych.

### Naprawione
- Aktualizacja z GitHuba nie przerywa się już na wolnym łączu: pobieranie APK miało limit
  45 s na cały plik.
- Błąd serwera szkoły przy liście klas, kanałach RSS i archiwum ogłoszeń to teraz porażka
  synchronizacji, a nie „pusta lista”. „Zsynchronizowano” zapisuje się tylko po odświeżeniu
  planu albo zastępstw, więc baner o nieaktualnych danych nie znika przy niedziałającej stronie.
- Uszkodzony plik ustawień nie wysypuje aplikacji, widżetów ani synchronizacji (wracają
  ustawienia domyślne).
- Zmiana dowolnego ustawienia nie przeładowuje już planu i strony głównej.
- Anulowana synchronizacja (zamknięty ekran, zatrzymane zadanie w tle) nie kończy się
  komunikatem o błędzie i nie liczy dalej.
- Przypomnienia o lekcjach: ustawiane po pobraniu planu nowej klasy (dawniej do najbliższej
  synchronizacji w tle nie było żadnego), po ręcznym odświeżeniu (np. zwolnienie z lekcji)
  i zanim zakończy się synchronizacja w tle.
- Widżety odświeżają się od razu po ręcznym odświeżeniu, a przy dzwonku przeskakują wszystkie
  (dawniej część widżetów i kafelek mogła zostać ze starą lekcją).
- Plan minionych tygodni nie jest nadpisywany bieżącym planem: strona szkoły publikuje tylko
  aktualny plan, więc dla tygodnia spoza zapisanych pojawia się komunikat zamiast cudzego planu.
  Błąd pobierania brakującego tygodnia pokazuje komunikat zamiast pustego tygodnia.
- Błąd synchronizacji po wyborze klasy pokazuje polski komunikat zamiast surowego wyjątku.
- Zastępstwa dla grup: gdy grupa 1 i grupa 2 mają zastępstwa na tej samej lekcji, każda widzi
  swoje (w planie, widżetach i przypomnieniach). Dawniej użytkownik z grupy 2 mógł nie
  zobaczyć swojego zastępstwa.
- Nierozpoznany wpis na stronie zastępstw nie kasuje już poprawnie zapisanych zastępstw z tego
  dnia - dzień jest zastępowany tylko wtedy, gdy odczytano z niego wszystkie wpisy.
- Przedmiot w powiadomieniu o zastępstwie pochodzi z grupy, której zastępstwo dotyczy
  (dawniej zawsze z pierwszej grupy lekcji).

### Zmienione
- Test zgodności identyfikatorów zastępstw z watcherem powiadomień push (te same ID w aplikacji
  i w elektron-push-watcher, bez podwójnych powiadomień).

## [1.0.0-rc1] - 2026-10-02 (20)

Pierwsza wersja kandydująca do wydania 1.0.0.

### Dodane
- Nowy widok tygodnia (jak w eduVulcan): po lewej godziny, 5 kolumn dni, lekcje rozmieszczone
  według godzin (okienka i przerwy widać), w kafelku tylko nazwa przedmiotu (dzielenie wyrazów),
  linia bieżącej godziny, przewijanie w pionie. Dotknięcie lekcji (także w widoku dnia) otwiera
  szczegóły: dzień, godziny, przedmiot, grupa, sala, nauczyciel, zastępstwo.
- Raport błędu z surowymi logami (po awarii i z „Zgłoś problem” w Ustawieniach): przewijany
  podgląd, „Kopiuj logi”, „Zgłoś przez e-mail” (raport trafia do schowka, a wiadomość do
  kontakt.elektron@pm.me prosi o jego wklejenie - programy pocztowe ucinały długie treści)
  i „Zgłoś na GitHubie”. Raport zawiera ślad stosu, wątek, stan synchronizacji, stan powiadomień,
  baterii i sieci oraz ostatnie logi aplikacji (bez szumu systemowego).
- Kontakt z deweloperem: kontakt.elektron@pm.me (Ustawienia → O aplikacji, README, polityka
  prywatności).
- Tryb dewelopera: symulacja zastępstwa, odwołania lekcji, ogłoszenia (z powiadomieniami)
  i awarii aplikacji, raport błędu, usuwanie symulacji.

### Zmienione
- „Sprawdź aktualizacje” w osobnej sekcji „Aktualizacje”, nad „O aplikacji”.
- Wersja release bez zaciemniania nazw (R8 nadal zmniejsza kod): ślady stosu w raportach
  błędów są czytelne bez pliku mapowania.
- Licencja w Ustawieniach jako plakietka GPLv3 (dotknięcie otwiera tekst licencji); informacja
  o źródłach danych przeniesiona do README.
- Repozytorium: przezroczyste logo (`docs/logo.svg`, `docs/logo.png`).

### Naprawione
- Czas do końca lekcji/przerwy w planie był nieaktualny po powrocie do aplikacji pozostawionej
  w tle (zegar tykał co 30 s niezależnie od ekranu) - teraz aktualizuje się od razu.
- Okno raportu błędu na małych ekranach - przewijane, przyciski zawsze dostępne.
- Ręczne odświeżanie na stronie głównej bez internetu zapisywało „zsynchronizowano teraz”
  i kasowało komunikat o błędzie - dane wyglądały na aktualne.
- Odświeżanie w planie lekcji ignorowało błędy (poza zmianą układu strony) - teraz komunikat.
- Synchronizacja w tle kasowała komunikat o błędzie, gdy pobrała się choć część danych - nie
  było widać, że np. strona zastępstw nie działa.

## [0.6.6-beta] - 2026-10-02 (19)

### Zmienione
- Kolor akcentu przy włączonych kolorach z tapety: kółka zostają widoczne (żadne nie jest
  zaznaczone), wybranie koloru wyłącza kolory z tapety. Dawniej wybór znikał.

### Naprawione
- Przypomnienia o lekcjach: Android kasuje alarmy przy aktualizacji aplikacji i restarcie
  telefonu - przypomnienie wracało dopiero przy najbliższej synchronizacji (do 15 min), więc
  tuż po aktualizacji mogło przepaść. Teraz od razu (także po zmianie czasu i strefy).
- Widżet „Plan dnia” nie pokazywał, ile zostało do końca trwającej lekcji.
- Zastępstwa: synchronizacja kasowała wszystkie zastępstwa od dziś i wstawiała tylko te ze
  strony. Gdy szkoła publikowała zastępstwa na jutro w trakcie dzisiejszych lekcji, dzisiejsze
  znikały z planu. Teraz zastępowane są tylko dni pokazane na stronie.
- Zastępstwa: dzień, w którym szkoła odwołała wszystkie zastępstwa (nagłówek dnia bez wpisów),
  był ignorowany i stare wpisy zostawały.
- Plan lekcji: nowy plan opublikowany z wyprzedzeniem („Obowiązuje od: …”) trafiał od razu do
  bieżącego tygodnia. Teraz dni przed tą datą zachowują dotychczasowy plan.
- Błąd serwera szkoły i brak połączenia (plan, zastępstwa, oba kanały ogłoszeń) liczyły się jako
  udana synchronizacja - bez komunikatu, choć nic nie zostało pobrane.
- Komunikaty błędów: zamiast technicznych („Unable to resolve host…”, „HTTP 503…”) - „Brak
  połączenia z internetem albo ze stroną szkoły” i „Strona szkoły chwilowo nie odpowiada”.

## [0.6.5-beta] - 2026-09-30 (18)

### Dodane
- Trwająca lekcja w planie: obramowanie, „zostało X min” i pasek postępu (jak na stronie
  głównej i w widżetach).
- Zakładka Zastępstwa: „Pokaż zastępstwa innych grup” - zastępstwa klasy dla grup, do których
  nie należysz, są ukryte, ale można je podejrzeć (przygaszone).

### Zmienione
- Czas do lekcji (plan, strona główna, widżety, kafelek): tylko w przerwie (luka do 30 min) albo
  w ostatnich 30 minutach przed lekcją. W okienku (np. lekcja innej grupy) i przed pierwszą
  lekcją - dopiero 30 min przed nią (widżet pokazywał 60 min).
- Powiadomienie o zastępstwie: tytuł „Zastępstwo: Jutro, 7. lekcja · przedmiot”, treść jak
  w zakładce Zastępstwa, przedmiot z Twoją nazwą (bez sufiksu grupy).
- Grupy WF w wyborze grup i w planie: „Grupa 1”/„Grupa 2” zamiast „j1”/„j2”.
- Zastępstwo znika z zakładki Zastępstwa, strony głównej i widżetu po końcu SWOJEJ lekcji
  (dawniej z zakładki dopiero po wszystkich lekcjach dnia); w planie lekcji zostaje.

### Naprawione
- Plan lekcji: w trakcie lekcji następna lekcja pokazywała „Za 52 min” (odliczanie przez całą
  trwającą lekcję); to samo strona główna w okienku przed zastępstwem.
- Widżet: odliczanie przed pierwszą lekcją się nie pojawiało (następne odświeżenie było
  zaplanowane dopiero na początek lekcji) - teraz widżet odświeża się 30 min przed lekcją.
- Powiadomienia o zastępstwach, które już minęły (np. wczorajsze albo poranne odczytane po
  południu) - nie są już wysyłane, także przez push.
- Zastępstwo za lekcję innej grupy wisiało na stronie głównej do końca dnia.
- Pozostałe minuty zaokrąglane w górę („1 min” zamiast „0 min” tuż przed dzwonkiem).

## [0.6.4-beta] - 2026-09-30 (17)

### Naprawione
- **Krytyczne: gubione zastępstwa.** Parser rozpoznawał wiersze strony zastępstw po nazwach
  klas CSS (st7/st10), które Optivum nadaje od nowa przy każdym eksporcie. 30.09.2026 z 32
  zastępstw odczytane zostało 1 - pozostałe nie trafiały ani do aplikacji, ani do powiadomień
  (także push z watchera). Teraz rozpoznawanie po strukturze tabeli, z testem na prawdziwej
  stronie szkoły.

## [0.6.3-beta] - 2026-09-30 (16)

Płynny interfejs: bez migania przy przełączaniu zakładek i otwieraniu ekranów.

### Naprawione
- Przejście do dalszej zakładki (np. ze strony głównej do Ustawień) pokazywało przez ułamek
  sekundy zakładkę pośrednią - teraz krótkie przenikanie; do sąsiedniej - przesunięcie jak dotąd.
- Plan pokazywał najpierw poprzedni dzień, a potem przeskakiwał na dzisiejszy/następny - dzień
  startowy liczony jest z wyprzedzeniem (przy wyjściu z planu), a gdy musi się zmienić na
  ekranie, zmienia się płynnie.
- Widok tygodnia migał widokiem dnia przy otwarciu planu; nazwy i kolory przedmiotów migały
  domyślnymi przy starcie aplikacji.
- Ekrany (strona główna, zastępstwa, ogłoszenia, Ustawienia, grupy) pokazywały przez chwilę stan
  pusty („Brak zastępstw”, przełączniki w domyślnym położeniu) przed właściwymi danymi.
- Kółka i karty ładowania pojawiały się na ułamek sekundy - teraz dopiero, gdy wczytywanie
  trwa dłużej niż 0,4 s.

## [0.6.2-beta] - 2026-09-30 (15)

Poprawki z analizy wszystkich 29 planów oddziałów ZSE (stan z 30.09.2026).

### Zmienione
- Zajęcia łączone bez nauczyciela na stronie (np. WF j2, religia) pokazują w planie, widżetach
  i przypomnieniach „łączona z 1A” albo „grupa łączona”.

### Naprawione
- Brakujące lekcje: komórki planu wpisane w Optivum zwykłym tekstem (np. „St WP1 zaj wojskowe”
  w klasach F, „5B,5D zaj uni”) były pomijane - 19 lekcji w 7 klasach. Są rozpoznawane
  (nauczyciel, sala, oddziały), a „---” traktowane jako brak lekcji.
- „zaj.woj.@”: znak braku sali („@”) doklejał się do nazwy przedmiotu.
- Testy regresji na prawdziwych planach szkoły.

## [0.6.1-beta] - 2026-09-30 (14)

### Dodane
- Wybór grupy WF. Zajęcia łączone z inną klasą (np. „wf-j2 #1AF” w 1F) były dotąd czytane
  jako przedmiot „#1AF”, więc grupa WF nie pojawiała się w wyborze grup. Podział na grupy WF
  jest teraz wykrywany automatycznie.
- Aktualizacje w aplikacji (wersja z GitHuba): „Aktualizuj” pobiera APK z paskiem postępu,
  sprawdza sumę SHA-256, nazwę pakietu i numer wersji, po czym otwiera instalator systemu.
- Anulowanie zmian w wyborze grup w Ustawieniach („Anuluj” / „Zapisz”, pytanie przy wyjściu
  z niezapisanymi zmianami).

### Zmienione
- Przezroczystość widżetów ustawiana suwakiem, od 0 do 100%.
- Strona główna: dotknięcie karty najbliższej lekcji otwiera plan, a zastępstwa - zakładkę
  Zastępstwa.
- Nowa wersja sprawdzana przy każdym powrocie do aplikacji (najwyżej co 12 godzin), nie tylko
  przy jej uruchomieniu; „Później” odkłada informację o wersji na 3 dni zamiast na zawsze.

### Naprawione
- Przedmiot „#1AF” zamiast „wf-j2” w planie klas z zajęciami łączonymi.
- Odbiornik przypomnień z limitem czasu - zawieszona baza nie blokuje systemu.

## [0.6.0-beta] - 2026-09-29 (13)

Pierwsza wersja beta: zestaw funkcji zamrożony do wydania 1.0, dalsze wersje 0.6.x to poprawki.

### Dodane
- Przypomnienia przed lekcją: przed pierwszą lub każdą lekcją, 5-30 minut wcześniej,
  z salą i nauczycielem albo zastępcą; nie wypadają w trakcie poprzedniej lekcji.
- Ciche godziny: powiadomienia w wybranym przedziale przychodzą bez dźwięku i wibracji.
- Własne nazwy i kolory przedmiotów (wspólne dla wszystkich grup przedmiotu) - w planie,
  na stronie głównej i w widżetach.
- Kolor akcentu aplikacji i widżetów: niebieski, fioletowy, różowy, czerwony, zielony albo
  własny kolor z próbnika; odcienie dobierane automatycznie z czytelnym kontrastem.
- Wybór ekranu startowego (automatycznie, strona główna, plan, zastępstwa).
- Widżety: krycie tła, pokazywanie nauczyciela i sali.
- Rozpoznawanie zwolnień z lekcji („Uczniowie zwolnieni do domu”, „przychodzą później”):
  nie liczą się do przypomnień, końca lekcji ani inteligentnego startu.
- Raporty awarii (udostępnij lub zgłoś na GitHubie - nic nie jest wysyłane samo),
  „Zgłoś problem” i sekcja „Działanie w tle” w Ustawieniach.
- Wykrywanie zmiany układu strony szkoły z planem - zapisany plan zostaje nietknięty.
- CI na GitHubie: testy i build wersji F-Droid przy każdym pushu.

### Zmienione
- Plan: dzień startowy (dziś, po lekcjach następny) przy każdym wejściu w plan i powrocie
  do aplikacji; widok tygodnia przewija się do tego dnia; tryb dnia/tygodnia jest pamiętany.
- Plan zawsze w zwartym widoku; strzałki dnia obok przycisku odświeżania.
- Zakładka Zastępstwa: dzisiejsze wpisy znikają po lekcjach (zostają w planie).
- Grupy: w „Dostosuj osobno” najpierw religia i WF.
- Ustawienia uporządkowane; wybór klasy w oknie zamiast listy.
- Jasny motyw: mocniejszy akcent (kontrast 4,8:1), zaznaczenia w kolorze akcentu,
  widoczne wyłączone przełączniki.

### Naprawione
- Przewijanie lekcji dnia przypadkiem przełączało na następny dzień.
- Widżety nie odświeżały się od razu po zmianie ustawień.
- Po powrocie do aplikacji po lekcjach plan nadal pokazywał bieżący dzień zamiast następnego.

## [0.5.0-alpha] - 2026-09-28 (12)

### Dodane
- Przesuwanie palcem w lewo i prawo między sekcjami, dolny pasek podąża za palcem.
- Plan lekcji jako pionowe strony dni i tygodni: w górę następny dzień, w dół poprzedni.
  Po ostatniej lekcji plan otwiera się od razu na kolejnym dniu szkolnym.
- Grupy: szybki wybór dla całego podziału (np. „1/2” dla wszystkich przedmiotów dzielonych
  na dwie grupy) oraz opcja „Wszystkie” przy każdym przedmiocie.
- Strona główna: pasek postępu trwającej lekcji i przerwy, „Zostało X min”, „Lekcja za X min”,
  „Następna lekcja · Jutro”, informacja o dostępnej nowej wersji.
- Nowy widżet „Zastępstwa”. Widżety w kolorach motywu aplikacji lub tapety (Android 12+),
  z przerwami, paskiem postępu i uwagami do zastępstw.
- Kafelek „Następna lekcja” w szybkich ustawieniach.
- Inteligentny start: w godzinach lekcji aplikacja otwiera się na planie (do wyłączenia).
- Ogłoszenia: wyszukiwanie i starsze wpisy z archiwum strony szkoły.
- Ustawienia: kolory z tapety, „Wyczyść dane podręczne”, ręczne sprawdzanie aktualizacji.
- Rozwijane powiadomienia o zastępstwach z przyciskiem „Pokaż w planie”.
- Wariant `foss` bez usług Google (pod F-Droid) i metadane `fastlane`.

### Zmienione
- Zastępstwa: na pierwszym planie nauczyciel zastępujący, pod nim sala; uwagi ze strony
  szkoły widoczne w planie, na stronie głównej i w widżetach.
- Zakładka Zastępstwa pokazuje wszystkie dzisiejsze zastępstwa przez cały dzień.
- „Start” przemianowany na „Strona główna”.
- Odświeżanie planu przyciskiem w pasku zamiast gestu pociągnięcia.
- Ogłoszenia przechowywane przez 2 lata.
- Obliczenia przeniesione poza wątek interfejsu - płynniejsze przewijanie.

### Naprawione
- Ucięte godziny i numery lekcji przy powiększonej czcionce systemowej.
- Ucięte etykiety dolnego paska - rozmiar dopasowuje się do miejsca.
- Losowe kolorowe tła wierszy w widżecie „Plan dnia”.
- Wieczne kółko ładowania tygodnia bez internetu.
- Plan i strona główna nie przechodziły same na nowy dzień po północy.

## [0.4.0-alpha] (11)

### Dodane
- Widżety „Następna lekcja” i „Plan dnia”, odświeżane z dzwonkiem.
- Plan lekcji: przesuwanie palcem w lewo i prawo zmienia dzień lub tydzień.
- Przygotowanie do wydań podpisanych kluczem release.

### Naprawione
- Aktualizacje nie kasują już lokalnych danych aplikacji.

Starsze wersje (0.1.0 - 0.3.1-alpha) nie są opisane w tym pliku.

[Niewydane]: https://github.com/stasolejnik/elektron/compare/v1.2.0-beta3...HEAD
[1.2.0-beta3]: https://github.com/stasolejnik/elektron/releases/tag/v1.2.0-beta3
[1.2.0-beta2]: https://github.com/stasolejnik/elektron/releases/tag/v1.2.0-beta2
[1.2.0-beta1]: https://github.com/stasolejnik/elektron/releases/tag/v1.2.0-beta1
[1.1.0]: https://github.com/stasolejnik/elektron/releases/tag/v1.1.0
[1.0.5]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.5
[1.0.4]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.4
[1.0.3]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.3
[1.0.2]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.2
[1.0.1]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.1
[1.0.1-beta1]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.1-beta1
[1.0.0]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0
[1.0.0-rc7]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc7
[1.0.0-rc6]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc6
[1.0.0-rc5.1]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc5.1
[1.0.0-rc5]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc5
[1.0.0-rc4]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc4
[1.0.0-rc3]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc3
[1.0.0-rc2]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc2
[1.0.0-rc1]: https://github.com/stasolejnik/elektron/releases/tag/v1.0.0-rc1
[0.6.6-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.6-beta
[0.6.5-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.5-beta
[0.6.4-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.4-beta
[0.6.3-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.3-beta
[0.6.2-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.2-beta
[0.6.1-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.1-beta
[0.6.0-beta]: https://github.com/stasolejnik/elektron/releases/tag/v0.6.0-beta
[0.5.0-alpha]: https://github.com/stasolejnik/elektron/releases/tag/v0.5.0-alpha
[0.4.0-alpha]: https://github.com/stasolejnik/elektron/releases/tag/v0.4.0-alpha
