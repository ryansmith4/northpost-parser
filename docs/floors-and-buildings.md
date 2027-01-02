# Floors and buildings

How the parser reads a floor and a building, which have fields of their own (`floor`, `building`). `CLAUDE.md` holds a short summary and points here. Units and pairs of numbers are in [units-and-hyphen-pairs.md](units-and-hyphen-pairs.md).

It describes what the parser does now. What changed between releases is in the release notes.

## The rules in short

These are the repository owner's rulings.

1. A building is never the unit, in English or French. `building` keeps the words as written: `TOWER B`, `SOUTH TOWER`, `TOUR DES PINS`.
2. `floor` keeps the number or the word, without `FLOOR` or `LEVEL`: `12TH FLOOR` gives 12, `SECOND FLOOR` gives 2, `MAIN FLOOR` gives MAIN.
3. When the address gives no other unit, the floor is the unit as well. With `SUITE 5, 12TH FLOOR` the unit is 5 and the floor 12.
4. Neither changes how two numbers with a hyphen are read. `5-123 MAIN ST` is unit 5 at 123, with or without `12TH FLOOR` or `TOWER B`.
5. A floor is never guessed from the unit: `SUITE 1200` gives no floor.
6. `DEPT 5` is neither a unit nor a building. It is a name, and comes after the other names of the address: the first of them is the addressee.

## How it works (`takeFloorsAndBuildings`)

Before any line gets its role, the floors and buildings are taken off the lines and kept. The rest of the address is then read as if they had not been written, by the same rules as any other address. So a floor or building cannot become the street, a name or part of the city.

They are looked for in each line and in each part between commas, in every place but the city line's city. A floor or building may be:

- the whole line or part: `12TH FLOOR`, `TOWER B, 12TH FLOOR`, `(TOWER B)`;
- beside a unit: `SUITE 5 12TH FLOOR`, `RM 204 SCIENCE BLDG`, `BUILDING 2 - UNIT 5`, `SUITE 900 - LARKSPUR TOWER`, `LARKSPUR TOWER SUITE 900`, `LOWER LEVEL UNIT 5`;
- after a name, for a floor (`takeAfterName`): `LARKSPUR HALL 5TH FLOOR`, `LARKSPUR HALL - 5TH FLOOR SUITE 510`, `LARKSPUR TOWER 9TH FLOOR`. The name stays a name, or goes to `building` when it is a building's. `HALL 5 TOWER B` stays a name;
- in front of a street number or a box: `12TH FLOOR 123 MAIN ST`, `BUILDING 7 PO BOX 100`, `MAPLE TOWER PO BOX 100`;
- after the street: `123 MAIN ST 12TH FLOOR`, `123 MAIN ST SOUTH TOWER`.

Of two floors the first is kept. Two different buildings are both kept, with a comma between them: `BUILDING 7, TOWER B`.

A number that is left alone when they are taken off is the unit when another part gives the street with its number: `2ND FLOOR, 111` and `111 2ND FLOOR` beside `123 MAIN ST` give unit 111, and `407A - TOWER 1` gives unit 407A. When no part does, or when a street with no number comes next on the line, it is the street number: `123` / `2ND FLOOR` / `MAIN ST`, and `100, 9TH FLOOR, KING ST W` above `1 LARKSPUR PLACE`. The same goes for two numbers with a hyphen (`TOWER 1, 9-050` gives unit 9-050) and for a number after the street's building (`100 KING ST W TOWER B 501`, `100 KING ST W EAST TOWER, #501`). A unit with a unit word is kept before such a number.

What is left of a line may be a unit and then a box: `SUITE 700, LARKSPUR TOWER, BOX 100`. Each is then read as if it were on its own line. So is what follows a street and its floor or building: `100 KING ST W, 5TH FLOOR, BOX 100` gives the street and box 100, and in `100 KING ST W, 5TH FLOOR, ACME WIDGETS` the last part is a name. A direction there still belongs to the street (`100 KING ST, 5TH FLOOR, WEST`).

## Floors

### In digits

`12TH FLOOR`, `FLOOR 12`, `FLR 2`, `2E ÉTAGE`, `ÉTAGE 2`, and in one word `2NDFLOOR`, `2FLR`, `2ETAGE`. The ending of an ordinal may stand apart from its number straight before a floor word: `12 TH FLOOR`, `2 IEME ETAGE`. `2È ÉTAGE`, a common misspelling, is read as `2E ÉTAGE`, and `4TH FLOOR- 123 MAIN ST` like `4TH FLOOR - 123 MAIN ST`. A street is not touched: `10123 4 TH AVE`.

