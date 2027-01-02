# Which line is the street

An address can hold several lines that start with a number, or that use street words, and only one of them is the street. This file says how the parser chooses (`chooseStreetLine`, `assignRoles` in `AddressComponentVisitor`). Read it before changing how a line becomes the street, a name or care-of. How units and pairs of numbers are read is in [units-and-hyphen-pairs.md](units-and-hyphen-pairs.md). Floors and buildings are taken off the lines first and are in [floors-and-buildings.md](floors-and-buildings.md).

## The rules in short

These are the repository owner's rulings.

1. A line that starts with a number is the street, unless the address already has a complete street and this line has no street type, or the line is clearly a company's name.
2. Beside a PO box, a numbered line is still the street: `729 STUDIO` above `PO BOX 100` is number 729 on STUDIO. A box says where the mail is collected, not which street the sender wrote.
3. Of two complete streets, the later one is the street. It is nearer the city line.
4. A street with an ordinary street type (`ST`, `AVE`) is surer than one whose last word also ends names (`COURT`, `PLACE`, and their short forms `CRT`, `PL`), above or below it.
5. A line that ends like a building's name (`1900 MAPLE CTR`) is the street only when no other line can be. `123 BROADWAY` above or below it is the street, though it has no street type.
6. When two lines are equally sure, the lower one is the street: the address is read from the bottom up. When neither has a street type, a line with a floor after it gives way to one with none ([floors-and-buildings.md](floors-and-buildings.md)).
7. The first name in the address is the addressee and the next one goes to care-of.

## Punctuation at the start of a line

A comma, a period or a hyphen at the start of a line says nothing. It is left out before any line gets its role, and so is a line that holds nothing else (`withoutPunctuationAtStart`). `, SUITE 5` and `- SUITE 5` are read like `SUITE 5`. This holds for every line, the city line included.

- **A hyphen between two numbers joins them,** because they are a pair that was written over two lines: `4` above `-123 MAIN ST` is unit 4 at 123.
- **A city line that is left alone is still the city line:** `,` above `TORONTO ON M5V 2Y7` gives the city.

Of 1,891,805 real addresses, 394 have such a line. Three more have one behind a character that the parser drops everywhere, such as the `#` in `#- SUITE 5`, and are read by the same rule.

## The city, the province and the postal code come first

They are read from the end of the address, before any other line gets its role (`regionStart`, `joinRegionLines`). The country, the postal code and the province have forms of their own, so they are found in any order, and a space, a comma or a line break between them makes no difference. What stands next to them is the city: the other words of the same line, or else the line or comma part above. `CALGARY` / `AB` / `T2P 1J9` is read like `CALGARY AB T2P 1J9`.

It is not the city when it is clearly something else: it starts with a number (but for `100 MILE HOUSE` and `108 MILE RANCH`), or is a unit, a box, a rural route, general delivery, a care-of line or a company's name. `MAIN ST` is the street when no other line is.

Nor is it the city when it ends like a building's name: `CENTRE`, `PLACE`, `COURT`, `SQUARE`, `MALL`, `PLAZA`, `TOWER` or `BUILDING` (`isBuildingName`). 29 of the register's 8,023 mailing cities end that way, `CARLETON PLACE` the largest, and they are listed in `PLACES_NAMED_LIKE_BUILDINGS`, with `MADELEINE CENTRE` for the register's `MADELEINE-CENTRE`. They are found with `CENTRE` or `CENTER`: `HOLLAND CENTER, ON` gives the city. Words that many cities end with, such as `PARK` and `VILLAGE`, do not count.

## How a line is chosen

All the lines before the city line are looked at together, and the surest one is the street (`StreetForm`). From the surest to the least sure:

| The line | Example |
|---|---|
| reads like a street with its number | `100 KING ST W` |
| the same, ending with a short form of a word that names use too | `123 MAPLE CRT`, `1 HARBOUR VIEW PL` |
| a unit word, one number or a pair, and a street | `APT 394 QUEEN ST`, `UNIT 4-250 KING ST W` |
| a number and a word that names use too, a unit and a number with no street type, or a numbered street with no street number | `123 MAPLE COURT`, `UNIT 4 2200 KINGSWAY`, `102 AVE`, `6 AVE SW` |
| a number and words with no street type, or with `PLACE`, `PARK`, `VILLAGE` or `ESTATES`; a street type with no name | `729 STUDIO`, `88 QUEEN E`, `123 MAPLE PLACE`, `585 DRIVE` |
| a number and a name that ends like a building's; a unit word, a pair and other words | `1900 MAPLE CTR`, `1900 MAPLE TOWER`, `24 HOUR PET CENTRE`, `SUITE 405-2 COMMERCE COURT` |
| a number and then a unit or a box | `1605 APT` |
| a street with no number | `MAIN ST` |
| a unit and other words | `APT 3 BSMT` |
| a number with a sign of a company's name | `3M CANADA` |

