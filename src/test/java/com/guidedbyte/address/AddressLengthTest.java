package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.model.AddressComponents.ParsingMode;
import com.guidedbyte.address.service.AddressParserService;
import com.guidedbyte.address.service.AddressParserService.ParsingResult;
import com.guidedbyte.address.service.AddressParserService.ParsingStrategy;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * An address longer than the parser's limit is refused (issue #166). The limit is 1,000 characters unless the parser is
 * built with another one, and an address up to the limit is read in time whatever it holds.
 */
@DisplayName("Address Length")
class AddressLengthTest {

    private static final String STREET_AND_CITY = "\n123 MAIN ST\nTORONTO ON M5V 2Y7";

    private final AddressParserService parser = new AddressParserService();

    /** An address of exactly this many characters, made long by its name. */
    private static String addressOf(int length) {
        return "J".repeat(length - STREET_AND_CITY.length()) + STREET_AND_CITY;
    }

    private static void assertRead(ParsingResult result, int length) {
        assertThat(result.successful()).isTrue();
        assertThat(result.errors()).isEmpty();
        assertThat(result.components())
                .returns("J".repeat(length - STREET_AND_CITY.length()), AddressComponents::addressee)
                .returns("123", AddressComponents::streetNumber)
                .returns("MAIN", AddressComponents::streetName)
                .returns("ST", AddressComponents::streetType)
                .returns("TORONTO", AddressComponents::municipality)
                .returns("ON", AddressComponents::province)
                .returns("M5V 2Y7", AddressComponents::postalCode);
    }

    private static void assertRefused(ParsingResult result, int length, int limit) {
        assertThat(result)
                .isEqualTo(new ParsingResult(
                        AddressComponents.builder().build(),
                        false,
                        List.of("Address text is " + length + " characters long, over the limit of " + limit),
                        List.of(),
                        ParsingMode.LENIENT));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ParsingStrategy.class)
    @DisplayName("1,000 characters are read and 1,001 are refused, with every strategy")
    void refusesMoreThanDefaultLimit(ParsingStrategy strategy) {
        assertRead(parser.parseAddress(addressOf(1000), strategy), 1000);
        assertRefused(parser.parseAddress(addressOf(1001), strategy), 1001, 1000);
    }

    @Test
    @DisplayName("The method without a strategy has the same limit")
    void refusesWithoutStrategy() {
        assertRead(parser.parseAddress(addressOf(1000)), 1000);
        assertRefused(parser.parseAddress(addressOf(1001)), 1001, 1000);
    }

    @Test
    @DisplayName("In a list only the addresses that are too long are refused")
    void refusesInList() {
        var addresses = List.of(addressOf(100), addressOf(5000), addressOf(1000));

        for (var results : List.of(
                parser.parseAddresses(addresses),
                parser.parseAddresses(addresses, ParsingStrategy.STRICT_THEN_LENIENT))) {
            assertThat(results).hasSize(3);
            assertRead(results.get(0), 100);
            assertRefused(results.get(1), 5000, 1000);
            assertRead(results.get(2), 1000);
        }
    }

    @Test
    @DisplayName("Spaces and line breaks count, and the length is checked before the text is trimmed")
    void countsSpaces() {
        assertRead(parser.parseAddress(addressOf(990) + " ".repeat(10)), 990);
        assertRefused(parser.parseAddress(addressOf(990) + " ".repeat(11)), 1001, 1000);
        assertRefused(parser.parseAddress("\n".repeat(11) + addressOf(990)), 1001, 1000);
        assertRefused(parser.parseAddress(" ".repeat(1001)), 1001, 1000);
    }

    @ParameterizedTest(name = "{0} characters")
    @ValueSource(ints = {60, 999, 1001, 3000})
    @DisplayName("A limit that is set works both ways, below the default and above it")
    void readsUpToLimitThatIsSet(int limit) {
        var other = AddressParserService.builder().maxLength(limit).build();

        assertRead(other.parseAddress(addressOf(limit)), limit);
        assertRefused(other.parseAddress(addressOf(limit + 1)), limit + 1, limit);
    }

