# Units and hyphen pairs

How the parser reads a unit that is written away from the street line, and two numbers joined by a hyphen. Floors and buildings have fields of their own and are taken off the lines before any of this is read; see [floors-and-buildings.md](floors-and-buildings.md). This file holds the rules, the evidence behind them and the known limits. `CLAUDE.md` holds a short summary and points here.

It describes what the parser does now. What changed between releases is in the release notes.

## Words used here

- **Unit word** (unit designator in the code): `APT`, `SUITE`, `UNIT`, `APP`, `RM`, `PH` and the like. A floor or building word is not one, except where the text says so. `LOCAL`, `PIÈCE`, `SALLE` and `CHAMBRE` are unit words only when a unit follows them; see [below](#french-words-that-are-unit-words-only-before-a-unit-markunitwords).
- **Unit-only line**: a line that holds nothing but units (`APT 4`).
- **Pair**: two numbers joined by a hyphen at the start of a street line (`5-123 MAIN ST`, `10123 - 99 ST NW`).
- **The register**: Statistics Canada's National Address Register (NAR), 17.3 million addresses. **The municipal files**: the Open Database of Addresses (ODA). Counts in this file come from them.

## The rules in short

These are the repository owner's rulings. The sections below give the detail.

1. A line that holds only units sets the unit and leaves the street alone.
2. With no unit word anywhere in the address, a pair is a unit and a street number, as Canada Post writes it.
3. A unit given with a unit word, anywhere in the address, is kept over the first number of a pair. Both numbers then go to the street number, whatever they are. A unit word straight in front of the pair belongs to its first number instead: `UNIT 5-123 MAIN ST` is unit 5 at 123. A floor or a building changes nothing: `5-123 MAIN ST` with `12TH FLOOR` or `TOWER B` is unit 5 at 123. Neither does a unit after a name: `FIRST CANADIAN PLACE, SUITE 900` above `5-123 MAIN ST` is unit 5 at 123.
4. A hyphen before a numbered street (`10123 - 99 ST NW`) is not Canada Post's form. It is read as a street number and a street only where something definite settles it. Everything else keeps Canada Post's reading and is listed under [Known limits](#known-limits).

## Units written away from the street line

A unit can sit on a line of its own, between commas or after a name, not only on the street line. On the street line it can come before the street number or after the street.

### A line that holds only units (`unitOnlyLine`)

- It sets the unit and leaves the street fields alone, before or after the street line.
- It is one or more unit words, each followed by a value: `APT 4`, `APT4`, `UNIT PH 4`. Floors and buildings may stand among them: `SUITE 200 FLOOR 2`, `BLDG 4, UNIT 12`.
- A floor may be written as a number or ordinal before the floor word: `2ND FLOOR`, `3E ÉTAGE`, `SUITE 100 2ND FLOOR`. The two may be one word: `2ETAGE`, `2NDFLOOR`, `2FLR`. In the value of another unit word it is kept as written: `APT 8FLR` gives unit 8FLR and `UNIT 10-2NDFLOOR` gives unit 10-2NDFLOOR.
- The check comes before the look-ahead that the parser uses after a unit word on a street line, which would take the value as the street number.

### What counts as a value (`unitValue`)

- Numbers, single letters and codes that contain a digit: `4`, `A`, `4B`, `A-101`, `4-A`, `405-2`, `1/2`, `12 B`.
- A second number after a space ends the value, so `APT 6 1236 4E-ET-5E-RANG` stays a street line.
- The length of a value is not checked, so a telephone number written after a unit word comes back as the unit (`OFFICE 416-555-1234`); the street is left alone.

### Word values (`isUnitValueWord`)

A word is a value only after `APT`, `APARTMENT`, `UNIT`, `SUITE`, `APP` or `APPARTEMENT`, and only if it is one of:

- a word the register uses as a unit (`BSMT`, `UPPR`, `LWR`, `REAR`, `MAIN`, `FRONT`, ...);
- `BSMT`, `UPPR`, `LWR` or `REAR` with a compass letter (`BSMTW`);
- a repeated letter (`AA`);
- another unit word (`UNIT PH`).

Other words are not units: `APARTMENT THERAPY`, `SUITE DREAMS`, `STE ANNE`. The register also writes `SIDE` and `MAIN` with a compass letter (`MAINW`, 34 addresses); those are left out so that `MAINE` stays an ordinary word.

### A unit after the street, on the street line (`unitStartAfterStreet`)

A unit written after the street is read as a unit-only line written at the end of the street line. The parser looks for the longest end of the line that is a unit-only line and has a street in front of it, and reads what is in front as the street. The street then comes back as it does with no unit after it. The line must start with the street number.

- **The street's type does not matter,** nor where it is written: `11580 HIGHWAY 7 SUITE 9`, `2200 KINGSWAY APT 4`, `3255 BROADWAY E UNIT 91`, `1839 COUNTY RD 35 APT 607`, `123 RUE PRINCIPALE APP 4`, `238 AVENUE K N UNIT 62`.
- **The unit is anything a unit-only line may hold:** `APT5`, `APT B`, `PH 12`, `2ND FLOOR`, `FLOOR 2 SUITE 9` (unit 9 on floor 2), `UNIT APT PH 4` (`PH4`). A comma or a hyphen may stand before it.
- **A letter that is also a direction is the unit when it follows a unit word.** `123 MAIN ST APT E` gives unit E, and `123 KING ST E APT W` gives unit W on KING ST with direction E. After a building word it is the building's: `123 MAIN ST BLDG E` gives building BLDG E.
- **A direction letter after the unit's value belongs to the unit,** as on a unit-only line: `123 MAIN ST UNIT 4 N` gives unit `4 N` and no direction. A direction of two letters or written in full is not part of a unit-only line. After a street that ends with its type it is the street's: `123 MAIN ST UNIT 4 NORTH` gives unit 4 and direction NORTH.
- **What is in front must be a street.** A French type standing alone is not one, nor are words that end in `DE`, `DU`, `DES`, `LA`, `LE`, `LES`, `AU` or `AUX`. A unit word after them is the street's name, and the unit starts later: `123 RUE BUREAU APP 4` is unit 4 on rue Bureau, and `123 RUE DE LA PORTE APP5` is unit 5 on rue de la Porte.
- **A unit word with no value of its own can be the last word of the street's name** (`isLastWordOfName`). `123 OLD POST OFFICE APT 4` is unit 4 on OLD POST OFFICE, and `123 CH POIRIER OFFICE APP 4` is unit 4 on chemin Poirier Office. Two things must hold. The street is not already complete in front of it: the words before it do not end with the street's type, a direction or a number, and no comma or hyphen stands before it. So `123 MAIN ST OFFICE SUITE 4` is suite 4 on MAIN ST, and `4755 RUE SHERBROOKE E BUREAU APP 22` is unit 22 on rue Sherbrooke E. And it is `TOWER`, `OFFICE`, `PORTE`, `BUREAU` or `BUILDING`, the unit words that end the name of a register street (Radio Tower Rd, chemin Poirier Office, rue de la Porte, Tourist Bureau Rd, Ship Building Rd): `2200 KINGSWAY PENTHOUSE SUITE 4` gives `PH4` on KINGSWAY, and `1 PLACE VILLE MARIE FLOOR BUREAU 12` gives unit 12 at Place Ville Marie. The cost is listed under [Known limits](#known-limits).
- **A unit word straight before the unit is not left in the street** (`isUnitLeftInStreet`). An end of the line can be a unit-only line and still be only the last part of the unit: `PH2` of `123 MAIN ST PENTHOUSE PH2`, and `2ND FLOOR` of `123 MAIN ST APT PHA 2ND FLOOR`. The parser sees that in two cases: a unit word stands straight before that end, or a unit word and its value follow the street's type. Such a line is read by the search after the street type, described next. So is a line with no end that is a unit-only line.
- **Only the last 16 words, numbers and marks of the line are tried.** No unit is that long, and the limit keeps the time a very long line takes in proportion to its length.

The search after the street type (`extractTrailingUnit`) looks for a unit word straight after the last street-type word on the line, other than the line's first word, with at most a direction between them. It takes everything after the unit word as the value: `123 MAIN ST APT 4 BUZZER 12` gives unit `4 BUZZER 12`. It also holds the rule for `STE` below.

Checked against the register: each of its 232,532 streets (counted by province) was written alone and with each of 15 units after it: `APT 4`, `APT E`, `SUITE 200`, `UNIT 12B`, `APT5`, `PH 12`, `2ND FLOOR`, `FLOOR 2 SUITE 9`, `UNIT BSMT`, `BLDG E`, `UNIT 4 N`, `STE B.`, `RM 710D`, and `APT 4` after a comma and after a hyphen. A street with a French type (`RUE`, `AV`, `BOUL`, `CH`, `RANG`, `MONTÉE`, `CROIS`, `IMP`, `ALLÉE`) was written type first, with `APP`, `BUREAU` and `ÉTAGE` for `APT`, `SUITE` and `FLOOR`. Every one gives the unit, floor and building that the same words give on a line of their own, and the street fields it gives alone. The one exception is `TOURNAMENT TOUR`, which keeps `APT5` and `2ND FLOOR` in its name.

### `STE` on the street line: suite or Sainte (`isSteForSainte`, `isTypeWordInsideName`)

`STE` and a name are not a unit-only line, so a line that ends with them is read by the search after the street type, which looks for a unit after the last street-type word on the line. In a French street name that word can be part of the name, and `STE` after it is then Sainte: `3755 CH DE LA COTE STE CATHERINE` and `123 GRAND RANG STE CATHERINE` have no unit, and the name is kept whole. A unit after such a name is read as after any street: `3755 CH DE LA COTE STE CATHERINE APP 4` gives unit 4.

`STE` is read as Sainte when both of these hold:

- **The type word before it is part of a French name.** The word in front of the type word, or the line's first word, shows that:
  - `DE`, `DU`, `DES`, `LA`, `LE`, `LES`, `AU` or `AUX` before any type word (`CH DU MT STE ANNE`, `3755 DE LA COTE STE CATHERINE`);
  - a French ordinal before a type word French uses (`1ER RANG STE CÉCILE`, `1RE AV STE AGATHE`);
  - `GRAND`, `PETIT`, `VIEUX`, `ANCIEN`, `HAUT`, `BAS`, `NOUVEAU` or the feminine of one of them, before a type word only French uses (`GRAND RANG STE CATHERINE`);
  - a French type as the line's first word, when the type word is one that streets are named with (`AV PARK STE ANNE`, `CH COTE STE ANNE`).
- **A name follows.** `STE` is still read as a unit word before a value with a digit, a single letter, one of the words in the list above or another unit word (`STE 200`, `STE B`, `STE BSMT`, `STE PH`).

A street that ends with its type is not read this way, whether it is English (`1235 AVENUE RD STE PHA`, `100 GRAND AVE STE RC`) or French written name first (`135 SÉVIGNY RUE STE STH`). Nor is `STE` after a direction or after another unit word (`12 AV DU PARC O STE RC`, `12 AV DU PARC UNIT STE RC`). Each of these gives the word after `STE` as the unit.

The register has 14 streets that get a false unit without this rule when they are written by hand, with `STE` and no hyphens (2,839 addresses). All 14 are read with no unit.

### Penthouse units keep `PH` (`unitAsRecorded`)

- A unit word is normally not part of the unit: `APT 12` gives 12. Penthouse 12 is a different unit from unit 12, so `PH 12`, `PH12`, `PH. 12` and `PENTHOUSE 12` all give `PH12`, on the street line or on a line of their own. The register writes penthouse units the same way (`PH04`).
- A value that already starts with `PH` is not doubled (`APT PH04`, `PENTHOUSE PH2`).
- `PH` goes only in front of a value with a digit or of a single letter, so a word after a penthouse word is left alone: `PH APT 123 MAIN ST` gives `APT`, not `PHAPT`. Two letters (`PH AB`) and a unit joined to its word (`PH APT4`) are left alone too.
- One unit word written in front of another only introduces it, after the street and on a line of its own: `123 MAIN ST UNIT PH 4` gives `PH4`, `123 MAIN ST APT FLOOR 2` gives unit and floor 2 and `123 MAIN ST UNIT APT PH 4` gives `PH4`.
- A penthouse word written first stays the unit word in front of an apartment, suite or unit word (`PENTHOUSE SUITE 4` gives `PH4`), but not in front of a floor (`PENTHOUSE FLOOR 30` gives unit and floor 30).
- A comma at the end of the line and a period at the end of the value are ignored.

### French words that are unit words only before a unit (`markUnitWords`)

`LOCAL`, `PIÈCE`, `SALLE` and `CHAMBRE` name a room in French addresses, and `TOUR` and `ÉDIFICE` a building. Elsewhere they are ordinary words. Each use is settled once, before anything else is read. Where one of the first four is a unit word, every rule in this file applies to it. `TOUR A` and `ÉDIFICE 2` are buildings.

- **A value must follow:** a number, a code with a digit or one letter (`LOCAL 12`, `PIÈCE C-10`, `TOUR A`), also in one word (`LOCAL12`). After `TOUR` it may be a side: `TOUR EST`.
- **The word is part of a name:**
  - after a French linking word or adjective: `CH DE LA TOUR N`, `RUE DU GRAND TOUR E`;
  - after an ordinal that starts a building's name: `9E TOUR EST`, but `123 AV 100E TOUR EST` gives building TOUR EST;
  - before an ordinary word, when the value is the letter A or the word is `TOUR` or `ÉDIFICE`: `CHAMBRE A COUCHER`, `ÉDIFICE 1234 MÉLÈZE`;
  - above the street, before ordinary words with no other number: `LOCAL 41 GRILL`, `PIECE 2 PEACE`;
  - at the start of a company's name: `ÉDIFICE 1234 (2020) INC`.
- **`LOCAL 12` can also be a union's local.** It is a name above the street under a line with a union's word (`UNIFOR`, `SYNDICAT DES MÉTALLOS`; `UNION_WORDS`). With no street number in the address, it is a name on the first line or beside a box. Everywhere else it is a room, also in English and outside Quebec.
- **`TOUR` or `ÉDIFICE` with no value starts a building's name:** `TOUR DES PINS`, `ÉDIFICE LAFONTAINE`. See [floors-and-buildings.md](floors-and-buildings.md#buildings). `TOUR RD` and `TOUR HILL RD` are streets.

Of 1.9 million real addresses, 2,238 have `LOCAL`, `PIÈCE`, `SALLE` or `CHAMBRE` and a unit, 2,141 of them with `LOCAL`. Checked by a script against the address text, 2,183 of the 2,238 give the unit, a street without the unit's word, and the city when each part is on its own line, and 2,131 when the address is on one line.

### A unit after a name (`setUnitsAfterNamesAside`)

`FIRST CANADIAN PLACE, SUITE 900` above or below `123 MAIN ST` gives unit 900, and the name keeps its field without the unit. The units are taken off the name before the lines get their roles, so the line is read as the name alone would be, and they are recorded when every line has been read.

- **A comma, a space or a hyphen before the unit makes no difference.** The unit is anything a unit-only line may hold, up to the end of the line: `LARKSPUR HALL PH 12`, `SMITH & JONES UNIT B`. The unit word needs a value, so `HAMPTON SUITES` and `EXECUTIVE SUITE` are names.
- **The name can be any name,** also one after `C/O`: `MAPLE PIZZA UNIT 28`, `C/O JANE ROY, SUITE 900`. A line with a street number, a box or a route in front of the unit is not a name. Nor are the words right after a street number (`123, RUE LARKSPUR TOWER PORTE 12`), or a word for an office in front of a unit (`BUREAU PH5`).
- **The unit is read when no field is left for the name.** Below `JOHN SMITH` and `ACME WIDGETS`, `FIRST CANADIAN PLACE SUITE 900` gives the unit and the name is lost, as it is with no unit.
- **On one line** the same holds for each part between commas: `123 MAIN ST, FIRST CANADIAN PLACE SUITE 900, TORONTO ON`. The city starts after the unit.
- **Beside a box or a route** the unit is read too.
- **A floor or the name of a building** goes to its own field, as after a comma: `LARKSPUR HALL 5TH FLOOR`, `LARKSPUR TOWER SUITE 900`. See [floors-and-buildings.md](floors-and-buildings.md).
- **When the line is a street with no number,** the unit is the street's: `123` above `MAIN ST UNIT 5`.
- **A word for an office or a building with no value of its own ends the name:** `LARKSPUR LAW OFFICE UNIT 5` is unit 5 at LARKSPUR LAW OFFICE.

These stay in the name (`isPartOfName`):

- `LOCAL 12` after a space or a hyphen, which is most often a union's: `UNIFOR LOCAL 12`. After a comma it is a unit unless a union's word comes before it. After the name of a building or a place it is a unit: `LARKSPUR CENTRE LOCAL 12`, `PAVILLON LARKSPUR LOCAL 12`. Such a name ends in a word like `CENTRE`, `PLACE` or `TOWER`, or starts with one like `PAVILLON` or `COMPLEXE` (`isPlaceName`);
- `RM 123` in Saskatchewan and Manitoba, where it is a rural municipality, and `PH D`, unless a building's or a place's name comes before them;
- `HEAD OFFICE 12`, `POST OFFICE A` and `DEPT 5`;
- a unit after `&`, `AND` or a French linking word: `LES AMIS DE LA CHAMBRE 12`.

Of 1,891,805 real addresses, 1,639 have a line that is a name and one unit or floor, beside a line that starts with a number. With each part on its own line 1,633 give a unit, and 1,600 the one written there; most of the other 33 write a second unit, which is kept. On one line 1,633 give a unit and 1,601 that one. Of 816,655 real business names nine lose their ending, as `MAPLE PIZZA UNIT 28` does.

### Which unit is kept (`recordUnitFromOwnLine`, `recordUnitFromStreetLine`)

When an address gives more than one unit, one is kept, in this order:

1. a unit proper with its unit word on the street line (`123 MAIN ST APT 7`);
2. a unit proper on a unit-only line;
3. the first number of a pair (`5-123 MAIN ST`), which no unit word marks as a unit;
4. a unit after a name (`FIRST CANADIAN PLACE SUITE 900`);
5. the floor, wherever it is written.

A building is never the unit.

Notes:

- Of two of the same kind on unit-only lines, after the street or after names, the first is kept.
- When another unit is kept, a name with a unit after it stays whole: `FIRST CANADIAN PLACE SUITE 900` above `123 MAIN ST APT 5` is unit 5, with that name.
- A unit after a name that goes to `building` counts as a unit on a line of its own, because no name is left on the line: `LARKSPUR TOWER, SUITE 900` above `5-123 MAIN ST` is unit 900 at `5-123`.
- The order is for one street line and its unit lines. Of two street lines the later is kept with its unit (`100 KING ST W SUITE 500` then `5-123 MAIN ST` gives unit 5), and when the later line has no unit the earlier line's unit stays. It also stays when the later line's unit is after the street, which is listed under [Known limits](#known-limits).
- A unit after the street is left out of the street even when another unit is kept: `APT 3 11580 HIGHWAY 7 SUITE 9` gives unit 3 on HIGHWAY 7.
- After the street, a floor and a unit may come in either order: `123 QUEEN ST W FLOOR 2 SUITE 9` and `123 QUEEN ST W SUITE 9 FLOOR 2` both give unit 9 on floor 2.

### A line that starts with a unit word but holds more than units

Which line is the street is decided over all the lines together; see [which-line-is-the-street.md](which-line-is-the-street.md). When another line is the street, such a line gives only the unit it starts with (`APT 3 BSMT` gives 3, `SUITE 3400 FIRST CANADIAN PLACE` gives 3400, `UNIT B 2200 KINGSWAY` beside `123 MAIN ST` gives B). If it starts with no unit (`TOWER RD`, `OFFICE PARK`) it is a name. A line that starts with a unit joined to its word (`APT204 BUZZER 1234`) is treated the same way, and a comma may stand between a joined unit and the street number (`APT204, 250 KING ST W`).

- **A unit word with no unit value and no street number after it is the first word of the street's name** (`unitWordStartsStreetName`). `TOWER HILL RD` gives name `TOWER HILL`, `STE ANNE RD` gives `STE ANNE`, and `TOWER RD` gives name `TOWER` and type `RD`.
  - The register has streets whose name starts with a unit word for nine of the unit words: `TOWER`, `BUR`, `STE`, `OFFICE`, `PORTE`, `APARTMENT`, `BUREAU`, `UNIT` and `BUILDING`. They hold 6,071 addresses; `BUR OAK AVE` has 1,739 and `TOWER RD` 1,410.
  - The rule is the same for every unit word, so `APT QUEEN ST` gives name `APT QUEEN`.
  - The unit word stays out of the name when what follows is a value it can have: a single letter after any unit word (`APT B QUEEN ST`), or a word such as `MAIN` or `FRONT` after an apartment, suite or unit word (`APT MAIN ST` gives name `MAIN`). It also stays out before another unit word, a comma or a hyphen.
  - The street number may be on the line above (`1001` then `BUR OAK AVE`), and a unit may be on a line of its own or after the street (`TOWER RD SUITE 9`).
- **A unit, then a space or a comma, then a street number and a street** (`UNIT 4 250 KING ST W`) is the street, also under a business name that could be one (`24 HOUR PET CENTRE`).
- **A unit word straight in front of a pair labels its first number** (`streetAfterLabeledPair`). `UNIT 5-123 MAIN ST` and `UNIT 5 - 123 MAIN ST` give unit 5 at 123, as does `UNIT 5-123` above `MAIN ST`. The unit may have a letter after its number: `UNIT 4B-301 MAIN ST` is unit 4B at 301. It may also be one letter when the hyphen has a space before it: `UNIT B - 301 MAIN ST` is unit B at 301. Another hyphen may stand before the street (`UNIT 5 - 123 - 99 ST NW`). `APT 394-396 QUEEN ST` gives unit 394 at 396. What comes after the pair can change that:
  - A numbered street with nothing after it but a direction or a unit is the street: `UNIT 5-123 12TH AVE`, `UNIT 5 - 123 99 ST NW` and `UNIT 5-123` above `12TH AVE` give unit 5 at 123.
  - A street number makes the pair a compound unit: `APT 405-2 123 MAIN ST` gives unit `405-2` at 123. So does a number before a lettered avenue: `APT 405-2 123 AVENUE N` in Saskatoon is 123 on Avenue N.
  - A numbered street can take the second number: `APT 10123-99 ST NW` is number 10123 on 99 ST NW.
  - The counts: of 383 real addresses with a number after the pair, the register has 322, by street and by postal code or city. 222 are a unit and a street number, all on numbered streets. 100 are a compound unit before a street number, none of them on a numbered street.
- **A floor in front of the street number** is taken off like any other: `2ND FLOOR 100 KING ST W` gives unit and floor 2 at 100 KING ST W, and `2ND FLOOR 1236-1238 QUEEN PL N` gives unit 1236 at 1238 on floor 2. With `2ND FLOOR, UNIT 1, 100 KING ST W` the unit is 1.
- **What is a street number** (`isStreetNumberToken`): a number, with letters or not (`123A`, `20E`), but not an ordinal (`2ND`, `1ER`, `3EME`). A number with the single letter E can be either; the register has 4,063 street numbers that end in E.
  - It is an ordinal when a floor word comes next (`3E ÉTAGE`, `14E. FLOOR`), or a street type with nothing after it but a direction (`12E AVENUE`, `12E AVENUE O`).
  - Otherwise it is a street number: `20E MAPLE CRT`; `250E ST CLAIR AVE W`, where `ST` is part of the name; and `4735E RUE PRINCIPALE`, where the name follows the street type.
  - After a unit word, a period, comma or hyphen between the number and the word is passed over (`APP 4 14E. FLOOR`). The direction may be written with periods (`12E AVENUE N.E.`).

### A single line with commas (`tryCommaSplit`)

A line that starts with a name is covered in [which-line-is-the-street.md](which-line-is-the-street.md#a-single-line-with-commas).

- A unit segment before or after the street becomes a unit-only line: `123 MAIN ST, APT 4, TORONTO ON`; `APT A, 123 MAIN ST, TORONTO ON`.
- A unit at the start that has no plain number (`APT A`) is passed over only when what follows it starts like a delivery line (a number, `PO BOX`, another unit), so `APT A, TORONTO, ON M5V 2Y7` gives unit A and municipality `TORONTO`.
- If that reading finds no place to split, the line is read again without passing over the unit, so `APT A, 123, RUE PRINCIPALE TORONTO ON M5V 2Y7` keeps its province and postal code.
- A unit with a plain number (`APT 4`) is always passed over, by the rule for the French comma after a number.

## Two numbers with a hyphen

### Unit and street number, or a range

Two numbers with a hyphen (`1236-1238 QUEEN PL N`, `5-123 MAIN ST`) are unit and street number, as Canada Post writes them.

The words cannot tell that from a range of street numbers. Count a pair as range-like when the two numbers have the same number of digits (two or more), the same parity, the first below the second and at most 10 apart. The municipal files hold about 2,400 street numbers written that way (`14-16 STRATHEARN AVE`), and the register holds about 15,000 real unit-and-number pairs that fit the same description (unit 512 at 518).

When the address also gives a unit with a unit word, that unit is kept and both numbers go to the street number: `1236-1238 QUEEN PL N` with `RM 710D` is unit 710D at `1236-1238`.

- A floor or a building does not count: with `2ND FLOOR` it is unit 1236 at 1238 on floor 2, as `5-123 MAIN ST` with `FLOOR 2` is unit 5 at 123 on floor 2.
- The unit word may be on a line of its own, between commas on a single line, after the street on the street line (`1236-1238 QUEEN PL N RM 710D`) or before the pair (`RM 710D 1236-1238 QUEEN PL N`). The order of a unit line and the street line does not matter.
- This holds for whatever two numbers the pair has, so `5-123 MAIN ST` with `APT 7` is unit 7 at `5-123`.
- It holds even when the first number repeats the unit: `4-123 MAIN ST` with `APT 4` is unit 4 at `4-123`, because the unit word is the surer sign and the worst case is a street number that repeats the unit.
- One exception: when a later street line gives the street number, the earlier pair is not put back (`9123-4567 QUÉBEC INC`, `123 RUE PRINCIPALE`, `APP 4B` is unit 4B at 123).
- A later line that gives a unit with a unit word but no street number leaves both numbers in the street number: `5-123 MAIN` then `APT 5A KING ST W` is unit 5A at `5-123`.

### A hyphen written before a numbered street (`endOfNumberedStreet`)

Canada Post's rules give a hyphen one meaning: it joins a unit to a street number (`5-123 MAIN ST`). A numbered street takes a space and no hyphen (`10123 99 ST NW`), and written that way every form parses with no doubt.

People also write `10123 - 99 ST NW`. By the rules that is unit 10123 at number 99, and the parser reads it so unless one of the three things below settles that the second number is the street's name.

#### 1. The street's type and what follows it

A street type follows the second number and the street ends there: nothing comes after the type but direction words (`NW`, `S`, `N.W.`, `NORTHWEST`, `EST`), and then a unit: one that a unit-only line may hold, or a unit word whose value starts with a single letter or with a code that has a digit. Read as unit and number, such a street would have no name, so these are street number, then street:

- `10123 - 99 ST NW`
- `15300 - 68 AVE`
- `123 - 8 LINE`
- `10123 - 99 STREET NORTHWEST`
- `10123 - 99 ST NW SUITE 500`
- `10123 - 99 ST NW UNIT BSMT`
- `10123 - 99 ST NW 2ND FLOOR`

The type may be written against the number: `10123 - 99ST NW` is read the same way. See [street-words.md](street-words.md#a-type-joined-to-its-number).

The type must be one that the register's numbered streets have after their name (`NUMBERED_STREET_TYPES`): `ST`, `STREET`, `AVE`, `AVENUE`, `AV`, `RD`, `ROAD`, `LINE`, `SIDERD`, `SIDEROAD`, `CONC`, `BLVD`, `CRES`, `DR`, `DRIVE`. The register's numbered streets of these types hold 880,000 of the 952,000 addresses on a street named by a number.

- Any other type word keeps Canada Post's reading, because it is often a street's name: `7-9 FRONT O`, `5-123 ESPLANADE`, `5-123 RANG NORD`.
- So do four long forms that are the names of streets with many addresses, for the writer who leaves such a street's type out: `CRESCENT`, `CONCESSION`, `LOOP`, `BOULEVARD`. `202-1455 CRESCENT` is unit 202 at 1455 rue Crescent. The counts are in the javadoc of `NUMBERED_STREET_TYPES`.

#### 2. An avenue word followed by a single letter that is also a direction

`1237 - 4 AVE S` is number 1237 on 4 Avenue South in Lethbridge, and `5-123 AVENUE N` is unit 5 at 123 on Avenue N in Saskatoon. The words are the same.

What the register shows:

- **Numbered avenues written with a bare number.** Its 12,667 addresses on an avenue whose name is a bare number (`4 AVE S`), with a one-letter direction, are all in Alberta and British Columbia but one. The other provinces write the name as an ordinal (`2ND AVE S`; Saskatchewan has 10,277 such addresses, and British Columbia 125,953 beside its 1,599 bare numbers). An ordinal after a hyphen reads correctly in every province, because it cannot be a street number (`700 - 2ND AVE S`).
- **Avenues named by a direction letter.** Its 2,013 addresses on an avenue named N, S, E, W or O are in Saskatchewan (1,910), Ontario and Quebec. The letter is the name there: the register keeps a street's name and its direction in separate columns, and Saskatoon, which has an avenue for every letter from A to Y, has 300 addresses with name `AVENUE N` and direction `S` (Avenue N South).
- **The second direction.** Saskatoon's lettered avenues always carry that direction, so the full form is `5-123 AVENUE N S`. The letter alone is the whole street only in Ottawa (`AVENUE N`, `O` and `S`, 91 addresses) and Mont-Louis QC (12).
- Municipalities name streets, not Canada Post, and Saskatoon's lettered avenues date from 1903.

What the parser does with it:

- **In Alberta and British Columbia** the letter is a direction and the line is a numbered street (`PROVINCES_WITHOUT_AVENUE_NAMED_BY_DIRECTION`). The province is the one on the region line, or the one its postal code gives.
- **In every other province, and when the region line gives neither,** two things on the street line settle most lines:
  - **A second direction after the letter** makes the letter the avenue's name (`secondDirectionFollows`): `512-110 AVENUE S S` is on Avenue S South, and no numbered avenue has two directions. All 1,910 Saskatchewan addresses on these avenues are written that way (Saskatoon, and Avenue E North East in Moose Jaw). Two letters that spell one direction with a space between them (`N W`) do not count.
  - **A second number below 100** is the avenue's name, and the letter its direction (`isBelowHundred`): `1237 - 4 AVE S` is number 1237 on 4 AVE S in Saskatoon, and so is the same line with no province at all. Where street numbers count blocks in hundreds, a street has none below 100: Saskatoon's 1,894 addresses on these avenues start at 101 and Ottawa's 91 at 1305. Outside Alberta and British Columbia, 37,216 of the 37,548 addresses on a numbered avenue with a one-letter direction are on an avenue numbered below 100.
  - **Otherwise,** with a number of 100 or more and one letter, the pair stays unit and street number (`5-123 AVENUE N`).
- A letter that is not a direction is the avenue's name everywhere (`5-123 AVENUE J`).

#### 3. A unit word anywhere in the address

The first number is then not the unit, so the pair is either a street number before a numbered street or a range. A floor or a building counts here too, but only for a pair that goes down (`123 - 8 LANE`): it never makes a pair a range.

- It is the numbered street when the first check passes, or when the first number is the larger and a street type follows the second. A range goes up, and 98.5% of the register's addresses on a numbered street have a street number above the street's number.
- Here any street type counts but the six that are whole street names in the register: `ESPLANADE`, `PARKWAY`, `FAIRWAY`, `HIGHLANDS`, `GATEWAY`, `ISLAND`.
- So `SUITE 5 123 - 8 LANE` is number 123 on 8 LANE, and `APP 4 1236-1238 RANG NORD` is unit 4 at `1236-1238`.

For an avenue word and a direction letter:

- The letter is a direction here in every province, unless a second direction follows it. This check is made only for a pair that goes down, and on an avenue named by the letter such a pair would be a range that goes down. So `SUITE 1 1237 - 4 AVE S` is number 1237 on 4 AVE S in Saskatoon too.
- A pair that goes up is a numbered avenue when its second number is below 100, by the rule above: `SUITE 7 1 - 8 AVE S` is number 1 on 8 AVE S. Otherwise it stays a range on the lettered avenue: `SUITE 1 5-123 AVENUE N` in Saskatoon is unit 1 at `5-123`.
- With a second direction after the letter the street is the lettered avenue, and both numbers go to the street number whichever way the pair goes: `APT 3 512-110 AVENUE S S` is unit 3 at `512-110` on Avenue S South.

Where the unit word is written:

- It may be before the pair, on a line of its own before or after the street line, or between commas, with the same result. When the unit line comes later, `giveHyphenPairToStreetNumber` reads the pair's line again.
- A unit after a numbered street gives that result too: `123 - 8 LANE UNIT 5`, `1237 - 4 AVE S SUITE 1`, `1237 - 4 AVE S APT E`.
- So does a unit after a street with no type or with its type first, such as a lettered avenue: `5-123 BROADWAY UNIT 3` is unit 3 at `5-123`, `5-123 AVENUE N APT 3` is unit 3 at `5-123` on Avenue N, and `512-110 AVENUE S S APT 3` is unit 3 at `512-110` on Avenue S South.

In `AddressComponentVisitor`, `readHyphenPair` says what a pair means from the words read so far, for a pair at the start of a line and for one after a unit, and `takeStreetNumber` sets the street number from its answer. A unit word found later, after the street on the same line or on another line, changes the reading in `giveHyphenPairToStreetNumber`. For a unit on another line this cannot be worked out by looking ahead while the pair's line is read, because it depends on what the lines in between say: `123 - 8 LANE` then `UNIT 5` is number 123 on 8 Lane, and with `QUEEN ST` between them it is `123-8` on Queen St.

#### Checked against the register

Each of the register's 232,531 streets (counted by province) was written after a unit and street number, `5-123 <street>`, in its own province.

- In the register's word order, none is taken for a numbered street.
- Written type first, 119 are: 116 English streets named by a direction (`5-123 ST EAST` for East St), Tower St N and Tower St S (`TOWER` is a unit word) and E St.
- With the type left out, 9 are: `5-123 AVENUE` for Avenue Rd, and streets named `LINE` and `STREET`.
- Street number 123 never reaches the rule for numbers below 100. With `5-23`, four more are taken for a numbered street: Ottawa's `AVENUE N`, `O` and `S`, whose real street numbers start at 1305, and Mont-Louis's avenue E written type first (`5-23 AV E`).

## Known limits

Each of these is what the parser does today. Every example here is read by a test in `AddressParserTest`, most of them in the nested class "Unit On Its Own Line" with a display name that starts with "Known limit". When a limit is fixed or a new one is found, change this list and its test together.

### Units and unit words

- **`#4`.** The lexer drops `#`, so it is a bare 4 and replaces the street number.
- **`5FL`** on its own line replaces the street number. Only `FLOOR`, `FLR` and `ÉTAGE` are taken off their number.
- **A unit of one letter written against the hyphen:** `UNIT B-301 MAIN ST` gives name `B-301 MAIN`, since `B-301` can be a unit by itself.
- **A name that starts with `LOCAL`, `PIECE` or `SALLE` and a number gives a unit below the street:** `PIECE 2 PEACE` or `LOCAL 41 GRILL` under `123 MAIN ST`. So does the local of a union whose name has no union's word: `ACME BUILDERS` / `LOCAL 12` above the street.
- **A street number on its own line after a unit word.** `APT 394` above `QUEEN ST` gives unit 394 and no street number.
- **A unit word, its value and a street with no number** gives no unit, and the value joins the street name: `APT B QUEEN ST` gives street name `B QUEEN`, and `SUITE BSMT QUEEN ST` gives `BSMT QUEEN`.
- **A unit of several words before the street number** is not read. The line up to the street type is the street name, and there is no street number: `APT GAS BAR 115 MARQUIS DR W` gives street name `APT GAS BAR 115 MARQUIS`. The register has units written this way (`GAS BAR`, `ACC BLDG`, `DET ACC`).
- **A unit word with no value before a French street with no number** joins the street name, and the street has no type: `BUREAU RUE PRINCIPALE` gives street name `BUREAU RUE PRINCIPALE`.
- **After the street, a unit followed by text that a unit-only line cannot hold takes all of it as its value.** `123 MAIN ST APT 4 BUZZER 12` gives unit `4 BUZZER 12`, and `123 MAIN ST APT PHA 2ND FLOOR` gives `PHA 2ND FLOOR`. A unit joined to its word drops the text: `123 MAIN ST APT5 BUZZER 12` gives unit 5.
- **The same after a street with no type, or with its type first, gives no unit.** `123 BROADWAY APT 4 BUZZER 12` gives street name `BROADWAY APT 4 BUZZER 12`, and `123 RUE PRINCIPALE APP 4 SONNETTE 12` gives `PRINCIPALE APP 4 SONNETTE 12`. A unit of several letters is one of these (`123 BROADWAY APT PHA`), and so is a penthouse word before a value that starts with `PH` (`2200 KINGSWAY PENTHOUSE PH2`). When a second unit follows the text, that one is taken and the first stays in the street name: `2200 KINGSWAY APT 4 BUZZER 12 SUITE 9` gives unit 9 and street name `KINGSWAY APT 4 BUZZER 12`.
- **Nor is such a unit found when the line starts with a unit, which is kept.** `APT 5 123 MAIN ST SUITE 9 BUZZER 12` gives unit 5 and street name `MAIN ST SUITE 9 BUZZER 12`.
- **A direction of two letters or in full after the unit, after a street with no type or with its type first,** leaves the unit in the street name: `11580 HIGHWAY 7 UNIT 4 NORTH` gives street name `HIGHWAY 7 UNIT 4` and direction NORTH.
- **Words between the street and the unit stay in the street name,** and the street loses its type as it does with no unit: `123 MAIN ST REAR APT 4` gives unit 4 and street name `MAIN ST REAR`. An ordinal before a floor word that has a value does the same: `123 MAIN ST 2ND FLOOR W` gives unit W and street name `MAIN ST 2ND`.
- **A street that does not end with its type and whose last word is a unit word loses that word when a value follows it.** A direction letter is a value: `123 RUE DU VIEUX BUREAU O` gives unit O on `DU VIEUX`, and `123 CLOCK TOWER N` gives building TOWER N and street name `CLOCK`. So is a number: `123 CLOCK TOWER 2` gives building TOWER 2, and `123 TOURNAMENT TOUR 4` gives TOUR 4 (`TOURNAMENT TOUR`, in British Columbia, is the register's one street of this shape with `TOUR`; it has no direction). An English street named by a unit word and written type first is one of these: `123 ST TOWER N` for Tower St N gives building TOWER N and street name `ST`. The register has one street of this shape, chemin Poirier Office in New Brunswick, and it has no direction.
- **`TOWER`, `OFFICE`, `PORTE`, `BUREAU` or `BUILDING` with no value, in front of a unit, joins the street name** when the street does not end with its type, a direction, a number, a comma or a hyphen: `123 RUE SAINT-DENIS PORTE APP 4` gives unit 4 and street name `SAINT-DENIS PORTE`, and `2200 KINGSWAY TOWER SUITE 9` gives unit 9 and street name `KINGSWAY TOWER`. This is the price of reading chemin Poirier Office and `123 OLD POST OFFICE APT 4`.
- **A floor word with no number, after a street that ends in a number,** takes that number as the floor: `11580 HIGHWAY 7 FLOOR` gives unit and floor 7 and street name `HIGHWAY`.
- **A street that is only a type word, with a unit after it,** keeps the unit in its name: `123 AVENUE APT 4` for Avenue Rd gives street name `APT 4` and type AVENUE, and a hyphen before the unit stays with it (`- APT 4`).
- **After a street that ends with its type, `STE` and a name is read as a suite.** `123 MAIN ST STE ANNE` gives unit `ANNE`. The words are not part of the street; the parser cannot tell a suite known by a word from a city written with no comma.
- **After a French street name, `STE` and a word that is a suite or a city joins the name.** A suite known by letters, or by a word that is not listed, gives no unit: `12 AV DU PARC STE PHA` gives street name `DU PARC STE PHA`, and `STE RC` and `STE NO 200` do the same. After an ordinal or an adjective and a type the street loses its type as well: `2200 12E AVENUE STE STH` gives street name `12E AVENUE STE STH`. A city written with no comma joins the name too: `123 RUE DU PARC STE ADELE`.
- **A unit and a numbered street with a number after its type** (`APT 5 12E AVENUE 2`) replaces the street.
- **A unit with a letter before the street number with a hyphen** (issue #93). `PH01-2511 BLOOR ST W` gives unit `PH01-2511` and no street number.
- **A unit of several letters on a line of its own, with text after it** (issue #98), goes to care-of and the address gets no unit: `APT PHA 2ND FLOOR` above the street. `PH A` on its own line and `APT PHA 123 MAIN ST` give `PHA`.
- **Two unit words at the start of a street line.** The second is the unit and the first number is the street number, so `UNIT PH 4 123 MAIN ST` gives unit `PH` at number 4. That reading is right when the unit is itself a unit word and the street name starts with a number (`APT APT 14 15E AV`; the register has units `APT` and `OFFICE`, and many streets whose name starts with a number), and the two cannot be told apart from the words alone. With a letter as the value (`UNIT PH A 123 MAIN ST`) the line gives no unit and no street number.
- **A telephone number after a unit word** is read as the unit when it is written without spaces: `OFFICE 416-555-1234` gives 416-555-1234, and `PH 4165551234` gives PH4165551234. As a unit with a unit word it is kept over the first number of a pair, so `5-123 MAIN ST` with `PH: 416-555-1234` gives unit `PH416-555-1234` at `5-123`. A telephone line with no unit word (`555-1234`) is read as a pair. With spaces only the first group is the unit (`OFFICE 416 555 1234` gives 416); with parentheses the line is kept as a name.
- **Text after the unit on a unit line is discarded** when another line is clearly the street, whether the unit is joined to its word or not. `APT 204 BUZZER 1234` and `APT204 BUZZER 1234` give unit 204 and the buzzer code is lost, and `SUITE 3400 FIRST CANADIAN PLACE` loses the building name. The result has no field for telephone numbers, buzzer codes or notes (issue #94); a telephone or buzzer line after the region line is taken for the region line.

### Names beside a street

Names, company names and addresses with two street lines are covered in [which-line-is-the-street.md](which-line-is-the-street.md). These limits concern units after a name:

- **A unit in brackets after a name stays with the name:** `FIRST CANADIAN PLACE (SUITE 900)`. More business names than addresses are written this way: 19 of 816,655 names against 7 of 1,891,805 addresses.
- **A unit after a name with text after it, or with a hyphen after its word,** stays with the name: `FIRST CANADIAN PLACE SUITE 900 BUZZER 12`, `FIRST CANADIAN PLACE SUITE-900`.
- **A unit after a building's name that starts with a number** stays in the building when no comma stands between them: `1900 LARKSPUR TOWER SUITE 5`. No real address has it.
- **A direction between a comma and the unit is a name:** `123 MAIN ST, WEST SUITE 5, TORONTO ON` gives unit 5, addressee WEST and no direction.
- **A name, a unit and the city with no comma between them** join the city: `123 MAIN ST` above `FIRST CANADIAN PLACE SUITE 900 TORONTO ON`.

These examples are read by `UnitAfterNameTest`.

### Pairs

- **A range of street numbers with no unit word anywhere in the address** is read as unit and number: `1236-1238 QUEEN PL N` alone gives unit 1236 at 1238.
- **A pair with letters and no unit word in front is not read as a pair at all** (`1236A-1238A QUEEN ST` gives number `1236A` and name `1238A QUEEN`, and `4B-301 MAIN ST` gives number `4B` and name `301 MAIN`).
- **A compound unit written with spaces is not read:** `UNIT 5 - 3 123 MAIN ST` gives no unit, number 5 and name `3 123 MAIN`.
- **A pair with its unit word and the city, with no comma between them,** join the city after the street: `123 MAIN ST, SUITE 1200-1201 TORONTO, ON` gives no unit and the city `SUITE 1200 - 1201 TORONTO`.
- **A third number or another mark after a unit word and a pair** is not read, unless a numbered street follows: `UNIT 5-6-123 MAIN ST` gives no unit, number 5 and name `6-123 MAIN`, and `UNIT 5-123 & 125 MAIN ST` gives number 5 and name `123 & 125 MAIN`.
- **After a unit word, a pair and a comma or a line break, an avenue numbered 100 or more with one direction letter** takes the pair for the unit: `UNIT 5-123, 150 AVE W, CALGARY AB` gives unit `5-123` at number 150. The parts are joined before the province is read, so the letter may be the avenue's name. With a space instead of the comma it is read.
- **After a unit word and a pair, a numbered street with other text after it** takes the pair for the unit: `UNIT 5-123 12TH AVE BOX 45` gives unit `5-123`, number `12TH` and name `BOX 45`.

### The hyphen before a numbered street

Writing the address to the standard, with a space and no hyphen before the numbered street, removes the doubt in every case below.

With no unit word:

- **An avenue numbered 100 or more with one direction letter, outside Alberta and British Columbia,** stays unit and street number. `50 - 111 AVENUE O` in Blainville QC, whose 100e to 111e avenues hold 332 addresses, gives unit 50 at 111.
- **The same in Alberta when the parser does not see the province as it reads the street line.** Alberta has 1,466 addresses on avenues numbered 146 to 498 with a one-letter direction (Foothills County, `80040 - 306 AVE E`). The province is not seen when none is written, when a province code has a period after a comma (`FOOTHILLS, AB.`), or when the postal code is on a line of its own above the municipality (below the municipality it is seen).
- **The cost of the rule for numbers below 100.** It misreads the two places where the register has a street number below 100 on an avenue named N, S, E, W or O:
  - Mont-Louis QC has 12 such addresses, written with no second direction. `3-8 AVENUE E` there gives number 3 on 8 AVENUE E.
  - Moose Jaw SK has 16 on Avenue E North East, numbered 1 to 23, which read correctly only with the second direction. `5-12 AVENUE E NE` is unit 5 at 12, but `5-12 AVENUE E` gives number 5 on 12 AVENUE E.
- **A street named `AVENUE`, `LINE` or `STREET` and written without its type** is taken for a numbered street: `5-123 AVENUE` for Avenue Rd gives number 5 on 123 AVENUE. Such streets hold 5,523 addresses; numbered streets of those types hold 871,000.
- **An English street named by a direction and written type first** is taken for a numbered street (`5-123 ST EAST`).
- **A numbered street whose type is one that numbered streets rarely have,** or is `CRESCENT`, `CONCESSION`, `LOOP` or `BOULEVARD` written in full, stays unit and number (`123 - 8 LANE`, `123 - 2 LOOP`).

With a unit word:

- **A pair that goes up before such a street is a range.** `SUITE 7 1 - 8 LANE` gives `1-8` on LANE.
- **A pair that goes up before an avenue numbered 100 or more and one direction letter is a range,** outside Alberta and British Columbia or when the province is not seen. `APP 2 50 - 111 AVENUE O` in Blainville QC gives `50-111` on AVENUE O, and `SUITE 1 25 - 306 AVE E` with `FOOTHILLS, AB.` gives `25-306` on AVE E. Street numbers on Blainville's 100e to 111e avenues run from 1 to 110, so this is how an address there reads when it is written with a hyphen and a unit word. The same words are a real range on a lettered avenue (`SUITE 1 5-123 AVENUE N` in Saskatoon), and nothing on the line tells the two apart.
- **A pair that goes down before an avenue named by a letter with no second direction is taken for a numbered avenue.** `APT 3 1400-1305 AVENUE S` in Ottawa gives number 1400 on 1305 AVENUE S. So does Avenue S South in Saskatoon written without its direction (`APT 3 512-110 AVENUE S`).
- **A pair that goes down before a street named by a type word is a numbered street.** `APT 7 123-5 PARK` gives number 123 on 5 PARK.

Either way:

- **One direction written as two letters with a space keeps its first letter in the street name.** `10123 - 99 AVE N W` gives number 10123, name `99 AVE N` and direction W.
- **A unit after the street is not found** when it is written with `#`, which the lexer drops (`10123 - 99 ST NW #500`), or with a hyphen after the unit word (`10123 - 99 ST NW UNIT - 5`). A unit followed by text that a unit-only line cannot hold keeps the text: `10123 - 99 ST NW UNIT 4 MAIN FLOOR` is a numbered street with unit `4 MAIN FLOOR`.
- **A street whose name is a unit word and a number** (`5-123 AVENUE BUREAU 4`) is taken for a numbered street with a unit.
- **A direction with a period after two letters, or with one period inside, is not split from the name.** `10123 - 99 ST NW.` gives name `99 ST NW.`; `5-123 ST S.W` stays unit and number with name `ST S.W`.

### Single-line addresses

- **A unit with text after it joins the municipality:** `123 MAIN ST, APT204 BUZZER 1234, TORONTO ON`.
- **Two units with a hyphen between them,** and a unit with a hyphen in front, join the municipality: `123 MAIN ST, UNIT 12 - SUITE 231, TORONTO ON` and `123 MAIN ST, - SUITE 5, TORONTO ON`. On a line of its own `UNIT 12 - SUITE 231` gives unit 12. When one of the two is a floor or a building, both are read.
- **After a unit, words with no comma between them and the city join it.** `APT A, FLOOR 3 TORONTO ON M5V 2Y7` gives unit A and municipality `FLOOR 3 TORONTO`.
- **A name after a leading unit joins the municipality.** `2ND FLOOR, ACME WIDGETS, TORONTO ON` gives unit and floor 2 and municipality `ACME WIDGETS TORONTO`. A street or a building's name does not: `2ND FLOOR, MAIN ST, TORONTO ON` gives street `MAIN ST`.