### Words that end both streets and buildings

How sure such a word makes a line comes from real addresses. This is how often a line with a number that ends with the word is a street the register has in that city, among 1.9 million addresses, repeats removed, that have one such line:

| Ends with | A register street | Read as |
|---|---:|---|
| `COURT`, `MALL` | 95% | a street, less sure than one ending in `ST` or `AVE` |
| `GARDENS` | 89% | the same |
| `HEIGHTS` | 87% | the same |
| `SQUARE` | 75% | the same |
| `PLACE` | 91% | either: the lower line wins |
| `PARK`, `VILLAGE`, `ESTATES` | 57 to 67% | either: the lower line wins |
| `CENTRE` | 36% | a building |
| `PLAZA` | 14% | a building |
| `TOWER` | 3% | a building |

A number and a type alone (`585 DRIVE`) is a street with no name, so it ties with `123 BROADWAY`. The exception is a type that numbered streets use, where `102 AVE` can be the whole street. In the register 28% of the addresses on an `AVE`, 18% on a `ST` and 26% on a `HWY` are on a street named by a number; for `DR`, `CRES` and `BLVD` it is 0.1% or less (`TYPES_WITH_NUMBERED_STREETS`).

Written short (`CRT`, `CT`, `PL`, `SQ`, `GDNS`, `HTS`, `PK`), these words are how Canada Post writes streets, so such a line is surer than a name or a line with no type. Beside a street with an ordinary type it is still mostly a building: in the real addresses with both, the ordinary street was the one in the register all 7 times. So `1 HARBOUR VIEW PL` beside `123 KING ST W` goes to care-of, and of two streets that both end short, such as `57 BIRCH PL` and `88 MAPLE CRT`, the later is the street (`SHORT_NAME_ENDINGS`).

A numbered street written without its street number (`102 AVE`, `6 AVE SW`, `21ST AVE`) ranks with `123 MAPLE COURT` whatever follows its type, so `123 6 AVE SW` above `6 AVE SW` gives number 8110.

`ST`, `AVE` and `RD` reach 88% on the same count, because the register lacks some streets and writers misspell others. `PLACE` is no sure sign in spite of its 91%: beside a second line with a number it is mostly an office building (`1 FIRST CANADIAN PLACE`).

Of two lines of the same kind the later is chosen. Every other numbered line is then a name, or gives only the unit it starts with. A building's name with a unit, a hyphen and a number in front gives that unit: `1600-1 HARBOUR VIEW PLACE` beside `123 KING ST W` is unit 1600, unless the address gives another unit. A complete street that is not chosen is read too, and the chosen one replaces it.

## Company names that start with a number

**Certain** (`isCompanyName`). The line is a name whatever the other lines hold:

- it ends with a company ending: `7 DAYS VARIETIES LTD`;
- it is a numbered company: six digits or more and then `CANADA` or a province (`1234567 ONTARIO INC`), or two groups of four digits and `QUÉBEC` (`9123-4567 QUÉBEC INC`). A street type or a road number after that makes it a street: `123456 ONTARIO ST`.

**A sign** (`hasCompanySign`). The line is a name when another line can be the street, or beside a PO box, a rural route or general delivery. On its own it stays the street line:

- a word such as `SERVICES`, `GROUP` or `CANADA` (`COMPANY_WORDS`), unless the line ends with a direction: `1234 ONTARIO E` is a street;
- a number no street has: seven digits or more, with letters (`3M`, `24HR`, `8X8`), joined to a word (`7-ELEVEN`, `42MIND`), or three numbers and a word (`2-4-1 PIZZA`);
- an ordinal that no street follows: `1ST CHOICE AUTO CENTRE`;
- words joined by `&`: `777 PIZZA & DONAIR`. Streets join numbers or single letters (`126 & 128`, `F & G`);
- a French street type and then words joined by `AND` or `&`, with no street type at the end: `26 AVE BAKERY AND CAFE`;
- four ordinary words or more straight after the number, none of them a French linking word. `123 NOTRE DAME DE LOURDES` is a street.