    @Test
    @DisplayName("A builder that sets nothing gives the default limit, and each parser keeps its own")
    void keepsLimitsApart() {
        var builder = AddressParserService.builder();
        var byDefault = builder.build();
        var higher = builder.maxLength(2000).build();

        assertRefused(byDefault.parseAddress(addressOf(1001)), 1001, 1000);
        assertRead(higher.parseAddress(addressOf(1001)), 1001);
    }

    @Test
    @DisplayName("The smallest limit is 1 and the largest is that of a Java int")
    void allowsWholeRange() {
        assertThat(AddressParserService.builder()
                        .maxLength(1)
                        .build()
                        .parseAddress("A")
                        .successful())
                .isTrue();
        var largest =
                AddressParserService.builder().maxLength(Integer.MAX_VALUE).build();
        assertRead(largest.parseAddress(addressOf(5000)), 5000);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    @DisplayName("A limit below 1 is an error")
    void rejectsLimitBelowOne(int limit) {
        var builder = AddressParserService.builder();

        assertThatThrownBy(() -> builder.maxLength(limit))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("maxLength must be at least 1, but was " + limit);
    }

    @Test
    @DisplayName("An empty address up to the limit still gives the error for an empty address")
    void keepsErrorForEmptyAddress() {
        for (String empty : new String[] {null, "", "  \n ", " ".repeat(1000)}) {
            assertThat(parser.parseAddress(empty).errors()).containsExactly("Address text cannot be null or empty");
        }
    }

    /**
     * The slowest lines known, repeated until the address has 1,000 characters. None takes much more than a second. The
     * allowance is wide so that a slow machine does not fail the test.
     */
    @ParameterizedTest(name = "{0}{1}{2}")
    @CsvSource(
            delimiter = '|',
            ignoreLeadingAndTrailingWhitespace = false,
            value = {
                // Floors, buildings and units after a street and after a name, up to the end of the line or not
                "123 MAIN| 2 FLOOR|",
                "123 MAIN| 2 FLOOR| ZED",
                "123 MAIN| SOUTH TOWER| ZED",
                "123 MAIN| TOWER B|",
                "123 MAIN| BUILDING 7-201|",
                "123 MAIN|, 2 FLOOR|",
                "123 MAIN|, LARKSPUR WHARF TOWER 1|",
                "123 MAIN| (TOWER B)|",
                "LARKSPUR HALL| UNIT 5| ZED",
                "LARKSPUR HALL| 2 FLOOR|",
                "123 MAIN|, LOCAL 12|",
                // Units in front of a company's ending
                "2200| PH MAIN INC|",
                // Boxes
                "123 MAIN ST| PO BOX 5|",
                "JOHN SMITH| 5 PO BOX 5 ( -|",
                // Brackets that are never closed
                "123 MAIN| (|",
                "2200| SOUTH TOWER UNIT 5 INC (|",
                "123 MAIN ST| SOUTH TOWER - FLOOR 2 (|",
                // One letter or number again and again
                "2200| E|",
                "123| 5|",
                "123| - 5|",
                "123 RUE PRINCIPALE| 5E|"
            })
    @DisplayName("The slowest addresses of 1,000 characters are read in time")
    void readsSlowestLinesInTime(String start, String repeated, String end) {
        String lastWord = end == null ? "" : end;
        int room = 1000 - start.length() - lastWord.length() - STREET_AND_CITY.length();
        String line = start + repeated.repeat(room / repeated.length() + 1).substring(0, room) + lastWord;
        String address = line + STREET_AND_CITY;
        assertThat(address).hasSize(1000);

        var result = Assertions.assertTimeoutPreemptively(Duration.ofSeconds(60), () -> parser.parseAddress(address));

        assertThat(result.successful()).isTrue();
        assertThat(result.components().postalCode()).isEqualTo("M5V 2Y7");
    }
}
