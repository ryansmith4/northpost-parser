# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**NorthPost Parser** — Canadian postal address parser library built with **ANTLR4** grammars. Parses free-form Canadian address text (English and French) into structured components (addressee, street, municipality, province, postal code, etc.). Pure Java library with no framework dependencies.

## Git Workflow

GitHub is configured to **squash-and-merge** PRs. After a PR merges, use `git branch -D branch` (force delete) to clean up local branches — `git branch -d` will fail because the squashed commit has a different SHA than the branch's original commits.

## Build & Test Commands

```bash
./gradlew build                    # Build (includes ANTLR code generation)
./gradlew test                     # Run all tests
./gradlew generateGrammarSource    # Regenerate ANTLR parser/lexer from .g4 grammars
./gradlew test --tests "com.guidedbyte.address.AddressParserTest"           # Run a single test class
./gradlew test --tests "com.guidedbyte.address.AddressParserTest.CivicAddressTests.shouldParseCompleteCivicAddress"  # Run a single test method (nested class syntax)
./gradlew cleanTest test -PodaBulk -PodaBulkOnly                  # ODA bulk validation (all provinces)
./gradlew cleanTest test -PodaBulk -PodaBulkOnly -PodaProvinces=BC # ODA bulk validation (specific province)
./gradlew refreshNarSample         # Re-record expected output in the NAR regression sample after an intentional parser change
./gradlew drawNarSample            # Redraw the NAR regression sample from local-data/nar/ (deterministic, seeded)
```

Java 21 or later is required to build. Whichever JDK runs Gradle also compiles and tests; `options.release = 21` in `build.gradle` makes any of them produce Java 21 class files and reject newer APIs. There is no toolchain, so Gradle never looks for or downloads another JDK. Releases are built with JDK 21 (`release.yml`). Always use the wrapper (`./gradlew`); its Gradle version is defined in `gradle/wrapper/gradle-wrapper.properties` and kept current by Dependabot.

## Architecture

### Grammar (`CanadianAddress.g4`)
- Uses `NL` (newline) to separate address lines and `WS` (spaces/tabs only) within lines
- `WORD` token handles accented characters (`\u00C0-\u00FF`, `\u0100-\u017F`), hyphens, apostrophes, dots within words
- `CATCHALL` rule (`. -> skip`) silently discards unrecognized characters (parentheses, etc.)
- Minimal lexer — produces structural tokens (WORD, NUMBER, POSTAL_CODE, etc.); all semantic interpretation is in the visitor

### Visitor (`AddressComponentVisitor`)
- **Every line gets a role before any line is read** (`assignRoles`, `LineRole`): name, care-of, unit, street, box and so on, from its own words and from the other lines. Of the lines that could be the street, the surest one is chosen (`chooseStreetLine`, `StreetForm`). The rules, the signs of a company's name and the known limits are in [`docs/which-line-is-the-street.md`](docs/which-line-is-the-street.md). **Read that file before** changing how a line becomes the street, a name or care-of, and when adding or removing a known limit (change the file and the "Known limit" test together). In short:
  - A line that starts with a number is the street, unless the address already has a complete street and this line has no street type, or the line is clearly a company's name. `729 STUDIO` beside a PO box is a street; beside `100 KING ST W` it is a name.
  - Of two complete streets the later one is the street, but an ordinary type (`ST`, `AVE`) is surer than a word that also ends names (`COURT`, `PLACE`, `CRT`, `PL`).
  - A line that ends like a building's name (`1900 MAPLE CTR`, `TOWER`, `PLAZA`) is the street only when no other line can be. Lines that are equally sure are settled from the bottom up.
  - A certain company name (`1234567 CANADA INC`, `isCompanyName`) is never the street. A sign of one (`3M CANADA`, `hasCompanySign`) makes the line a name only when another line can be the street, or beside a box.
  - The first name is the addressee and the next one goes to care-of.
  - On a line with commas that holds the street and the city, each part is read as if it were on its own line (`splitAtCommas`). A line above the city is split the same way when its parts are a name and a street or a box: `ACME WIDGETS, 123 MAIN ST` (`splitNameFromDelivery`).
  - A street number and one more number are the street when nothing else is: `10123 99A, EDMONTON AB` (`isNumberThenNumber`).
