<div align="center">

<img src="docs/logo.png" alt="Logo eLektronu" width="112">

# eLektron

**Zastępstwa, plan lekcji, ogłoszenia i dojazd do szkoły w jednej aplikacji na Androida<br>
dla uczniów Zespołu Szkół Elektronicznych w Bydgoszczy.**

[![Wydanie](https://img.shields.io/github/v/release/stasolejnik/elektron?label=wydanie)](https://github.com/stasolejnik/elektron/releases/latest)
[![Build i testy](https://github.com/stasolejnik/elektron/actions/workflows/ci.yml/badge.svg)](https://github.com/stasolejnik/elektron/actions/workflows/ci.yml)
[![Licencja: GPL v3+](https://img.shields.io/badge/licencja-GPL--3.0--or--later-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)

### [Pobierz eLektron 1.1.0 (.apk)](https://github.com/stasolejnik/elektron/releases/download/v1.1.0/eLektron-1.1.0.apk)

Wersja zalecana: powiadomienia push i aktualizacje w aplikacji.

<sub>Albo z F-Droid, bez usług Google:</sub><br>
<a href="https://f-droid.org/pl/packages/pl.zse.bydgoszcz.elektron/"><img src="https://f-droid.org/badge/get-it-on-pl.svg" alt="Pobierz z F-Droid" height="60"></a>

</div>

eLektron pobiera dane z publicznych stron szkoły i pokazuje tylko to, co dotyczy Ciebie: plan Twojej klasy
i grup zajęciowych, zastępstwa naniesione na lekcje i powiadomienie, gdy tylko pojawi się nowe. Nie wymaga
konta, nie zbiera danych osobowych, nie ma reklam i działa także bez internetu, na ostatnio pobranych danych.

## Spis treści

- [Najważniejsze funkcje](#najważniejsze-funkcje)
- [Zrzuty ekranu](#zrzuty-ekranu)
- [Instalacja](#instalacja)
- [Pierwsze kroki](#pierwsze-kroki)
- [Prywatność](#prywatność)
- [Pomoc i zgłaszanie problemów](#pomoc-i-zgłaszanie-problemów)
- [Rozwój projektu](#rozwój-projektu)
- [Źródła danych](#źródła-danych)
- [O projekcie](#o-projekcie)
- [Licencja](#licencja)

## Najważniejsze funkcje

### Zastępstwa i powiadomienia

- **Powiadomienie o nowym zastępstwie** Twojej klasy i grup: dzień, lekcja, przedmiot i nauczyciel.
  W wersji z GitHuba przychodzi zwykle w ciągu kilku minut od publikacji na stronie szkoły.
- Powiadomienie także wtedy, gdy szkoła wycofa zastępstwo Twojej klasy i grupy.
- **Zastępstwa naniesione na plan**, informacje szkoły w całości (także z obrazkami) i zastępstwa zajęć
  łączonych, przy których szkoła nie podała klasy.
- **Możliwe zastępstwo:** gdy szkoła nie poda klasy, a nauczyciel i numer lekcji pasują do Twojej lekcji,
  aplikacja zaznacza ją w planie.
- Powiadomienia o ogłoszeniach i informacjach szkoły, przypomnienia przed lekcją i o notatkach, ciche godziny.

### Plan lekcji

- Widok dnia i tygodnia z lekcjami **tylko Twoich grup** (języki, WF, religia, zajęcia praktyczne).
- Szczegóły lekcji: sala, nauczyciel, grupa, zastępstwo i notatka.
- **Skrócone lekcje** odczytywane z informacji szkoły oraz dni wolne: święta, przerwy świąteczne, ferie i wakacje.
- **Ukrywanie jednej lekcji** - w szczegółach wybierz „Ukryj lekcję”. Dotknij ukrytej pozycji, żeby ją przywrócić. Zmiana dotyczy tylko tej daty.
- **Własny dzień wolny** - oko przy dacie ukrywa lekcje na ten dzień, przekreślone oko je przywraca. Przycisk **Pokaż zwykły plan** pozwala sprawdzić lekcje bez włączania przypomnień.
- **Notatki do lekcji** (np. „kartkówka”) z przypomnieniem dzień wcześniej albo tuż przed lekcją i opcją automatycznego usuwania starszych notatek po wybranym czasie.
- **Eksport do kalendarza** (plik .ics): do końca tygodnia, na 4 tygodnie albo do końca roku szkolnego.

### W ciągu dnia

- **Strona główna:** trwająca albo najbliższa lekcja, czas do końca lekcji, zastępstwa, dojazd i najnowsze ogłoszenia.
- **Powiadomienie na żywo:** co trwa, ile zostało do dzwonka i co dalej. Na Androidzie 16 także na pasku stanu.
- **Widżety** Plan dnia, Następna lekcja, Zastępstwa i Przejazdy oraz kafelek w szybkich ustawieniach. Dotknięcie lekcji otwiera plan lub, po zmianie ustawień, szczegóły lekcji.

### Plany szkoły

- Plan każdego nauczyciela i każdej sali, z zastępstwami i szczegółami lekcji.
- **Wolne sale** na wybraną lekcję, z informacją, do której lekcji sala jest wolna.

### Przejazdy

- Autobusy i tramwaje rano do szkoły (z zapasem do pierwszej lekcji) i po lekcjach ze szkoły.
- Opóźnienia na żywo i pozycja pojazdu na mapie. Bez dostępu do lokalizacji telefonu.

### Ogłoszenia i wygląd

- Ogłoszenia szkoły czytane w aplikacji, z wyszukiwaniem, ulubionymi i listą dostępną bez internetu.
- Jasny i ciemny motyw, kolor akcentu, tła i zastępstw, kolory z tapety, eksperymentalny motyw „Szkło”, własne nazwy
  i kolory przedmiotów, własne nazwy nauczycieli, dwie ikony aplikacji oraz układ dopasowany do tabletów i ekranu
  w poziomie.

Pełny opis funkcji i ustawień: **[instrukcja](INSTRUKCJA.md)**.

## Zrzuty ekranu

<p align="center">
  <img src="docs/screenshots/strona-glowna.png" alt="Strona główna" title="Strona główna" width="23%">
  <img src="docs/screenshots/plan.png" alt="Plan lekcji" title="Plan lekcji" width="23%">
  <img src="docs/screenshots/zastepstwa.png" alt="Zastępstwa" title="Zastępstwa" width="23%">
  <img src="docs/screenshots/przejazdy.png" alt="Przejazdy" title="Przejazdy" width="23%">
</p>
<p align="center">
  <img src="docs/screenshots/ogloszenia.png" alt="Ogłoszenia" title="Ogłoszenia" width="23%">
  <img src="docs/screenshots/ustawienia.png" alt="Ustawienia" title="Ustawienia" width="23%">
  <img src="docs/screenshots/widzety.png" alt="Widżety" title="Widżety" width="23%">
  <img src="docs/screenshots/powiadomienia.png" alt="Powiadomienia" title="Powiadomienia" width="23%">
</p>

## Instalacja

eLektron jest dostępny w dwóch wersjach, które różnią się sposobem powiadamiania i aktualizacji.
Funkcje aplikacji są w obu takie same.

| | GitHub (zalecana) | F-Droid |
|---|---|---|
| Powiadomienia o zastępstwach | push, zwykle w kilka minut | sprawdzanie w tle co około 15 minut |
| Aktualizacje | w aplikacji, od razu po wydaniu | przez F-Droid, zwykle kilka dni po wydaniu |
| Wersje testowe | kanał „Beta” w ustawieniach | nie |
| Usługi Google | Firebase Cloud Messaging, wyłącznie do pushy | brak |
| Podpis | autor projektu | F-Droid |

**Z GitHuba:** pobierz [eLektron-1.1.0.apk](https://github.com/stasolejnik/elektron/releases/download/v1.1.0/eLektron-1.1.0.apk)
(lista [wszystkich wydań](https://github.com/stasolejnik/elektron/releases)), otwórz plik na telefonie i zezwól
na instalację z tego źródła, gdy system o to zapyta. Kolejne wersje zainstalujesz z poziomu aplikacji.

**Z F-Droid:** wyszukaj eLektron w aplikacji F-Droid albo otwórz
[stronę aplikacji](https://f-droid.org/pl/packages/pl.zse.bydgoszcz.elektron/).

Aplikacja wymaga **Androida 8.0 lub nowszego**. Nowe wersje instalują się na wierzch poprzedniej,
a ustawienia, notatki i ulubione zostają. Wersje z GitHuba i z F-Droid mają różne podpisy, więc zmiana
źródła wymaga odinstalowania aplikacji (a z nim usunięcia jej danych).

### Oficjalne źródła

Jedyne oficjalne źródła to [wydania na GitHubie](https://github.com/stasolejnik/elektron/releases)
i [F-Droid](https://f-droid.org/pl/packages/pl.zse.bydgoszcz.elektron/). Inne strony z plikami APK
mogą kopiować wydania, ale projekt ich nie prowadzi i nie odpowiada za nie. Plik z innego źródła instaluj
tylko wtedy, gdy jego certyfikat (SHA-256) jest taki sam jak certyfikat wersji z GitHuba:

```
d36ca418313c57adb99cf55e1f1d803a29cda4b3d01785c26a535d9a6e80480e
```

Na telefonie sprawdzisz go np. aplikacją [AppVerifier](https://github.com/soupslurpr/AppVerifier),
a na komputerze poleceniem `apksigner verify --print-certs eLektron-1.1.0.apk`. Wersję z F-Droid
podpisuje F-Droid, więc ma inny certyfikat.

### Weryfikacja twórców przez Google

Od 2027 roku Google stopniowo wymaga, żeby aplikacje instalowane spoza Sklepu Play pochodziły od twórcy
zarejestrowanego w Google. **eLektron nie będzie zarejestrowany.** Twórca nie zamierza stosować się do tych
zasad: eLektron jest wolnym oprogramowaniem z publicznym kodem, rejestracja wymaga przekazania Google danych
osobowych twórcy, a o tym, jakie aplikacje można zainstalować na własnym telefonie, nie powinna decydować
jedna firma.

Dopóki wymóg nie obejmie Polski, nic się nie zmienia. Potem instalacja i aktualizacje będą wymagały
jednorazowego włączenia instalowania aplikacji od niezweryfikowanych twórców w opcjach programisty
(z ponownym uruchomieniem telefonu i dobą oczekiwania) albo instalacji z komputera przez ADB.
Więcej o tej zmianie: [keepandroidopen.org](https://keepandroidopen.org/).

## Pierwsze kroki

1. Wybierz swoją **klasę** i **grupy zajęciowe**. Plan, widżety i powiadomienia pokażą wtedy tylko Twoje lekcje.
2. Zezwól na **powiadomienia**, żeby wiedzieć o nowych zastępstwach.
3. Jeśli chcesz, wybierz przystanki w **Przejazdach** i dodaj **widżety** na ekran główny
   (Ustawienia → Widżety).

Przy pierwszym uruchomieniu krótki przewodnik pokaże, gdzie co jest. Odpowiedzi na częste pytania
i rozwiązania typowych problemów znajdziesz w [instrukcji](INSTRUKCJA.md#gdy-coś-nie-działa).

## Prywatność

- Bez konta, reklam, analityki i śledzenia.
- Klasa, grupy, notatki, przystanki i ustawienia są zapisane tylko na telefonie.
- Przejazdy nie korzystają z lokalizacji telefonu.
- Wersja z GitHuba używa Firebase wyłącznie do pushy, bez przesyłania klasy ani danych osobowych.
- Wszystkie dane aplikacji usuniesz jednym przyciskiem w **Ustawieniach → Dane**.

Pełny opis wszystkich połączeń i zapisywanych danych: **[polityka prywatności](PRYWATNOSC.md)**.

## Pomoc i zgłaszanie problemów

W **Ustawieniach → O aplikacji → Zgłoś problem** aplikacja przygotuje raport z wersją aplikacji, modelem
telefonu, stanem uprawnień i ostatnimi logami (bez nazwisk i Twoich przystanków). Raport wysyłasz sam:
dołącz go do zgłoszenia w [Issues](https://github.com/stasolejnik/elektron/issues) albo wyślij na
[elektron@tuta.com](mailto:elektron@tuta.com), opisując, co się stało i jak to powtórzyć.

## Rozwój projektu

Aplikacja jest napisana w Kotlinie z Jetpack Compose (Glance, Room, DataStore, Hilt, WorkManager, OkHttp,
Jsoup, osmdroid), minSdk 26. Powstaje w dwóch wariantach: `gms` (GitHub, powiadomienia przez Firebase Cloud
Messaging i aktualizacje w aplikacji) oraz `foss` (F-Droid, bez usług Google). Powiadomienia push wysyła
osobny [watcher](https://github.com/stasolejnik/elektron-push-watcher), który sprawdza stronę szkoły.

```sh
./gradlew :app:testFossDebugUnitTest :app:assembleFossDebug
```

Architektura, budowanie, testy, wydawanie wersji, powiadomienia push i postępowanie przy zmianach stron
szkoły: **[dokumentacja dla dewelopera](DEWELOPER.md)**. Historia zmian: [CHANGELOG.md](CHANGELOG.md).

## Źródła danych

| Dane | Źródło |
|---|---|
| Plan lekcji, lista klas, plany nauczycieli i sal | [plan.zse.bydgoszcz.pl](https://plan.zse.bydgoszcz.pl) |
| Zastępstwa i informacje szkoły | [zastepstwa.zse.bydgoszcz.pl](https://zastepstwa.zse.bydgoszcz.pl) |
| Ogłoszenia | [zse.bydgoszcz.pl](https://zse.bydgoszcz.pl) |
| Przystanki, połączenia i pojazdy na żywo | [BUSearch Bydgoszcz](https://busearch.pl/bydgoszcz) (Szymon Czaja) |
| Mapa | [OpenStreetMap](https://www.openstreetmap.org/copyright) |

## O projekcie

eLektron to nieoficjalny projekt ucznia, niezwiązany ze szkołą ani z firmą VULCAN. Inspiracją była
aplikacja [Atom](https://github.com/kacpergorka/atom) [Kacpra Górki](https://github.com/kacpergorka)
na urządzenia Apple; eLektron powstał jednak od podstaw i nie zawiera jej kodu.

Kod aplikacji piszą modele AI, Claude (Anthropic) i ChatGPT (OpenAI). Autor projektu decyduje o funkcjach
i wyglądzie, testuje aplikację na telefonach i wydaje kolejne wersje.

## Licencja

Copyright © 2026 Stanisław Olejnik.

eLektron jest wolnym oprogramowaniem na licencji [GNU GPL](LICENSE) w wersji 3 lub późniejszej.
Podziękowania i licencje zależności: [NOTICE](NOTICE).
