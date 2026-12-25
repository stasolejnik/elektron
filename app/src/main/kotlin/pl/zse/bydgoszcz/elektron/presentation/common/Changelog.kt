package pl.zse.bydgoszcz.elektron.presentation.common

import pl.zse.bydgoszcz.elektron.BuildConfig

object Changelog {

    data class Entry(val versionCode: Int, val versionName: String, val items: List<String>)

    // Kolejność jak w CHANGELOG.md, od najważniejszych dla ucznia. Przy wydaniu
    // przenieś tę listę do entries z właściwym kodem i nazwą wersji.
    val unreleased: List<String> = listOfNotNull(
        "Plan i przypomnienia uwzględniają godzinę zawieszenia zajęć. Skrócone godziny widać też w planach nauczycieli, sal i w „Wolnych salach”.",
        "Informacja szkoły o części uczniów, jednych zajęciach, innym dniu albo samym początku dnia nie zawiesza już pozostałych lekcji. Aplikacja rozumie też odwołanie skróconych lekcji i zapis „w czwartek i piątek”.",
        "Zwolnienie jednej grupy nie odwołuje już lekcji pozostałym uczniom. Przypomnienia, widżety, kafelek i Start pokazują ich zajęcia z dopiskiem „Grupa 1 nie ma zajęć”. Start pokazuje też pełną liczbę zastępstw i odróżnia brak danych od braku zastępstw.",
        "Zastępstwo jednej grupy ma podany jej numer w planie, przypomnieniach, widżetach i na Starcie. Gdy każda grupa ma własne zastępstwo, widać oba.",
        "Lekcja przeniesiona przez szkołę na inny termin pojawia się w nowym miejscu planu, przypomnień, widżetów i Startu, z dopiskiem „Przeniesiona z 8. lekcji”. Dawniej tylko znikała ze starego.",
        "Gdy nauczyciel prowadzi swoją lekcję wcześniej, np. „za ostatnią lekcję”, aplikacja nie zapowiada jej drugi raz o zwykłej godzinie, a dzień kończy się o właściwej porze.",
        "Wpis dla kilku klas naraz, np. „1A-j2,1B-j2 - Uczniowie przychodzą później”, trafia do każdej wymienionej klasy i grupy. Dawniej druga klasa go nie widziała, a pierwsza miała odwołaną całą lekcję.",
        "Lekcja zostaje w planie i przypomnieniach, gdy szkoła wpisze „Okienko dla uczniów”, a w uwagach poda zajęcia, np. złączenie grup. Zwolnienie części uczniów, np. niechodzących na religię, nie odwołuje lekcji pozostałym.",
        "Gdy strona z planem nie działa, nadal widzisz zastępstwa swojej klasy i dostajesz o nich powiadomienia. Bez zapisanego planu Start, widżety i kafelek piszą o tym wprost, zamiast „Brak lekcji”.",
        "Powiadomienie na żywo podaje nową salę albo informację szkoły, np. „Zajęcia Świetlicowe”, zamiast sali z planu.",
        "Zastępstwo wycofane przez szkołę znika też wtedy, gdy klasa nie ma w tym dniu lekcji.",
        "14 października, w Dzień Edukacji Narodowej, plan pokazuje dzień wolny. Nie ma wtedy przypomnień ani odliczania do dzwonka.",
        "Po lekcjach plan otwiera kolejny dzień nauki, a w wakacje zostaje na bieżącym dniu. Widżety i kafelek pokazują następną lekcję także przed feriami.",
        "Lekcja otwarta ze strony głównej następnego dnia lub wieczorem pokazuje właściwy dzień planu.",
        "W planach nauczycieli i sal kolejny plan otwiera się na oglądanym dniu, a „Wstecz” do niego wraca. „Wolne sale” uwzględniają zastępstwa pobrane przy otwartej liście. Oglądany dzień nie przeskakuje po zmianie godzin lekcji. Opiekunów widać też przy salach 302, 303, 306, pc5 i W-5.",
        "Gdy nie uda się odświeżyć danych, od razu widać powód: w planie na dole ekranu, a na Starcie i w Zastępstwach nad listą. Dawniej komunikat bywał poza ekranem. Ta sama przyczyna błędu planu i zastępstw to teraz jeden komunikat.",
        "Zakładki reagują na każde dotknięcie. Dawniej przy szybkim przełączaniu drugie dotknięcie przepadało, a dwa szybkie dotknięcia tej samej zakładki jej nie otwierały. Po otwarciu „Więcej” przyciemnia się cały ekran, także pasek stanu.",
        "Przejazdy odnajdują pomijane kursy z wybranego przystanku i do niego. Po nieudanym wyszukiwaniu „Spróbuj ponownie” i dotknięcie karty na Starcie od razu sprawdzają jeszcze raz.",
        "Powiadomienia o zastępstwach i notatkach pokazują datę i znikają po lekcji. Przypomnienie otwiera szczegóły lekcji.",
        "„Pokaż w planie” zamyka powiadomienie o zastępstwie, a otwarcie aplikacji z listy ostatnich nie wraca do starej lekcji. Zmiana samej interpunkcji w informacji szkoły nie wysyła powiadomienia.",
        "Powiadomienie o informacji szkoły przychodzi także wtedy, gdy zamkniesz aplikację w trakcie odświeżania. Nie powtarza się, gdy informacja na chwilę zniknie ze strony, i nie zawiera samego nagłówka „UWAGA:”.",
        "Eksperymentalny motyw „Szkło” z rozmytym tłem i regulacją przezroczystości. Zachowuje wybrany kolor tła, akcentu i zastępstw. Włączysz go w Ustawieniach → Wygląd.",
        "Dotknięcie lekcji w widżecie otwiera plan na jej dzień. W Ustawieniach → Widżety → Po dotknięciu lekcji możesz wybrać szczegóły.",
        "W Ustawieniach → Powiadomienia → Notatki do lekcji wybierzesz, z ilu poprzednich dni zachować notatki (0, 1, 3, 7, 14 lub 30). Domyślnie wszystkie zostają.",
        "Krótkie wyjaśnienia w całej aplikacji możesz ukryć: Ustawienia → Wygląd → Pokazuj podpowiedzi. Panel „Więcej” jest wtedy tak szeroki, jak wymaga liczba ikon.",
        "Udostępniany plan pomija ukryte lekcje i oznacza dni wolne, skrócone lekcje oraz zawieszone zajęcia. Udostępnianie wszystkich widocznych zastępstw obejmuje też wpisy bez przypisanej klasy.",
        "Na Androidzie 17 widżet Plan dnia od razu pokazuje zmianę przezroczystości i motywu oraz aktualny nagłówek. Dawniej były spóźnione o jedno odświeżenie.",
        "Widżet Przejazdy sprawdza kursy automatycznie tylko w dni z lekcjami. W pozostałe dni możesz go odświeżyć ręcznie. Działa też przy odległym przystanku wybranym przy szkole i nie liczy zapasu do lekcji z następnego dnia.",
        "Widżet Przejazdy skuteczniej odświeża się w tle na nowszych wersjach Androida.",
        "Okno pojazdu samo pokaże pozycję, gdy BUSearch zacznie śledzić kurs. Przy braku nowych danych podaje godzinę ostatniej pozycji.",
        "Zastępstwo dodane w chwili, gdy aplikacja odświeżała dane, nie czeka już na kolejne odświeżenie. Na Androidzie 8-11 pobieranie zastępstw po powiadomieniu ze szkoły poprawnie się ponawia.",
        "„Pokaż więcej” w Ogłoszeniach lepiej radzi sobie z zapisanymi wpisami, a przerwa techniczna strony szkoły nie wygląda już jak koniec archiwum. Zdjęcia z subdomen szkoły są widoczne w artykułach.",
        "Starsze ogłoszenia z „Pokaż więcej” nie znikają po odświeżeniu i mają właściwe daty, także po chwilowym braku sieci.",
        "Ogłoszenie poprawione przez szkołę pobiera się od nowa po otwarciu. Kolumny tabel mają szerokość dopasowaną do treści, a gdy całe słowa się nie mieszczą, tabelę można przesunąć w bok.",
        "Z treści ogłoszeń nie znikają już odnośniki i obrazki podobne do nawigacji strony, np. „Następny termin”.",
        "Otwierają się także ogłoszenia bez daty publikacji. Pusta lista podaje przyczynę, np. brak internetu, a karta informacji szkoły sygnalizuje brak obrazka.",
        "Otwarte ogłoszenie nie zasłania już ekranu wybranego z widżetu. Widżety lepiej reagują na zmianę wielkości czcionki.",
        "Przy zajęciach w dwóch grupach widać obu nauczycieli, tak jak obie sale.",
        "Klawiatura nie zasłania już wyników wyszukiwania. W poziomie i przy największych literach jest na nie więcej miejsca.",
        "W widoku tygodnia przy dużej czcionce jest więcej miejsca na nazwy lekcji. Poprawiliśmy kontrast w jasnym motywie, także kolorowych napisów, i odstępy w poziomie.",
        "Przy dużych literach mieszczą się tytuły ekranów, podpisy dolnego paska i przełączników, opisy w Ustawieniach i sala w karcie „Potem”. W tygodniu długie nazwy łamią się po kropce lub podkreśleniu. W poziomie widać cały kod QR i oba suwaki wyboru koloru.",
        "Na małym ekranie i przy dużych literach nazwy lekcji, sal i przystanków na listach są widoczne w całości, bez łamania słów w środku. W tygodniu przy zwykłej wielkości liter mieszczą się też długie nazwy, np. „matematyka”, a przy skróconej lekcji widać także zastępcę. Długie okno z pytaniem, np. o usunięcie danych, można przewinąć do końca.",
        "Lżejsze przyciski „Pokaż wcześniejsze” i „Pokaż więcej”. Uwagi szkoły w szczegółach lekcji są oddzielone kreską, a przyciski usuwania mają kolor czerwony.",
        "Czytnik ekranu podaje w tygodniu dni wolne i zawieszone zajęcia oraz pozwala przechodzić między nagłówkami. Szczegóły lekcji, notatki i ogłoszenie przewijane czytnikiem albo klawiaturą zostają na ekranie. Dawniej okno mogło zniknąć i blokować aplikację, także przycisk Wstecz.",
        "Przy wklejaniu długiej notatki aplikacja wstawia tyle tekstu, ile się mieści, i informuje o limicie.",
        "Przyciski „Dalej” i „Pomiń” w przewodniku po aplikacji reagują na każde dotknięcie. W poziomie i przy dużych literach widać je w całości, a przewodnik wskazuje właściwe miejsce. Wybór klasy i grup ma krótsze opisy. Przejazdy od razu wyjaśniają, które przystanki wybrać.",
        "Okno „Google ogranicza otwartość Androida” pojawia się tylko do 15 stycznia 2027.",
        "Okno „Zgłoś problem” podaje, co jest w raporcie.",
        if (BuildConfig.UPDATE_CHECK) "Po przekroczeniu limitu zapytań do GitHuba sprawdzanie aktualizacji podaje właściwy powód zamiast „HTTP 403”. Kartę z nową wersją widać na Starcie od razu, bez przewijania w górę." else null
    )