A line that starts with a French street type after its number (`123 BLVD DU QUEBEC`), and a province followed by a road number (`123 ONTARIO 7`), are streets.

## Names that start with a unit word

- On the first line, above the street, a unit or a floor and then ordinary words are a name: `PH 7 SALON`, `13TH FLOOR CANNABIS`. So is one that ends with a company ending, whatever the words: `2ND FLOOR VIEW PRODUCTIONS INC`. `2ND FLOOR SOUTH TOWER` is a floor and a building. A unit that is a letter counts only when the line ends with a company ending (`SUITE Y INC`).
- Beside a box, a rural route, general delivery or a numbered street, words that start with a unit word and do not read like a street are a name: `DEPARTMENT OF JUSTICE`, `TOWER RECORDS`.
- `LOCAL`, `PIÈCE`, `SALLE` and `CHAMBRE` are ordinary words unless a unit follows, so `LOCAL HEROES PIZZA` is read like any other name. Which uses are units, and when `LOCAL 12` is a union's local, is in [units-and-hyphen-pairs.md](units-and-hyphen-pairs.md).

## A street written over two lines

The line straight below a numbered line gives the street when the numbered line holds no street of its own (`123 A`, `123 BASEMENT`, `123 SECOND FLOOR`, `123-C70` above `MAIN ST`), or when it holds the same street without its type (`123 HAVEN` above `HAVEN RD`) (`streetGivenBelow`). A line with only a street number belongs to the street straight below it: `123` above `MAIN ST`, `102 AVE`, `8E RUE` or `2E RUE MAPLE` (`joinNumberToStreetBelow`). A unit may stand after the number or before it: `123 UNIT 4`, `123-UNIT 4` and `UNIT 4, 123` above `MAIN ST` give unit 4. When another line gives a street with its number, the line below `123` is a name: `JANE LANE` above `100 KING ST W`.

## A single line with commas

The parts between the commas are read as if each were on its own line (`splitAtCommas`): `JOHN SMITH, 123 MAIN ST, TORONTO ON`. The same is done when the last line of several holds the street and the city: `JOHN SMITH` / `123 MAIN ST, TORONTO ON`. Two parts are put back together when one needs the other: `123, RUE PRINCIPALE`, `123, 102 AVE`, `123, 2E RUE MAPLE`, `123 UNIT 4, MAIN ST` and `GD, STN A`, `PO BOX 100, STN MAIN` or `RR 2, STN MAIN`. A number and a box are not: `123, PO BOX 100` is number 123 and box 100. `QUÉBEC` after the street on the line above `QC` is the city.

A line above the city line is split at its commas too when its parts are a name and a street or a box, with units between them if any: `ACME WIDGETS, 123 MAIN ST` gives the street and the name ACME WIDGETS, and `123 MAIN ST, SUITE 900, TORONTO` above `TORONTO ON` gives unit 900. A part counts as a name only when it has no digit, does not start with a unit word or a direction, and has no street type unless it ends like a building (`SMITH & JONES TOWER`). Otherwise the line is left whole: `SMITH, JOHN`, `123 MAPLE RD, RTE 8` (`splitNameFromDelivery`). When no part gives a street number, a street beside a unit is still the street: `UNIT 4, MAIN ST, TORONTO ON` (`streetWithoutNumber`). A floor with more words after it is still read: `100 KING ST W, 2ND FLOOR REAR, TORONTO ON` gives unit and floor 2. A part that starts with a number and has words after it is never the city: `100 KING ST W, 1605 APT, TORONTO ON`. Other words after the street that are not a unit, a building or a company's name join the municipality: `NORTH YORK, TORONTO ON`.

A number alone is the street number when no other part gives one with something after it (`givesNumberAndMore`), as it is on a line of its own: `123, TORONTO ON M5V 2Y7` gives number 123 and the city, with no street. A unit may stand in front of it (`4-123`, `APT 4, 123`), and the street may be in another part (`MAIN ST, 123, TORONTO ON`). The address is civic but not complete, so strict parsing rejects it. A number followed by more numbers or a unit does not count as a number alone (`416-555-1234`, `123 APT 4`), because its last part would be read as the street's name. A street number and then a second number are a street, though: see the next paragraph. After a street with its number, a number before a box stays with the box (`100 KING ST W, 4, PO BOX 100`): apart from it, the 4 would replace the 100. The box is then not read. Of 1,891,805 real addresses, 534 have nothing but a street number, some with a unit, where the street should be.

