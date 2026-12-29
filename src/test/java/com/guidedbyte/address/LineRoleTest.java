package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.guidedbyte.address.model.AddressComponents.AddressType;
import com.guidedbyte.address.service.AddressParserService;
import com.guidedbyte.address.service.AddressParserService.ParsingStrategy;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rules that decide which line is the street, a name or a unit, at their edges: most rows have a near twin that is
 * read the other way. The rules are in {@code docs/which-line-is-the-street.md}. The addresses are invented, and a
 * person wrote the expected values.
 *
 * <p>A row is the address, with {@code /} between its lines, and then the addressee, the care-of line, the unit, the
 * street's number, name, type and direction, and in the last test the city. A row may end with the floor and the
 * building as well. Every field a row lists is compared, so an empty one must be empty. A question mark means the field
 * is not checked, because the parser does not read it right yet.
 */
@DisplayName("Which Line Is The Street")
class LineRoleTest {

    private final AddressParserService parser = new AddressParserService();

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                // A name that starts with a number, beside a box, a route or general delivery
                "24HR FITNESS / PO BOX 100 / TORONTO ON M5V 2Y7 | 24HR FITNESS | | | | | |",
                "1ST CHOICE AUTO CENTRE / PO BOX 100 / TORONTO ON M5V 2Y7 | 1ST CHOICE AUTO CENTRE | | | | | |",
                "777 PIZZA & DONAIR, ACME / PO BOX 100 / TORONTO ON M5V 2Y7 | 777 PIZZA & DONAIR , ACME | | | | | |",
                "2 4 1 PIZZA / PO BOX 100 / TORONTO ON M5V 2Y7 | 2 4 1 PIZZA | | | | | |",
                "JOHN SMITH / 4 PARK SERVICES / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | 4 PARK SERVICES | | | | |",
                "JOHN SMITH / 4 SEASONS SERVICES 2000 / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | 4 SEASONS SERVICES 2000 | | | | |",
                "7-ELEVEN, GD, TORONTO ON M5V 2Y7 | 7-ELEVEN | | | | | |",
                // A street there, though a sign of a name is close
                "JOHN SMITH / 123 MAIN STREET, SMITH & JONES 2 / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | MAIN STREET SMITH & JONES 2 | |",
                "JOHN SMITH / 1234 ONTARIO E / CP 123 / MONTREAL QC H2L 1A1 | JOHN SMITH | | | 1234 | ONTARIO | | E",
                "JOHN SMITH / 1234 ONTARIO / CP 123 / MONTREAL QC H2L 1A1 | JOHN SMITH | 1234 ONTARIO | | | | |",
                "3D PRINT ILE OUEST / CP 285 / QUEBEC QC G2N 1X5 | 3D PRINT ILE OUEST | | | | | |",
                "JOHN SMITH / 88 F & G / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 88 | F & G | |",
                "JOHN SMITH / 123 KING & 5TH / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | KING & 5TH | |",
                "JOHN SMITH / 88 -QUEEN / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 88 | QUEEN | |",
                "JOHN SMITH / 88- QUEEN / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 88 | QUEEN | |",
                "JOHN SMITH / 88,QUEEN / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 88 | QUEEN | |",
                "JOHN SMITH / 123CHEMIN DU LAC / PO BOX 100 / MONTRÉAL QC H3B 1A1 | JOHN SMITH | | | 123CHEMIN | DU LAC | |",
                "JOHN SMITH / 123 BLVD DU QUEBEC / PO BOX 100 / MONTRÉAL QC H3B 1A1 | JOHN SMITH | | | 123 | BLVD DU QUEBEC | |",
                "JOHN SMITH / 123 NOTRE DAME DE LOURDES / PO BOX 100 / MONTRÉAL QC H3B 1A1 | JOHN SMITH | | | 123 | NOTRE DAME DE LOURDES | |",
                "JOHN SMITH / 123 CANADA PLACE / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | CANADA | PLACE |",
                "JOHN SMITH / 100 ONTARIO 5 / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 100 | ONTARIO 5 | |",
                "JOHN SMITH / 123 C.T. / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | C.T. | |",
                "JOHN SMITH / 2ND FLOOR 123 KING & QUEEN / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | 2 | 123 | KING & QUEEN | |",
                "JOHN SMITH / 49 HIDDEN RIVER ONE NW / PO BOX 100 / EDMONTON AB T2P 1J9 | JOHN SMITH | | | 49 | HIDDEN RIVER ONE | | NW",
                "JOHN SMITH / 123 LOT 4 MAPLE / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | LOT 4 MAPLE | |",
                "JOHN SMITH / 123 4 BIG MAPLE / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | 4 BIG MAPLE | |",
                "JOHN SMITH / 113ST NW / PO BOX 100 / EDMONTON AB T2P 1J9 | JOHN SMITH | | | 113 | ST | | NW",
                "JOHN SMITH / 22ND NW / PO BOX 100 / EDMONTON AB T2P 1J9 | JOHN SMITH | | | 22ND | NW | |",
                "JOHN SMITH / 123 5 6 ROOM / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | 5 6 ROOM | |",
                "JOHN SMITH / 5TH LINE MILTON / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 5TH | ? | ? |",
                "JOHN SMITH / 46AVE / PO BOX 100 / CALGARY AB T6L 3B7 | JOHN SMITH | | | 46 | AVE | |",
                "JOHN SMITH / 46BLVD / PO BOX 100 / CALGARY AB T6L 3B7 | JOHN SMITH | | | 46BLVD | | |",
                "JOHN SMITH / 3M / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 3M | | |",
                "JOHN SMITH / CP HOTELS / 3M CANADA / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 3M | CANADA | |",
                "KINGSWAY / PARKWAY / PO BOX 100 / TORONTO ON M5V 2Y7 | KINGSWAY | | | | PARKWAY | |",
                "JOHN SMITH / TOWER HILL RD / PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | | TOWER HILL | RD |",
                "TOWER HILL RD / GD / TORONTO ON M5V 2Y7 | | | | | TOWER HILL | RD |",
                // A company named by its number, and streets that look like one
                "7 LTD / MAIN ST / ON M5V 2Y7 | 7 LTD | | | | MAIN | ST |",
                "12345 CANADA / TORONTO ON M5V 2Y7 | 12345 CANADA | | | | | |",
                "1234567 ONTARIO / TORONTO ON M5V 2Y7 | 1234567 ONTARIO | | | | | |",
                "1234567 CANADA CENTRE / TORONTO ON M5V 2Y7 | 1234567 CANADA CENTRE | | | | | |",
                "123 ACME UNIT 4 INC / TORONTO ON M5V 2Y7 | 123 ACME UNIT 4 INC | | | | | |",
                "JOHN SMITH / 1234567 ONTARIO LTD SUITE 4 / 123 MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | 1234567 ONTARIO LTD | 4 | 123 | MAIN | ST |",
                "12345 MAPLE / TORONTO ON M5V 2Y7 | | | | 12345 | MAPLE | |",
                "1234 CANADA / TORONTO ON M5V 2Y7 | | | | 1234 | CANADA | |",
                "123456 MAPLE / TORONTO ON M5V 2Y7 | | | | 123456 | MAPLE | |",
                "123456 ONTARIO ST / TORONTO ON M5V 2Y7 | | | | 123456 | ONTARIO | ST |",
                "1234 RUE QUEBEC / MONTRÉAL QC H3B 1A1 | | | | 1234 | QUEBEC | RUE |",
                "5-1234 QUEBEC / MONTRÉAL QC H3B 1A1 | | | 5 | 1234 | QUEBEC | |",
                "JOHN SMITH / 282143 / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 282143 | | |",
                // A name that starts with a unit word, and units with more after them
                "SUITE Y INC / 729 STUDIO / TORONTO ON M5V 2Y7 | SUITE Y INC | | | 729 | STUDIO | |",
                "UNIT A4 SERVICES INC / 729 STUDIO / TORONTO ON M5V 2Y7 | UNIT A4 SERVICES INC | | | 729 | STUDIO | |",
                "PH 7 SALON / 729 STUDIO / TORONTO ON M5V 2Y7 | PH 7 SALON | | | 729 | STUDIO | |",
                "PH 7 SALON / TORONTO ON M5V 2Y7 | | | | 7 | SALON | |",
                "10 4 TOWING / GD / TORONTO ON M5V 2Y7 | | | | 10 | 4 TOWING | |",
                "APT 4 ST CLAIR / 123 MAIN ST / TORONTO ON M5V 2Y7 | | | 4 | 123 | MAIN | ST |",
                "APT 4 CARRIAGE HOUSE / MAIN ST / ON M5V 2Y7 | | | 4 | | MAIN | ST |",
                "APT 3 BSMT / 123 MAIN ST / TORONTO ON M5V 2Y7 | | | 3 | 123 | MAIN | ST |",
                "2ND FLOOR VIEW PRODUCTIONS INC / TORONTO ON M5V 2Y7 | | | 2 | | | |",
                "123 STUDIO / 15TH FLOOR TOWER EAST / TORONTO ON M5V 2Y7 | | | 15 | 123 | STUDIO | |",
                "2 COMPLEX DESJARDINS / 15TH FLOOR TOWER EAST / MONTRÉAL QC H3B 1A1 | | | 15 | 2 | COMPLEX DESJARDINS | |",
                "APT 12 5TH AVE / 729 STUDIO / TORONTO ON M5V 2Y7 | | | 12 | 729 | STUDIO | |",
                "PH01-2511 STUDIO / 729 STUDIO / TORONTO ON M5V 2Y7 | | | PH01-2511 | 729 | STUDIO | |",
                "25FLOOR / 123 MAIN ST / TORONTO ON M5V 2Y7 | | | 25 | 123 | MAIN | ST |",
                "APT B HALL / 123 MAIN ST / TORONTO ON M5V 2Y7 | | | B | 123 | MAIN | ST |",
                "RM & ACME WIDGETS / PO BOX 100 / TORONTO ON M5V 2Y7 | RM & ACME WIDGETS | | | | | |",
                "123 MAIN ST SUITE 4 INC / TORONTO ON M5V 2Y7 | | | ? | 123 | MAIN | ST |"
            })
    @DisplayName("A name or a street")
    void shouldTellNamesFromStreets(String row) {
        assertRow(row);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                // Two lines that can be the street
                "JOHN SMITH / HIGHWAY 7 / (123) MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | HIGHWAY 7 | | 123 | MAIN | ST |",
                "(123) STUDIO / 88 QUEEN / TORONTO ON M5V 2Y7 | ( 123 ) STUDIO | | | 88 | QUEEN | |",
                "102 AVE / 729 STUDIO / TORONTO ON M5V 2Y7 | 729 STUDIO | | | 102 | AVE | |",
                "102 AVE / 2ND FLOOR 100 KING ST W / TORONTO ON M5V 2Y7 | 102 AVE | | 2 | 100 | KING | ST | W",
                "729 STUDIO / JANE LANE / TORONTO ON M5V 2Y7 | JANE LANE | | | 729 | STUDIO | |",
                "MAIN ST / TORONTO ON M5V 2Y7 | MAIN ST | | | | | |",
                "MAIN ST / 8X8 / TORONTO ON M5V 2Y7 | MAIN ST | | | 8X8 | | |",
                "123 HAVEN / 123 HAVEN RD / HAVEN RD / TORONTO ON M5V 2Y7 | 123 HAVEN | HAVEN RD | | 123 | HAVEN | RD |",
                "2ND FLOOR APT 4 123 MAIN ST / MAIN ST / TORONTO ON M5V 2Y7 | MAIN ST | | 4 | 123 | MAIN | ST |",
                "123 CANADA / HAVEN RD / MAPLE COURT / TORONTO ON M5V 2Y7 | 123 CANADA | MAPLE COURT | | | HAVEN | RD |",
                "TOWER HILL RD / MAIN ST / ON M5V 2Y7 | MAIN ST | | | | TOWER HILL | RD |",
                "123 / TOWER MAPLE COURT / TORONTO ON M5V 2Y7 | | | | 123 | TOWER MAPLE | COURT |",
                // A word that mostly ends building names loses to any other line that can be the street, above or below
                // it
                "1900 MAPLE CTR. / 123 BROADWAY / VANCOUVER BC V6B 1A1 | 1900 MAPLE CTR. | | | 123 | BROADWAY | |",
                "123 BROADWAY / 1900 MAPLE CTR / VANCOUVER BC V6B 1A1 | 1900 MAPLE CTR | | | 123 | BROADWAY | |",
                "123 BROADWAY / 1900 MAPLE CTR SUITE 4 / VANCOUVER BC V6B 1A1 | ? | | ? | 123 | BROADWAY | |",
                "123 BROADWAY / 1900 MAPLE PLAZA / VANCOUVER BC V6B 1A1 | 1900 MAPLE PLAZA | | | 123 | BROADWAY | |",
                "123 BROADWAY / 1900 MAPLE TOWER / VANCOUVER BC V6B 1A1 | | | | 123 | BROADWAY | | | VANCOUVER | | 1900 MAPLE TOWER",
                "100 KING ST W / 1900 MAPLE CTR / TORONTO ON M5V 2Y7 | 1900 MAPLE CTR | | | 100 | KING | ST | W",
                "1900 MAPLE CTR / TORONTO ON M5V 2Y7 | | | | 1900 | MAPLE | CTR |",
                "1900 MAPLE CTR / 123 HAVEN PLAZA / TORONTO ON M5V 2Y7 | 1900 MAPLE CTR | | | 123 | HAVEN | PLAZA |",
                "123 CENTRE / 88 QUEEN / TORONTO ON M5V 2Y7 | 123 CENTRE | | | 88 | QUEEN | |",
                "88 QUEEN / 123 CENTRE / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 123 | CENTRE | |",
                // COURT mostly ends street names, PLACE says little and the later line wins
                "123 MAPLE COURT / 729 STUDIO / TORONTO ON M5V 2Y7 | 729 STUDIO | | | 123 | MAPLE | COURT |",
                "123 MAPLE PLACE / 88 QUEEN / TORONTO ON M5V 2Y7 | 123 MAPLE PLACE | | | 88 | QUEEN | |",
                "88 QUEEN / 123 MAPLE PLACE / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 123 | MAPLE | PLACE |",
                "1900 HAVEN CTR / 123 MAPLE PLACE / TORONTO ON M5V 2Y7 | 1900 HAVEN CTR | | | 123 | MAPLE | PLACE |",
                "123 MAPLE COURT / 88 HAVEN PLACE / TORONTO ON M5V 2Y7 | 88 HAVEN PLACE | | | 123 | MAPLE | COURT |",
                "UNIT 4 123 MAPLE PLACE / 88 QUEEN / TORONTO ON M5V 2Y7 | 88 QUEEN | | 4 | 123 | MAPLE | PLACE |",
                // A number and then a unit, a floor or a box is no street
                "88 QUEEN / 1605 APT / TORONTO ON M5V 2Y7 | 1605 APT | | | 88 | QUEEN | |",
                "88 QUEEN / 101 D / TORONTO ON M5V 2Y7 | 101 D | | | 88 | QUEEN | |",
                "88 QUEEN / 3000 P.O. 15 / TORONTO ON M5V 2Y7 | 3000 P.O. 15 | | | 88 | QUEEN | |",
                "123 SAINT-JEAN / 4 IEME ETAGE / MONTRÉAL QC H3B 1A1 | | | 4 | 123 | SAINT-JEAN | | | MONTRÉAL | 4 |",
                "100 KING ST W / 5 - SUITE 200 / TORONTO ON M5V 2Y7 | 5 - SUITE 200 | | ? | 100 | KING | ST | W",
                "100 KING ST W / 314-UNIT 90 / TORONTO ON M5V 2Y7 | ? | | ? | 100 | KING | ST | W",
                "100 KING ST W / 5 SUITE 200 / TORONTO ON M5V 2Y7 | ? | | ? | 100 | KING | ST | W",
                "100 KING ST W / 5 - 16TH FLOOR / TORONTO ON M5V 2Y7 | ? | | ? | 100 | KING | ST | W",
                "585 DRIVE / 123 BROADWAY / TORONTO ON M5V 2Y7 | 585 DRIVE | | | 123 | BROADWAY | |",
                "123 ESPLANADE / 88 QUEEN / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 123 | ESPLANADE | |",
                "123 BROADWAY / 585 DRIVE / TORONTO ON M5V 2Y7 | 123 BROADWAY | | | 585 | DRIVE | |",
                "123 BROADWAY / 112 STREET NW / TORONTO ON M5V 2Y7 | 123 BROADWAY | | | 112 | STREET | ? | NW",
                "112 STREET NW / 123 BROADWAY / TORONTO ON M5V 2Y7 | 123 BROADWAY | | | 112 | STREET | ? | NW",
                "199 ST. INDUSTRIAL / 123 MAPLE PLACE / TORONTO ON M5V 2Y7 | 199 ST. INDUSTRIAL | | | 123 | MAPLE | PLACE |",
                "UNIT 4 2200 OLD MILL / 88 QUEEN / TORONTO ON M5V 2Y7 | 88 QUEEN | | 4 | 2200 | OLD MILL | |",
                "199 ST CLAIR COURT / 88 QUEEN / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 199 | ST CLAIR | COURT |",
                "123 OLD DUKE AND MAPLE ST W / 88 QUEEN / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 123 | OLD DUKE AND MAPLE | ST | W",
                "26 RUE MAPLE & 5E / 88 QUEEN / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 26 | MAPLE & 5E | RUE |",
                "28 ST / 729 STUDIO / TORONTO ON M5V 2Y7 | 729 STUDIO | | | 28 | ST | |",
                "28 ST NW / 729 STUDIO / TORONTO ON M5V 2Y7 | 729 STUDIO | | | 28 | ST | ? | NW",
                "199 ST CLAIR AVE / 123 MAPLE PLACE / TORONTO ON M5V 2Y7 | 123 MAPLE PLACE | | | 199 | ST CLAIR | AVE |",
                "26 AVE BAKERY AND CAFE / 123 MAPLE PLACE / TORONTO ON M5V 2Y7 | 26 AVE BAKERY AND CAFE | | | 123 | MAPLE | PLACE |",
                "26 AVE BAKERY & CAFE / 123 BROADWAY / TORONTO ON M5V 2Y7 | 26 AVE BAKERY & CAFE | | | 123 | BROADWAY | |",
                "26 AVE DUKE AND MAPLE ST / 123 BROADWAY / TORONTO ON M5V 2Y7 | 123 BROADWAY | | | 26 | ? | ? |",
                "123 MAPLE STREET, DUKE & HAVEN TOWER / PO BOX 100 / TORONTO ON M5V 2Y7 | ? | | | 123 | ? | ? |",
                "88 QUEEN / 12 WEST MAIN FLOOR / TORONTO ON M5V 2Y7 | 12 WEST MAIN FLOOR | | | 88 | QUEEN | |",
                "88 QUEEN / 3 RD FLOOR / TORONTO ON M5V 2Y7 | | | 3 | 88 | QUEEN | | | TORONTO | 3 |",
                "1900 MAPLE CTR / 4 IEME ETAGE / MONTRÉAL QC H3B 1A1 | | | 4 | 1900 | MAPLE | CTR | | MONTRÉAL | 4 |",
                "123 MAPLE PLACE / 88 QUEEN ST W, 21 ST FLOOR / TORONTO ON M5V 2Y7 | 123 MAPLE PLACE | | 21 | 88 | QUEEN | ST | W | TORONTO | 21 |",
                "88 QUEEN / 1 TOWER MAPLE / TORONTO ON M5V 2Y7 | 88 QUEEN | | | 1 | TOWER MAPLE | |",
                // The words of a street that start later on the line
                "123 5 LINE / 24 HOUR PET CENTRE / TORONTO ON M5V 2Y7 | 24 HOUR PET CENTRE | | | 123 | 5 | LINE |",
                "123 1/2 RUE PRINCIPALE / 24 HOUR PET CENTRE / MONTRÉAL QC H3B 1A1 | 24 HOUR PET CENTRE | | | 123 1/2 | PRINCIPALE | RUE |",
                "123 1/2 RUE PRINCIPALE / 88 MAPLE COURT / MONTRÉAL QC H3B 1A1 | 88 MAPLE COURT | | | 123 1/2 | PRINCIPALE | RUE |",
                // A letter in front of the street number
                "11580 HIGHWAY 7 / N 123 MAIN ST / TORONTO ON M5V 2Y7 | N 123 MAIN ST | | | 11580 | HIGHWAY 7 | |",
                "100 KING ST W / N 123 MAIN ST / TORONTO ON M5V 2Y7 | N 123 MAIN ST | | | 100 | KING | ST | W",
                "N 123 MAIN ST / 729 STUDIO / TORONTO ON M5V 2Y7 | N 123 MAIN ST | | | 729 | STUDIO | |",
                "N 123 MAIN ST / UNIT 4 2200 KINGSWAY / TORONTO ON M5V 2Y7 | N 123 MAIN ST | | 4 | 2200 | KINGSWAY | |",
                // A street number, and its street on the next line
                "JOHN SMITH / 123 / MAIN ST / ON M5V 2Y7 | JOHN SMITH | | | 123 | MAIN | ST |",
                "JOHN SMITH / 123 / ACME WIDGETS / TORONTO ON M5V 2Y7 | JOHN SMITH | ACME WIDGETS | | 123 | | |",
                "JOHN SMITH / 123 / MAIN ST APT 4 / TORONTO ON M5V 2Y7 | JOHN SMITH | | 4 | 123 | MAIN | ST |",
                "JOHN SMITH / 123 UNIT 4 / MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | | 4 | 123 | MAIN | ST |",
                "123 / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "APT 4 / 123 / MAIN ST / TORONTO ON M5V 2Y7 | | | 4 | 123 | MAIN | ST |",
                "4-123 / RUE PRINCIPALE / MONTRÉAL QC H3B 1A1 | | | 4 | 123 | PRINCIPALE | RUE |",
                "UNIT B,123 / MAIN ST / TORONTO ON M5V 2Y7 | | | B | 123 | MAIN | ST |",
                "JOHN SMITH / UNIT 5, 123 / MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | | 5 | 123 | MAIN | ST |",
                "2ND FLOOR 4-123 / MAIN ST / TORONTO ON M5V 2Y7 | | | 4 | 123 | MAIN | ST | | TORONTO | 2 |",
                "UNIT B 123 / MAIN ST / TORONTO ON M5V 2Y7 | | | B | 123 | MAIN | ST |",
                "APT 4 123 / MAIN ST / TORONTO ON M5V 2Y7 | | | 4 | 123 | MAIN | ST |",
                "UNIT 5, 123 / MAIN ST APT 6 / TORONTO ON M5V 2Y7 | | | ? | 123 | MAIN | ST |",
                "UNIT 4, MAPLE / MAIN ST / TORONTO ON M5V 2Y7 | | | 4 | | MAIN | ST |",
                "123 . / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123 A / SMITH BAKERY / MAIN ST / TORONTO ON M5V 2Y7 | SMITH BAKERY | | ? | 123 | MAIN | ST |",
                "JOHN SMITH / 2ND FLOOR UNIT 4 MAPLE WING / MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | | 2 | | MAIN | ST |",
                "UNIT1,123 / MAIN ST / TORONTO ON M5V 2Y7 | | | 1 | 123 | MAIN | ST |",
                "UNIT B, 123 / ACME WIDGETS / TORONTO ON M5V 2Y7 | ACME WIDGETS | | B | 123 | | |",
                "123-UNIT F / MAIN ST / TORONTO ON M5V 2Y7 | | | F | 123 | MAIN | ST |",
                "123, APT 4 / MAIN ST / TORONTO ON M5V 2Y7 | | | 4 | 123 | MAIN | ST |",
                "123-C70 / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123 SUIT 140 / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123-UNIT NO. 5 / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123 SECOND FLOOR / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123 BOX 16 / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "7-ELEVEN / MAIN ST / TORONTO ON M5V 2Y7 | 7-ELEVEN | | | | MAIN | ST |",
                "JOHN SMITH / 4, 123 / MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | | ? | ? | MAIN | ST |",
                "JOHN SMITH / 123 / JANE LANE / 100 KING ST W / TORONTO ON M5V 2Y7 | JOHN SMITH | JANE LANE | | 100 | KING | ST | W",
                "JOHN SMITH / 123 / C/O MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | MAIN ST | | 123 | | |",
                "JOHN SMITH / 12B-66 / MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | | ? | ? | MAIN | ST |",
                "123 / MAIN STREET BAKERY / TORONTO ON M5V 2Y7 | MAIN STREET BAKERY | | | 123 | | |",
                "123 UPPER / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123 A UNIT-4 / MAIN ST / TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST |",
                "123 SAINT JEAN / SAINT-JEAN ST / TORONTO ON M5V 2Y7 | | | | 123 | SAINT-JEAN | ST |",
                "123 SAINT JEAN / SAINTE-ANNE ST / TORONTO ON M5V 2Y7 | SAINTE-ANNE ST | | | 123 | SAINT JEAN | |",
                "123 A / ACME WIDGETS / TORONTO ON M5V 2Y7 | ACME WIDGETS | | | 123 | A | |",
                "42MIND / 102 AVE / TORONTO ON M5V 2Y7 | 42MIND | | | 102 | AVE | |",
                "8X8 / 3E ÉTAGE / TORONTO ON M5V 2Y7 | | | 3 | 8X8 | | |",
                "123 / 102 ACME / TORONTO ON M5V 2Y7 | | | | 102 | ACME | |",
                "123 MAIN ST / 8E RUE / TORONTO ON M5V 2Y7 | 8E RUE | | | 123 | MAIN | ST |",
                "JOHN SMITH / 729 STUDIO / A-100 KING ST W / TORONTO ON M5V 2Y7 | JOHN SMITH | ? | ? | ? | ? | ST | W",
                // Names that start with GD, beside a street
                "123A MAIN ST / GD HOLDINGS LTD / TORONTO ON M5V 2Y7 | GD HOLDINGS LTD | | | 123A | MAIN | ST |",
                "123 MAIN ST APT 4 / GD HOLDINGS LTD / TORONTO ON M5V 2Y7 | GD HOLDINGS LTD | | 4 | 123 | MAIN | ST |",
                "GD HOLDINGS LTD / 729 STUDIO / TORONTO ON M5V 2Y7 | GD HOLDINGS LTD | | | 729 | STUDIO | |",
                "102 AVE / GD HOLDINGS LTD / TORONTO ON M5V 2Y7 | GD HOLDINGS LTD | | | 102 | AVE | |",
                "5TH AVE / GD MAIN / TORONTO ON M5V 2Y7 | | | | 5TH | AVE | |",
                "12E AVENUE, / GD MAIN / MONTRÉAL QC H3B 1A1 | | | | 12E | AVENUE | |",
                "1ER ÉTAGE RUE PRINCIPALE / GD MAIN / MONTRÉAL QC H3B 1A1 | | | 1 | | ? | ? |",
                "14E FL. MAIN ST / GD MAIN / TORONTO ON M5V 2Y7 | | | 14 | | ? | ? |",
                "APT 4 123 / GD MAIN / TORONTO ON M5V 2Y7 | | | 4 | 123 | | |",
                // A numbered street written without its street number ranks as 102 AVE, whatever follows its type
                "123 6 AVE SW / 6 AVE SW / CALGARY AB T2P 3H7 | 6 AVE SW | | | 123 | 6 | AVE | SW",
                "123 MAIN ST / 21ST AVE SW / CALGARY AB T2P 3H7 | 21ST AVE SW | | | 123 | MAIN | ST |",
                // A short form of a word that ends names: surer than a name, less sure than an ordinary type
                "JOHN SMITH / 123 KING ST W / 88 MAPLE CRT / TORONTO ON M5X 1A1 | JOHN SMITH | 88 MAPLE CRT | | 123 | KING | ST | W",
                "JOHN SMITH / 88 MAPLE CRT / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | 88 MAPLE CRT | | 123 | KING | ST | W",
                "JOHN SMITH / 123 KING ST W / 2900 HARBOUR VIEW PL. / TORONTO ON M5X 1A1 | JOHN SMITH | 2900 HARBOUR VIEW PL. | | 123 | KING | ST | W",
                "JOHN SMITH / 57 BIRCH PL E / 88 MAPLE CRT / TORONTO ON M5X 1A1 | JOHN SMITH | | | 88 | MAPLE | CRT |",
                "JOHN SMITH / 88 MAPLE CRT / 57 BIRCH PL E / TORONTO ON M5X 1A1 | JOHN SMITH | | | 57 | BIRCH | PL | E",
                "JOHN SMITH / 88 MAPLE CRT / 123 MAPLE COURT / TORONTO ON M5X 1A1 | JOHN SMITH | 123 MAPLE COURT | | 88 | MAPLE | CRT |",
                "JOHN SMITH / 88 MAPLE CRT / 729 STUDIO / TORONTO ON M5X 1A1 | JOHN SMITH | 729 STUDIO | | 88 | MAPLE | CRT |",
                "JOHN SMITH / 88 MAPLE CRT / APT 394 QUEEN ST / TORONTO ON M5X 1A1 | JOHN SMITH | | 394 | 88 | MAPLE | CRT |",
                // A unit, a hyphen and a number in front of a building's name beside the street
                "1600-1 HARBOUR VIEW PLACE / 123 KING ST W / TORONTO ON M5X 1A1 | 1 HARBOUR VIEW PLACE | | 1600 | 123 | KING | ST | W",
                "123 KING ST W / 1600-1 HARBOUR VIEW PLACE / TORONTO ON M5X 1A1 | 1 HARBOUR VIEW PLACE | | 1600 | 123 | KING | ST | W",
                "1600-1 HARBOUR VIEW PLACE / 123 KING ST W SUITE 200 / TORONTO ON M5X 1A1 | 1 HARBOUR VIEW PLACE | | 200 | 123 | KING | ST | W",
                "1600-1 MAPLE / 123 KING ST W / TORONTO ON M5X 1A1 | 1600-1 MAPLE | | | 123 | KING | ST | W",
                "9123-4567 QUEBEC INC / 123 KING ST W / TORONTO ON M5X 1A1 | 9123-4567 QUEBEC INC | | | 123 | KING | ST | W",
                "JOHN SMITH / 16 & 18 HARBOUR VIEW PLACE / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | 16 & 18 HARBOUR VIEW PLACE | | 123 | KING | ST | W",
                "JOHN SMITH / 1600-A HARBOUR VIEW PLACE / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | 1600-A HARBOUR VIEW PLACE | | 123 | KING | ST | W",
                "JOHN SMITH / A - 1 HARBOUR VIEW PLACE / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | A - 1 HARBOUR VIEW PLACE | | 123 | KING | ST | W",
                "JOHN SMITH / 1600-1 2 HARBOUR PLACE / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | 1600-1 2 HARBOUR PLACE | | 123 | KING | ST | W",
                "JOHN SMITH / 9123-4567 QUEBEC PLACE / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | 9123-4567 QUEBEC PLACE | | 123 | KING | ST | W",
                "JOHN SMITH / 1600-1 HARBOUR PARK / 123 KING ST W / TORONTO ON M5X 1A1 | JOHN SMITH | 1 HARBOUR PARK | 1600 | 123 | KING | ST | W",
                // A later street with no type, as sure as the earlier one, takes no type or direction from it
                "JOHN SMITH / 123 KING ST W / 88 HIGHWAY 7 / TORONTO ON M5X 1A1 | JOHN SMITH | | | 88 | HIGHWAY 7 | |",
                // Two numbers with a hyphen, and a unit on another line
                "4-123 / SUITE 3400 FIRST CANADIAN PLACE / PH01-2511 BLOOR ST W / TORONTO ON M5V 2Y7 | | | PH01-2511 | 4-123 | BLOOR | ST | W",
                "4-123 / APT 4 ST CLAIR / SUITE 400 / TORONTO ON M5V 2Y7 | | | 400 | 4 | ST CLAIR | |",
                // A street with a floor's words after it is still the street, and a care-of line is never the street
                "123 MAIN ST SECOND FLOOR / 100 BROADWAY / TORONTO ON M5V 2Y7 | 100 BROADWAY | | | 123 | MAIN ST SECOND FLOOR | |",
                "123 / 729 STUDIO / C/O MAIN ST / TORONTO ON M5V 2Y7 | | MAIN ST | | 729 | STUDIO | |"
            })
    @DisplayName("Which of two lines is the street")
    void shouldChooseTheStreet(String row) {
        assertRow(row);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "1900 MAPLE CTR, 123 BROADWAY, VANCOUVER BC V6B 1A1 | 1900 MAPLE CTR | | | 123 | BROADWAY | | | VANCOUVER",
                "123 BROADWAY, 1900 MAPLE CTR, VANCOUVER BC V6B 1A1 | 1900 MAPLE CTR | | | 123 | BROADWAY | | | VANCOUVER",
                "100 KING ST W, 4 IEME ETAGE, TORONTO ON M5V 2Y7 | | | 4 | 100 | KING | ST | W | TORONTO | 4 |",
                "100 KING ST W, 1605 APT, TORONTO ON M5V 2Y7 | 1605 APT | | | 100 | KING | ST | W | TORONTO",
                "100 KING ST W, 88 QUEEN, TORONTO ON M5V 2Y7 | 88 QUEEN | | | 100 | KING | ST | W | TORONTO",
                // A building named after its street does not replace it
                "500, 123 MAPLE ST, MAPLE PLACE, TORONTO ON M5V 2Y7 | MAPLE PLACE | | | 123 | MAPLE | ST | | TORONTO",
                "500, 123 MAPLE ST, LARKSPUR & MAPLE MALL, TORONTO ON M5V 2Y7 | LARKSPUR & MAPLE MALL | | | 123 | MAPLE | ST | | TORONTO",
                "123, 2E RUE MAPLE, MONTRÉAL QC H3B 1A1 | | | | 123 | 2E RUE MAPLE | | | MONTRÉAL",
                "JOHN SMITH, 123, 2E RUE MAPLE, MONTRÉAL QC H3B 1A1 | JOHN SMITH | | | 123 | 2E RUE MAPLE | | | MONTRÉAL",
                "123 / 2E RUE MAPLE / MONTRÉAL QC H3B 1A1 | | | | 123 | 2E RUE MAPLE | | | MONTRÉAL",
                "123, 1IÈRE RUE, BUREAU 10, MONTRÉAL QC H3B 1A1 | | | 10 | 123 | 1IÈRE | RUE | | MONTRÉAL",
                "123, 1ERE RUE, MONTRÉAL QC H3B 1A1 | | | | 123 | 1ERE | RUE | | MONTRÉAL",
                "4-123, 10ÈME RANG DE MAPLE, MONTRÉAL QC H3B 1A1 | | | 4 | 123 | 10ÈME RANG DE MAPLE | | | MONTRÉAL",
                "123, 8TH LINE ROAD, TORONTO ON M5V 2Y7 | | | | 123 | 8TH LINE | ROAD | | TORONTO",
                "123, 14 RUE, MONTRÉAL QC H3B 1A1 | ? | | | 123 | 14 | RUE | | MONTRÉAL",
                "123 / 14 RUE / MONTRÉAL QC H3B 1A1 | | | | 123 | 14 | RUE | | MONTRÉAL",
                "123, 71 RUE EST, MONTRÉAL QC H3B 1A1 | ? | | | 123 | 71 | RUE | EST | MONTRÉAL",
                "123, 6 E AVENUE, MONTRÉAL QC H3B 1A1 | ? | | | 123 | 6 | AVENUE | E | MONTRÉAL",
                "123, 6 E, MONTRÉAL QC H3B 1A1 | ? | | | 6 | E | | | MONTRÉAL",
                "123, 8TH CONCESSION ROAD, TORONTO ON M5V 2Y7 | ? | | | 123 | 8TH CONCESSION | ROAD | | TORONTO",
                "12,345 8E AVENUE, MONTRÉAL QC H3B 1A1 | ? | | | ? | 8E | AVENUE | | MONTRÉAL",
                "123, 45 È. AVENUE, MONTRÉAL QC H3B 1A1 | ? | | | 123 | ? | AVENUE | ? | MONTRÉAL",
                "123, 8È RUE, MONTRÉAL QC H3B 1A1 | ? | | | 123 | 8È | RUE | | MONTRÉAL",
                "123, 7TH. AVENUE SW, CALGARY AB T2P 2Z1 | ? | | | 123 | 7TH | AVENUE | SW | CALGARY",
                "123, 7 AVENUE DU MAPLE, MONTRÉAL QC H3B 1A1 | ? | | | 7 | DU MAPLE | AVENUE | | MONTRÉAL",
                "123, 250E ST CLAIR AVE W, TORONTO ON M5V 2Y7 | ? | | | 250E | ST CLAIR | AVE | W | TORONTO",
                "123, 8TH AVE PHARMACY, TORONTO ON M5V 2Y7 | | | | 8TH | ? | ? | | TORONTO",
                "123, 2E RUE MAPLE INC, MONTRÉAL QC H3B 1A1 | 2E RUE MAPLE INC | | | 123 | | | | MONTRÉAL",
                "123 APT 4, 102 AVE, EDMONTON AB T2P 1J9 | | | 4 | 123 | 102 | AVE | | EDMONTON",
                "123 APT 4 / 102 AVE / EDMONTON AB T2P 1J9 | | | 4 | 123 | 102 | AVE | | EDMONTON",
                "123 UNIT B, MAIN ST, TORONTO ON M5V 2Y7 | | | B | 123 | MAIN | ST | | TORONTO",
                "123 APP 4, RUE PRINCIPALE, MONTRÉAL QC H3B 1A1 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                "2ND FLOOR 123, MAIN ST, TORONTO ON M5V 2Y7 | | | 2 | 123 | MAIN | ST | | TORONTO",
                "123, SUITE 4, TORONTO ON M5V 2Y7 | | | 4 | 123 | | | | TORONTO",
                "8X8, 3M CANADA, TORONTO ON M5V 2Y7 | | | | 3M | CANADA | | | TORONTO",
                "2ND FLOOR - 123 MAIN ST, TORONTO ON M5V 2Y7 | | | 2 | 123 | MAIN | ST | | TORONTO",
                "360 INC, TORONTO ON M5V 2Y7 | 360 INC | | | | | | | TORONTO",
                "123 MAIN ST, 1ST CHOICE AUTO, TORONTO ON M5V 2Y7 | 1ST CHOICE AUTO | | | 123 | MAIN | ST | | TORONTO",
                "100 KING ST W, 2ND FLOOR ACME, TORONTO ON M5V 2Y7 | | | 2 | 100 | KING | ST | W | TORONTO",
                "UNIT 4, MAIN ST, HAVEN RD, TORONTO ON M5V 2Y7 | | | 4 | | MAIN | ST | | ?",
                "ACME WIDGETS, STATION HILL, 123 MAIN ST, TORONTO ON M5V 2Y7 | ACME WIDGETS | STATION HILL | | 123 | MAIN | ST | | TORONTO",
                "100 KING ST W, GD, ON, ON M5V 2Y7 | | | | 100 | KING | ST | W |",
                "JOHN SMITH,, TORONTO ON M5V 2Y7 | ? | | | | | | | ?",
                "123 MAIN ST, CANADA / ON M5V 2Y7 | | | | 123 | ? | ? | |",
                "JOHN SMITH / C/O JANE DOE, CALGARY / AB T6L 3B7 | JOHN SMITH | ? | | | | | | ?",
                "APT 4 CARRIAGE HOUSE / UNIT 5 MAPLE / TORONTO ON M5V 2Y7 | | | ? | ? | ? | | | TORONTO",
                "PH 7 SALON / APT 4 ST CLAIR / TORONTO ON M5V 2Y7 | | | ? | 4 | ST CLAIR | | | TORONTO",
                "JOHN SMITH / 123 MAIN ST / ON / M5V 2 Y7 | JOHN SMITH | | | 123 | MAIN | ST | |",
                "JOHN SMITH / 123 MAIN ST / ACME WIDGETS / M5V TORONTO ON | JOHN SMITH | ACME WIDGETS | | 123 | MAIN | ST | | ?",
                "JOHN SMITH, 123 A, ACME WIDGETS, TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | ? | | | ?",
                "APT 12 5TH AVE / 2ND FLOOR A-123 MAIN ST / TORONTO ON M5V 2Y7 | | | 12 | | A-123 MAIN | ST | | TORONTO | 2 |",
                "14E FL., GENERAL HOSPITAL, 12E AVENUE - O, TORONTO ON M5V 2Y7 | ? | ? | 14 | ? | ? | ? | ? | ?",
                "123 MAIN ST, PO BOX 100, ON M5V 2Y7 | | | | 123 | MAIN | ST | |",
                "GD, STN A, ON M5V 2Y7 | | | | | | | |",
                "GD, ON M5V 2Y7 | | | | | | | |",
                "GD, 88 QUEEN E, M5V 2Y7 | | | | 88 | QUEEN | | E |",
                "GD, CANADA CREEK, NS B0P 1V0 | | | | | | | | CANADA CREEK",
                "MAIN ST, RR 1, ON, ON M5V 2Y7 | MAIN ST | | | | | | |",
                "123 MAIN ST, UNIT 1A1, ON M5V 2Y7 | | | 1A1 | 123 | MAIN | ST | |",
                "5 ONTARIO, APT 4, TORONTO ON M5V, 2Y7 | | | 4 | 5 | ONTARIO | | | TORONTO",
                "TOWER A, PO BOX 100, TORONTO ON M5V, 2Y7 | | | | | | | | TORONTO | | TOWER A",
                "123 MAIN ST / STN A / ON M5V 2Y7 | STN A | | | 123 | MAIN | ST | |",
                "GD / TORONTO / ON M5V 2Y7 | | | | | | | | TORONTO",
                "MONTRÉAL / QUÉBEC / H3B 1A1 | | | | | | | | MONTRÉAL",
                "JOHN SMITH / QUÉBEC / QC G1R 4P5 | JOHN SMITH | | | | | | | QUÉBEC",
                "TORONTO / ONTARIO. / M5V 2Y7 | | | | | | | | TORONTO",
                "2ND FL. / M5V 2Y7 | | | 2 | | | | |",
                "JOHN SMITH / MAPLE / ON / ON M5V 2Y7 | JOHN SMITH | | | | | | | MAPLE",
                "JOHN SMITH / KINGSWAY / ON / ON M5V 2Y7 | JOHN SMITH | | | | | | | KINGSWAY",
                "123 MAIN ST / RM OF DUNDURN / SK S7C 0C3 | | | | 123 | MAIN | ST | | RM OF DUNDURN",
                "123 MAIN ST / SPRUCE GROVE / AB T6L 3B7 | | | | 123 | MAIN | ST | | SPRUCE GROVE",
                // Towns named like buildings, in either spelling, and the towns that start with a number
                "JOHN SMITH / 123 MAIN ST / HOLLAND CENTER, ON N0H 1R0 | JOHN SMITH | | | 123 | MAIN | ST | | HOLLAND CENTER",
                "JOHN SMITH / 123 MAIN ST / MADELEINE CENTRE, QC G0E 1P0 | JOHN SMITH | | | 123 | MAIN | ST | | MADELEINE CENTRE",
                "JOHN SMITH / 123 MAIN ST / 108 MILE RANCH, BC V0K 2Z0 | JOHN SMITH | | | 123 | MAIN | ST | | 108 MILE RANCH",
                "123 MAIN ST, 108 MILE RANCH, BC V0K 2Z0 | | | | 123 | MAIN | ST | | 108 MILE RANCH",
                // QUÉBEC after the street is the city when the province is below
                "JOHN SMITH / 123 RUE PRINCIPALE, QUÉBEC / QC G1R 4P5 | JOHN SMITH | | | 123 | PRINCIPALE | RUE | | QUÉBEC",
                "JOHN SMITH / 123 RUE PRINCIPALE, QUÉBEC / G1R 4P5 | JOHN SMITH | | | 123 | PRINCIPALE | RUE | |",
                // A station after a box or a route between commas
                "PO BOX 100, STN MAIN, WINNIPEG, MB R3C 1A1 | | | | | | | | WINNIPEG",
                "RR 2, STN MAIN, WINNIPEG MB R3C 1A1 | | | | | | | | WINNIPEG",
                // A line above the city with a name and a street or a box between commas
                "JOHN SMITH / ACME WIDGETS, 123 MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | ACME WIDGETS | | 123 | MAIN | ST | | TORONTO",
                "JOHN SMITH / 123 MAIN ST, ACME WIDGETS / TORONTO ON M5V 2Y7 | JOHN SMITH | ACME WIDGETS | | 123 | MAIN | ST | | TORONTO",
                "JOHN SMITH / ACME WIDGETS, PO BOX 100 / TORONTO ON M5V 2Y7 | JOHN SMITH | ACME WIDGETS | | | | | | TORONTO",
                "JOHN SMITH / 123 MAIN STREET, SMITH & JONES TOWER / TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | MAIN | STREET | | TORONTO | | SMITH & JONES TOWER",
                "JOHN SMITH / 123 MAIN ST, SUITE 900, TORONTO / TORONTO ON M5V 2Y7 | JOHN SMITH | TORONTO | 900 | 123 | MAIN | ST | | TORONTO",
                // and not when a part is no name
                "JOHN SMITH / SMITH, JOHN / 123 MAIN ST / TORONTO ON M5V 2Y7 | JOHN SMITH | SMITH , JOHN | | 123 | MAIN | ST | | TORONTO",
                "JOHN SMITH / 123 MAPLE ST., WEST SUITE 204 / MONTREAL QC H2A 1A1 | JOHN SMITH | | 204 | 123 | MAPLE | ST | WEST | MONTREAL",
                "JOHN SMITH / 123 MAPLE AVENUE, EAST TOWER, SUITE 205 / POINTE-CLAIRE QC H9R 1A1 | JOHN SMITH | | 205 | 123 | MAPLE | AVENUE | | POINTE-CLAIRE | | EAST TOWER",
                "JOHN SMITH / 123 MAPLE RD, RTE 8 / SPRINGFIELD PE C0A 1A1 | JOHN SMITH | | | 123 | MAPLE RD RTE 8 | | | SPRINGFIELD",
                "JOHN SMITH / 4-123 ST, AUGUSTINE DR / ST CATHARINES ON L2T 1A1 | JOHN SMITH | | 4 | 123 | ST AUGUSTINE | DR | | ST CATHARINES",
                "JOHN SMITH / 123 RUE J,-A,- BOMBARDIER / LONGUEUIL QC J4G 1A1 | JOHN SMITH | | | 123 | J-A BOMBARDIER | RUE | | LONGUEUIL",
                "JOHN SMITH / 4-123 AVE, DE L ACADEMIE / DORVAL QC H9S 1A1 | JOHN SMITH | | 4 | 123 | DE L ACADEMIE | AVE | | DORVAL",
                "JOHN SMITH / 123 ROAD 38 / 3RD HOUSE ON DRIVEWAY, STAY RIGHT / PARHAM ON K0H 2K0 | JOHN SMITH | 3RD HOUSE ON DRIVEWAY , STAY RIGHT | | 123 | ROAD 38 | | | PARHAM",
                "JOHN SMITH / 123 MAPLE CRESCENT / 88 OAK ST, MARKHAM ON CANADA / TORONTO ON M5V 2Y7 | JOHN SMITH | 88 OAK ST , MARKHAM ON CANADA | | 123 | MAPLE | CRESCENT | | TORONTO",
                "JOHN SMITH / ACME WIDGETS, CP HOTELS / 123 RUE PRINCIPALE / MONTREAL QC H2L 1A1 | JOHN SMITH | ACME WIDGETS , CP HOTELS | | 123 | PRINCIPALE | RUE | | MONTREAL",
                "JOHN SMITH / 123 MAIN ST, UNIT 4, BOB / TORONTO ON M5V 2Y7 | JOHN SMITH | BOB | 4 | 123 | MAIN | ST | | TORONTO"
            })
    @DisplayName("Parts between commas, and the city")
    void shouldReadPartsAndCity(String row) {
        assertRow(row);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "123, TORONTO ON M5V 2Y7 | | | | 123 | | | | TORONTO",
                "123, TORONTO ON | | | | 123 | | | | TORONTO",
                "123, TORONTO, ON M5V 2Y7 | | | | 123 | | | | TORONTO",
                "123, TORONTO, ON, M5V 2Y7 | | | | 123 | | | | TORONTO",
                "123, TORONTO, ON | | | | 123 | | | | TORONTO",
                "123, TORONTO ON M5V 2Y7, CANADA | | | | 123 | | | | TORONTO",
                "123, TORONTO ON M5V 2Y7 / CANADA | | | | 123 | | | | TORONTO",
                "123, TORONTO / ON M5V 2Y7 | | | | 123 | | | | TORONTO",
                "123, ON M5V 2Y7 | | | | 123 | | | |",
                "123, QUÉBEC QC G1R 4P5 | | | | 123 | | | | QUÉBEC",
                "123, QUÉBEC, QC G1R 4P5 | | | | 123 | | | | QUÉBEC",
                "123, 100 MILE HOUSE, BC V0K 2E0 | | | | 123 | | | | 100 MILE HOUSE",
                "123A, TORONTO ON M5V 2Y7 | | | | 123A | | | | TORONTO",
                "123 1/2, TORONTO ON M5V 2Y7 | | | | 123 1/2 | | | | TORONTO",
                "123/125, TORONTO ON M5V 2Y7 | | | | 123/125 | | | | TORONTO",
                // With a unit or a name
                "4-123, TORONTO ON M5V 2Y7 | | | 4 | 123 | | | | TORONTO",
                "APT 4 123, TORONTO ON M5V 2Y7 | | | 4 | 123 | | | | TORONTO",
                "APT 4, 123, TORONTO ON M5V 2Y7 | | | 4 | 123 | | | | TORONTO",
                "APT4 BSMT, 123, TORONTO ON M5V 2Y7 | | | 4 | 123 | ? | | | TORONTO",
                "APT 4 5-123, TORONTO ON M5V 2Y7 | | | 4 | 5-123 | | | | TORONTO",
                "4-123 1/2, TORONTO ON M5V 2Y7 | | | 4 | 123 1/2 | | | | TORONTO",
                "4 FLOOR, 123, TORONTO ON M5V 2Y7 | | | 4 | 123 | | | | TORONTO",
                "APT 4, TORONTO ON M5V 2Y7 | | | 4 | | | | | TORONTO",
                "JOHN SMITH, 123, TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | | | | TORONTO",
                "JOHN SMITH / 123, TORONTO ON M5V 2Y7 | JOHN SMITH | | | 123 | | | | TORONTO",
                "ACME WIDGETS LTD, 123, TORONTO ON M5V 2Y7 | ACME WIDGETS LTD | | | 123 | | | | TORONTO",
                "1234567 ONTARIO INC, 123, TORONTO ON M5V 2Y7 | 1234567 ONTARIO INC | | | 123 | | | | TORONTO",
                // The street without its number may stand in another part, before or after
                "MAIN ST, 123, TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST | | TORONTO",
                "RUE PRINCIPALE, 123, MONTRÉAL QC H2X 1Y4 | | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                "123, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4 | | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                "123, BROADWAY, TORONTO ON M5V 2Y7 | | | | 123 | BROADWAY | | | TORONTO",
                "APT4 123, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                "APT 4 123, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                "PH B2 123 1/2, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4 | | | PHB2 | 123 1/2 | PRINCIPALE | RUE | | MONTRÉAL",
                "MAIN ST, APT4 123, TORONTO ON M5V 2Y7 | | | 4 | 123 | MAIN | ST | | TORONTO",
                "14E. FLOOR 123A, MAIN ST, TORONTO ON M5V 2Y7 | | | 14 | 123A | MAIN | ST | | TORONTO",
                "UNIT B 123BIS, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4 | | | B | 123BIS | PRINCIPALE | RUE | | MONTRÉAL",
                // A unit with a slash is only a unit
                "JOHN SMITH, SUITE 200-123/125, MAIN ST, TORONTO ON M5V 2Y7 | JOHN SMITH | | 200-123/125 | | MAIN | ST | | TORONTO",
                "4, 100 KING ST W, TORONTO ON M5V 2Y7 | | | | 100 | KING | ST | W | TORONTO",
                // Not a street number: read as a name and text beside the city, never as a street
                "JOHN SMITH, 416-555-1234, TORONTO ON M5V 2Y7 | | | | | | | | ?",
                "JOHN SMITH, 416 555 1234, TORONTO ON M5V 2Y7 | | | | | | | | ?",
                "JOHN SMITH, 123 APT 4, TORONTO ON M5V 2Y7 | | | | | | | | ?"
            })
    @DisplayName("A number alone between commas is the street number, and the city is still read")
    void shouldReadStreetNumberAloneBetweenCommas(String row) {
        assertRow(row);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "123, TORONTO ON M5V 2Y7",
                "123, TORONTO ON",
                "123, TORONTO, ON M5V 2Y7",
                "123, PO BOX 100, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 4-123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, APT 4, 123, TORONTO ON M5V 2Y7",
                "123, MONTRÉAL QC H2X 1Y4"
            })
    @DisplayName("A comma after a number alone is read as a line break is")
    void shouldReadCommaLikeLineBreak(String address) {
        var components = parser.parseAddress(address).components();
        assertThat(components)
                .isEqualTo(parser.parseAddress(address.replace(", ", "\n")).components());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 4-123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 123, 125, TORONTO ON M5V 2Y7",
                "JOHN SMITH, APT 4, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 416-555-1234, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 123 APT 4, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 4-123A, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 4A-123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, 123 11/2, TORONTO ON M5V 2Y7",
                "JOHN SMITH, APT 4 5-123A, TORONTO ON M5V 2Y7",
                "JOHN SMITH, SUITE 200-4-123, TORONTO ON M5V 2Y7",
                "JOHN SMITH, APT 4- 123, TORONTO ON M5V 2Y7",
                "TORONTO ON M5V 2Y7",
                "123 TORONTO ON M5V 2Y7"
            })
    @DisplayName("One line with no street is not complete, and strict parsing rejects it")
    void shouldRejectOneLineWithNoStreet(String address) {
        assertThat(parser.parseAddress(address).components().isComplete()).isFalse();
        assertThat(parser.parseAddress(address, ParsingStrategy.STRICT).successful())
                .isFalse();
    }

    @Test
    @DisplayName("A number alone before the city gives a civic address with its province and postal code")
    void shouldReadRegionAfterStreetNumberAlone() {
        for (String address : List.of("123, TORONTO ON M5V 2Y7", "123, TORONTO, ON M5V 2Y7")) {
            var c = parser.parseAddress(address).components();
            assertThat(c.addressType()).as(address).isEqualTo(AddressType.CIVIC);
            assertThat(c.province()).as(address).isEqualTo("ON");
            assertThat(c.postalCode()).as(address).isEqualTo("M5V 2Y7");
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "JOHN SMITH, PO BOX 100, TORONTO ON M5V 2Y7       | JOHN SMITH       |     | 100 |   | POSTAL_BOX",
                "ACME WIDGETS LTD, PO BOX 100, TORONTO ON M5V 2Y7 | ACME WIDGETS LTD |     | 100 |   | POSTAL_BOX",
                "JOHN SMITH, RR 2, TORONTO ON M5V 2Y7             | JOHN SMITH       |     |     | 2 | RURAL_ROUTE",
                "JOHN SMITH, GD STN A, TORONTO ON M5V 2Y7         | JOHN SMITH       |     |     |   | GENERAL_DELIVERY",
                "JOHN SMITH, 123, PO BOX 100, TORONTO ON M5V 2Y7  | JOHN SMITH       | 123 | 100 |   | POSTAL_BOX",
                "JOHN SMITH, 123, RR 2, TORONTO ON M5V 2Y7        | JOHN SMITH       | 123 |     | 2 | RURAL_ROUTE",
                "JOHN SMITH, 123, GD, TORONTO ON M5V 2Y7          | JOHN SMITH       | 123 |     |   | GENERAL_DELIVERY",
                "1234567 ONTARIO INC, 123, PO BOX 100, TORONTO ON M5V 2Y7 | 1234567 ONTARIO INC | 123 | 100 | | POSTAL_BOX"
            })
    @DisplayName("On one line, a box, a route or general delivery after a name or a number is read as on its own line")
    void shouldReadBoxAfterNameOnOneLine(
            String address, String name, String number, String box, String route, AddressType type) {
        var result = parser.parseAddress(address, ParsingStrategy.STRICT);
        assertThat(result.successful()).isTrue();
        var c = result.components();
        assertThat(c.addressee()).isEqualTo(name);
        assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
        assertThat(c.streetName()).isEmpty();
        assertThat(c.postalBoxNumber()).isEqualTo(box == null ? "" : box);
        assertThat(c.ruralRoute()).isEqualTo(route == null ? "" : route);
        assertThat(c.addressType()).isEqualTo(type);
        assertThat(c.municipality()).isEqualTo("TORONTO");
    }

    @Test
    @DisplayName("On one line, a unit and a number before a box lose neither the number nor the box")
    void shouldKeepUnitAndNumberBeforeBox() {
        var box = parser.parseAddress("100 KING ST W, APT4 123, PO BOX 100, TORONTO ON M5V 2Y7")
                .components();
        assertThat(box.streetNumber()).isEqualTo("100");
        assertThat(box.postalBoxNumber()).isEqualTo("100");
        var alone =
                parser.parseAddress("APT4 123, PO BOX 100, TORONTO ON M5V 2Y7").components();
        assertThat(alone.unitNumber()).isEqualTo("4");
        assertThat(alone.streetNumber()).isEqualTo("123");
        assertThat(alone.postalBoxNumber()).isEqualTo("100");
        var floor = parser.parseAddress("2ND FLOOR 123, PO BOX 100, TORONTO ON M5V 2Y7")
                .components();
        assertThat(floor.unitNumber()).isEqualTo("2");
        assertThat(floor.streetNumber()).isEqualTo("123");
    }

    @Test
    @DisplayName("On one line, a number before a street or a name that starts like a box is still its number")
    void shouldJoinNumberToStreetThatStartsLikeBox() {
        assertRow("123, BOX GROVE RD, TORONTO ON M5V 2Y7 | | | | 123 | BOX GROVE | RD | | TORONTO");
        assertRow("123, CP HOTELS, TORONTO ON M5V 2Y7 | | | | 123 | CP HOTELS | | | TORONTO");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "123 BROADWAY, 4, TORONTO ON M5V 2Y7 | | | | 123 | BROADWAY | | | 4 TORONTO",
                "10123 99ST, 200, EDMONTON, AB T5J 0H1 | | | | 10123 | 99 | ST | | 200 EDMONTON",
                // The number after a unit word is the street's
                "APT 394 QUEEN ST, 4, TORONTO ON M5V 2Y7 | | | | 394 | QUEEN | ST | | 4 TORONTO",
                "UNIT 300 THE QUEENSWAY, 4, TORONTO ON M5V 2Y7 | | | | 300 | THE QUEENSWAY | | | 4 TORONTO",
                "PH01-2511 BLOOR ST W, 4, TORONTO ON M5V 2Y7 | | | | | | | | ?",
                "123 BROADWAY, MAPLE COURT, 4, TORONTO ON M5V 2Y7 | MAPLE COURT | | | 123 | BROADWAY | | | 4 TORONTO"
            })
    @DisplayName("On one line, a number alone does not replace the number of a street in another part")
    void shouldKeepNumberOfStreetInAnotherPart(String row) {
        assertRow(row);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "100 KING ST W, 4, PO BOX 100, TORONTO ON M5V 2Y7 | ? | | | 100 | KING | ST | W | TORONTO",
                "123, RUE PRINCIPALE, 4, CP 100, MONTRÉAL QC H2X 1Y4 | ? | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                "123 MAIN ST, 4, RR 2, TORONTO ON M5V 2Y7 | ? | | | 123 | MAIN | ST | | TORONTO",
                "4, PO BOX 100, 123 MAIN ST, TORONTO ON M5V 2Y7 | | | | 123 | MAIN | ST | | TORONTO"
            })
    @DisplayName("On one line, a number alone before a box or a route does not replace the street's number")
    void shouldKeepNumberOfStreetBesideNumberAlone(String row) {
        assertRow(row);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                // The box, the route or the unit shares the city's line, below the street
                "JOHN SMITH / 123 MAIN ST / PO BOX 100, TORONTO ON M5V 2Y7 | JOHN SMITH | 100 | | | TORONTO",
                "JOHN SMITH / 123 MAIN ST / RR 3, PERTH ON K7H 3C5 | JOHN SMITH | | 3 | | PERTH",
                "JOHN SMITH / 123 MAIN ST / APT 4, TORONTO ON M5V 2Y7 | JOHN SMITH | | | 4 | TORONTO",
                "JOHN SMITH / 123 MAIN ST / SUITE 200, TORONTO ON M5V 2Y7 | JOHN SMITH | | | 200 | TORONTO"
            })
    @DisplayName("Below the street, a box, a route or a unit on the city's line is read apart from the city")
    void shouldReadPartBesideCityBelowStreet(String row) {
        String[] f = row.split("\\|", -1);
        var c = parser.parseAddress(f[0].trim().replace(" / ", "\n")).components();
        assertThat(c.addressee()).isEqualTo(f[1].trim());
        assertThat(c.streetNumber()).isEqualTo("123");
        assertThat(c.streetName()).isEqualTo("MAIN");
        assertThat(c.postalBoxNumber()).isEqualTo(f[2].trim());
        assertThat(c.ruralRoute()).isEqualTo(f[3].trim());
        assertThat(c.unitNumber()).isEqualTo(f[4].trim());
        assertThat(c.municipality()).isEqualTo(f[5].trim());
    }

    @Test
    @DisplayName("A hotel with CP in its name is not a PO box")
    void shouldNotReadHotelAsBox() {
        var c = parser.parseAddress("CP HOTELS, TORONTO ON M5V 2Y7").components();
        assertThat(c.addressType()).isNotEqualTo(AddressType.POSTAL_BOX);
        assertThat(c.province()).isEqualTo("ON");
        assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
    }

    @Test
    @DisplayName("A care-of line that ends with the city is not the city")
    void shouldKeepCareOfLineBesideCity() {
        var c = parser.parseAddress("JOHN SMITH\nC/O JANE DOE, CALGARY\nAB T6L 3B7")
                .components();
        assertThat(c.addressee()).isEqualTo("JOHN SMITH");
        assertThat(c.careOf()).startsWith("JANE DOE");
        assertThat(c.province()).isEqualTo("AB");
    }

    private void assertRow(String row) {
        String[] f = row.split("\\|", -1);
        var result = parser.parseAddress(f[0].trim().replace(" / ", "\n"));
        assertThat(result.successful()).isTrue();
        var c = result.components();
        String[] fields = {
            c.addressee(),
            c.careOf(),
            c.unitNumber(),
            c.streetNumber(),
            c.streetName(),
            c.streetType(),
            c.streetDirection(),
            c.municipality(),
            c.floor(),
            c.building()
        };
        String[] names = {
            "addressee",
            "careOf",
            "unit",
            "streetNumber",
            "streetName",
            "streetType",
            "direction",
            "city",
            "floor",
            "building"
        };
        assertSoftly(softly -> {
            for (int i = 0; i < Math.max(7, f.length - 1); i++) {
                String expected = i + 1 < f.length ? f[i + 1].trim() : "";
                if (expected.equals("?")) continue;
                softly.assertThat(fields[i]).as(names[i]).isEqualTo(expected);
            }
        });
    }
}