    val entries: List<Entry> = listOf(
        Entry(51, "1.2.0-beta3", listOf(
            "W szczegółach możesz ukryć jedną lekcję bez wyłączania całego dnia. Dotknij ukrytego wiersza lub przyciemnionego kafelka, żeby ją przywrócić.",
            "Własne nazwy nauczycieli. W Ustawieniach wybierz Plan lekcji → Przedmioty i nauczyciele. Na liście są osoby z Twoich grup, a wyszukiwanie obejmuje całą szkołę.",
            "Uwagi pod zastępstwem mają całą szerokość karty. Dopiski dla poszczególnych grup widać w osobnych wierszach.",
            "Godziny publikacji i aktualizacji z podpisem autora nie pojawiają się już jako informacje szkoły.",
            "W Przejazdach możesz doładować kolejne kursy od razu po odświeżeniu listy.",
            "Eksport do kalendarza pamięta wybrany plan po obrocie telefonu w oknie zapisu. Brakujący tydzień korzysta z wcześniejszego planu.",
            "Poprawione nazwiska nauczycieli widać bez ponownego pobierania lekcji.",
            "Po błędzie odczytu możesz ponownie otworzyć ogłoszenie. Aplikacja informuje, gdy zakładka się zapisała, ale treść jest niedostępna offline.",
            "W Moich notatkach łatwiej otworzysz lekcję. Przed usunięciem notatki zobaczysz przedmiot i datę.",
            "Przy dużej czcionce przyciski w notatkach i eksporcie planu układają się w kolejnych wierszach.",
            "Widżet dodasz przyciskiem z plusem. W ustawieniach są krótsze podpowiedzi i mniejsze przyciski pomocnicze."
        )),
        Entry(50, "1.2.0-beta2", listOf(
            "Własny dzień wolny. „Pokaż zwykły plan” odsłania lekcje bez włączania przypomnień. W tygodniu lekcje są przyciemnione jak w święta.",
            "Plany szkoły pamiętają wyszukiwanie i miejsce na liście. W planach sal i nauczycieli przełączysz dzień i tydzień tak jak w planie klasy.",
            "Przejazdy zmieniają kolejność kursów dopiero po zakończeniu przewijania. Po zmianie trasy wyniki zaczynają się od góry.",
            "Przy przełączaniu dnia i tygodnia wczytane lekcje pozostają na ekranie. Ikona oka nie przygasa.",
            "Przypomnienia o lekcjach nie powtarzają się przy synchronizacji. Po zmianie klasy liczy się nowy plan.",
            "Jeśli w tabeli szkoły brakuje numeru lekcji, numer się powtarza lub godziny są błędne, zostaje poprzedni plan.",
            "Wolne sale zmieniają dzień o północy. Przejazdy uwzględniają zmianę czasu i pokazują aktualną trasę pojazdu.",
            "Po wyjściu z Ulubionych od razu widzisz pierwszą stronę ogłoszeń.",
            "Przy dużej czcionce w planie tygodnia widać obie cyfry daty i pełne skróty miesięcy."
        )),
        Entry(49, "1.2.0-beta1", listOfNotNull(
            "Własny dzień wolny. W widoku dnia dotknij oka przy dacie, żeby ukryć lekcje i wyłączyć przypomnienia. Dotknij ponownie, żeby je przywrócić.",
            "Powiadomienie, gdy szkoła wycofa zastępstwo Twojej klasy i grupy przed końcem lekcji.",
            "Plakietki „Nowe” i „Zmienione” przy zastępstwach od ostatniego otwarcia zakładki.",
            "Przy zajęciach łączonych aplikacja sprawdza też plan nieobecnego nauczyciela. Informacje szkoły z nazwą klasy widzą uczniowie tej klasy.",
            "W szczegółach lekcji najpierw zobaczysz zastępstwo, a pod nim pierwotny plan. Obok godzin sprawdzisz, ile minut trwa lekcja.",
            "Jeśli notatka zmieniła się od otwarcia, możesz skopiować szkic bez nadpisywania nowszej treści.",
            "Ulubione ogłoszenia zachowują treść offline po odtworzeniu z kopii i po zmianie adresu w archiwum.",
            "Skrócone lekcje dla wybranych klas nie zmieniają godzin dla całej szkoły.",
            "Powiadomienia także po zmianie samych uwag zastępstwa, bez powtarzania tego samego wpisu bez klasy.",
            "Plan, przypomnienia i dojazdy według czasu w Polsce także za granicą.",
            "Wybór klasy, grup i koloru przedmiotu można przewijać w poziomej orientacji ekranu i przy dużej czcionce.",
            "Po restarcie telefonu widżety planują odświeżanie bez czekania na przypomnienia.",
            "Wolne sale odświeżają się po północy i po zmianie lekcji.",
            "Zapisane kursy w Przejazdach pozostają widoczne podczas odświeżania.",
            "Poprawione tabele i polskie znaki w ogłoszeniach. Mniejsze zużycie pamięci przy długich tekstach.",
            "Ogłoszenia po zmianie sieci sprawdzają połączenie. Bez internetu przycisk „Pokaż więcej” korzysta z zapisanej listy.",
            if (BuildConfig.UPDATE_CHECK) "Po zmianie kanału aktualizacji zobaczysz wynik dla wybranego kanału." else null,
            "Błędy odczytu notatek i ulubionych nie ujawniają ich treści w logach. Raport pomija też błędy Przejazdów.",
            "Gdy Android blokuje przeglądarkę lub pocztę, aplikacja pozostaje otwarta.",
            "Skróty po przytrzymaniu ikony mieszczą się w limicie telefonu. Po przerwaniu zmiany ikony aplikacja usuwa duplikat przy następnym uruchomieniu.",
            "Czytnik ekranu na kafelku najbliższej lekcji pomija nieaktualne informacje i nie powtarza czasu na Androidzie 8 i 9."
        )),
        Entry(48, "1.1.0", listOf(
            "Plany nauczycieli i sal - ikona budynku nad planem; dotknięcie lekcji pokazuje szczegóły i zastępstwa",
            "Wolne sale na wybraną lekcję, od razu z zapisanych planów",
            "Eksport lekcji do kalendarza (Plan → Udostępnij)",
            "Skrócone lekcje z informacji szkoły: godziny z rozkładu zajęć skróconych",
            "Możliwe zastępstwo: zastępstwo bez klasy, które pasuje nauczycielem i numerem do Twojej lekcji",
            "Zastępstwo bez klasy, w którego uwagach jest Twoja klasa, trafia do Twojego planu",
            "Widżety odliczają czas do końca lekcji także przy oszczędzaniu energii",
            "Widżety Następna lekcja i Przejazdy pokazują wszystkie wiersze (kolejna lekcja, szósty kurs)",
            "Usuń wszystkie dane: aplikacja jak po instalacji (Ustawienia → Dane)",
            "Ogłoszenia bez internetu: cała zapisana lista",
            "Tablet i telefon w poziomie: pasek nawigacji z boku ekranu",
            "Przejazdy: szybsze sprawdzanie kursów ze „Szkoły”, bez internetu komunikat po ok. 2 s",
            "Plan i Przejazdy czytelniejsze przy dużej czcionce",
            "Informacja szkoły bez samej godziny publikacji i bez powtórnych powiadomień po poprawce zapisu",
            "Zgłoś problem: więcej informacji o widżetach"
        )),
        Entry(45, "1.0.5", listOf(
            "Zastępstwa bez przypisanej klasy (np. WF łączony) w zakładce Zastępstwa; powiadomienia o nich włączysz w Ustawieniach",
            "Informacja szkoły zawsze w całości, razem z obrazkami",
            "Kolor zastępstw do wyboru, także własny, z podglądem (Ustawienia → Wygląd)",
            "Widżet Plan dnia na Androidzie 17: widać lekcje, lista się przewija, działa ciemny motyw i przezroczystość",
            "Widżety: „Zostało X min” co do minuty, jak w powiadomieniu na żywo",
            "Widżety po restarcie telefonu od razu z treścią",
            "Przejazdy: spóźniony autobus albo tramwaj zostaje na liście do faktycznego odjazdu",
            "Od 16 grudnia: nowe zasady Google dotyczące instalowania aplikacji i dlaczego eLektron nie będzie w nich rejestrowany",
            "Zastępstwa: bez „Brak zastępstw”, gdy dzisiejsze zastępstwa już minęły",
            "Nieobsadzony etat widać jako „wakat”",
            "Widżet Plan dnia pierwszy na liście widżetów",
            "Przejazdy pobierają mniej danych"
        )),
        Entry(41, "1.0.4", listOf(
            "Przejazdy: dotknij kursu, aby zobaczyć, gdzie jest teraz autobus albo tramwaj",
            "Przewodnik po aplikacji przy pierwszym uruchomieniu (także w Ustawieniach → O aplikacji)",
            "Przycisk „Więcej” na dolnym pasku: ikony przeciągasz jak w folderze (Ustawienia → Pasek nawigacji)",
            "Poleć aplikację: kod QR i udostępnianie (Ustawienia → O aplikacji)",
            "Kolejna lekcja pod najbliższą na stronie głównej (Ustawienia → Strona główna)",
            "Widżet Przejazdy sam pobiera kursy i ma nowy, spokojniejszy wygląd",
            "Widżety dodasz jednym dotknięciem w Ustawieniach → Widżety",
            "Powiadomienie na żywo: czas na wyspie na telefonach Xiaomi, Redmi i POCO",
            "Nowy adres kontaktowy: elektron@tuta.com",
            "Gdy część klasy idzie do domu, a część zostaje w szkole, lekcja nie znika z planu",
            "Zastępstwa bez sali (np. przy złączeniu grup) nie znikają",
            "Niepełna lista klas na stronie szkoły nie odznacza Twojej klasy",
            "Klasy piąte: bez przypomnień i powiadomienia na żywo po zakończeniu zajęć w kwietniu",
            "Otwarcie aplikacji zawsze sprawdza zastępstwa, także nocą i w dni wolne",
            "Przejazdy: odświeżanie przeciągnięciem w dół, prostsza karta i „Szkoła” na liście przystanków",
            "Strona główna: „Jutro wolne” przed świętem i data przy lekcji za ponad tydzień",
            "Zajęcia łączone i nazwy przedmiotów w notatkach czytelniej opisane",
            "Informacje szkoły: godzina publikacji z literówką nie trafia do treści",
            "Ustawienia wracają do głównej listy po zmianie zakładki"
        )),
        Entry(39, "1.0.3", listOf(
            "Nowe logo - ikona granatowa albo cyjanowa (Ustawienia → Wygląd)",
            "Przejazdy pokazują wszystkie kursy z Twojego przystanku i korzystają z nowego API BUSearch",
            "Karta dojazdu: o której jesteś na przystanku przy szkole i ile zapasu do lekcji",
            "Zastępstwa: najpierw lekcja na zastępstwie, pod nią nauczyciel zastępujący",
            "Informacje szkoły (np. zamiana sal) w ogłoszeniach; powiadomienia o nich domyślnie wyłączone",
            "Bez powiadomień o samej godzinie publikacji informacji szkoły",
            "Okienka i przeniesione lekcje nie liczą się jako lekcje: bez przypomnień, z właściwym końcem lekcji",
            "Po przenumerowaniu klas aplikacja poprosi o ponowny wybór także przy planie pobieranym w tle",
            "Powiadomienie na żywo: czas w kapsule na pasku stanu także na telefonach realme, OPPO i OnePlus",
            "„Zgłoś problem” pokazuje, czy odliczanie powiadomienia na żywo może być na pasku stanu (Android 16+)",
            "Powiadomienie „Wybierz klasę ponownie” otwiera aplikację po dotknięciu",
            "Bez przypomnień o notatkach przed lekcjami w dni wolne",
            "Wakacje od piątku po 20 czerwca, jak w rozporządzeniu",
            "Nowy widżet Przejazdy: najbliższe kursy rano do szkoły, po lekcjach ze szkoły",
            "Przejazdy od najbliższego kursu; opcjonalnie dojazd na czas przed lekcją (Ustawienia → Przejazdy)",
            "Przejazdy: opcja „Także inne przystanki przy szkole”",
            "Czytelniejsze powiadomienia o zastępstwach i przypomnienia z nazwą lekcji",
            "Zwolnienie do domu tylko jednej grupy nie odwołuje lekcji całej klasie",
            "Jednolite daty, numer sali bez łamania linii, plan tygodnia bez dzielenia słów",
            "W dni bez lekcji zastępstwa sprawdzane rzadziej (co 45 min)",
            "Ferie zimowe 2027/2028: 17-30 stycznia",
            "Strona główna mówi, że dziś jest dzień wolny; nauczyciele i grupy WF zapisane jednolicie"
        )),
        Entry(38, "1.0.2", listOfNotNull(
            "Przejazdy (dawniej Odjazdy): rano dojazd z Twojego przystanku na najbliższą lekcję - kiedy będziesz w szkole, ile zapasu i ostatni kurs, którym zdążysz; od połowy dnia lekcji powrót ze szkoły z godziną wyjścia",
            "Przejazdy: opóźnienia na żywo („+3 min”, „2 min wcześniej”), dowolny przystanek przy szkole (domyślnie „Szkoła”), w karcie linia i przystanek, na którym wysiadasz",
            "Dni wolne: w święta, przerwy, ferie i wakacje bez przypomnień i powiadomienia na żywo, plan pokazuje dzień wolny",
            "Powiadomienia o informacjach szkoły ze strony zastępstw, np. o skróconych lekcjach",
            "Nowe Ustawienia: na górze klasa i grupy, pod nimi kategorie z własnymi stronami",
            "Kolor tła: gotowe (Grafit, Ciepły, Morski, Leśny) albo własny odcień i nasycenie tła i kart",
            "Czas do końca lekcji na stronie głównej i w widżecie Plan dnia (Ustawienia → Strona główna)",
            "Kilka grup jednego przedmiotu naraz - przycisk „Wybierz kilka grup” przy przedmiotach z trzema grupami i więcej",
            // Wersja F-Droid nie sprawdza aktualizacji (robi to F-Droid) - bez tego punktu.
            "Powiadomienie o nowej wersji (Ustawienia → Powiadomienia)".takeIf { BuildConfig.UPDATE_CHECK },
            "Powiadomienie na żywo: pasek i pozostały czas zawsze aktualne, mały napis z końcem lekcji całego dnia, nie znika po „Wyczyść wszystko”",
            "Odliczanie na pasku stanu (Android 16+) - Ustawienia podpowiedzą, gdy system ma je wyłączone",
            "Widżety pokazują ten sam pozostały czas co strona główna",
            "Tytuł ekranu stoi w miejscu - bez pustego pasa nad nim i bez zwijania przy przewijaniu",
            "Informacje szkoły bez osobnych wpisów „Publikacja / Aktualizacja”, z obrazkami ze strony szkoły",
            "Nowy rok szkolny: przy zmianie listy klas aplikacja poprosi o ponowny wybór klasy"
        )),
        Entry(37, "1.0.1", listOf(
            "Nowość: powiadomienia na żywo (Ustawienia → Powiadomienia) - w dni lekcyjne odliczanie do przerwy albo do lekcji, co trwa i co dalej",
            "Nowość: informacje szkoły ze strony zastępstw (np. o oddawaniu krwi) w zakładce Zastępstwa i na stronie głównej",
            "Widżet Następna lekcja: „Za X min” w każdym rozmiarze i kolejna lekcja pod spodem",
            "Widżet Plan dnia odlicza czas do najbliższej lekcji",
            "Otwarcie aplikacji od razu odświeża zastępstwa, a widżety zmieniają się przy dzwonku",
            "Zmiana samych uwag w zastępstwie aktualizuje powiadomienie",
            "Powiadomienia o zastępstwach działają także, gdy części wpisów na stronie szkoły nie da się odczytać",
            "Plan dnia: przy zastępstwie najpierw informacja od szkoły, pod nią nauczyciel",
            "Lekcje, z których klasa jest zwolniona, nie są pokazywane jako trwające ani następne",
            "Plan tygodniowy pokazuje treść zastępstwa i pozwala przejść gestem z pustego tygodnia",
            "Przeglądanie dalekich tygodni planu nie pobiera ich w kółko od nowa",
            "Widżet Plan dnia: dotknij „za Tobą”, aby zobaczyć wcześniejsze lekcje",
            "Odjazdy: kolejne połączenia pojawiają się płynnie",
            "Ogłoszenia bez internetu: tylko wpisy zapisane do czytania offline"
        )),
        Entry(36, "1.0.1-beta1", listOf(
            "Zmiana samych uwag w zastępstwie (np. „za ostatnią lekcję”) aktualizuje powiadomienie",
            "Wczytanie starszych ogłoszeń nie wywołuje już powiadomień o dawnych wpisach",
            "Odświeżenie planu na przyszłym tygodniu aktualizuje też bieżący tydzień, widżety i przypomnienia",
            "Spóźnione przypomnienie o lekcji nie znika po synchronizacji w tle",
            "Widżet Plan dnia: dotknij „za Tobą”, aby zobaczyć wcześniejsze lekcje",
            "Odjazdy: kolejne połączenia pojawiają się płynnie, a przeciągnięcie na końcu listy wczytuje następne",
            "Ogłoszenia bez internetu: tylko wpisy zapisane do czytania offline",
            "Plan tygodniowy: kółko tylko przy dzisiejszym dniu w bieżącym tygodniu, inne tygodnie od pierwszej lekcji",
            "Plan dnia: przy zastępstwie najpierw informacja od szkoły (np. „Zajęcia w auli”), pod nią nauczyciel",
            "Plan tygodniowy pokazuje treść zastępstwa zamiast samej strzałki",
            "Powiadomienia o zastępstwach działają także, gdy części wpisów na stronie szkoły nie da się odczytać",
            "Widżety pomijają lekcje, z których klasa jest zwolniona",
            "Dwa zastępstwa tej samej lekcji nie zastępują się w powiadomieniach",
            "Strona główna i plan nie pokazują jako trwającej lekcji, z której klasa jest zwolniona",
            "Plan tygodniowy: z pustego tygodnia można przejść gestem, a w weekend „dziś” to nadchodzący tydzień",
            "Kanał aktualizacji Stabilne zawsze widzi najnowszą wersję stabilną"
        )),
        Entry(35, "1.0.0", listOf(
            "Pierwsza stabilna wersja eLektrona",
            "Zastępstwa za lekcje, na które nie chodzisz, nie trafiają na stronę główną ani do powiadomień",
            "Czytelniejsze powiadomienia o zastępstwach: dzień i lekcja w tytule, „Za: przedmiot · nauczyciel”",
            "Poprawione przez szkołę zastępstwo zastępuje poprzednie powiadomienie",
            "Widżety: Zastępstwa pokazują czas sprawdzenia, Plan dnia zaczyna od bieżącej lekcji, a przezroczyste dopasowują tekst do tapety",
            "Przedmiot przy zastępstwach w zakładce i na stronie głównej",
            "Nowy widok ogłoszeń: cała treść, a zdjęcia w tym miejscu, co w poście",
            "Uporządkowane Ustawienia i wybór kanału aktualizacji: stabilne albo beta",
            "Wybór ikony aplikacji i krótsze skróty po przytrzymaniu ikony, także do Odjazdów",
            "Szybsze Odjazdy: ostatni wynik od razu po uruchomieniu, pierwsze kursy przed sprawdzeniem wszystkich przystanków i mniej zapytań",
            "Mniejsze zużycie baterii: widżety i nocna synchronizacja rzadziej budzą telefon"
        )),
        Entry(34, "1.0.0-rc7", listOf(
            "Usprawnienia Odjazdów i wyboru przystanków",
            "Czytelniejsze godziny i wyniki połączeń",
            "Równy pasek nawigacji ze zmianą kolejności ikon",
            "Pewniejszy zapis notatek, grup i ulubionych",
            "Poprawki odświeżania danych, przypomnień i widżetów"
        )),
        Entry(33, "1.0.0-rc6", listOf(
            "Nowa funkcja Odjazdy ze szkoły, włączana w Ustawieniach po wyborze celu",
            "Wyszukiwanie przystanków i mapa OpenStreetMap bez GPS",
            "Linia, kierunek, godziny rozkładowe, przyjazd i czas dojścia pieszo",
            "Wybór preferowanego przystanku początkowego oraz zmiana celu w Odjazdach",
            "Połączenia bezpośrednie lub opcjonalnie z przesiadką",
            "Pięć ostatnich celów i przystanków początkowych; Pokaż więcej dla późniejszych odjazdów"
        )),
        Entry(
            versionCode = 25,
            versionName = "1.0.0-rc5.1",
            items = listOf(
                "Edytor notatek nie otwiera się ponownie podczas pisania i zapisywania",
                "Notatki w widżetach Następna lekcja, Plan dnia i Zastępstwa",
                "Długość podglądu zależy od miejsca i rozmiaru czcionki; pełna treść po dotknięciu lekcji",
                "Widżety odświeżają notatki po zapisaniu lub usunięciu",
                "Poprawne wykrywanie aktualizacji hotfix RC5.1"
            )
        ),
        Entry(
            versionCode = 24,
            versionName = "1.0.0-rc5",
            items = listOf(
                "Udostępnianie planu dnia i tygodnia z grupami i zastępstwami",
                "Notatki do przyszłych lekcji po przytrzymaniu; edycja, usuwanie i lista w Ustawieniach",
                "Przypomnienia o notatkach: wybrana godzina dzień wcześniej lub liczba minut przed lekcją",
                "Udostępnianie jednego zastępstwa po przytrzymaniu oraz wszystkich widocznych z paska",
                "Skróty ikony: Strona główna, Plan lekcji, Zastępstwa i Ogłoszenia",
                "Ulubione offline, liczba zakładek i usuwanie wszystkich z potwierdzeniem",
                "Ogłoszenia zachowują formatowanie bez nadmiernych odstępów",
                "Zwarty pasek planu, prostszy status przypomnień i poprawki dużej czcionki",
                "Poprawki przełączania list, przypomnień i zachowania danych przy synchronizacji"
            )
        ),
        Entry(
            versionCode = 23,
            versionName = "1.0.0-rc4",
            items = listOf(
                "Mniejsze zużycie transferu dzięki poprawionej pamięci podręcznej sieci",
                "Rzadsze pobieranie planu, listy klas i ogłoszeń w tle; zastępstwa nadal co 15 minut",
                "Przypomnienia uwzględniają zastępstwa otrzymane przez push",
                "Szybsze przerywanie pobierania przy zmianie klasy",
                "Mniej zapisów identycznych danych i odświeżeń widżetów",
                "Poprawki pamięci planu, dopasowania tekstu i zegarów niewidocznych zakładek",
                "Pewniejsze wykrywanie błędnych stron szkoły i pobieranie starszych ogłoszeń"
            )
        ),
        Entry(
            versionCode = 22,
            versionName = "1.0.0-rc3",
            items = listOf(
                "Dotknięcie zastępstwa (zakładka i widżet) otwiera szczegóły tej lekcji w planie",
                "Widżety Następna lekcja i Plan dnia też otwierają szczegóły lekcji",
                "Szczegóły lekcji otwierają się od razu w całości",
                "Widżet Zastępstwa pokazuje tyle zastępstw, ile się mieści, a resztę jako „+N więcej”",
                "Jedna wspólna synchronizacja: bez podwójnych pobrań i powiadomień",
                "Poprawki stabilności: nieczytelne godziny planu, kodowanie znaków, aktualizacja w aplikacji, widżety"
            )
        ),
        Entry(
            versionCode = 21,
            versionName = "1.0.0-rc2",
            items = listOf(
                "Zastępstwa dla grup: każda grupa widzi swoje zastępstwo (plan, widżety, przypomnienia)",
                "Nierozpoznany wpis na stronie zastępstw nie kasuje już poprawnych zastępstw z tego dnia",
                "Aktualizacja w aplikacji działa też na wolnym łączu",
                "Gdy strona szkoły nie działa, aplikacja to pokazuje zamiast udawać aktualne dane",
                "Przypomnienia i widżety odświeżają się po zmianie klasy i po ręcznym odświeżeniu",
                "Plan minionych tygodni nie jest nadpisywany bieżącym planem"
            )
        ),
        Entry(
            versionCode = 20,
            versionName = "1.0.0-rc1",
            items = listOf(
                "Nowy widok tygodnia: siatka z godzinami i pięcioma dniami, szczegóły lekcji po dotknięciu",
                "Raport błędu z logami: kopiowanie, wysłanie e-mailem do dewelopera albo zgłoszenie na GitHubie",
                "Kontakt z deweloperem: kontakt.elektron@pm.me (Ustawienia → O aplikacji)",
                "Sprawdzanie aktualizacji w osobnej sekcji Ustawień",
                "Gdy nie uda się odświeżyć planu albo zastępstw, aplikacja to pokazuje",
                "Czas do końca lekcji i przerwy aktualny od razu po powrocie do aplikacji",
                "Poprawki stabilności i pobierania danych ze strony szkoły"
            )
        ),
        Entry(
            versionCode = 19,
            versionName = "0.6.6-beta",
            items = listOf(
                "Dzisiejsze zastępstwa zostają w planie, gdy szkoła opublikuje już zastępstwa na jutro",
                "Odwołanie wszystkich zastępstw danego dnia jest od razu widoczne",
                "Nowy plan lekcji ogłoszony z wyprzedzeniem obowiązuje dopiero od swojej daty",
                "Gdy strona szkoły nie odpowiada, aplikacja to pokazuje, zamiast udawać aktualne dane",
                "Zrozumiałe komunikaty błędów zamiast technicznych",
                "Przypomnienia o lekcjach od razu po aktualizacji aplikacji i restarcie telefonu",
                "Kolory akcentu dostępne także przy kolorach z tapety - wybór koloru je wyłącza",
                "Widżet Plan dnia: ile zostało do końca trwającej lekcji"
            )
        ),
        Entry(
            versionCode = 18,
            versionName = "0.6.5-beta",
            items = listOf(
                "Trwająca lekcja: ile zostało do końca - w planie (z paskiem), na stronie głównej i w widżetach",
                "Czas do lekcji (plan, strona główna, widżety) tylko w przerwie albo 30 min przed lekcją - nie w trakcie lekcji ani w okienku",
                "Zastępstwo znika z zakładki i strony głównej po swojej lekcji, w planie zostaje",
                "Zastępstwa innych grup do podejrzenia w zakładce Zastępstwa",
                "Bez powiadomień o zastępstwach, które już minęły; czytelniejsze powiadomienia z Twoimi nazwami przedmiotów",
                "Grupy WF nazwane Grupa 1 i Grupa 2 zamiast j1 i j2"
            )
        ),
        Entry(
            versionCode = 17,
            versionName = "0.6.4-beta",
            items = listOf(
                "WAŻNE: zastępstwa odczytywane w całości - część zastępstw i powiadomień mogła dotąd nie docierać"
            )
        ),
        Entry(
            versionCode = 16,
            versionName = "0.6.3-beta",
            items = listOf(
                "Płynniejsze przełączanie zakładek - bez migania innej zawartości przed właściwą",
                "Plan otwiera się od razu na właściwym dniu, bez przeskoku",
                "Kółka ładowania tylko przy dłuższym wczytywaniu"
            )
        ),
        Entry(
            versionCode = 15,
            versionName = "0.6.2-beta",
            items = listOf(
                "Plan: brakujące lekcje wpisane na stronie szkoły tekstem (np. zajęcia wojskowe w klasach F, zajęcia 5B i 5D)",
                "Zajęcia łączone pokazują, z którą klasą są (np. łączona z 1A)",
                "Poprawiona nazwa zajęć bez przypisanej sali (zaj.woj. zamiast zaj.woj.@)"
            )
        ),
        Entry(
            versionCode = 14,
            versionName = "0.6.1-beta",
            items = listOf(
                "Grupy WF: wybór grupy w klasach z podziałem na WF (np. zajęcia łączone z inną klasą)",
                "Aktualizacje pobierane i instalowane w aplikacji, z paskiem postępu i sprawdzeniem pliku",
                "Wybór grup w Ustawieniach można anulować - zmiany zapisują się dopiero po Zapisz",
                "Przezroczystość widżetów ustawiana suwakiem, od 0 do 100%",
                "Strona główna: dotknij najbliższej lekcji lub zastępstwa, aby przejść do planu lub zastępstw",
                "Poprawki stabilności"
            )
        ),
        Entry(
            versionCode = 13,
            versionName = "0.6.0-beta",
            items = listOf(
                "Przypomnienia przed lekcją - przed pierwszą albo każdą lekcją, 5-30 minut wcześniej",
                "Własne nazwy i kolory przedmiotów - w planie, na stronie głównej i w widżetach",
                "Kolor akcentu aplikacji i widżetów: pięć palet albo własny kolor",
                "Ciche godziny: powiadomienia bez dźwięku, np. w nocy",
                "Wybór ekranu startowego, zapamiętany widok dnia lub tygodnia",
                "Widżety: przezroczystość tła, nauczyciel i sala do wyboru",
                "Plan po lekcjach od razu pokazuje następny dzień, a zwolnienia z lekcji nie liczą się jako lekcje",
                "Przewijanie lekcji nie przełącza już przypadkiem dnia",
                "Raporty awarii i przycisk Zgłoś problem w Ustawieniach",
                "Czytelniejszy jasny motyw, uporządkowane Ustawienia i wiele poprawek"
            )
        ),
        Entry(
            versionCode = 12,
            versionName = "0.5.0-alpha",
            items = listOf(
                "Przesuń palcem w lewo lub prawo, aby przejść do innej sekcji",
                "Plan: przesuń w górę - następny dzień, w dół - poprzedni; po lekcjach od razu następny dzień",
                "Grupy: szybki wybór dla całego podziału, np. 1/2 dla wszystkich przedmiotów",
                "Strona główna (dawniej Start): pasek postępu lekcji i przerwy, informacja o nowej wersji",
                "Widżety: nowy widżet Zastępstwa, przerwy, kolory motywu i tapety, dotknięcie lekcji otwiera aplikację",
                "Kafelek w szybkich ustawieniach; w godzinach lekcji aplikacja otwiera się na planie",
                "Ogłoszenia: wyszukiwanie i starsze wpisy z archiwum strony szkoły",
                "Zastępstwa: na pierwszym planie nauczyciel zastępujący, uwagi widoczne w planie i widżetach",
                "Ustawienia: kolory z tapety i Wyczyść dane podręczne",
                "Wersja bez usług Google (dla F-Droid), płynniejsze działanie i poprawki"
            )
        ),
        Entry(
            versionCode = 11,
            versionName = "0.4.0-alpha",
            items = listOf(
                "Widzety: Nastepna lekcja i Plan dnia (odswiezane z dzwonkiem)",
                "Plan lekcji: przesun palcem w lewo lub prawo, aby zmienic dzien lub tydzien",
                "Aktualizacje nie kasuja juz lokalnych danych aplikacji",
                "Przygotowanie do wydania podpisanej wersji"
            )
        ),
        Entry(
            versionCode = 10,
            versionName = "0.3.1-alpha",
            items = listOf(
                "Nowe logo z litera e",
                "Lista klas w Ustawieniach przewija sie niezaleznie od reszty ekranu",
                "Usunieto oznaczanie ogloszen jako przeczytane",
                "Naprawiono wieczne ladowanie po zmianie klasy",
                "Naprawiono wiszace Synchronizacja po przerwanym syncu",
                "Mniej zapisow do bazy przy powiadomieniach"
            )
        ),
        Entry(
            versionCode = 9,
            versionName = "0.3.0-alpha",
            items = listOf(
                "Grupy zajeciowe: wybierz swoje grupy, a plan i Start pokaza tylko Twoje lekcje",
                "Religia i podobne zajecia: przelacznik pokazuj / ukryj",
                "Zastepstwa dla innej grupy nie sa juz pokazywane ani zglaszane w powiadomieniach",
                "Grupy mozna zmienic w dowolnej chwili w Ustawieniach",
                "Usunieto panel dewelopera"
            )
        ),
        Entry(
            versionCode = 8,
            versionName = "0.2.1-alpha",
            items = listOf(
                "Nowe logo aplikacji",
                "Odswiezony wyglad: duze tytuly, nowe karty, plynniejsze przejscia",
                "Kolory aplikacji zgodne z logo, w trybie jasnym i ciemnym",
                "Ustawienia w formie grupowanej listy",
                "Obrazki ogloszen na cala szerokosc karty",
                "Poprawiony link do repozytorium w O aplikacji",
                "Usunieto zakladke powiadomien i licznik na Ogloszeniach"
            )
        ),
        Entry(
            versionCode = 7,
            versionName = "0.2.0-alpha",
            items = listOf(
                "Historia powiadomien dostepna z Start (dzwonek z licznikiem nieprzeczytanych)",
                "Licznik nieprzeczytanych ogloszen na dolnym pasku",
                "Pociagnij w dol, aby odswiezyc - takze w Ogloszeniach",
                "Trwa teraz i Za X min aktualizuja sie na biezaco przy otwartym ekranie",
                "Klikniecie powiadomienia nie doklada juz kolejnych kopii ekranu",
                "Nowa ikona powiadomien na pasku stanu",
                "Mniejszy transfer danych dzieki cache HTTP (bez utraty swiezosci)",
                "Drobne poprawki stabilnosci"
            )
        ),
        Entry(
            versionCode = 6,
            versionName = "0.1.3-alpha",
            items = listOf(
                "Pociagnij w dol, aby odswiezyc - teraz tez w Planie lekcji i Zastepstwach",
                "Nowe zastepstwa od razu pojawiaja sie na planie i w Nastepnej lekcji",
                "Naprawiono powtarzajace sie powiadomienia o tych samych ogloszeniach",
                "Plan: dzien bez lekcji pokazuje Brak lekcji zamiast wiecznego ladowania",
                "Usunieto baner o odswiezaniu na Start"
            )
        ),
        Entry(
            versionCode = 5,
            versionName = "0.1.2-alpha",
            items = listOf(
                "Naprawiono brak najblizszej lekcji na Start w weekend i po ostatniej lekcji w piatek",
                "Naprawiono wieczne Ladowanie na Start, gdy pierwszy sync sie nie udal",
                "Lista klas w Ustawieniach jest przewijana i pokazuje od razu Twoja klase",
                "Ponowne wybranie tej samej klasy nie odswieza juz wszystkiego od nowa",
                "Mniej zapytan do serwera szkoly przy przegladaniu planu"
            )
        ),
        Entry(
            versionCode = 4,
            versionName = "0.1.1-alpha",
            items = listOf(
                "Naprawiono zastepstwa wszystkich klas pokazywane na Start tuz po wyborze klasy",
                "Naprawiono brak najblizszej lekcji na Start podczas pierwszego syncu",
                "Powiadomienia push przez FCM (wymaga wlasnej konfiguracji Firebase)",
                "Optymalizacja: mniej danych pobieranych z bazy przy kazdej zmianie planu"
            )
        ),
        Entry(
            versionCode = 3,
            versionName = "0.1.0-alpha",
            items = listOf(
                "Wersja Alpha - pierwsza po pełnym audycie kodu",
                "Naprawiono resetowanie 'przeczytane' na ogloszeniach po kazdym syncu",
                "Naprawiono powiadomienie o ogloszeniu prowadzace donikad",
                "Naprawiono nakladanie zastepstwa na zly dzien w widoku tygodnia",
                "Naprawiono dialog Co nowego, ktory nigdy sie nie pokazywal",
                "Zastepstwa usuniete na stronie szkoly znikaja teraz z apki",
                "Poprawiono wyscig przy rownoleglej synchronizacji (Setup/Ustawienia/Start)",
                "Drobne poprawki stabilnosci i higieny kodu"
            )
        ),
        Entry(
            versionCode = 2,
            versionName = "0.2.0",
            items = listOf(
                "Zmiana nazwy aplikacji na eLektron",
                "Naprawiono ladowanie planu i zastepstw po pierwszym uruchomieniu",
                "Zastepstwa pokazuja tylko Twoja klase, bez przeszlych",
                "Plan lekcji: przycisk Dzien/Tydzien, badge Za X min przed lekcja",
                "Pull-to-refresh w Start",
                "Powiadomienia grupowe w systemie",
                "Panel dewelopera tylko w wersji debug",
                "Drobne poprawki stabilnosci"
            )
        ),
        Entry(
            versionCode = 1,
            versionName = "0.1.0",
            items = listOf("Pierwsza wersja - plan lekcji, zastepstwa, ogloszenia")
        )
    )

    /**
     * Wpisy nowsze niż [sinceCode]. W wersji stabilnej ([currentName] bez "-betaN"/"-rcN") bez wpisów
     * wersji testowych: wpis stabilny je obejmuje, a osoba z 1.0.0 nie widzi osobnej listy "1.0.1-beta1".
     */
    fun newerThan(sinceCode: Int, currentName: String? = null): List<Entry> =
        entries.filter { it.versionCode > sinceCode }
            .filter { currentName == null || isTestVersion(currentName) || !isTestVersion(it.versionName) }
            .sortedByDescending { it.versionCode }

    private val TEST_VERSION = Regex("-(alpha|beta|rc)\\d", RegexOption.IGNORE_CASE)
    fun isTestVersion(name: String): Boolean = TEST_VERSION.containsMatchIn(name)
}
