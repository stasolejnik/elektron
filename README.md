<div align="center">

<img src="docs/logo.png" alt="eLektron" width="112">

# eLektron

**Plan lekcji, zastępstwa, ogłoszenia i przejazdy do szkoły i ze szkoły w jednej aplikacji na Androida dla uczniów ZSE w Bydgoszczy.**

[![Wydanie](https://img.shields.io/github/v/release/stasolejnik/elektron?label=wydanie)](https://github.com/stasolejnik/elektron/releases)
[![Build i testy](https://github.com/stasolejnik/elektron/actions/workflows/ci.yml/badge.svg)](https://github.com/stasolejnik/elektron/actions/workflows/ci.yml)
[![Licencja: GPL v3+](https://img.shields.io/badge/licencja-GPL--3.0--or--later-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)

### [Pobierz eLektron 1.1.0 (.apk)](https://github.com/stasolejnik/elektron/releases/download/v1.1.0/eLektron-1.1.0.apk)

Zalecane, z powiadomieniami push.

<sub>Albo z F-Droid, bez usług Google:</sub><br>
<a href="https://f-droid.org/pl/packages/pl.zse.bydgoszcz.elektron/"><img src="https://f-droid.org/badge/get-it-on-pl.svg" alt="Pobierz z F-Droid" height="60"></a>

</div>

## O aplikacji

eLektron powiadamia o nowych zastępstwach Twojej klasy i grup, gdy tylko pojawią się na stronie szkoły,
i nanosi je na plan lekcji. Do tego strona główna z trwającą lekcją, widżety, połączenia komunikacji miejskiej
między Twoim przystankiem a szkołą i ogłoszenia. Nie wymaga konta, a pobrane dane szkolne działają bez internetu.

To nieoficjalny projekt ucznia, niezwiązany ze szkołą ani z firmą VULCAN. Aplikacja jest
inspirowana [Atomem](https://github.com/kacpergorka/atom) [Kacpra Górki](https://github.com/kacpergorka)
na urządzenia Apple, ale została napisana od podstaw i nie zawiera jego kodu.
Kod tworzą Claude (Anthropic) i ChatGPT (OpenAI); ja wybieram funkcje i testuję aplikację.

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

## Funkcje

- **Powiadomienia o zastępstwach:** nowe zastępstwo dla Twojej klasy i grup z dniem, lekcją, przedmiotem
  i nauczycielem - w wersji z GitHuba zwykle w ciągu kilku minut. Także ogłoszenia, informacje szkoły,
  przypomnienia o lekcjach i notatkach, ciche godziny.
- **Plan lekcji z zastępstwami:** dzień i tydzień, tylko Twoje grupy zajęciowe, zastępstwa naniesione na lekcje,
  skrócone lekcje z informacji szkoły i dni wolne (święta, przerwy, ferie).
- **Powiadomienie na żywo:** w dni lekcyjne co trwa, ile zostało do dzwonka i co dalej (także na pasku stanu
  w Androidzie 16).
- **Strona główna i widżety:** trwająca lub najbliższa lekcja, czas do końca lekcji, zastępstwa i dojazd; widżety
  Plan dnia, Następna lekcja, Zastępstwa i Przejazdy oraz kafelek szybkich ustawień.
- **Zastępstwa:** zmiany dla Twojej klasy i grup na kolejne dni, informacje szkoły w całości i zastępstwa zajęć
  łączonych, przy których szkoła nie podała klasy.
- **Przejazdy:** autobusy i tramwaje rano do szkoły (ile zapasu do lekcji) i po lekcjach ze szkoły,
  opóźnienia na żywo i pozycja pojazdu na mapie. Bez GPS.
- **Notatki do lekcji:** np. „kartkówka”, z przypomnieniem dzień wcześniej albo przed lekcją.
- **Ogłoszenia:** wyszukiwanie, czytanie w aplikacji, ulubione i zapisana lista bez internetu.
- **Plany szkoły:** plany nauczycieli i sal z zastępstwami i szczegółami lekcji oraz wolne sale na wybraną lekcję.
- **Kalendarz:** eksport lekcji do pliku .ics.
- **Wygląd:** motyw, kolor akcentu, tła i zastępstw, kolory z tapety, własne nazwy i kolory przedmiotów, dwie ikony
  aplikacji; układ na tablety i ekran w poziomie.
- **Na start:** wybór klasy i grup oraz krótki przewodnik po aplikacji (można go pominąć). Aplikację
  polecisz kodem QR z Ustawień.

Jak korzystać z aplikacji i co zrobić, gdy coś nie działa: **[INSTRUKCJA.md](INSTRUKCJA.md)**.

## Instalacja

**Z GitHuba (zalecane):** pobierz [eLektron-1.1.0.apk](https://github.com/stasolejnik/elektron/releases/download/v1.1.0/eLektron-1.1.0.apk)
([wszystkie wydania](https://github.com/stasolejnik/elektron/releases)), otwórz plik na telefonie
i zezwól na instalację z tego źródła. Ta wersja ma powiadomienia push o zastępstwach i aktualizacje w aplikacji.

**Z F-Droid:** [strona aplikacji](https://f-droid.org/pl/packages/pl.zse.bydgoszcz.elektron/). Bez usług
Google - o zastępstwach dowiaduje się z okresowego sprawdzania w tle; aktualizacje kilka dni po GitHubie.

Wymaga **Androida 8.0 lub nowszego**. Nowe wersje instaluj na wierzch poprzedniej - ustawienia,
notatki i ulubione zostają. Wersji z GitHuba i z F-Droid nie da się zainstalować jedna na drugą
(inne podpisy); zmiana źródła wymaga odinstalowania.

**Weryfikacja twórców aplikacji przez Google:** od 2027 roku Google stopniowo wymaga, żeby aplikacje
instalowane spoza Sklepu Play pochodziły od twórcy zarejestrowanego w Google. **eLektron nie będzie
zarejestrowany** - twórca nie zamierza stosować się do tych zasad: eLektron to wolne oprogramowanie
z publicznym kodem, rejestracja wymaga przekazania Google danych osobowych twórcy, a o tym, jakie aplikacje
można zainstalować na własnym telefonie, nie powinna decydować jedna firma. Do czasu, gdy wymóg obejmie
Polskę, nic się nie zmienia. Potem instalacja i aktualizacje będą wymagały jednorazowego włączenia
instalowania aplikacji od niezweryfikowanych twórców w opcjach programisty (z ponownym uruchomieniem
telefonu i dobą oczekiwania) albo instalacji z komputera przez ADB. Więcej: [keepandroidopen.org](https://keepandroidopen.org/).

**Oficjalne źródła to tylko [wydania na GitHubie](https://github.com/stasolejnik/elektron/releases)
i [F-Droid](https://f-droid.org/pl/packages/pl.zse.bydgoszcz.elektron/).** Inne strony z plikami APK
mogą kopiować wydania, ale projekt ich nie prowadzi i nie odpowiada za nie. Plik z innej strony
instaluj tylko wtedy, gdy ma ten sam certyfikat co wersja z GitHuba (SHA-256):

```
d36ca418313c57adb99cf55e1f1d803a29cda4b3d01785c26a535d9a6e80480e
```

Sprawdzisz go na telefonie np. aplikacją [AppVerifier](https://github.com/soupslurpr/AppVerifier)
albo poleceniem `apksigner verify --print-certs eLektron-….apk`. Wersję z F-Droid podpisuje F-Droid.

## Prywatność

Bez konta, reklam i analityki. Ustawienia, notatki i przystanki są tylko na telefonie, a Przejazdy
nie korzystają z GPS. Szczegóły wszystkich połączeń (strony szkoły, BUSearch, OpenStreetMap, w wersji
z GitHuba także Firebase i GitHub): [PRYWATNOSC.md](PRYWATNOSC.md). W **Ustawieniach → Dane** usuniesz wszystkie
dane aplikacji jednym przyciskiem.

## Zgłaszanie problemów

W **Ustawieniach → O aplikacji → Zgłoś problem** przygotujesz raport z wersją aplikacji, telefonem
i ostatnimi logami. Opisz problem w [Issues](https://github.com/stasolejnik/elektron/issues)
albo napisz na [elektron@tuta.com](mailto:elektron@tuta.com).

## Dla osób rozwijających projekt

Kotlin, Jetpack Compose, Glance, Room, DataStore, Hilt, WorkManager, OkHttp, Jsoup i osmdroid; minSdk 26.
Dwa warianty: `gms` (GitHub, powiadomienia FCM, aktualizacje w aplikacji) i `foss` (F-Droid, bez usług Google).

```sh
./gradlew :app:testFossDebugUnitTest :app:assembleFossDebug
```

Budowanie, wydania, powiadomienia push, zmiany stron szkoły i API BUSearch, rozwiązywanie problemów:
**[DEWELOPER.md](DEWELOPER.md)**. Historia zmian: [CHANGELOG.md](CHANGELOG.md).

## Źródła danych

| Dane | Źródło |
|---|---|
| Plan lekcji, lista klas, plany nauczycieli i sal | [plan.zse.bydgoszcz.pl](https://plan.zse.bydgoszcz.pl) |
| Zastępstwa | [zastepstwa.zse.bydgoszcz.pl](https://zastepstwa.zse.bydgoszcz.pl) |
| Ogłoszenia | [zse.bydgoszcz.pl](https://zse.bydgoszcz.pl) |
| Przystanki, połączenia i pojazdy na żywo | [BUSearch Bydgoszcz](https://busearch.pl/bydgoszcz) (Szymon Czaja) |
| Mapa | [OpenStreetMap](https://www.openstreetmap.org/copyright) |

## Licencja

Copyright © 2026 Stanisław Olejnik.

eLektron jest wolnym oprogramowaniem na licencji [GNU GPL](LICENSE) w wersji 3 lub
późniejszej. Podziękowania i informacje o zależnościach: [NOTICE](NOTICE).