- **Punctuation at the start of a line is left out first** (`withoutPunctuationAtStart`), and so is a line that holds nothing else: `, SUITE 5` is `SUITE 5`. The two exceptions are in [`docs/which-line-is-the-street.md`](docs/which-line-is-the-street.md#punctuation-at-the-start-of-a-line)
- **The region is read from the end** (`regionStart`, `joinRegionLines`): country, postal code and province by their form, in any order and whatever the breaks between them, then the city next to them. See [`docs/which-line-is-the-street.md`](docs/which-line-is-the-street.md)
- Province detection on the region line scans right-to-left from the postal code, so the province marker nearest the postal code wins (2-letter code tried first at each position, then full names/informal abbreviations). A municipality can itself contain a province code or name (`NIAGARA ON THE LAKE ON L0S 1J0` → municipality=`NIAGARA ON THE LAKE`, province=`ON`); a province that appears only once is unaffected. If the same 2-letter code is written again before the province, the extra copy is left out of the municipality; commas and the postal code may sit between the copies, nothing else (`LANGLEY BC BC`, `LANGLEY, BC, BC V1M 2B3`, `LANGLEY BC V1M 2B3 BC`, `TORONTO ON ONTARIO`). Only a 2-letter code is dropped this way: a province name before the province stays in the municipality, so `QUEBEC QC` keeps municipality=`QUEBEC`. The cost is that a municipality whose name really ended in its own province's code would lose that word; the ODA and NAR files contain none
- Comprehensive street type lookup tables for EN and FR (includes Calgary/Edmonton abbreviations: GD, CA, CX, PS, PZ, LP, AL, HI, GY, GL, PW, CE, LK, GW; common types: PKWY, CREST, BLUFF, SPUR, ESTATE, GATEWAY, WALKWAY, OUTLOOK; NAR-validated: SIDERD, SIDEROAD, CONC, TLINE, CIRCT, VILLGE, PATHWAY, PTWAY, DRIVEWAY, DRWY, CTR, POINTE, HIGHLANDS, HGHLDS, HARBR, CROIS, RLE, SENT)
- **Words from Canada Post's lists and the register** (`docs/street-words.md`): `UNITÉ` is a unit word; `NO`, `SO` and `NORD-EST`-style directions are read after the street only (`NO 3 RD` keeps `NO`); a direction word after a French type and nothing else, or after `DU`, `DE` and the like, is the name (`RANG NORD`, `RUE DU NORD`); French types such as `PROM`, `CARREFOUR`, `AUT` are read first, but outside Quebec `PASS COURT` keeps its English type; the French province names are read. **Read that file before** adding or removing a type, direction, unit word or province name, and when changing its known limits (change the file and the "Known limit" test together)
- **A type joined to its number** (`splitJoinedTypes`): `99ST`, `99AVE`, `99STREET` are taken apart before anything else is read, so `10123 99ST` gives the same result as `10123 99 ST`. Only `ST`, `STREET`, `AVE`, `AV`, `AVENUE`, and only when the street ends there (`21ST AVE`, `21ST FLOOR` and `99ST PIZZA` stay whole; in Quebec `1234AV DU PARC` is split). `21ST` is 21 St in Alberta and the Northwest Territories, and in British Columbia from 100 up or with a direction such as NW; elsewhere it is the ordinal. The rules, counts and known limits are in [`docs/street-words.md`](docs/street-words.md)
- French type-first disambiguation (Rule 3: e.g., "RUE PRINCIPALE" vs "123 RUE DES ÉRABLES")
- Lettered/numbered avenue detection: when `AVENUE`/`AVE`/`AV` is followed by a single bare token (letter A-Z, number, or alphanumeric code), keeps the type word in the street name (`AVENUE P` → name=`AVENUE P`, type=`AVENUE`) instead of applying French type-first split. Direction detection is also guarded to prevent consuming the letter as a direction in 2-word patterns (`AVENUE N` → the N is the street letter, not North).
- French type-as-name guard: when a French type-first split would produce a single-word name that is an unambiguous type abbreviation (RD, DR, ST, BLVD, BV, CRES, CRT, CT), falls through to English pattern instead (`AVENUE RD` → name=`AVENUE`, type=`RD`; `PROMENADE DR` → name=`PROMENADE`, type=`DR`). Full words like ACRES, PARK, LANE are excluded — they can be legitimate street names after a French type.
- French article/adjective prefix guard (Rule 1 extension): when the word before a trailing type is a French article or adjective (GRAND, GRANDE, LE, LA, LES) AND the type is French (either French-only or shared EN+FR when province is QC), the type word is part of the proper name (`GRANDE ALLÉE` → name=`GRANDE ALLÉE`, no type; `GRAND BOULEVARD` in QC → name=`GRAND BOULEVARD`, no type). For shared types (BOULEVARD, PLACE), only fires when province is known to be QC — avoids regressing English-province streets like GRAND AVE. Per Commission de toponymie du Québec, these are complete odonyms where the generic is intentionally absent.
- Direction detection (EN and FR including EST, OUEST, NORD, SUD) — suffix direction preferred over prefix when both present (suffix is unambiguous; prefix letter like E/N could be a street name abbreviation)
- Province name normalization — full names ("ONTARIO"), informal abbreviations ("ONT.", "B.C."), and 2-letter codes
- Smart prefix unit parsing: after a unit designator (APT, SUITE, UNIT, APP, etc.), uses look-ahead to distinguish unit values from civic numbers — ALPHANUMERIC tokens are always treated as unit identifiers; WORD and NUMBER tokens are unit values only when a civic number follows; a bare NUMBER with no following civic is treated as the street number itself. **Adjacency-based compound coalescing** detects adjacent NUMBER+SEPARATOR+NUMBER tokens (no whitespace: `1/2`, `405-2`, `1101.1`) and treats the compound as a single unit value when followed by a civic number
- **Floors and buildings** (`takeFloorsAndBuildings`) have fields of their own and are taken off the lines before any line gets a role; the rest is read as if they had not been written. The rules, the counts and the known limits are in [`docs/floors-and-buildings.md`](docs/floors-and-buildings.md). **Read that file before** changing how one is read, and when adding or removing a known limit (change the file and the "Known limit" test in `FloorAndBuildingTest` or `UnitAfterNameTest` together). In short:
  - **A building is never the unit** and is kept as written: `TOWER B`, `SOUTH TOWER`, `TOUR DES PINS`, `LARKSPUR TOWER`. `BUILDING 7-201` is unit 201 in BUILDING 7. `FIRST CANADIAN PLACE` is a name.
  - **A floor with no other unit is the unit too:** `12TH FLOOR` gives unit 12 and floor 12, `SUITE 5, 12TH FLOOR` unit 5 and floor 12. A floor in words (`SECOND FLOOR`, `MAIN FLOOR`, `BASEMENT`) counts only as a whole line or a whole part between commas.
  - **After a name** (`takeAfterName`) a floor in digits is read with no comma too (`LARKSPUR HALL 5TH FLOOR`), and `LARKSPUR TOWER SUITE 900` is unit 900 in that building.
  - **Neither changes how a hyphen pair is read:** `5-123 MAIN ST` with `12TH FLOOR` or `TOWER B` is unit 5 at 123. The one exception is a pair that goes down before a street type (`123 - 8 LANE`), where a floor or building counts as a unit word.
  - **Skipped for most addresses:** the whole step is left out when no word of the address is in `PLACE_WORDS` (`hasPlaceWord`). That set is made from the lists of floor, level, building and department words. A new list of such words must be added to it.
  - **Printing:** `getFormattedAddress()` puts both on a line above the street (`TOWER B, FLOOR 12`), and `getFormattedStreetAddress()` leaves out a unit that is only the floor.
- **Units and hyphen pairs.** A unit may be on the street line, on a line of its own or between commas. Two numbers with a hyphen may be a unit and a street number, a street number and a numbered street, or a range. The full rules, the register counts behind them and the known limits are in [`docs/units-and-hyphen-pairs.md`](docs/units-and-hyphen-pairs.md). **Read that file before** changing how units or hyphen pairs are parsed, before saying what the parser does with such an address, and when adding or removing a known limit (change the file and the "Known limit" test together). In short:
  - **A line that holds only units** (`APT 4`, `SUITE 200`, `UNIT PH 4`) sets the unit and leaves the street alone, before or after the street line (`unitOnlyLine`, `unitValue`, `isUnitValueWord`).
  - **A unit after the street** (`11580 HIGHWAY 7 SUITE 9`, `123 RUE PRINCIPALE APP 4`, `123 MAIN ST APT E`) is read as a unit-only line written at the end of the street line, whatever the street's type or where the type is written. The street comes back as it does with no unit (`unitStartAfterStreet`). A unit with text after it that a unit-only line cannot hold is left to the search for a unit word after the street type (`extractTrailingUnit`).
  - **A unit after a name** (`setUnitsAfterNamesAside`): `FIRST CANADIAN PLACE, SUITE 900`, with a comma, a space or a hyphen, gives unit 900 and the name without it. Any other unit but a floor is kept before it, and then the name stays whole, so `5-123 MAIN ST` below it is still unit 5 at 123. `UNIFOR LOCAL 12`, `RM 123` in Saskatchewan and Manitoba and `HEAD OFFICE 12` stay names (`isPartOfName`).
  - **Penthouse units keep `PH`**: `PH 12` gives `PH12`. Other unit words are not part of the unit: `APT 12` gives 12 (`unitAsRecorded`).
  - **`LOCAL`, `PIÈCE`, `SALLE` and `CHAMBRE`** are unit words only when a unit follows (`LOCAL 12`, not `LOCAL HEROES`), and `TOUR` and `ÉDIFICE` building words only when a value does (`TOUR A`, not `CH DE LA TOUR`). `markUnitWords` settles each use once; from there on `isUnitDesignator(TokenInfo)` is the only test for a unit word.
  - **Which unit is kept** when an address gives several (`recordUnitFromOwnLine`, `recordUnitFromStreetLine`): the street line before a unit-only line; a unit with a unit word before the first number of a hyphen pair; that number before a unit after a name; and the floor only when there is nothing else.
  - **A line that starts with a unit word but holds more** is a street line, unless another line is the street. Then it gives only its unit (`LineRole.LEADING_UNIT`). A unit word with no unit value and no street number after it is the first word of the street's name: `TOWER HILL RD` gives name `TOWER HILL` (`unitWordStartsStreetName`).
  - **On a single line,** a unit between commas is read as a unit-only line (`tryCommaSplit`).
  - **Two numbers with a hyphen and no unit word** are unit and street number, as Canada Post writes them: `5-123 MAIN ST` is unit 5 at 123.
  - **With a unit word anywhere in the address,** that unit is kept and both numbers go to the street number, whatever they are: `1236-1238 QUEEN PL N` with `RM 710D` is unit 710D at `1236-1238`. A floor or a building does not count as a unit word here.
  - **With a unit word straight in front of the pair,** the first number is the unit: `UNIT 5-123 MAIN ST` and `UNIT 5-123 12TH AVE` are unit 5 at 123. A street number after the pair makes it a compound unit: `APT 405-2 123 MAIN ST` (`streetAfterLabeledPair`).
  - **A hyphen before a numbered street** (`10123 - 99 ST NW`) is not Canada Post's form. It is read as street number and street only where something definite settles it (`endOfNumberedStreet`):
    - a street type that numbered streets use, with nothing after it but a direction and a unit;
    - for an avenue word and one direction letter (`1237 - 4 AVE S`): the province is Alberta or British Columbia, or the second number is below 100. A second direction after the letter makes the letter the avenue's name instead (`5-123 AVENUE N S` in Saskatoon);
    - with a unit word, a first number larger than the second, since a range goes up.
  - Everything else keeps Canada Post's reading and is listed in that file as a known limit.
  - `readHyphenPair` says what a pair means from the words read so far. A unit word found later, on the same line or another, changes the reading in `giveHyphenPairToStreetNumber`.
- **A name with a street-type word, beside the delivery line** (`isNameBesideDeliveryLine`): `FIRST CANADIAN PLACE` above or below `100 KING ST W` goes to care-of. Beside a PO box, a rural route or general delivery, a line with no street number is the street when it reads like one (`readsAsStreet`: `MAIN ST`, `HIGHWAY 7`, `RUE PRINCIPALE`) and a name otherwise (`TOWN CENTRE`, `MAIN STREET BAKERY`, and `MAPLE COURT`, since `COURT` also ends building names). When another line holds only a street number (`123`), the line is its street. Care-of holds one line: such a name gives way to a name with no street-type word (`BOB JONES`) and to a `C/O` line (`keepAsName`). The known limits are in [`docs/which-line-is-the-street.md`](docs/which-line-is-the-street.md)
- **Delivery types no field shows** (`deliveryTypes` in the visitor): general delivery, and a box or a route with no number (`PO BOX`), are noted as their line is read. A box or route line with no number that goes on with an ordinary word can be a name (`CP HOTELS`), so it counts only when nothing else is a delivery line (`noteLineWithoutNumber`). See [`docs/delivery-types.md`](docs/delivery-types.md)
- **General delivery** (`isGeneralDeliveryLine`): Canada Post's form, an identifier alone or before a station (`GD STN A`, `PR SUCC A`), always is. An identifier with other words (`GD MAIN`, `GD HOLDINGS LTD`) is only when no other line can be the delivery line (`anotherLineCanBeDelivery`); otherwise it is a name. `POSTE RESTANTE` with other words is always a name, and so is `PR STATION INC`, since only French station words count there (`FRENCH_STATION_WORDS`). The same holds for spellings with periods and `GEN DELIVERY` with other words, or with `STATION` or `LCD`: `G.D. STATION CAFE` is a name (`isLooseIdentifier`). `GENERAL` without `DELIVERY` is an ordinary word. `GD` and `PR` are also street types, and `PR 206` is a Manitoba road
- Handles informal patterns: fractional street numbers (123 1/2), dual civics (123/125), concatenated units (APT5), trailing units (123 MAIN ST APT 5), unit on its own line, postal code on own line, comma-separated single-line addresses

### Service (`AddressParserService`)
- Plain Java class — instantiate directly with `new AddressParserService()`, or with `AddressParserService.builder()` to change a setting
- **An address of more than 1,000 characters is refused** (`maxLength` on the builder sets another limit): an unsuccessful result whose error names the length and the limit, with every strategy. The length is checked before anything else is done with the text, the log included. `AddressComponentVisitor` has no limit of its own, neither on the length nor on how many words of a line it tries: add none. A step whose time grows faster than the line is made faster instead, and its slowest line goes into `AddressLengthTest`
- Normalizes input to uppercase before parsing
- `ParsingStrategy` enum: `LENIENT` (fails only when the text is too long or holds nothing to read), `STRICT` (rejects an address with no street, box, route or general delivery, or with no municipality, province or postal code; a missing name is only the warning `No addressee`), `STRICT_THEN_LENIENT` (tries strict, falls back to lenient)
- Validated against 9.6M+ Statistics Canada ODA addresses with 100% parse success

### Model (`AddressComponents`)
- Immutable record with Builder. Fields are normalized to uppercase and null-safe (empty string)
- **Delivery types** (`deliveryTypes`, `addressType`): the set holds every delivery type the address has (CIVIC, POSTAL_BOX, RURAL_ROUTE, GENERAL_DELIVERY), and the type is always its summary: that type, MIXED for more than one, INCOMPLETE for none. The rules, the counts and the known limits are in [`docs/delivery-types.md`](docs/delivery-types.md). **Read that file before** changing either, and when adding or removing a known limit (change the file and the "Known limit" test together). In short:
  - The record works both out in its constructor: a filled street number or name, box or route gives its type, and what the caller gave is added. MIXED or INCOMPLETE in a given set is refused
  - The 16 possible sets are made once, because the visitor calls `build()` many times per address
- `ParsingMode` enum: STRICT, LENIENT
- `StreetTypePosition` enum: BEFORE_NAME (`RUE PRINCIPALE`), AFTER_NAME (`MAIN ST`), IN_NAME (`AVENUE P`), NONE (no type). The formatted methods print the type there, and `getFullStreetName()` is the one place that puts name, type and direction together. `deliveryLines()` is the one place that says which delivery lines are printed, and in which order: street, route, box, general delivery. The rules are in [`docs/printed-addresses.md`](docs/printed-addresses.md). **Read that file before** changing how an address is printed. In short:
  - In `classifyStreetNameAndType`, every place that sets the type sets its position next to it. Clearing the type is enough to clear the position, since the record makes it NONE when there is no type
  - With no position given (builder, 17-parameter constructor), the types in `FRENCH_ONLY_STREET_TYPES` go before the name unless it is an ordinal number, and all others after it

### ANTLR Code Generation
- Grammar file lives in `src/main/antlr/`
- Generated code goes to `build/generated-src/antlr/main/com/guidedbyte/address/parser/`
- Generated classes: `CanadianAddressLexer`, `CanadianAddressParser`, `CanadianAddressBaseVisitor`
- `compileJava` depends on `generateGrammarSource` — grammar changes are picked up automatically on build

## Testing

- JUnit 6 with AssertJ assertions
- Tests instantiate services directly (no framework context)
- `AddressParserTest` — unit tests for parser service (civic, French, PO box, rural, general delivery, strict/lenient strategies)
- `OdaAddressTest` — parameterized test using about 150 curated addresses from `oda_test_addresses.csv` (pipe-delimited, `\n` literals for line breaks); expectations were curated against ODA ground truth, empty name/unit/postal code means "not checked"
- `NarSampleRegressionTest` — replays `nar_sample_addresses.csv` (about 2,400 NAR addresses, all 13 provinces/territories, hard-case sections first; same format as the ODA file) and requires every field to equal the parser's recorded output. One test per province so the build stays fast. The file is a behaviour snapshot and the conformance target for ports to other languages: after an intentional parser change run `./gradlew refreshNarSample` and review the diff; `./gradlew drawNarSample` redraws the sample from `local-data/nar/` (`NarSampleGenerator`, seeded hash ranking, stratified by province × shape plus hard-case strata)
- `LayoutAddressTest` — checks `layout_test_addresses.csv`, hand-written invented addresses that vary the layout (where the unit sits, which lines are present). The bulk tests build every address in one layout, so layout bugs pass them; add a row here when one is found. Same format as the ODA file, but a person wrote the expected values and every column is compared exactly, so an empty column means the field must be empty. A layout that is known to be wrong today stays out of the file and is recorded as a "Known limit" test in `AddressParserTest`, `FloorAndBuildingTest`, `UnitAfterNameTest`, `DeliveryTypesTest` or `PunctuationAtLineStartTest`
- `FloorAndBuildingTest` — floors and buildings in every place they are written, beside units, pairs, streets and boxes; how they are printed, and that the printed address reads back the same. A row names every field that is not empty, so a value that moves to another field fails it
- `UnitAfterNameTest` — a unit written after a name, in each layout and beside other units, and names that only look like one; same row form as `FloorAndBuildingTest`
- `PunctuationAtLineStartTest` — lines that start with a comma, a period or a hyphen, or hold nothing else, in front of every kind of line; same row form as `FloorAndBuildingTest`
- `StreetTypePositionTest` — on which side of the name the type is printed, by all four formatted methods, with and without `normalize()`, and for addresses made with the builder; also that `FRENCH_ONLY_STREET_TYPES` agrees with the parser's lists
- `DeliveryTypesTest` — the delivery types and their summary, with the lines in both orders, strict and lenient; what is printed for each combination and that it reads back the same; addresses made with the builder and the 17-parameter constructor
- `AddressLengthTest` — the length limit, and that the slowest known addresses of 1,000 characters are read in time. Tests with longer lines use a parser with a higher limit
- `NarUnitLayoutTest` — takes the roughly 1,100 NAR sample addresses that have a unit, moves the unit somewhere else (its own line before or after the street, with `UNIT` for `APT`, with a comma at the end of each line, the whole address on one line with commas, or after the street on the street line) and requires the fields recorded for the original. It gives layout changes a wide range of real unit values and street names. The street fields it expects are the parser's recorded output; the unit it expects is the one written in the address
- `AddressFixtures` reads/writes the shared pipe-delimited fixture format; `NarCsv` turns NAR CSV rows into address text for both the bulk test and the generator

### ODA Bulk Validation

Bulk test (`OdaBulkValidationTest`) validates the parser against full Statistics Canada ODA datasets. Tagged `oda-bulk`, excluded from normal builds. Checks field-level accuracy (street number, name, type, direction, city, province, postal code) against ODA ground truth. Writes per-province reports and mismatch CSVs to `build/reports/oda-bulk/`. Validated against 9.6M+ addresses with 100% parse success and high field-level accuracy.

```bash
# Run against all ODA zips in local-data/oda/
./gradlew cleanTest test -PodaBulk -PodaBulkOnly

# Run against specific province(s)
./gradlew cleanTest test -PodaBulk -PodaBulkOnly -PodaProvinces=BC,QC
```

**Setup:** Download ODA zip files from [Statistics Canada ODA](https://www.statcan.gc.ca/en/lode/databases/oda) and place in `local-data/oda/` (gitignored). The test reads CSVs directly from the zip files — no unzipping needed. Reports are written to `build/reports/oda-bulk/ODA_XX_report.txt`.

### NAR Bulk Validation

Bulk test (`NarBulkValidationTest`) validates the parser against the Statistics Canada National Address Register (NAR). Tagged `nar-bulk`, excluded from normal builds. Tests all fields including **unit numbers** (not available in ODA). Uses MAIL_* fields (mailing-format addresses). NAR provides 17.3M+ addresses nationally with postal codes for all provinces.

```bash
# Run against all provinces in NAR zip
./gradlew cleanTest test -PnarBulk -PnarBulkOnly

# Run against specific province(s) — use 2-letter codes
./gradlew cleanTest test -PnarBulk -PnarBulkOnly -PnarProvinces=AB,BC
```

**Setup:** Download a NAR zip from [Statistics Canada NAR](https://www150.statcan.gc.ca/n1/pub/46-26-0002/462600022022001-eng.htm), rename it to `NAR_YYYYMM.zip` (e.g., `NAR_202512.zip`), and place in `local-data/nar/` (gitignored). The zip contains CSVs organized by numeric province code (e.g., `Address_35.csv` = Ontario) which the test maps automatically. Reports are written to `build/reports/nar-bulk/NAR_XX_report.txt`.

## Key Dependencies

Versions live in `gradle/libs.versions.toml` (the Gradle version catalog) and are kept current by Dependabot, so they are not repeated here.

- **ANTLR** — grammar tool at build time and `antlr4-runtime` as an `api` dependency; both share one version entry
- **SLF4J API** — logging facade exposed as an `api` dependency; consumers provide their own implementation
- Everything else (JUnit, AssertJ, Logback, Spotless, Qodana, publishing plugins) is test or build tooling and does not ship in the artifact

## Releases

- **Manual release**: publish a GitHub release with a `vX.Y.Z` tag. `release.yml` publishes to Maven Central (version derived from the tag by axion-release) and opens an auto-merging PR that updates the README version snippets. It publishes only when the repository owner published the release or started the run, and each publish waits for the owner's approval of the `maven-central` environment. The five publishing and signing secrets are stored in that environment and not at repository level, so a copy of the workflow on an older commit, which names no environment, receives none of them. The environment and its required reviewer are repository settings, not files in git. That README PR is still merged with `GITHUB_TOKEN`, so its merge runs no CI on main; the first pull requests after a release see a slow `dependency-review` until another merge lands.
- **Nothing is released automatically.** Every release is published by hand.
- **Security fixes get a reminder**: Dependabot security updates to runtime dependencies (ANTLR runtime, SLF4J API) arrive via the `runtime-security` group in `.github/dependabot.yml` and merge like other updates. When one merges, the `release-reminder` job in `ci.yml` opens a `release-needed` issue assigned to the repository owner, because Maven Central serves the vulnerable version until a release is published. If that issue is still open when the next one merges, the job comments on it instead of opening another: one release covers them all. Close the issue after releasing. A security fix merged from any other branch (for example an ordinary runtime update merged by hand) gets no reminder.
- **What Dependabot merges by itself**: minor and patch updates to test dependencies, build tooling and GitHub Actions, and minor and patch security updates to the runtime dependencies, once the required `Java 21` / `Java 25` checks pass (the requirement lives in the `main protection` ruleset).
- **What waits for a manual merge**: a pull request containing a major update or an update whose size cannot be worked out, an ordinary (non-security) update to a runtime dependency, and any update that edits `dependabot-auto-merge.yml` itself. A major update to a runtime dependency is released as at least a minor version (see the README's Versioning section).
- **Where runtime dependencies are listed**: in three places. `shippedLibraries` in `build.gradle` is the exact list (`org.antlr:antlr4-runtime`, `org.slf4j:slf4j-api`); the labelling step of `dependabot-auto-merge.yml` and the `runtime-security` group of `dependabot.yml` list their groups (`org.antlr`, `org.slf4j`). The `checkRuntimeDependencies` task, part of `./gradlew check`, fails the build if anything else would be published as a dependency (the ANTLR grammar tool, for example), if a listed library is no longer published, or if one of those groups is missing from either file.
- **Why the merge uses a GitHub App**: GitHub starts no workflow for a push made with `GITHUB_TOKEN`, so CI on main, including `release-reminder`, would never run for an auto-merged PR. The app's client ID and private key are the Dependabot secrets `AUTOMERGE_APP_CLIENT_ID` / `AUTOMERGE_APP_PRIVATE_KEY`. The key can write to the repository and merge its own pull requests, so guard it like the release secrets.
- **Fork pull requests** skip the `dependency-review` job (their token is read-only); review their dependency changes by hand.
- **Failed runs that nobody started by hand**: GitHub emails a failed run only to whoever started it, so a run started by Dependabot or by the auto-merge app reaches nobody. For those, the `report-failure` job in `ci.yml` opens a `ci-failure` issue assigned to the repository owner, or comments on the one already open, and the auto-merge job comments on its pull request, mentioning the owner. The usual cause is a download from a package site that failed; the issue gives the command to run the failed jobs again. Close the issue once it is dealt with.
- **Approving a publish**: approve the `maven-central` environment only for a run you started. A release published by anyone else skips the publish job before approval is asked, so a request for a run you did not start means the workflow was changed.