### In words (`floorInWords`)

These count only as a whole line or a whole part between commas, because the same words start names (`FIRST FLOOR CAFE`):

- `FIRST` to `TWENTIETH` and `PREMIER` to `VINGTIÈME` with a floor word or `LEVEL` give the number;
- `MAIN`, `GROUND`, `LOWER`, `UPPER` and `TOP` with `FLOOR` or `LEVEL`, and `CONCOURSE LEVEL` and `LOBBY LEVEL`, give the word;
- `LEVEL 2` and `NIVEAU 2` give the number;
- `BASEMENT`, `BSMT`, `MEZZANINE`, `REZ-DE-CHAUSSÉE`, `RDC` and `SOUS-SOL` stand alone. In parentheses after a name, `(RDC)` is the name's initials.

`UPPER`, `LOWER`, `MAIN` and `REAR` alone are left out (issue #98), and so is `HIGH LEVEL`, which is a name. In `APT BSMT` the word is the unit and there is no floor. The register also has apartments called `FLR` and `BLDG`: in `APT FLR 10746 99 AVE NW` the number is the street's, since no building has 100 floors.

## Buildings

The words are `TOWER`, `TWR`, `BUILDING`, `BLDG`, `TOUR` and `ÉDIFICE`. `IMMEUBLE` is left out. A building is:

- **a word and a value:** `TOWER B`, `BLDG 4B`, `BUILDING K-12`, `ÉDIFICE 2`, `TOWER ONE`, `TOWER II`;
- **a word and a side,** before or after it, in English or French, in full or as a letter: `SOUTH TOWER`, `TOWER N`, `TOUR EST`;
- **a line or part that ends in an English building word:** `LARKSPUR TOWER`, `SMITH & JONES TOWER`, `1900 LARKSPUR TOWER` when another line or part is the street (`1900 LARKSPUR TOWER, 100 KING ST W`). The number stays in the building's name, but `500 NORTH TOWER` is unit 500;
- **a line or part that starts with `TOUR` or `ÉDIFICE`:** `TOUR DES PINS`, `ÉDIFICE LAFONTAINE`. Outside Quebec `TOUR` needs a French linking word after it, since `TOUR OPERATORS GUILD` is a name. A street number may follow: `TOUR MAPLE 123 AVENUE DES PINS`;
- **a name, a building word and a value:** `LARKSPUR CENTRE TOWER B`, kept whole. A name that reads like a street is kept too when another part gives the street with its number: `LARKSPUR WHARF TOWER 1` beside `100 KING ST W`. When none does, the name is the street: `100, KING ST TOWER 1` is TOWER 1 on KING ST.

A building's name with no such word, such as `FIRST CANADIAN PLACE` or `MAPLE COURT`, is a name and goes to the addressee or care-of. So is a line with a company's ending (`LARKSPUR TOWER INC`, `BUILDING 7 MANAGEMENT INC`) and a person with a title or `C/O` (`MR JOHN TOWER`).

Streets named with these words keep them: `TOWER RD`, `SOUTH TOWER RD`, `CH DE LA TOUR`.

### A building and numbers with a hyphen

- `BUILDING 7-201`, with three digits or more after the hyphen, is unit 201 in BUILDING 7, on a line of its own or after the street. `BUILDING 3-12` and `BUILDING K-12` stay whole.
- `BUILDING 5-123 MAIN ST` is BUILDING 5 at number 123.
- `TOUR 2-100 RUE PRINCIPALE` is TOUR 2 at number 100.

### A side after the street

`123 MAIN ST SOUTH TOWER` gives building SOUTH TOWER and a street with no direction. When the building has a value of its own, the side stays the street's: `123 MAIN ST WEST TOWER B` is TOWER B on MAIN ST West. So does a letter: `123 MAIN ST W TOWER 2`.

## Where a floor or building still counts for the rest

- **A pair that goes down before a street type.** `123 - 8 LANE` with `12TH FLOOR` is number 123 on 8 LANE: a floor or a building shows that the address names its unit or building with a word, so 123 is not one. It never makes a pair a range. The rule for pairs is in [units-and-hyphen-pairs.md](units-and-hyphen-pairs.md#3-a-unit-word-anywhere-in-the-address).
- **A street with no number below it.** `MAIN ST` alone above the city is a name, because the first line of an address usually is one. Below `LARKSPUR BUILDING` or `2ND FLOOR` it is the street, when it reads like one (`MAIN ST`, `HIGHWAY 7`, not `LARKSPUR PLACE`) and no other line is.
- **Two lines with a number and no street type.** The lower one is the street, but not when a floor stood after it and none after the other: `729 STUDIO` above `100 BROADWAY, 5TH FLOOR` gives 729 on STUDIO. A building, a floor in front of the number, or a street type changes nothing.
- **A company's sign.** `2ND FLOOR 123 KING & QUEEN` beside a box is a street, as it is after a suite.

## How often

Of 1,891,805 real addresses, each part on its own line, 17,953 give a floor and 6,285 a building. In 16,786 of the 17,953 the floor is the unit as well. About 1,700 floors are in words, and about 4,200 buildings are known by a name or a side only.

A script that looks for the words in the address text found a floor in digits in 15,863 addresses, and the parser gives that floor in 15,735. It found a building with a number or letter in 1,937, and the parser gives it in 1,868.

## Known limits

Each of these is what the parser does today, and a test in `FloorAndBuildingTest` or `UnitAfterNameTest` whose display name starts with "Known limit" reads each example. When a limit is fixed or a new one is found, change this list and its test together.

- **A floor in words that is not a line or a part of its own is not read.** `123 MAIN ST SECOND FLOOR` leaves the words in the street's name, `SUITE 5 MAIN FLOOR` gives unit 5 and no floor, and `MAIN FLOOR - 123 MAIN ST` goes to the addressee whole. In the real addresses 31 write such a floor straight after the street, 18 after a unit and 12 before the street number.
- **A floor with other words after it.** After the street the words stay in its name (`123 MAIN ST 2ND FLOOR REAR`), and after a unit the floor is lost (`APT 5 3RD FLOOR REAR`).
- **A floor in words after a name** stays with the name: `LARKSPUR HALL MAIN FLOOR`. With a comma it is read. So does a floor with a number on both sides (`LARKSPUR TOWER 9TH FLOOR 2040`).
- **A number after the street with no unit word, and a floor on another line.** The number stays in the street's name, as it does with no floor (issue #97): `123 MAIN ST, 130` above `2ND FLOOR`.
- **A unit word joined to its unit by a hyphen** is not read, and is lost beside a floor: `11TH FLOOR SUITE-1100` gives unit and floor 11.
- **A floor's number with a letter, or a mistyped ending,** is not read: `5B FLOOR`, `1RST FLOOR`. On a line of its own it goes to the addressee, or to care-of when there is a name, and after the street it stays in the street's name. 39 real addresses write a floor this way.
- **Two floors** are a name, and the address gets no floor: `10TH AND 11TH FLOORS`, `2ND, 3RD FLOOR`.
- **A building's name and then the street on one line** are a name, and the street is lost: `LARKSPUR TOWER 123 MAIN ST`. With a comma, or after `TOUR` or `ÉDIFICE`, both are read.
- **A side and `TOWER` after a street with no type** stay in the street's name: `123 LARKSPUR SOUTH TOWER`. With a comma, or a value (`123 LARKSPUR TOWER B`), the building is read.
- **A person or a firm whose name ends in a building word** is a building: `JOHN TOWER`.
- **A street with no type that ends in a building word loses it when a value follows:** `123 CLOCK TOWER 2` gives TOWER 2 on CLOCK, and `123 TOURNAMENT TOUR 4` gives TOUR 4 on TOURNAMENT.
- **A French building's name with a number in it** is a name: `TOUR DES PINS 2`.
- **A floor or a building after a comma and a hyphen, on one line with the city,** joins the municipality: `123 MAIN ST, - TOWER B, TORONTO ON`. On a line of its own, `- TOWER B` is read.
- **A unit and a box on one line, in an address with no floor and no building.** `SUITE 200 PO BOX 100` gives number 200 on PO BOX 100, and with a street in the address the unit is read and the box is lost. When the address gives a floor or a building, both are read: `TOWER B` above `SUITE 200 PO BOX 100` is unit 200 and box 100.
