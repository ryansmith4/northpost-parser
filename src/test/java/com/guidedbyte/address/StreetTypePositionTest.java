package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.model.AddressComponents.AddressType;
import com.guidedbyte.address.model.AddressComponents.ParsingMode;
import com.guidedbyte.address.model.AddressComponents.StreetTypePosition;
import com.guidedbyte.address.model.NormalizationStrategy;
import com.guidedbyte.address.parser.AddressComponentVisitor;
import com.guidedbyte.address.service.AddressParserService;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The street type is printed on the side of the name where it was written: {@code 123 RUE PRINCIPALE}, {@code 123 MAIN
 * ST} (issue #158). In an address, {@code /} stands between the lines, and an address with no postal code is followed
 * by a line for Toronto.
 */
@DisplayName("Where The Street Type Is Printed")
class StreetTypePositionTest {

    private static final String MONTREAL = " / MONTRÉAL QC H2X 1Y4";

    private final AddressParserService parser = new AddressParserService();

    private AddressComponents parse(String address) {
        return parser.parseAddress(AddressFields.addressOf(address)).components();
    }

    /** All four methods print {@code street}, with {@code number} in front of it where they print the number. */
    private static void assertPrints(AddressComponents c, String number, String street) {
        String line = number.isEmpty() ? street : number + " " + street;
        assertThat(c.getFullStreetName()).contains(street);
        assertThat(c.getFormattedStreetAddress()).contains(line);
        assertThat(c.getFormattedCivicLine()).contains(line);
        assertThat(c.getFormattedAddress())
                .isEqualTo(line + "\n" + c.getFormattedLastLine().orElseThrow());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // address | position | number | street | street in full form | street abbreviated
                // Before the name
                "123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4   | BEFORE_NAME | 123   | RUE PRINCIPALE | RUE PRINCIPALE        | RUE PRINCIPALE",
                "123 BOUL MAPLE O / MONTRÉAL QC H2X 1Y4     | BEFORE_NAME | 123   | BOUL MAPLE O   | BOULEVARD MAPLE OUEST | BOUL MAPLE O",
                "123 AV DU PARC / MONTRÉAL QC H2X 1Y4       | BEFORE_NAME | 123   | AV DU PARC     | AVENUE DU PARC        | AVE DU PARC",
                "123 CH DE LA TOUR / MONTRÉAL QC H2X 1Y4    | BEFORE_NAME | 123   | CH DE LA TOUR  | CHEMIN DE LA TOUR     | CH DE LA TOUR",
                "123 ROUTE 138 / MONTRÉAL QC H2X 1Y4        | BEFORE_NAME | 123   | ROUTE 138      | ROUTE 138             | RTE 138",
                "123 RANG 5 / MONTRÉAL QC H2X 1Y4           | BEFORE_NAME | 123   | RANG 5         | RANG 5                | RANG 5",
                "123 RANG NORD / MONTRÉAL QC H2X 1Y4        | BEFORE_NAME | 123   | RANG NORD      | RANG NORD             | RANG NORD",
                "123 PLACE MAPLE / MONTRÉAL QC H2X 1Y4      | BEFORE_NAME | 123   | PLACE MAPLE    | PLACE MAPLE           | PL MAPLE",
                "123 AVENUE MAPLE / MONTRÉAL QC H2X 1Y4     | BEFORE_NAME | 123   | AVENUE MAPLE   | AVENUE MAPLE          | AVE MAPLE",
                "5-123 RUE PRINCIPALE O / MONTRÉAL QC H2X 1Y4 | BEFORE_NAME | 5-123 | RUE PRINCIPALE O | RUE PRINCIPALE OUEST | RUE PRINCIPALE O",
                "123 RUE PRINCIPALE APP 4 / MONTRÉAL QC H2X 1Y4 | BEFORE_NAME | 4-123 | RUE PRINCIPALE | RUE PRINCIPALE   | RUE PRINCIPALE",
                "123 / RUE PRINCIPALE O / MONTRÉAL QC H2X 1Y4 | BEFORE_NAME | 123 | RUE PRINCIPALE O | RUE PRINCIPALE OUEST  | RUE PRINCIPALE O",
                // As written, though Canada Post wants the type after an ordinal
                "123 RUE 5E / MONTRÉAL QC H2X 1Y4           | BEFORE_NAME | 123   | RUE 5E         | RUE 5E                | RUE 5E",
                // French outside Quebec
                "123 RUE PRINCIPALE                         | BEFORE_NAME | 123   | RUE PRINCIPALE | RUE PRINCIPALE        | RUE PRINCIPALE",
                // After the name
                "123 5E AVENUE / MONTRÉAL QC H2X 1Y4        | AFTER_NAME  | 123   | 5E AVENUE      | 5E AVENUE             | 5E AVE",
                "123 5E RANG / MONTRÉAL QC H2X 1Y4          | AFTER_NAME  | 123   | 5E RANG        | 5E RANG               | 5E RANG",
                "123 PRINCIPALE RUE / MONTRÉAL QC H2X 1Y4   | AFTER_NAME  | 123   | PRINCIPALE RUE | PRINCIPALE RUE        | PRINCIPALE RUE",
                "123 MAPLE AVE W / MONTRÉAL QC H2X 1Y4      | AFTER_NAME  | 123   | MAPLE AVE W    | MAPLE AVENUE WEST     | MAPLE AVE W",
                "123 MAPLE PLACE / MONTRÉAL QC H2X 1Y4      | AFTER_NAME  | 123   | MAPLE PLACE    | MAPLE PLACE           | MAPLE PL",
                "123 MAIN ST                                | AFTER_NAME  | 123   | MAIN ST        | MAIN STREET           | MAIN ST",
                "123 ST CLAIR ST                            | AFTER_NAME  | 123   | ST CLAIR ST    | ST CLAIR STREET       | ST CLAIR ST",
                "123 AVENUE RD                              | AFTER_NAME  | 123   | AVENUE RD      | AVENUE ROAD           | AVENUE RD",
                "123 MAPLE GROVE RD                         | AFTER_NAME  | 123   | MAPLE GROVE RD | MAPLE GROVE ROAD      | MAPLE GROVE RD",
                "10123 99 ST NW / EDMONTON AB T5J 1A1       | AFTER_NAME  | 10123 | 99 ST NW       | 99 STREET NORTHWEST   | 99 ST NW",
                // The direction goes last, wherever it was written
                "123 E MAPLE ST                             | AFTER_NAME  | 123   | MAPLE ST E     | MAPLE STREET EAST     | MAPLE ST E",
                "123 KING W ST                              | AFTER_NAME  | 123   | KING ST W      | KING STREET WEST      | KING ST W",
                "123 MAPLE O RUE / MONTRÉAL QC H2X 1Y4 | AFTER_NAME | 123 | MAPLE RUE O | MAPLE RUE OUEST | MAPLE RUE O",
                // A word of the name
                "123 AVENUE P / SASKATOON SK S7K 1J5        | IN_NAME     | 123   | AVENUE P       | AVENUE P              | AVENUE P",
                "123 AV P N / SASKATOON SK S7K 1J5          | IN_NAME     | 123   | AV P N         | AV P NORTH            | AV P N",
                "123 AVENUE 5E / MONTRÉAL QC H2X 1Y4        | IN_NAME     | 123   | AVENUE 5E      | AVENUE 5E             | AVENUE 5E",
                // No type
                "123 GRANDE ALLÉE O / MONTRÉAL QC H2X 1Y4   | NONE        | 123   | GRANDE ALLÉE O | GRANDE ALLÉE OUEST    | GRANDE ALLÉE O",
                "123 HIGHWAY 7                              | NONE        | 123   | HIGHWAY 7      | HIGHWAY 7             | HIGHWAY 7",
                "123 RUE / MONTRÉAL QC H2X 1Y4              | NONE        | 123   | RUE            | RUE                   | RUE"
            })
    @DisplayName("All four methods print the type where it was written, also after normalize()")
    void shouldPrintTypeWhereWritten(
            String address,
            StreetTypePosition position,
            String number,
            String street,
            String full,
            String abbreviated) {
        var parsed = parse(address);

        assertThat(parsed.streetTypePosition()).isEqualTo(position);
        assertPrints(parsed, number, street);

        var fullForm = parsed.normalize(NormalizationStrategy.FULL_FORM);
        assertThat(fullForm.streetTypePosition()).isEqualTo(position);
        assertPrints(fullForm, number, full);

        var abbreviatedForm = parsed.normalize(NormalizationStrategy.ABBREVIATED);
        assertThat(abbreviatedForm.streetTypePosition()).isEqualTo(position);
        assertPrints(abbreviatedForm, number, abbreviated);

        assertThat(parser.parseAddress(parsed.getFormattedAddress()).components())
                .as("the printed address, read again")
                .isEqualTo(parsed);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "5-123 RUE PRINCIPALE E | BEFORE_NAME | 5-123 | RUE PRINCIPALE E",
                "123 GRANDE ALLÉE E     | NONE        | 123   | GRANDE ALLÉE E"
            })
    @DisplayName("The direction E after a French street is printed as written")
    void shouldPrintFrenchStreetWithDirectionE(
            String address, StreetTypePosition position, String number, String street) {
        var parsed = parse(address + MONTREAL);
        assertThat(parsed.streetTypePosition()).isEqualTo(position);
        assertPrints(parsed, number, street);
        assertThat(parser.parseAddress(parsed.getFormattedAddress()).components())
                .isEqualTo(parsed);
    }

    @Test
    @DisplayName("A street with no number prints its type where it was written")
    void shouldPrintStreetWithoutNumber() {
        for (String street : List.of("RUE PRINCIPALE", "MAIN ST", "MAPLE AVENUE", "AVENUE DU PARC")) {
            var parsed = parse("JOHN SMITH / " + street + MONTREAL);
            assertThat(parsed.getFullStreetName()).contains(street);
            assertThat(parsed.getFormattedAddress()).startsWith("JOHN SMITH\n" + street + "\n");
        }
    }

    @Test
    @DisplayName("Every French type is printed as written, before the name and after it")
    void shouldPrintEveryFrenchTypeAsWritten() throws ReflectiveOperationException {
        for (String type : parserTypes("STREET_TYPES_FR")) {
            for (String direction : List.of("", " O", " NORD")) {
                for (String street : List.of(
                        type + " PRINCIPALE",
                        type + " DES ÉRABLES",
                        type + " DE LA MONTAGNE",
                        "MAPLE " + type,
                        "5E " + type)) {
                    String line = "123 " + street + direction;
                    var parsed = parse(line + MONTREAL);
                    assertThat(parsed.streetType()).as(line).isEqualTo(type);
                    assertThat(parsed.getFormattedStreetAddress()).contains(line);
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "123 RUE PRINCIPALE / 456 MAPLE ST | AFTER_NAME  | 456 MAPLE ST",
                "456 MAPLE ST / 123 RUE PRINCIPALE | BEFORE_NAME | 123 RUE PRINCIPALE",
                // Only one of the two is a complete street
                "100 KING ST W / 88 QUEEN E        | AFTER_NAME  | 100 KING ST W",
                "88 QUEEN / 123 RUE PRINCIPALE     | BEFORE_NAME | 123 RUE PRINCIPALE"
            })
    @DisplayName("Of two street lines, the one that is the street gives the position")
    void shouldTakePositionFromStreetLine(String address, StreetTypePosition position, String printed) {
        var parsed = parse(address);
        assertThat(parsed.streetTypePosition()).isEqualTo(position);
        assertThat(parsed.getFormattedStreetAddress()).contains(printed);
    }

    @Test
    @DisplayName("Known limit: a unit in front of an avenue named by a direction is not read again as a unit")
    void knownLimitAvenueNamedByDirection() {
        var parsed = parse("123 AVENUE EST / SUITE 900" + MONTREAL);
        assertThat(AddressFields.of(parsed)).isEqualTo("unit=900; number=123; name=EST; type=AVENUE");
        assertThat(parsed.getFormattedStreetAddress()).contains("900-123 AVENUE EST");

        var again = parser.parseAddress(parsed.getFormattedAddress()).components();
        assertThat(AddressFields.of(again)).isEqualTo("number=900; name=123; type=AVENUE; direction=EST");
    }

    // ---- Addresses made with the builder or a constructor ----

    private static AddressComponents.Builder street(String name, String type) {
        return AddressComponents.builder().streetName(name).streetType(type);
    }

    /** A list of street types of the parser. The model has its own list of the French ones, which has to agree. */
    private static Set<String> parserTypes(String field) throws ReflectiveOperationException {
        var types = AddressComponentVisitor.class.getDeclaredField(field);
        types.setAccessible(true);
        var found = new TreeSet<String>();
        for (Object type : (Set<?>) types.get(null)) found.add((String) type);
        return found;
    }

    @Test
    @DisplayName("Without a position, the types that only French uses go before the name, and all others after it")
    void shouldPutFrenchOnlyTypesFirst() throws ReflectiveOperationException {
        var english = parserTypes("STREET_TYPES_EN");
        var onlyFrench = parserTypes("STREET_TYPES_FR");
        onlyFrench.removeAll(english);
        assertThat(onlyFrench).contains("RUE", "CHEMIN", "BOUL").doesNotContain("AVENUE", "PLACE");

        for (String type : onlyFrench) {
            assertThat(street("MAPLE", type).build().getFullStreetName()).contains(type + " MAPLE");
        }
        for (String type : english) {
            assertThat(street("MAPLE", type).build().getFullStreetName()).contains("MAPLE " + type);
        }
        assertThat(street("maple", "rue").build().getFullStreetName()).contains("RUE MAPLE");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"E", "È", "ER", "RE", "ERE", "ÈRE", "IERE", "IÈRE", "EME", "ÈME", "IEME", "IÈME"})
    @DisplayName("Without a position, a French type goes after an ordinal number")
    void shouldPutTypeAfterOrdinal(String ending) {
        for (String name : List.of("5" + ending, "5 " + ending, "12" + ending)) {
            assertThat(street(name, "RANG").build().getFullStreetName()).contains(name + " RANG");
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"5", "138", "5E NORD", "E", "DU 5E", "5A"})
    @DisplayName("Without a position, a French type goes before a name that only looks like an ordinal number")
    void shouldPutTypeBeforeOtherNumbers(String name) {
        assertThat(street(name, "RANG").build().getFullStreetName()).contains("RANG " + name);
    }

    @Test
    @DisplayName("A position that is given is used")
    void shouldUseGivenPosition() {
        assertThat(street("MAPLE", "AVENUE")
                        .streetTypePosition(StreetTypePosition.BEFORE_NAME)
                        .build())
                .returns("AVENUE MAPLE", c -> c.getFullStreetName().orElseThrow());
        assertThat(street("PRINCIPALE", "RUE")
                        .streetTypePosition(StreetTypePosition.AFTER_NAME)
                        .build())
                .returns("PRINCIPALE RUE", c -> c.getFullStreetName().orElseThrow());
        assertThat(street("AVENUE P", "AVENUE")
                        .streetDirection("N")
                        .streetTypePosition(StreetTypePosition.IN_NAME)
                        .build())
                .returns("AVENUE P N", c -> c.getFullStreetName().orElseThrow());
    }

    @Test
    @DisplayName("The position is never null, and NONE only when there is no type")
    void shouldFillPosition() {
        assertThat(street("MAPLE", "ST").streetTypePosition(null).build().streetTypePosition())
                .isEqualTo(StreetTypePosition.AFTER_NAME);
        assertThat(street("MAPLE", "ST")
                        .streetTypePosition(StreetTypePosition.NONE)
                        .build()
                        .streetTypePosition())
                .isEqualTo(StreetTypePosition.AFTER_NAME);
        assertThat(street("MAPLE", "RUE")
                        .streetTypePosition(StreetTypePosition.NONE)
                        .build()
                        .streetTypePosition())
                .isEqualTo(StreetTypePosition.BEFORE_NAME);
        assertThat(street("MAPLE", "")
                        .streetTypePosition(StreetTypePosition.BEFORE_NAME)
                        .build())
                .isEqualTo(street("MAPLE", null).build())
                .returns(StreetTypePosition.NONE, AddressComponents::streetTypePosition);
    }

    @Test
    @DisplayName("normalize() leaves the type on its side when the full form is an English type too")
    void shouldKeepSideWhenTypeChanges() {
        for (String type : List.of("BOUL", "BL")) {
            assertThat(street("MAPLE", type)
                            .build()
                            .normalize(NormalizationStrategy.FULL_FORM)
                            .getFullStreetName())
                    .contains("BOULEVARD MAPLE");
        }
    }

    @Test
    @DisplayName("A parsed address equals the same address made without a position")
    void shouldEqualAddressMadeWithoutPosition() {
        for (var expected : List.of(street("MAIN", "ST"), street("PRINCIPALE", "RUE"), street("5E", "AVENUE"))) {
            var made = expected.streetNumber("123")
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7")
                    .addressType(AddressType.CIVIC)
                    .isComplete(true)
                    .build();
            assertThat(parse(made.getFormattedStreetAddress().orElseThrow())).isEqualTo(made);
        }
    }

    @Test
    @DisplayName("Two addresses that differ only in the position are not equal, and their text shows it")
    void shouldTellPositionsApart() {
        var before = parse("123 AVENUE MAPLE" + MONTREAL);
        var after = parse("123 MAPLE AVENUE" + MONTREAL);

        assertThat(AddressFields.of(before)).isEqualTo(AddressFields.of(after));
        assertThat(before).isNotEqualTo(after);
        assertThat(before.toString()).contains("streetType='AVENUE', streetTypePosition=BEFORE_NAME, ");
        assertThat(after.toString()).contains("streetType='AVENUE', streetTypePosition=AFTER_NAME, ");
        assertThat(parse("123 BROADWAY").toString()).doesNotContain("streetTypePosition");
    }

    @Test
    @DisplayName("The constructor without a position follows the rule for an address made without one")
    void shouldFillPositionInOldConstructor() {
        assertThat(oldConstructor("PRINCIPALE", "RUE").getFormattedStreetAddress())
                .contains("123 RUE PRINCIPALE O");
        assertThat(oldConstructor("5E", "RUE").getFormattedStreetAddress()).contains("123 5E RUE O");
        assertThat(oldConstructor("MAPLE", "AVE").getFormattedStreetAddress()).contains("123 MAPLE AVE O");
    }

    private static AddressComponents oldConstructor(String name, String type) {
        return new AddressComponents(
                "",
                "",
                "",
                "123",
                name,
                type,
                "O",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                AddressType.CIVIC,
                ParsingMode.LENIENT,
                false);
    }
}
