# Delivery types

An address can say more than one way to deliver to it: a street with a PO box, for example. `deliveryTypes()` gives them all, and `addressType()` sums them up in one word. `CLAUDE.md` holds a short summary and points here.

It describes what the library does now. What changed between releases is in the release notes.

## The set and its summary

There are four delivery types: `CIVIC` (a street), `POSTAL_BOX`, `RURAL_ROUTE` and `GENERAL_DELIVERY`. The set holds them in this order, whatever the order of the lines, and cannot be changed.

| Address | `deliveryTypes()` | `addressType()` |
|---|---|---|
| `123 MAIN ST` | `CIVIC` | `CIVIC` |
| `123 MAIN ST` / `PO BOX 100` | `CIVIC`, `POSTAL_BOX` | `MIXED` |
| `123 MAIN ST` / `RR 2` | `CIVIC`, `RURAL_ROUTE` | `MIXED` |
| `PO BOX 100` / `RR 2` | `POSTAL_BOX`, `RURAL_ROUTE` | `MIXED` |
| `123 MAIN ST` / `GD STN A` | `CIVIC`, `GENERAL_DELIVERY` | `MIXED` |
| `APT 4` | | `INCOMPLETE` |

- **With a street and a box or a route, the mail goes to the box or the route.** The street says where the place is. Canada Post documents both forms, with the [street above the box](https://www.canadapost-postescanada.ca/cpc/en/support/articles/addressing-guidelines/canadian-addresses.page).
- **To find addresses with a box,** ask `deliveryTypes().contains(AddressType.POSTAL_BOX)`. Comparing `addressType()` with `POSTAL_BOX` misses those that have a street too.
- **A street number alone is a street:** `123` above `PO BOX 100` is `CIVIC` and `POSTAL_BOX`.
- **A unit, a building, a floor, a name or a site is no delivery type:** `SUITE 5` above `PO BOX 100` is `POSTAL_BOX`.

## Box and route numbers

- **A box number can contain letters:** `PO BOX B12`, `BOX 12B`, `CP B-12`, `CASE POSTALE 12-B` and `PO BOX 1B2` give the whole number. A joined alphanumeric value immediately after the box words may have up to five letters and digits, plus one internal hyphen: `PO BOX 1234-B` gives `1234-B`, and `PO BOX B-1234` gives `B-1234`. `PO BOX12` gives `12`.
- **A station's number is not the box or route number:** `PO BOX B12 STN 5` and `PO BOX B12-STN 5` give box `B12`; `PO BOX 12B-STN 5` gives `12B`. `PO BOX 5-STN A` gives `5`, `PO BOX 12-STN A` gives `12`, and `CP 12 SUCC 5` gives `12`. `PO BOX STN 5`, `PO BOX STN5`, `CP SUCC5`, `PO BOX STN-5`, `PO BOX B-STN 5`, and `RR STN 5` have no number.
- **Separate words and numeric ranges:** `PO BOX 12 B`, `PO BOX B 12`, and `PO BOX 12-34` give box `12`; `PO BOX B` has no number.
- **Names after short prefixes:** `CP B12 HOLDINGS LTD` or `PO B12 HOLDINGS LTD` gives no box number, so in an address with `PO BOX 100` on another line the box is `100`.

## A box or a route with no number

- **It counts:** `123 MAIN ST` / `PO BOX` is `CIVIC` and `POSTAL_BOX`, though `postalBoxNumber()` is empty. So does `PO BOX STN A`.
- **If it goes on with an ordinary word it can be a name,** such as `CP HOTELS` or `RR SMITH`. Then it counts only when the address has no other delivery line (`noteLineWithoutNumber`).

Strict parsing needs something to send mail to, so `PO BOX` alone is refused. `GD STN A` / `PO BOX` is accepted, in either order.

## In an address you make yourself

The builder and the constructors work the set out:

1. Each filled field gives its type: a street number or name, a box, a route.
2. What you give is added to that: the set from `deliveryTypes(...)`, or else the type from `addressType(...)`. General delivery has no field, so it has to be given.
3. `addressType()` is always the summary of the result.

| Given | `deliveryTypes()` | `addressType()` |
|---|---|---|
| a street, no type | `CIVIC` | `CIVIC` |
| a street and a box, type `POSTAL_BOX` | `CIVIC`, `POSTAL_BOX` | `MIXED` |
| a street, type `GENERAL_DELIVERY` | `CIVIC`, `GENERAL_DELIVERY` | `MIXED` |
| a street, type `MIXED` | `CIVIC` | `CIVIC` |

`MIXED` and `INCOMPLETE` are not delivery types. In a set they are refused with an `IllegalArgumentException`.

Two addresses that differ only in the set are not equal.

## How often

Of 1,891,805 real addresses, each part on its own line, 17,637 (0.9%) have more than one type:

| Address has | Real addresses |
|---|---:|
| a street and a box | 13,638 |
| a street and a route | 3,453 |
| a box and a route | 485 |
| a street and general delivery | 33 |
| a box and general delivery | 24 |
| a street, a box and a route | 3 |
| a route and general delivery | 1 |

Of the 21,804 with a box, 13,641 have a street too.

## Known limits

Each is a test whose display name starts with "Known limit", in `DeliveryTypesTest` or `AddressParserTest`.

- **A name that starts like a box or a route and holds a number** is read as one: `CP HOTELS 2000` above `123 MAIN ST` gives box 2000, and so `MIXED`. Of 816,655 real names, 104 start like `CP HOTELS` and none of them has a number after it.
- **A name read as a street beside a box** makes the address `MIXED` as well: `JANE LANE` between `JOHN SMITH` and `PO BOX 100`. See [which-line-is-the-street.md](which-line-is-the-street.md#known-limits).
- **A name that starts like general delivery,** below a street with no type or no number, makes it `MIXED`: `GD HOLDINGS LTD` below `2200 KINGSWAY`.
