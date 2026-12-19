# Street words: types, directions, unit words and province names

Which words the parser reads as a street type, a direction, a unit word or a province, where each list comes from, and the words it leaves alone on purpose. `CLAUDE.md` holds a short summary and points here. The full word lists are the constants at the top of `AddressComponentVisitor`.

It describes what the parser does now. What changed between releases is in the release notes.

## Words used here

- **Canada Post's lists**: the symbols and abbreviations page of Canada Post's addressing guidelines, in [English](https://www.canadapost-postescanada.ca/cpc/en/support/articles/addressing-guidelines/symbols-and-abbreviations.page) and [French](https://www.canadapost-postescanada.ca/scp/fr/soutien/sujet/directives-adressage/symboles-et-abreviations.page). It lists street types, directions, unit words and province names.
- **The register**: Statistics Canada's National Address Register (NAR). Counts here are its addresses, or its streets counted once per province.
- **Type first**: French writes the street type before the name (`123 RUE PRINCIPALE`); English writes it after (`123 MAIN ST`).

## Unit words

`UNITÉ` (Canada Post's French for Unit), with or without the accent, is a unit word wherever `UNIT` is: on a line of its own, before the street number and after the street (`123 RUE PRINCIPALE UNITÉ 12`). It takes the same word values as `UNIT` (`UNITÉ BSMT`). No register street has it in its name.

## Directions

- **After the street only:** `NO` (Nord-Ouest) and `SO` (Sud-Ouest), Canada Post's French abbreviations, and the long forms with a hyphen: `NORD-EST`, `NORD-OUEST`, `SUD-EST`, `SUD-OUEST`. The field keeps the word as written, as it does for `O`. They are never read before the street or between the name and the type, where `NO` means number (`NO 3 MAPLE SQ`, `CONCESSION NO RD`).
- **`NO` before a number is "number",** not a direction: `NO 3 RD` in Richmond, `HIGHWAY NO 18`. No register street has `NO` as the last word of its name. With a period (`NO.`) the word is never a direction.
- **People use them.** Of the real addresses in the federal corporations register, 54 lines end with `NO` or `SO`. 43 of them are directions, nearly all Edmonton and Calgary addresses written in French (`10123 106 AV NO` is 106 Ave NW). The others mostly follow a unit word (`SUITE NO.`).
- **A direction word after a French street type and nothing else is the street's name.** `123 RANG NORD` is on the street the register calls Rang Nord (type `RANG`, name `NORD`), and the same goes for `RANG SUD-EST`, `RUE NORTH`, `BOUL EST` and `MONTÉE OUEST`. The register has 2,605 addresses on such streets in Quebec, all of type Rang, Rue, Chemin, Boulevard or Montée. New Brunswick's own address file writes West Avenue in Sackville as `52 AVENUE WEST`. A word counts only after those types and Avenue: `123 COTE SUD` in Boisbriand is chemin de la Côte, direction south. A single letter was already read this way after any French type (`AVENUE N`). A direction of two letters stays a direction (`RANG NE`), and with a name before it any direction is a direction (`123 RANG ST-JEAN NORD`).
- **A direction right after a French linking word is the end of the name:** `RANG DU NORD-OUEST`, `RUE DU NORD`, `CANAL DU NORD DR`. The linking words are `DE`, `DU`, `DES`, `LA`, `LE`, `LES`, `AU` and `AUX`. The register has 1,057 addresses on such streets and gives none of them a direction. After any other word a direction is a direction (`RUE DU PARC E`).

## Street types

### Read after the name

From Canada Post's list: `SUBDIV`, `CRNRS`, `TRNABT`, `PLAT`, `LMTS`, `EXPY`, `EXPRESSWAY`, `GRNDS`, `BY-PASS`, `ORCH`, `THICK`, `MOOR`. `BLUE GROUSE PLAT` is one of the register's three streets of that type in British Columbia.

From the register only: `CRSSRD`, `BURROW`, `TRACE`, `GTWY`, `HEIGHT`. A register type is added only when the register uses it as a type and (almost) never as a word of a street's name.

`GRNDS` also ends the names of places, so beside a PO box, a rural route or general delivery a line that ends with it is a name (`STAFF GRNDS`), as with `PLAZA` and `MALL`.

### Read before the name, as French writes them

From Canada Post's French list: `PROM`, `PASS`, `ESPL`, `CDS`, `PLAT`, `CUL-DE-SAC`, `CARREF`, `CARREFOUR`, `ÉCH`, `ÉCHANGEUR`, `RDPT`, `ROND-POINT`, with `ÉCH` and `ÉCHANGEUR` read with or without the accent. From the register: `DESSTE` and `AUT`, its short forms of Desserte and Autoroute (`123 AUT. FÉLIX-LECLERC`). Like the other French types, they are read after the name as well.

- **The English abbreviations among them** (`PROM`, `PASS`, `ESPL`, `CDS`, `PLAT`) also start English street names. Outside Quebec, when the words after one end with an English street type, that type wins: `123 PASS COURT` in Barrie is Pass Court, `123 PASS CREEK RD` is Pass Creek Rd, and `8 PROM LA FONTAINE DRIVE` in New Brunswick is Prom la Fontaine Drive.
- **In Quebec the French reading wins:** `123 PROM CRESCENT` in Gatineau is Promenade Crescent (67 register addresses). The register's streets named Pass are in Ontario and British Columbia. The province is the one on the region line, or the one its postal code gives.
- **`CARREFOUR` also starts the names of shopping centres,** so beside a PO box a line such as `CARREFOUR LAVAL` stays a name.
- **After nothing but linking words, a French type word is part of the name,** as it already was after `LA`: `123 DU CARREFOUR` is rue du Carrefour written without its type (20 real addresses), and `123 DU PARC` is rue du Parc (106 more, with `PARC`, `PONT`, `JARDIN` and others). After another French type, `CARREFOUR` and `ROND-POINT` are the name: `123 RUE CARREFOUR` keeps type `RUE`. A type English shares counts only in Quebec: `123 DU BOULEVARD` in Ontario keeps type `BOULEVARD`.

## Province names

Canada Post's six French province names that differ from the English ones are read as the province: `COLOMBIE-BRITANNIQUE`, `NOUVEAU-BRUNSWICK`, `TERRE-NEUVE-ET-LABRADOR`, `TERRITOIRES DU NORD-OUEST`, `NOUVELLE-ÉCOSSE`, `ÎLE-DU-PRINCE-ÉDOUARD`. Each is read with hyphens or spaces, and with or without its accents: `HALIFAX NOUVELLE ECOSSE` gives municipality `HALIFAX` and province `NS`.

## Known limits

Each of these words is left alone on purpose. Every example here is read by the test "Known limit: these words are not read as a street type" in the nested class "Words From Canada Post's Lists And The Register" of `AddressParserTest`. When one is read later, change this list and that test together.

- **`ÎLE` before the name** (Canada Post's French Island). The register has 16 streets typed Île (112 addresses), and 11 streets named `ÎLE X` with no type (33 addresses) that would gain a type they do not have. Most real lines that start with `ILE` are `RUE DE L'ÎLE-...` with the type left off. `123 ÎLE BELL` gives street name `ÎLE BELL` and no type.
- **`SUBDIVISION`** (Canada Post's full word; the register uses `SUBDIV`). One register street is named `MAADOOKII SUBDIVISION` with no type (15 addresses). `123 SNYE SUBDIVISION` gives street name `SNYE SUBDIVISION`.
- **`C`** (Canada Post's French abbreviation of Centre). It is a single letter: 1,036 real address lines end with `C`, nearly all a unit. One register street uses it (`4E RANG C`, 3 addresses).
- **`VIA`.** The register writes these streets with `VIA` in the name and no type (`VIA TEODORO` in Vaughan; 39 streets, 2,751 addresses).
- **`ESPLANADE`, `PLATEAU`, `POINTE` and `CENTRE` before the name.** Before a name they are nearly always the start of a name whose type was left off: Montréal's avenue de l'Esplanade (`123 ESPLANADE`), Laval's rue du Plateau-Ouimet (`123 PLATEAU OUIMET`) and rue de la Pointe-Langlois, and Centre Street. In Quebec the register has one street of these types, written `PLAT` (8 addresses). They are read after the name.
- **`UNION`, `BAIE`, `ACCESS`, `RIVE`, `BROOK` and `SUMMIT`,** register types that Canada Post does not list. The register has far more streets with the word in their name than of that type: 58 against 4, 28 against 6, 24 against 4, 22 against 1, 241 against 1 and 84 against 1. `123 UNION` in Montréal is avenue Union with its type left off.
- **`CROSSROAD` and `CROSSROADS`.** On neither list; the register's type is `CRSSRD`, and it writes 4 streets (60 addresses) as `X CROSSROAD` with no type.
- **`CAMPUS` and `GROUNDS`,** on Canada Post's list. No register street has either as its type; 18 register streets have one in their name, before another type. People write them at the end of the names of universities and fairgrounds (`UNIV. OF ALBERTA CAMPUS`), which would then be read as a street. `123 FRANCFORT CAMPUS` gives street name `FRANCFORT CAMPUS`.
- **`PLAT` after a French name written without its hyphen.** The register writes chemin du Rapide-Plat with a hyphen, which is read right; written `123 RAPIDE PLAT NORD` it gives name `RAPIDE` and type `PLAT` (4 of the real addresses). This is the test "Known limit: PLAT at the end of a French name written without its hyphen is read as the type".
- **`SO` meaning South in an English address.** `SO` is read as Sud-Ouest in every province, so `123 MAPLE ROAD SO` in Nova Scotia gives direction `SO` (southwest). Nova Scotia's ODA file has one address written this way, on the street the register calls Shortts Lake Rd S in Alton; the register writes none like it. Reading it as South would need the province, and French addresses in Alberta use `SO` for southwest. This is the test "Known limit: SO is read as southwest in an English address, where it may mean south".
