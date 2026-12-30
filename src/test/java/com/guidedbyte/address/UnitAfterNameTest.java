package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;

import com.guidedbyte.address.service.AddressParserService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A unit written after a name on the same line, {@code FIRST CANADIAN PLACE, SUITE 900} (issue #157). The unit is read
 * and the name keeps its field without it.
 *
 * <p>A row is the address, with {@code /} between its lines, and then every field that is not empty. A field that a row
 * does not name must be empty, so a value that moves to another field fails the row. A row with no postal code is
 * followed by a line for Toronto. The city is named only when it is not Toronto or Montréal.
 */
@DisplayName("A Unit After A Name")
class UnitAfterNameTest {

    private final AddressParserService parser = new AddressParserService();

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // A comma, a space or a hyphen before the unit
                "FIRST CANADIAN PLACE, SUITE 900 / 123 MAIN ST | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE SUITE 900 / 123 MAIN ST | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE - SUITE 900 / 123 MAIN ST | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                // Below the street
                "123 MAIN ST / FIRST CANADIAN PLACE SUITE 900 | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                // Any name, and any unit that can stand on a line of its own
                "MAPLE PIZZA UNIT 28 / 123 MAIN ST | addressee=MAPLE PIZZA; unit=28; number=123; name=MAIN; type=ST",
                "SMITH & JONES UNIT B / 123 MAIN ST | addressee=SMITH & JONES; unit=B; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL PH 12 / 123 MAIN ST | addressee=LARKSPUR HALL; unit=PH12; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL UNIT D / 123 MAIN ST | addressee=LARKSPUR HALL; unit=D; number=123; name=MAIN; type=ST",
                "MAPLE ON 3RD SUITE 5 / 123 MAIN ST | addressee=MAPLE ON 3RD; unit=5; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL SUITE900 / 123 MAIN ST | addressee=LARKSPUR HALL; unit=900; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL, SUITE 900-5 / 123 MAIN ST | addressee=LARKSPUR HALL; unit=900-5; number=123; name=MAIN; type=ST",
                "COMPLEXE LARKSPUR BUREAU 900 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=COMPLEXE LARKSPUR; unit=900; number=123; name=PRINCIPALE; type=RUE",
                "PHASE 3, BUREAU 230 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=PHASE 3; unit=230; number=123; name=PRINCIPALE; type=RUE",
                // A name with a comma in it
                "LARKSPUR UNIVERSITY, MAPLE HALL, ROOM 204 / 123 MAIN ST | addressee=LARKSPUR UNIVERSITY , MAPLE HALL; unit=204; number=123; name=MAIN; type=ST",
                // The name's own field, or none when both are taken
                "JOHN SMITH / FIRST CANADIAN PLACE SUITE 900 / 123 MAIN ST | addressee=JOHN SMITH; careOf=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "C/O JANE ROY, SUITE 900 / 123 MAIN ST | careOf=JANE ROY; unit=900; number=123; name=MAIN; type=ST",
                "C/O SUITE 900 / 123 MAIN ST | unit=900; number=123; name=MAIN; type=ST",
                "C/O 12TH FLOOR / 123 MAIN ST | unit=12; floor=12; number=123; name=MAIN; type=ST",
                "JOHN SMITH / ACME WIDGETS / FIRST CANADIAN PLACE SUITE 900 / 123 MAIN ST | addressee=JOHN SMITH; careOf=ACME WIDGETS; unit=900; number=123; name=MAIN; type=ST",
                // Beside a box or a route, and with no street at all
                "FIRST CANADIAN PLACE SUITE 900 / PO BOX 100 | addressee=FIRST CANADIAN PLACE; unit=900; box=100",
                "ACME WIDGETS INC, SUITE 900 / RR 2 | addressee=ACME WIDGETS INC; unit=900; route=2",
                "LARKSPUR HALL SUITE 900 | addressee=LARKSPUR HALL; unit=900",
                // A word for an office or a building with no value of its own ends the name
                "LARKSPUR LAW OFFICE UNIT 5 / 123 MAIN ST | addressee=LARKSPUR LAW OFFICE; unit=5; number=123; name=MAIN; type=ST",
                "OFFICE DEPOT UNIT 4 / 123 MAIN ST | addressee=OFFICE DEPOT; unit=4; number=123; name=MAIN; type=ST"
            })
    @DisplayName("The unit is read and the name keeps its field")
    void readsUnit(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "FIRST CANADIAN PLACE SUITE 900, 123 MAIN ST, TORONTO ON M5V 2Y7 | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "123 MAIN ST, FIRST CANADIAN PLACE SUITE 900, TORONTO ON M5V 2Y7 | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "123 MAIN ST, FIRST CANADIAN PLACE - SUITE 900, TORONTO ON M5V 2Y7 | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "100 KING ST W, LARKSPUR HALL 12TH FLOOR, TORONTO ON M5V 2Y7 | addressee=LARKSPUR HALL; unit=12; floor=12; number=100; name=KING; type=ST; direction=W",
                "LARKSPUR HALL SUITE 900, TORONTO ON M5V 2Y7 | addressee=LARKSPUR HALL; unit=900",
                // Above the city's line
                "FIRST CANADIAN PLACE SUITE 900, 123 MAIN ST | addressee=FIRST CANADIAN PLACE; unit=900; number=123; name=MAIN; type=ST",
                "C/O 12TH FLOOR, 100 KING ST W | unit=12; floor=12; number=100; name=KING; type=ST; direction=W",
                "LARKSPUR HALL UNIT B, 123 MAIN ST | addressee=LARKSPUR HALL; unit=B; number=123; name=MAIN; type=ST",
                "OFFICE LARKSPUR 123 MAIN ST SUITE 900 | unit=900; number=123; name=MAIN; type=ST",
                "123 MAIN ST, LARKSPUR HALL SUITE 900, 2ND FLOOR, TORONTO ON M5V 2Y7 | addressee=LARKSPUR HALL; unit=900; floor=2; number=123; name=MAIN; type=ST",
                "100 KING ST W, LARKSPUR HALL SUITE 900, MAPLE PIZZA, TOWER B, TORONTO ON M5V 2Y7 | addressee=LARKSPUR HALL; careOf=MAPLE PIZZA; unit=900; building=TOWER B; number=100; name=KING; type=ST; direction=W",
                // The unit is the street's when a street stands before it
                "ACME WIDGETS, 123 MAIN ST SUITE 5 | addressee=ACME WIDGETS; unit=5; number=123; name=MAIN; type=ST",
                "ACME WIDGETS, 5-123 MAIN ST SUITE 6 | addressee=ACME WIDGETS; unit=6; number=5-123; name=MAIN; type=ST"
            })
    @DisplayName("On one line, the name with its unit does not join the city")
    void readsUnitBetweenCommas(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "LARKSPUR HALL 5TH FLOOR / 123 MAIN ST | addressee=LARKSPUR HALL; unit=5; floor=5; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL - 5TH FLOOR / 123 MAIN ST | addressee=LARKSPUR HALL; unit=5; floor=5; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL FLOOR 2 / 123 MAIN ST | addressee=LARKSPUR HALL; unit=2; floor=2; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE 12TH FLOOR / 123 MAIN ST | addressee=FIRST CANADIAN PLACE; unit=12; floor=12; number=123; name=MAIN; type=ST",
                "C/O JANE ROY 12TH FLOOR / 123 MAIN ST | careOf=JANE ROY; unit=12; floor=12; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL SUITE 5 FLOOR 2 / 123 MAIN ST | addressee=LARKSPUR HALL; unit=5; floor=2; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL 5TH FLOOR SUITE 510 / 123 MAIN ST | addressee=LARKSPUR HALL; unit=510; floor=5; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL SUITE 510, 5TH FLOOR / 123 MAIN ST | addressee=LARKSPUR HALL; unit=510; floor=5; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL / 123 MAIN ST APT 4 / MAPLE HALL 5TH FLOOR | addressee=LARKSPUR HALL; careOf=MAPLE HALL; unit=4; floor=5; number=123; name=MAIN; type=ST",
                "LOWER LEVEL UNIT 5 / 123 MAIN ST | unit=5; floor=LOWER; number=123; name=MAIN; type=ST",
                "SECOND FLOOR SUITE 5 / 123 MAIN ST | unit=5; floor=2; number=123; name=MAIN; type=ST",
                // The name of a building goes to its own field
                "LARKSPUR TOWER SUITE 900 / 123 MAIN ST | unit=900; building=LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER 9TH FLOOR / 123 MAIN ST | unit=9; floor=9; building=LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "LARKSPUR SCHOOL TOWER OFFICE 12 / 123 MAIN ST | unit=12; building=LARKSPUR SCHOOL TOWER; number=123; name=MAIN; type=ST",
                "RUE LARKSPUR TOWER 9E ÉTAGE PORTE 5 / 123 MAIN ST | unit=5; floor=9; building=RUE LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER BLDG APT 5 / 123 MAIN ST | unit=5; building=LARKSPUR TOWER BLDG; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER BUILDING 4 SUITE 900 / 123 MAIN ST | unit=900; building=LARKSPUR TOWER BUILDING 4; number=123; name=MAIN; type=ST",
                "ÉDIFICE LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | unit=12; building=ÉDIFICE LARKSPUR; number=123; name=PRINCIPALE; type=RUE",
                "LARKSPUR CENTRE TOWER SOUTH 9TH FLOOR / 123 MAIN ST | unit=9; floor=9; building=LARKSPUR CENTRE TOWER SOUTH; number=123; name=MAIN; type=ST",
                "COMPLEXE LARKSPUR, TOUR EST, BUR. 1400 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=COMPLEXE LARKSPUR; unit=1400; building=TOUR EST; number=123; name=PRINCIPALE; type=RUE"
            })
    @DisplayName("A floor and a building go to their own fields")
    void readsFloorAndBuilding(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // Another unit is kept, and the name stays whole
                "FIRST CANADIAN PLACE SUITE 900 / 123 MAIN ST APT 5 | addressee=FIRST CANADIAN PLACE SUITE 900; unit=5; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE SUITE 900 / UNIT 5 / 123 MAIN ST | addressee=FIRST CANADIAN PLACE SUITE 900; unit=5; number=123; name=MAIN; type=ST",
                "JOHN SMITH / FIRST CANADIAN PLACE, SUITE 900 / 123 MAIN ST APT 5 | addressee=JOHN SMITH; careOf=FIRST CANADIAN PLACE , SUITE 900; unit=5; number=123; name=MAIN; type=ST",
                "C/O JANE ROY SUITE 900 / 123 MAIN ST APT 5 | careOf=JANE ROY SUITE 900; unit=5; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE - SUITE 900 / 123 MAIN ST APT 5 | addressee=FIRST CANADIAN PLACE - SUITE 900; unit=5; number=123; name=MAIN; type=ST",
                // Canada Post's form keeps its reading
                "FIRST CANADIAN PLACE, SUITE 900 / 5-123 MAIN ST | addressee=FIRST CANADIAN PLACE , SUITE 900; unit=5; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE SUITE 900 / 10123 - 99 ST NW / EDMONTON AB T6W 1A1 | addressee=FIRST CANADIAN PLACE; unit=900; number=10123; name=99; type=ST; direction=NW; city=EDMONTON",
                // but the building of a building's unit is no name, so the unit counts like one on its own line
                "LARKSPUR TOWER, SUITE 900 / 5-123 MAIN ST | unit=900; building=LARKSPUR TOWER; number=5-123; name=MAIN; type=ST",
                "LARKSPUR TOWER SUITE 900 / 5-123 MAIN ST | unit=900; building=LARKSPUR TOWER; number=5-123; name=MAIN; type=ST",
                // Before a floor
                "FIRST CANADIAN PLACE SUITE 900 / 123 MAIN ST, 12TH FLOOR | addressee=FIRST CANADIAN PLACE; unit=900; floor=12; number=123; name=MAIN; type=ST",
                // and before the first number of a building's name
                "1600-1 HARBOUR VIEW PLACE / 100 KING ST W | addressee=1 HARBOUR VIEW PLACE; unit=1600; number=100; name=KING; type=ST; direction=W",
                "1600-1 HARBOUR VIEW PLACE / LARKSPUR HALL SUITE 900 / 100 KING ST W | addressee=1 HARBOUR VIEW PLACE; careOf=LARKSPUR HALL; unit=900; number=100; name=KING; type=ST; direction=W",
                // Of two names with a unit the first gives it
                "JOHN SMITH SUITE 4 / JANE ROY SUITE 5 / 123 MAIN ST | addressee=JOHN SMITH; careOf=JANE ROY SUITE 5; unit=4; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL SUITE 900 / LARKSPUR HALL SUITE 900 / 123 MAIN ST | addressee=LARKSPUR HALL; careOf=LARKSPUR HALL SUITE 900; unit=900; number=123; name=MAIN; type=ST"
            })
    @DisplayName("It comes after every other unit but a floor, and then the name stays whole")
    void keepsAnotherUnit(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "123 / MAIN ST UNIT 5 | unit=5; number=123; name=MAIN; type=ST",
                "JOHN SMITH / MAIN ST UNIT 5 | addressee=JOHN SMITH; unit=5; name=MAIN; type=ST",
                "MAIN ST UNIT 5, TORONTO ON M5V 2Y7 | unit=5; name=MAIN; type=ST",
                "JOHN SMITH / MAIN ST UNIT 5 / PO BOX 100 | addressee=JOHN SMITH; unit=5; name=MAIN; type=ST; box=100",
                "APT 4 / JOHN SMITH / MAIN ST UNIT 5 | addressee=JOHN SMITH; unit=5; name=MAIN; type=ST"
            })
    @DisplayName("After a street with no number on its line, the unit is the street's")
    void readsUnitAfterStreetWithoutNumber(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // A word for an office or a door in front of a unit
                "123 MAIN ST / BUREAU PH5 | unit=PH5; number=123; name=MAIN; type=ST",
                "OFFICE PH5 / 123 MAIN ST | unit=PH5; number=123; name=MAIN; type=ST",
                "123 MAIN ST, PORTE PH5 | unit=PH5; number=123; name=MAIN; type=ST",
                // Right after a street number the words are the street
                "123, RUE LARKSPUR TOWER PORTE 12 / MONTRÉAL QC H2X 1Y4 | unit=12; number=123; name=LARKSPUR TOWER; type=RUE",
                "123 / RUE LARKSPUR TOWER PORTE 12 / MONTRÉAL QC H2X 1Y4 | unit=12; number=123; name=LARKSPUR TOWER; type=RUE",
                "123, LARKSPUR TOWER SUITE 900, TORONTO ON M5V 2Y7 | unit=900; number=123; name=LARKSPUR TOWER",
                // and so is a line that starts with one, also beside a name that could be a street
                "3E AVENUE MEDIA / 123 MAIN ST TOWER SUITE 900 | addressee=3E AVENUE MEDIA; unit=900; number=123; name=MAIN; type=ST"
            })
    @DisplayName("A line that holds only a unit, or a street, is no name")
    void readsNoName(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // No value
                "HAMPTON SUITES / 123 MAIN ST | addressee=HAMPTON SUITES; number=123; name=MAIN; type=ST",
                "EXECUTIVE SUITE / 123 MAIN ST | addressee=EXECUTIVE SUITE; number=123; name=MAIN; type=ST",
                "LARKSPUR HOUSE APARTMENT BUILDING / 123 MAIN ST | addressee=LARKSPUR HOUSE APARTMENT BUILDING; number=123; name=MAIN; type=ST",
                // A union's local, unless it follows a building's name
                "UNIFOR LOCAL 12 / 123 MAIN ST | addressee=UNIFOR LOCAL 12; number=123; name=MAIN; type=ST",
                "UNIFOR, LOCAL 12 / 123 MAIN ST | addressee=UNIFOR , LOCAL 12; number=123; name=MAIN; type=ST",
                "123 MAIN ST / UNIFOR, LOCAL 12 | addressee=UNIFOR , LOCAL 12; number=123; name=MAIN; type=ST",
                "UNIFOR CENTRE LOCAL 12 / 123 MAIN ST | addressee=UNIFOR CENTRE LOCAL 12; number=123; name=MAIN; type=ST",
                "MAPLE WORKERS LOCAL 12 / 123 MAIN ST | addressee=MAPLE WORKERS LOCAL 12; number=123; name=MAIN; type=ST",
                "MAPLE MASONS - LOCAL 12 / 123 MAIN ST | addressee=MAPLE MASONS - LOCAL 12; number=123; name=MAIN; type=ST",
                "MAPLE MASONS, LOCAL 12 / 123 MAIN ST | addressee=MAPLE MASONS; unit=12; number=123; name=MAIN; type=ST",
                "LARKSPUR CENTRE LOCAL 12 / 123 MAIN ST | addressee=LARKSPUR CENTRE; unit=12; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER LOCAL 12 / 123 MAIN ST | unit=12; building=LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "PAVILLON LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=PAVILLON LARKSPUR; unit=12; number=123; name=PRINCIPALE; type=RUE",
                "CENTRE LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=CENTRE LARKSPUR; unit=12; number=123; name=PRINCIPALE; type=RUE",
                "PLACE LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=PLACE LARKSPUR; unit=12; number=123; name=PRINCIPALE; type=RUE",
                "COMPLEXE LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=COMPLEXE LARKSPUR; unit=12; number=123; name=PRINCIPALE; type=RUE",
                "CARREFOUR LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=CARREFOUR LARKSPUR; unit=12; number=123; name=PRINCIPALE; type=RUE",
                "STADE LARKSPUR LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=STADE LARKSPUR; unit=12; number=123; name=PRINCIPALE; type=RUE",
                // A rural municipality in Saskatchewan or Manitoba
                "LARKSPUR RM 123 / PO BOX 100 / REGINA SK S4P 3Y2 | addressee=LARKSPUR RM 123; box=100; city=REGINA",
                "LARKSPUR, RM 123 / PO BOX 100 / WINNIPEG MB R3C 0V8 | addressee=LARKSPUR , RM 123; box=100; city=WINNIPEG",
                "LARKSPUR CENTRE RM 123 / PO BOX 100 / REGINA SK S4P 3Y2 | addressee=LARKSPUR CENTRE; unit=123; box=100; city=REGINA",
                "LARKSPUR RM 123 / PO BOX 100 | addressee=LARKSPUR; unit=123; box=100",
                "LARKSPUR HALL SUITE 900 / PO BOX 100 / REGINA SK S4P 3Y2 | addressee=LARKSPUR HALL; unit=900; box=100; city=REGINA",
                // A degree, a head office, a post office and a department
                "JANE ROY PH D / 123 MAIN ST | addressee=JANE ROY PH D; number=123; name=MAIN; type=ST",
                "ACME HEAD OFFICE 12 / 123 MAIN ST | addressee=ACME HEAD OFFICE 12; number=123; name=MAIN; type=ST",
                "LARKSPUR POST OFFICE A / 123 MAIN ST | addressee=LARKSPUR POST OFFICE A; number=123; name=MAIN; type=ST",
                "LARKSPUR CLINIC DEPT 5 / 123 MAIN ST | addressee=LARKSPUR CLINIC DEPT 5; number=123; name=MAIN; type=ST",
                // A word that needs the next one
                "SMITH & UNIT 5 / 123 MAIN ST | addressee=SMITH & UNIT 5; number=123; name=MAIN; type=ST",
                "LES AMIS DE LA CHAMBRE 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=LES AMIS DE LA CHAMBRE 12; number=123; name=PRINCIPALE; type=RUE",
                "LES AMIS DU BUREAU 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | addressee=LES AMIS DU BUREAU 12; number=123; name=PRINCIPALE; type=RUE",
                // What follows a floor in words, and a building after a name that is not a building's
                "LARKSPUR GRD FL W / 123 MAIN ST | addressee=LARKSPUR GRD FL W; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL GROUND FLOOR 12 / 123 MAIN ST | addressee=LARKSPUR HALL GROUND FLOOR 12; number=123; name=MAIN; type=ST",
                "HALL 5 TOWER B / 123 MAIN ST | addressee=HALL 5 TOWER B; number=123; name=MAIN; type=ST",
                // No name in front
                "- SUITE 5 / 123 MAIN ST | addressee=- SUITE 5; number=123; name=MAIN; type=ST",
                "123 MAIN ST, - SUITE 5, TORONTO ON M5V 2Y7 | number=123; name=MAIN; type=ST; city=- SUITE 5 TORONTO"
            })
    @DisplayName("What only looks like a unit stays in the name")
    void keepsName(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "FIRST CANADIAN PLACE (SUITE 900) / 123 MAIN ST | addressee=FIRST CANADIAN PLACE ( SUITE 900 ); number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE SUITE 900 BUZZER 12 / 123 MAIN ST | addressee=FIRST CANADIAN PLACE SUITE 900 BUZZER 12; number=123; name=MAIN; type=ST",
                "FIRST CANADIAN PLACE SUITE-900 / 123 MAIN ST | addressee=FIRST CANADIAN PLACE SUITE-900; number=123; name=MAIN; type=ST",
                "LARKSPUR HALL MAIN FLOOR / 123 MAIN ST | addressee=LARKSPUR HALL MAIN FLOOR; number=123; name=MAIN; type=ST",
                "LARKSPUR TOWER 9TH FLOOR 2040 / 123 MAIN ST | addressee=LARKSPUR TOWER 9TH FLOOR 2040; number=123; name=MAIN; type=ST",
                "1900 LARKSPUR TOWER SUITE 5 / 123 MAIN ST | building=1900 LARKSPUR TOWER SUITE 5; number=123; name=MAIN; type=ST",
                "123 MAIN ST, WEST SUITE 5, TORONTO ON M5V 2Y7 | addressee=WEST; unit=5; number=123; name=MAIN; type=ST",
                "123 MAIN ST / FIRST CANADIAN PLACE SUITE 900 TORONTO ON M5V 2Y7 | number=123; name=MAIN; type=ST; city=FIRST CANADIAN PLACE SUITE 900 TORONTO"
            })
    @DisplayName("Known limit: units after a name that are not read as written")
    void knownLimits(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {" UNIT 5", " 2 FLOOR"})
    @DisplayName("A name with a long line of units after it is read in time in proportion to its length")
    void readsLongLinesQuickly(String repeated) {
        for (String end : List.of(" ZED", "")) {
            String address = "LARKSPUR HALL" + repeated.repeat(2000) + end + "\n123 MAIN ST\nTORONTO ON M5V 2Y7";
            Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), () -> parser.parseAddress(address));
        }
    }

    private void assertFields(String row, String expected) {
        String address = AddressFields.addressOf(row);
        assertThat(AddressFields.of(parser.parseAddress(address).components()))
                .as(row)
                .isEqualTo(expected);
    }
}
