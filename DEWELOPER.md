# eLektron dla dewelopera

Architektura aplikacji, codzienna praca z kodem, wydawanie wersji i postępowanie, gdy zmieni się strona
szkoły albo API BUSearch. Opis aplikacji dla użytkowników: [INSTRUKCJA.md](INSTRUKCJA.md).

## Spis treści

1. [Architektura](#architektura)
2. [Środowisko](#środowisko)
3. [Budowanie i testy](#budowanie-i-testy)
4. [Zasady w repozytorium](#zasady-w-repozytorium)
5. [Dane ze stron szkoły](#dane-ze-stron-szkoły)
6. [Powiadomienia push](#powiadomienia-push)
7. [Przejazdy i API BUSearch](#przejazdy-i-api-busearch)
8. [Widżety](#widżety)
9. [Wydanie nowej wersji](#wydanie-nowej-wersji)
10. [F-Droid](#f-droid)
11. [Do zrobienia co roku](#do-zrobienia-co-roku)
12. [Diagnostyka i rozwiązywanie problemów](#diagnostyka-i-rozwiązywanie-problemów)

## Architektura

Jeden moduł `app` (Kotlin, Jetpack Compose, minSdk 26, compileSdk 37.2, targetSdk 36). Kod wspólny jest
w `app/src/main/`, a zależny od wariantu w `app/src/gms/` i `app/src/foss/`.

| Wariant | Dystrybucja | Różnice |
|---|---|---|
| `gms` | GitHub Releases | Firebase Cloud Messaging (push), sprawdzanie i instalowanie aktualizacji z GitHuba |
| `foss` | F-Droid | Bez usług Google: tylko synchronizacja w tle, bez aktualizacji w aplikacji |

### Przepływ danych

1. **Źródła** (`data/remote`) pobierają strony szkoły (OkHttp) i parsują je (Jsoup) do obiektów DTO.
2. **`SyncCoordinator`** (`domain/sync`) to jedyne miejsce synchronizacji ze szkołą: zapisuje dane do Room,
   porównuje je z poprzednim stanem i zleca powiadomienia. Wywołują go: otwarcie aplikacji, odświeżenie,
   `SyncWorker` (WorkManager, co około 15 minut według `BackgroundSyncPolicy`) i push w wariancie `gms`.
3. **Repozytoria** (`data/repository`) wystawiają dane jako `Flow` złożone z bazy: lekcje z zastępstwami,
   przeniesionymi lekcjami (`MovedLessons`), informacjami szkoły (skrócone lekcje, `ShortenedLessons`)
   i możliwymi zastępstwami (`PossibleSubstitutions`).
4. **ViewModele i ekrany** (`presentation`) filtrują lekcje według grup użytkownika (`LessonGroups.filter`)
   i rysują je w Compose. Widżety i powiadomienie na żywo korzystają z tych samych repozytoriów.

### Pakiety

Pakiety w `app/src/main/kotlin/pl/zse/bydgoszcz/elektron/`:

| Pakiet | Co zawiera |
|---|---|
| `data/remote/sources/zse` | `SchoolEndpoints` (wszystkie adresy szkoły) i źródła: plan, zastępstwa, ogłoszenia |
| `data/remote/parser` | Parsery stron szkoły: `OptivumListaParser` (lista klas), `OptivumTimetableParser` (plan oddziału), `OptivumScheduleParser` (plany nauczycieli i sal), `ZastepstwaParser` (zastępstwa i informacje szkoły), RSS i archiwum ogłoszeń |
| `data/repository` | Repozytoria (Room, DataStore), `SchoolSchedulesRepository` (plany nauczycieli i sal), Przejazdy: `TransitJourneyRepository` (planer), `TransitLiveRepository` (tablice odjazdów i pojazdy), `TransitStopCatalog` |
| `data/local` | Room: encje, DAO, migracje (`DatabaseMigrations`); schematy w `app/schemas/` |
| `domain/model` | Logika bez Androida: kalendarz szkolny (`SchoolCalendar`), reguła „lekcja się odbywa” (`SubstitutionDisplay.takesPlace`), `LessonClock`, `ShortenedLessons`, `MovedLessons`, `PossibleSubstitutions`, `FreeRooms`, eksport kalendarza, Przejazdy |
| `domain/sync` | `SyncCoordinator` i `BackgroundSyncPolicy` (kiedy sprawdzać w tle) |
| `work` | WorkManager, przypomnienia, powiadomienie na żywo (`LiveLessonScheduler`), powiadomienia, `AppDataReset` |
| `widget` | Widżety Glance i kafelek; dane widżetów liczone osobno (`WidgetData`, `TransitWidgetData`), odświeżanie w `WidgetUpdater`, diagnostyka w `WidgetDiagnostics` |
| `presentation` | Ekrany Compose i ViewModele, opisane niżej |
| `crash` | Raport awarii i „Zgłoś problem” (`CrashReport`, `Diagnostics`) |

Najważniejsze miejsca w `presentation`:

- **Nawigacja:** `navigation/ElektronNavHost.kt` (zakładki w pagerze, warstwy nad aplikacją),
  `common/ElektronBottomBar.kt` (dolny pasek z „Więcej”, pasek boczny na szerokim ekranie). Zakładkę zmieniaj tylko
  przez `navigation/SectionSwitch.kt`: wygrywa ostatni wybór, a pasek zna cel od chwili dotknięcia. Sam pager podaje go
  dopiero po zaciemnieniu strony, więc zaznaczenie wracało na chwilę do starej zakładki.
- **Plan:** `timetable/TimetableScreen.kt` (ekran), `TimetablePages.kt` (strony dnia i tygodnia),
  `TimetableLessonRow.kt` (wiersz lekcji), `LessonDetails.kt` (szczegóły lekcji), `WeekGrid.kt` (siatka tygodnia).
  Litery w kafelku tygodnia zmniejszają się, aż całe słowa zmieszczą się w kolumnie, a dopiero potem słowo dzieli się
  z łącznikiem (`tileName`).
- **Plany szkoły:** `schoolplans/` - `SchoolPlansScreen` (warstwa nad aplikacją otwierana przez
  `LocalSchoolPlans`), `ScheduleScreen` (plan nauczyciela albo sali), `ScheduleLessonSheet` (szczegóły),
  `FreeRoomsTab` (wolne sale), `SchoolPlansCommon` (wspólne elementy). Warstwa zamiast `Dialog`, bo osobne
  okno wyraźnie wydłużało klatki (szczegóły w [diagnostyce](#diagnostyka-i-rozwiązywanie-problemów)).
- **Przewodnik:** `common/Tour.kt` - kroki w `tourSteps()`, a element do podświetlenia oznacza się
  `Modifier.tourTarget("klucz")` tam, gdzie jest rysowany. Krok z `route` sam przełącza zakładkę; dla list
  (Ustawienia) trzeba dodać przewinięcie do elementu, jak w `SettingsHome`. Gdy dymek nie mieści się ani nad
  wierszem, ani pod nim (`TourState.fitsBy`), lista stawia wiersz na początku. Pilnuje tego `TourPlaceTest`.
  Przewodnik pokazuje się po świeżej instalacji (`tourPending`) i z O aplikacji, gdzie jest też „Poleć aplikację”
  (`settings/RecommendApp.kt`, kod QR z biblioteki `io.nayuki:qrcodegen`).

### Motyw „Szkło”

Motyw z Ustawienia → Wygląd (`GlassSetting`). Nie ma własnej palety: `GlassTheme` wylicza karty, szyby
i krawędzie z bieżącego tła, akcentu i koloru zastępstw, także z tapety. Wynik jest w `LocalGlass`; `null` oznacza
zwykły wygląd.

- **Elementy:** ekrany używają `ElektronScaffold`, `ElektronButton`, `ElektronChip`, `ElektronSwitch`,
  `ElektronSegments`, `ElektronDialog`, `ElektronSheet` i podobnych z `presentation/common`, a nie wprost Material.
  W zwykłym wyglądzie to elementy Material bez zmian, więc nowy ekran działa w obu motywach bez dodatkowego kodu.
- **Rozmycie** (`common/glass/GlassMaterial.kt`): `glassSource` nagrywa treść do `GraphicsLayer`, a `glass` rysuje tę
  samą warstwę jeszcze raz pod szybą, rozmytą i załamaną przy krawędzi. Szkło musi leżeć obok swojego źródła, nigdy
  w środku, bo rysowałoby samo siebie. Dlatego źródła są trzy: całe okno (`GlassWindow`, dla okien, arkuszy i menu),
  strony zakładek (dla dolnego paska i „Więcej”) i treść w `ElektronScaffold` (dla paska tytułu i komunikatów).
  Element leżący w treści ekranu jest płaski (`LocalOverScreen` = `null`).
- **Bez rozmycia:** soczewka wymaga Androida 13. Na starszych telefonach, przy małej pamięci i po wyłączeniu rozmycia
  w systemie szyba jest prawie pełna (`GlassSupport.check`). Oszczędzanie baterii wyłącza tylko systemowe rozmycie
  między oknami, a nie `RenderEffect`, więc nie zmienia motywu.
- **Czytelność:** na każdym poziomie przezroczystości napisy na szybie mają kontrast co najmniej 4,5:1, nawet nad
  najgorszą treścią. Im bardziej przezroczysta szyba, tym mocniej soczewka przygasza treść pod nią (`Pane.limit`).
  Sprawdza to `GlassThemeTest` dla wszystkich wyglądów i akcentów.
- **Dolny pasek:** `GlassBarSize` dobiera szerokość pól, ikon i podpisów do ekranu i wielkości liter. `GlassBarSizeTest`
  pilnuje, żeby zaznaczenie mieściło podpis i nie dotykało sąsiedniego.
- **Testy elementów:** `testutil/ComposeHost` pokazuje element Compose w oknie Robolectric, odczytuje jego opis dla
  TalkBack i wykonuje dotknięcia.

### Odczyt ogłoszeń

`RssParser` odczytuje opis z CDATA i tekstu z encjami XML. `HtmlSanitizer.preview` z jednego
drzewa HTML bierze pierwszy akapit (w razie braku cały tekst) i adres zdjęcia. Adres sprawdza
`AnnouncementMapper`. Przy otwieraniu artykułu `ArticleBlocks` zapisuje wiersze zagnieżdżonej
tabeli jako tekst w komórce. Od 48. poziomu zagnieżdżenia pobiera sam tekst, żeby oszczędzić
stos wątku. Limit obejmuje też tabele. Oryginalny zapis artykułu w bazie pozostaje bez zmian.

Przy odtwarzaniu ulubionych `AnnouncementsRepositoryImpl` łączy nagłówki z Room z pełną treścią
z kopii, jeśli brakuje jej w bazie. Archiwum sprawdza adres i identyfikator ponownie po pobraniu dat.
Zapytania z długą listą parametrów dziel na partie, uwzględniając każde wystąpienie listy w SQL.

### Notatki i powiadomienia

`LessonNotesViewModel` zachowuje w szkicu numer wersji z otwarcia notatki. `LessonNotesRepository`
porównuje go wewnątrz tej samej operacji `DataStore.edit`, która zapisuje lub usuwa wpis.
Przypomnienia zmieniają tylko stan doręczenia danej wersji. Nie zapisuj ponownie całej listy
na podstawie widoku biblioteki, bo pomija on nieczytelne wpisy. Wyjątki parsera JSON mogą
zawierać treść pliku, dlatego do logów przekazuj tylko ogólny komunikat.

`SyncStateDao.putMarkerIfChanged` pomija ponowny zapis identycznej treści. Do czasu synchronizacji
i sprawdzenia aktualizacji nadal używaj zwykłego zapisu, bo sama data ma tam znaczenie.

## Środowisko

- **JDK 21** (wymagany do pełnego zestawu testów na SDK 37, cel kompilacji to Java 17) i **Android SDK** z platformą 37.2 (Gradle pobierze ją sam, jeśli licencje SDK są zaakceptowane). Ścieżkę
  do SDK wpisz w `local.properties` (`sdk.dir=...`); Android Studio robi to samo.
- Po sklonowaniu włącz hook, który nie pozwala commitować plików lokalnych:

  ```sh
  git config core.hooksPath .githooks
  ```

- Pliki **wyłącznie lokalne**, nigdy w repozytorium: `local.properties`, `keystore.properties`, `*.jks`,
  `app/google-services.json` i klucze konta usługi Firebase (są w `.gitignore`).
- Wariant `gms` wymaga `app/google-services.json` (patrz [Powiadomienia push](#powiadomienia-push));
  do pracy bez Firebase wystarczy wariant `foss`.

## Budowanie i testy

```sh
./gradlew :app:testFossDebugUnitTest :app:testGmsDebugUnitTest   # testy obu wariantów
./gradlew :app:lintFossDebug :app:lintGmsDebug                    # lint (0 błędów)
./gradlew :app:assembleFossDebug                                  # debug bez Firebase
./gradlew :app:assembleGmsRelease                                 # wydanie z GitHuba (podpisane)
```

- Testy działają w strefie **Europe/Warsaw**, a kalendarz dni wolnych jest w nich wyłączony
  (`app/build.gradle.kts`, `tasks.withType<Test>`). Testy kalendarza włączają go same, a testy zależne od
  godziny podają czas jawnie (`at("07:00")`, `AppClock.simulate`).
- Wiele testów korzysta z **prawdziwych stron szkoły** w `app/src/test/resources/` (zastępstwa w ISO-8859-2,
  plany oddziałów, nauczycieli i sal, lista klas) i zapisanych odpowiedzi BUSearch (`transit/`).
- **CI** (`.github/workflows/ci.yml`) przy każdym pushu uruchamia testy i build `foss`, a `repository-hygiene.yml`
  sprawdza pliki (`.github/check_repository_files.py`).
- **Przed pushem do `main`** uruchom testy obu wariantów lokalnie. CI kompiluje od zera, więc przy większych
  zmianach sprawdź też czystą kompilację (`--rerun` na zadaniach `compile*Kotlin`) - kompilacja przyrostowa
  potrafi przepuścić błąd, np. funkcję publiczną zwracającą typ `internal` w wydaniu.

## Zasady w repozytorium

- Praca bezpośrednio na `main`, bez gałęzi.
- Teksty w aplikacji i dokumentacji po polsku, bez długich myślników (tylko zwykły „-”), bez wyróżniania
  zwykłych treści czerwienią (czerwień tylko dla błędów i działań usuwających).
- Tekst, który tylko objaśnia obsługę (opis wiersza, stopka sekcji, „Przytrzymaj…”), przepuszczaj przez `hint(...)`
  z `Personalization.kt` - znika po wyłączeniu Ustawienia → Wygląd → Pokazuj podpowiedzi. Stany, błędy, ostrzeżenia,
  skutki usuwania i wybory potrzebne do działania pokazuj zawsze.
- Lista z wyszukiwaniem ma `imePadding()`, a gdy klawiatura zostawia mało miejsca (`crampedByKeyboard()`: poziomo, przy
  największych literach), ekran chowa tytuł i zakładki. Tytuły i podpisy przełączników zmniejszają się przy dużych
  literach (`rememberTitleSize`, `rememberSameTextSize`), zamiast się urywać.
- Dopisek z prawej strony wiersza (godziny lekcji, „do 5. lekcji”, „za 13 min”) na wąskim ekranie i przy dużych
  literach schodzi pod nazwę - decyduje `narrowRows()`, a nie sama wielkość liter. Pilnuje tego `NarrowRowsTest`.
- Arkusz i odświeżanie przeciągnięciem to zawsze `ElektronSheet` i `ElektronRefreshBox`: idą tylko za palcem
  (`pulledByFinger`). Samo `ModalBottomSheet` po przewinięciu czytnikiem ekranu zostaje niewidoczne nad aplikacją
  i nie zamyka go „Wstecz”. Długi tekst okna to `DialogText`, bo okno z Material nie przewija treści.
- Lista, na której początku pojawiają się wiadomości (błąd odświeżania, nowa wersja, skrócone lekcje), dostaje stan
  z `rememberMessageListState`. Zwykła lista trzyma się dotychczasowego pierwszego elementu, więc nowy trafia nad ekran.
- Dokumentacja (`*.md`) bez danych osobowych: bez prawdziwych nazwisk nauczycieli, konkretnej klasy, dat
  testów czy prywatnych przystanków - przykłady ogólne („J. Kowalski”). Prawdziwe dane mogą być w testach
  (strony szkoły jako dane testowe).
- Publiczny kontakt to wyłącznie **elektron@tuta.com** (`CrashReport.CONTACT_EMAIL`, README, polityka
  prywatności). Commity podpisuj tym adresem (`git config user.email elektron@tuta.com`).
- Nowe połączenie sieciowe albo nowe dane zapisywane na telefonie wymagają aktualizacji
  [PRYWATNOSC.md](PRYWATNOSC.md).
- Logi aplikacji (tagi w `Diagnostics.APP_TAGS`) trafiają do raportu „Zgłoś problem”, więc nie mogą zawierać
  danych osobowych. Logi Przejazdów są celowo pominięte (przystanki), a parser zastępstw nie loguje nazwisk.
- `check_repository_files.py` odrzuca: pliki z `.gitignore`, `*.md` w `docs/` (tam tylko grafiki) i robocze
  nazwy (`plan`, `raport`, `audit`, `iter…`, `notatki`). Opisy wydań: tylko `release-notes/<wersja>.md`.

## Dane ze stron szkoły

Strony szkoły to eksport Optivum (VULCAN). Adresy są wyłącznie w `SchoolEndpoints`.

| Strona | Parser | Uwagi |
|---|---|---|
| Lista klas (`lista.html`) | `OptivumListaParser` | Lista musi mieć klasy, nauczycieli i sale; inaczej jest traktowana jako ucięta i nie usuwa klas. |
| Plan oddziału | `OptivumTimetableParser` | Plan zapisywany na 4 tygodnie naprzód (szablon tygodnia). |
| Plany nauczycieli i sal | `OptivumScheduleParser` | Inna kolejność pól w komórce niż w planie oddziału: oddział z grupą („5D-1/2”), kilka oddziałów po przecinku. |
| Zastępstwa i informacje szkoły | `ZastepstwaParser` | Wiersze rozpoznawane po budowie tabeli, nie po klasach CSS, które Optivum zmienia przy każdym eksporcie; `hasFooter` wykrywa ucięte strony. |

**Plany nauczycieli i sal** pobiera na żądanie `SchoolSchedulesRepository`: strony są w `cache/schedules`
i przez dobę używane bez zapytań. Potem ponowne pobranie wysyła `If-None-Match` i przy odpowiedzi 304 zostawia
zapisany plan. Wolne sale liczą się najpierw z zapisanych planów (`cachedAll`), a sprawdzenie w tle zaczyna od
jednego zapytania `HEAD` o `Last-Modified` listy planów (`exportTime`): eksport zapisuje listę razem ze
wszystkimi planami, więc plany sprawdzone po ostatnim eksporcie są aktualne bez 72 zapytań (`confirmCurrent`;
pełne sprawdzenie co najmniej raz na tydzień). Przy braku sieci seria zapytań kończy się po pierwszym
przekroczeniu czasu albo braku DNS.

**Informacje szkoły** to tekst pod datą na stronie zastępstw. Znaczniki publikacji („Publikacja, pon.
godz. 17:09”, „Aktualizacja wt. 7:45”) nie są treścią: `ZastepstwaParser.isPublicationLine` uznaje za znacznik
linię zaczynającą się od słowa kluczowego (także z literówką), po którym są wyłącznie dni tygodnia, daty,
godziny i słowa pomocnicze. Test `everyArchivedPublicationMarkerIsNotContent` zawiera wszystkie warianty
z archiwum watchera. Powiadomienie o informacji szkoły pojawia się tylko przy zmianie treści bez różnic
w wielkości liter i odstępach (`SchoolNotices.comparable`). Znane treści są zapisane razem z klasą
(`setSeenNotices`), więc przerwana synchronizacja nie gubi powiadomienia. Zostają do końca swojego dnia, także
gdy informacja na chwilę zniknie ze strony. Bez listy klas nie są zapisywane, bo treść ma wtedy też linie innych klas. Po zmianie
zasad porównania zmień też klucz `KEY_SEEN_NOTICES`, inaczej znane informacje przyjdą jako nowe.

Skrót wybranej klasy podaje `TimetableRepository.observeClassShort`: z listy klas, a gdy jej nie ma - z ustawień.
Plan i zastępstwa są na różnych serwerach, więc nie szukaj klasy bezpośrednio w `observeClasses`.

**Wpis dla kilku klas** („1A-j2,1B-j2 - …”) parser i watcher rozdzielają na osobne wpisy z klasą i grupą
(`JOINT_RE` w obu miejscach - zmieniaj razem).

**Zastępstwa bez przypisanej klasy** (zajęcia łączone) są zapisywane z pustą klasą. `ClasslessSubstitutions`
robi kopie dla klas wymienionych w uwagach szkoły (sufiks identyfikatora `|uwagi`, pomija klasy z dopiskiem
„bez zmian”), a `PossibleSubstitutions` dopasowuje pozostałe do lekcji ucznia po dniu, numerze lekcji
i nauczycielu (nazwisko i inicjał) - to „Możliwe zastępstwo”, bez powiadomień i widżetów.

**Lekcja w innym terminie** ma na stronie szkoły tylko jeden z dwóch wpisów, a drugi koniec dopisuje `MovedLessons`
przy odczycie planu, bez zmian w Room. „Przeniesiona na 23.10.2026 (7)” stawia lekcję w nowym miejscu
(`Lesson.moved`), a „za ostatnią lekcję” albo „przeniesione z 1h lek.” przy zastępcy oznacza jego zwykłą lekcję wpisem
„Przeniesiona na 3. lekcję”, którego nie ma w bazie, powiadomieniach ani zakładce Zastępstwa. Gdy numery, nauczyciel
albo grupy się nie zgadzają, plan zostaje bez zmian. Nowe zapisy szkoły dopisuj razem z kontrprzykładem
w `MovedLessonsTest`.

### Gdy szkoła zmieni stronę

Gdy strona zmieni wygląd, aplikacja pokazuje ostatni zapisany plan i komunikat „Strona szkoły zmieniła wygląd”
(`SchoolPageChangedException`), a w tle sprawdza najwyżej co godzinę. Poprawka wymaga nowej wersji aplikacji.

1. **Zapisz nową stronę.** Watcher archiwizuje strony zastępstw w swoim repozytorium (`archiwum/`). Plan i listę
   klas pobierz ręcznie (`curl`). Strona zastępstw jest w **ISO-8859-2** - zapisuj oryginalne bajty.
2. **Dodaj ją do testów** (`app/src/test/resources/...`) i napisz test, który na niej pada. Plany nauczycieli
   i sal mają zapisane prawdziwe strony `plany/n*.html` i `s*.html` oraz `RealSchedulesTest`.
3. **Popraw tylko odpowiedni parser** (tabela wyżej) albo adres w `SchoolEndpoints`.
4. **Zmiany w odczycie zastępstw przenieś do watchera** (`watch.py`), bo liczy te same identyfikatory.
   Zgodność pilnuje `WatcherIdCompatibilityTest` (plik `*.watcher.ids` wygenerowany przez watcher).
5. **Wydaj poprawkę jak najszybciej:** wersja z GitHuba trafia do ludzi od razu, F-Droid po kilku dniach.

### Własne dni wolne i czas szkoły

Własne dni wolne to daty w DataStore (`personal_days_off`). `TimetableRepositoryImpl` oznacza
`Lesson.personalDayOff` przy odczycie, bez zmiany szablonu tygodnia w Room. `SubstitutionDisplay.takesPlace`
pomija takie lekcje. Eksport pomija wskazane daty także w tygodniach wyliczanych z szablonu.
Czas szkoły to `AppClock.schoolZone`. Ciche godziny liczą się według zegara telefonu.
Przejazdy liczą czas do północy z bieżącej chwili i początku następnego dnia w strefie szkoły.
Po zmianie przesunięcia zegara obliczają termin od nowa.

`LessonReminderScheduler.claimDelivery` sprawdza wybraną klasę i aktualny plan pod tą samą blokadą
co ponowne planowanie alarmu. Znacznik ostatniego przypomnienia zawiera klasę, numer i początek lekcji.
Starszy zapis bez klasy jest czytany do pierwszego nowego przypomnienia.

## Powiadomienia push

Tylko wariant `gms`. Push skraca czas, po którym telefon dowiaduje się o nowym zastępstwie albo ogłoszeniu
(z około 15 minut do kilku). Push jest tylko **sygnałem** - aplikacja sama sprawdza stronę szkoły i decyduje,
czy pokazać powiadomienie (klasa, grupy, ustawienia). Synchronizacja w tle działa niezależnie. Wpis bez klasy
przychodzi z pustą klasą i `unassigned` = `1`; aplikacja sprawdza wtedy stronę, jeśli ma włączone powiadomienia
o zastępstwach albo o zastępstwach bez przypisanej klasy.

ID wpisu bez klasy zawiera od 1.2.0 także przedmiot. `SubstitutionNotice.isSeen` rozpoznaje jeszcze ID
z 1.1.0, więc pierwsza synchronizacja po aktualizacji nie powtarza powiadomień.

Zmiana uwag zachowuje ID. Watcher wysyła wtedy `notesChanged=1`, a odbiornik sprawdza stronę
także dla znanego ID. Po zniknięciu wpisu watcher wysyła jeden sygnał `notice` na dzień.
`SubstitutionsRepositoryImpl.syncAll` zapisuje wycofania z kompletnie odczytanych dni w `sync_state`
w tej samej transakcji co zastępstwa. Po przerwaniu synchronizacji `SyncCoordinator` odczytuje je
przy kolejnej obsłudze powiadomień. `SubstitutionChanges.withdrawn` pomija przywrócone lekcje,
poprawki i wpisy nieznane telefonowi. Po zapisaniu widzianych wpisów koordynator czyści listę wycofań.
`SubstitutionNotifier` stosuje filtry klasy, grup i dzwonków. Znacznik powiadomienia zostaje ten sam.

| Element | Gdzie | Rola |
|---|---|---|
| Firebase Cloud Messaging | konsola Firebase | Dostarcza wiadomości na telefony (tematy `elektron-subs-zse-bydgoszcz`, `elektron-anns-zse-bydgoszcz`). |
| Watcher | [elektron-push-watcher](https://github.com/stasolejnik/elektron-push-watcher) | GitHub Actions: sprawdza stronę szkoły i RSS, porównuje ze `state.json`, wysyła push. |
| Zegar | [cron-job.org](https://cron-job.org) | Uruchamia watcher co 5 minut (harmonogram GitHuba odpala go co 15-25 minut). |
| Aplikacja | `app/src/gms` | `FcmTopicManager` subskrybuje tematy, `ElektronFirebaseMessagingService` odbiera. |

Całość jest darmowa (repozytorium watchera musi być publiczne - wtedy Actions nie mają limitu minut).
Identyfikator informacji szkoły w watcherze to data i skrót treści bez różnic w wielkości liter i odstępach;
dawny identyfikator (`legacy_id`) nadal liczy się jako wysłany, żeby zmiana sposobu liczenia nie dała
ponownych pushy.

### Konfiguracja od zera (np. własny fork)

1. **Firebase:** w console.firebase.google.com utwórz projekt i dodaj aplikację Android
   `pl.zse.bydgoszcz.elektron`. Pobierz `google-services.json` do `app/` (nie commituj).
2. **Klucz konta usługi:** Ustawienia projektu → Konta usługi → „Wygeneruj nowy klucz prywatny”.
   Nie wrzucaj go do żadnego repozytorium.
3. **Watcher:** fork `elektron-push-watcher` (publiczny), włącz Actions, zastąp `state.json` przez `{}`.
4. **Sekret:** w repozytorium watchera Settings → Secrets → Actions: `FCM_SERVICE_ACCOUNT_JSON` z całą
   zawartością pliku klucza.
5. **Pierwszy przebieg:** Actions → „Run workflow”. Pierwszy przebieg tylko zapisuje stan, bez powiadomień.
6. **Zegar:** fine-grained token GitHub (tylko repozytorium watchera, uprawnienie Actions: Read and write)
   i zadanie w cron-job.org co 5 minut: `POST https://api.github.com/repos/<LOGIN>/elektron-push-watcher/actions/workflows/watch.yml/dispatches`,
   nagłówki `Authorization: Bearer <TOKEN>`, `Accept: application/vnd.github+json`, treść `{"ref":"main"}`.
   Poprawna odpowiedź: **204**. Zapisz datę wygaśnięcia tokenu.

### Gdy push nie działa

- **Workflow czerwony, „Brak sekretu”:** sekret nie istnieje albo ma inną nazwę.
- **„FCM send błąd (401/403)”:** w sekrecie musi być cały plik JSON klucza, z tego samego projektu Firebase
  co `google-services.json` w aplikacji.
- **cron-job.org: 401** - token wygasł; **404** - zły adres albo brak dostępu; **422** - zła gałąź.
- **Przebiegi tylko co 15-25 minut:** nie działa cron-job.org. GitHub wyłącza harmonogram po 60 dniach bez
  commitów - watcher zapisuje `heartbeat.txt` co 25 dni; w razie czego włącz go w zakładce Actions.
- **Zielony workflow, brak powiadomień:** na telefonie musi być APK `gms`, włączone powiadomienia i właściwa
  klasa; błędy subskrypcji są w logcat pod tagiem `FcmTopicManager`.

## Przejazdy i API BUSearch

Przejazdy korzystają z publicznego API [BUSearch](https://busearch.pl) (autor: Szymon Czaja) w wersji 2,
w odmianie binarnej (Protobuf). Wszystkie adresy zaczynają się od `https://api.busearch.pl/v2/app/cities/bydgoszcz`
(odpowiedzi `application/x-protobuf`, schemat: `https://api.busearch.pl/v2/app/schema.proto`, dokumentacja:
`https://api.busearch.pl/v2/docs`). Zapytania `POST` wysyłają treść w JSON jak w wersji JSON.

| Zapytanie | Kod | Do czego |
|---|---|---|
| `GET /stops` (z ETag) | `TransitStopCatalog` | Katalog stanowisk; nazwy bez numerów słupków (`baseName`), zapis w pamięci podręcznej. |
| `POST /journeys` | `TransitJourneyRepository` | Planer połączeń (`from`/`to`, `whenMs`, `maxTransfers`, `limit`, `shape`); stronicowanie przez `nextWhenMs`. |
| `GET /stops/{id}/departures?line=` (z ETag) | `TransitLiveRepository.departures` | Opóźnienia na żywo i `vehicleId` (kursy w ciągu 30 minut, co minutę). |
| `GET /vehicles/{id}` (z ETag) | `TransitLiveRepository.vehicle` | Pozycja pojazdu i `routeVariantId` (po dotknięciu kursu, co 10 s). |
| `GET /vehicles/{id}/etas` (z ETag) | `TransitLiveRepository.vehicle` | Przystanki pojazdu: minięte, ETA, godziny z rozkładu. |
| `GET /vehicles/{id}/route` (z ETag) | `TransitLiveRepository.route` | Przebieg trasy pojazdu po ulicach (`pointsE5`) - raz na otwarcie mapy i po zmianie `routeVariantId`. |

- **Wersja binarna:** `BusearchProto` dekoduje odpowiedź bez biblioteki Protobuf i bez `protoc` (nic nie dochodzi
  do budowania F-Droid) i zamienia ją na ten sam `JSONObject`, który zwraca wersja JSON (`/v2/cities/...`), więc
  parsery czytają te same pola. `latE6`/`lonE6` to `lat`/`lon`, `shapeE5` i `pointsE5` to `shape` i `points` (`[[lat, lon], …]`), wartości
  enum to napisy z JSON. Opisane są tylko używane wiadomości i pola; nieznane pola są pomijane, a numery pól w v2
  się nie zmieniają. Nowe pole dopisz w `BusearchProto` z numerem ze schematu. Z kompresją gzip odpowiedzi są
  o około 20-45% mniejsze niż w JSON (bez niej kilka razy mniejsze).
- **ETag:** zapytania `GET` Przejazdów (`TransitLiveRepository.get`) pamiętają ostatnie odpowiedzi (najwyżej 24)
  i wysyłają `If-None-Match`; przy 304 BUSearch nie przesyła treści, a aplikacja używa zapamiętanej. Odpowiedzi mają
  `Cache-Control: no-store`, więc pamięć podręczna OkHttp ich nie przechowuje - stąd własna, w pamięci procesu.
- **Przebieg trasy** pochodzi z `/vehicles/{id}/route`. Gdy BUSearch go nie zna, mapa łączy przystanki prostymi
  odcinkami.
- **Dojście** ze szkoły do przystanku jest szacowane lokalnie (`TransitWalkingRepository`: odległość × 1,3 /
  75 m/min), bez zewnętrznego planera tras pieszych.
- **Tryb „Szkoła”** (około 50 stanowisk do 1 km): `TransitPlatformSelection` wybiera stanowiska do zapytania, a
  `TransitPlatformMemory` (`cache/transit_platforms.json`) pamięta dla celu stanowiska z kursem (z liniami) i pełne
  sprawdzenia. Pełne sprawdzenie raz na 7 dni dla danej pory dnia (±3 h); poza tym stanowiska do 500 m i te z kursem
  w ostatnich 14 dniach, bez dalszych z samymi liniami bliższych. Gdy skrócone sprawdzenie nic nie znajdzie, od razu
  dochodzą pozostałe (`TransitSmartQueriesTest`).
- **Widżet Przejazdy** pyta planer sam tylko w dni z lekcjami (`TransitWidgetRefresher`, limity 5 i 15 minut) - przy zmianie
  tych zasad zaktualizuj [PRYWATNOSC.md](PRYWATNOSC.md). Pobiera `TransitWidgetWorker`, a nie odbiornik widżetu:
  Android 15 odcina sieć procesowi w tle bez zadania. Dotknięcie odświeżania to praca przyspieszona (od Androida 12).
- **Gdy API się zmieni:** zapisz nowe odpowiedzi jako dane testowe (`app/src/test/resources/transit/`), popraw
  funkcje `parse…` w repozytoriach i testy `Transit*Test`. `BusearchProtoTest` porównuje odpowiedzi binarne z tymi
  samymi odpowiedziami w JSON (`v2_compare_*.pb` i `.json`, pobrane w tej samej chwili); testy z odpowiedziami
  w JSON zamieniają je na binarne (`BusearchProtoEncoder.FromJson`). Warto zapytać autora BUSearch o planowane
  zmiany.

## Widżety

Cztery widżety Glance (Plan dnia, Następna lekcja, Zastępstwa, Przejazdy) i kafelek szybkich ustawień. Dane
widżetów liczą obiekty bez Compose (`WidgetData`, `TransitWidgetData`), a rysowanie i odświeżanie prowadzi
`WidgetUpdater`.

- **Odświeżanie co minutę i przy dzwonku:** alarm `WidgetTickReceiver` (dokładny, bez budzenia telefonu; od
  Androida 12 `setExactAndAllowWhileIdle`, bo zwykły alarm przy oszczędzaniu energii był odkładany o rok) wywołuje
  `WidgetUpdater.tick()`: najpierw następny termin z danych widżetów na ekranie (`scheduleNextTick`), potem widoki
  rysowane od razu w odbiorniku (`drawNow`: Glance `runComposition` na wszystkie rozmiary z opcji launchera), bez
  sesji Glance w WorkManagerze. Bez widżetów na ekranie łańcuch alarmów wygasa.
- **Zmiana danych** (synchronizacja, ustawienia) idzie przez `WidgetUpdater.updateNow()` (wszystkie widżety)
  albo `updateTransit()` (Przejazdy). Otwarta sesja Glance wczytuje dane od nowa tylko po zmianie
  `WidgetDataVersion`.
- **Po restarcie telefonu** launcher pokazuje `initialLayout` (`res/layout/widget_loading.xml`: tło w kolorze
  motywu i logo). Przy `BOOT_COMPLETED` `SystemEventsReceiver` woła `drawNow()` i planuje następny alarm, bo
  zadania WorkManagera tuż po starcie systemu bywają odkładane. Log: „Narysowano od razu N widżetów”.
- **Kolumna Glance ma najwyżej 10 elementów** - nadmiar jest obcinany bez błędu (w logu „Truncated Column
  container”). Dłuższe układy dziel na zagnieżdżone kolumny (Następna lekcja, kursy w Przejazdach).
- **Lista (`LazyColumn`)** trafia do launchera jako `RemoteCollectionItems`. Na Androidzie 17 (Xiaomi z HyperOS)
  była pusta w widżecie Plan dnia (także w Glance 1.2.0), a w widżecie Zastępstwa bez kliknięć (stąd tam zwykła
  kolumna).
- **Plan dnia na Androidzie 17+ jest bez Glance** (`DayPlanClassic`): zwykłe `RemoteViews`
  (`widget_day_plan_classic.xml`) z listą z `RemoteViewsService` (`DayPlanListService`, wiersze w
  `DayPlanRowStore`), przewijaną palcem. Taka lista musi być w widoku głównym widżetu: osadzoną w Glance
  (`AndroidRemoteViews`) launcher odrzuca („setRemoteAdapter can only be used for AppWidgets”).
  Kolejność wysyłania (`DayPlanClassic.send`) jest ważna: najpierw `notifyAppWidgetViewDataChanged`, na końcu
  `updateAppWidget`. Android 17 wysyła widok z listą dopiero po pobraniu wierszy z usługi, a odświeżenie listy odsyła
  cały widok, który widzi w chwili wywołania. W odwrotnej kolejności na ekranie zostawało poprzednie tło i nagłówek
  (`DayPlanClassicSendTest` sprawdza to na prawdziwym `AppWidgetManager` z Androida 17).
  `DayPlanWidgetReceiver` kieruje tam aktualizacje. Zmiany wyglądu wiersza wprowadzaj w obu wersjach
  (`LessonRow` i `DayPlanClassic.row`). Na starszym emulatorze (wersja debug) wersję klasyczną włączysz
  plikiem `shared_prefs/widget_dev.xml` z treścią `<map><boolean name="day_plan_classic" value="true" /></map>`
  (przez `adb shell run-as pl.zse.bydgoszcz.elektron`) i ponownym uruchomieniem aplikacji; usunięcie pliku
  przywraca wersję Glance. Emulator z obrazem Androida 17 (`android-37.0`) może się nie uruchamiać z powodu błędu
  grafiki (`hasReadColorBufferDma` w SurfaceFlinger).
- **Diagnostyka:** `WidgetDiagnostics` zapisuje historię ostatnich cykli (zaplanowany alarm, alarm ze
  spóźnieniem, narysowanie) ze stanem zasilania, liczbę alarmów w ostatniej godzinie i to, co pokazały widżety
  planu; trafia to do raportu „Zgłoś problem”. Sprawdzenie na urządzeniu:
  `adb shell dumpsys alarm | grep -A3 WidgetTickReceiver` (przy `cmd power set-mode 1` nie może być
  `battery_saver=+364d`) i `adb shell dumpsys jobscheduler` (alarm nie powinien uruchamiać `SystemJobService`).

## Wydanie nowej wersji

Numer wersji to `versionCode` i `versionName` w `app/build.gradle.kts`. Każde wydanie, także stabilne po becie,
ma wyższy `versionCode` niż poprzednie (np. 1.1.0-beta2 - 47, 1.1.0 - 48): aktualizacja z aplikacji odrzuca plik
z tym samym kodem, a okno „Co nowego” pokazuje wpisy według kodu.

W `CHANGELOG.md` w sekcji „Niewydane” i w `Changelog.unreleased` dodawaj zmiany według
przydatności dla ucznia. Najpierw nowe funkcje i ulepszenia, potem istotne poprawki,
wydajność i stabilność, drobiazgi wizualne, na końcu technikalia. W oknie „Co nowego”
pomiń szczegóły wewnętrzne. Tę samą kolejność zachowaj na GitHubie i w F-Droid.
W trybie dewelopera można osobno podejrzeć niewydane zmiany. Przy wydaniu przenieś
je do `Changelog.entries` i zostaw pustą listę `unreleased`.

1. **Wersja:** podnieś `versionCode` o 1 i ustaw `versionName` (`1.2.0` albo `1.2.0-beta1`).
2. **Opis zmian, od najważniejszych:**
   - `CHANGELOG.md` - sekcja `## [wersja] - RRRR-MM-DD (versionCode)` (przed wydaniem `niewydane`) i odnośnik
     `[wersja]: https://github.com/stasolejnik/elektron/releases/tag/v<wersja>` na końcu pliku;
   - `release-notes/<wersja>.md` - krótki opis dla użytkowników (treść wydania na GitHubie);
   - `presentation/common/Changelog.kt` - wpis „Co nowego” (test pilnuje, by najnowszy wpis miał `versionCode`
     z builda);
   - `fastlane/metadata/android/{pl-PL,en-US}/changelogs/<versionCode>.txt` - **najwyżej 500 znaków** (F-Droid).

   Przy wydaniu stabilnym po betach sekcje bet w `CHANGELOG.md` łączą się w jedną sekcję wersji, wpisy bet
   znikają z `Changelog.kt` i z `fastlane/.../changelogs/<kod bety>.txt`, a teksty nie wspominają o becie.
   Podgląd okna „Co nowego” jest w trybie dewelopera (Ustawienia → O aplikacji, 5 dotknięć logo); tam też podgląd
   jednorazowego komunikatu o weryfikacji twórców Androida (`OpenAndroidNotice`, od 16.12.2026 do 15.01.2027).
3. **Sprawdzenie:** testy obu wariantów, lint i build `foss` i `gms`. Przed wydaniem stabilnym także aktualizacja
   z poprzedniej wersji stabilnej na emulatorze (dane, ustawienia, widżety, okno „Co nowego”) i
   [symulacja F-Droid](#f-droid).
4. **Commit** `Release <wersja>` z datą w CHANGELOG i linkiem do pobrania w README (wersja stabilna), **push** na `main`.
5. **APK:** `./gradlew :app:assembleGmsRelease`, sprawdź podpis
   (`apksigner verify --print-certs app/build/outputs/apk/gms/release/app-gms-release.apk`) i skopiuj jako
   `eLektron-<wersja>.apk`.
6. **Tag i wydanie:**

   ```sh
   git tag v1.2.0 && git push origin v1.2.0
   gh release create v1.2.0 eLektron-1.2.0.apk --title "eLektron 1.2.0" --notes-file release-notes/1.2.0.md --latest
   ```

   Wersje testowe: tag `v1.2.0-beta1` i `--prerelease` zamiast `--latest`. Aplikacja z kanałem „Beta” widzi
   je w Ustawieniach → Aktualizacje.
7. **Watcher:** jeśli zmieniał się jego kod - `git pull --rebase`, testy (`python3 -m unittest discover -s tests`),
   push.

### Podpisywanie wydań

Klucz tworzy się raz i **nie wolno go zgubić** - bez niego nie da się wydać aktualizacji instalowanej na wierzch
poprzedniej wersji z GitHuba.

```sh
keytool -genkeypair -v -keystore elektron-release.jks -alias elektron -keyalg RSA -keysize 4096 -validity 10000
cp keystore.properties.example keystore.properties   # uzupełnij hasła
```

Kopię klucza i haseł trzymaj poza komputerem (np. w menedżerze haseł).

### Zrzuty ekranu

- **README (GitHub):** `docs/screenshots/*.png` w ramce telefonu na przezroczystym tle, zawsze tyle samo zrzutów co
  dotąd (8) i te same nazwy. Ramka: `python3 docs/screenshots/ramka.py surowy.png wynik.png` (Pillow).
- **F-Droid:** `fastlane/metadata/android/en-US/images/phoneScreenshots/<n>.png` - sam ekran 1080x2400, bez ramki.
  Są tu te same ekrany i kilka dodatkowych (skrócone lekcje, tydzień, szczegóły lekcji, wygląd, plan sali, wolne sale).
  Podmieniaj wszystkie pliki pod tymi samymi nazwami: F-Droid nie kasuje u siebie zrzutów usuniętych z repozytorium,
  więc stary obraz zostałby w sklepie obok nowych. Kolejność jest alfabetyczna: `1`, `10`-`14`, `2`-`9`.
- **Treść:** publiczne dane ze strony szkoły i ogólnodostępny przystanek. Większość zrzutów w domyślnym wyglądzie,
  ciemnym i jasnym, pojedyncze z innym akcentem i tłem albo z motywem „Szkło”. Ekran ma być wypełniony, a ostatni
  element nieucięty - w razie potrzeby zmień dzień albo „Rozmiar wyświetlania” w ustawieniach Androida.
- **Emulator:** Android 16, 1080x2400, data i godzina pasujące do pokazanych danych:
  `adb root`, `adb shell settings put global auto_time 0`, przed każdym zrzutem `adb shell date MMDDhhmmYYYY.ss`.
  Pasek stanu w trybie demo: `adb shell settings put global sysui_demo_allowed 1`, potem
  `adb shell am broadcast -a com.android.systemui.demo -e command <enter|clock -e hhmm 1400|notifications -e visible false>`.
  Widżety ułożysz w bazie launchera (`launcher.db`, tabela `favorites`), a powiadomienie o zastępstwie
  zasymulujesz w trybie dewelopera („Symuluj zastępstwo”, potem „Usuń symulacje”). Widżet Przejazdy odśwież
  chwilę przed ustawioną godziną (po cofnięciu zegara uznaje wynik za nieaktualny); mapa pojazdu działa tylko
  w prawdziwym czasie. Na koniec: `-e command exit`, `auto_time 1`, `adb unroot`.

## F-Droid

Przepis budowania jest w repozytorium F-Droid:
[`metadata/pl.zse.bydgoszcz.elektron.yml`](https://gitlab.com/fdroid/fdroiddata/-/blob/master/metadata/pl.zse.bydgoszcz.elektron.yml).
Buduje wariant `foss`, a przed buildem usuwa z plików Gradle wtyczkę Google Services i Firebase (`sed`).

- **Aktualizacje są automatyczne:** bot F-Droid wykrywa nowy tag `v<liczby>` (np. `v1.1.0`, bez `-beta`)
  i dopisuje wersję, kopiując ostatni przepis. Każda wersja musi się więc budować z tymi samymi `sed`-ami - nie
  dodawaj zależności Google poza wariantem `gms`.
- Opis, zrzuty i „Co nowego” F-Droid bierze z `fastlane/metadata/android/`.
- Stan budowania: [monitor.f-droid.org](https://monitor.f-droid.org) (szukaj `pl.zse.bydgoszcz.elektron`).
  Nowa wersja pojawia się w F-Droid zwykle kilka dni po tagu.
- Zmiana metadanych (np. adresu autora): Merge Request do `fdroiddata`, zmieniając tylko potrzebną linię
  (nie ruszaj bloku `Builds` - zarządza nim bot).

Symulacja lokalna przed tagiem, w osobnej kopii (bez plików z `.gitignore`, czyli bez kluczy
i `google-services.json`):

```sh
git clone . /tmp/fdroid-test && cd /tmp/fdroid-test
sed -i -e '/google.services/d' build.gradle.kts
sed -i -e '/firebase/d' -e '/com.google.gms.google-services/d' app/build.gradle.kts
ANDROID_HOME=$HOME/Android/Sdk ./gradlew :app:assembleFossRelease
```

## Do zrobienia co roku

- **Ferie zimowe:** MEN ogłasza je z wyprzedzeniem dla województw. Dopisz kujawsko-pomorskie do
  `SchoolCalendar.WINTER_BREAKS` (test `winterBreakIsKnownForTheCurrentSchoolYear` zaczyna padać, gdy brakuje
  terminu na bieżący rok szkolny).
- **Rozkład zajęć skróconych:** `ShortenedLessons.SCHOOL_TIMES` to obrazek „rozkład zajęć skróconych” ze strony
  zastępstw (`plan_skrocone.jpg`). Gdy szkoła go zmieni, popraw tabelę - z niej biorą się godziny skróconych
  lekcji w planie, widżetach i przypomnieniach.
- **Nowy rok szkolny:** po zmianie listy klas aplikacja sama prosi o ponowny wybór. Przed 1 września sprawdź
  nową stronę planu i listę klas (zmiana wyglądu eksportu).
- **Token zegara watchera** (cron-job.org) - wymień przed datą wygaśnięcia.
- **targetSdk:** Google Play wymaga go co roku wyżej; F-Droid nie, ale nowe API Androida (np. powiadomienia na
  żywo) wymagają aktualnego compileSdk.

## Diagnostyka i rozwiązywanie problemów

**Raport od użytkownika.** „Zgłoś problem” zawiera wersję, telefon, stan uprawnień, logi z tagami aplikacji
(`Diagnostics.APP_TAGS`) i diagnostykę widżetów (opisaną w [Widżetach](#widżety)). Przy zgłoszeniu „czas na
widżecie stoi” historia pokazuje, czy alarm nie przychodzi (spóźnienie, „minął”, oszczędzanie energii), czy
przychodzi, a widżet się nie przerysowuje; „Zakończenia procesu” (Android 11+) pokazują zatrzymanie aplikacji
przez użytkownika albo nakładkę producenta.

**Płynność i czas startu** mierz bez dodatkowych bibliotek, na wersji release (debug Compose jest kilka razy
wolniejszy):

- start na zimno: `adb shell am force-stop pl.zse.bydgoszcz.elektron`, potem
  `adb shell am start -W -n pl.zse.bydgoszcz.elektron/.ElektronActivity` (`TotalTime`; `.MainActivity` to alias
  ikony, wyłączany po wyborze innej ikony w ustawieniach);
- klatki: `adb shell dumpsys gfxinfo pl.zse.bydgoszcz.elektron reset`, przewiń listę (`adb shell input swipe ...`),
  potem `dumpsys gfxinfo pl.zse.bydgoszcz.elektron framestats`; czas wątku UI to `DrawStart - IntendedVsync`.

Compose `Dialog` to osobne okno nad aplikacją i przy pełnoekranowej treści wyraźnie wydłuża klatki (plany szkoły
w `Dialog`: mediana około 28 ms, jako warstwa około 17 ms) - dlatego plany szkoły są warstwą w `ElektronNavHost`,
a zakryta treść pod nią nie jest rysowana.

**Typowe problemy:**

- **Lint kończy się „LintError” (wewnętrzny błąd analizy):** zwykle stare wyniki częściowe albo wynik z pamięci
  podręcznej Gradle. Usuń `app/build/intermediates/*lint*` i `app/build/intermediates/lint-cache` i uruchom lint
  z `--no-build-cache`, osobno dla każdego wariantu.
- **Test pada tylko na CI, bez związku ze zmianą:** sprawdź log - błąd 429 z Maven Central przy pobieraniu
  Robolectric to limit zapytań; wystarczy ponowić zadanie. Testy Przejazdów zapisują ustawienia przed utworzeniem
  ViewModelu i czekają na stan z limitem w prawdziwym czasie - nowe testy pisz tak samo, bo na wolnym runnerze
  zapis po utworzeniu bywał długo niewidoczny.
- **Zmiana bazy danych:** podnieś `DATABASE_VERSION`, dodaj migrację w `DatabaseMigrations` i test
  w `DatabaseMigrationsTest`; schemat JSON z `app/schemas/` commituj.
- **Zmiana zapisu ustawień, notatek, ulubionych albo Przejazdów:** nazwy kluczy DataStore i postać wartości są częścią
  formatu. `UpgradeFrom110Test` odczytuje dane w postaci z wydania 1.1.0; nowy zapis musi czytać także stary.
- **Czas na emulatorze:** `adb root` i `adb shell date MMDDhhmmYYYY.ss` (wcześniej wyłącz automatyczny czas).
  W aplikacji jest też symulowany czas w trybie dewelopera.
- **Emulator bez DNS** (np. po przełączaniu trybu samolotowego): uruchom go ponownie z
  `-dns-server 1.1.1.1,8.8.8.8`.
