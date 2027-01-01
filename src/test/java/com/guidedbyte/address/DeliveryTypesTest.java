package com.guidedbyte.address;

import static com.guidedbyte.address.model.AddressComponents.AddressType.CIVIC;
import static com.guidedbyte.address.model.AddressComponents.AddressType.GENERAL_DELIVERY;
import static com.guidedbyte.address.model.AddressComponents.AddressType.INCOMPLETE;
import static com.guidedbyte.address.model.AddressComponents.AddressType.MIXED;
import static com.guidedbyte.address.model.AddressComponents.AddressType.POSTAL_BOX;
import static com.guidedbyte.address.model.AddressComponents.AddressType.RURAL_ROUTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.model.AddressComponents.AddressType;
import com.guidedbyte.address.model.AddressComponents.ParsingMode;
import com.guidedbyte.address.model.NormalizationStrategy;
import com.guidedbyte.address.service.AddressParserService;
import com.guidedbyte.address.service.AddressParserService.ParsingStrategy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Which delivery types an address has, the one word that sums them up, and the lines printed for them (issue #116). In
 * an address, {@code /} stands between the lines. The addresses are invented, and a person wrote the expected values.
 */
@DisplayName("Delivery Types")
class DeliveryTypesTest {

    private static final String CITY = "TORONTO ON M5V 2Y7";

    private final AddressParserService parser = new AddressParserService();

    private AddressParserService.ParsingResult parse(List<String> lines, ParsingStrategy strategy) {
        return parser.parseAddress("JOHN SMITH\n" + String.join("\n", lines) + "\n" + CITY, strategy);
    }

    private static List<String> split(String text, String separator) {
        return text == null ? List.of() : List.of(text.trim().split(separator));
    }

    private static Set<AddressType> types(String names) {
        var types = new LinkedHashSet<AddressType>();
        split(names, ", ").forEach(name -> types.add(AddressType.valueOf(name)));
        return types;
    }

    private static AddressType summary(Set<AddressType> types) {
        if (types.isEmpty()) return INCOMPLETE;
        return types.size() == 1 ? types.iterator().next() : MIXED;
    }

    /** The set, in its order, its summary, and every line between the name and the city. */
    private static void assertDelivery(AddressComponents c, Set<AddressType> types, List<String> printed) {
        assertThat(c.deliveryTypes()).containsExactlyElementsOf(types);
        assertThat(c.addressType()).isEqualTo(summary(types));
        assertThat(c.getFormattedCivicLine().stream().toList())
                .isEqualTo(printed.isEmpty() ? List.of() : List.of(printed.getLast()));
        var lines = new ArrayList<>(List.of("JOHN SMITH"));
        lines.addAll(printed);
        lines.add("TORONTO ON  M5V 2Y7");
        assertThat(c.getFormattedAddress().split("\n")).containsExactlyElementsOf(lines);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // lines | fields | delivery types | printed
                // The table of issue #116
                "123 MAIN ST                       | number=123; name=MAIN; type=ST                   | CIVIC                                            | 123 MAIN ST",
                "123 MAIN ST / PO BOX 100          | number=123; name=MAIN; type=ST; box=100          | CIVIC, POSTAL_BOX                                | 123 MAIN ST / PO BOX 100",
                "123 MAIN ST / RR 2                | number=123; name=MAIN; type=ST; route=2          | CIVIC, RURAL_ROUTE                               | 123 MAIN ST / RR 2",
                "PO BOX 100 / RR 2                 | box=100; route=2                                 | POSTAL_BOX, RURAL_ROUTE                          | RR 2 / PO BOX 100",
                "123 MAIN ST / GD STN A            | number=123; name=MAIN; type=ST                   | CIVIC, GENERAL_DELIVERY                          | 123 MAIN ST / GENERAL DELIVERY",
                // The other pairs, three and all four
                "PO BOX 100 / GD STN A             | box=100                                          | POSTAL_BOX, GENERAL_DELIVERY                     | PO BOX 100 / GENERAL DELIVERY",
                "RR 2 / GD STN A                   | route=2                                          | RURAL_ROUTE, GENERAL_DELIVERY                    | RR 2 / GENERAL DELIVERY",
                "123 MAIN ST / RR 2 / PO BOX 100   | number=123; name=MAIN; type=ST; box=100; route=2 | CIVIC, POSTAL_BOX, RURAL_ROUTE                   | 123 MAIN ST / RR 2 / PO BOX 100",
                "GD / 123 MAIN ST / PO BOX 100 / RR 2 | number=123; name=MAIN; type=ST; box=100; route=2 | CIVIC, POSTAL_BOX, RURAL_ROUTE, GENERAL_DELIVERY | 123 MAIN ST / RR 2 / PO BOX 100 / GENERAL DELIVERY",
                // One type
                "PO BOX 100                        | box=100                                          | POSTAL_BOX                                       | PO BOX 100",
                "RR 2                              | route=2                                          | RURAL_ROUTE                                      | RR 2",
                "GD STN A                          |                                                  | GENERAL_DELIVERY                                 | GENERAL DELIVERY",
                // A street with no number, and one that starts with a unit word
                "MAIN ST / PO BOX 100              | name=MAIN; type=ST; box=100                      | CIVIC, POSTAL_BOX                                | MAIN ST / PO BOX 100",
                "TOWER HILL RD / PO BOX 100        | name=TOWER HILL; type=RD; box=100                | CIVIC, POSTAL_BOX                                | TOWER HILL RD / PO BOX 100",
                // A street number alone is a street too
                "123                               | number=123                                       | CIVIC                                            | 123",
                "123 / PO BOX 100                  | number=123; box=100                              | CIVIC, POSTAL_BOX                                | 123 / PO BOX 100",
                "123 / RR 2                        | number=123; route=2                              | CIVIC, RURAL_ROUTE                               | 123 / RR 2",
                "123 / GD                          | number=123                                       | CIVIC, GENERAL_DELIVERY                          | 123 / GENERAL DELIVERY",
                // French
                "123 RUE PRINCIPALE / CP 100       | number=123; name=PRINCIPALE; type=RUE; box=100   | CIVIC, POSTAL_BOX                                | 123 RUE PRINCIPALE / PO BOX 100",
                "123 RUE PRINCIPALE / PR SUCC A    | number=123; name=PRINCIPALE; type=RUE            | CIVIC, GENERAL_DELIVERY                          | 123 RUE PRINCIPALE / GENERAL DELIVERY",
                // A unit, which is printed on the street line
                "APT5 123 MAIN ST / PO BOX 100     | unit=5; number=123; name=MAIN; type=ST; box=100  | CIVIC, POSTAL_BOX                                | 5-123 MAIN ST / PO BOX 100",
                "APT 5 / 123 MAIN ST / RR 2        | unit=5; number=123; name=MAIN; type=ST; route=2  | CIVIC, RURAL_ROUTE                               | 5-123 MAIN ST / RR 2",
                "5-123 MAIN ST / PO BOX 100        | unit=5; number=123; name=MAIN; type=ST; box=100  | CIVIC, POSTAL_BOX                                | 5-123 MAIN ST / PO BOX 100",
                // A building and a floor stand above the delivery lines
                "TOWER B / 123 MAIN ST / PO BOX 100 | building=TOWER B; number=123; name=MAIN; type=ST; box=100 | CIVIC, POSTAL_BOX                      | TOWER B / 123 MAIN ST / PO BOX 100"
            })
    @DisplayName("An address has the type of each delivery line, in any order of the lines, and prints them all")
    void shouldGiveEveryDeliveryType(String address, String fields, String typeNames, String printed) {
        var lines = new ArrayList<>(split(address, " +/ +"));
        for (int order = 0; order < 2; order++) {
            for (var strategy : ParsingStrategy.values()) {
                var result = parse(lines, strategy);
                var c = result.components();
                assertThat(AddressFields.of(c))
                        .isEqualTo("addressee=JOHN SMITH" + (fields == null ? "" : "; " + fields));
                assertDelivery(c, types(typeNames), split(printed, " +/ +"));
                // A street number alone is not enough to send mail to
                boolean complete = !address.equals("123");
                assertThat(c.isComplete()).isEqualTo(complete);
                assertThat(result.successful()).isEqualTo(complete || strategy != ParsingStrategy.STRICT);
                if (complete && c.hasStreetNumber())
                    assertThat(result.warnings()).isEmpty();

                var again = parser.parseAddress(c.getFormattedAddress(), strategy);
                assertThat(again.components()).isEqualTo(c);
            }
            Collections.reverse(lines);
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // lines | delivery types | printed | enough to send mail to
                "123 MAIN ST / PO BOX   | CIVIC, POSTAL_BOX             | 123 MAIN ST      | true",
                "123 MAIN ST / CP       | CIVIC, POSTAL_BOX             | 123 MAIN ST      | true",
                "123 MAIN ST / RR       | CIVIC, RURAL_ROUTE            | 123 MAIN ST      | true",
                "PO BOX 100 / RR        | POSTAL_BOX, RURAL_ROUTE       | PO BOX 100       | true",
                "RR 2 / PO BOX          | POSTAL_BOX, RURAL_ROUTE       | RR 2             | true",
                "GD STN A / PO BOX      | POSTAL_BOX, GENERAL_DELIVERY  | GENERAL DELIVERY | true",
                "GD STN A / RR          | RURAL_ROUTE, GENERAL_DELIVERY | GENERAL DELIVERY | true",
                "PO BOX                 | POSTAL_BOX                    |                  | false",
                "RR                     | RURAL_ROUTE                   |                  | false",
                "PO BOX / RR            | POSTAL_BOX, RURAL_ROUTE       |                  | false"
            })
    @DisplayName("A box or a route with no number is in the set, and the other delivery lines are printed without it")
    void shouldKeepTypeOfLineWithoutNumber(String address, String typeNames, String printed, boolean complete) {
        var lines = new ArrayList<>(split(address, " +/ +"));
        for (int order = 0; order < 2; order++) {
            for (var strategy : ParsingStrategy.values()) {
                var result = parse(lines, strategy);
                assertThat(result.components().postalBoxNumber()
                                + result.components().ruralRoute())
                        .isEqualTo(address.replaceAll("^\\d+|\\D", ""));
                assertDelivery(result.components(), types(typeNames), split(printed, " +/ +"));
                assertThat(result.components().isComplete()).isEqualTo(complete);
                assertThat(result.successful()).isEqualTo(complete || strategy != ParsingStrategy.STRICT);
                // Strict names the delivery address as missing only when there is none to send mail to
                assertThat(result.errors().contains("Missing delivery address"))
                        .isEqualTo(!complete && strategy == ParsingStrategy.STRICT);
            }
            Collections.reverse(lines);
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "SUITE 5 / PO BOX 100               | POSTAL_BOX       | PO BOX 100",
                "PO BOX 100 / SUITE 5               | POSTAL_BOX       | PO BOX 100",
                "SUITE 5 / GD STN A                 | GENERAL_DELIVERY | GENERAL DELIVERY",
                "BUILDING 7 / PO BOX 100            | POSTAL_BOX       | BUILDING 7 / PO BOX 100",
                "12TH FLOOR / RR 2                  | RURAL_ROUTE      | FLOOR 12 / RR 2",
                "C/O JANE ROY / PO BOX 100          | POSTAL_BOX       | C/O JANE ROY / PO BOX 100",
                "TOWN CENTRE / PO BOX 100           | POSTAL_BOX       | C/O TOWN CENTRE / PO BOX 100",
                "GD HOLDINGS LTD / PO BOX 100       | POSTAL_BOX       | C/O GD HOLDINGS LTD / PO BOX 100",
                "SITE 6 COMP 10 RR 2                | RURAL_ROUTE      | RR 2",
                "SITE 6 COMP 10 / GD                | GENERAL_DELIVERY | GENERAL DELIVERY"
            })
    @DisplayName("A unit, a building, a floor, a name or a site beside a delivery line is no delivery type")
    void shouldNotCountOtherLines(String address, String typeNames, String printed) {
        var c = parse(split(address, " +/ +"), ParsingStrategy.STRICT).components();
        assertThat(c.deliveryTypes()).containsExactlyElementsOf(types(typeNames));
        assertThat(c.addressType()).isEqualTo(AddressType.valueOf(typeNames));
        assertThat(c.getFormattedAddress())
                .isEqualTo("JOHN SMITH\n" + printed.replace(" / ", "\n") + "\nTORONTO ON  M5V 2Y7");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                // a line that can be a name | beside | delivery types
                "CP HOTELS     |               | POSTAL_BOX",
                "CP HOTELS     | 123 MAIN ST   | CIVIC",
                "CP HOTELS     | GD STN A      | GENERAL_DELIVERY",
                "CP HOTELS     | RR 2          | RURAL_ROUTE",
                "CP HOTELS     | PO BOX 100    | POSTAL_BOX",
                "BOX, LARKSPUR | 123 MAIN ST   | CIVIC",
                "CP - HOTELS   | 123 MAIN ST   | CIVIC",
                "RR SMITH      |               | RURAL_ROUTE",
                "RR SMITH      | 123 MAIN ST   | CIVIC",
                "R. R. SMITH   | 123 MAIN ST   | CIVIC",
                "RR SMITH      | PO BOX 100    | POSTAL_BOX",
                // No name: a number with a letter, a letter, a station, or the box words alone
                "PO BOX B12    | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "PO BOX 12B    | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "PO BOX C      | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "PO BOX C.     | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "PO BOX STN A  | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "CP, SUCC A    | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "CASE POSTALE  | 123 MAIN ST   | CIVIC, POSTAL_BOX",
                "RR STN A      | 123 MAIN ST   | CIVIC, RURAL_ROUTE",
                "R. R.         | 123 MAIN ST   | CIVIC, RURAL_ROUTE"
            })
    @DisplayName("A box or route line with a word and no number can be a name, and counts only when nothing else does")
    void shouldNotCountNameLikeBox(String line, String beside, String typeNames) {
        for (var lines :
                beside == null ? List.of(List.of(line)) : List.of(List.of(line, beside), List.of(beside, line))) {
            var c = parse(lines, ParsingStrategy.LENIENT).components();
            assertThat(c.deliveryTypes()).as("%s", lines).containsExactlyElementsOf(types(typeNames));
            assertThat(c.addressType()).as("%s", lines).isEqualTo(summary(types(typeNames)));
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"APT 4", "JANE ROY", "SITE 6 COMP 10", "TOWER B"})
    @DisplayName("An address with no delivery line has no delivery type and is incomplete")
    void shouldHaveNoTypeWithoutDeliveryLine(String line) {
        var c = parse(List.of(line), ParsingStrategy.LENIENT).components();
        assertThat(c.deliveryTypes()).isEmpty();
        assertThat(c.addressType()).isEqualTo(INCOMPLETE);
        assertThat(c.getFormattedCivicLine()).isEmpty();

        var failed = parser.parseAddress("").components();
        assertThat(failed.deliveryTypes()).isEmpty();
        assertThat(failed.addressType()).isEqualTo(INCOMPLETE);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "JOHN SMITH, 123 MAIN ST, PO BOX 100, TORONTO ON M5V 2Y7        | CIVIC, POSTAL_BOX",
                "JOHN SMITH, 123 MAIN ST, RR 2, TORONTO ON M5V 2Y7              | CIVIC, RURAL_ROUTE",
                "JOHN SMITH, PO BOX 100, GD, TORONTO ON M5V 2Y7                 | POSTAL_BOX, GENERAL_DELIVERY",
                "123 MAIN ST, PO BOX 100, TORONTO ON M5V 2Y7                    | CIVIC, POSTAL_BOX",
                "123 MAIN ST, TORONTO ON M5V 2Y7                                | CIVIC"
            })
    @DisplayName("An address on one line with commas has the same types")
    void shouldGiveTypesOfOneLine(String address, String typeNames) {
        var c = parser.parseAddress(address).components();
        assertThat(c.deliveryTypes()).containsExactlyElementsOf(types(typeNames));
        assertThat(c.addressType()).isEqualTo(summary(types(typeNames)));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "CP HOTELS 2000 / 123 MAIN ST | CIVIC, POSTAL_BOX  | 123 MAIN ST / PO BOX 2000",
                "RR SMITH 2000 / 123 MAIN ST  | CIVIC, RURAL_ROUTE | 123 MAIN ST / RR 2000",
                "JANE LANE / PO BOX 100       | CIVIC, POSTAL_BOX  | JANE LANE / PO BOX 100"
            })
    @DisplayName("Known limit: a name read as a box, a route or a street adds its type")
    void shouldStillCountNameReadAsDeliveryLine(String address, String typeNames, String printed) {
        var c = parse(split(address, " +/ +"), ParsingStrategy.LENIENT).components();
        assertDelivery(c, types(typeNames), split(printed, " +/ +"));
    }

    @Test
    @DisplayName("Known limit: a printed unit with a letter and no name above it is read again as a name")
    void shouldStillReadPrintedUnitWithLetterAsName() {
        var c = parser.parseAddress("UNIT B\n123 MAIN ST\nPO BOX 100\n" + CITY).components();
        assertThat(c.deliveryTypes()).containsExactly(CIVIC, POSTAL_BOX);
        assertThat(c.getFormattedAddress()).startsWith("B-123 MAIN ST\nPO BOX 100\n");

        var again = parser.parseAddress(c.getFormattedAddress()).components();
        assertThat(again.addressee()).isEqualTo("B-123 MAIN ST");
        assertThat(again.deliveryTypes()).containsExactly(POSTAL_BOX);
    }

    /** Canada Post's "Postal Box address with civic address" and "Rural Route address with civic address". */
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {"PO BOX 100 STN A | 100 | | POSTAL_BOX", "RR 2 | | 2 | RURAL_ROUTE"})
    @DisplayName("Canada Post's two forms with a street above the box or the route: every field, and no warning")
    void shouldReadCanadaPostForms(String line, String box, String route, AddressType type) {
        for (var strategy : ParsingStrategy.values()) {
            var result = parse(List.of("123 MAIN ST", line), strategy);
            var expected = AddressComponents.builder()
                    .addressee("JOHN SMITH")
                    .streetNumber("123")
                    .streetName("MAIN")
                    .streetType("ST")
                    .postalBoxNumber(box)
                    .ruralRoute(route)
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7")
                    .parsingMode(strategy == ParsingStrategy.LENIENT ? ParsingMode.LENIENT : ParsingMode.STRICT)
                    .isComplete(true)
                    .build();

            assertThat(result.components()).isEqualTo(expected);
            assertThat(result.components().deliveryTypes()).containsExactly(CIVIC, type);
            assertThat(result.components().addressType()).isEqualTo(MIXED);
            assertThat(result.successful()).isTrue();
            assertThat(result.errors()).isEmpty();
            assertThat(result.warnings()).isEmpty();
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"GD STN A\nPO BOX", "GD STN A\n123 MAIN ST", "RR\nGD STN A"})
    @DisplayName("Strict names what is missing, and not the delivery address when one of several lines gives it")
    void shouldNotMissGeneralDeliveryBesideAnotherLine(String lines) {
        var result = parser.parseAddress("JOHN SMITH\n" + lines + "\nTORONTO ON", ParsingStrategy.STRICT);
        assertThat(result.successful()).isFalse();
        assertThat(result.errors())
                .containsExactly("Address is not complete for mailing purposes", "Missing postal code");
    }

    @Test
    @DisplayName("A caller cannot change the set, neither the one they get nor through the one they gave")
    void shouldNotLetCallerChangeSet() {
        var given = EnumSet.of(GENERAL_DELIVERY);
        var built = AddressComponents.builder()
                .streetName("MAIN")
                .deliveryTypes(given)
                .build();
        given.add(RURAL_ROUTE);
        assertThat(built.deliveryTypes()).containsExactly(CIVIC, GENERAL_DELIVERY);

        var parsed = parse(List.of("123 MAIN ST", "PO BOX 100"), ParsingStrategy.LENIENT)
                .components();
        for (var c : List.of(built, parsed)) {
            var types = c.deliveryTypes();
            assertThatThrownBy(() -> types.add(RURAL_ROUTE)).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(() -> types.remove(CIVIC)).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(types::clear).isInstanceOf(UnsupportedOperationException.class);
            var iterator = types.iterator();
            iterator.next();
            assertThatThrownBy(iterator::remove).isInstanceOf(UnsupportedOperationException.class);
            assertThat(c.deliveryTypes()).hasSize(2);
        }
    }

    // ---- Addresses a caller makes ----

    @ParameterizedTest(name = "{0} {1}, box {2}, route {3}, type {4}, set {5}")
    @CsvSource(
            delimiter = '|',
            value = {
                // street number | name | box | route | type given | set given | delivery types
                // No type and no set: the fields say it
                "123 | MAIN |     |   |                  |                            | CIVIC",
                "    | MAIN |     |   |                  |                            | CIVIC",
                "123 |      |     |   |                  |                            | CIVIC",
                "    |      | 100 |   |                  |                            | POSTAL_BOX",
                "    |      |     | 2 |                  |                            | RURAL_ROUTE",
                "123 | MAIN | 100 | 2 |                  |                            | CIVIC, POSTAL_BOX, RURAL_ROUTE",
                "    |      |     |   |                  |                            | ",
                // The type given is added to what the fields say
                "123 | MAIN |     |   | CIVIC            |                            | CIVIC",
                "123 | MAIN | 100 |   | POSTAL_BOX       |                            | CIVIC, POSTAL_BOX",
                "123 | MAIN |     |   | GENERAL_DELIVERY |                            | CIVIC, GENERAL_DELIVERY",
                "    |      |     |   | GENERAL_DELIVERY |                            | GENERAL_DELIVERY",
                "    |      |     |   | POSTAL_BOX       |                            | POSTAL_BOX",
                "    |      |     |   | RURAL_ROUTE      |                            | RURAL_ROUTE",
                "    |      |     |   | CIVIC            |                            | CIVIC",
                // MIXED and INCOMPLETE add nothing
                "123 | MAIN |     |   | MIXED            |                            | CIVIC",
                "    |      |     |   | MIXED            |                            | ",
                "123 | MAIN | 100 |   | INCOMPLETE       |                            | CIVIC, POSTAL_BOX",
                // The set given is added to what the fields say, and the type is then not used
                "123 | MAIN |     |   |                  | GENERAL_DELIVERY           | CIVIC, GENERAL_DELIVERY",
                "123 | MAIN | 100 |   |                  | CIVIC                      | CIVIC, POSTAL_BOX",
                "123 | MAIN |     |   | RURAL_ROUTE      | POSTAL_BOX                 | CIVIC, POSTAL_BOX",
                "    |      |     |   | CIVIC            | GENERAL_DELIVERY, RURAL_ROUTE, POSTAL_BOX | POSTAL_BOX, RURAL_ROUTE, GENERAL_DELIVERY",
                // An empty set is no set
                "123 | MAIN |     |   | GENERAL_DELIVERY | ''                         | CIVIC, GENERAL_DELIVERY"
            })
    @DisplayName("An address made by a caller has the types of its filled fields and those the caller gave")
    void shouldWorkOutTypesForCaller(
            String number, String name, String box, String route, AddressType type, String set, String typeNames) {
        var builder = AddressComponents.builder()
                .streetNumber(number)
                .streetName(name)
                .postalBoxNumber(box)
                .ruralRoute(route);
        if (type != null) builder.addressType(type);
        if (set != null) builder.deliveryTypes(set.isEmpty() ? Set.of() : types(set));
        var c = builder.build();
        assertThat(c.deliveryTypes()).containsExactlyElementsOf(types(typeNames));
        assertThat(c.addressType()).isEqualTo(summary(types(typeNames)));

        if (set == null) {
            var old = new AddressComponents(
                    null,
                    null,
                    null,
                    number,
                    name,
                    null,
                    null,
                    box,
                    route,
                    null,
                    null,
                    null,
                    null,
                    null,
                    type == null ? INCOMPLETE : type,
                    ParsingMode.LENIENT,
                    false);
            assertThat(old).isEqualTo(c);
        }
    }

    @Test
    @DisplayName("MIXED and INCOMPLETE are not delivery types and are refused in a set")
    void shouldRefuseSummaryInSet() {
        for (var type : List.of(MIXED, INCOMPLETE)) {
            var builder = AddressComponents.builder().deliveryTypes(EnumSet.of(CIVIC, type));
            assertThatThrownBy(builder::build)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(type + " is not a delivery type");
        }
    }

    @Test
    @DisplayName("Every combination of delivery types is printed line by line, also after normalize()")
    void shouldPrintEveryCombination() {
        for (int bits = 0; bits < 16; bits++) {
            boolean street = (bits & 1) != 0, route = (bits & 2) != 0, box = (bits & 4) != 0, general = (bits & 8) != 0;
            var c = AddressComponents.builder()
                    .addressee("JOHN SMITH")
                    .unitNumber(street ? "5" : "")
                    .streetNumber(street ? "123" : "")
                    .streetName(street ? "MAIN" : "")
                    .streetType(street ? "ST" : "")
                    .streetDirection(street ? "W" : "")
                    .ruralRoute(route ? "2" : "")
                    .postalBoxNumber(box ? "100" : "")
                    .deliveryTypes(general ? Set.of(GENERAL_DELIVERY) : null)
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7")
                    .build();
            var types = new LinkedHashSet<AddressType>();
            if (street) types.add(CIVIC);
            if (box) types.add(POSTAL_BOX);
            if (route) types.add(RURAL_ROUTE);
            if (general) types.add(GENERAL_DELIVERY);

            assertPrints(c, types, "MAIN ST W");
            assertPrints(c.normalize(NormalizationStrategy.FULL_FORM), types, "MAIN STREET WEST");
            assertPrints(c.normalize(NormalizationStrategy.ABBREVIATED), types, "MAIN ST W");
            assertThat(c.isMailingValid()).isEqualTo(bits != 0);
        }
    }

    private static void assertPrints(AddressComponents c, Set<AddressType> types, String street) {
        var printed = new ArrayList<String>();
        if (types.contains(CIVIC)) printed.add("5-123 " + street);
        if (types.contains(RURAL_ROUTE)) printed.add("RR 2");
        if (types.contains(POSTAL_BOX)) printed.add("PO BOX 100");
        if (types.contains(GENERAL_DELIVERY)) printed.add("GENERAL DELIVERY");
        assertDelivery(c, types, printed);
        assertThat(c.getFullStreetName().stream().toList())
                .isEqualTo(types.contains(CIVIC) ? List.of(street) : List.of());
        assertThat(c.getFormattedStreetAddress().stream().toList())
                .isEqualTo(types.contains(CIVIC) ? List.of("5-123 " + street) : List.of());
    }

    @Test
    @DisplayName("A unit with no street gets no line of its own beside a box")
    void shouldNotPrintUnitWithoutStreet() {
        var c = AddressComponents.builder()
                .unitNumber("5")
                .postalBoxNumber("100")
                .addressType(CIVIC)
                .build();
        assertThat(c.getFormattedAddress()).isEqualTo("PO BOX 100");
    }

    @Test
    @DisplayName("toString() names the delivery types when there is more than one")
    void shouldShowTypesInText() {
        var street = AddressComponents.builder().streetName("MAIN");
        assertThat(street.build().toString()).contains("addressType=CIVIC, parsingMode=");
        assertThat(street.postalBoxNumber("100").build().toString())
                .contains("addressType=MIXED, deliveryTypes=[CIVIC, POSTAL_BOX], parsingMode=");
    }

    @Test
    @DisplayName("Two addresses that differ only in general delivery or in a box with no number are not equal")
    void shouldCompareTypes() {
        var results = new ArrayList<AddressComponents>();
        for (var lines : Arrays.asList(
                List.of("123 MAIN ST"), List.of("123 MAIN ST", "GD STN A"), List.of("123 MAIN ST", "PO BOX"))) {
            results.add(parse(lines, ParsingStrategy.LENIENT).components());
        }
        assertThat(results).doesNotHaveDuplicates();
        assertThat(results)
                .extracting(AddressFields::of)
                .containsOnly("addressee=JOHN SMITH; number=123; name=MAIN; type=ST");
    }
}
