package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;

import com.guidedbyte.address.service.AddressParserService;
import com.guidedbyte.address.service.AddressParserService.ParsingStrategy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A line that starts with a comma, a period or a hyphen, or that holds nothing else (issue #175). The punctuation is
 * left out and the rest is read as if it were not there.
 *
 * <p>A row is the address, with {@code /} between its lines, and then every field that is not empty. A field that a row
 * does not name must be empty. A row with no postal code is followed by a line for Toronto. The city is named only when
 * it is not Toronto or Montréal.
 */
@DisplayName("Punctuation At The Start Of A Line")
class PunctuationAtLineStartTest {

    private final AddressParserService parser = new AddressParserService();

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // A line with nothing else
                "123 MAIN ST / , | number=123; name=MAIN; type=ST",
                "JOHN SMITH / 123 MAIN ST / , | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                "JOHN SMITH / , / BOB JONES / 123 MAIN ST | addressee=JOHN SMITH; careOf=BOB JONES; number=123; name=MAIN; type=ST",
                ", / - / . / 123 MAIN ST | number=123; name=MAIN; type=ST",
                "JOHN SMITH / 123 MAIN ST / -------- | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                // In front of each kind of line
                "123 MAIN ST / , SUITE 5 | unit=5; number=123; name=MAIN; type=ST",
                "123 MAIN ST / - SUITE 5 | unit=5; number=123; name=MAIN; type=ST",
                ", JOHN SMITH / 123 MAIN ST | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                "- C/O BOB JONES / 123 MAIN ST | careOf=BOB JONES; number=123; name=MAIN; type=ST",
                ", 123 MAIN ST | number=123; name=MAIN; type=ST",
                "JOHN SMITH / , 123 MAIN ST | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                "JOHN SMITH / .123 MAIN ST | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                "JOHN SMITH / -5-123 MAIN ST | addressee=JOHN SMITH; unit=5; number=123; name=MAIN; type=ST",
                "JOHN SMITH / 123 MAIN ST / , PO BOX 100 | addressee=JOHN SMITH; number=123; name=MAIN; type=ST; box=100",
                "JOHN SMITH / 123 MAIN ST / -PO BOX 100 | addressee=JOHN SMITH; number=123; name=MAIN; type=ST; box=100",
                "JOHN SMITH / , RR 3 | addressee=JOHN SMITH; route=3",
                "123 MAIN ST / , TOWER B | building=TOWER B; number=123; name=MAIN; type=ST",
                "- LARKSPUR TOWER / 123 MAIN ST | building=LARKSPUR TOWER; number=123; name=MAIN; type=ST",
                "123 MAIN ST / - 2ND FLOOR | unit=2; floor=2; number=123; name=MAIN; type=ST",
                "123 MAIN ST / - FLOOR 5 | unit=5; floor=5; number=123; name=MAIN; type=ST",
                "- SUITE 5 / 123 MAIN ST | unit=5; number=123; name=MAIN; type=ST",
                "JOHN SMITH / - 123 / MAIN ST | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                // Behind a character that is dropped everywhere
                "#- SUITE 5 / 123 MAIN ST | unit=5; number=123; name=MAIN; type=ST",
                "*-PO BOX: 100 | box=100",
                // On the lines of the city
                "JOHN SMITH / 123 MAIN ST / TORONTO / , ON / - M5V 2Y7 | addressee=JOHN SMITH; number=123; name=MAIN; type=ST",
                "123 RUE PRINCIPALE / - MONTRÉAL QC H2X 1Y4 | number=123; name=PRINCIPALE; type=RUE",
                // The whole address on one line
                ", 123 MAIN ST, TORONTO ON M5V 2Y7 | number=123; name=MAIN; type=ST",
                "-, BUILDING 7 PO BOX 100, TORONTO ON M5V 2Y7 | building=BUILDING 7; box=100",
                // Everywhere else it is part of the line
                "SMITH, JOHN / 123 MAIN ST | addressee=SMITH , JOHN; number=123; name=MAIN; type=ST"
            })
    @DisplayName("It is left out, and the rest of the line is read")
    void leavesItOut(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {",", ", ", "-", "- ", "--- ", ".", ". ", ", , ", "-, . "})
    @DisplayName("In front of any line, or on a line of its own, it changes nothing")
    void changesNothing(String punctuation) {
        List<List<String>> addresses = List.of(
                List.of("JOHN SMITH", "APT 4", "123 MAIN ST", "TORONTO ON M5V 2Y7"),
                List.of("ACME WIDGETS INC", "C/O BOB JONES", "4-123 MAIN ST W", "PO BOX 100", "TORONTO", "ON M5V 2Y7"),
                List.of("JEAN ROY", "123 RUE PRINCIPALE, APP 4", "CP 100 SUCC A", "MONTRÉAL QC H2X 1Y4"),
                List.of("LARKSPUR TOWER", "12TH FLOOR", "2200 KINGSWAY", "VANCOUVER BC V5N 2T7", "CANADA"),
                List.of("JOHN SMITH", "SITE 6 COMP 10", "RR 8", "CALGARY AB T2J 2T9"),
                List.of("JOHN SMITH", "GD STN A", "TORONTO ON M5W 1A1"));
        for (List<String> lines : addresses) {
            var plain = parser.parseAddress(String.join("\n", lines)).components();
            for (int i = 0; i <= lines.size(); i++) {
                List<String> ownLine = new ArrayList<>(lines);
                ownLine.add(i, punctuation);
                assertThat(parser.parseAddress(String.join("\n", ownLine)).components())
                        .as("%s", ownLine)
                        .isEqualTo(plain);
                if (i == lines.size()) continue;

                List<String> inFront = new ArrayList<>(lines);
                inFront.set(i, punctuation + lines.get(i));
                assertThat(parser.parseAddress(String.join("\n", inFront)).components())
                        .as("%s", inFront)
                        .isEqualTo(plain);
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "4 / -123 MAIN ST | unit=4; number=123; name=MAIN; type=ST",
                "JOHN SMITH / 4 / - 123 MAPLE COURT | addressee=JOHN SMITH; unit=4; number=123; name=MAPLE; type=COURT",
                "4 / -123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | unit=4; number=123; name=PRINCIPALE; type=RUE",
                "4 / -123 / MAIN ST | unit=4; number=123; name=MAIN; type=ST",
                "10123 / -99 ST NW / EDMONTON AB T5J 0H1 | number=10123; name=99; type=ST; direction=NW; city=EDMONTON",
                // Only a hyphen joins a pair, and only to a number alone
                "4 / , 123 MAIN ST | number=123; name=MAIN; type=ST",
                "SUITE 4 / -123 MAIN ST | unit=4; number=123; name=MAIN; type=ST",
                "PO BOX 100 / -123 MAIN ST | number=123; name=MAIN; type=ST; box=100",
                "4 / - MAIN ST | number=4; name=MAIN; type=ST",
                "JOHN SMITH / 4 / - BOB JONES / 123 MAIN ST | addressee=JOHN SMITH; careOf=BOB JONES; number=123; name=MAIN; type=ST",
                "LARKSPUR / -123 MAIN ST | addressee=LARKSPUR; number=123; name=MAIN; type=ST"
            })
    @DisplayName("A hyphen between a number and the number on the next line joins the two into a pair")
    void joinsPair(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "123 MAIN ST / - 4 | addressee=- 4; number=123; name=MAIN; type=ST",
                "- 123 MAIN ST / - 4 | addressee=- 4; number=123; name=MAIN; type=ST",
                "JOHN SMITH / 123 MAIN ST / , 4B | addressee=JOHN SMITH; careOf=, 4B; number=123; name=MAIN; type=ST",
                "JOHN SMITH / 123 MAIN ST / . 4-5 | addressee=JOHN SMITH; careOf=. 4-5; number=123; name=MAIN; type=ST"
            })
    @DisplayName("Known limit: beside a street, punctuation and a number alone are kept as a name")
    void keepsNumberAlone(String address, String fields) {
        assertFields(address, fields);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                ",\nTORONTO ON M5V 2Y7",
                "TORONTO ON M5V 2Y7\n.",
                "-\nTORONTO\nON M5V 2Y7",
                ",\n,\nTORONTO ON M5V 2Y7"
            })
    @DisplayName("When only the city line is left, it is still read as the city line")
    void readsCityLineAlone(String address) {
        var c = parser.parseAddress(address).components();
        assertThat(AddressFields.of(c)).isEmpty();
        assertThat(c.municipality()).isEqualTo("TORONTO");
        assertThat(c.province()).isEqualTo("ON");
        assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
    }

    @Test
    @DisplayName("When only a name is left, it is the addressee")
    void keepsNameAlone() {
        assertThat(parser.parseAddress("JOHN SMITH\n,").components().addressee())
                .isEqualTo("JOHN SMITH");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {",", "-", ".", "- , .", ",\n,"})
    @DisplayName("Nothing but punctuation gives no field, and strict parsing refuses it")
    void readsNothingFromPunctuation(String address) {
        assertThat(AddressFields.of(parser.parseAddress(address).components())).isEmpty();
        assertThat(parser.parseAddress(address, ParsingStrategy.STRICT).successful())
                .isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {", 123 MAIN ST", "JOHN SMITH\n, RR 3", "- PO BOX 100"})
    @DisplayName("Strict parsing accepts an address whose delivery line starts with punctuation")
    void strictAccepts(String lines) {
        assertThat(parser.parseAddress(lines + "\nTORONTO ON M5V 2Y7", ParsingStrategy.STRICT)
                        .successful())
                .isTrue();
    }

    @Test
    @DisplayName("It is not printed")
    void isNotPrinted() {
        var c = parser.parseAddress("JOHN SMITH\n, 123 MAIN ST\n,\n- PO BOX 100\nTORONTO ON M5V 2Y7")
                .components();
        assertThat(c.getFormattedAddress()).isEqualTo("JOHN SMITH\n123 MAIN ST\nPO BOX 100\nTORONTO ON  M5V 2Y7");
    }

    private void assertFields(String row, String expected) {
        String address = AddressFields.addressOf(row);
        assertThat(AddressFields.of(parser.parseAddress(address).components()))
                .as(row)
                .isEqualTo(expected);
    }
}