A street number and one more number are the street when nothing else in the address is, so the city starts after them (`isNumberThenNumber`): `10123 99A, EDMONTON AB` gives name `99A`, and `123 100`, `123 4B`, `123 2E` and `123 21ST` are read the same way. A comma or a line break may stand between the street number and an ordinal, when no street type follows: `123, 21ST, TORONTO ON` (`isNumberThenOrdinal`). After a hyphen only an ordinal is the street's name (`10123 - 21ST`), because `4-123A` can be a unit and a street number. Beside a street, two numbers are something else and join the city: `100 KING ST W, 4 5B, TORONTO ON`. Real addresses written like `123 4B` or `123 2E` before the city are nearly all on a street with that number: 41 of the 47 looked up in the register by postal code. For two plain numbers (`123 100`) it was 6 of 20.

## Known limits

Each of these is what the parser does today, and a test in `AddressParserTest` or `PunctuationAtLineStartTest` whose display name starts with "Known limit" reads each example. When a limit is fixed or a new one is found, change this list and its test together.

- **Beside a box, a name with a number and ordinary words is the street,** because nothing tells it from a street written without its type: `729 STUDIO`, `241 PIZZA`.
- **Beside a box, a street with a lettered number and no type is a name.** `12B BROADWAY` above `PO BOX 100` gives no street, because `12B` reads like `3M` or `3B LAB`.
- **Beside a box, a street of four ordinary words is a name.** `123 EAGLE LAKE FIRST NATION` above `PO BOX 10` gives no street. Among real addresses, the numbered lines of four words beside a box are mostly building names.
- **A French `PLACE` written first is as sure as any street.** `2 PLACE DUPONT BUREAU 800` below `3500 BOUL DE MAPLE O` is the street. In Quebec `PLACE` written first is a street type (`123 PLACE DUPONT`), and ranking it lower lost more real streets beside a unit line than it gained.
- **Beside a box, a name that starts with a number and ends in a street-type word is the street.** `24 HOUR PET CENTRE` above `PO BOX 100` gives number 24 on HOUR PET CENTRE.
- **A street with no number, beside a name that starts with a number, goes to care-of.** `24 HOUR PET CENTRE` above `MAIN STREET` gives number 24 on HOUR PET CENTRE.
- **A street number in parentheses, after a two-part unit, after two unit words or joined to a unit with a letter** (`UNIT 4 (250) KING ST W`, `UNIT 12 B 250 KING ST W`, `UNIT PH A 250 KING ST W`, `UNIT A-250 KING ST W`) does not make the line a street line, so under `24 HOUR PET CENTRE` the line gives only its unit, or is kept as a name. A unit joined to its word is the same: `APT394 QUEEN ST` under that name gives unit 394, and QUEEN ST is lost.
- **Under a name that could be a street, a unit and street number alone on a line are not joined to the street below.** `24 HOUR PET CENTRE` above `UNIT 5-123` and `MAIN ST` gives unit `5-123` at number 24.
- **Below the first line, a name that starts with a unit gives a unit.** `SUITE 7 MANAGEMENT INC` between `JOHN SMITH` and `5-123 MAIN ST` gives unit 7 at `5-123`.
- **Beside a PO box, a rural route or general delivery, a name written exactly like a street is the street.** With no street number, `JANE LANE` above `PO BOX 100` gives street JANE LANE, and `PLACE VILLE MARIE` gives VILLE MARIE with type PLACE. Beside a line with a street number it is a name.
- **In the same place, a street written like a name goes to care-of.** A line with no street number that ends with `PLACE`, `COURT`, `SQUARE`, `PARK`, `GARDENS`, `HEIGHTS`, `CENTRE`, `MALL` or another word that ends building names is a name, so `MAPLE COURT`, `WESBROOK MALL` and `GOSLING GARDENS` with `PO BOX 100` give no street. So is a line with words after the type: `FIRST LINE NASSAGAWEYA`, `MAIN STREET OF DELHI`. Of the register's 16.4 million addresses, 11,337 (0.07%) are on streets that would be read this way if they were written with no street number above a box. With the street number, on the line or on a line of its own, they are streets.
- **With no city, a name next to the province is read as the city.** `123 MAIN ST` / `ACME WIDGETS` / `ON M5V 2Y7` gives municipality ACME WIDGETS, and `123, BROADWAY, ON M5V 2Y7` gives BROADWAY. The parser has no list of cities. A building's name or a company ending (`ACME WIDGETS LTD`) is read as a name.
- **With nothing but a city, a name that looks like a street is read as the street,** and strict parsing accepts the address, with or without a person's name above it. `24 HOUR PET CENTRE` above `TORONTO ON M5V 2Y7` gives number 24 on HOUR PET CENTRE. Of 816,655 real company, shop and health facility names, 3,296 (0.4%) are accepted this way above a city, 8,164 (1.0%) on one line with it, and 39,804 (4.9%) between a person's name and a city.
- **After a street number and a comma, a street with no comma before the city joins the city** (issue #101). `123, RUE PRINCIPALE MONTRÉAL QC H2X 1Y4` gives number 123 and municipality RUE PRINCIPALE MONTRÉAL.
- **On one line, a number alone after a street with its number joins the city, or the box that follows it** (issue #97). `100 KING ST W, 4, TORONTO ON` gives municipality 4 TORONTO, because nothing says that the 4 is a unit. `100 KING ST W, 4, PO BOX 100, TORONTO ON` gives addressee 4 PO BOX 100.
- **Beside a street with its number, punctuation and a number alone are kept as a name** (issue #97). `123 MAIN ST` above `- 4` gives addressee `- 4`. Without the hyphen the 4 would replace the 123.
- **Two numbers and a comma before a French street stay in the number and the name.** `123 4B, RUE PRINCIPALE, MONTRÉAL QC` gives number 123 and name `4B RUE PRINCIPALE`, and `1 250, RUE PRINCIPALE`, which means 1250, gives number 1 and name `250 RUE PRINCIPALE` (issue #145).
- **A hyphen, a number with a letter and a comma before the city are not read.** `10123 - 99A, EDMONTON AB` goes to the addressee whole. With a line break before the city it gives number 10123 and name `99A`.
- **A direction between commas after the street joins the city** (issue #144). `10123 99 ST, NW, EDMONTON AB` gives municipality `NW EDMONTON`.
- **Of two name lines of the same kind only the first is kept** (issue #94). Care-of holds one line. A name with a street-type word gives way to one without, so `TOWN CENTRE` and `BOB JONES`, in either order, give care-of BOB JONES. But `TOWN CENTRE` then `FIRST CANADIAN PLACE` gives TOWN CENTRE, and `ACME WIDGETS` then `BOB JONES` gives ACME WIDGETS.
- **A numbered line with no street is the street line even when its words are no street.** `123 STREET` above `MAPLE COURT` gives number 123 with name STREET, and `2200 UNIT BR` above `QUEEN AVENUE` gives street UNIT BR. The line below goes to care-of. With the number alone, or with a unit (`123`, `123 APT 4`), the line below is its street.
- **Below a person's name, a floor and a name give a unit.** `13TH FLOOR CANNABIS` is a name on the first line, but with `JOHN SMITH` above it the parser gives unit and floor 13. In real addresses the words after a floor there are a building's or a firm's name, and the floor is the unit.
- **Beside a street with no type, a company's name of ordinary words can be taken for the street.** `88 QUEEN` or `123 MAPLE PLACE` above `729 STUDIO` gives number 729 on STUDIO. With `ST`, `AVE` or `COURT` on the upper line, that line is the street.
- **Between a street number and the street on the next line, a unit in an odd form is lost.** `123-C70`, `123 SUIT 140`, `123 SECOND FLOOR` and `123-UNIT NO. 5` above `MAIN ST` give 123 MAIN ST and no unit.
- **A unit written after its number is not read as the unit.** `88 QUEEN` above `1605 APT`, or `100 KING ST W` beside `5 - SUITE 200`, gives the right street, but the line goes to the addressee or care-of.
- **Two street lines that each have a unit after the street:** the earlier line's unit stays. `100 KING ST W SUITE 500` then `88 QUEEN ST E APT 4` gives unit 500 at 88 QUEEN ST E.
