<p align="center">
  <img src="docs/logo.png" alt="NorthPost Parser" width="200">
</p>

<h1 align="center">NorthPost Parser</h1>

<p align="center">
  <a href="https://central.sonatype.com/artifact/com.guidedbyte/northpost-parser"><img src="https://img.shields.io/maven-central/v/com.guidedbyte/northpost-parser" alt="Maven Central"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-blue.svg" alt="License"></a>
</p>

A Canadian postal address parser that converts free-form address text into structured components. Built with an [ANTLR4](https://www.antlr.org/) grammar, NorthPost Parser handles the full range of Canadian addressing formats — civic, PO box, rural route, and general delivery — in both English and French.

Pure Java library with no framework dependencies. Validated against **9.6 million+** [Statistics Canada ODA](https://www.statcan.gc.ca/en/lode/databases/oda) and **16.4 million+** [Statistics Canada NAR](https://www150.statcan.gc.ca/n1/pub/46-26-0002/462600022022001-eng.htm) addresses with a **100% parse success rate** and **99.99% true field-level accuracy**.

## Installation

### Gradle

```groovy
implementation 'com.guidedbyte:northpost-parser:1.1.0'
```

Kotlin DSL:

```kotlin
implementation("com.guidedbyte:northpost-parser:1.1.0")
```

### Maven

```xml
<dependency>
    <groupId>com.guidedbyte</groupId>
    <artifactId>northpost-parser</artifactId>
    <version>1.1.0</version>
</dependency>
```

## Features

- **Full address decomposition** — addressee, unit, floor, building, street number/name/type/direction, municipality, province, postal code, and more
- **English and French** — recognizes ~120 English and ~30 French street types, bilingual directionals (N/S/E/W, NORD/SUD/EST/OUEST, NO/SO), province names in both languages, and French linking particles (DE, DU, DES, etc.); the word lists are described in [docs/street-words.md](docs/street-words.md)
- **Smart disambiguation** — French type-first detection (RUE PRINCIPALE), lettered avenues (AVENUE P), opposing direction pairs (EAST WEST RD), French article prefixes (GRANDE ALLEE), type-as-name guard (AVENUE RD → name=AVENUE, type=RD)
- **Preserves what you write** — hyphens (2E-ET-3E), slashes (36/37), ampersands (6 & 10), spaced dashes (RD - RTE 113), and parentheses (DRIVEWAY (THE)) retained in street names
- **All delivery types** — civic addresses, PO boxes (PO BOX / CP / C.P.), rural routes (RR), general delivery (GD / GENERAL DELIVERY / PR / POSTE RESTANTE), and any mix of them, such as a street with a PO box
- **Flexible input** — handles multi-line (Canada Post format), single-line with commas, lowercase, extra whitespace, accented characters, and various abbreviations
- **Three parsing modes** — `LENIENT` (extract what's available), `STRICT` (reject incomplete addresses), and `AUTO` (try strict, fall back to lenient)
- **Zero framework dependencies** — depends only on ANTLR runtime and SLF4J
- **All 13 provinces and territories** supported with full-name, abbreviated, and 2-letter code recognition

## Quick Start

### Prerequisites

- **Java 21** or later
- **Gradle 9.x** (wrapper included — no separate install needed)

### Build

```bash
./gradlew build
```

### Usage

```java
var parser = new AddressParserService();
var result = parser.parseAddress("""
    JOHN SMITH
    123 MAIN STREET
    TORONTO ON M5V 2Y7
    """);

var addr = result.components();
addr.addressee();       // "JOHN SMITH"
addr.streetNumber();    // "123"
addr.streetName();      // "MAIN"
addr.streetType();      // "STREET"
addr.municipality();    // "TORONTO"
addr.province();        // "ON"
addr.postalCode();      // "M5V 2Y7"
addr.addressType();     // CIVIC
```

### Delivery Types

An address can have more than one delivery line. `deliveryTypes()` gives the type of each, and `addressType()` sums them up:

| Address | `deliveryTypes()` | `addressType()` |
|---|---|---|
| `123 MAIN ST` | `CIVIC` | `CIVIC` |
| `123 MAIN ST` / `PO BOX 100` | `CIVIC`, `POSTAL_BOX` | `MIXED` |
| `123 MAIN ST` / `RR 2` | `CIVIC`, `RURAL_ROUTE` | `MIXED` |
| `APT 4` | | `INCOMPLETE` |

With a street and a box or a route, the mail goes to the box or the route, and the street says where the place is. To find every address with a box, ask the set:

```java
if (addr.deliveryTypes().contains(AddressType.POSTAL_BOX)) { ... }
```

`getFormattedAddress()` prints every delivery line, the street first. `getFormattedCivicLine()` gives only the last one, where the mail goes. The full rules, also for an address you make yourself, are in [docs/delivery-types.md](docs/delivery-types.md).

### Parsing Modes

```java
var parser = new AddressParserService();

// Lenient (default) — extracts whatever is available; fails only when the text is too long or holds nothing to read
var result = parser.parseAddress("123 MAIN ST");

// Strict — requires a street, PO box, rural route or general delivery, and a municipality, province and postal code
// A name is not required: without one, warnings() holds "No addressee"
var result = parser.parseAddress(address, ParsingStrategy.STRICT);

// Auto — tries strict, falls back to lenient
var result = parser.parseAddress(address, ParsingStrategy.STRICT_THEN_LENIENT);
```

### Length Limit

An address of more than 1,000 characters is refused, whatever the mode. `successful()` is false and `errors()` holds `Address text is 1001 characters long, over the limit of 1000`. Nothing is cut off. Every character counts, spaces and line breaks too. Real addresses stay far below this: the longest of 1.9 million has 153 characters.

```java
var parser = AddressParserService.builder().maxLength(5000).build();
```

Raise the limit only as far as your addresses need, above all when the text comes from people you do not know. Ordinary addresses are not affected, but text made up to be slow can take about a second at 1,000 characters and more than ten seconds at 2,000.

## Supported Address Formats

NorthPost handles the standard Canada Post multi-line format and many informal variations:

```
Standard multi-line:          Single-line:
  JOHN SMITH                    JOHN SMITH, 123 MAIN ST, TORONTO ON M5V 2Y7
  123 MAIN STREET
  TORONTO ON  M5V 2Y7

With unit (multiple styles):  PO Box:
  APT 5 456 ELM AVE              PO BOX 1234 STN MAIN
  APT A 456 ELM AVE              CP 1234 SUCC CENTRE-VILLE
  APT B15 456 ELM AVE
  APT 1/2 456 ELM AVE
  5-456 ELM AVE                Rural Route:
  456 ELM AVE APT 5
  456 ELM AVE APT5
  APT 5 (on its own line)         RR 2 STN MAIN
Lettered avenue (SK/ON):       Fractional civic:
  402 AVENUE P S                  123 1/2 MAIN STREET
                               General Delivery:
Compound identifiers:             GD STN MAIN
  36/37 NOTTAWASAGA SIDERD
  6 & 10 SIDERD                Care-of:
  DRUMMOND RD - RTE 113          C/O JANE DOE
  2E-ET-3E RANG
                               Dual civic:
                                  10/12 MAIN STREET
```

**Province recognition** accepts 2-letter codes (`ON`), full names (`ONTARIO`), and informal abbreviations (`ONT.`, `B.C.`, `QUE.`, `NFLD.`, etc.).

**Postal code inference** — when a postal code is present, the first letter is used to validate or infer the province (e.g., `M` = Ontario, `V` = British Columbia, `H` = Quebec).

**Two numbers with a hyphen** are a unit and a street number, as Canada Post writes them (`5-456 ELM AVE` is unit 5 at 456). When the address also gives a unit with a unit word, that unit is kept and the street number holds both numbers: `1236-1238 QUEEN PL N` with `RM 710D` returns unit `710D` and street number `1236-1238`. So `streetNumber()` can contain a hyphen. People also write a hyphen between a street number and a numbered street, which Canada Post's format does not allow (`10123 - 99 ST NW`). That is read as number 10123 on 99 ST NW when the words, the numbers, the province or a unit word settle it, and as unit and street number otherwise; `10123 99 ST NW`, with a space and no hyphen, is never in doubt. The full rules for units and hyphens, and the forms the parser is known to get wrong, are in [docs/units-and-hyphen-pairs.md](docs/units-and-hyphen-pairs.md).

**A floor and a building** have fields of their own, `floor()` and `building()`:

| Written with `123 MAIN ST` | `unitNumber()` | `floor()` | `building()` |
|---|---|---|---|
| `SUITE 5, 12TH FLOOR, TOWER B` | `5` | `12` | `TOWER B` |
| `12TH FLOOR` | `12` | `12` | |
| `MAIN FLOOR` | `MAIN` | `MAIN` | |
| `SOUTH TOWER` | | | `SOUTH TOWER` |

A building is never the unit. A floor is the unit as well when the address gives no other. `getFormattedAddress()` prints both on a line above the street, and `getFormattedStreetAddress()`, the street line by itself, leaves out a unit that is only the floor; `getFormattedBuildingAndFloor()` gives the line above. The full rules are in [docs/floors-and-buildings.md](docs/floors-and-buildings.md).

**A street type written against its number** is read as the type: `10123 99ST` returns street name `99` and type `ST`, the same as `10123 99 ST`. `21ST` can also be the ordinal, so the province decides: name `21` and type `ST` in Alberta, name `21ST` and no type in Ontario. If you store street names or match on them, compare the name and the type together. The full rules are in [docs/street-words.md](docs/street-words.md#a-type-joined-to-its-number).

**Printed addresses keep the street type where it was written.** `getFullStreetName()`, `getFormattedStreetAddress()`, `getFormattedCivicLine()` and `getFormattedAddress()` print `123 RUE PRINCIPALE` and `123 MAIN ST`. `streetTypePosition()` says where the type stands: `BEFORE_NAME`, `AFTER_NAME`, `IN_NAME` (`AVENUE P`, where it is a word of the name and is not printed again) or `NONE`. When you make an address yourself and give no position, a type that only French uses (`RUE`, `CHEMIN`) goes before the name and any other after it. For `AVENUE DU PARC`, add `.streetTypePosition(StreetTypePosition.BEFORE_NAME)`. The full rules are in [docs/printed-addresses.md](docs/printed-addresses.md).

## Architecture

```
src/main/
├── antlr/
│   └── CanadianAddress.g4                  # ANTLR4 grammar
└── java/com/guidedbyte/address/
    ├── model/
    │   └── AddressComponents.java          # Immutable record + builder
    ├── parser/
    │   └── AddressComponentVisitor.java    # Semantic visitor
    └── service/
        └── AddressParserService.java       # Parsing orchestration
```

### Design

The parser uses a **minimal grammar + semantic visitor** approach:

1. **Lexer** (`CanadianAddress.g4`) — produces only structural tokens: `WORD`, `NUMBER`, `POSTAL_CODE`, `NL`, etc. No address-specific keywords are baked into the grammar.
2. **Visitor** (`AddressComponentVisitor`) — interprets tokens using comprehensive lookup tables for street types, provinces, directions, and unit designators. All semantic rules live here, making them easy to update without changing the grammar.
3. **Service** (`AddressParserService`) — orchestrates parsing, applies validation rules, and manages parsing strategies.

This separation means the grammar rarely needs to change. Adding a new street type or province abbreviation is a table update in the visitor.

### Address Line Interpretation

Lines are classified using **anchor-based detection** rather than fixed positions:

| Classification | Rule |
|----------------|------|
| Region | Last line (positional — Canada Post convention) |
| Delivery | Lines starting with a civic number, PO/CP/BOX, RR, or unit designator, and general delivery lines (below) |
| Care-of | Lines matching C/O or A/S pattern |
| Site info | Lines starting with SITE, COMP, or EMPL |
| Addressee | First line with no recognized delivery anchor |
| Subsequent unanchored | Routed through delivery interpretation |

This approach correctly handles addresses with or without an addressee line, regardless of the number of lines.

**General delivery** is `GD`, `GENERAL DELIVERY`, `PR` or `POSTE RESTANTE`, alone or before a station (`GD STN A`, `PR SUCC A`). With other words after it, the line is general delivery only when no other line can be the delivery line: `GD MAIN` under a name is, and `GD HOLDINGS LTD` above `123 MAIN ST` is a name. After the French `PR` and `POSTE RESTANTE` a French station word is needed (`SUCC`, `SUCCURSALE` or `COP`): `POSTE RESTANTE CAFE` and `PR STATION INC` are names. `G.D.`, `GEN. DEL.` and `GEN DELIVERY` are read alone or before `STN`, `RPO` or a French station word; `G.D. STATION CAFE` is a name. A line that starts with `GENERAL` and is not `GENERAL DELIVERY` is an ordinary line (`GENERAL HOSPITAL`, `GENERAL CURRIE RD`).

## Testing

```bash
# Run all tests
./gradlew test

# Run a specific test class
./gradlew test --tests "com.guidedbyte.address.AddressParserTest"

# Run a specific nested test
./gradlew test --tests "com.guidedbyte.address.AddressParserTest.FrenchAddressTests"
```

### Test Suite

| Suite | Scope | Description |
|-------|-------|-------------|
| `AddressParserTest` | Unit | About 200 tests across 20+ categories — civic, French, PO box, rural, lettered avenues, direction pairs, type disambiguation, hyphen/slash/ampersand preservation, edge cases, validation, batch, performance |
| `OdaAddressTest` | Parameterized | About 150 curated addresses from Statistics Canada ODA datasets |
| `LayoutAddressTest` | Parameterized | Hand-written addresses that vary the layout, such as a unit on a line of its own. The bulk datasets use one layout, so they cannot catch these |
| `FloorAndBuildingTest` | Parameterized | Floors and buildings wherever they are written, how they are printed, and that the printed address reads back the same |
| `UnitAfterNameTest` | Parameterized | A unit written after a name, such as `FIRST CANADIAN PLACE, SUITE 900`, and names that only look like one |
| `StreetTypePositionTest` | Parameterized | The side of the name on which the street type is printed, for parsed addresses and for those made with the builder |
| `DeliveryTypesTest` | Parameterized | The delivery types of an address, in any order of its lines and for addresses made with the builder, and the lines printed for them |
| `AddressLengthTest` | Unit | The length limit, and that the slowest addresses up to it are read in time |
| `NarUnitLayoutTest` | Parameterized | The NAR sample addresses that have a unit, rewritten with the unit on its own line, between commas or after the street; the same fields must come back |
| `NarSampleRegressionTest` | Parameterized | About 2,400 NAR addresses from all 13 provinces and territories plus known-hard patterns, replayed against the parser's recorded output (one test per province) |

### NAR Regression Sample

`src/test/resources/nar_sample_addresses.csv` holds about 2,400 addresses drawn from the National Address Register across all 13 provinces and territories, each with the exact component values the parser produced for it. `NarSampleRegressionTest` replays the file on every `./gradlew test`, so a change in parser behaviour, including one introduced by an ANTLR runtime bump, fails the build without the multi-gigabyte bulk datasets. The file is also the conformance target for ports of the parser to other languages: feed each `address` column (with `\n` expanded to a line break) to the port and compare the ten remaining columns exactly.

Rows are stratified by province, with small provinces over-weighted so Ontario and Quebec do not dominate, and within a province by shape (unit, street type, direction and civic suffix present or absent). Known-hard patterns get their own sections: New Brunswick `ROUTE nnn`, Quebec `GRANDE ALLÉE`-style odonyms, lettered and numbered streets, fractional civic numbers and compound unit labels.

The expected values are the parser's own output, not NAR ground truth, so the file is a behaviour snapshot rather than a correctness oracle:

```bash
# After an intentional parser change: re-record the expected values, then review the diff
./gradlew refreshNarSample

# Redraw the sample itself (deterministic, seeded; needs local-data/nar/NAR_*.zip, see NAR Bulk Validation)
./gradlew drawNarSample
```

### ODA Bulk Validation

The parser can be validated against full [Statistics Canada ODA](https://www.statcan.gc.ca/en/lode/databases/oda) datasets (9.6M+ addresses).

**Setup:** Download per-province ODA zip files (named `ODA_XX_vN.zip`, e.g., `ODA_ON_v1.zip`) from the link above and place them, still zipped, in `local-data/oda/` at the project root. Any version number is accepted automatically. This directory is gitignored. If the directory or zip files are missing, the tests silently skip with no failures.

```bash
# Validate against all provinces
./gradlew cleanTest test -PodaBulk -PodaBulkOnly

# Validate specific provinces
./gradlew cleanTest test -PodaBulk -PodaBulkOnly -PodaProvinces=BC,QC
```

Reports are written to `build/reports/oda-bulk/`, including a mismatch CSV for each province for detailed analysis.

### NAR Bulk Validation

The parser can also be validated against the [Statistics Canada NAR](https://www150.statcan.gc.ca/n1/pub/46-26-0002/462600022022001-eng.htm) (National Address Register, 16.4M+ addresses). NAR provides **unit number** ground truth and **postal codes for all provinces** — fields that ODA lacks.

**Setup:** Download a NAR zip from the link above, rename it to `NAR_YYYYMM.zip` (e.g., `NAR_202512.zip`), and place it, still zipped, in `local-data/nar/` at the project root. The zip contains CSVs organized by numeric province code (e.g., `Address_35.csv` = Ontario) which the test maps automatically. This directory is gitignored. If the directory or zip file is missing, the tests silently skip with no failures.

The NAR figures in this README are for the December 2025 release (`NAR_202512`, 16,375,822 addresses tested). Statistics Canada publishes a new release about twice a year and keeps earlier ones available for download. Another release gives different counts, so download the December 2025 release to reproduce these figures, and compare two versions of the parser on the same file.

```bash
# Validate against all provinces
./gradlew cleanTest test -PnarBulk -PnarBulkOnly

# Validate specific provinces
./gradlew cleanTest test -PnarBulk -PnarBulkOnly -PnarProvinces=AB,ON
```

Reports are written to `build/reports/nar-bulk/`. Both ODA and NAR bulk tests run in parallel and complete in under 5 minutes on modern hardware with 1.5GB heap.

### Data Attribution

- `nar_sample_addresses.csv`: Adapted from Statistics Canada, National Address Register (NAR_202512). This does not constitute an endorsement by Statistics Canada of this product. Used under the [Statistics Canada Open Licence](https://www.statcan.gc.ca/en/reference/licence).
- `oda_test_addresses.csv`: Contains information licensed under the [Open Government Licence – Canada](https://open.canada.ca/en/open-government-licence-canada), from Statistics Canada's Open Database of Addresses.

### Accuracy

Validated against **16.4 million** addresses across all 13 provinces/territories from the Statistics Canada [National Address Register (NAR)](https://www150.statcan.gc.ca/n1/pub/46-26-0002/462600022022001-eng.htm), and **9.6 million** from the [Open Database of Addresses (ODA)](https://www.statcan.gc.ca/en/lode/databases/oda). 100% parse success rate on both datasets.

#### NAR Accuracy (16.4M addresses, release `NAR_202512`)

| Field | Accuracy | Notes |
|-------|----------|-------|
| Parse success | **100.000%** | Every address parsed without errors |
| Province | **100.000%** | |
| Postal code | **100.000%** | |
| City | **99.98%** | |
| Street number | **99.998%** | |
| Unit number | **99.99%** | |
| Street direction | **99.99%** | |
| Street type | **99.98%** | |
| Street name | **99.43%** | See note below |

**Street name context:** The 0.57% gap is almost entirely classification differences, not parsing errors:
- **60%** — NAR data quality issue: New Brunswick stores `ROUTE 465` as the full street name instead of splitting name=`465`, type=`ROUTE` per Canada Post convention
- **38%** — Correct decomposition: the parser extracts type/direction as separate fields (e.g., name=`LAKE`, type=`PROMENADE`), while NAR stores the combined form (`LAKE PROMENADE`). Use `getFullStreetName()` for the combined form.
- **2%** — Genuine edge cases (bilingual double-type streets, etc.)

**True parser accuracy** (excluding NAR data issues and correct decomposition): **99.989%**

#### ODA Accuracy (9.6M addresses)

| Field | Accuracy | Addresses Tested | Notes |
|-------|----------|-----------------|-------|
| Parse success | **100.00%** | 9,603,114 | |
| Province | **100.00%** | 9,603,114 | |
| Postal code | **99.78%** | 556,943 | Mismatches are malformed codes in ODA data |
| City | **99.43%** | 9,279,034 | ODA uses underscores in multi-word names |
| Street number | **99.13%** | 9,603,114 | ODA includes parentheses/annotations |
| Street type | **96.77%** | 5,547,130 | Normalization gap (full vs abbreviated forms) |
| Street direction | **96.64%** | 767,869 | Normalization gap (O vs OUEST, E vs EAST) |
| Street name | **93.21%** | 6,076,730 | Ordinal forms and linking particle differences |

Not all ODA provinces provide all structured fields — "Addresses Tested" reflects only rows where ODA provides ground truth for that field.

## Tech Stack

| Component | Role |
|-----------|------|
| Java 21 | Minimum version to build and to run |
| ANTLR 4 | Generates the parser at build time; `antlr4-runtime` ships as a dependency |
| SLF4J API | Logging facade shipped as a dependency; you provide the implementation |
| Gradle | Build, through the included wrapper |
| JUnit, AssertJ, Logback | Tests only; nothing ships in the artifact |

Exact versions live in [`gradle/libs.versions.toml`](gradle/libs.versions.toml) and
[`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties), where
Dependabot keeps them current.

## Versioning

NorthPost Parser follows [Semantic Versioning](https://semver.org/). Release tags are `vMAJOR.MINOR.PATCH`.

**What the version number covers.** The public API is the `com.guidedbyte.address.model` and `com.guidedbyte.address.service` packages: `AddressParserService` and its nested types, `AddressComponents` with its builder and enums, and `NormalizationStrategy`. The `com.guidedbyte.address.parser` package and the generated ANTLR classes are implementation details and may change in any release.

- **MAJOR**: a change that breaks code compiled against or written for the public API. Removing or renaming a public type, method, constructor, builder field or enum constant counts, and so does changing the definition of an existing field.
- **MINOR**: new public API, new fields, new enum constants, support for new street types or address formats, and parsing improvements that change the output for some inputs. Splitting what a field holds more accurately into new fields is such an improvement. Upgrading needs no code changes, with the enum and record caveats below.
- **PATCH**: bug fixes, dependency updates for security advisories, and documentation. A security fix to a dependency shipped in the artifact is released as a patch, unless the fix is a new major version of that dependency (see below) or it is released together with other changes that need a higher number.

**Parse output can change in a minor release.** The parser is validated against millions of real addresses, and improving accuracy means some inputs parse differently after an upgrade. Such changes are listed in the release notes. If your code depends on exact output for specific inputs, pin the minor version and test before upgrading.

**New enum constants are minor, but check exhaustive switches.** Adding a constant to `AddressType`, `StreetTypePosition`, `ParsingMode`, `ParsingStrategy` or `NormalizationStrategy` does not break compiled code, but a `switch` expression over the enum with no `default` branch stops compiling. Add a `default` branch if you want to take minor upgrades without source changes.

**New components of `AddressComponents` are minor, but check record patterns.** The earlier constructors and the builder keep working, but code that takes the record apart with a pattern (`case AddressComponents(var addressee, ...)`) must name every component, so it stops compiling until the new ones are added.

**Shipped dependencies count as part of the library.** `antlr4-runtime` and `slf4j-api` reach your application through this library, so your build may pick up the versions declared here. A new major version of either is released as at least a minor version of NorthPost Parser and named in the release notes. If it means you have to change your own setup (as SLF4J 2 did for logging backends), the release is a major version.

Releases are made when the parser or a shipped dependency changes, not on a schedule. Updates to build and test tooling do not produce a release.

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See the [LICENSE](LICENSE) file for details.
