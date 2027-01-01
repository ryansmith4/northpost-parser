# Street words: types, directions, unit words and province names

Which words the parser reads as a street type, a direction, a unit word or a province, where each list comes from, and the words it leaves alone on purpose. `CLAUDE.md` holds a short summary and points here. The full word lists are the constants at the top of `AddressComponentVisitor`.

It describes what the parser does now. What changed between releases is in the release notes.

## Words used here

- **Canada Post's lists**: the symbols and abbreviations page of Canada Post's addressing guidelines, in [English](https://www.canadapost-postescanada.ca/cpc/en/support/articles/addressing-guidelines/symbols-and-abbreviations.page) and [French](https://www.canadapost-postescanada.ca/scp/fr/soutien/sujet/directives-adressage/symboles-et-abreviations.page). It lists street types, directions, unit words and province names.
- **The register**: Statistics Canada's National Address Register (NAR). Counts here are its addresses, or its streets counted once per province.
- **Type first**: French writes the street type before the name (`123 RUE PRINCIPALE`); English writes it after (`123 MAIN ST`).

## Unit words

`UNITÉ` (Canada Post's French for Unit), with or without the accent, is a unit word wherever `UNIT` is: on a line of its own, before the street number and after the street (`123 RUE PRINCIPALE UNITÉ 12`). It takes the same word values as `UNIT` (`UNITÉ BSMT`). No register street has it in its name.

`LOCAL`, `PIÈCE`, `SALLE` and `CHAMBRE`, with or without accents, are unit words only when a unit follows, since they are also in names. The rules are in [units-and-hyphen-pairs.md](units-and-hyphen-pairs.md). The words for a floor or a building (`FLOOR`, `ÉTAGE`, `TOWER`, `BUILDING`, `TOUR`, `ÉDIFICE`) do not give the unit; see [floors-and-buildings.md](floors-and-buildings.md).

## Directions

- **After the street only:** `NO` (Nord-Ouest) and `SO` (Sud-Ouest), Canada Post's French abbreviations, and the long forms with a hyphen: `NORD-EST`, `NORD-OUEST`, `SUD-EST`, `SUD-OUEST`. The field keeps the word as written, as it does for `O`. They are never read before the street or between the name and the type, where `NO` means number (`NO 3 MAPLE SQ`, `CONCESSION NO RD`).
- **`NO` before a number is "number",** not a direction: `NO 3 RD` in Richmond, `HIGHWAY NO 18`. No register street has `NO` as the last word of its name. With a period (`NO.`) the word is never a direction.
- **People use them.** Of the real addresses in the federal corporations register, 54 lines end with `NO` or `SO`. 43 of them are directions, nearly all Edmonton and Calgary addresses written in French (`10123 106 AV NO` is 106 Ave NW). The others mostly follow a unit word (`SUITE NO.`).
- **A direction word after a French street type and nothing else is the street's name.** `123 RANG NORD` is on the street the register calls Rang Nord (type `RANG`, name `NORD`), and the same goes for `RANG SUD-EST`, `RUE NORTH`, `BOUL EST` and `MONTÉE OUEST`. The register has 2,605 addresses on such streets in Quebec, all of type Rang, Rue, Chemin, Boulevard or Montée. New Brunswick's own address file writes West Avenue in Sackville as `52 AVENUE WEST`. A word counts only after those types and Avenue: `123 COTE SUD` in Boisbriand is chemin de la Côte, direction south. A single letter was already read this way after any French type (`AVENUE N`). A direction of two letters stays a direction (`RANG NE`), and with a name before it any direction is a direction (`123 RANG ST-JEAN NORD`).
- **A direction right after a French linking word is the end of the name:** `RANG DU NORD-OUEST`, `RUE DU NORD`, `CANAL DU NORD DR`. The linking words are `DE`, `DU`, `DES`, `LA`, `LE`, `LES`, `AU` and `AUX`. The register has 1,057 addresses on such streets and gives none of them a direction. After any other word a direction is a direction (`RUE DU PARC E`).

## Street types

A type that only French uses is also listed in `AddressComponents` (`FRENCH_ONLY_STREET_TYPES`), which decides where it is printed when nobody says; see [printed-addresses.md](printed-addresses.md). When you add or remove one, change both lists: `StreetTypePositionTest` fails otherwise.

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

## A type joined to its number

People write `10123 99ST` for `10123 99 ST`. The parser takes the type off the number before it reads anything else (`splitJoinedTypes`), so both forms give the same result in every layout: number 10123, name `99`, type `ST`.

- **The words.** `ST`, `STREET`, `AVE`, `AV` and `AVENUE`, in capitals or not. The number may have a letter: `99AST` is 99A St. No other type is taken off. After a street number, 1.9 million real addresses have `AVE` joined 216 times, `STREET` 31, `AVENUE` 14, `AV` 8, `RUE` 3, `HIGHWAY` 2, and `CRES`, `SIDEROAD` and `RANG` once each; `BLVD` never. `ST` is joined 411 times to a number that cannot be an ordinal, such as 99.
- **The street must end there,** but for a direction and a unit: `99ST NW`, `99ST APT 4`. With another word after it the word stays whole: `21ST AVE`, `99ST ST`, `21ST FLOOR`, `99ST PIZZA`. So it does after an ordinary word: `CLUB 99AVE`.
- **In Quebec a name may follow an avenue word,** because French puts the type first: `1234AV DU PARC` is number 1234 on avenue du Parc. Elsewhere it stays whole.
- **`RD` is an ordinal's ending and not Road.** `123 3RD` gives name `3RD`. Of 10 real addresses written like it, none was found on a Road.
- **A name is returned as it was written:** `99ST` on the addressee or care-of line stays `99ST`.

### 21 St or 21st

`ST` after a number that ends in 1, but not in 11, can be the type or the end of the ordinal. `99ST` and `111ST` can only be the type. Which one it is follows from how the province writes its streets:

| Province | `123 21ST` is | Because |
|---|---|---|
| Alberta, Northwest Territories | 21 St | they write a plain number |
| British Columbia, from 100 up, or with `NW`, `NE`, `SW` or `SE` after it | 21 St | `101 ST` in Surrey, `21 ST NW` in Salmon Arm |
| British Columbia otherwise | the ordinal | both ways are common there |
| any other, or none known | the ordinal | they write `21ST ST` |

The province is the one on the city line, or the one the postal code gives. This writes the name as the register does for 98% of its 40,578 addresses on such streets, and for all 51 real addresses that could be checked. 47 of the 51 are in Alberta and 3 in British Columbia, so the rule for British Columbia rests mostly on the register.

### Known limits of joined types

The tests are in the nested class "Street Type Joined To Its Number, And A Street Named By A Number Alone" of `AddressParserTest`.

- **In British Columbia, a number below 100 with none of those directions is read as the ordinal:** `123 21ST` in Vernon gives name `21ST` and no type. The register has 570 such addresses with a plain number from 20 to 99 and 775 with the ordinal. A list of cities could settle them (#142).
- **The ordinal is also read when the postal code gives the province from a line of its own above the city** (`123 21ST` / `T2P 1J9` / `CALGARY`), because it is not joined to the city line.
- **With no street number, the street's own number is taken for it.** `99ST` above `PO BOX 100` gives number 99 and name `ST`, as `99 ST` does, and strict parsing accepts it. 10 real addresses hold a joined type and no street number.
- **A number joined to `ST`, then a comma and a French street:** `123ST, RUE PRINCIPALE, MONTRÉAL QC` gives name `ST` and the city `RUE PRINCIPALE MONTRÉAL`. No real address is written like this.
- **In Quebec, a name that starts with a joined avenue word is lost beside the street:** `5AVE BAKERY` above `100 RUE PRINCIPALE`. None of 816,655 real names starts that way.
- **A direction between commas joins the city** (#144): `10123 99ST, NW, EDMONTON AB` gives city `NW EDMONTON`, as `10123 99 ST, NW, EDMONTON AB` does.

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
