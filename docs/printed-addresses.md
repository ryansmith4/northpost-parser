# Printed addresses

How an address is put back into text: which lines it gets, and on which side of the name its street type goes. `CLAUDE.md` holds a short summary and points here.

It describes what the library does now. What changed between releases is in the release notes.

## The methods

For `TOWER B / 123 RUE PRINCIPALE O / MONTRÉAL QC H2X 1Y4`:

| Method of `AddressComponents` | Gives |
|---|---|
| `getFullStreetName()` | `RUE PRINCIPALE O` |
| `getFormattedStreetAddress()` | `123 RUE PRINCIPALE O`, with the unit in front: `5-123 RUE PRINCIPALE O` |
| `getFormattedCivicLine()` | the same, or the last delivery line when there are more |
| `getFormattedAddress()` | every line, from the addressee to the country |

`getFullStreetName()` is the only one that puts the name, the type and the direction together. The others use it.

## Which delivery lines are printed

`getFormattedAddress()` prints a line for each [delivery type](delivery-types.md), in this order whatever order they were written in:

1. the street: `123 MAIN ST`
2. the rural route: `RR 2`
3. the PO box: `PO BOX 100`
4. general delivery: `GENERAL DELIVERY`

Canada Post wants the street above the box or the route. The route stands above the box because that is how nearly all real addresses with both are written.

- **`getFormattedCivicLine()` gives only the last of these lines,** which is where the mail goes: `PO BOX 100` for `123 MAIN ST` / `PO BOX 100`.
- **A box or a route with no number has no line.** `123 MAIN ST` / `PO BOX` is printed as `123 MAIN ST`.
- **The station is not printed** (`STN A`), because no field holds it.

## Where the street type goes

French writes the type before the name (`RUE PRINCIPALE`), English after it (`MAIN ST`). Canada Post wants a French type before the name too, [unless the name is an ordinal number](https://www.canadapost-postescanada.ca/cpc/en/support/articles/addressing-guidelines/civic-address.page): `5E AVENUE`.

The fields alone do not say which side is right. Quebec writes `AVENUE`, `BOULEVARD` and `PLACE` on both. So the parser records where the address has the type, in `streetTypePosition()`, and the type is printed there:

| `streetTypePosition()` | Address | Name | Type | Printed |
|---|---|---|---|---|
| `BEFORE_NAME` | `123 RUE PRINCIPALE` | `PRINCIPALE` | `RUE` | `123 RUE PRINCIPALE` |
| `AFTER_NAME` | `123 MAIN ST` | `MAIN` | `ST` | `123 MAIN ST` |
| `IN_NAME` | `123 AVENUE P` | `AVENUE P` | `AVENUE` | `123 AVENUE P` |
| `NONE` | `123 BROADWAY` | `BROADWAY` | | `123 BROADWAY` |

- **`IN_NAME`** is for an avenue named by a letter or a short number. Its type is a word of the name, so it is not printed again. `123 ST CLAIR ST` is not one of these: the word is written twice and printed twice.
- **The type is printed as written,** also where Canada Post wants it on the other side: `123 RUE 5E` stays `123 RUE 5E`.
- **The direction goes last,** wherever it was written: `123 E MAPLE ST` is printed as `123 MAPLE ST E`.

Of 1.9 million real addresses, 1,627,085 show in their text on which side the type was written. 307,917 have it before the name and 1,319,168 after it.

## When nobody gives a position

An address made with the builder, or with the constructor that has no position, gets one from its type and name:

1. No type: `NONE`, whatever position was given.
2. A type that only French uses, such as `RUE`, `CHEMIN` or `BOUL`: before the name. If the name is an ordinal number (`5E`, `1RE`, `5 E`), after it.
3. Any other type, also one that both languages use, such as `AVENUE` or `PLACE`: after the name.

This gives the side that was written for 96% of the real addresses above. Nearly all the others are French addresses with a type English uses too (`AVENUE DU PARC`), so give the position for those: `streetTypePosition(StreetTypePosition.BEFORE_NAME)`.

The types that only French uses are listed in `AddressComponents` (`FRENCH_ONLY_STREET_TYPES`). They are the parser's French types without those that are also English. `StreetTypePositionTest` fails when the two lists do not agree.

## `normalize()` and `equals`

- **`normalize()` keeps the position.** `123 BOUL MAPLE` becomes `123 BOULEVARD MAPLE`.
- **It changes the type and the direction, not the name.** `123 AV P N` has name `AV P` and is printed as `123 AV P NORTH` in full form.
- **Two addresses that differ only in the position are not equal:** `123 AVENUE MAPLE` and `123 MAPLE AVENUE`. To match streets whatever the side, compare the name and the type.

## Known limits

- **A box or a route with no number is lost when the printed address is read again,** since it has no line. 87 of the 17,637 real addresses with more than one delivery type are like this.
- **A printed unit with a letter, when no name stands above it.** `UNIT B` / `123 MAIN ST` / `PO BOX 100` is printed with the line `B-123 MAIN ST`, which is right. When the parser reads that text again, it takes that line for a name, so the street is lost. This is how most of the 21 other real addresses with more than one delivery type come to read back with fewer. This is the test "Known limit: a printed unit with a letter and no name above it is read again as a name" in `DeliveryTypesTest`.
- **A unit in front of an avenue that is named only by a direction.** `123 AVENUE EST` with `SUITE 900` is printed as `900-123 AVENUE EST`, which is right. When the parser reads that text again, it takes it for number 900 on 123 Avenue East, by its rule for [a hyphen before a numbered street](units-and-hyphen-pairs.md#a-hyphen-written-before-a-numbered-street-endofnumberedstreet). Two of the 1.9 million real addresses are like this. This is the test "Known limit: a unit in front of an avenue named by a direction is not read again as a unit" in `StreetTypePositionTest`.
