package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.service.AddressParserService;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A floor and a building have fields of their own (issue #156). A building is never the unit; a floor is the unit as
 * well when the address gives no other.
 *
 * <p>A row is the address, with {@code /} between its lines, and then every field that is not empty. A field that a row
 * does not name must be empty, so a value that moves to another field fails the row. A row with no postal code is
 * followed by a line for Toronto. The city is named only when it is not Toronto or Montréal.
 */
@DisplayName("Floors And Buildings")
class FloorAndBuildingTest {

    private final AddressParserService parser = new AddressParserService();

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // Alone, the floor is the unit too
                "123 MAIN ST / 12TH FLOOR               | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "FLOOR 12 / 123 MAIN ST                 | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST 12TH FLOOR                 | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "12TH FLOOR 123 MAIN ST                 | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST / FLR 2                    | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 12TH FL.                 | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 12TH FL. SUITE 5         | unit=5; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST / R.D.C.                   | unit=RDC; floor=RDC; number=123; name=MAIN; type=ST",
                "123 MAIN ST / MÉZZANINE                | unit=MÉZZANINE; floor=MÉZZANINE; number=123; name=MAIN; type=ST",
                "123 MAIN ST (2ND FLOOR)                | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST (BASEMENT)                 | unit=BASEMENT; floor=BASEMENT; number=123; name=MAIN; type=ST",
                "123 MAIN ST / (BASEMENT)               | unit=BASEMENT; floor=BASEMENT; number=123; name=MAIN; type=ST",
                "123 MAIN ST (RDC) | unit=RDC; floor=RDC; number=123; name=MAIN; type=ST",
                "123 MAIN ST / (RDC) | unit=RDC; floor=RDC; number=123; name=MAIN; type=ST",
                "(BASEMENT) 123 MAIN ST | unit=BASEMENT; floor=BASEMENT; number=123; name=MAIN; type=ST",
                "FLOOR 2-123 MAIN ST | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / FLOOR 7-201 | unit=7-201; floor=7-201; number=123; name=MAIN; type=ST",
                "123 MAIN ST / NIVEAU MEZZANINE | unit=MEZZANINE; floor=MEZZANINE; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL (BASEMENT) / 123 MAIN ST | addressee=LARKSPUR HALL; unit=BASEMENT; floor=BASEMENT; number=123; name=MAIN; type=ST",
                "10123 5TH, FLOOR 2 / EDMONTON AB T6W 1A1 | unit=2; floor=2; number=10123; name=5TH; city=EDMONTON",
                "LARKSPUR HALL, 12TH FLOOR, TORONTO ON M5V 2Y7 | addressee=LARKSPUR HALL; unit=12; floor=12",
                "2ND FLOOR 2200 KINGSWAY / 1900 MAPLE | addressee=1900 MAPLE; unit=2; floor=2; number=2200; name=KINGSWAY",
                "130, LARKSPUR PLAZA / 123 MAIN ST / 2ND FLOOR | addressee=130 , LARKSPUR PLAZA; unit=2; floor=2; number=123; name=MAIN; type=ST",
                "LARKSPUR PLAZA, 130 / 123 MAIN ST / 2ND FLOOR | addressee=LARKSPUR PLAZA , 130; unit=2; floor=2; number=123; name=MAIN; type=ST",
                // With a unit, that one is the unit
                "123 MAIN ST / SUITE 5, 12TH FLOOR      | unit=5; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST SUITE 5 / 12TH FLOOR       | unit=5; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST, 12TH FLOOR, UNIT 5        | unit=5; floor=12; number=123; name=MAIN; type=ST",
                // Of two floors the first is kept
                "FLOOR 2 123 MAIN ST FLOOR 3            | unit=2; floor=2; number=123; name=MAIN; type=ST",
                // A number after the floor is the unit
                "123 MAIN ST 3RD FLOOR 630 | unit=630; floor=3; number=123; name=MAIN; type=ST",
                // However many there are, after a street and in front of it
                "123 MAIN ST 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 123 MAIN ST | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR 2 FLOOR SCIENCE BLDG / 123 MAIN ST | unit=2; floor=2; building=SCIENCE BLDG; number=123; name=MAIN; type=ST",
                // A building's name of any length in front of a box
                "THE OLD NORTH RIVER AND LARKSPUR VALLEY AGRICULTURAL SOCIETY OF UPPER MAPLE RIDGE AND WILLOW GLEN MEMORIAL TOWER PO BOX 100 | building=THE OLD NORTH RIVER AND LARKSPUR VALLEY AGRICULTURAL SOCIETY OF UPPER MAPLE RIDGE AND WILLOW GLEN MEMORIAL TOWER; box=100",
                "123 MAIN ST TOWER 5E 5E 6E | unit=5E; building=TOWER 5E; number=123; name=MAIN; type=ST",
                "123 MAIN ST 5 TH FLOOR 630 | unit=630; floor=5; number=123; name=MAIN; type=ST",
                "123 MAIN ST, 21 ST FLOOR 630 | unit=630; floor=21; number=123; name=MAIN; type=ST",
                // The ending of an ordinal, written apart from its number
                "123 MAIN ST / 12 TH FLOOR              | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 14E. FLOOR               | unit=14; floor=14; number=123; name=MAIN; type=ST",
                "123 RUE PRINCIPALE / 2 IEME ETAGE / MONTRÉAL QC H2X 1Y4 | unit=2; floor=2; number=123; name=PRINCIPALE; type=RUE",
                "123 RUE PRINCIPALE - 43 RD FLOOR / MONTRÉAL QC H2X 1Y4 | unit=43; floor=43; number=123; name=PRINCIPALE; type=RUE",
                "41 ST FLOOR 1 HARBOUR VIEW PLACE / 100 KING ST W | addressee=1 HARBOUR VIEW PLACE; unit=41; floor=41; number=100; name=KING; type=ST; direction=W",
                // but not when the number is a unit's, or a street follows
                "123 MAIN ST / APT 5 3RD FLOOR          | unit=5; floor=3; number=123; name=MAIN; type=ST",
                "10123 4 TH AVE                         | number=10123; name=4 TH; type=AVE",
                "10123 21 ST FLOOR 2 / EDMONTON AB T6W 1A1 | unit=2; floor=2; number=10123; name=21; type=ST; city=EDMONTON",
                "100 RUE 17 IÈME ÉTAGE 2 BUREAU 9 / MONTRÉAL QC H2X 1Y4 | unit=9; floor=2; number=100; name=17 IÈME; type=RUE",
                "100 CONCESSION 10 E FLOOR 2 SUITE 9 | unit=9; floor=2; number=100; name=CONCESSION 10; direction=E",
                "100 LARKSPUR CRES 17 IÈME ÉTAGE 630 | unit=630; floor=17; number=100; name=LARKSPUR; type=CRES",
                "100 LARKSPUR AVENUE 17 TH FLOOR 630 | unit=630; floor=17; number=100; name=LARKSPUR; type=AVENUE",
                "123 MAIN ST / 1400 TH FLOOR | addressee=1400 TH FLOOR; number=123; name=MAIN; type=ST",
                "123 MAIN ST / ROOM 42 E FLOOR | unit=42; number=123; name=MAIN; type=ST",
                "12 MAIN FLOOR 2 | unit=2; floor=2; number=12; name=MAIN",
                // A floor joined to the street number by a hyphen
                "4TH FLOOR- 100 KING ST W | unit=4; floor=4; number=100; name=KING; type=ST; direction=W",
                "4TH FLOOR- / 100 KING ST W | unit=4; floor=4; number=100; name=KING; type=ST; direction=W",
                "4TH FLOOR- SUITE 5 / 100 KING ST W | unit=5; floor=4; number=100; name=KING; type=ST; direction=W",
                "123 RUE PRINCIPALE / 4È ÉTAGE | unit=4; floor=4; number=123; name=PRINCIPALE; type=RUE",
                "123 RUE PRINCIPALE, TOUR EST, 16È ÉTAGE | unit=16; floor=16; building=TOUR EST; number=123; name=PRINCIPALE; type=RUE",
                "4È ÉTAGE 123 RUE PRINCIPALE | unit=4; floor=4; number=123; name=PRINCIPALE; type=RUE",
                "123 4È AVENUE / 2È ÉTAGE | unit=2; floor=2; number=123; name=4È; type=AVENUE",
                "6TH FLOOR-123 MAIN ST                  | unit=6; floor=6; number=123; name=MAIN; type=ST",
                "2FLR-123 MAIN ST                       | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "9TH FLOOR, - 123 MAIN ST               | unit=9; floor=9; number=123; name=MAIN; type=ST",
                // A person's name stays, and so does a name after the floor
                "123 MAIN ST / LARKSPUR, 6TH FLOOR | addressee=LARKSPUR; unit=6; floor=6; number=123; name=MAIN; type=ST",
                "123 MAIN ST, 6TH FLOOR, 1 HARBOUR VIEW PLACE, TORONTO ON M5V 2Y7 | addressee=1 HARBOUR VIEW PLACE; unit=6; floor=6; number=123; name=MAIN; type=ST",
                "123 FLOOR ST E, 10TH FLOOR | unit=10; floor=10; number=123; name=FLOOR; type=ST; direction=E",
                "123 MAIN ST / (2ND FLOOR, SIDE DOOR) | addressee=( 2ND FLOOR , SIDE DOOR ); number=123; name=MAIN; type=ST",
                "JOHN SMITH () / 123 MAIN ST / 2ND FLOOR | addressee=JOHN SMITH ( ); unit=2; floor=2; number=123; name=MAIN; type=ST",
                "FLOOR-20 / 123 MAIN ST | addressee=FLOOR-20; number=123; name=MAIN; type=ST",
                "JOHN SMITH / 2ND FLOOR / 123 MAIN ST   | addressee=JOHN SMITH; unit=2; floor=2; number=123; name=MAIN; type=ST",
                "2ND FLOOR 24 HOUR PET CENTRE / 100 KING ST W | addressee=24 HOUR PET CENTRE; unit=2; floor=2; number=100; name=KING; type=ST; direction=W",
                "10TH FLOOR LARKSPUR HALL, WEST TOWER / 123 MAIN ST | addressee=LARKSPUR HALL; unit=10; floor=10; building=WEST TOWER; number=123; name=MAIN; type=ST",
                "10TH FLOOR LARKSPUR HALL / 123 MAIN ST | addressee=10TH FLOOR LARKSPUR HALL; number=123; name=MAIN; type=ST"
            })
    @DisplayName("A floor in digits")
    void shouldReadFloorInDigits(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0} is {1}")
    @CsvSource({
        "FIRST FLOOR, 1",
        "SECOND FLOOR, 2",
        "TWELFTH FLOOR, 12",
        "TWENTIETH FLOOR, 20",
        "THIRD LEVEL, 3",
        "PREMIER ÉTAGE, 1",
        "DEUXIÈME ÉTAGE, 2",
        "DEUXIEME ETAGE, 2",
        "MAIN FLOOR, MAIN",
        "MAIN LEVEL, MAIN",
        "GROUND FLOOR, GROUND",
        "LOWER LEVEL, LOWER",
        "UPPER FLOOR, UPPER",
        "TOP FLOOR, TOP",
        "LEVEL 2, 2",
        "LVL 2, 2",
        "NIVEAU 2, 2",
        "BASEMENT, BASEMENT",
        "BSMT, BSMT",
        "MEZZANINE, MEZZANINE",
        "MEZZANINE FLOOR, MEZZANINE",
        "CONCOURSE LEVEL, CONCOURSE",
        "LOBBY LEVEL, LOBBY",
        "REZ-DE-CHAUSSÉE, REZ-DE-CHAUSSÉE",
        "REZ-DE-CHAUSSEE, REZ-DE-CHAUSSEE",
        "RDC, RDC",
        "SOUS-SOL, SOUS-SOL"
    })
    @DisplayName("A floor in words, on a line of its own or between commas")
    void shouldReadFloorInWords(String words, String floor) {
        for (String address : List.of(
                "JOHN SMITH / 123 MAIN ST / " + words,
                "JOHN SMITH / " + words + " / 123 MAIN ST",
                "JOHN SMITH / 123 MAIN ST, " + words)) {
            assertFields(
                    address,
                    "addressee=JOHN SMITH; unit=%s; floor=%s; number=123; name=MAIN; type=ST".formatted(floor, floor));
        }
        assertFields(
                "123 MAIN ST, " + words + ", TORONTO ON M5V 2Y7",
                "unit=%s; floor=%s; number=123; name=MAIN; type=ST".formatted(floor, floor));
        assertFields(
                "123 MAIN ST / SUITE 5, " + words, "unit=5; floor=%s; number=123; name=MAIN; type=ST".formatted(floor));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "FIRST SECOND THIRD FOURTH FIFTH SIXTH SEVENTH EIGHTH NINTH TENTH ELEVENTH TWELFTH THIRTEENTH FOURTEENTH"
                        + " FIFTEENTH SIXTEENTH SEVENTEENTH EIGHTEENTH NINETEENTH TWENTIETH / FLOOR",
                "PREMIER DEUXIEME TROISIEME QUATRIEME CINQUIEME SIXIEME SEPTIEME HUITIEME NEUVIEME DIXIEME ONZIEME DOUZIEME"
                        + " TREIZIEME QUATORZIEME QUINZIEME SEIZIEME DIX-SEPTIEME DIX-HUITIEME DIX-NEUVIEME VINGTIEME / ETAGE"
            })
    @DisplayName("Every ordinal in words, from first to twentieth")
    void shouldReadEveryOrdinal(String list) {
        String[] ordinals = list.split(" / ")[0].split(" ");
        assertThat(ordinals).hasSize(20);
        for (int i = 0; i < ordinals.length; i++) {
            assertFields(
                    "123 MAIN ST / " + ordinals[i] + " " + list.split(" / ")[1],
                    "unit=%d; floor=%d; number=123; name=MAIN; type=ST".formatted(i + 1, i + 1));
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "NORTH TOWER",
                "SOUTH TOWER",
                "EAST TOWER",
                "WEST TOWER",
                "N TOWER",
                "S TOWER",
                "E TOWER",
                "W TOWER",
                "TOWER NORTH",
                "TOWER SOUTH",
                "TOWER EAST",
                "TOWER WEST",
                "TOWER N",
                "TOWER S",
                "TOWER E",
                "TOWER W",
                "TOUR NORD",
                "TOUR SUD",
                "TOUR EST",
                "TOUR OUEST",
                "TOUR N",
                "TOUR S",
                "TOUR E",
                "TOUR O",
                "TOWER ONE",
                "TOWER TWO",
                "TOWER THREE",
                "TOWER FOUR",
                "TOWER FIVE",
                "TOWER SIX",
                "TOWER SEVEN",
                "TOWER EIGHT",
                "TOWER NINE",
                "TOWER TEN",
                "TOWER II",
                "TOWER III",
                "TOWER IV"
            })
    @DisplayName("Every side, and every number in words, with a unit on the same line")
    void shouldReadEverySideAndNumber(String building) {
        assertFields(
                "123 MAIN ST / SUITE 900 " + building,
                "unit=900; building=%s; number=123; name=MAIN; type=ST".formatted(building));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "DR", "DR.", "DRE", "MR", "MR.", "MRS", "MRS.", "MS", "MS.", "MISS", "MME", "MLLE", "M.", "ME", "REV",
                "REV.", "PROF", "PROF."
            })
    @DisplayName("A person with a title is not a building")
    void shouldKeepPersonWithTitle(String title) {
        String person = title + " JOHN TOWER";
        assertFields(person + " / 123 MAIN ST", "addressee=" + person + "; number=123; name=MAIN; type=ST");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // UPPER and the like alone (#98), and a value of APT or UNIT
                "123 MAIN ST / UPPER             | addressee=UPPER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / APT BSMT          | unit=BSMT; number=123; name=MAIN; type=ST",
                // Words that are a name
                "HIGH LEVEL / 123 MAIN ST        | addressee=HIGH LEVEL; number=123; name=MAIN; type=ST",
                "FIRST FLOOR CAFE / 123 MAIN ST  | addressee=FIRST FLOOR CAFE; number=123; name=MAIN; type=ST",
                "THE BASEMENT / 123 MAIN ST      | addressee=THE BASEMENT; number=123; name=MAIN; type=ST",
                "RURAL DEVELOPMENT COUNCIL (RDC) / 123 MAIN ST | addressee=RURAL DEVELOPMENT COUNCIL ( RDC ); number=123; name=MAIN; type=ST",
                // The floor is not guessed from the unit
                "123 MAIN ST / SUITE 1200        | unit=1200; number=123; name=MAIN; type=ST"
            })
    @DisplayName("Words that give no floor")
    void shouldNotReadFloor(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "TOWER B",
                "TWR 2",
                "BUILDING 5",
                "BLDG 4B",
                "BLDG E",
                "BUILDING K-12",
                "BUILDING 3-12",
                "TOWER ONE",
                "TOWER II",
                "LARKSPUR CENTRE TOWER ONE",
                "SOUTH TOWER",
                "TOWER SOUTH",
                "N TOWER",
                "TOWER N",
                "EAST BUILDING",
                "NORTHWEST TOWER",
                "LARKSPUR TOWER",
                "LARKSPUR BLDG",
                "SMITH & JONES TOWER",
                "LARKSPUR CENTRE SOUTH TOWER",
                "LARKSPUR CENTRE TOWER B",
                "1900 LARKSPUR TOWER",
                "TOUR A",
                "TOUR NORD",
                "TOUR DES PINS",
                "ÉDIFICE 2",
                "ÉDIFICE LAFONTAINE"
            })
    @DisplayName("A building is kept as written and is never the unit, wherever it stands")
    void shouldReadBuilding(String building) {
        String street = "number=123; name=MAIN; type=ST";
        for (String address : List.of("123 MAIN ST / " + building, building + " / 123 MAIN ST")) {
            assertFields("JOHN SMITH / " + address, "addressee=JOHN SMITH; building=" + building + "; " + street);
            assertFields(address + " / SUITE 900", "unit=900; building=" + building + "; " + street);
            assertFields(address + " / 12TH FLOOR", "unit=12; floor=12; building=" + building + "; " + street);
        }
        assertFields("123 MAIN ST, " + building + ", TORONTO ON M5V 2Y7", "building=" + building + "; " + street);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // With a unit on the same line
                "123 MAIN ST / SOUTH TOWER, SUITE 900      | unit=900; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SUITE 900 SOUTH TOWER       | unit=900; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                // A value after the building word: the letter in front is the unit, not a side of the building
                "APT E BLDG 2 / 123 MAIN ST                | unit=E; building=BLDG 2; number=123; name=MAIN; type=ST",
                "APT S TOWER B / 123 MAIN ST               | unit=S; building=TOWER B; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SUITE 900 - LARKSPUR TOWER | unit=900; building=LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SUITE 900 - SOUTH TOWER | unit=900; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SOUTH TOWER - SUITE 900 | unit=900; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SUITE900 SOUTH TOWER | unit=900; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / UNIT 13 - 2ND FLOOR | unit=13; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 5 FLOOR - OFFICE 1019 | unit=1019; floor=5; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 5TH FLOOR - LARKSPUR TOWER | unit=5; floor=5; building=LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / PENTHOUSE SOUTH TOWER SUITE 5 | unit=5; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / BUILDING - UNIT 5 | addressee=BUILDING - UNIT 5; number=123; name=MAIN; type=ST",
                "123 MAIN ST / RM 204 SCIENCE BLDG         | unit=204; building=SCIENCE BLDG; number=123; name=MAIN; type=ST",
                "123 MAIN ST / BUILDING 2 - UNIT 5         | unit=5; building=BUILDING 2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / TOWER B, 12TH FLOOR         | unit=12; floor=12; building=TOWER B; number=123; name=MAIN; type=ST",
                // A building's number and a unit of three digits or more
                "123 MAIN ST / BUILDING 7-201              | unit=201; building=BUILDING 7; number=123; name=MAIN; type=ST",
                "123 MAIN ST BUILDING 7-201                | unit=201; building=BUILDING 7; number=123; name=MAIN; type=ST",
                "123 MAIN ST TOWER 12-900, TORONTO ON M5V 2Y7 | unit=900; building=TOWER 12; number=123; name=MAIN; type=ST",
                "123 MAIN ST / BUILDING 7-201 12TH FLOOR | unit=201; floor=12; building=BUILDING 7; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SUITE 5 BUILDING 7-201 | unit=5; building=BUILDING 7; number=123; name=MAIN; type=ST",
                "BUILDING 7-201 / MAIN ST | building=BUILDING 7; number=201; name=MAIN; type=ST",
                "BUILDING 7-201 / 99 ST / EDMONTON AB T6W 1A1 | building=BUILDING 7; number=201; name=99; type=ST; city=EDMONTON",
                "BUILDING 7-201 / LARKSPUR HALL | addressee=LARKSPUR HALL; unit=201; building=BUILDING 7",
                "123 MAIN ST BLDG B/106 | building=BLDG B/106; number=123; name=MAIN; type=ST",
                // A name that reads like a street, beside the street and as the only street
                "LARKSPUR WHARF TOWER 1 / 123 MAIN ST      | building=LARKSPUR WHARF TOWER 1; number=123; name=MAIN; type=ST",
                "123 MAIN ST, LARKSPUR WHARF TOWER 1, TORONTO ON M5V 2Y7 | building=LARKSPUR WHARF TOWER 1; number=123; name=MAIN; type=ST",
                "123, MAIN ST BUILDING 8                   | building=BUILDING 8; number=123; name=MAIN; type=ST",
                "123 AV LAFONTAINE / SUITE 750 TOUR LARKSPUR / MONTRÉAL QC H2X 1Y4 | unit=750; building=TOUR LARKSPUR; number=123; name=LAFONTAINE; type=AV",
                // Two buildings
                "123 MAIN ST / BUILDING 7, TOWER B         | building=BUILDING 7, TOWER B; number=123; name=MAIN; type=ST",
                "TOWER B / 123 MAIN ST / TOWER B           | building=TOWER B; number=123; name=MAIN; type=ST",
                // On the street line
                "123 MAIN ST TOWER B                       | building=TOWER B; number=123; name=MAIN; type=ST",
                "123 MAIN ST SOUTH TOWER                   | building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST WEST TOWER B                  | building=TOWER B; number=123; name=MAIN; type=ST; direction=WEST",
                "123 MAIN ST W TOWER 2                     | building=TOWER 2; number=123; name=MAIN; type=ST; direction=W",
                "BUILDING 5-123 MAIN ST                    | building=BUILDING 5; number=123; name=MAIN; type=ST",
                "BUILDING 5 123 MAIN ST                    | building=BUILDING 5; number=123; name=MAIN; type=ST",
                "SOUTH TOWER 123 MAIN ST                   | building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "BLDG EAST 123 MAIN ST                     | building=BLDG EAST; number=123; name=MAIN; type=ST",
                "123 MAIN ST (TOWER B)                     | building=TOWER B; number=123; name=MAIN; type=ST",
                "123 MAIN ST (LARKSPUR BUILDING) / SUITE 5 | unit=5; building=LARKSPUR BUILDING; number=123; name=MAIN; type=ST",
                "BAY 6 TOWER A / 123 MAIN ST | addressee=BAY 6; building=TOWER A; number=123; name=MAIN; type=ST",
                "APT 394 QUEEN ST TOWER B | building=TOWER B; number=394; name=QUEEN; type=ST",
                // In front of a box
                "JOHN SMITH / BUILDING 7 / PO BOX 100      | addressee=JOHN SMITH; building=BUILDING 7; box=100",
                "JOHN SMITH / PO BOX 100 TOWER B | addressee=JOHN SMITH; building=TOWER B; box=100",
                "123 MAIN ST / 6TH FLOOR PO BOX | unit=6; floor=6; number=123; name=MAIN; type=ST",
                "JOHN SMITH / BUILDING 7 PO BOX 100        | addressee=JOHN SMITH; building=BUILDING 7; box=100",
                "JOHN SMITH / SOUTH TOWER P.O. BOX 100     | addressee=JOHN SMITH; building=SOUTH TOWER; box=100",
                "JOHN SMITH / LARKSPUR TOWER BOX 100       | addressee=JOHN SMITH; building=LARKSPUR TOWER; box=100",
                "BLDG 7 P O BOX 100                        | building=BLDG 7; box=100",
                "18TH FLOOR PO BOX 100                     | unit=18; floor=18; box=100",
                // In French
                "123 RUE PRINCIPALE E, TOUR OUEST / MONTRÉAL QC H2X 1Y4 | building=TOUR OUEST; number=123; name=PRINCIPALE; type=RUE; direction=E",
                "123 RUE PRINCIPALE / TOUR SUD C.P. 100 / MONTRÉAL QC H2X 1Y4 | building=TOUR SUD; number=123; name=PRINCIPALE; type=RUE; box=100",
                "123 RUE PRINCIPALE / TOUR EST, BUREAU 200 C.P. 100 / MONTRÉAL QC H2X 1Y4 | unit=200; building=TOUR EST; number=123; name=PRINCIPALE; type=RUE; box=100",
                "123 RUE PRINCIPALE, TOUR A, 2E ÉTAGE / MONTRÉAL QC H2X 1Y4 | unit=2; floor=2; building=TOUR A; number=123; name=PRINCIPALE; type=RUE",
                "2E ÉTAGE 123 RUE PRINCIPALE TOUR EST / MONTRÉAL QC H2X 1Y4 | unit=2; floor=2; building=TOUR EST; number=123; name=PRINCIPALE; type=RUE",
                "123 RUE PRINCIPALE, BUREAU 4, ÉDIFICE LAFONTAINE, MONTRÉAL QC H2X 1Y4 | unit=4; building=ÉDIFICE LAFONTAINE; number=123; name=PRINCIPALE; type=RUE",
                "TOUR 2-100 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | building=TOUR 2; number=100; name=PRINCIPALE; type=RUE",
                "123 RUE PRINCIPALE, ÉDIFICE GL, MONTRÉAL QC H2X 1Y4 | building=ÉDIFICE GL; number=123; name=PRINCIPALE; type=RUE",
                "JEAN ROY / 123 RUE PRINCIPALE / TOUR PETITE COUR / MONTRÉAL QC H2X 1Y4 | addressee=JEAN ROY; building=TOUR PETITE COUR; number=123; name=PRINCIPALE; type=RUE",
                "JEAN ROY / TOUR MAPLE, 123 PINE AVENUE WEST / SUITE 200 / MONTRÉAL QC H2X 1Y4 | addressee=JEAN ROY; unit=200; building=TOUR MAPLE; number=123; name=PINE; type=AVENUE; direction=WEST",
                "JEAN ROY / TOUR MAPLE, 123, AVENUE DES PINS OUEST / MONTRÉAL QC H2X 1Y4 | addressee=JEAN ROY; building=TOUR MAPLE; number=123; name=DES PINS; type=AVENUE; direction=OUEST",
                "ÉDIFICE DU LAC 123 AVENUE DES PINS OUEST BUREAU 200 / MONTRÉAL QC H2X 1Y4 | unit=200; building=ÉDIFICE DU LAC; number=123; name=DES PINS; type=AVENUE; direction=OUEST",
                "JEAN ROY / ÉDIFICE PLACE MAPLE / MONTRÉAL QC H2X 1Y4 | addressee=JEAN ROY; building=ÉDIFICE PLACE MAPLE",
                "123 AV 100E TOUR EST / MONTRÉAL QC H2X 1Y4 | building=TOUR EST; number=123; name=100E; type=AV"
            })
    @DisplayName("A building beside a unit, a street or a box")
    void shouldReadBuildingBesideOtherParts(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "FLOOR 2",
                "2ND FLOOR",
                "SECOND FLOOR",
                "BLDG 4",
                "TOWER B",
                "SOUTH TOWER",
                "LARKSPUR TOWER",
                "FLOOR 2 TOWER B"
            })
    @DisplayName("Two numbers with a hyphen are still a unit and a street number beside a floor or a building")
    void shouldReadPairAsUnitAndStreetNumber(String place) {
        for (String pair : List.of("5-123 MAIN ST", "5 - 123 MAIN ST")) {
            for (String address : List.of(pair + " / " + place, place + " / " + pair, pair + ", " + place)) {
                var c = parse("JOHN SMITH / " + address);
                assertThat(c.unitNumber()).as(address).isEqualTo("5");
                assertThat(c.streetNumber()).as(address).isEqualTo("123");
                assertThat(c.streetName()).as(address).isEqualTo("MAIN");
                assertThat(c.addressee()).as(address).isEqualTo("JOHN SMITH");
                assertThat(c.careOf()).as(address).isEmpty();
                assertThat(c.floor() + c.building()).as(address).isNotEmpty();
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // A numbered street written with a hyphen
                "1250 - 4 AVE SW / 12TH FLOOR / CALGARY AB T2P 0H9 | unit=12; floor=12; number=1250; name=4; type=AVE; direction=SW; city=CALGARY",
                "1250 - 4 AVE SW / TOWER B / CALGARY AB T2P 0H9    | building=TOWER B; number=1250; name=4; type=AVE; direction=SW; city=CALGARY",
                // A pair that goes down, before a type numbered streets rarely have, with a floor to be the unit
                "123 - 8 LANE / 12TH FLOOR                         | unit=12; floor=12; number=123; name=8; type=LANE",
                "123 - 8 LANE / TOWER B | building=TOWER B; number=123; name=8; type=LANE",
                // A unit word makes the pair a range, whatever stands beside it
                "123-125 MAIN ST / APT 4 / TOWER B                 | unit=4; building=TOWER B; number=123-125; name=MAIN; type=ST"
            })
    @DisplayName("Other pairs beside a floor or a building")
    void shouldReadOtherPairs(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "123 MAIN ST / 2ND FLOOR, 111              | unit=111; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 2ND FLOOR 111               | unit=111; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 111, 2ND FLOOR              | unit=111; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 111 2ND FLOOR               | unit=111; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / #900, SOUTH TOWER           | unit=900; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "117, BUILDING 505B, LARKSPUR HALL | building=BUILDING 505B; number=117; name=LARKSPUR HALL",
                "2ND FLOOR, 7288, 84TH ST SE / CALGARY AB T2C 4N5 | unit=2; floor=2; number=7288; name=84TH; type=ST; direction=SE; city=CALGARY",
                "123 MAIN ST / 407A - TOWER 1              | unit=407A; building=TOWER 1; number=123; name=MAIN; type=ST",
                // but a number is the street's when nothing else gives it
                "123 / 2ND FLOOR / MAIN ST                 | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "123, MAIN ST / 2ND FLOOR                  | unit=2; floor=2; number=123; name=MAIN; type=ST"
            })
    @DisplayName("A number left when the floor or building is taken off is the unit, never the street number")
    void shouldReadLeftoverNumberAsUnit(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // Streets named with the same words
                "123 TOWER RD                    | number=123; name=TOWER; type=RD",
                "123 SOUTH TOWER RD              | number=123; name=SOUTH TOWER; type=RD",
                "TOWER HILL RD                   | name=TOWER HILL; type=RD",
                "123 CH DE LA TOUR / MONTRÉAL QC H2X 1Y4   | number=123; name=DE LA TOUR; type=CH",
                "123 CH DE LA TOUR N / MONTRÉAL QC H2X 1Y4 | number=123; name=DE LA TOUR; type=CH; direction=N",
                "123 CLOCK TOWER APT 4           | unit=4; number=123; name=CLOCK TOWER",
                "2200 KINGSWAY TOWER SUITE 9     | unit=9; number=2200; name=KINGSWAY TOWER",
                // A letter after the street is the street's direction
                "123 MAIN ST W TOWER SUITE 4     | unit=4; number=123; name=MAIN; type=ST; direction=W",
                "123 MAIN ST / UNIT 305 ON 3RD FLOOR | unit=305; floor=3; number=123; name=MAIN; type=ST",
                "OFFICE 53 - SUITE 700 - 7TH FLOOR / 123 MAIN ST | unit=53; floor=7; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SUITE 900 - SOUTH TOWER 12TH FLOOR | unit=900; floor=12; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / N TOWER SUITE 900 | unit=900; building=N TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / S TOWER SUITE 900 | unit=900; building=S TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / E TOWER SUITE 900 | unit=900; building=E TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / W TOWER SUITE 900 | unit=900; building=W TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / O TOWER SUITE 900 | unit=900; building=O TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST SUITE 900 N TOWER | unit=900; building=N TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST SUITE 900 S TOWER | unit=900; building=S TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST SUITE 900 E TOWER | unit=900; building=E TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST SUITE 900 W TOWER | unit=900; building=W TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST SUITE 900 O TOWER | unit=900; building=O TOWER; number=123; name=MAIN; type=ST",
                "TOWER B PORTION OF 14TH FLOOR / 123 MAIN ST | unit=14; floor=14; building=TOWER B; number=123; name=MAIN; type=ST",
                "123 MAIN ST / TOUR SUD 20E, ÉTAGE | unit=20; floor=20; building=TOUR SUD; number=123; name=MAIN; type=ST",
                "123 MAIN ST / STE 900, CP TOWER | unit=900; building=CP TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 3200 LARKSPUR HOUSE SOUTH TOWER | building=3200 LARKSPUR HOUSE SOUTH TOWER; number=123; name=MAIN; type=ST",
                "LARKSPUR UNIVERSITY / SCIENCE BUILDING / OTTAWA ON K1A 0B1 | addressee=LARKSPUR UNIVERSITY; building=SCIENCE BUILDING; city=OTTAWA",
                "LARKSPUR CLUB OF MANITOBA / SCIENCE BUILDING / WINNIPEG MB R3T 2N2 | addressee=LARKSPUR CLUB OF MANITOBA; building=SCIENCE BUILDING; city=WINNIPEG",
                "BOX 100 LARKSPUR TOWER, 123 MAIN ST, TORONTO ON M5V 2Y7 | number=123; name=MAIN; type=ST; box=100",
                // Names
                "FIRST CANADIAN PLACE / 100 KING ST W     | addressee=FIRST CANADIAN PLACE; number=100; name=KING; type=ST; direction=W",
                "MAPLE COURT / 123 MAIN ST                | addressee=MAPLE COURT; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER INC / 123 MAIN ST         | addressee=LARKSPUR TOWER INC; number=123; name=MAIN; type=ST",
                "LARKSPUR SALES LTD BUILDING / 123 MAIN ST | addressee=LARKSPUR SALES LTD BUILDING; number=123; name=MAIN; type=ST",
                "ATTN: JOHN TOWER / 123 MAIN ST | addressee=ATTN JOHN TOWER; number=123; name=MAIN; type=ST",
                "TOWER / 123 MAIN ST | addressee=TOWER; number=123; name=MAIN; type=ST",
                "HALL 5 TOWER B / 123 MAIN ST | addressee=HALL 5 TOWER B; number=123; name=MAIN; type=ST",
                "E2-376 LARKSPUR BUILDING / 123 MAIN ST | addressee=E2-376 LARKSPUR BUILDING; number=123; name=MAIN; type=ST",
                "TOUR OPERATORS GUILD 123 MAIN ST | addressee=TOUR OPERATORS GUILD; number=123; name=MAIN; type=ST",
                "TOUR OPERATORS GUILD INC / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=TOUR OPERATORS GUILD INC; number=123; name=PRINCIPALE; type=RUE",
                "JOHN SMITH 3RD FLOOR 630 / 123 MAIN ST | addressee=JOHN SMITH 3RD FLOOR 630; number=123; name=MAIN; type=ST",
                "SUITE LARKSPUR 3RD FLOOR / 123 MAIN ST | addressee=SUITE LARKSPUR 3RD FLOOR; number=123; name=MAIN; type=ST",
                "LARKSPUR LAW / C/O 8TH FLOOR-525 MAIN ST / PO BOX 100 | addressee=LARKSPUR LAW; careOf=8TH FLOOR - 525 MAIN ST; box=100",
                "- LARKSPUR TOWER / 123 MAIN ST | addressee=- LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "TOWER B GD HOLDINGS LTD / 123 MAIN ST | addressee=TOWER B GD HOLDINGS LTD; number=123; name=MAIN; type=ST",
                "GD HOLDINGS LTD TOWER B / 123 MAIN ST | addressee=GD HOLDINGS LTD TOWER B; number=123; name=MAIN; type=ST",
                "13TH FLOOR CANNABIS / PO BOX 100 | addressee=13TH FLOOR CANNABIS; box=100",
                "MR JOHN TOWER / 123 MAIN ST              | addressee=MR JOHN TOWER; number=123; name=MAIN; type=ST",
                "JANE ROY / C/O JOHN TOWER / 123 MAIN ST  | addressee=JANE ROY; careOf=JOHN TOWER; number=123; name=MAIN; type=ST",
                "TOUR OPERATORS GUILD / 123 MAIN ST       | addressee=TOUR OPERATORS GUILD; number=123; name=MAIN; type=ST",
                "BUILDING 7 MANAGEMENT INC / 123 MAIN ST  | addressee=BUILDING 7 MANAGEMENT INC; number=123; name=MAIN; type=ST",
                // A department is neither a unit nor a building
                "JOHN SMITH / DEPT 5 / 123 MAIN ST        | addressee=JOHN SMITH; careOf=DEPT 5; number=123; name=MAIN; type=ST",
                "DEPT 40-3 / PO BOX 100                   | addressee=DEPT 40-3; box=100",
                "DEPT 766 - LEGAL / 123 MAIN ST | addressee=DEPT 766 - LEGAL; number=123; name=MAIN; type=ST",
                "123 MAIN ST DEPT A | addressee=DEPT A; number=123; name=MAIN; type=ST",
                "123 MAIN ST DEPT LEGAL | addressee=DEPT LEGAL; number=123; name=MAIN; type=ST",
                "DEPT / 123 MAIN ST | addressee=DEPT; number=123; name=MAIN; type=ST",
                "LARKSPUR UNIVERSITY / DEPT OF BIOLOGY, 123 MAIN ST | addressee=LARKSPUR UNIVERSITY; careOf=DEPT OF BIOLOGY; number=123; name=MAIN; type=ST",
                "123 MAIN ST / LARKSPUR, DEPT OF SURGERY, BOX 175 | addressee=LARKSPUR; careOf=DEPT OF SURGERY; number=123; name=MAIN; type=ST; box=175",
                "DEPARTMENT 5 / 123 MAIN ST | addressee=DEPARTMENT 5; number=123; name=MAIN; type=ST",
                "DEPT 5 123 MAIN ST | addressee=DEPT 5; number=123; name=MAIN; type=ST",
                "DEPT A 123 MAIN ST | addressee=DEPT A; number=123; name=MAIN; type=ST",
                "123 MAIN ST / SOUTH TOWER DEPT 5 | addressee=DEPT 5; building=SOUTH TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST, DEPT 5, TORONTO ON M5V 2Y7 | addressee=DEPT 5; number=123; name=MAIN; type=ST",
                "DEPT 766 - 123 MAIN ST | addressee=DEPT 766; number=123; name=MAIN; type=ST",
                "DEPT 5 / 123 MAIN ST SUITE 9             | addressee=DEPT 5; unit=9; number=123; name=MAIN; type=ST",
                "JOHN SMITH, 123 MAIN ST, DEPT 5, TORONTO ON M5V 2Y7 | addressee=JOHN SMITH; careOf=DEPT 5; number=123; name=MAIN; type=ST",
                "DEPT 5, JOHN SMITH, 123 MAIN ST, TORONTO ON M5V 2Y7 | addressee=JOHN SMITH; careOf=DEPT 5; number=123; name=MAIN; type=ST",
                "JOHN SMITH / DEPT OF BIOLOGY / 123 MAIN ST | addressee=JOHN SMITH; careOf=DEPT OF BIOLOGY; number=123; name=MAIN; type=ST"
            })
    @DisplayName("Streets, names and departments are not buildings")
    void shouldNotReadBuilding(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "1600-1 HARBOUR VIEW PLACE / SUITE 5 / 100 KING ST W | addressee=1 HARBOUR VIEW PLACE; unit=5; number=100; name=KING; type=ST; direction=W",
                "1600-1 HARBOUR VIEW PLACE / 100 KING ST W / SUITE 5 | addressee=1 HARBOUR VIEW PLACE; unit=5; number=100; name=KING; type=ST; direction=W",
                "1600-1 HARBOUR VIEW PLACE / SUITE 5 / 100 KING ST W / APT 7 | addressee=1 HARBOUR VIEW PLACE; unit=5; number=100; name=KING; type=ST; direction=W",
                "1600-1 HARBOUR VIEW PLACE / 100 KING ST W SUITE 5 / APT 7 | addressee=1 HARBOUR VIEW PLACE; unit=5; number=100; name=KING; type=ST; direction=W",
                "123 MAIN ST / (SUITE 5) | addressee=( SUITE 5 ); number=123; name=MAIN; type=ST",
                "123 MAIN ST / - SUITE 5 | addressee=- SUITE 5; number=123; name=MAIN; type=ST",
                "SUITE 5 - UNIT 6 / 123 MAIN ST | unit=5; number=123; name=MAIN; type=ST",
                "SUITE 5 - APT4 / 123 MAIN ST | unit=5; number=123; name=MAIN; type=ST",
                "LARKSPUR PLAZA, SOUTH TOWERS, / SUITE 3800 / 123 MAIN ST | addressee=LARKSPUR PLAZA , SOUTH TOWERS ,; unit=3800; number=123; name=MAIN; type=ST",
                // The same beside a word that can name a floor or a building: without one, this step is skipped
                "123 TOWER RD / (SUITE 5) | addressee=( SUITE 5 ); number=123; name=TOWER; type=RD",
                "123 MAIN ST / - FLOOR 5 | addressee=- FLOOR 5; number=123; name=MAIN; type=ST",
                "123 MAIN ST, - 9TH FLOOR | unit=9; floor=9; number=123; name=MAIN; type=ST",
                "JOHN SMITH / APT 4 5 / 123 TOWER RD | addressee=JOHN SMITH; unit=4; number=123; name=TOWER; type=RD",
                "LARKSPUR PLAZA, SOUTH TOWERS, / SUITE 3800 / 123 TOWER RD | addressee=LARKSPUR PLAZA , SOUTH TOWERS ,; unit=3800; number=123; name=TOWER; type=RD",
                "SUITE NORTH / 123 MAIN ST | addressee=SUITE NORTH; number=123; name=MAIN; type=ST",
                "SUITE ONE / 123 MAIN ST | addressee=SUITE ONE; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 130 | number=130; name=MAIN; type=ST",
                "CH PRINCIPAL, TOURAINE QC J8T 1A1 | city=CH PRINCIPAL TOURAINE",
                "PO BOX 100, LARKSPUR LANE, TORONTO ON M5V 2Y7 | box=100; city=LARKSPUR LANE TORONTO"
            })
    @DisplayName("An address with no floor and no building is read by the other rules alone")
    void shouldLeaveOtherAddressesAlone(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "2000 LARKSPUR TOWER, 100 KING ST W | building=2000 LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W, 2000 LARKSPUR TOWER | building=2000 LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W",
                "2000 LARKSPUR TOWER, 10123 99 ST / EDMONTON AB T5J 0N3 | building=2000 LARKSPUR TOWER; number=10123; name=99; type=ST; city=EDMONTON",
                "JOHN SMITH, 2000 LARKSPUR TOWER / 100 KING ST W | addressee=JOHN SMITH; building=2000 LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W",
                "2000 LARKSPUR TOWER, SUITE 5, 100 KING ST W | unit=5; building=2000 LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / 2000 LARKSPUR TOWER PO BOX 100 | building=2000 LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W; box=100",
                "26TH FLOOR LARKSPUR TOWER PO BOX 100 | unit=26; floor=26; building=LARKSPUR TOWER; box=100",
                "100 KING ST W / SUITE 5 LARKSPUR TOWER PO BOX 100 | unit=5; building=LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W; box=100",
                "100 KING ST W / 26TH FLOOR LARKSPUR TOWER - PO BOX 100 | unit=26; floor=26; building=LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W; box=100",
                "500 NORTH TOWER, 100 KING ST W | unit=500; building=NORTH TOWER; number=100; name=KING; type=ST; direction=W",
                "500 - NORTH TOWER / 100 KING ST W | unit=500; building=NORTH TOWER; number=100; name=KING; type=ST; direction=W",
                "1900-LARKSPUR TOWER, 100 KING ST W | building=1900-LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W",
                "26TH FLOOR LARKSPUR TOWER, 100 KING ST W | unit=26; floor=26; building=LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W",
                "2000 LARKSPUR TOWER, JOHN SMITH | number=2000; name=LARKSPUR TOWER JOHN SMITH",
                "2000 LARKSPUR TOWER, 24 HOUR CAFE | number=2000; name=LARKSPUR TOWER 24 HOUR CAFE",
                "2000 LARKSPUR TOWER, 200 MAPLE TOWER | number=2000; name=LARKSPUR TOWER 200 MAPLE TOWER",
                "100 RUE LARKSPUR TOWER | number=100; name=LARKSPUR TOWER; type=RUE"
            })
    @DisplayName("A number and a building's name on the street's own line are the building")
    void shouldReadNumberedBuildingBesideStreet(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "TOWER B / SUITE 200 PO BOX 100 | unit=200; building=TOWER B; box=100",
                "TOWER B, SUITE 200 PO BOX 100, TORONTO ON M5V 2Y7 | unit=200; building=TOWER B; box=100",
                "TOWER B / 123 MAIN ST / SUITE 200 PO BOX 100 | unit=200; building=TOWER B; number=123; name=MAIN; type=ST; box=100",
                "100 KING ST W / LARKSPUR TOWER, SUITE 700, BOX 100 | unit=700; building=LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W; box=100",
                "100 KING ST W / SUITE 700, BOX 100, LARKSPUR TOWER | unit=700; building=LARKSPUR TOWER; number=100; name=KING; type=ST; direction=W; box=100",
                "SUITE 200, 12TH FLOOR, P O BOX 100 | unit=200; floor=12; box=100",
                "2ND FLOOR / SUITE 200 - PO BOX 100 | unit=200; floor=2; box=100",
                "-, BUILDING 7 PO BOX 100, TORONTO ON M5V 2Y7 | addressee=-; building=BUILDING 7; box=100",
                "2ND FLOOR / SUITE 200 MAIN ST PO BOX 100 | unit=2; floor=2; number=200; name=MAIN ST PO BOX 100"
            })
    @DisplayName("A box after a unit on one line is read when the address gives a floor or a building")
    void shouldReadBoxAfterUnitBesidePlace(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "100 KING ST W, 5TH FLOOR, BOX 100 | unit=5; floor=5; number=100; name=KING; type=ST; direction=W; box=100",
                "100 KING ST W, TOWER B, 5TH FLOOR, BOX 100 | unit=5; floor=5; building=TOWER B; number=100; name=KING; type=ST; direction=W; box=100",
                "100 KING ST W TOWER B, 5TH FLOOR, BOX 100 | unit=5; floor=5; building=TOWER B; number=100; name=KING; type=ST; direction=W; box=100",
                "100 KING ST W 5TH FLOOR, BOX 100 | unit=5; floor=5; number=100; name=KING; type=ST; direction=W; box=100",
                "5-123 MAIN ST, 12TH FLOOR, BOX 100 | unit=5; floor=12; number=123; name=MAIN; type=ST; box=100",
                "123 RUE PRINCIPALE, 2E ÉTAGE, CP 100 | unit=2; floor=2; number=123; name=PRINCIPALE; type=RUE; box=100",
                "100 KING ST W, 5TH FLOOR, RR 2 | unit=5; floor=5; number=100; name=KING; type=ST; direction=W; route=2",
                "100 KING ST W, 5TH FLOOR, ACME WIDGETS | addressee=ACME WIDGETS; unit=5; floor=5; number=100; name=KING; type=ST; direction=W",
                "100 BROADWAY, 5TH FLOOR, HIGHWAY 7 | addressee=HIGHWAY 7; unit=5; floor=5; number=100; name=BROADWAY",
                "100 KING ST W, TOWER B, 501, BOX 100 | unit=501; building=TOWER B; number=100; name=KING; type=ST; direction=W; box=100",
                "100 KING ST, 5TH FLOOR, WEST END PIZZA | addressee=WEST END PIZZA; unit=5; floor=5; number=100; name=KING; type=ST",
                "PO BOX 100, 100 KING ST W, 5TH FLOOR, LARKSPUR PLACE, TORONTO ON M5V 2Y7 | addressee=LARKSPUR PLACE; unit=5; floor=5; number=100; name=KING; type=ST; direction=W; box=100",
                "LARKSPUR 3 INC, 1250 RUE PRINCIPALE, 5TH FLOOR, FB 600, MONTRÉAL QC H2X 1Y4 | addressee=LARKSPUR 3 INC; unit=5; floor=5; number=1250; name=PRINCIPALE; type=RUE; city=FB 600 MONTRÉAL",
                "100 KING ST W, BUILDING 7, SUITE | addressee=SUITE; building=BUILDING 7; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W, BUILDING 7, UNIT NO. D01 | unit=NO. D01; building=BUILDING 7; number=100; name=KING; type=ST; direction=W",
                "100 KING ST, 5TH FLOOR, WEST | unit=5; floor=5; number=100; name=KING; type=ST; direction=WEST",
                "100 KING ST, 5TH FLOOR, W. | unit=5; floor=5; number=100; name=KING; type=ST; direction=W.",
                "100, 5TH FLOOR, KING ST W | unit=5; floor=5; number=100; name=KING; type=ST; direction=W"
            })
    @DisplayName("What follows a street and its floor or building is read as a line of its own")
    void shouldReadWhatFollowsStreetAndPlace(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "APT FLR 10746 99 AVE NW / EDMONTON AB T6W 1A1 | unit=FLR; number=10746; name=99; type=AVE; direction=NW; city=EDMONTON",
                "APT BLDG 10746 99 AVE NW / EDMONTON AB T6W 1A1 | unit=BLDG; number=10746; name=99; type=AVE; direction=NW; city=EDMONTON",
                "APT FLR 123 MAIN ST | unit=FLR; number=123; name=MAIN; type=ST",
                "123 MAIN ST APT FLR | unit=FLR; number=123; name=MAIN; type=ST",
                "APT FLR 2 10746 99 AVE NW / EDMONTON AB T6W 1A1 | unit=2; floor=2; number=10746; name=99; type=AVE; direction=NW; city=EDMONTON",
                "FLOOR 12 10746 99 AVE NW / EDMONTON AB T6W 1A1 | unit=12; floor=12; number=10746; name=99; type=AVE; direction=NW; city=EDMONTON",
                "SUITE 5 BLDG 922 100 KING ST W | unit=5; building=BLDG 922; number=100; name=KING; type=ST; direction=W",
                "SUITE 5 FLOOR 700 100 KING ST W | unit=5; floor=700; number=100; name=KING; type=ST; direction=W",
                "BLDG 922 10746 99 AVE NW / EDMONTON AB T6W 1A1 | building=BLDG 922; number=10746; name=99; type=AVE; direction=NW; city=EDMONTON",
                "FLOOR 120 PO BOX 100 | unit=120; floor=120; box=100",
                "UNIT BLDG 2 / 123 MAIN ST | building=BLDG 2; number=123; name=MAIN; type=ST",
                "UNIT BLDG 2 123 MAIN ST | building=BLDG 2; number=123; name=MAIN; type=ST",
                "UNIT BUILDING 7-201 / 123 MAIN ST | unit=201; building=BUILDING 7; number=123; name=MAIN; type=ST",
                "UNIT FLOOR 2 / 123 MAIN ST | unit=2; floor=2; number=123; name=MAIN; type=ST"
            })
    @DisplayName("A unit word in front of a floor or building word: FLR and BLDG may be the unit itself")
    void shouldReadPlaceWordAfterUnitWord(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "100 KING ST W EAST TOWER, #501 | unit=501; building=EAST TOWER; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W EAST TOWER SUITE 501 | unit=501; building=EAST TOWER; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W TOWER B 501 | unit=501; building=TOWER B; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W TOWER B, 501, TORONTO ON M5V 2Y7 | unit=501; building=TOWER B; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / TOWER 1, 9TH FLOOR, 9-050 | unit=9-050; floor=9; building=TOWER 1; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W, TOWER 1, 9TH FLOOR, 9-050, TORONTO ON M5V 2Y7 | unit=9-050; floor=9; building=TOWER 1; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / 3RD, TOWER B | unit=3RD; building=TOWER B; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W BUILDING 3-12 | building=BUILDING 3-12; number=100; name=KING; type=ST; direction=W",
                "2-1404, TOWER 2, 100 KING ST W | unit=2-1404; building=TOWER 2; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / LARKSPUR CENTRE, EAST TOWER, 1900 | addressee=LARKSPUR CENTRE; unit=1900; building=EAST TOWER; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / #2600, SOUTH TOWER, LARKSPUR CENTRE | addressee=LARKSPUR CENTRE; unit=2600; building=SOUTH TOWER; number=100; name=KING; type=ST; direction=W",
                "JOHN SMITH / SOUTH WING, 4TH FLOOR, #2 / 100 KING ST W | addressee=JOHN SMITH; careOf=SOUTH WING; unit=2; floor=4; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / SUITE 12350, LEVEL L, #150 | unit=12350; floor=L; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W, SUITE 12350, LEVEL L, #150, TORONTO ON M5V 2Y7 | unit=12350; floor=L; number=100; name=KING; type=ST; direction=W",
                "500 - NORTH TOWER, 100, KING ST W, TORONTO ON M5V 2Y7 | unit=500; building=NORTH TOWER; number=100; name=KING; type=ST; direction=W"
            })
    @DisplayName("A number with no unit word beside a floor or a building is the unit")
    void shouldReadNumberBesidePlaceAsUnit(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "33 LARKSPUR, 2 ET 3 IEME ÉTAGE, MONTRÉAL QC H2X 1Y4 | addressee=2 ET; unit=3; floor=3; number=33; name=LARKSPUR",
                "100 KING ST W / 21ST CENTURY REALTY, 6TH FLOOR | addressee=21ST CENTURY REALTY; unit=6; floor=6; number=100; name=KING; type=ST; direction=W",
                "5TH FLOOR 100 KING ST W, 6TH FLOOR | unit=5; floor=5; number=100; name=KING; type=ST; direction=W",
                "5TH FLOOR 5-123 MAIN ST, 6TH FLOOR | unit=5; floor=5; number=123; name=MAIN; type=ST",
                "100 KING ST W / 5TH FLOOR, 6TH FLOOR | unit=5; floor=5; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W / 2ND, 3RD FLOOR | addressee=2ND , 3RD FLOOR; number=100; name=KING; type=ST; direction=W",
                "33 LARKSPUR / 2 ET 3 IEME ÉTAGE / MONTRÉAL QC H2X 1Y4 | addressee=2 ET; unit=3; floor=3; number=33; name=LARKSPUR"
            })
    @DisplayName("Two floors on one line do not change the street")
    void shouldKeepStreetBesideTwoFloors(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "141 LARKSPUR / #5569, STUDIO, SCIENCE BUILDING, 5TH FLOOR | addressee=5569 , STUDIO; unit=5; floor=5; building=SCIENCE BUILDING; number=141; name=LARKSPUR",
                "729 STUDIO / 5TH FLOOR, 100 BROADWAY | addressee=729 STUDIO; unit=5; floor=5; number=100; name=BROADWAY",
                "729 STUDIO / 5TH FLOOR 100 BROADWAY | addressee=729 STUDIO; unit=5; floor=5; number=100; name=BROADWAY",
                "729 STUDIO / 100 BROADWAY, 5TH FLOOR | addressee=100 BROADWAY; unit=5; floor=5; number=729; name=STUDIO",
                "729 STUDIO, 5TH FLOOR / 100 BROADWAY | addressee=729 STUDIO; unit=5; floor=5; number=100; name=BROADWAY",
                "100 KING ST W / 55 BAY ST, 5TH FLOOR | unit=5; floor=5; number=55; name=BAY; type=ST",
                "1900 MAPLE CTR / 100 BROADWAY, 5TH FLOOR | addressee=1900 MAPLE CTR; unit=5; floor=5; number=100; name=BROADWAY",
                "UNIT 3 100 BROADWAY / UNIT 4 200 KINGSWAY, 5TH FLOOR | unit=4; floor=5; number=200; name=KINGSWAY",
                "729 STUDIO / 100 BROADWAY, TOWER B | addressee=729 STUDIO; building=TOWER B; number=100; name=BROADWAY",
                "1 MAPLE PLACE / 55 PINE PLACE, 5TH FLOOR | addressee=1 MAPLE PLACE; unit=5; floor=5; number=55; name=PINE; type=PLACE",
                "1 MAPLE COURT / 55 PINE COURT, 5TH FLOOR | addressee=1 MAPLE COURT; unit=5; floor=5; number=55; name=PINE; type=COURT"
            })
    @DisplayName("Of two lines with no street type, the one with no floor after it is the street")
    void shouldPreferStreetWithoutPlace(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "LARKSPUR BUILDING / MAIN ST | building=LARKSPUR BUILDING; name=MAIN; type=ST",
                "LARKSPUR BUILDING / HIGHWAY 38 | building=LARKSPUR BUILDING; name=HIGHWAY 38",
                "BUILDING 7, MAIN ST / JOHN SMITH | addressee=JOHN SMITH; building=BUILDING 7; name=MAIN; type=ST",
                "2ND FLOOR / MAIN ST | unit=2; floor=2; name=MAIN; type=ST",
                "100 BROADWAY, TOWER B / HIGHWAY 7 | addressee=HIGHWAY 7; building=TOWER B; number=100; name=BROADWAY",
                "LARKSPUR BUILDING / MAIN ST / HIGHWAY 7 | addressee=MAIN ST; building=LARKSPUR BUILDING; name=HIGHWAY 7",
                "2ND FLOOR / 1 LARKSPUR COURT / HIGHWAY 7 | addressee=HIGHWAY 7; unit=2; floor=2; number=1; name=LARKSPUR; type=COURT",
                "LARKSPUR BUILDING / MAIN ST / PO BOX 100 | building=LARKSPUR BUILDING; name=MAIN; type=ST; box=100",
                "ÉDIFICE LAFONTAINE / RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | building=ÉDIFICE LAFONTAINE; name=PRINCIPALE; type=RUE",
                "100, 9TH FLOOR, KING ST W | unit=9; floor=9; number=100; name=KING; type=ST; direction=W",
                "100, 9TH FLOOR, KING ST W / 1 LARKSPUR PLACE | addressee=1 LARKSPUR PLACE; unit=9; floor=9; number=100; name=KING; type=ST; direction=W",
                "100, TOWER B, 4990 KING ST W | unit=100; building=TOWER B; number=4990; name=KING; type=ST; direction=W",
                "100, 9TH FLOOR, TOWER B / 4990 KING ST W | unit=100; floor=9; building=TOWER B; number=4990; name=KING; type=ST; direction=W",
                "1 LARKSPUR PLACE / 100, 9TH FLOOR, JOHN SMITH | addressee=JOHN SMITH; unit=100; floor=9; number=1; name=LARKSPUR; type=PLACE",
                "LARKSPUR BUILDING / JOHN SMITH | addressee=JOHN SMITH; building=LARKSPUR BUILDING",
                "SOUTH TOWER / LARKSPUR PLACE | addressee=LARKSPUR PLACE; building=SOUTH TOWER",
                "LARKSPUR BUILDING / MAIN ST / 100 KING ST W | addressee=MAIN ST; building=LARKSPUR BUILDING; number=100; name=KING; type=ST; direction=W",
                "MAIN ST / LARKSPUR BUILDING | addressee=MAIN ST; building=LARKSPUR BUILDING"
            })
    @DisplayName("A street with no number below a floor or a building is the street and not the name")
    void shouldReadStreetWithoutNumberBelowPlace(String address, String expected) {
        assertFields(address, expected);
    }

    @Test
    @DisplayName("A floor and the words P.O. BOX with no number leave a street address a street address")
    void shouldNotTurnStreetIntoBoxWithoutNumber() {
        var c = parse("123 MAIN ST / 6TH FLOOR P.O. BOX / TORONTO ON M5V 2Y7");
        assertThat(c.addressType()).isEqualTo(AddressComponents.AddressType.CIVIC);
        assertThat(c.floor()).isEqualTo("6");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"GD LARKSPUR TOWER", "GENERAL DELIVERY LARKSPUR BUILDING", "GENERAL DELIVERY TOWER B"})
    @DisplayName("General delivery with a building's name is general delivery")
    void shouldKeepGeneralDelivery(String line) {
        var c = parse("JOHN SMITH / " + line + " / TORONTO ON M5V 2Y7");
        assertThat(c.addressType()).isEqualTo(AddressComponents.AddressType.GENERAL_DELIVERY);
        assertThat(c.addressee()).isEqualTo("JOHN SMITH");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "LARKSPUR TOWER",
                "SOUTH TOWER",
                "SECOND FLOOR",
                "BASEMENT",
                "12TH FLOOR",
                "SUITE 5 LARKSPUR TOWER"
            })
    @DisplayName("With no city written, a floor or a building is not the city")
    void shouldNotTakePlaceForCity(String place) {
        var c = parse("123 MAIN ST, " + place + ", ON M5V 2Y7");
        assertThat(c.municipality()).isEmpty();
        assertThat(c.floor() + c.building()).isNotEmpty();
        assertThat(c.streetName()).isEqualTo("MAIN");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "100 KING ST W, LARKSPUR PLACE, 12TH FLOOR, TORONTO ON M5V 2Y7 | addressee=LARKSPUR PLACE; unit=12; floor=12; number=100; name=KING; type=ST; direction=W",
                "100 KING ST W, LARKSPUR PLACE, TOWER B, TORONTO ON M5V 2Y7 | addressee=LARKSPUR PLACE; building=TOWER B; number=100; name=KING; type=ST; direction=W",
                "BUILDING 72, MAPLE LANE, OTTAWA ON K1A 0C6 | building=BUILDING 72; name=MAPLE; type=LANE; city=OTTAWA",
                "12TH FLOOR, TOWER B, OTTAWA ON K1A 0C6 | unit=12; floor=12; building=TOWER B; city=OTTAWA",
                "LARKSPUR TOWER, 12TH FLOOR, TORONTO ON M5V 2Y7 | unit=12; floor=12; building=LARKSPUR TOWER",
                "JOHN SMITH, SOUTH TOWER, PO BOX 100, TORONTO ON M5V 2Y7 | addressee=JOHN SMITH; building=SOUTH TOWER; box=100"
            })
    @DisplayName("On one line, what stands in front of a floor or building does not join the city")
    void shouldKeepCityWholeOnOneLine(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "2ND FLOOR 123 KING & QUEEN / PO BOX 100   | unit=2; floor=2; number=123; name=KING & QUEEN; box=100",
                "TOWER B 123 KING & QUEEN / PO BOX 100     | building=TOWER B; number=123; name=KING & QUEEN; box=100",
                "123 KING & QUEEN / PO BOX 100             | addressee=123 KING & QUEEN; box=100"
            })
    @DisplayName("A floor or building in front of a number says that a street follows, as a suite does")
    void shouldReadStreetAfterFloor(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // A floor in words that is not a part of its own
                "123 MAIN ST SECOND FLOOR          | number=123; name=MAIN ST SECOND FLOOR",
                "123 MAIN ST / SUITE 5 MAIN FLOOR  | unit=5; number=123; name=MAIN; type=ST",
                "MAIN FLOOR - 123 MAIN ST          | addressee=MAIN FLOOR - 123 MAIN ST",
                // A floor with other words after it
                "123 MAIN ST 2ND FLOOR REAR        | number=123; name=MAIN ST 2ND FLOOR REAR",
                "123 MAIN ST / APT 5 3RD FLOOR REAR | unit=5; number=123; name=MAIN; type=ST",
                // A letter, or a mistyped ending, after the floor's number
                "123 MAIN ST / 5B FLOOR | addressee=5B FLOOR; number=123; name=MAIN; type=ST",
                "JOHN SMITH / 123 MAIN ST / 1RST FLOOR | addressee=JOHN SMITH; careOf=1RST FLOOR; number=123; name=MAIN; type=ST",
                "123 MAIN ST 1RST FLOOR | number=123; name=MAIN ST 1RST FLOOR",
                // Two floors
                "123 MAIN ST / 10TH AND 11TH FLOORS | addressee=10TH AND 11TH FLOORS; number=123; name=MAIN; type=ST",
                "123 MAIN ST / 2ND, 3RD FLOOR | addressee=2ND , 3RD FLOOR; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER 123 MAIN ST | addressee=LARKSPUR TOWER 123 MAIN ST",
                "123 LARKSPUR SOUTH TOWER | number=123; name=LARKSPUR SOUTH TOWER",
                "123 MAIN ST, 130 / 2ND FLOOR | unit=2; floor=2; number=123; name=MAIN ST 130",
                "123 MAIN ST / 11TH FLOOR SUITE-1100 | unit=11; floor=11; number=123; name=MAIN; type=ST",
                // A person whose last name is a building word
                "JOHN TOWER / 123 MAIN ST          | building=JOHN TOWER; number=123; name=MAIN; type=ST",
                // A street with no type that ends in a building word, with a value after it
                "123 CLOCK TOWER 2                 | building=TOWER 2; number=123; name=CLOCK",
                // TOUR in an English name, with a number or letter after it
                "123 TOURNAMENT TOUR 4             | building=TOUR 4; number=123; name=TOURNAMENT",
                // A French building's name with a number in it
                "TOUR DES PINS 2 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=TOUR DES PINS 2; number=123; name=PRINCIPALE; type=RUE",
                // A unit and a box on one line
                "SUITE 200 PO BOX 100 | number=200; name=PO BOX 100",
                "123 MAIN ST / SUITE 200 PO BOX 100 | unit=200; number=123; name=MAIN; type=ST"
            })
    @DisplayName("Known limit: floors and buildings that are not read as written")
    void knownLimitFloorsAndBuildings(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0} is printed as {1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "5-123 MAIN ST / TOWER B, 12TH FLOOR   | TOWER B, FLOOR 12 / 5-123 MAIN ST",
                "123 MAIN ST / MAIN FLOOR              | MAIN FLOOR / 123 MAIN ST",
                "123 MAIN ST / 12TH FLOOR              | FLOOR 12 / 123 MAIN ST",
                "123 MAIN ST SOUTH TOWER               | SOUTH TOWER / 123 MAIN ST",
                "123 MAIN ST / BASEMENT                | BASEMENT / 123 MAIN ST",
                "123 MAIN ST / LOBBY LEVEL             | LOBBY LEVEL / 123 MAIN ST",
                "123 MAIN ST / SECOND FLOOR            | FLOOR 2 / 123 MAIN ST",
                "123 MAIN ST / 2E ÉTAGE                | FLOOR 2 / 123 MAIN ST",
                "JOHN SMITH / C/O JANE ROY / TOWER B / 123 MAIN ST | JOHN SMITH / C/O JANE ROY / TOWER B / 123 MAIN ST",
                "BUILDING 7 / PO BOX 100               | BUILDING 7 / PO BOX 100",
                "18TH FLOOR PO BOX 100                 | FLOOR 18 / PO BOX 100",
                "123 MAIN ST / BUILDING 7-201          | BUILDING 7 / 201-123 MAIN ST",
                "123 MAIN ST / 1900 LARKSPUR TOWER     | 1900 LARKSPUR TOWER / 123 MAIN ST",
                "123 MAIN ST SUITE 5                   | 5-123 MAIN ST"
            })
    @DisplayName("The printed address has the building and the floor on a line above the street or the box")
    void shouldPrintBuildingAndFloorAboveStreet(String address, String printed) {
        assertThat(parse(address).getFormattedAddress())
                .isEqualTo((printed + " / TORONTO ON  M5V 2Y7").replaceAll(" */ (?=\\S)", "\n"));
    }

    @Test
    @DisplayName("The street line leaves out a unit that is only the floor, and the building")
    void shouldLeaveFloorOutOfStreetLine() {
        var floorOnly = parse("123 MAIN ST / TOWER B, 12TH FLOOR");
        assertThat(floorOnly.unitNumber()).isEqualTo("12");
        assertThat(floorOnly.getFormattedStreetAddress()).contains("123 MAIN ST");
        assertThat(floorOnly.getFormattedBuildingAndFloor()).contains("TOWER B, FLOOR 12");

        var unit = parse("123 MAIN ST SUITE 5");
        assertThat(unit.getFormattedStreetAddress()).contains("5-123 MAIN ST");
        assertThat(unit.getFormattedBuildingAndFloor()).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "12TH FLOOR",
                "SECOND FLOOR",
                "2E ÉTAGE",
                "PREMIER ÉTAGE",
                "LEVEL 2",
                "LEVEL B",
                "LEVEL P2",
                "NIVEAU 2",
                "MAIN FLOOR",
                "GROUND FLOOR",
                "LOWER LEVEL",
                "UPPER LEVEL",
                "TOP FLOOR",
                "CONCOURSE LEVEL",
                "LOBBY LEVEL",
                "BASEMENT",
                "BSMT",
                "BSMNT",
                "MEZZANINE",
                "MEZZ",
                "RDC",
                "SOUS-SOL",
                "SOUS SOL",
                "REZ-DE-CHAUSSÉE",
                "REZ-DE-CHAUSSEE",
                "REZ DE CHAUSSÉE",
                "REZ DE CHAUSSEE",
                "TOWER B",
                "BUILDING K-12",
                "BLDG E",
                "SOUTH TOWER",
                "TOWER SOUTH",
                "TOWER N",
                "LARKSPUR TOWER",
                "LARKSPUR CENTRE TOWER B",
                "SMITH & JONES TOWER",
                "BUILDING 7, TOWER B",
                "TOUR A",
                "TOUR NORD",
                "TOUR DES PINS",
                "ÉDIFICE 2",
                "ÉDIFICE LAFONTAINE",
                "TOWER B, 12TH FLOOR",
                "LARKSPUR TOWER, MAIN FLOOR",
                "TOUR DES PINS, MEZZANINE"
            })
    @DisplayName("The printed address, read again, gives the same fields")
    void shouldReadPrintedAddressAgain(String place) {
        for (String address : List.of(
                "123 MAIN ST / " + place,
                "JOHN SMITH / 123 MAIN ST / " + place,
                "JOHN SMITH / C/O JANE ROY / 5-123 MAIN ST / " + place,
                "JOHN SMITH / 123 MAIN ST SUITE 900 / " + place,
                "JOHN SMITH / 10123 99 ST NW / " + place,
                "JOHN SMITH / MAIN ST / " + place)) {
            var parsed = parse(address);
            assertThat(parsed.floor() + parsed.building()).as(address).isNotEmpty();
            String printed = parsed.getFormattedAddress();
            assertThat(parser.parseAddress(printed).components())
                    .as("%s, printed as %s", address, printed)
                    .isEqualTo(parsed);
        }
    }

    /**
     * No step may call itself again for each word of a line. The address is read in a thread with a small stack, where
     * such a step fails at this length whatever the process did before: how much stack a call takes depends on that.
     * The parser has no limit on the length here, because a caller who raises it must not get the error either.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "2 FLOOR         | unit=2; floor=2;",
                "2ND FLOOR       | unit=2; floor=2;",
                "FLOOR 2         | unit=2; floor=2;",
                "12E ETAGE       | unit=12; floor=12;",
                "N TOWER         | building=N TOWER;",
                "SOUTH TOWER     | building=SOUTH TOWER;",
                "N TOWER 2 FLOOR | unit=2; floor=2; building=N TOWER;",
                // An ordinal that is also read as a number
                "5E              | ''"
            })
    @DisplayName("A line with 3,000 floors or buildings is read with a small stack")
    void readsLongLinesWithSmallStack(String repeated, String fields) throws Exception {
        var withoutLimit =
                AddressParserService.builder().maxLength(Integer.MAX_VALUE).build();
        String line = String.join(" ", Collections.nCopies(3000, repeated));
        String address = AddressFields.addressOf("JOHN SMITH / " + line + " / 123 MAIN ST");
        var reading = new FutureTask<>(() -> withoutLimit.parseAddress(address).components());
        Thread thread = new Thread(null, reading, "small stack", 256 * 1024);
        thread.setDaemon(true);
        thread.start();
        assertThat(AddressFields.of(reading.get(60, TimeUnit.SECONDS)))
                .isEqualTo(("addressee=JOHN SMITH; " + fields + " number=123; name=MAIN; type=ST").replace("  ", " "));
    }

    /**
     * Each {@code SOUTH TOWER} asks whether the words before it are a street. When those words hold towers of their own
     * and each asks again, every repeat takes over half as long again as the one before, and these take minutes.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {" SOUTH TOWER OFFICE", " SOUTH TOWER TOWER", " EAST BLDG APT ZED"})
    @DisplayName("Towers with another word after each are read quickly")
    void readsTowersInStreetNameQuickly(String repeated) {
        String words = repeated.repeat(25);
        var c = Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10), () -> parse("123 MAIN" + words));
        assertThat(c.streetNumber()).isEqualTo("123");
        assertThat(c.streetName()).startsWith("MAIN" + repeated);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "BLDG 19 SUITE 138-4990 KING ST W | unit=138; building=BLDG 19; number=4990; name=KING; type=ST; direction=W",
                "TOWER 1 SUITE 202 4990 KING ST W | unit=202; building=TOWER 1; number=4990; name=KING; type=ST; direction=W",
                "FL2 RM12 4990 KING ST W | unit=12; floor=2; number=4990; name=KING; type=ST; direction=W",
                "BLDG2 RM12 4990 KING ST W | unit=12; building=BLDG2; number=4990; name=KING; type=ST; direction=W",
                "APT 20E 1ST FLOOR 100 87A ST SE / CALGARY AB T2P 1A1 | unit=20E; floor=1; number=100; name=87A; type=ST; direction=SE; city=CALGARY",
                "88 QUEEN ST E / BLDG 4 . 220 FL 4B | unit=220; floor=4B; building=BLDG 4; number=88; name=QUEEN; type=ST; direction=E"
            })
    @DisplayName("A floor or building, a unit and the street on one line, or all three on the unit's line")
    void shouldReadPlaceThenUnitThenStreet(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "123 SAINT-JEAN EST / 3E NIVEAU / MONTRÉAL QC H3B 1A1 | addressee=3E NIVEAU; number=123; name=SAINT-JEAN; direction=EST",
                "123 MAIN ST, UNIT 1, SUITE 501 | unit=1; number=123; name=MAIN; type=ST",
                "123 RUE PRINCIPALE, TOUR LARKSPUR 370, MONTRÉAL QC H2X 1Y4 | addressee=TOUR LARKSPUR 370; number=123; name=PRINCIPALE; type=RUE",
                // P.O.BOX in one word is not read as a box, but it does not join the city
                "LARKSPUR TOWER, P.O.BOX 25, TORONTO ON M5V 2Y7 | careOf=P.O.BOX 25; building=LARKSPUR TOWER"
            })
    @DisplayName(
            "Words that are not read as a floor, a building or a box stay out of the street, the unit and the city")
    void shouldKeepUnreadWordsApart(String address, String expected) {
        assertFields(address, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // A box after them, and CP in a hotel's name
                "2ND FLOOR SUITE 200 PO BOX 100 | unit=200; floor=2; box=100",
                "2E ÉTAGE BUREAU 200 CP 100 / MONTRÉAL QC H2X 1Y4 | unit=200; floor=2; box=100",
                "ÉDIFICE 2 CP 100 / MONTRÉAL QC H2X 1Y4 | building=ÉDIFICE 2; box=100",
                "2ND FLOOR A, PO BOX 100, TORONTO ON M5V 2Y7 | unit=2; floor=2; box=100",
                "SUITE 5 CP HOTELS / 123 MAIN ST, 2ND FLOOR | addressee=SUITE 5 CP HOTELS; unit=2; floor=2; number=123; name=MAIN; type=ST",
                // The unit is kept beside a second number or a second street
                "3RD FLOOR, 501, 123, MAIN ST | unit=501; floor=3; number=123; name=MAIN; type=ST",
                "4990 5TH FLOOR, TOWER B, MAPLE ST / 123 LARKSPUR RD | addressee=MAPLE ST; unit=4990; floor=5; building=TOWER B; number=123; name=LARKSPUR; type=RD",
                "PH 4 BUILDING 7-201, TOWER B, MAIN ST / 123 LARKSPUR RD | addressee=MAIN ST; unit=PH4; building=BUILDING 7, TOWER B; number=123; name=LARKSPUR; type=RD",
                // A street or a firm is not part of the building's name
                "2ND FLOOR, MAIN ST BLDG 4, TORONTO ON M5V 2Y7 | unit=2; floor=2; building=BLDG 4; name=MAIN; type=ST",
                "JEAN TREMBLAY / TOUR HILL RD / MONTRÉAL QC H2X 1Y4 | addressee=JEAN TREMBLAY; name=TOUR HILL; type=RD",
                "TOUR OPERATORS GUILD, 123 MAIN ST | addressee=TOUR OPERATORS GUILD; number=123; name=MAIN; type=ST",
                // The floor's number is not the street's
                "12TH FLOOR A / MAIN ST | unit=12; floor=12"
            })
    @DisplayName("The unit, the box, the street and the name beside a floor or a building")
    void shouldReadWhatStandsBesidePlace(String address, String expected) {
        assertFields(address, expected);
    }

    private AddressComponents parse(String address) {
        return parser.parseAddress(AddressFields.addressOf(address)).components();
    }

    /** Compares every field that is not empty, in a fixed order, with the row. */
    private void assertFields(String address, String expected) {
        var c = parse(address);
        assertThat(AddressFields.of(c)).as(address).isEqualTo(expected);
        assertThat(c.municipality()).as(address).isNotEmpty();
    }
}
