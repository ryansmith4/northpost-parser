package com.guidedbyte.address;

import static com.guidedbyte.address.model.AddressComponents.AddressType.CIVIC;
import static com.guidedbyte.address.model.AddressComponents.AddressType.MIXED;
import static com.guidedbyte.address.model.AddressComponents.AddressType.POSTAL_BOX;
import static com.guidedbyte.address.model.AddressComponents.AddressType.RURAL_ROUTE;
import static org.assertj.core.api.Assertions.assertThat;

import com.guidedbyte.address.service.AddressParserService;
import com.guidedbyte.address.service.AddressParserService.ParsingStrategy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Postal Box Numbers")
class PostalBoxNumberTest {

    private final AddressParserService parser = new AddressParserService();

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"B12", "12B", "B-12", "12-B", "1B2", "B-1234", "1234-B"})
    @DisplayName("Read an unambiguous alphanumeric box number in every layout")
    void shouldReadWholeBoxNumber(String number) {
        for (String prefix : List.of("PO BOX", "BOX", "CP", "CASE POSTALE")) {
            boolean french = prefix.equals("CP") || prefix.equals("CASE POSTALE");
            String city = french ? "MONTREAL QC H1H 1H1" : "TORONTO ON M5V 2Y7";
            String street = french ? "123 RUE PRINCIPALE" : "123 MAIN ST";
            String station = french ? " SUCC 5" : " STN 5";
            for (String suffix : List.of("", station, "-" + station.substring(1))) {
                for (boolean civic : List.of(false, true)) {
                    var lines = new ArrayList<>(List.of("TEST PERSON"));
                    if (civic) lines.add(street);
                    lines.add(prefix + " " + number + suffix);
                    lines.add(city);
                    for (String delimiter : List.of("\n", ", ")) {
                        String address = String.join(delimiter, lines);
                        for (var strategy : ParsingStrategy.values()) {
                            var result = parser.parseAddress(address, strategy);
                            var c = result.components();
                            assertThat(c.postalBoxNumber())
                                    .as("%s (%s)", address, strategy)
                                    .isEqualTo(number);
                            assertThat(result.successful())
                                    .as("%s (%s)", address, strategy)
                                    .isTrue();
                            assertThat(c.addressType()).isEqualTo(civic ? MIXED : POSTAL_BOX);
                            if (civic) assertThat(c.streetNumber()).isEqualTo("123");
                            else assertThat(c.streetNumber()).isEmpty();
                            var printed = c.getFormattedAddress();
                            assertThat(printed).contains("PO BOX " + number);
                            var again = parser.parseAddress(printed, strategy);
                            assertThat(again.successful()).isTrue();
                            assertThat(again.components().postalBoxNumber()).isEqualTo(number);
                        }
                    }
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "PO BOX STN 5 | POSTAL_BOX",
                "CP SUCC 5 | POSTAL_BOX",
                "BOX RPO 5 | POSTAL_BOX",
                "CASE POSTALE COP 5 | POSTAL_BOX",
                "RR STATION 5 | RURAL_ROUTE",
                "R. R. LCD 5 | RURAL_ROUTE",
                "RR STN 5 | RURAL_ROUTE",
                "PO BOX STN. 5 | POSTAL_BOX",
                "PO BOX STN5 | POSTAL_BOX",
                "PO BOX STN5 12 | POSTAL_BOX",
                "PO BOX B-STN 5 | POSTAL_BOX",
                "PO BOX B-STN. 5 | POSTAL_BOX",
                "RR B-STN 5 | RURAL_ROUTE",
                "RR STN-5 12 | RURAL_ROUTE",
                "CP SUCC5 | POSTAL_BOX",
                "PO BOX RPO5 | POSTAL_BOX",
                "PO BOX STN-5 | POSTAL_BOX",
                "RR STN5 | RURAL_ROUTE"
            })
    @DisplayName("A station's number is not a box or rural route number")
    void shouldNotReadStationNumber(String delivery, String type) {
        String city = "TORONTO ON M5V 2Y7";
        for (String separator : List.of("\n", ", ")) {
            for (boolean civic : List.of(false, true)) {
                String address = "TEST PERSON" + separator + (civic ? "123 MAIN ST" + separator : "") + delivery
                        + separator + city;
                var result = parser.parseAddress(address, ParsingStrategy.STRICT);
                var c = result.components();
                assertThat(c.postalBoxNumber()).as("%s", address).isEmpty();
                assertThat(c.ruralRoute()).as("%s", address).isEmpty();
                assertThat(c.deliveryTypes()).contains(type.equals("POSTAL_BOX") ? POSTAL_BOX : RURAL_ROUTE);
                assertThat(result.successful()).isEqualTo(civic);
                if (!civic) assertThat(result.errors()).contains("Missing delivery address");
            }
        }
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "PO BOX 123 STN 5 | 123",
                "CP 456 SUCC 8 | 456",
                "PO BOX 12 B | 12",
                "PO BOX B 12 | 12",
                "PO BOX 12-34 | 12",
                "PO BOX 1234-B | 1234-B",
                "PO BOX B-1234 | B-1234",
                "PO BOX 5-STN A | 5",
                "PO BOX 12-STN A | 12",
                "PO BOX B12-STN 5 | B12",
                "PO BOX B12-STN. 5 | B12",
                "PO BOX 12B-STN. 5 | 12B",
                "CP B12-SUCC. A | B12",
                "PO BOX 12B-STN 5 | 12B",
                "PO BOX12 | 12",
                "PO BOX B12-STN5 | B12",
                "PO BOX B12-STN-5 | B12",
                "CP B12-SUCC 5 | B12",
                "PO BOX BOX12 | BOX12",
                "PO BOX b12 | B12",
                "CP 12-b | 12-B",
                "PO BOX AB123 | AB123",
                "PO BOX B1234 | B1234",
                "PO BOX 12ST | 12ST",
                "PO BOX 123456 | 123456"
            })
    @DisplayName("Read unambiguous box numbers and retain the existing reading of other forms")
    void shouldReadOrPreserveBoxNumber(String delivery, String expected) {
        var result = parser.parseAddress("TEST PERSON\n" + delivery + "\nTORONTO ON M5V 2Y7");
        assertThat(result.components().postalBoxNumber()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CP B12 HOLDINGS LTD", "PO B12 HOLDINGS LTD", "CP 12B HOLDINGS LTD"})
    void shouldNotReplaceBoxNumberWithCompanyName(String company) {
        for (String separator : List.of("\n", ", ")) {
            String address = "PO BOX 100" + separator + company + separator + "TORONTO ON M5V 2Y7";
            for (var strategy : ParsingStrategy.values()) {
                var result = parser.parseAddress(address, strategy);
                assertThat(result.components().postalBoxNumber())
                        .as("%s (%s)", address, strategy)
                        .isEqualTo("100");
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"RR 2 STN 5", "RR 2 STN5"})
    void shouldKeepRuralRouteBeforeStation(String delivery) {
        var result = parser.parseAddress("TEST PERSON\n" + delivery + "\nTORONTO ON M5V 2Y7", ParsingStrategy.STRICT);
        assertThat(result.successful()).isTrue();
        assertThat(result.components().ruralRoute()).isEqualTo("2");
        assertThat(result.components().postalBoxNumber()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO BOX AB1234", "PO BOX B12345"})
    void shouldNotExtendAlphanumericBoxBeyondFiveCharacters(String delivery) {
        var result = parser.parseAddress("TEST PERSON\n" + delivery + "\nTORONTO ON M5V 2Y7", ParsingStrategy.STRICT);
        assertThat(result.components().postalBoxNumber()).isEmpty();
        assertThat(result.successful()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CP HOTELS", "PO BOX B"})
    @DisplayName("A name and a letter alone do not become box numbers")
    void shouldNotInventBoxNumber(String delivery) {
        var result = parser.parseAddress("TEST PERSON\n" + delivery + "\n123 MAIN ST\nTORONTO ON M5V 2Y7");
        assertThat(result.components().postalBoxNumber()).isEmpty();
        if (delivery.equals("CP HOTELS"))
            assertThat(result.components().addressType()).isEqualTo(CIVIC);
    }
}
