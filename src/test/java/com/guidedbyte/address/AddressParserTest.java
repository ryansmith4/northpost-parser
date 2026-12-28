package com.guidedbyte.address;

import static org.assertj.core.api.Assertions.assertThat;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.model.AddressComponents.AddressType;
import com.guidedbyte.address.model.AddressComponents.ParsingMode;
import com.guidedbyte.address.model.NormalizationStrategy;
import com.guidedbyte.address.service.AddressParserService;
import com.guidedbyte.address.service.AddressParserService.ParsingStrategy;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Comprehensive test suite for the Canadian Address Parser */
class AddressParserTest {

    private AddressParserService parser;

    @BeforeEach
    void setUp() {
        parser = new AddressParserService();
    }

    @Nested
    @DisplayName("Civic Address Parsing")
    class CivicAddressTests {

        @Test
        @DisplayName("Should parse complete civic address")
        void shouldParseCompleteCivicAddress() {
            String address = """
                JOHN SMITH
                123 MAIN STREET
                TORONTO ON M5V 2Y7
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressType()).isEqualTo(AddressType.CIVIC);
            assertThat(result.components().addressee()).isEqualTo("JOHN SMITH");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("STREET");
            assertThat(result.components().municipality()).isEqualTo("TORONTO");
            assertThat(result.components().province()).isEqualTo("ON");
            assertThat(result.components().postalCode()).isEqualTo("M5V 2Y7");
        }

        @Test
        @DisplayName("Should parse civic address with unit number")
        void shouldParseCivicAddressWithUnit() {
            String address = """
                MARY JOHNSON
                APT 5 456 ELM AVENUE
                VANCOUVER BC V6B 2K1
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("5");
            assertThat(result.components().streetNumber()).isEqualTo("456");
            assertThat(result.components().streetName()).isEqualTo("ELM");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
        }

        @Test
        @DisplayName("Should parse civic address with hyphenated unit")
        void shouldParseCivicAddressWithHyphenatedUnit() {
            String address = """
                BOB WILSON
                10-123 MAIN STREET
                CALGARY AB T2P 1K3
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("10");
            assertThat(result.components().streetNumber()).isEqualTo("123");
        }

        @Test
        @DisplayName("Should parse street type as street name")
        void shouldParseStreetTypeAsStreetName() {
            String address = """
                JANE DOE
                789 THE PARKWAY
                OTTAWA ON K1A 0A6
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetNumber()).isEqualTo("789");
            assertThat(result.components().streetName()).isEqualTo("THE PARKWAY");
        }
    }

    @Nested
    @DisplayName("French Address Parsing")
    class FrenchAddressTests {

        @Test
        @DisplayName("Should parse French address with type before name")
        void shouldParseFrenchAddressTypeFirst() {
            String address = """
                JEAN DUPONT
                123 RUE PRINCIPALE
                MONTRÉAL QC H3Z 2Y7
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
        }

        @Test
        @DisplayName("Should parse French ordinal street name")
        void shouldParseFrenchOrdinalStreetName() {
            String address = """
                MARIE TREMBLAY
                456 1ÈRE RUE
                QUÉBEC QC G1K 7X4
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetNumber()).isEqualTo("456");
        }

        @Test
        @DisplayName("Should handle mixed French-English usage")
        void shouldHandleMixedFrenchEnglish() {
            String address = """
                PIERRE MARTIN
                789 MAIN RUE
                MONTREAL QC H3Z 2Y7
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("RUE");
        }
    }

    @Nested
    @DisplayName("Street Type Disambiguation")
    class StreetTypeDisambiguationTests {

        // ---- Rule 1: "THE" prefix — street type word used as proper name ----

        @Test
        @DisplayName("Rule 1: THE PARKWAY — parkway is the name, not type")
        void thePrefix_parkway() {
            var result = parser.parseAddress("JANE DOE\n789 THE PARKWAY\nOTTAWA ON K1A 0A6");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("THE PARKWAY");
            assertThat(result.components().streetType()).isEmpty();
        }

        @Test
        @DisplayName("Rule 1: THE BOULEVARD — boulevard is the name, not type")
        void thePrefix_boulevard() {
            var result = parser.parseAddress("JOHN SMITH\n100 THE BOULEVARD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("THE BOULEVARD");
            assertThat(result.components().streetType()).isEmpty();
        }

        @Test
        @DisplayName("Rule 1: THE DRIVE — drive is the name, not type")
        void thePrefix_drive() {
            var result = parser.parseAddress("ALICE WONG\n55 THE DRIVE\nOTTAWA ON K1A 0A6");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("THE DRIVE");
            assertThat(result.components().streetType()).isEmpty();
        }

        @Test
        @DisplayName("Rule 1: THE QUEENSWAY — not a standard type, but still handled")
        void thePrefix_queensway() {
            var result = parser.parseAddress("BOB JONES\n200 THE QUEENSWAY\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("THE QUEENSWAY");
            assertThat(result.components().streetType()).isEmpty();
        }

        // ---- Rule 1 (French): Article/adjective prefix — type word is part of the name ----

        @Test
        @DisplayName("Rule 1: GRANDE ALLÉE — allée is the name, not type")
        void frenchPrefix_grandeAllee() {
            var result = parser.parseAddress("JEAN DUPONT\n220 GRANDE ALLÉE E\nQUÉBEC QC G1R 2J1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRANDE ALLÉE");
            assertThat(result.components().streetType()).isEmpty();
            assertThat(result.components().streetDirection()).isEqualTo("E");
        }

        @Test
        @DisplayName("Rule 1: GRANDE CÔTE — côte is French-only, whole phrase is the name")
        void frenchPrefix_grandeCote() {
            var result = parser.parseAddress("MARIE MARTIN\n1620 GRANDE CÔTE\nLANORAIE QC J0K 1E0");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRANDE CÔTE");
            assertThat(result.components().streetType()).isEmpty();
        }

        @Test
        @DisplayName("Rule 1: GRAND RANG — rang is French-only, whole phrase is the name")
        void frenchPrefix_grandRang() {
            var result = parser.parseAddress("JEAN DUPONT\n8605 GRAND RANG\nSAINT-HYACINTHE QC J2T 5H1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRAND RANG");
            assertThat(result.components().streetType()).isEmpty();
        }

        @Test
        @DisplayName("Rule 1: GRAND BOULEVARD in QC — proper name, no type")
        void frenchPrefix_grandBoulevard_qc() {
            var result = parser.parseAddress("JEAN DUPONT\n4039 GRAND BOULEVARD\nMONTRÉAL QC H1H 1H1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRAND BOULEVARD");
            assertThat(result.components().streetType()).isEmpty();
        }

        @Test
        @DisplayName("Rule 1: GRAND BOULEVARD in ON — splits normally (not QC)")
        void frenchPrefix_grandBoulevard_on() {
            var result = parser.parseAddress("JOHN SMITH\n100 GRAND BOULEVARD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRAND");
            assertThat(result.components().streetType()).isEqualTo("BOULEVARD");
        }

        @Test
        @DisplayName("Rule 1: GRAND AVE — English-only type, guard does NOT fire")
        void frenchPrefix_grandAve_englishType() {
            var result = parser.parseAddress("JOHN SMITH\n100 GRAND AVE\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRAND");
            assertThat(result.components().streetType()).isEqualTo("AVE");
        }

        // ---- Rule 2: Two consecutive street types — last is type, first is name ----

        @Test
        @DisplayName("Rule 2: PARK DRIVE — park is name, drive is type")
        void twoConsecutiveTypes_parkDrive() {
            var result = parser.parseAddress("JOHN DOE\n123 PARK DRIVE\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PARK");
            assertThat(result.components().streetType()).isEqualTo("DRIVE");
        }

        @Test
        @DisplayName("Rule 2: COURT LANE — court is name, lane is type")
        void twoConsecutiveTypes_courtLane() {
            var result = parser.parseAddress("JANE SMITH\n456 COURT LANE\nVANCOUVER BC V6B 2K1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("COURT");
            assertThat(result.components().streetType()).isEqualTo("LANE");
        }

        @Test
        @DisplayName("Rule 2: ABBEY ROAD — abbey is name, road is type")
        void twoConsecutiveTypes_abbeyRoad() {
            var result = parser.parseAddress("RINGO STARR\n3 ABBEY ROAD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("ABBEY");
            assertThat(result.components().streetType()).isEqualTo("ROAD");
        }

        @Test
        @DisplayName("Rule 2: Normal case — MAIN STREET is not two-type (MAIN is not a type)")
        void normalCase_mainStreet() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN STREET\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("STREET");
        }

        // ---- Rule 3: French linking particles — no double generic ----

        @Test
        @DisplayName("Rule 3: AVENUE DU PARC — parc is name via linking particle")
        void frenchParticle_avenueDuParc() {
            var result = parser.parseAddress("JEAN DUPONT\n123 AVENUE DU PARC\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetName()).isEqualTo("DU PARC");
        }

        @Test
        @DisplayName("Rule 3: CHEMIN DE LA CÔTE-DES-NEIGES — côte is name via particle")
        void frenchParticle_cheminCote() {
            var result = parser.parseAddress("MARIE MARTIN\n456 CHEMIN DE LA CÔTE-DES-NEIGES\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("CHEMIN");
            assertThat(result.components().streetName()).isEqualTo("DE LA CÔTE-DES-NEIGES");
        }

        @Test
        @DisplayName("Rule 3: BOULEVARD DE LA CÔTE-VERTU — côte is name via particle")
        void frenchParticle_boulevardCoteVertu() {
            var result = parser.parseAddress("PIERRE ROY\n789 BOULEVARD DE LA CÔTE-VERTU\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("BOULEVARD");
            assertThat(result.components().streetName()).isEqualTo("DE LA CÔTE-VERTU");
        }

        @Test
        @DisplayName("Rule 3: RUE PRINCIPALE — simple French, no particle needed")
        void frenchSimple_ruePrincipale() {
            var result = parser.parseAddress("JEAN DUPONT\n123 RUE PRINCIPALE\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
        }

        // French convention puts a comma after the civic number: "123, rue Principale" (issue #66).

        @Test
        @DisplayName("French civic-number comma on a single line: 123, RUE PRINCIPALE, MONTRÉAL QC")
        void frenchCivicComma_singleLine() {
            var result = parser.parseAddress("123, RUE PRINCIPALE, MONTRÉAL QC H3B 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().municipality()).isEqualTo("MONTRÉAL");
            assertThat(result.components().province()).isEqualTo("QC");
            assertThat(result.components().postalCode()).isEqualTo("H3B 1A1");
        }

        @Test
        @DisplayName("French civic-number comma after a leading unit: APP 4, 123, RUE PRINCIPALE")
        void frenchCivicComma_leadingUnit() {
            var result = parser.parseAddress("APP 4, 123, RUE PRINCIPALE\nMONTRÉAL QC H3B 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("4");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().municipality()).isEqualTo("MONTRÉAL");
        }

        @Test
        @DisplayName("French civic-number comma with unit and region on a single line")
        void frenchCivicComma_leadingUnitSingleLine() {
            var result = parser.parseAddress("APP 4, 123, RUE PRINCIPALE, MONTRÉAL QC H3B 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("4");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().municipality()).isEqualTo("MONTRÉAL");
            assertThat(result.components().province()).isEqualTo("QC");
            assertThat(result.components().postalCode()).isEqualTo("H3B 1A1");
        }

        @Test
        @DisplayName("Unit-hyphen-civic with French comma on a single line: 4-123, RUE PRINCIPALE, MONTRÉAL QC")
        void frenchCivicComma_unitHyphenCivic() {
            var result = parser.parseAddress("4-123, RUE PRINCIPALE, MONTRÉAL QC H3B 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("4");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().municipality()).isEqualTo("MONTRÉAL");
        }

        @Test
        @DisplayName("Regression: French civic-number comma on its own line with direction")
        void frenchCivicComma_multiLineWithDirection() {
            var result = parser.parseAddress("JEAN DUPONT\n1234, BOUL SAINT-LAURENT O\nMONTRÉAL QC H2X 2S9");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressee()).isEqualTo("JEAN DUPONT");
            assertThat(result.components().streetNumber()).isEqualTo("1234");
            assertThat(result.components().streetName()).isEqualTo("SAINT-LAURENT");
            assertThat(result.components().streetType()).isEqualTo("BOUL");
            assertThat(result.components().streetDirection()).isEqualTo("O");
        }

        @Test
        @DisplayName("Regression: English unit comma on a single line: SUITE 200, 123 MAIN ST, TORONTO ON")
        void englishUnitComma_singleLine() {
            var result = parser.parseAddress("SUITE 200, 123 MAIN ST, TORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("200");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
            assertThat(result.components().municipality()).isEqualTo("TORONTO");
            assertThat(result.components().postalCode()).isEqualTo("M5V 2Y7");
        }
    }

    @Nested
    @DisplayName("Direction Suffix Preference")
    class DirectionSuffixPreferenceTests {

        @Test
        @DisplayName("Prefix + suffix → suffix wins, prefix stays in street name")
        void prefixAndSuffix_suffixWins() {
            var result = parser.parseAddress("JOHN SMITH\n1154 E MILLBOURNE RD NW\nEDMONTON AB T6K 1X2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetDirection()).isEqualTo("NW");
            assertThat(result.components().streetName()).isEqualTo("E MILLBOURNE");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        @Test
        @DisplayName("Prefix only → prefix used as direction")
        void prefixOnly_prefixUsed() {
            var result = parser.parseAddress("JOHN SMITH\n1154 E MILLBOURNE RD\nEDMONTON AB T6K 1X2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetDirection()).isEqualTo("E");
            assertThat(result.components().streetName()).isEqualTo("MILLBOURNE");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        @Test
        @DisplayName("Suffix only → suffix used (unchanged behavior)")
        void suffixOnly_noChange() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST N\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetDirection()).isEqualTo("N");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Prefix only (no suffix) → prefix used (unchanged behavior)")
        void prefixOnlyNoSuffix_noChange() {
            var result = parser.parseAddress("JOHN SMITH\n123 N MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetDirection()).isEqualTo("N");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Prefix + trailing unit with direction → trailing unit direction preserved")
        void prefixAndTrailingUnitDirection_trailingUnitWins() {
            var result = parser.parseAddress("JOHN SMITH\n123 E MAIN DR NW APT 5\nEDMONTON AB T6K 1X2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetDirection()).isEqualTo("NW");
            assertThat(result.components().unitNumber()).isEqualTo("5");
        }
    }

    @Nested
    @DisplayName("Expanded Street Types")
    class ExpandedStreetTypeTests {

        @Test
        @DisplayName("GD type recognized as Gardens")
        void gdTypeRecognized() {
            var result = parser.parseAddress("JOHN SMITH\n123 MORNINGSIDE GD SW\nCALGARY AB T2X 1X2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("MORNINGSIDE");
            assertThat(result.components().streetType()).isEqualTo("GD");
            assertThat(result.components().streetDirection()).isEqualTo("SW");
        }

        @Test
        @DisplayName("GD does not trigger general delivery on civic address")
        void gdDoesNotTriggerGeneralDelivery() {
            var result = parser.parseAddress("JOHN SMITH\n123 MORNINGSIDE GD\nCALGARY AB T2X 1X2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressType()).isEqualTo(AddressType.CIVIC);
        }

        @Test
        @DisplayName("PKWY type recognized as Parkway")
        void pkwyTypeRecognized() {
            var result = parser.parseAddress("JANE DOE\n456 RIVERSIDE PKWY\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("RIVERSIDE");
            assertThat(result.components().streetType()).isEqualTo("PKWY");
        }

        @Test
        @DisplayName("CREST type recognized")
        void crestTypeRecognized() {
            var result = parser.parseAddress("BOB SMITH\n789 HILLVIEW CREST\nCALGARY AB T2X 1X2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("HILLVIEW");
            assertThat(result.components().streetType()).isEqualTo("CREST");
        }
    }

    @Nested
    @DisplayName("Postal Box Address Parsing")
    class PostalBoxTests {

        @Test
        @DisplayName("Should parse PO Box address")
        void shouldParsePoBoxAddress() {
            String address = """
                BUSINESS CORP
                PO BOX 1234 STN A
                CALGARY AB T2P 1K3
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressType()).isEqualTo(AddressType.POSTAL_BOX);
            assertThat(result.components().postalBoxNumber()).isEqualTo("1234");
        }

        @Test
        @DisplayName("Should parse simplified box format")
        void shouldParseSimplifiedBoxFormat() {
            String address = """
                PERSON NAME
                BOX 567
                TOWN AB T1T 1T1
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressType()).isEqualTo(AddressType.POSTAL_BOX);
            assertThat(result.components().postalBoxNumber()).isEqualTo("567");
        }

        @Test
        @DisplayName("Should parse French CP address")
        void shouldParseFrenchCpAddress() {
            String address = """
                ENTREPRISE LTÉE
                CP 890 SUCC B
                MONTRÉAL QC H1H 1H1
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressType()).isEqualTo(AddressType.POSTAL_BOX);
            assertThat(result.components().postalBoxNumber()).isEqualTo("890");
        }

        @ParameterizedTest
        @ValueSource(strings = {"CP", "C.P", "C.P.", "CASE POSTALE", "case postale"})
        void shouldParseAdditionalFrenchPostalBoxPrefixes(String prefix) {
            var result = parser.parseAddress("ENTREPRISE LTÉE\n" + prefix + " 2086\nMONTRÉAL QC H1H 1H1");

            assertThat(result.components().addressType()).isEqualTo(AddressType.POSTAL_BOX);
            assertThat(result.components().postalBoxNumber()).isEqualTo("2086");
        }

        @Test
        void shouldNotTreatCaseCompanyAsPostalBox() {
            var result = parser.parseAddress("CASE COMPANY\n123 MAIN ST\nTORONTO ON");

            assertThat(result.components().addressee()).isEqualTo("CASE COMPANY");
            assertThat(result.components().postalBoxNumber()).isEmpty();
            assertThat(result.components().addressType()).isEqualTo(AddressType.CIVIC);
        }
    }

    @Nested
    @DisplayName("General Delivery")
    class GeneralDeliveryTests {

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "GD",
                    "GD STN A",
                    "GD RPO MARKET MALL",
                    "GD LCD MAIN",
                    "GD STATION A",
                    "GD, STN A",
                    "GD - STN A",
                    "G.D.",
                    "G.D. STN. A",
                    "G.D. RPO MARKET MALL",
                    "G.D. SUCC A",
                    "G.D. SUCCURSALE A",
                    "G.D. COP PLACE DU PARC",
                    "GD.",
                    "GENERAL DELIVERY",
                    "GENERAL DELIVERY STN MAIN",
                    "GENERAL DEL",
                    "GEN DEL",
                    "GEN. DEL.",
                    "GEN DELIVERY",
                    "GEN DELIVERY STN A",
                    "GD. RPO MARKET MALL",
                    "PR",
                    "P.R.",
                    "PR SUCC A",
                    "PR SUCCURSALE A",
                    "PR COP PLACE DU PARC",
                    "POSTE RESTANTE",
                    "POSTE RESTANTE SUCC CENTRE-VILLE",
                    "POSTE RESTANTE SUCCURSALE A",
                    "poste restante"
                })
        @DisplayName(
                "An identifier alone or with a station is general delivery, complete, and accepted by strict parsing")
        void shouldReadGeneralDelivery(String line) {
            String address = "JOHN JONES\n" + line + "\nCALGARY AB T0H 1A0";

            var lenient = parser.parseAddress(address, AddressParserService.ParsingStrategy.LENIENT);
            assertNameAndCareOf(lenient.components(), "JOHN JONES", "");
            assertGeneralDeliveryOnly(lenient.components());
            assertThat(lenient.components().municipality()).isEqualTo("CALGARY");
            assertThat(lenient.components().isComplete()).isTrue();
            assertThat(lenient.warnings()).isEmpty();

            var strict = parser.parseAddress(address, AddressParserService.ParsingStrategy.STRICT);
            assertThat(strict.successful()).isTrue();
            assertThat(strict.errors()).isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"GD", "GD STN A", "GENERAL DELIVERY", "PR", "PR SUCC A", "POSTE RESTANTE"})
        @DisplayName("With no name line, strict parsing accepts it and warns that there is no name")
        void shouldAcceptGeneralDeliveryWithoutName(String line) {
            var strict =
                    parser.parseAddress(line + "\nMONTREAL QC H2X 1Y4", AddressParserService.ParsingStrategy.STRICT);

            assertGeneralDeliveryOnly(strict.components());
            assertThat(strict.components().addressee()).isEmpty();
            assertThat(strict.successful()).isTrue();
            assertThat(strict.errors()).isEmpty();
            assertThat(strict.warnings()).containsExactly("No addressee");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "GENERAL HOSPITAL",
                    "GENERAL MOTORS OF CANADA",
                    "GENERAL DELIVERY SERVICES LTD",
                    "GEN DEL TRUCKING",
                    "GD HOLDINGS LTD",
                    "GD SMITH",
                    "G.D. SMITH",
                    "G.D SMITH",
                    "G.D. STATION CAFE",
                    "GD. LCD DISPLAYS",
                    "GEN. DEL. TRUCKING",
                    "GEN DELIVERY SERVICES INC",
                    "GEN DELIVERY STATION INC",
                    "POSTE RESTANTE CAFE",
                    "POSTE RESTANTE STATION CAFE",
                    "PR HOLDINGS LTD",
                    "PR STATION INC",
                    "PR LCD DISPLAYS",
                    "P.R. SMITH",
                    "GENERAL",
                    "TORONTO GENERAL HOSPITAL"
                })
        @DisplayName("A name that starts like general delivery is kept above every kind of delivery line")
        void shouldKeepNameAboveDeliveryLine(String name) {
            for (String delivery : List.of(
                    "123 MAIN ST",
                    "10-123 MAIN ST NW",
                    "123 MAIN ST APT 4",
                    "APT 4 123 MAIN ST",
                    "APT4 123 MAIN ST",
                    "123 RUE PRINCIPALE",
                    "123 AVENUE P S",
                    "2200 KINGSWAY",
                    "5-2200 KINGSWAY",
                    "A-655 THE QUEENSWAY",
                    "11580 HIGHWAY 7",
                    "MAIN ST",
                    "7180 GENERAL CURRIE RD",
                    "PO BOX 4001 STN A",
                    "CP 4001 SUCC A",
                    "RR 6 STN MAIN",
                    "SITE 6 COMP 10 RR 8",
                    "SITE 6 COMP 10\nRR 8",
                    "GD STN A",
                    "POSTE RESTANTE")) {
                // The delivery fields must be those the same address gives under an ordinary name
                var ordinary = parse("ACME WIDGETS", delivery);
                var c = parse(name, delivery);
                assertThat(c).as(name + " / " + delivery).isEqualTo(withAddressee(ordinary, name));
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "GENERAL MANAGER",
                    "GENERAL HOSPITAL",
                    "GENERAL CENTRE",
                    "GD HOLDINGS LTD",
                    "G.D. SMITH",
                    "G.D. PARK",
                    "GENERAL DELIVERY PARK PLACE",
                    "POSTE RESTANTE CAFE"
                })
        @DisplayName("Below a person's name, such a line goes to care-of and leaves the delivery fields alone")
        void shouldKeepSecondNameAsCareOf(String name) {
            for (String delivery :
                    List.of("123 MAIN ST", "APT 4 123 MAIN ST", "2200 KINGSWAY", "PO BOX 100", "RR 2", "GD STN A")) {
                var ordinary = parse("JOHN SMITH", delivery);
                var c = parse("JOHN SMITH", name + "\n" + delivery);
                assertNameAndCareOf(c, "JOHN SMITH", name);
                assertSameDelivery(c, ordinary);
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"GD MAIN", "GD HOLDINGS LTD", "GENERAL DELIVERY MAIN POST OFFICE", "GENERAL CENTRE"})
        @DisplayName("Below the street, box or route, such a line does not replace it")
        void shouldNotReplaceDeliveryLineAbove(String line) {
            for (String delivery : List.of(
                    "123 MAIN ST",
                    "APT 4 123 MAIN ST",
                    "APT4 123 MAIN ST",
                    "PO BOX 100",
                    "RR 2",
                    "SITE 6 COMP 10 RR 8")) {
                var ordinary = parse("JOHN SMITH", delivery);
                var c = parse("JOHN SMITH", delivery + "\n" + line);
                assertNameAndCareOf(c, "JOHN SMITH", line);
                assertSameDelivery(c, ordinary);
            }
        }

        @Test
        @DisplayName("A line starting with GENERAL does not replace a numbered street that has no type")
        void shouldNotReplaceStreetWithNoType() {
            var c = parse("JOHN SMITH", "2200 KINGSWAY\nGENERAL CENTRE");

            assertNameAndCareOf(c, "JOHN SMITH", "GENERAL CENTRE");
            assertSameDelivery(c, parse("JOHN SMITH", "2200 KINGSWAY"));
        }

        @Test
        @DisplayName("A street that starts with GENERAL keeps the street number written on the line above")
        void shouldKeepStreetBelowItsNumber() {
            var c = parse("JOHN SMITH", "123\nGENERAL CURRIE RD");

            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("GENERAL CURRIE");
            assertThat(c.streetType()).isEqualTo("RD");
            assertThat(c.careOf()).isEmpty();
        }

        @Test
        @DisplayName("GENERAL DELIVERY in a name above a street with no number is not read as the street")
        void shouldKeepNameAboveStreetWithoutNumber() {
            var c = parse("JOHN SMITH", "GENERAL DELIVERY PARK PLACE\nMAIN ST");

            assertNameAndCareOf(c, "JOHN SMITH", "GENERAL DELIVERY PARK PLACE");
            assertSameDelivery(c, parse("JOHN SMITH", "MAIN ST"));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"G.D. SMITH", "G.D SMITH"})
        @DisplayName("G.D. before another word is a person's initials even when there is no delivery line")
        void shouldReadInitialsAsName(String name) {
            var alone = parser.parseAddress(name + "\nTORONTO ON M5V 2Y7").components();
            assertNameAndCareOf(alone, name, "");
            assertThat(alone.addressType()).isEqualTo(AddressType.INCOMPLETE);

            var second = parse("JOHN SMITH", name);
            assertNameAndCareOf(second, "JOHN SMITH", name);
            assertThat(second.addressType()).isEqualTo(AddressType.INCOMPLETE);
        }

        @Test
        @DisplayName("A care-of already given is not replaced by a line the parser cannot place")
        void shouldKeepCareOfAlreadyGiven() {
            var c = parse("JOHN SMITH", "C/O JANE DOE\nGD HOLDINGS LTD\n123 MAIN ST");

            assertNameAndCareOf(c, "JOHN SMITH", "JANE DOE");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"GD MAIN", "GD BANFF", "GD PO", "GENERAL DELIVERY MAIN POST OFFICE", "GEN DEL BANFF"})
        @DisplayName("An identifier with other words is general delivery when no other line can be the delivery line")
        void shouldReadIdentifierWithOtherWords(String line) {
            // The names hold a street-type word (DR), a number and a box word. None of them is a delivery
            // line. 1234567 ONTARIO INC is itself read as a street (#96), so only the address type is checked
            for (String name : List.of("JOHN SMITH", "DR JOHN SMITH", "1234567 ONTARIO INC", "CP HOTELS")) {
                assertThat(parse(name, line).addressType()).as(name).isEqualTo(AddressType.GENERAL_DELIVERY);
            }
            assertGeneralDeliveryOnly(parse("JOHN SMITH", line));
            // Nor is a unit, a site with no route, or a care-of line with a street-type word
            assertThat(parse("JOHN SMITH", line + "\n2ND FLOOR").addressType()).isEqualTo(AddressType.GENERAL_DELIVERY);
            assertThat(parse("JOHN SMITH", line + "\nSITE 6 COMP 10").addressType())
                    .isEqualTo(AddressType.GENERAL_DELIVERY);
            assertThat(parse("JOHN SMITH", line + "\nC/O DR JANE DOE").addressType())
                    .isEqualTo(AddressType.GENERAL_DELIVERY);
            assertThat(parse("JOHN SMITH", line).isComplete()).isTrue();
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // GENERAL is an ordinary word of a street's name
                    "GENERAL CURRIE RD | GENERAL CURRIE | RD",
                    "GENERAL AVE       | GENERAL        | AVE",
                    // PR is a Manitoba provincial road before a number, and promenade before a name
                    "PR 206            | PR 206         |",
                    "PR DES ERABLES    | PR DES ERABLES |"
                })
        @DisplayName("A street with no number that starts with GENERAL or PR is still a street")
        void shouldKeepStreetWithoutNumber(String line, String streetName, String streetType) {
            var c = parse("JOHN SMITH", line);

            assertThat(c.addressType()).isEqualTo(AddressType.CIVIC);
            assertThat(c.streetName()).isEqualTo(streetName);
            assertThat(c.streetType()).isEqualTo(streetType == null ? "" : streetType);
            assertThat(c.careOf()).isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "GD, CALGARY AB T0H 1A0                           | CALGARY  |",
                    "GD STN A, CALGARY AB T0H 1A0                     | CALGARY  |",
                    "GD, STN A, CALGARY AB T0H 1A0                    | CALGARY  |",
                    "GD STATION A, CALGARY AB T0H 1A0                 | CALGARY  |",
                    "GD LCD MAIN, CALGARY AB T0H 1A0                  | CALGARY  |",
                    "GENERAL DELIVERY, CALGARY, AB, T0H 1A0           | CALGARY  |",
                    "PR, MONTREAL QC H2X 1Y4                          | MONTREAL |",
                    "POSTE RESTANTE SUCC A, MONTREAL QC H2X 1Y4       | MONTREAL |",
                    "APT 4, GD, CALGARY AB T0H 1A0                    | CALGARY  | 4",
                    "2ND FLOOR, PR, MONTREAL QC H2X 1Y4               | MONTREAL | 2"
                })
        @DisplayName("On one line with commas, general delivery is not part of the city")
        void shouldReadGeneralDeliveryOnOneLine(String address, String city, String unit) {
            var c = parser.parseAddress(address).components();

            assertThat(c.addressType()).isEqualTo(AddressType.GENERAL_DELIVERY);
            assertThat(c.municipality()).isEqualTo(city);
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetName()).isEmpty();
            assertThat(c.careOf()).isEmpty();
        }

        @Test
        @DisplayName("On one line, a name starting with GENERAL after a unit is not part of the city")
        void shouldKeepGeneralOutOfCityOnOneLine() {
            var c = parser.parseAddress("2ND FLOOR, GENERAL HOSPITAL, TORONTO ON M5V 2Y7")
                    .components();

            assertThat(c.municipality()).isEqualTo("TORONTO");
            assertThat(c.unitNumber()).isEqualTo("2");
            assertThat(c.addressee()).isEqualTo("GENERAL HOSPITAL");
        }

        @Test
        @DisplayName("On one line, a name that starts like general delivery is the addressee")
        void shouldNotReadNameOnOneLineAsGeneralDelivery() {
            var c = parser.parseAddress("GD HOLDINGS LTD, 123 MAIN ST, TORONTO ON M5V 2Y7")
                    .components();

            assertThat(c.addressType()).isEqualTo(AddressType.CIVIC);
            assertThat(c.addressee()).isEqualTo("GD HOLDINGS LTD");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.municipality()).isEqualTo("TORONTO");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "POSTE RESTANTE CAFE",
                    "POSTE RESTANTE STATION CAFE",
                    "PR STATION INC",
                    "PR LCD DISPLAYS",
                    "G.D. SMITH",
                    "G.D. STATION CAFE",
                    "GD. HOLDINGS LTD",
                    "GEN DELIVERY SERVICES INC",
                    "GEN DELIVERY STATION INC"
                })
        @DisplayName(
                "A name that starts with a French identifier or a loose spelling is kept below the delivery line too")
        void shouldKeepNameBelowDeliveryLine(String name) {
            for (String delivery : List.of(
                    "123 MAIN ST",
                    "2200 KINGSWAY",
                    "5-2200 KINGSWAY",
                    "2200 KINGSWAY\nSUITE 400",
                    "PO BOX 100",
                    "RR 2",
                    "SITE 6 COMP 10 RR 8",
                    "GD STN A")) {
                var c = parse(delivery, name);

                assertThat(c).as(delivery).isEqualTo(withAddressee(parse(delivery, "ACME WIDGETS"), name));
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"POSTE RESTANTE CAFE", "G.D. STATION CAFE", "GEN DELIVERY SERVICES INC"})
        @DisplayName("Below a person's name and a street with no type or no number, such a name goes to care-of")
        void shouldKeepNameBelowUnclearStreet(String name) {
            for (String street : List.of("2200 KINGSWAY", "MAIN ST", "A-28 RIVERS DR", "BSMT-30 SANDMERE AVE")) {
                var c = parse("JOHN SMITH", street + "\n" + name);

                assertNameAndCareOf(c, "JOHN SMITH", name);
                assertSameDelivery(c, parse("JOHN SMITH", street));
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "POSTE RESTANTE CAFE",
                    "POSTE RESTANTE STATION CAFE",
                    "G.D. STATION CAFE",
                    "GD. HOLDINGS LTD",
                    "GEN. DEL. TRUCKING",
                    "GEN DELIVERY SERVICES INC"
                })
        @DisplayName("With no delivery line, such a name is still a name")
        void shouldNotReadNameAsGeneralDelivery(String name) {
            var strict = parser.parseAddress(
                    "JOHN SMITH\n" + name + "\nMONTREAL QC H2X 1Y4", AddressParserService.ParsingStrategy.STRICT);

            assertNameAndCareOf(strict.components(), "JOHN SMITH", name);
            assertThat(strict.components().addressType()).isEqualTo(AddressType.INCOMPLETE);
            assertThat(strict.successful()).isFalse();
            assertThat(strict.errors()).contains("Missing delivery address");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"POSTE RESTANTE CENTRE-VILLE", "GEN DELIVERY MAIN", "G.D. STATION A"})
        @DisplayName("Known limit: these post offices are not read as general delivery, since a name can look the same")
        void shouldStillNotReadPostOfficeThatLooksLikeName(String line) {
            // POSTE RESTANTE CAFE, GEN DELIVERY SERVICES, G.D. STATION CAFE. Canada Post writes POSTE RESTANTE SUCC
            // CENTRE-VILLE and GD STN A
            var c = parse("JOHN SMITH", line);

            assertNameAndCareOf(c, "JOHN SMITH", line);
            assertThat(c.addressType()).isEqualTo(AddressType.INCOMPLETE);
        }

        @Test
        @DisplayName(
                "Known limit: a name that starts like general delivery, with no delivery line, is general delivery")
        void shouldStillReadNameWithoutDeliveryLineAsGeneralDelivery() {
            // Nothing on the line tells GD HOLDINGS LTD from GD MAIN, and no other line can be the delivery line
            var c = parse("JOHN SMITH", "GD HOLDINGS LTD");

            assertGeneralDeliveryOnly(c);
            assertNameAndCareOf(c, "JOHN SMITH", "");
            // So strict parsing accepts an address that has no delivery line
            assertThat(c.isComplete()).isTrue();
        }

        @Test
        @DisplayName(
                "Known limit: such a name below a street with no type, no number or a lettered unit is general delivery")
        void shouldStillReadNameBelowUnclearStreetAsGeneralDelivery() {
            // Above general delivery, 2200 KINGSWAY and MAIN ST look the same as the names 1234567 ONTARIO INC and
            // DR JOHN SMITH, and A-28 RIVERS DR looks like A-1 AUTO CENTRE. The street fields are still right
            for (String street : List.of("2200 KINGSWAY", "MAIN ST", "A-28 RIVERS DR")) {
                var c = parse("JOHN SMITH", street + "\nGD HOLDINGS LTD");

                assertThat(c.addressType()).isEqualTo(AddressType.GENERAL_DELIVERY);
                assertNameAndCareOf(c, "JOHN SMITH", "");
                assertThat(c.streetName()).isEqualTo(parse("JOHN SMITH", street).streetName());
            }
        }

        @Test
        @DisplayName("Known limit: of two lines that start like general delivery, neither is read as the name")
        void shouldStillReadBothLinesAsGeneralDelivery() {
            // GD HOLDINGS LTD would be the name if GD MAIN were known to be the delivery line
            var c = parse("GD HOLDINGS LTD", "GD MAIN");

            assertGeneralDeliveryOnly(c);
            assertNameAndCareOf(c, "", "");
        }

        private AddressComponents parse(String name, String lines) {
            return parser.parseAddress(name + "\n" + lines + "\nTORONTO ON M5V 2Y7")
                    .components();
        }

        private void assertNameAndCareOf(AddressComponents c, String addressee, String careOf) {
            assertThat(c.addressee()).isEqualTo(addressee);
            assertThat(c.careOf()).isEqualTo(careOf);
        }

        private void assertGeneralDeliveryOnly(AddressComponents c) {
            assertThat(c.addressType()).isEqualTo(AddressType.GENERAL_DELIVERY);
            assertThat(c.careOf()).isEmpty();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.streetName()).isEmpty();
            assertThat(c.streetType()).isEmpty();
            assertThat(c.postalBoxNumber()).isEmpty();
            assertThat(c.ruralRoute()).isEmpty();
        }

        /** Every field but the addressee and care-of. */
        private void assertSameDelivery(AddressComponents c, AddressComponents expected) {
            assertThat(c)
                    .usingRecursiveComparison()
                    .ignoringFields("addressee", "careOf")
                    .isEqualTo(expected);
        }

        private AddressComponents withAddressee(AddressComponents c, String addressee) {
            return new AddressComponents(
                    addressee,
                    c.careOf(),
                    c.unitNumber(),
                    c.floor(),
                    c.building(),
                    c.streetNumber(),
                    c.streetName(),
                    c.streetType(),
                    c.streetDirection(),
                    c.postalBoxNumber(),
                    c.ruralRoute(),
                    c.siteInfo(),
                    c.municipality(),
                    c.province(),
                    c.postalCode(),
                    c.country(),
                    c.addressType(),
                    c.parsingMode(),
                    c.isComplete());
        }
    }

    @Nested
    @DisplayName("Rural Address Parsing")
    class RuralAddressTests {

        @Test
        @DisplayName("Should parse rural route address")
        void shouldParseRuralRouteAddress() {
            String address = """
                FARM OWNER
                RR 5 STN MAIN
                RURAL TOWN AB T0L 1K0
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressType()).isEqualTo(AddressType.RURAL_ROUTE);
            assertThat(result.components().ruralRoute()).isEqualTo("5");
        }

        @Test
        @DisplayName("Should parse rural route with site info")
        void shouldParseRuralRouteWithSite() {
            String address = """
                RURAL RESIDENT
                SITE 6 COMP 10
                RR 2
                SMALL TOWN SK S0S 0S0
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().ruralRoute()).isEqualTo("2");
            assertThat(result.components().siteInfo()).isNotEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"R R", "R. R."})
        void shouldParseSpacedRuralRoutePrefixes(String prefix) {
            var result = parser.parseAddress("FARM OWNER\n" + prefix + " 5 STN MAIN\nRURAL TOWN AB T0L 1K0");

            assertThat(result.components().addressType()).isEqualTo(AddressType.RURAL_ROUTE);
            assertThat(result.components().ruralRoute()).isEqualTo("5");
        }

        @ParameterizedTest
        @ValueSource(strings = {"RR", "R.R.", "R R", "R. R."})
        void shouldSplitRuralRouteFromSiteLine(String prefix) {
            for (String site : List.of("SITE 4 BOX 23", "SITE 4 COMP 23", "COMP 23", "EMPL 4")) {
                var result = parser.parseAddress("FARM OWNER\n" + site + " " + prefix + " 5\nTORONTO ON M5V 2Y7");

                assertThat(result.components().siteInfo()).isEqualTo(site);
                assertThat(result.components().ruralRoute()).isEqualTo("5");
                assertThat(result.components().addressType()).isEqualTo(AddressType.RURAL_ROUTE);
            }
        }

        @ParameterizedTest
        @ValueSource(strings = {"SITE 4 BOX 23", "SITE 4 BOX 23 RR", "SITE 4 BOX 23 R R"})
        void shouldPreserveSiteWithoutValidRuralRouteSuffix(String site) {
            var result = parser.parseAddress(site + "\nTORONTO ON M5V 2Y7");

            assertThat(result.components().siteInfo()).isEqualTo(site);
            assertThat(result.components().ruralRoute()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Care Of Parsing")
    class CareOfTests {

        @Test
        @DisplayName("Should parse care of address")
        void shouldParseCareOfAddress() {
            String address = """
                JOHN SMITH
                C/O JANE DOE
                123 MAIN STREET
                TORONTO ON M5V 2Y7
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().careOf()).isEqualTo("JANE DOE");
        }

        @Test
        @DisplayName("Should parse French care of")
        void shouldParseFrenchCareOf() {
            String address = """
                JEAN DUPONT
                A/S MARIE MARTIN
                456 RUE EXAMPLE
                QUÉBEC QC G1G 1G1
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().careOf()).isEqualTo("MARIE MARTIN");
        }
    }

    @Nested
    @DisplayName("Country Specification")
    class CountryTests {

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON M1C 1A4\nCANADA",
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON M1C 1A4 CANADA"
                })
        @DisplayName("Should parse addresses with country in various positions")
        void shouldParseAddressesWithCountry(String address) {
            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().country()).isEqualTo("CANADA");
            assertThat(result.warnings()).contains("Country specification is redundant for Canadian addresses");
        }
    }

    @Nested
    @DisplayName("Region Line Province Detection")
    class RegionLineProvinceTests {

        @Test
        @DisplayName("Should keep a municipality containing a province code intact (NIAGARA ON THE LAKE)")
        void shouldKeepMunicipalityContainingProvinceCode() {
            var result = parser.parseAddress("JOHN SMITH\n1875 LAKESHORE RD\nNIAGARA ON THE LAKE ON L0S 1J0");

            assertThat(result.successful()).isTrue();
            assertThat(result.components().municipality()).isEqualTo("NIAGARA ON THE LAKE");
            assertThat(result.components().province()).isEqualTo("ON");
            assertThat(result.components().postalCode()).isEqualTo("L0S 1J0");
        }

        @Test
        @DisplayName("Should keep the municipality intact when the postal code has no space")
        void shouldKeepMunicipalityIntactWithUnspacedPostalCode() {
            var result = parser.parseAddress("JOHN SMITH\n6 SEYVAL PL\nNIAGARA ON THE LAKE ON  L0S1J0");

            assertThat(result.components().municipality()).isEqualTo("NIAGARA ON THE LAKE");
            assertThat(result.components().province()).isEqualTo("ON");
            assertThat(result.components().postalCode()).isEqualTo("L0S 1J0");
        }

        @Test
        @DisplayName("Should keep the municipality intact when the postal code is on its own line")
        void shouldKeepMunicipalityIntactWithPostalCodeOnOwnLine() {
            var result = parser.parseAddress("JOHN SMITH\n17 BROCK ST\nNIAGARA ON THE LAKE ON\nL0S 1J0");

            assertThat(result.components().municipality()).isEqualTo("NIAGARA ON THE LAKE");
            assertThat(result.components().province()).isEqualTo("ON");
            assertThat(result.components().postalCode()).isEqualTo("L0S 1J0");
        }

        @Test
        @DisplayName("Should prefer the province nearest the postal code when the municipality contains another code")
        void shouldPreferProvinceNearestPostalCodeForNonOntarioCode() {
            // "NB" inside the municipality must not be taken as New Brunswick
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nPORT NB HARBOUR NS B0J 1J0");

            assertThat(result.components().municipality()).isEqualTo("PORT NB HARBOUR");
            assertThat(result.components().province()).isEqualTo("NS");
            assertThat(result.components().postalCode()).isEqualTo("B0J 1J0");
        }

        @Test
        @DisplayName("Should keep the municipality intact when the province is written as a full name")
        void shouldKeepMunicipalityIntactWithFullProvinceName() {
            var result = parser.parseAddress("JOHN SMITH\n1875 LAKESHORE RD\nNIAGARA ON THE LAKE ONTARIO L0S 1J0");

            assertThat(result.components().municipality()).isEqualTo("NIAGARA ON THE LAKE");
            assertThat(result.components().province()).isEqualTo("ON");
            assertThat(result.components().postalCode()).isEqualTo("L0S 1J0");
        }

        @Test
        @DisplayName("Should keep the municipality intact in a comma-separated single-line address")
        void shouldKeepMunicipalityIntactInCommaSeparatedAddress() {
            var result = parser.parseAddress("1875 LAKESHORE RD, NIAGARA ON THE LAKE, ON L0S 1J0");

            assertThat(result.components().streetNumber()).isEqualTo("1875");
            assertThat(result.components().streetName()).isEqualTo("LAKESHORE");
            assertThat(result.components().municipality()).isEqualTo("NIAGARA ON THE LAKE");
            assertThat(result.components().province()).isEqualTo("ON");
            assertThat(result.components().postalCode()).isEqualTo("L0S 1J0");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON M5V 2Y7",
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON M5V 2Y7 CANADA",
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON"
                })
        @DisplayName("Should still find a province that appears only once")
        void shouldStillFindSingleProvince(String address) {
            var result = parser.parseAddress(address);

            assertThat(result.components().municipality()).isEqualTo("TORONTO");
            assertThat(result.components().province()).isEqualTo("ON");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC BC",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC BC\nV1M 2B3",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC BC CANADA",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC BC V1M 2B3",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC BC BC V1M 2B3",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY, BC, BC V1M 2B3",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC V1M 2B3 BC",
                    "JOHN SMITH\n20852 78B AVE\nLANGLEY BC BRITISH COLUMBIA V1M 2B3",
                    "20852 78B AVE, LANGLEY BC BC V1M 2B3"
                })
        @DisplayName("Should keep a repeated province code out of the municipality")
        void shouldKeepRepeatedProvinceCodeOutOfMunicipality(String address) {
            var result = parser.parseAddress(address);

            assertThat(result.components().municipality()).isEqualTo("LANGLEY");
            assertThat(result.components().province()).isEqualTo("BC");
        }

        @Test
        @DisplayName("Should leave the postal code and country alone when the province code is repeated")
        void shouldLeavePostalCodeAndCountryAloneWhenProvinceCodeIsRepeated() {
            var result = parser.parseAddress("JOHN SMITH\n20852 78B AVE\nLANGLEY BC BC V1M 2B3 CANADA");

            assertThat(result.components().streetNumber()).isEqualTo("20852");
            assertThat(result.components().municipality()).isEqualTo("LANGLEY");
            assertThat(result.components().province()).isEqualTo("BC");
            assertThat(result.components().postalCode()).isEqualTo("V1M 2B3");
            assertThat(result.components().country()).isEqualTo("CANADA");
        }

        @Test
        @DisplayName("Should drop a province code that is followed by the province name")
        void shouldDropProvinceCodeFollowedByProvinceName() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nTORONTO ON ONTARIO");

            assertThat(result.components().municipality()).isEqualTo("TORONTO");
            assertThat(result.components().province()).isEqualTo("ON");
        }

        @Test
        @DisplayName("Should leave the municipality empty when the line holds only a repeated province code")
        void shouldLeaveMunicipalityEmptyWhenLineHoldsOnlyRepeatedProvinceCode() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nBC BC V1M 2B3");

            assertThat(result.components().municipality()).isEmpty();
            assertThat(result.components().province()).isEqualTo("BC");
            assertThat(result.components().postalCode()).isEqualTo("V1M 2B3");
        }

        @Test
        @DisplayName("Known limit: a hyphen between the copies means the earlier one is not taken as a repeat")
        void shouldNotTakeCopyBeforeHyphenAsRepeat() {
            var result = parser.parseAddress("JOHN SMITH\n20852 78B AVE\nLANGLEY BC - BC");

            assertThat(result.components().municipality()).isEqualTo("LANGLEY BC -");
            assertThat(result.components().province()).isEqualTo("BC");
        }

        @Test
        @DisplayName("Known limit: a country between the copies means the earlier one is not taken as a repeat")
        void shouldNotTakeCopyBeforeCountryAsRepeat() {
            var result = parser.parseAddress("JOHN SMITH\n20852 78B AVE\nLANGLEY BC CANADA BC");

            assertThat(result.components().municipality()).isEqualTo("LANGLEY BC");
            assertThat(result.components().province()).isEqualTo("BC");
            assertThat(result.components().country()).isEqualTo("CANADA");
        }

        @Test
        @DisplayName("Should keep the municipality intact when its province code is repeated after it")
        void shouldKeepMunicipalityContainingProvinceCodeWhenCodeIsRepeated() {
            var result = parser.parseAddress("JOHN SMITH\n1875 LAKESHORE RD\nNIAGARA ON THE LAKE ON ON L0S 1J0");

            assertThat(result.components().municipality()).isEqualTo("NIAGARA ON THE LAKE");
            assertThat(result.components().province()).isEqualTo("ON");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "JEAN TREMBLAY\n12 RUE SAINT-JEAN\nQUEBEC QC G1R 1P8",
                    "JEAN TREMBLAY\n12 RUE SAINT-JEAN\nQUEBEC QC QC G1R 1P8",
                    "JEAN TREMBLAY\n12 RUE SAINT-JEAN\nQUEBEC, QC G1R 1P8"
                })
        @DisplayName("Should not take a municipality named like its province as a repeat of the province")
        void shouldNotTakeMunicipalityNamedLikeProvinceAsRepeat(String address) {
            var result = parser.parseAddress(address);

            assertThat(result.components().municipality()).isEqualTo("QUEBEC");
            assertThat(result.components().province()).isEqualTo("QC");
        }

        @Test
        @DisplayName("Should not merge two different province codes written in a row")
        void shouldNotMergeDifferentProvinceCodes() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nPORT NB NS B0J 1J0");

            assertThat(result.components().municipality()).isEqualTo("PORT NB");
            assertThat(result.components().province()).isEqualTo("NS");
        }
    }

    @Nested
    @DisplayName("Parsing Modes")
    class ParsingModeTests {

        @Test
        @DisplayName("Lenient mode should accept incomplete addresses")
        void lenientModeShouldAcceptIncompleteAddresses() {
            String incompleteAddress = """
                PERSON NAME
                SOME STREET
                """;

            var result = parser.parseAddress(incompleteAddress);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressee()).isEqualTo("PERSON NAME");
            assertThat(result.components().isComplete()).isFalse();
        }

        @Test
        @DisplayName("Should parse complete address successfully")
        void shouldParseCompleteAddress() {
            String completeAddress = """
                JOHN SMITH
                123 MAIN STREET
                TORONTO ON M5V 2Y7
                """;

            var result = parser.parseAddress(completeAddress);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().isComplete()).isTrue();
        }

        @Test
        @DisplayName("Strict mode should reject incomplete addresses")
        void strictModeShouldRejectIncompleteAddresses() {
            String incompleteAddress = """
                PERSON NAME
                SOME STREET
                """;

            var result = parser.parseAddress(incompleteAddress, AddressParserService.ParsingStrategy.STRICT);

            assertThat(result.successful()).isFalse();
            assertThat(result.hasErrors()).isTrue();
            assertThat(result.errors()).contains("Address is not complete for mailing purposes");
        }

        @Test
        @DisplayName("Strict mode should accept complete addresses")
        void strictModeShouldAcceptCompleteAddresses() {
            String completeAddress = """
                JOHN SMITH
                123 MAIN STREET
                TORONTO ON M5V 2Y7
                """;

            var result = parser.parseAddress(completeAddress, AddressParserService.ParsingStrategy.STRICT);

            assertThat(result.successful()).isTrue();
            assertThat(result.modeUsed()).isEqualTo(ParsingMode.STRICT);
            assertThat(result.components().isComplete()).isTrue();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "4-123 MAIN ST, TORONTO ON M5V 2Y7",
                    "4-123 Main St, Toronto, ON, M5V 2Y7",
                    "123 MAIN ST / TORONTO ON M5V 2Y7",
                    "123 MAIN ST / APT 4 / TORONTO ON M5V 2Y7",
                    "123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4",
                    "PO BOX 100 / TORONTO ON M5V 2Y7",
                    "RR 2 / STONY PLAIN AB T7Z 1X1",
                    "GD STN A / CALGARY AB T0H 1A0"
                })
        @DisplayName("Strict parsing does not require a name, and warns when there is none")
        void shouldAcceptAddressWithoutName(String lines) {
            String address = lines.replace(" / ", "\n");

            var strict = parser.parseAddress(address, ParsingStrategy.STRICT);
            assertThat(strict.successful()).isTrue();
            assertThat(strict.errors()).isEmpty();
            assertThat(strict.components().hasAddressee()).isFalse();
            assertThat(strict.components().isComplete()).isTrue();
            assertThat(strict.warnings()).containsExactly("No addressee");

            // Not read a second time in lenient mode
            var auto = parser.parseAddress(address, ParsingStrategy.STRICT_THEN_LENIENT);
            assertThat(auto.modeUsed()).isEqualTo(ParsingMode.STRICT);
            assertThat(auto.warnings()).containsExactly("No addressee");

            var named = parser.parseAddress("JOHN SMITH\n" + address, ParsingStrategy.STRICT);
            assertThat(named.successful()).isTrue();
            assertThat(named.warnings()).isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT 4 / TORONTO ON M5V 2Y7         | Missing delivery address",
                    "ACME WIDGETS / TORONTO ON M5V 2Y7  | Missing delivery address",
                    "123 MAIN ST / TORONTO ON           | Missing postal code",
                    "123 MAIN ST / M5V 2Y7              | Missing municipality"
                })
        @DisplayName("Strict parsing without a name still rejects an address that lacks another part")
        void shouldRejectIncompleteAddressWithoutName(String lines, String error) {
            var strict = parser.parseAddress(lines.replace(" / ", "\n"), ParsingStrategy.STRICT);

            assertThat(strict.successful()).isFalse();
            assertThat(strict.components().isComplete()).isFalse();
            assertThat(strict.errors()).containsExactly("Address is not complete for mailing purposes", error);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"24 HOUR PET CENTRE", "729 STUDIO"})
        @DisplayName("Known limit: with only a city, a name that looks like a street is accepted by strict parsing")
        void shouldStillAcceptStreetLikeNameWithOnlyCity(String name) {
            for (String address :
                    List.of(name + "\nTORONTO ON M5V 2Y7", "JOHN SMITH\n" + name + "\nTORONTO ON M5V 2Y7")) {
                var strict = parser.parseAddress(address, ParsingStrategy.STRICT);
                assertThat(strict.components().streetNumber()).as(address).isEqualTo(name.split(" ")[0]);
                assertThat(strict.successful()).as(address).isTrue();
            }
        }

        @Test
        @DisplayName("Strict-then-lenient should fall back on incomplete address")
        void strictThenLenientShouldFallBack() {
            String incompleteAddress = """
                PERSON NAME
                SOME STREET
                """;

            var result =
                    parser.parseAddress(incompleteAddress, AddressParserService.ParsingStrategy.STRICT_THEN_LENIENT);

            assertThat(result.successful()).isTrue();
            assertThat(result.modeUsed()).isEqualTo(ParsingMode.LENIENT);
            assertThat(result.components().addressee()).isEqualTo("PERSON NAME");
            assertThat(result.components().isComplete()).isFalse();
        }

        @Test
        @DisplayName("Strict-then-lenient should use strict for complete address")
        void strictThenLenientShouldUseStrictForComplete() {
            String completeAddress = """
                JOHN SMITH
                123 MAIN STREET
                TORONTO ON M5V 2Y7
                """;

            var result = parser.parseAddress(completeAddress, AddressParserService.ParsingStrategy.STRICT_THEN_LENIENT);

            assertThat(result.successful()).isTrue();
            assertThat(result.modeUsed()).isEqualTo(ParsingMode.STRICT);
            assertThat(result.components().isComplete()).isTrue();
        }
    }

    @Nested
    @DisplayName("Messy Input Handling")
    class MessyInputTests {

        @Test
        @DisplayName("Should handle excessive whitespace")
        void shouldHandleExcessiveWhitespace() {
            String messyAddress = """
                JOHN     SMITH
                123   MAIN    STREET
                TORONTO    ON    M5V 2Y7
                """;

            var result = parser.parseAddress(messyAddress);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressee()).isEqualTo("JOHN SMITH");
        }

        @Test
        @DisplayName("Should handle mixed case")
        void shouldHandleMixedCase() {
            String mixedCaseAddress = """
                john smith
                123 main street
                toronto on m5v 2y7
                """;

            var result = parser.parseAddress(mixedCaseAddress);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().addressee()).isEqualTo("JOHN SMITH");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("Should handle postal code without space")
        void shouldHandlePostalCodeWithoutSpace() {
            String address = """
                JANE DOE
                456 ELM STREET
                VANCOUVER BC V6B2K1
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().postalCode()).isEqualTo("V6B 2K1");
        }
    }

    @Nested
    @DisplayName("Edge Cases")
    class EdgeCaseTests {

        @Test
        @DisplayName("Should handle null input")
        void shouldHandleNullInput() {
            var result = parser.parseAddress(null);

            assertThat(result.successful()).isFalse();
            assertThat(result.errors()).contains("Address text cannot be null or empty");
        }

        @Test
        @DisplayName("Should handle empty input")
        void shouldHandleEmptyInput() {
            var result = parser.parseAddress("");

            assertThat(result.successful()).isFalse();
            assertThat(result.errors()).contains("Address text cannot be null or empty");
        }

        @Test
        @DisplayName("Should handle single line address")
        void shouldHandleSingleLineAddress() {
            String singleLine = "JOHN SMITH 123 MAIN ST TORONTO ON M5V2Y7";

            var result = parser.parseAddress(singleLine);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().hasAddressee()).isTrue();
        }

        @Test
        @DisplayName("Should handle address with only postal code")
        void shouldHandleOnlyPostalCode() {
            String onlyPostalCode = "M5V 2Y7";

            var result = parser.parseAddress(onlyPostalCode);

            assertThat(result.successful()).isTrue();
            assertThat(result.components().postalCode()).isEqualTo("M5V 2Y7");
            assertThat(result.components().isComplete()).isFalse();
        }
    }

    @Nested
    @DisplayName("Batch Processing")
    class BatchProcessingTests {

        @Test
        @DisplayName("Should process multiple addresses")
        void shouldProcessMultipleAddresses() {
            var addresses = List.of(
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON M5V 2Y7",
                    "JANE DOE\nPO BOX 456\nVANCOUVER BC V6B 2K1",
                    "INCOMPLETE ADDRESS\nSOMEWHERE");

            var results = parser.parseAddresses(addresses);

            assertThat(results).hasSize(3);
            assertThat(results.get(0).successful()).isTrue();
            assertThat(results.get(1).successful()).isTrue();
            assertThat(results.get(2).successful()).isTrue();
            assertThat(results.get(2).components().isComplete()).isFalse();
        }

        @Test
        @DisplayName("Should generate batch statistics")
        void shouldGenerateBatchStatistics() {
            var addresses = List.of(
                    "JOHN SMITH\n123 MAIN ST\nTORONTO ON M5V 2Y7",
                    "JANE DOE\n456 ELM ST\nVANCOUVER BC V6B 2K1",
                    "INCOMPLETE\nSOMEWHERE");

            var results = parser.parseAddresses(addresses);
            var stats = parser.getBatchStatistics(results);

            assertThat(stats.totalAddresses()).isEqualTo(3);
            assertThat(stats.successfulParses()).isEqualTo(3);
            assertThat(stats.completeAddresses()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Address Components Model")
    class AddressComponentsModelTests {

        @Test
        @DisplayName("Should build components using builder pattern")
        void shouldBuildComponentsUsingBuilder() {
            var components = AddressComponents.builder()
                    .addressee("JOHN SMITH")
                    .streetNumber("123")
                    .streetName("MAIN")
                    .streetType("STREET")
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7")
                    .addressType(AddressType.CIVIC)
                    .parsingMode(ParsingMode.STRICT)
                    .isComplete(true)
                    .build();

            assertThat(components.addressee()).isEqualTo("JOHN SMITH");
            assertThat(components.hasAddressee()).isTrue();
            assertThat(components.isMailingValid()).isTrue();
        }

        @Test
        @DisplayName("Should format street address correctly")
        void shouldFormatStreetAddressCorrectly() {
            var components = AddressComponents.builder()
                    .unitNumber("5")
                    .streetNumber("123")
                    .streetName("MAIN")
                    .streetType("STREET")
                    .streetDirection("SE")
                    .addressType(AddressType.CIVIC)
                    .build();

            var formatted = components.getFormattedStreetAddress();

            assertThat(formatted).isPresent();
            assertThat(formatted.get()).isEqualTo("5-123 MAIN STREET SE");
        }

        @Test
        @DisplayName("Should return full street name (name + type + direction)")
        void shouldReturnFullStreetName() {
            var components = AddressComponents.builder()
                    .streetName("EVERITT")
                    .streetType("DRIVE")
                    .streetDirection("NORTH")
                    .build();

            assertThat(components.getFullStreetName()).isPresent();
            assertThat(components.getFullStreetName().get()).isEqualTo("EVERITT DRIVE NORTH");
        }

        @Test
        @DisplayName("Full street name with name only (no type or direction)")
        void fullStreetNameOnly() {
            var components =
                    AddressComponents.builder().streetName("GRANDE ALLÉE").build();

            assertThat(components.getFullStreetName()).isPresent();
            assertThat(components.getFullStreetName().get()).isEqualTo("GRANDE ALLÉE");
        }

        @Test
        @DisplayName("Full street name is empty when no street name")
        void fullStreetNameEmpty() {
            var components = AddressComponents.builder().build();
            assertThat(components.getFullStreetName()).isEmpty();
        }

        @Test
        @DisplayName("Should format complete address correctly")
        void shouldFormatCompleteAddressCorrectly() {
            var components = AddressComponents.builder()
                    .addressee("JOHN SMITH")
                    .careOf("JANE DOE")
                    .streetNumber("123")
                    .streetName("MAIN")
                    .streetType("STREET")
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7")
                    .addressType(AddressType.CIVIC)
                    .build();

            String formatted = components.getFormattedAddress();

            assertThat(formatted).contains("JOHN SMITH");
            assertThat(formatted).contains("C/O JANE DOE");
            assertThat(formatted).contains("123 MAIN STREET");
            assertThat(formatted).contains("TORONTO ON  M5V 2Y7");
        }

        @Test
        @DisplayName("Should validate mailing requirements")
        void shouldValidateMailingRequirements() {
            var completeComponents = AddressComponents.builder()
                    .addressee("JOHN SMITH")
                    .streetNumber("123")
                    .streetName("MAIN")
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7")
                    .addressType(AddressType.CIVIC)
                    .build();

            var incompleteComponents = AddressComponents.builder()
                    .addressee("JOHN SMITH")
                    .streetName("MAIN")
                    .addressType(AddressType.CIVIC)
                    .build();

            assertThat(completeComponents.isMailingValid()).isTrue();
            assertThat(incompleteComponents.isMailingValid()).isFalse();
        }

        @Test
        @DisplayName("Mailing needs a place to deliver to, a municipality, a province and a postal code, but no name")
        void shouldNotNeedNameForMailing() {
            assertThat(region().build().isMailingValid()).isFalse();
            assertThat(region().streetName("MAIN").build().isMailingValid()).isTrue();
            assertThat(region().postalBoxNumber("100").build().isMailingValid()).isTrue();
            assertThat(region().ruralRoute("2").build().isMailingValid()).isTrue();
            assertThat(region().addressType(AddressType.GENERAL_DELIVERY)
                            .build()
                            .isMailingValid())
                    .isTrue();

            assertThat(region().streetName("MAIN").municipality("").build().isMailingValid())
                    .isFalse();
            assertThat(region().streetName("MAIN").province("").build().isMailingValid())
                    .isFalse();
            assertThat(region().streetName("MAIN").postalCode("").build().isMailingValid())
                    .isFalse();
        }

        @Test
        @DisplayName("The builder and normalize() keep every component")
        void shouldKeepEveryComponent() throws ReflectiveOperationException {
            var parts = AddressComponents.class.getRecordComponents();
            var types = new Class<?>[parts.length];
            var values = new Object[parts.length];
            var builder = AddressComponents.builder();
            for (int i = 0; i < parts.length; i++) {
                String name = parts[i].getName();
                types[i] = parts[i].getType();
                if (types[i] == String.class) values[i] = "VALUE OF " + name.toUpperCase();
                else if (types[i] == boolean.class) values[i] = true;
                else values[i] = types[i].getEnumConstants()[0]; // not what the builder starts with
                AddressComponents.Builder.class.getMethod(name, types[i]).invoke(builder, values[i]);
            }
            var expected = AddressComponents.class.getConstructor(types).newInstance(values);

            assertThat(builder.build()).isEqualTo(expected);
            for (var strategy : NormalizationStrategy.values()) {
                // The words are no street type and no direction, so nothing changes
                assertThat(expected.normalize(strategy)).isEqualTo(expected);
            }
        }

        @Test
        @DisplayName("The constructor without a floor and a building leaves both empty")
        void shouldKeepOldConstructor() {
            var components = new AddressComponents(
                    "JOHN SMITH",
                    "JANE DOE",
                    "5",
                    "123",
                    "MAIN",
                    "ST",
                    "W",
                    "100",
                    "2",
                    "SITE 6",
                    "TORONTO",
                    "ON",
                    "M5V 2Y7",
                    "CANADA",
                    AddressType.MIXED,
                    ParsingMode.STRICT,
                    true);

            assertThat(components)
                    .isEqualTo(AddressComponents.builder()
                            .addressee("JOHN SMITH")
                            .careOf("JANE DOE")
                            .unitNumber("5")
                            .streetNumber("123")
                            .streetName("MAIN")
                            .streetType("ST")
                            .streetDirection("W")
                            .postalBoxNumber("100")
                            .ruralRoute("2")
                            .siteInfo("SITE 6")
                            .municipality("TORONTO")
                            .province("ON")
                            .postalCode("M5V 2Y7")
                            .country("CANADA")
                            .addressType(AddressType.MIXED)
                            .parsingMode(ParsingMode.STRICT)
                            .isComplete(true)
                            .build());
            assertThat(components.hasFloor()).isFalse();
            assertThat(components.hasBuilding()).isFalse();
        }

        @Test
        @DisplayName("toString() shows a floor and a building only when there is one")
        void shouldShowFloorAndBuildingInText() {
            var both = region().floor("12").building("Tower B").build();

            assertThat(both.hasFloor()).isTrue();
            assertThat(both.hasBuilding()).isTrue();
            assertThat(both.toString()).contains("floor='12'", "building='TOWER B'");
            assertThat(region().build().toString()).doesNotContain("floor", "building");
        }

        private AddressComponents.Builder region() {
            return AddressComponents.builder()
                    .municipality("TORONTO")
                    .province("ON")
                    .postalCode("M5V 2Y7");
        }
    }

    @Nested
    @DisplayName("Validation and Warnings")
    class ValidationTests {

        @Test
        @DisplayName("Should generate warning for redundant country")
        void shouldGenerateWarningForRedundantCountry() {
            String address = """
                JOHN SMITH
                123 MAIN STREET
                TORONTO ON M5V 2Y7
                CANADA
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.warnings()).contains("Country specification is redundant for Canadian addresses");
        }

        @Test
        @DisplayName("Should generate warning for incomplete address")
        void shouldGenerateWarningForIncompleteAddress() {
            String incompleteAddress = """
                JOHN SMITH
                SOME STREET
                TORONTO
                """;

            var result = parser.parseAddress(incompleteAddress);

            assertThat(result.successful()).isTrue();
            assertThat(result.warnings()).contains("Address may be incomplete for mailing purposes");
        }

        @Test
        @DisplayName("Should generate warning for street name without number")
        void shouldGenerateWarningForStreetNameWithoutNumber() {
            String address = """
                JOHN SMITH
                MAIN STREET
                TORONTO ON M5V 2Y7
                """;

            var result = parser.parseAddress(address);

            assertThat(result.successful()).isTrue();
            assertThat(result.warnings()).contains("Street name provided without street number");
        }
    }

    @Nested
    @DisplayName("Performance Tests")
    class PerformanceTests {

        @Test
        @DisplayName("Should parse large batch efficiently")
        void shouldParseLargeBatchEfficiently() {
            var addresses = java.util.stream.IntStream.range(0, 1000)
                    .mapToObj(i -> String.format("""
                    PERSON %d
                    %d MAIN STREET
                    TORONTO ON M5V 2Y7
                    """, i, i + 100))
                    .toList();

            long startTime = System.currentTimeMillis();
            var results = parser.parseAddresses(addresses);
            long endTime = System.currentTimeMillis();

            assertThat(results).hasSize(1000);
            assertThat(results.stream().allMatch(AddressParserService.ParsingResult::successful))
                    .isTrue();

            long duration = endTime - startTime;
            assertThat(duration).isLessThan(10000);

            System.out.printf(
                    "Parsed 1000 addresses in %d ms (%.2f ms per address)%n", duration, (double) duration / 1000);
        }
    }

    @Nested
    @DisplayName("Normalization")
    class NormalizationTests {

        @Test
        @DisplayName("should normalize street type to full form")
        void shouldNormalizeStreetTypeToFullForm() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nTORONTO ON M5V 2Y7");
            var normalized = result.components().normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.streetType()).isEqualTo("STREET");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("should normalize street type to abbreviated form")
        void shouldNormalizeStreetTypeToAbbreviated() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN STREET\nTORONTO ON M5V 2Y7");
            var normalized = result.components().normalize(NormalizationStrategy.ABBREVIATED);
            assertThat(normalized.streetType()).isEqualTo("ST");
            assertThat(result.components().streetType()).isEqualTo("STREET");
        }

        @Test
        @DisplayName("should normalize direction to full form")
        void shouldNormalizeDirectionToFullForm() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST N\nTORONTO ON M5V 2Y7");
            var normalized = result.components().normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.streetDirection()).isEqualTo("NORTH");
            assertThat(result.components().streetDirection()).isEqualTo("N");
        }

        @Test
        @DisplayName("should normalize direction to abbreviated form")
        void shouldNormalizeDirectionToAbbreviated() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST NORTH\nTORONTO ON M5V 2Y7");
            var normalized = result.components().normalize(NormalizationStrategy.ABBREVIATED);
            assertThat(normalized.streetDirection()).isEqualTo("N");
            assertThat(result.components().streetDirection()).isEqualTo("NORTH");
        }

        @Test
        @DisplayName("should normalize French street type to full form")
        void shouldNormalizeFrenchStreetType() {
            var result = parser.parseAddress("JEAN DUPONT\n123 BOUL DES ÉRABLES\nMONTRÉAL QC H2X 1Y4");
            var normalized = result.components().normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.streetType()).isEqualTo("BOULEVARD");
        }

        @Test
        @DisplayName("should normalize French direction O to full form")
        void shouldNormalizeFrenchDirectionO() {
            var result = parser.parseAddress("JEAN DUPONT\n123 RUE PRINCIPALE O\nMONTRÉAL QC H2X 1Y4");
            var normalized = result.components().normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.streetDirection()).isEqualTo("OUEST");
        }

        @Test
        @DisplayName("should preserve non-type fields unchanged")
        void shouldPreserveOtherFields() {
            var result = parser.parseAddress("JOHN SMITH\n123 MAIN ST N\nTORONTO ON M5V 2Y7");
            var normalized = result.components().normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.addressee()).isEqualTo("JOHN SMITH");
            assertThat(normalized.streetNumber()).isEqualTo("123");
            assertThat(normalized.streetName()).isEqualTo("MAIN");
            assertThat(normalized.municipality()).isEqualTo("TORONTO");
            assertThat(normalized.province()).isEqualTo("ON");
            assertThat(normalized.postalCode()).isEqualTo("M5V 2Y7");
        }

        @Test
        @DisplayName("should leave unknown types unchanged")
        void shouldLeaveUnknownTypesUnchanged() {
            var components = AddressComponents.builder()
                    .streetType("UNKNOWNTYPE")
                    .streetDirection("XYZ")
                    .build();
            var normalized = components.normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.streetType()).isEqualTo("UNKNOWNTYPE");
            assertThat(normalized.streetDirection()).isEqualTo("XYZ");
        }

        @Test
        @DisplayName("should handle empty components gracefully")
        void shouldHandleEmptyComponents() {
            var components = AddressComponents.builder().build();
            var normalized = components.normalize(NormalizationStrategy.FULL_FORM);
            assertThat(normalized.streetType()).isEmpty();
            assertThat(normalized.streetDirection()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Lettered/Numbered Avenue Parsing")
    class LetteredAvenueTests {

        @Test
        @DisplayName("SK: AVENUE P with direction S")
        void skAvenueP_directionS() {
            var result = parser.parseAddress("402 AVENUE P S\nSASKATOON SK S7M 2L9");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE P");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetDirection()).isEqualTo("S");
        }

        @Test
        @DisplayName("SK: AVENUE A with direction N")
        void skAvenueA_directionN() {
            var result = parser.parseAddress("135 AVENUE A N\nSASKATOON SK S7M 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE A");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetDirection()).isEqualTo("N");
        }

        @Test
        @DisplayName("SK: AVENUE B with NE direction")
        void skAvenueB_directionNE() {
            var result = parser.parseAddress("5 AVENUE B NE\nMOOSE JAW SK S6H 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE B");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetDirection()).isEqualTo("NE");
        }

        @Test
        @DisplayName("ON: AVENUE N (no direction — N is the street letter)")
        void onAvenueN_noDirection() {
            var result = parser.parseAddress("1309 AVENUE N\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE N");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("ON: AVENUE S (no direction — S is the street letter)")
        void onAvenueS_noDirection() {
            var result = parser.parseAddress("1351 AVENUE S\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE S");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("ON: AVENUE O (no direction — O is the street letter)")
        void onAvenueO_noDirection() {
            var result = parser.parseAddress("2047 AVENUE O\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE O");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("ON: AVENUE + number")
        void onAvenueNumber() {
            var result = parser.parseAddress("149 AVENUE 3\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE 3");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
        }

        @Test
        @DisplayName("ON: AVENUE + alphanumeric")
        void onAvenueAlphanumeric() {
            var result = parser.parseAddress("149 AVENUE 4A\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE 4A");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
        }

        @Test
        @DisplayName("AVE abbreviation")
        void aveAbbreviation() {
            var result = parser.parseAddress("402 AVE P S\nSASKATOON SK S7M 2L9");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVE P");
            assertThat(result.components().streetType()).isEqualTo("AVE");
            assertThat(result.components().streetDirection()).isEqualTo("S");
        }

        @Test
        @DisplayName("With unit: APT + AVENUE letter")
        void withUnit_aptAvenueLetter() {
            var result = parser.parseAddress("APT 27 402 AVENUE P S\nSASKATOON SK S7M 2L9");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("27");
            assertThat(result.components().streetNumber()).isEqualTo("402");
            assertThat(result.components().streetName()).isEqualTo("AVENUE P");
            assertThat(result.components().streetDirection()).isEqualTo("S");
        }

        @Test
        @DisplayName("Regression: AVENUE DU PARC — French type-first split still works")
        void regression_avenueDuParc() {
            var result = parser.parseAddress("123 AVENUE DU PARC\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("DU PARC");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
        }

        @Test
        @DisplayName("Regression: RUE PRINCIPALE — French type-first unaffected")
        void regression_ruePrincipale() {
            var result = parser.parseAddress("123 RUE PRINCIPALE\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
        }

        @Test
        @DisplayName("Regression: RUE PRINCIPALE O — French with direction")
        void regression_ruePrincipaleO() {
            var result = parser.parseAddress("123 RUE PRINCIPALE O\nMONTRÉAL QC H2X 1Y4");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
            assertThat(result.components().streetDirection()).isEqualTo("O");
        }

        @Test
        @DisplayName("Regression: ROUTE + number — QC convention unchanged")
        void regression_routeNumber() {
            var result = parser.parseAddress("781 ROUTE 465\nMONCTON NB E1C 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("465");
            assertThat(result.components().streetType()).isEqualTo("ROUTE");
        }

        @Test
        @DisplayName("Regression: normal AVE suffix — 2ND AVE N")
        void regression_normalAveSuffix() {
            var result = parser.parseAddress("123 2ND AVE N\nSASKATOON SK S7M 2L9");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("2ND");
            assertThat(result.components().streetType()).isEqualTo("AVE");
            assertThat(result.components().streetDirection()).isEqualTo("N");
        }

        @Test
        @DisplayName("Regression: MAIN ST N — English pattern unaffected")
        void regression_mainStN() {
            var result = parser.parseAddress("123 MAIN ST N\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
            assertThat(result.components().streetDirection()).isEqualTo("N");
        }
    }

    @Nested
    @DisplayName("Hyphen and Ampersand Preservation in Street Names")
    class HyphenAmpersandTests {

        @Test
        @DisplayName("Adjacent hyphenated ordinals preserved: 2E-ET-3E")
        void adjacentHyphenOrdinals() {
            var result = parser.parseAddress("JEAN DUPONT\n631 2E-ET-3E RANG DE COLOMBOURG\nQUÉBEC QC G1K 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("2E-ET-3E RANG DE COLOMBOURG");
        }

        @Test
        @DisplayName("Adjacent hyphenated ordinals: 8E-ET-9E RANG")
        void adjacentHyphenOrdinals8e9e() {
            var result = parser.parseAddress("JEAN DUPONT\n234 8E-ET-9E RANG\nQUÉBEC QC G1K 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("8E-ET-9E");
            assertThat(result.components().streetType()).isEqualTo("RANG");
        }

        @Test
        @DisplayName("Adjacent hyphenated rang: DU 6E-RANG CH")
        void adjacentHyphenRang() {
            var result = parser.parseAddress("JEAN DUPONT\n100 DU 6E-RANG CH\nQUÉBEC QC G1K 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("DU 6E-RANG");
            assertThat(result.components().streetType()).isEqualTo("CH");
        }

        @Test
        @DisplayName("Concession with hyphenated numbers: 27-28 SIDERD")
        void hyphenatedSideroad() {
            var result = parser.parseAddress("115418 27-28 SIDERD\nINNISFIL ON L9S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("27-28");
            assertThat(result.components().streetType()).isEqualTo("SIDERD");
        }

        @Test
        @DisplayName("Ampersand preserved: 6 & 10 SIDERD")
        void ampersandPreserved() {
            var result = parser.parseAddress("JOHN SMITH\n182 6 & 10 SIDERD\nINNISFIL ON L9S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("6 & 10");
            assertThat(result.components().streetType()).isEqualTo("SIDERD");
        }

        @Test
        @DisplayName("Ampersand in highway: HWY 11 & 17")
        void ampersandHighway() {
            var result = parser.parseAddress("JOHN SMITH\n100 HWY 11 & 17\nTHUNDER BAY ON P7B 1A1");
            assertThat(result.successful()).isTrue();
            // HWY is not at the end so it's part of the name — parser preserves as-is
            assertThat(result.components().streetName()).isEqualTo("HWY 11 & 17");
        }

        @Test
        @DisplayName("Slash preserved in compound sideroad: 36/37 NOTTAWASAGA SIDERD")
        void slashCompoundSideroad() {
            var result = parser.parseAddress("7722 36/37 NOTTAWASAGA SIDERD\nINNISFIL ON L9S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("36/37 NOTTAWASAGA");
            assertThat(result.components().streetType()).isEqualTo("SIDERD");
        }

        @Test
        @DisplayName("Slash preserved in bilingual name: PETIT/LITTLE DOVER CH")
        void slashBilingualName() {
            var result = parser.parseAddress("73 PETIT/LITTLE DOVER CH\nMONCTON NB E1C 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PETIT/LITTLE DOVER");
            assertThat(result.components().streetType()).isEqualTo("CH");
        }

        @Test
        @DisplayName("Slash preserved in highway: HIGHWAY 11/17")
        void slashHighway() {
            var result = parser.parseAddress("512 HIGHWAY 11/17\nTHUNDER BAY ON P7B 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("HIGHWAY 11/17");
        }

        @Test
        @DisplayName("Spaced dash preserved: DRUMMOND RD - RTE 113 (PE dual-name)")
        void spacedDashPE() {
            var result = parser.parseAddress("455 DRUMMOND RD - RTE 113\nMONTAGUE PE C0A 1R0");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("DRUMMOND RD - RTE 113");
        }

        @Test
        @DisplayName("Spaced dash preserved: TALLY HO - SWORDS RD (ON boundary)")
        void spacedDashON() {
            var result = parser.parseAddress("667 TALLY HO - SWORDS RD\nINNISFIL ON L9S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("TALLY HO - SWORDS");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        @Test
        @DisplayName("Spaced dash preserved: BRAS D'OR - FLORENCE RD (NS bilingual)")
        void spacedDashNS() {
            var result = parser.parseAddress("115 BRAS D'OR - FLORENCE RD\nBRAS D'OR NS B1Y 2K5");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("BRAS D'OR - FLORENCE");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        // ---- Opposing direction pair preservation ----

        @Test
        @DisplayName("EAST WEST RD — opposing pair kept in name, not consumed as direction")
        void opposingPairEastWest() {
            var result = parser.parseAddress("949 EAST WEST RD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("EAST WEST");
            assertThat(result.components().streetType()).isEqualTo("RD");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("NORTH SOUTH DR — opposing pair kept in name")
        void opposingPairNorthSouth() {
            var result = parser.parseAddress("100 NORTH SOUTH DR\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("NORTH SOUTH");
            assertThat(result.components().streetType()).isEqualTo("DR");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("EAST-WEST RD — hyphenated form already a compound word")
        void opposingPairHyphenated() {
            var result = parser.parseAddress("949 EAST-WEST RD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("EAST-WEST");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        @Test
        @DisplayName("EAST/WEST RD — slashed form already a compound word")
        void opposingPairSlashed() {
            var result = parser.parseAddress("949 EAST/WEST RD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("EAST/WEST");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        // ---- Mid-name direction: only short abbreviations ----

        @Test
        @DisplayName("THE WEST MALL — WEST is part of name, not mid-name direction")
        void theWestMall() {
            var result = parser.parseAddress("APT 1214 545 THE WEST MALL\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("THE WEST");
            assertThat(result.components().streetType()).isEqualTo("MALL");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("PARK EAST DR — EAST is part of name, not mid-name direction")
        void parkEastDr() {
            var result = parser.parseAddress("100 PARK EAST DR\nWINNIPEG MB R3T 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PARK EAST");
            assertThat(result.components().streetType()).isEqualTo("DR");
            assertThat(result.components().streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("Regression: VICTORIA E ST — short form E still consumed as mid-name direction")
        void midNameShortFormStillWorks() {
            var result = parser.parseAddress("100 VICTORIA E ST\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("VICTORIA");
            assertThat(result.components().streetType()).isEqualTo("ST");
            assertThat(result.components().streetDirection()).isEqualTo("E");
        }

        @Test
        @DisplayName("Regression: MAIN ST N — suffix direction still works")
        void suffixDirectionStillWorks() {
            var result = parser.parseAddress("123 MAIN ST NORTH\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
            assertThat(result.components().streetDirection()).isEqualTo("NORTH");
        }

        @Test
        @DisplayName("Parentheses preserved: DRIVEWAY (THE)")
        void parenthesesPreserved() {
            var result = parser.parseAddress("APT 1003 20 DRIVEWAY (THE)\nOTTAWA ON K1S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("DRIVEWAY (THE)");
        }

        @Test
        @DisplayName("Parentheses preserved: PARKWAY (THE)")
        void parenthesesParkway() {
            var result = parser.parseAddress("55 PARKWAY (THE)\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PARKWAY (THE)");
        }

        @Test
        @DisplayName("Parenthetical civic number: (3195) SOME ST")
        void parentheticalCivicNumber() {
            var result = parser.parseAddress("(3195) MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetNumber()).isEqualTo("3195");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Adjacent hyphen NOT affected by spaced dash fix")
        void adjacentHyphenUnaffected() {
            var result = parser.parseAddress("631 2E-ET-3E RANG DE COLOMBOURG\nQUÉBEC QC G1K 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("2E-ET-3E RANG DE COLOMBOURG");
        }

        @Test
        @DisplayName("Regression: existing hyphenated names still work (CÔTE-DES-NEIGES)")
        void regressionHyphenatedFrenchName() {
            var result = parser.parseAddress("456 CHEMIN DE LA CÔTE-DES-NEIGES\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("CHEMIN");
            assertThat(result.components().streetName()).isEqualTo("DE LA CÔTE-DES-NEIGES");
        }

        @Test
        @DisplayName("Regression: unit-hyphen-civic still works (10-123)")
        void regressionUnitHyphenCivic() {
            var result = parser.parseAddress("10-123 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("10");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("Regression: fractional civic still works (123 1/2)")
        void regressionFractionalCivic() {
            var result = parser.parseAddress("123 1/2 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().streetNumber()).isEqualTo("123 1/2");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
        }
    }

    @Nested
    @DisplayName("NAR-Validated Street Type Abbreviations")
    class NarStreetTypeTests {

        @Test
        @DisplayName("CROIS recognized as Croissant (QC)")
        void croisRecognized() {
            var result = parser.parseAddress("231 CHAUMONT CROIS\nLAVAL QC H7N 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("CHAUMONT");
            assertThat(result.components().streetType()).isEqualTo("CROIS");
        }

        @Test
        @DisplayName("SIDERD recognized as Sideroad (ON)")
        void siderdRecognized() {
            var result = parser.parseAddress("1038 25 SIDERD\nINNISFIL ON L9S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("25");
            assertThat(result.components().streetType()).isEqualTo("SIDERD");
        }

        @Test
        @DisplayName("CONC recognized as Concession (ON)")
        void concRecognized() {
            var result = parser.parseAddress("1518 6 CONC\nINNISFIL ON L9S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("6");
            assertThat(result.components().streetType()).isEqualTo("CONC");
        }

        @Test
        @DisplayName("CIRCT recognized as Circuit (ON)")
        void circtRecognized() {
            var result = parser.parseAddress("APT 109 45 GREENBRAE CIRCT\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GREENBRAE");
            assertThat(result.components().streetType()).isEqualTo("CIRCT");
        }

        @Test
        @DisplayName("VILLGE recognized as Village (AB)")
        void villgeRecognized() {
            var result = parser.parseAddress("93 GRANDIN VILLGE\nST. ALBERT AB T8N 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("GRANDIN");
            assertThat(result.components().streetType()).isEqualTo("VILLGE");
        }

        @Test
        @DisplayName("RLE recognized as Ruelle (QC)")
        void rleRecognized() {
            var result = parser.parseAddress("125 DE L'ÉQUERRE RLE\nMONTRÉAL QC H2X 1Y4");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("RLE");
        }

        @Test
        @DisplayName("SENT recognized as Sentier (QC)")
        void sentRecognized() {
            var result = parser.parseAddress("418 DES FOUGÈRES SENT\nQUÉBEC QC G1K 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetType()).isEqualTo("SENT");
        }

        @Test
        @DisplayName("TLINE recognized as Townline (ON)")
        void tlineRecognized() {
            var result = parser.parseAddress("36 ASHFIELD-HURON TLINE\nGODERICH ON N7A 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("ASHFIELD-HURON");
            assertThat(result.components().streetType()).isEqualTo("TLINE");
        }

        @Test
        @DisplayName("CTR recognized as Centre (AB)")
        void ctrRecognized() {
            var result = parser.parseAddress("APT 124 122 MAHOGANY CTR SE\nCALGARY AB T3M 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("MAHOGANY");
            assertThat(result.components().streetType()).isEqualTo("CTR");
            assertThat(result.components().streetDirection()).isEqualTo("SE");
        }

        @Test
        @DisplayName("POINTE recognized (AB)")
        void pointeRecognized() {
            var result = parser.parseAddress("522 CALLAGHAN POINTE SW\nEDMONTON AB T6W 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("CALLAGHAN");
            assertThat(result.components().streetType()).isEqualTo("POINTE");
            assertThat(result.components().streetDirection()).isEqualTo("SW");
        }

        @Test
        @DisplayName("HGHLDS recognized as Highlands (SK)")
        void hghldsRecognized() {
            var result = parser.parseAddress("1071 WASCANA HGHLDS\nREGINA SK S4V 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("WASCANA");
            assertThat(result.components().streetType()).isEqualTo("HGHLDS");
        }

        @Test
        @DisplayName("PTWAY recognized as Pathway (ON)")
        void ptwayRecognized() {
            var result = parser.parseAddress("100 RIVERSIDE PTWAY\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("RIVERSIDE");
            assertThat(result.components().streetType()).isEqualTo("PTWAY");
        }

        @Test
        @DisplayName("DRWY recognized as Driveway (ON)")
        void drwyRecognized() {
            var result = parser.parseAddress("APT 101 364 QUEEN ELIZABETH DRWY\nOTTAWA ON K1S 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("QUEEN ELIZABETH");
            assertThat(result.components().streetType()).isEqualTo("DRWY");
        }

        @Test
        @DisplayName("HARBR recognized as Harbour (AB)")
        void harbrRecognized() {
            var result = parser.parseAddress("55 ROYAL HARBR\nCALGARY AB T3M 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("ROYAL");
            assertThat(result.components().streetType()).isEqualTo("HARBR");
        }
    }

    @Nested
    @DisplayName("French Type-as-Name Guard")
    class FrenchTypeAsNameGuardTests {

        @Test
        @DisplayName("AVENUE RD → name=AVENUE, type=RD (Toronto's Avenue Road)")
        void avenueRd() {
            var result = parser.parseAddress("APT 912 38 AVENUE RD\nTORONTO ON M5R 2G2");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("AVENUE");
            assertThat(result.components().streetType()).isEqualTo("RD");
        }

        @Test
        @DisplayName("BOULEVARD DR → name=BOULEVARD, type=DR")
        void boulevardDr() {
            var result = parser.parseAddress("620 BOULEVARD DR\nSASKATOON SK S7M 2L9");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("BOULEVARD");
            assertThat(result.components().streetType()).isEqualTo("DR");
        }

        @Test
        @DisplayName("PROMENADE DR → name=PROMENADE, type=DR")
        void promenadeDr() {
            var result = parser.parseAddress("137 PROMENADE DR\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PROMENADE");
            assertThat(result.components().streetType()).isEqualTo("DR");
        }

        @Test
        @DisplayName("COTE BLVD → name=COTE, type=BLVD")
        void coteBlvd() {
            var result = parser.parseAddress("888 COTE BLVD\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("COTE");
            assertThat(result.components().streetType()).isEqualTo("BLVD");
        }

        @Test
        @DisplayName("PROMENADE CIR → name=PROMENADE, type=CIR")
        void promenadeCir() {
            var result = parser.parseAddress("APT 1801 88 PROMENADE CIR\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PROMENADE");
            assertThat(result.components().streetType()).isEqualTo("CIR");
        }

        @Test
        @DisplayName("COTE AVE → name=COTE, type=AVE")
        void coteAve() {
            var result = parser.parseAddress("121 COTE AVE\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("COTE");
            assertThat(result.components().streetType()).isEqualTo("AVE");
        }

        @Test
        @DisplayName("JARDIN PVT → name=JARDIN, type=PVT")
        void jardinPvt() {
            var result = parser.parseAddress("40 JARDIN PVT\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("JARDIN");
            assertThat(result.components().streetType()).isEqualTo("PVT");
        }

        @Test
        @DisplayName("COTE AVE. — period on type doesn't prevent guard")
        void coteAvePeriod() {
            var result = parser.parseAddress("121 COTE AVE.\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("COTE");
            assertThat(result.components().streetType()).isEqualTo("AVE");
        }

        @Test
        @DisplayName("PROMENADE PL. — period on type doesn't prevent guard")
        void promenadePlPeriod() {
            var result = parser.parseAddress("50 PROMENADE PL.\nTORONTO ON M5V 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PROMENADE");
            assertThat(result.components().streetType()).isEqualTo("PL");
        }

        @Test
        @DisplayName("Regression: ROUTE ACRES — ACRES is a full word, not in guard")
        void regression_routeAcres() {
            var result = parser.parseAddress("105 ROUTE ACRES\nMONTREAL QC H1H 1H1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("ACRES");
            assertThat(result.components().streetType()).isEqualTo("ROUTE");
        }

        @Test
        @DisplayName("Regression: AVENUE DU PARC unchanged (multi-word name)")
        void regression_avenueDuParc() {
            var result = parser.parseAddress("123 AVENUE DU PARC\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("DU PARC");
            assertThat(result.components().streetType()).isEqualTo("AVENUE");
        }

        @Test
        @DisplayName("Regression: RUE PRINCIPALE unchanged")
        void regression_ruePrincipale() {
            var result = parser.parseAddress("123 RUE PRINCIPALE\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("PRINCIPALE");
            assertThat(result.components().streetType()).isEqualTo("RUE");
        }

        @Test
        @DisplayName("Regression: ROUTE 465 unchanged (QC convention)")
        void regression_route465() {
            var result = parser.parseAddress("781 ROUTE 465\nMONCTON NB E1C 1A1");
            assertThat(result.successful()).isTrue();
            assertThat(result.components().streetName()).isEqualTo("465");
            assertThat(result.components().streetType()).isEqualTo("ROUTE");
        }
    }

    @Nested
    @DisplayName("Compound Unit Value Parsing")
    class CompoundUnitValueTests {

        @Test
        @DisplayName("Should parse fractional unit (1/2)")
        void shouldParseFractionalUnit() {
            var result = parser.parseAddress("APT 1/2 85 EDWARD ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("1/2");
            assertThat(result.components().streetNumber()).isEqualTo("85");
            assertThat(result.components().streetName()).isEqualTo("EDWARD");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should parse hyphenated unit (405-2)")
        void shouldParseHyphenatedUnit() {
            var result = parser.parseAddress("APT 405-2 123 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("405-2");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should parse dotted unit (1101.1)")
        void shouldParseDottedUnit() {
            var result = parser.parseAddress("APT 1101.1 229 LINDEN AVE\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("1101.1");
            assertThat(result.components().streetNumber()).isEqualTo("229");
            assertThat(result.components().streetName()).isEqualTo("LINDEN");
            assertThat(result.components().streetType()).isEqualTo("AVE");
        }

        @Test
        @DisplayName("Should treat compound with no following civic as street number")
        void shouldTreatCompoundNoFollowingCivicAsStreetNumber() {
            var result = parser.parseAddress("APT 1/2 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEmpty();
            assertThat(result.components().streetNumber()).isEqualTo("1/2");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("Regression: simple numeric unit still works")
        void regressionSimpleNumericUnit() {
            var result = parser.parseAddress("APT 5 394 QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("5");
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Regression: bare designator number is civic, not unit")
        void regressionBareDesignatorNumber() {
            var result = parser.parseAddress("APT 394 QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEmpty();
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Regression: fraction after civic number is street number, not unit")
        void regressionFractionAfterCivic() {
            var result = parser.parseAddress("123 1/2 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().streetNumber()).isEqualTo("123 1/2");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Regression: unit-hyphen-civic pattern still works")
        void regressionUnitHyphenCivic() {
            var result = parser.parseAddress("10-123 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("10");
            assertThat(result.components().streetNumber()).isEqualTo("123");
            assertThat(result.components().streetName()).isEqualTo("MAIN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }
    }

    @Nested
    @DisplayName("Prefix Unit Parsing")
    class PrefixUnitParsingTests {

        @Test
        @DisplayName("Should parse letter unit after designator")
        void shouldParseLetterUnit() {
            var result = parser.parseAddress("APT A 394 QUEEN ST\nCHARLOTTETOWN PE C1A 1A1");
            assertThat(result.components().unitNumber()).isEqualTo("A");
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should parse alphanumeric code unit (B15)")
        void shouldParseAlphanumericCodeUnit() {
            var result = parser.parseAddress("APT B15 20 DUVAR CRT\nCHARLOTTETOWN PE C1A 1A1");
            assertThat(result.components().unitNumber()).isEqualTo("B15");
            assertThat(result.components().streetNumber()).isEqualTo("20");
            assertThat(result.components().streetName()).isEqualTo("DUVAR");
            assertThat(result.components().streetType()).isEqualTo("CRT");
        }

        @Test
        @DisplayName("Should parse long code unit (K102)")
        void shouldParseLongCodeUnit() {
            var result = parser.parseAddress("APT K102 229 LINDEN AVE\nCHARLOTTETOWN PE C1A 1A1");
            assertThat(result.components().unitNumber()).isEqualTo("K102");
            assertThat(result.components().streetNumber()).isEqualTo("229");
            assertThat(result.components().streetName()).isEqualTo("LINDEN");
            assertThat(result.components().streetType()).isEqualTo("AVE");
        }

        @Test
        @DisplayName("Should parse digit-alpha unit (5A)")
        void shouldParseDigitAlphaUnit() {
            var result = parser.parseAddress("APT 5A 394 QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("5A");
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should parse numeric unit with civic number")
        void shouldParseNumericUnitWithCivic() {
            var result = parser.parseAddress("APT 5 394 QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("5");
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should treat bare designator number as civic, not unit")
        void shouldTreatBareDesignatorNumberAsCivic() {
            var result = parser.parseAddress("APT 394 QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEmpty();
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("A unit word with no value and no street number is the first word of the street's name")
        void shouldHandleBareDesignatorNoCivic() {
            var result = parser.parseAddress("APT QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEmpty();
            assertThat(result.components().streetNumber()).isEmpty();
            assertThat(result.components().streetName()).isEqualTo("APT QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should parse alphanum unit with no civic")
        void shouldParseAlphanumUnitNoCivic() {
            var result = parser.parseAddress("APT 5A QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("5A");
            assertThat(result.components().streetNumber()).isEmpty();
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should treat direction letter as unit when followed by civic")
        void shouldTreatDirectionLetterAsUnit() {
            var result = parser.parseAddress("APT E 394 QUEEN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("E");
            assertThat(result.components().streetNumber()).isEqualTo("394");
            assertThat(result.components().streetName()).isEqualTo("QUEEN");
            assertThat(result.components().streetType()).isEqualTo("ST");
        }

        @Test
        @DisplayName("Should parse French designator with letter unit")
        void shouldParseFrenchDesignatorLetterUnit() {
            var result = parser.parseAddress("APP A 123 RUE PRINCIPALE\nMONTRÉAL QC H3Z 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("A");
            assertThat(result.components().streetNumber()).isEqualTo("123");
        }

        @Test
        @DisplayName("Should parse UNIT designator with letter")
        void shouldParseUnitDesignatorLetter() {
            var result = parser.parseAddress("UNIT B 456 ELM AVE\nVANCOUVER BC V6B 2K1");
            assertThat(result.components().unitNumber()).isEqualTo("B");
            assertThat(result.components().streetNumber()).isEqualTo("456");
        }

        @Test
        @DisplayName("Should parse SUITE designator with numeric unit")
        void shouldParseSuiteDesignatorNumeric() {
            var result = parser.parseAddress("SUITE 200 123 MAIN ST\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("200");
            assertThat(result.components().streetNumber()).isEqualTo("123");
        }

        @Test
        @DisplayName("Should parse PH code unit")
        void shouldParsePhCodeUnit() {
            var result = parser.parseAddress("APT PH01 5 STRAWBERRY LANE\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("PH01");
            assertThat(result.components().streetNumber()).isEqualTo("5");
        }

        @Test
        void shouldParsePhAsUnitValue() {
            var result = parser.parseAddress("APT PH 5 STRAWBERRY LANE\nTORONTO ON M5V 2Y7");
            assertThat(result.components().unitNumber()).isEqualTo("PH");
            assertThat(result.components().streetNumber()).isEqualTo("5");
        }

        @Test
        void shouldParseRmAndSteAsUnitDesignators() {
            var room = parser.parseAddress("RM 12 5 MAIN ST\nTORONTO ON M5V 2Y7");
            var suite = parser.parseAddress("STE 200 123 MAIN ST\nTORONTO ON M5V 2Y7");

            assertThat(room.components().unitNumber()).isEqualTo("12");
            assertThat(room.components().streetNumber()).isEqualTo("5");
            assertThat(suite.components().unitNumber()).isEqualTo("200");
            assertThat(suite.components().streetNumber()).isEqualTo("123");
        }
    }

    /**
     * A unit written on a line of its own ("APT 4"). The field values for the many layouts are checked by
     * {@link LayoutAddressTest}; the cases here cover what that file cannot express (the address type, strict mode) and
     * the limits of the rule.
     */
    @Nested
    @DisplayName("Unit On Its Own Line")
    class UnitOnOwnLineTests {

        private static final String CITY_LINE = "\nTORONTO ON M5V 2Y7";

        @Test
        @DisplayName("Unit line after the street keeps the street number and the CIVIC type")
        void shouldKeepStreetNumberWhenUnitLineFollows() {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nAPT 4" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.addressType()).isEqualTo(AddressType.CIVIC);
            assertThat(c.isComplete()).isTrue();
        }

        @Test
        @DisplayName("Strict mode accepts an address with a unit line and reads it the same way")
        void shouldReadUnitLineInStrictMode() {
            var result = parser.parseAddress(
                    "JOHN SMITH\n123 MAIN ST\nAPT 4" + CITY_LINE, AddressParserService.ParsingStrategy.STRICT);
            assertThat(result.successful()).isTrue();
            assertThat(result.components().unitNumber()).isEqualTo("4");
            assertThat(result.components().streetNumber()).isEqualTo("123");
        }

        @Test
        @DisplayName("Unit line after a PO box does not turn the address into a civic one")
        void shouldKeepPostalBoxTypeWhenUnitLineFollows() {
            var c = parser.parseAddress("JOHN SMITH\nPO BOX 12\nSUITE 200" + CITY_LINE)
                    .components();
            assertThat(c.addressType()).isEqualTo(AddressType.POSTAL_BOX);
            assertThat(c.postalBoxNumber()).isEqualTo("12");
            assertThat(c.unitNumber()).isEqualTo("200");
            assertThat(c.streetNumber()).isEmpty();
        }

        @Test
        @DisplayName("Unit line after a rural route does not turn the address into a civic one")
        void shouldKeepRuralRouteTypeWhenUnitLineFollows() {
            var c = parser.parseAddress("JOHN SMITH\nRR 2\nUNIT 5\nSTONY PLAIN AB T7Z 1X1")
                    .components();
            assertThat(c.addressType()).isEqualTo(AddressType.RURAL_ROUTE);
            assertThat(c.ruralRoute()).isEqualTo("2");
            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"APT 4", "APT A", "UNIT 4B"})
        @DisplayName("A unit line with no street line gives a unit and an incomplete address, rejected by strict mode")
        void shouldNotInventStreetFromUnitLineAlone(String unitLine) {
            String address = "JOHN SMITH\n" + unitLine + CITY_LINE;

            var c = parser.parseAddress(address).components();
            assertThat(c.unitNumber()).isEqualTo(unitLine.substring(unitLine.indexOf(' ') + 1));
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.streetName()).isEmpty();
            assertThat(c.addressType()).isEqualTo(AddressType.INCOMPLETE);
            assertThat(c.isComplete()).isFalse();

            var strict = parser.parseAddress(address, AddressParserService.ParsingStrategy.STRICT);
            assertThat(strict.successful()).isFalse();
            assertThat(strict.errors()).contains("Missing delivery address");
        }

        /**
         * Each row is a street line that carries its own unit, with the fields it gives when it is the only delivery
         * line. Adding a separate unit line, before or after, must give exactly the same address. The rows ending in
         * {@code SUITE 9} give a second unit after the street, which is left out of the street and not kept; they are
         * here because each takes a different path through the parser, and a unit line must not change what that path
         * does. A street line that gives its unit as the first number of a hyphen pair ({@code 5-123 MAIN ST}) is not
         * here: a unit line is kept over that number; see {@code shouldKeepUnitWithUnitWordOverFirstNumberOfPair}.
         */
        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT 5 123 MAIN ST             | 5     | 123 | MAIN            | ST |",
                    "APT5 123 MAIN ST              | 5     | 123 | MAIN            | ST |",
                    "123 MAIN ST APT 7             | 7     | 123 | MAIN            | ST |",
                    "100 KING ST W SUITE 500       | 500   | 100 | KING            | ST | W",
                    "APT 5 123 MAIN ST SUITE 9     | 5     | 123 | MAIN            | ST |",
                    "APT5 123 MAIN ST SUITE 9      | 5     | 123 | MAIN            | ST |",
                    "APT 5A 123 MAIN ST SUITE 9    | 5A    | 123 | MAIN            | ST |",
                    "APT A 123 MAIN ST SUITE 9     | A     | 123 | MAIN            | ST |",
                    "APT 405-2 123 MAIN ST SUITE 9 | 405-2 | 123 | MAIN            | ST |"
                })
        @DisplayName("A separate unit line changes nothing when the street line has its own unit")
        void shouldIgnoreUnitLineWhenStreetLineHasUnit(
                String streetLine, String unit, String number, String name, String type, String direction) {
            var alone =
                    parser.parseAddress("JOHN SMITH\n" + streetLine + CITY_LINE).components();
            assertThat(alone.unitNumber()).isEqualTo(unit);
            assertThat(alone.streetNumber()).isEqualTo(number);
            assertThat(alone.streetName()).isEqualTo(name);
            assertThat(alone.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(alone.streetDirection()).isEqualTo(direction == null ? "" : direction);

            for (String unitLine : List.of("APT 4", "APT4", "FLOOR 2", "SUITE B", "UNIT 4B", "APT 405-2", "APT 4,")) {
                var unitFirst = parser.parseAddress("JOHN SMITH\n" + unitLine + "\n" + streetLine + CITY_LINE)
                        .components();
                var unitLast = parser.parseAddress("JOHN SMITH\n" + streetLine + "\n" + unitLine + CITY_LINE)
                        .components();
                assertThat(unitFirst).as("%s before %s", unitLine, streetLine).isEqualTo(alone);
                assertThat(unitLast).as("%s after %s", unitLine, streetLine).isEqualTo(alone);
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "TOWER RD",
                    "OFFICE PARK",
                    "UNIT RD",
                    "STE ANNE",
                    "APARTMENT THERAPY",
                    "SUITE DREAMS",
                    "APT STH",
                    "APT REARX",
                    "OFFICE TOWER",
                    "TOWER HILL RD",
                    "UNIT THE",
                    "APT MAINE",
                    "TOWER MAIN",
                    "APT SIDEN",
                    "APT MAINW",
                    "APT"
                })
        @DisplayName(
                "A unit-word line that is neither a unit nor a street leaves the street alone and is kept as a name")
        void shouldSetAsideUnitWordLineThatIsNotAUnit(String line) {
            for (String street : List.of("123 MAIN ST", "123A MAIN ST", "(3195) MAIN ST")) {
                var alone =
                        parser.parseAddress("JOHN SMITH\n" + street + CITY_LINE).components();
                assertThat(alone.streetName()).isEqualTo("MAIN");
                assertThat(alone.streetNumber()).isNotEmpty();

                var after = parser.parseAddress("JOHN SMITH\n" + street + "\n" + line + CITY_LINE)
                        .components();
                var before = parser.parseAddress("JOHN SMITH\n" + line + "\n" + street + CITY_LINE)
                        .components();
                // No name line: the street line is the first line of the address
                var noName =
                        parser.parseAddress(street + "\n" + line + CITY_LINE).components();

                for (var c : List.of(after, before, noName)) {
                    assertThat(c.unitNumber())
                            .as("unit, %s with %s", line, street)
                            .isEmpty();
                    assertThat(c.streetNumber())
                            .as("number, %s with %s", line, street)
                            .isEqualTo(alone.streetNumber());
                    assertThat(c.streetName())
                            .as("name, %s with %s", line, street)
                            .isEqualTo("MAIN");
                    assertThat(c.streetType())
                            .as("type, %s with %s", line, street)
                            .isEqualTo("ST");
                    // The first name is the addressee and the next one goes to care-of. The kept text is rebuilt
                    // from the tokens, so its spaces can differ
                    assertThat((c == noName ? c.addressee() : c.careOf()).replace(" ", ""))
                            .as("name, %s with %s", line, street)
                            .isEqualTo(line.replace(" ", ""));
                    assertThat(c.municipality()).isEqualTo("TORONTO");
                }
            }
        }

        @Test
        @DisplayName("A line set aside does not replace a care-of line that is already there")
        void shouldNotReplaceCareOfWithLineSetAside() {
            var c = parser.parseAddress("JOHN SMITH\nC/O JANE DOE\n123 MAIN ST\nTOWER RD" + CITY_LINE)
                    .components();
            assertThat(c.careOf()).isEqualTo("JANE DOE");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "STE CATHERINE ST W      |     | STE CATHERINE | ST  |",
                    "TOWER HILL RD           |     | TOWER HILL    | RD  |",
                    "APT 394 QUEEN ST        | 394 | QUEEN         | ST  |",
                    "SUITE 200 300 TARTAN DR | 300 | TARTAN        | DR  | 200",
                    "APT 5 123 BROADWAY      | 123 | BROADWAY      |     | 5",
                    "APP 5 RUE PRINCIPALE    | 5   | PRINCIPALE    | RUE |"
                })
        @DisplayName("A street line that starts with a unit word is read as a street even beside a numbered line")
        void shouldReadStreetThatStartsWithUnitWord(
                String streetLine, String number, String name, String type, String unit) {
            // "3M CANADA" starts with a number and is a company's name, so its number is not the street's
            var c = parser.parseAddress("3M CANADA\n" + streetLine + "\nLONDON ON N5V 4M9")
                    .components();
            assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.careOf()).isEmpty();
        }

        @ParameterizedTest(name = "{0} under {1}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A name with no street-type word is not taken for the street line
                    "APT A 103 HIGHROAD SOUTH | 1234567 ONTARIO INC               | 103 | HIGHROAD      |    | SOUTH | A",
                    "UNIT B 2200 KINGSWAY     | 3M CANADA                         | 2200 | KINGSWAY     |    |       | B",
                    "UNIT 4 250 KING ST W     | 3M CANADA                         | 250 | KING          | ST | W     | 4",
                    "SUITE 300 THE QUEENSWAY  | 3M CANADA                         | 300 | THE QUEENSWAY |    |       |",
                    "APT 394 QUEEN ST         | 1234567 ONTARIO INC               | 394 | QUEEN         | ST |       |",
                    "APT 5 123 BROADWAY       | 9123-4567 QUÉBEC INC              | 123 | BROADWAY      |    |       | 5",
                    // Neither is a name that starts with an ordinal, whatever words follow
                    "UNIT 4 250 KING ST W     | 1ST CHOICE AUTO CENTRE            | 250 | KING          | ST | W     | 4",
                    "APT 394 QUEEN ST         | 1ST CHOICE AUTO CENTRE            | 394 | QUEEN         | ST |       |",
                    // A name with a number and a street-type word (CENTRE, MR) could be a street, but a line that
                    // gives a unit and then a street is surer
                    "UNIT 4 250 KING ST W     | 24 HOUR PET CENTRE                | 250 | KING          | ST | W     | 4",
                    "UNIT 4-250 KING ST W     | 24 HOUR PET CENTRE                | 250 | KING          | ST | W     | 4",
                    "UNIT 4 - 250 KING ST W   | 24 HOUR PET CENTRE                | 250 | KING          | ST | W     | 4",
                    "UNIT 4-250 12TH AVE W    | 24 HOUR PET CENTRE                | 250 | 12TH          | AVE | W    | 4",
                    "UNIT 4-250 BROADWAY      | 24 HOUR PET CENTRE                | 250 | BROADWAY      |    |       | 4",
                    "SUITE 200 1 MAIN ST      | 4 CORNERS HEALTH CENTRE           | 1   | MAIN          | ST |       | 200",
                    "UNIT 4 250 KING ST W     | 1234567 ONTARIO INC ATTN MR SMITH | 250 | KING          | ST | W     | 4",
                    "UNIT 405-2 250 KING ST W | 24 HOUR PET CENTRE                | 250 | KING          | ST | W     | 405-2",
                    "UNIT B 2200 OAK AVE      | 24 HOUR PET CENTRE                | 2200 | OAK          | AVE |      | B"
                })
        @DisplayName("A name that starts with a number is not taken for the street when the street line follows")
        void shouldReadStreetLineUnderNameThatStartsWithDigit(
                String streetLine,
                String nameLine,
                String number,
                String name,
                String type,
                String direction,
                String unit) {
            String region = "\nLONDON ON N5V 4M9";
            for (String address : List.of(
                    nameLine + "\n" + streetLine + region, "JOHN SMITH\n" + nameLine + "\n" + streetLine + region)) {
                var c = parser.parseAddress(address).components();
                assertThat(c.streetNumber()).as("number, %s", address).isEqualTo(number);
                assertThat(c.streetName()).as("name, %s", address).isEqualTo(name);
                assertThat(c.streetType()).as("type, %s", address).isEqualTo(type == null ? "" : type);
                assertThat(c.streetDirection())
                        .as("direction, %s", address)
                        .isEqualTo(direction == null ? "" : direction);
                assertThat(c.unitNumber()).as("unit, %s", address).isEqualTo(unit == null ? "" : unit);
                boolean nameAbove = address.startsWith("JOHN SMITH");
                assertThat(c.addressee()).as("addressee, %s", address).isEqualTo(nameAbove ? "JOHN SMITH" : nameLine);
                assertThat(c.careOf()).as("care-of, %s", address).isEqualTo(nameAbove ? nameLine : "");
            }
        }

        @ParameterizedTest(name = "{0} then {1}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A street number that ends in E is a street number: the line is clearly the street
                    "20E MAPLE CRT NW       | APT 3 BSMT                      | 20E | MAPLE      | CRT | NW | 3 |",
                    "20E MAPLE CRT NW       | SUITE 3400 FIRST CANADIAN PLACE | 20E | MAPLE      | CRT | NW | 3400 |",
                    "20E MAPLE CRT NW       | TOWER RD                        | 20E | MAPLE      | CRT | NW |   | TOWER RD",
                    // and after a unit it makes the line a street line, with any letter
                    "24 HOUR PET CENTRE     | UNIT 4 250E KING ST W           | 250E | KING      | ST  | W  | 4 | 24 HOUR PET CENTRE",
                    "24 HOUR PET CENTRE     | UNIT 4 250A KING ST W           | 250A | KING      | ST  | W  | 4 | 24 HOUR PET CENTRE",
                    "123 MAIN ST            | UNIT 4 250E KING ST W           | 250E | KING      | ST  | W  | 4 |",
                    // A French ordinal is not a street number, at the start of a line or after a unit
                    "1ER CHOIX AUTO CENTRE  | APP 394 RUE QUEEN               | 394 | QUEEN      | RUE |    |   | 1ER CHOIX AUTO CENTRE",
                    "3E ÉTAGE PLACE DU MARCHE | BUREAU 394 RUE QUEEN          | 394 | QUEEN      | RUE |    | 3 |",
                    "123 RUE PRINCIPALE     | APP 5 3E ÉTAGE ARRIÈRE          | 123 | PRINCIPALE | RUE |    | 5 |",
                    "123 RUE PRINCIPALE     | APP 5 12E AVENUE                | 123 | PRINCIPALE | RUE |    | 5 |"
                })
        @DisplayName("A number with the letter E is a street number unless a floor word or a street type follows it")
        void shouldTellStreetNumberEndingInEFromFrenchOrdinal(
                String first,
                String second,
                String number,
                String name,
                String type,
                String direction,
                String unit,
                String careOf) {
            var c = parser.parseAddress("JEAN TREMBLAY\n" + first + "\n" + second + "\nMONTRÉAL QC H3B 1A1")
                    .components();
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.careOf()).isEqualTo(careOf == null ? "" : careOf);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "RM 204 3 WEST WING       | 204",
                    "PH 416 555 1234 EXT 5    | PH416",
                    "UNIT 12 24 HOUR ACCESS   | 12",
                    "UNIT B 2200 KINGSWAY     | B",
                    "14E. FLOOR               | 14",
                    "APP 4 14E / FLOOR        | 4"
                })
        @DisplayName("Beside a street with a street type, a line with a unit and words that name no street type gives "
                + "only its unit")
        void shouldReadOnlyUnitFromLineWithUnitAndWordsBesideStreet(String line, String unit) {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + line + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "UNIT 4 (250) KING ST W  | 4     | ''",
                    "UNIT 12 B 250 KING ST W | 12    | ''",
                    // A unit with a letter before the hyphen is one word (issue #93)
                    "UNIT A-250 KING ST W    | A-250 | ''",
                    // With two unit words the line gives nothing and is kept as a name
                    "UNIT PH A 250 KING ST W | ''    | UNIT PH A 250 KING ST W"
                })
        @DisplayName("Known limit: a street number in parentheses, after a two-part unit, after two unit words or "
                + "joined to a unit with a letter does not make a street line")
        void shouldStillSetAsideLineWhoseStreetNumberIsNotSetOff(String line, String unit, String addressee) {
            // Under a business name that reads like a street, the line gives only its unit
            var c = parser.parseAddress("24 HOUR PET CENTRE\n" + line + "\nKITCHENER ON N2G 1B6")
                    .components();
            assertThat(c.streetNumber()).isEqualTo("24");
            assertThat(c.streetName()).isEqualTo("HOUR PET");
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.addressee()).isEqualTo(addressee);
        }

        @Test
        @DisplayName("Known limit: on one line, a name that follows a unit joins the municipality")
        void shouldStillPutNonDeliverySegmentAfterUnitInMunicipality() {
            var c = parser.parseAddress("2ND FLOOR, ACME WIDGETS, TORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("2");
            assertThat(c.streetName()).isEmpty();
            assertThat(c.municipality()).isEqualTo("ACME WIDGETS TORONTO");
            assertThat(c.province()).isEqualTo("ON");
            assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
        }

        @Test
        @DisplayName("A unit and the region alone on one line")
        void shouldReadUnitAndRegionOnSingleLine() {
            var c = parser.parseAddress("APT 4, TORONTO ON M5V 2Y7").components();
            assertThat(c.addressee()).isEmpty();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.municipality()).isEqualTo("TORONTO");
            assertThat(c.province()).isEqualTo("ON");
            assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
        }

        @Test
        @DisplayName("A floor line with a place name after it is not taken for the street")
        void shouldReadStreetLineUnderFloorLineWithStreetTypeWord() {
            var c = parser.parseAddress("JEAN TREMBLAY\n2ND FLOOR PLACE DU MARCHE\nBUREAU 5 800 RUE PRINCIPALE O\n"
                            + "MONTRÉAL QC H3B 1A1")
                    .components();
            assertThat(c.streetNumber()).isEqualTo("800");
            assertThat(c.streetName()).isEqualTo("PRINCIPALE");
            assertThat(c.streetType()).isEqualTo("RUE");
            assertThat(c.streetDirection()).isEqualTo("O");
            assertThat(c.unitNumber()).isEqualTo("5");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "UNIT 4 250 KING ST W       | 250 | KING       | ST  | W | 4",
                    "UNIT 405-2 250 KING ST W   | 250 | KING       | ST  | W | 405-2",
                    "APP 4, 250, RUE PRINCIPALE | 250 | PRINCIPALE | RUE |   | 4"
                })
        @DisplayName(
                "Two street lines: one that gives a unit and then a street number is read, and the later line wins")
        void shouldReadSecondStreetLineThatHasUnitAndNumber(
                String secondLine, String number, String name, String type, String direction, String unit) {
            // Which of two complete streets is meant cannot be told: the later one is nearer the city line
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + secondLine + CITY_LINE)
                    .components();
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.careOf()).isEmpty();
            // The type and the direction are the second line's too, or empty when it gives none
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT 5 12             | 5     |",
                    "APT 5 3RD FLOOR REAR | 5     |",
                    "APT 405-2 QUEEN ST   | 405-2 |",
                    "APT 394 QUEEN ST     | 394   |",
                    "BLDG , 55 QUEEN ST E |       | BLDG , 55 QUEEN ST E",
                    "PH - 55 QUEEN ST E   |       | PH - 55 QUEEN ST E"
                })
        @DisplayName(
                "Beside a clear street line, a unit-word line without a unit and then a street number is set aside")
        void shouldSetAsideUnitWordLineWithoutStreetNumberOfItsOwn(String line, String unit, String careOf) {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + line + CITY_LINE)
                    .components();
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
            assertThat(c.streetDirection()).isEmpty();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.careOf()).isEqualTo(careOf == null ? "" : careOf);
        }

        @Test
        @DisplayName("A line set aside keeps the street line's own unit, and the street type may come first or last")
        void shouldSetAsideMixedLineBesideStreetLineWithUnitOrFrenchOrder() {
            var withUnit = parser.parseAddress("JOHN SMITH\n123 MAIN ST APT 7\nOFFICE PARK" + CITY_LINE)
                    .components();
            assertThat(withUnit.streetName()).isEqualTo("MAIN");
            assertThat(withUnit.streetType()).isEqualTo("ST");
            assertThat(withUnit.unitNumber()).isEqualTo("7");
            assertThat(withUnit.careOf()).isEqualTo("OFFICE PARK");

            var french = parser.parseAddress("JEAN TREMBLAY\n123 RUE PRINCIPALE\nAPP 3 BSMT\nMONTRÉAL QC H3B 1A1")
                    .components();
            assertThat(french.streetNumber()).isEqualTo("123");
            assertThat(french.streetName()).isEqualTo("PRINCIPALE");
            assertThat(french.streetType()).isEqualTo("RUE");
            assertThat(french.unitNumber()).isEqualTo("3");
        }

        @Test
        @DisplayName(
                "Under a business name that could be a street, a unit word, one number and a street are the street")
        void shouldReadStreetNumberAfterUnitWordUnderBusinessName() {
            // "SUITE 3400 FIRST CANADIAN PLACE" under "100 KING ST W" has the same form, but there the street is sure
            var c = parser.parseAddress("24 HOUR PET CENTRE\nAPT 394 QUEEN ST\nLONDON ON N5V 4M9")
                    .components();
            assertThat(c.addressee()).isEqualTo("24 HOUR PET CENTRE");
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo("394");
            assertThat(c.streetName()).isEqualTo("QUEEN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A unit word is not part of the unit
                    "APT 12 123 MAIN ST          | 12",
                    "APT12 123 MAIN ST           | 12",
                    "SUITE 12 123 MAIN ST        | 12",
                    "123 MAIN ST UNIT 12         | 12",
                    // A penthouse word is: penthouse 12 is not unit 12. The register writes PH04.
                    "PH 12 123 MAIN ST           | PH12",
                    "PH12 123 MAIN ST            | PH12",
                    "PH. 12 123 MAIN ST          | PH12",
                    "PH A 123 MAIN ST            | PHA",
                    "PH 04 123 MAIN ST           | PH04",
                    "PENTHOUSE 12 123 MAIN ST    | PH12",
                    "123 MAIN ST PH 12           | PH12",
                    "123 MAIN ST PENTHOUSE 2     | PH2",
                    // PH written in the value already is not doubled
                    "APT PH04 123 MAIN ST        | PH04",
                    "PENTHOUSE PH2 123 MAIN ST   | PH2",
                    "PENTHOUSE PHA2 123 MAIN ST  | PHA2",
                    // The value may hold a letter, and the unit may be joined to its word after the street
                    "PH 2B 123 MAIN ST           | PH2B",
                    "PH B2 123 MAIN ST           | PHB2",
                    "PH B. 123 MAIN ST           | PHB",
                    "123 MAIN ST PH B.           | PHB",
                    // Two letters, or a unit joined to its word, are not a penthouse number
                    "PH AB 123 MAIN ST           | AB",
                    "PH APT4 123 MAIN ST         | APT4",
                    // In front of a tower or building word the penthouse word does not stay
                    "123 MAIN ST PH TOWER B      | B",
                    "123 MAIN ST PENTHOUSE BLDG 2 | 2",
                    "123 MAIN ST PH12            | PH12",
                    // After the street, a unit word in front of another only introduces it
                    "123 MAIN ST UNIT PH 4       | PH4",
                    "123 MAIN ST UNIT PH. 4      | PH4",
                    "123 MAIN ST UNIT PH 4B      | PH4B",
                    "123 MAIN ST UNIT PH A       | PHA",
                    "123 MAIN ST APT PENTHOUSE 4 | PH4",
                    "123 MAIN ST APT FLOOR 2     | 2",
                    // A penthouse word written first stays the unit word
                    "123 MAIN ST PENTHOUSE SUITE 4 | PH4",
                    "123 MAIN ST PH UNIT 4       | PH4",
                    // A unit word that is the whole value stays the value, and PH is not put in front of a word
                    "APT PH 123 MAIN ST          | PH",
                    "123 MAIN ST SUITE PH        | PH",
                    "123 MAIN ST APT TOWER       | TOWER",
                    "PH APT 123 MAIN ST          | APT",
                    "PENTHOUSE LEVEL 123 MAIN ST | LEVEL",
                    // A value of two parts is not a unit word and its value
                    "123 MAIN ST APT 12 B        | 12 B",
                    "123 MAIN ST UNIT BSMT 2     | BSMT 2",
                    // The length of the value does not matter, joined or spaced
                    "APT1234567 123 MAIN ST      | 1234567",
                    "APT 1234567 123 MAIN ST     | 1234567"
                })
        @DisplayName("On the street line a penthouse word stays in the unit and any other unit word does not")
        void shouldKeepPenthouseWordInUnitOnStreetLine(String line, String unit) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
            assertThat(c.careOf()).isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT PH 123 4 AVE SW      | PH | 123  | 4             | AVE",
                    "APT PH 123 4TH AVE SW    | PH | 123  | 4TH           | AVE",
                    "APT PH 4 123             | PH | 4    | 123           | ''",
                    "APT PH 123 1ST NATIONS RD | PH | 123 | 1ST NATIONS   | RD",
                    "APT PH 123 1/2 MAIN ST   | PH | 123 1/2 | MAIN       | ST",
                    "APT BSMT 123 100 MILE RD | BSMT | 123 | 100 MILE     | RD",
                    "APT PH 123 100 MILE RD   | PH | 123  | 100 MILE      | RD",
                    "APT APT 123 100 MILE RD  | APT | 123 | 100 MILE      | RD",
                    "APT OFFICE 123 4 AVE SW  | OFFICE | 123 | 4          | AVE",
                    // Known limits: these mean penthouse 4 at number 123
                    "UNIT PH 4 123 MAIN ST    | PH | 4    | 123 MAIN      | ST",
                    "UNIT PH 4, 123 MAIN ST   | PH | 4    | 123 MAIN      | ST",
                    "PENTHOUSE SUITE 4 123 MAIN ST | SUITE | 4 | 123 MAIN | ST",
                    "UNIT PH UPPER 123 MAIN ST | '' | ''  | PH UPPER 123 MAIN | ST",
                    "UNIT PH 4 123-125 MAIN ST | PH | 4   | 123-125 MAIN  | ST",
                    "UNIT PH 4 123 RUE DUPONT | PH | 4    | 123 RUE DUPONT | ''"
                })
        @DisplayName("Known limit: two unit words at the start of a street line are read as before")
        void shouldKeepUnitWordAsUnitBeforeNumberedStreet(
                String line, String unit, String number, String name, String type) {
            // The second word is taken as the unit and the first number as the street number. That is right when
            // the unit is a unit word and the street name starts with a number (the register has units APT and
            // OFFICE, and streets such as 100 MILE RD). It is wrong for "UNIT PH 4 123 MAIN ST"; the two cannot be
            // told apart from the words alone.
            var c = parser.parseAddress("JOHN SMITH\n" + line + "\nCALGARY AB T2P 1J9")
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "PH 12          | PH12",
                    "PH12           | PH12",
                    "PH. 12         | PH12",
                    "PENTHOUSE 12   | PH12",
                    "PH A           | PHA",
                    "APT PH 2       | PH2",
                    "UNIT PH        | PH",
                    "APT PH04       | PH04",
                    "PH 12, FLOOR 9 | PH12",
                    "PENTHOUSE SUITE 4 | PH4",
                    "PH UNIT 4      | PH4",
                    "PENTHOUSE FLOOR 30 | 30",
                    "APT 12         | 12"
                })
        @DisplayName("On a line of its own a penthouse word stays in the unit, before or after the street line")
        void shouldKeepPenthouseWordInUnitOnOwnLine(String unitLine, String unit) {
            for (String lines : List.of("123 MAIN ST\n" + unitLine, unitLine + "\n123 MAIN ST")) {
                var c = parser.parseAddress("JOHN SMITH\n" + lines + CITY_LINE).components();
                assertThat(c.unitNumber()).as(lines).isEqualTo(unit);
                assertThat(c.streetNumber()).as(lines).isEqualTo("123");
                assertThat(c.streetName()).as(lines).isEqualTo("MAIN");
                assertThat(c.careOf()).as(lines).isEmpty();
            }
        }

        @Test
        @DisplayName("A short unit joined to its unit word is split off a street line that has no street number")
        void shouldSplitShortJoinedUnitFromStreetWithoutNumber() {
            var c = parser.parseAddress("JOHN SMITH\nAPT5 MAIN ST" + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT 204 BUZZER 1234             | 204",
                    "APT 204, BUZZ 1234              | 204",
                    "APT 204 (BUZZER 1234)           | 204",
                    "SUITE 3400 FIRST CANADIAN PLACE | 3400",
                    "APT 1234567 REAR DOOR           | 1234567",
                    "PH 2 ROOF                       | PH2",
                    // The same with the unit joined to its word
                    "APT204 BUZZER 1234              | 204",
                    "APT4 REAR DOOR                  | 4",
                    "APT1234567 BUZZER 12            | 1234567",
                    "SUITE3400 FIRST CANADIAN PLACE  | 3400",
                    "PH4165551234 EXT 5              | PH4165551234"
                })
        @DisplayName("Known limit: beside a clear street line, the text after the unit on a unit line is discarded")
        void shouldStillDiscardTextAfterUnitOnUnitLine(String line, String unit) {
            // A buzzer code or a building name written after the unit is not kept anywhere. The parser has no
            // field for it yet; what matters here is that the street is no longer overwritten with it.
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + line + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.careOf()).isEmpty();
        }

        @Test
        @DisplayName("A joined unit followed by a street number is still a street line beside another street line")
        void shouldReadJoinedUnitWithStreetNumberAsStreetLine() {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nAPT4 250 KING ST W" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.streetNumber()).isEqualTo("250");
            assertThat(c.streetName()).isEqualTo("KING");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT 5 3E FLOOR NORTH WING | 5",
                    "APT 5 12E AVENUE N.E. | 5",
                    "APT 5 12E AVE S.W.  | 5",
                    "APP 4 14E. FLOOR    | 4",
                    "UNIT A 18E - ETAGE  | A",
                    "APT 5 12E AVE       | 5",
                    "APT 5 12E AVENUE O  | 5",
                    "APT 5 12E AVE O.    | 5",
                    "APT 5 12E AVE,      | 5",
                    "UNIT A 37E, AVENUE  | A",
                    "APT 5 3E FLR. NORTH WING | 5"
                })
        @DisplayName("A number ending in E is an ordinal before a floor word or a lone street type, with or without "
                + "punctuation between them")
        void shouldReadNumberEndingInEAsOrdinalBeforeFloorWordOrLoneStreetType(String line, String unit) {
            // The line gives no street number of its own, so beside a clear street line it only gives its unit
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + line + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @ParameterizedTest(name = "{0} / {1}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "20E ST CLAIR AVE W | APT 3 BSMT                 | 3 | 20E  | ST CLAIR | AVE",
                    "5E MAPLE CRT       | APT 3 BSMT                 | 3 | 5E   | MAPLE    | CRT",
                    "20E ST CLAIR AVE. W | APT 3 BSMT                | 3 | 20E  | ST CLAIR | AVE",
                    "24 HOUR PET CENTRE | UNIT 4 250E ST CLAIR AVE W | 4 | 250E | ST CLAIR | AVE",
                    "4735E RUE PRINCIPALE  | APT 3 BSMT              | 3 | 4735E | PRINCIPALE | RUE",
                    "4735E, RUE PRINCIPALE | APT 3 BSMT              | 3 | 4735E | PRINCIPALE | RUE",
                    "24 HOUR PET CENTRE | APP 4 4735E, RUE PRINCIPALE | 4 | 4735E | PRINCIPALE | RUE"
                })
        @DisplayName("A number ending in E is a street number when a name follows the street-type word")
        void shouldReadNumberEndingInEAsStreetNumberWhenStreetTypeComesLater(
                String first, String second, String unit, String number, String name, String type) {
            // ST is in the street-type list, but in "250E ST CLAIR AVE W" it is part of the name. In a French
            // street the name comes after the type.
            var c = parser.parseAddress(first + "\n" + second + "\nTORONTO ON M4V 1L5")
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type);
        }

        @Test
        @DisplayName("Known limit: a penthouse unit before the street number with a hyphen takes the number with it")
        void shouldStillLoseStreetNumberAfterPenthouseUnitWithHyphen() {
            // Canada Post's "unit-number street" form works only for a unit of digits; see issue #93
            var c = parser.parseAddress("JOHN SMITH\nPH01-2511 BLOOR ST W\nTORONTO ON M6S 5A6")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("PH01-2511");
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.streetName()).isEqualTo("BLOOR");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"1236-1238 QUEEN PL N", "5-123 QUEEN PL N"})
        @DisplayName("Two numbers with a hyphen and no unit anywhere else are unit and street number")
        void shouldReadHyphenPairAloneAsUnitAndNumber(String streetLine) {
            String first = streetLine.substring(0, streetLine.indexOf('-'));
            String second = streetLine.substring(streetLine.indexOf('-') + 1, streetLine.indexOf(' '));
            for (String address :
                    List.of("JOHN SMITH\n" + streetLine + CITY_LINE, streetLine + ", TORONTO ON M5V 2Y7")) {
                var c = parser.parseAddress(address).components();
                assertThat(c.unitNumber()).as(address).isEqualTo(first);
                assertThat(c.streetNumber()).as(address).isEqualTo(second);
                assertThat(c.streetName()).as(address).isEqualTo("QUEEN");
                assertThat(c.streetType()).as(address).isEqualTo("PL");
                assertThat(c.streetDirection()).as(address).isEqualTo("N");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({
            "UNIT 5-123 MAIN ST, 5, 123, MAIN",
            "UNIT 5 - 123 MAIN ST, 5, 123, MAIN",
            "UNIT 5- 123 MAIN ST, 5, 123, MAIN",
            "UNIT 5 -123 MAIN ST, 5, 123, MAIN",
            "UNIT 5-123 - MAIN ST, 5, 123, MAIN",
            "'UNIT 5-123, MAIN ST', 5, 123, MAIN",
            "APT 394-396 QUEEN ST, 394, 396, QUEEN",
            "PH 4-123 MAIN ST, PH4, 123, MAIN"
        })
        @DisplayName("A unit word can label the first of two numbers joined by a hyphen (#103)")
        void shouldReadHyphenPairAfterUnitWord(String streetLine, String unit, String number, String name) {
            for (String address :
                    List.of("JOHN SMITH\n" + streetLine + CITY_LINE, streetLine + ", TORONTO ON M5V 2Y7")) {
                var c = parser.parseAddress(address).components();
                assertThat(c.unitNumber()).as(address).isEqualTo(unit);
                assertThat(c.streetNumber()).as(address).isEqualTo(number);
                assertThat(c.streetName()).as(address).isEqualTo(name);
                assertThat(c.streetType()).as(address).isEqualTo("ST");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "UNIT 5-123 12TH AVE           | 5   | 123 | 12TH | AVE    |    | EDMONTON AB T5J 0H1",
                    "UNIT 5 - 123 12TH AVE         | 5   | 123 | 12TH | AVE    |    | EDMONTON AB T5J 0H1",
                    "UNIT 5- 123 99 ST NW          | 5   | 123 | 99   | ST     | NW | EDMONTON AB T5J 0H1",
                    "SUITE 200-123 4 AVE SW        | 200 | 123 | 4    | AVE    | SW | CALGARY AB T2P 1H7",
                    "UNIT 5-123 10A ST             | 5   | 123 | 10A  | ST     |    | CALGARY AB T2P 1H7",
                    "APP 5-123 8E RUE              | 5   | 123 | 8E   | RUE    |    | QUEBEC QC G1L 2N4",
                    "APP 5-123, 12E AVENUE         | 5   | 123 | 12E  | AVENUE |    | QUEBEC QC G1L 2N4",
                    "UNIT 5-123, 12TH AVE          | 5   | 123 | 12TH | AVE    |    | EDMONTON AB T5J 0H1",
                    "UNIT 5-123 / 12TH AVE         | 5   | 123 | 12TH | AVE    |    | EDMONTON AB T5J 0H1",
                    "UNIT 5 - 123 / 99 ST NW       | 5   | 123 | 99   | ST     | NW | EDMONTON AB T5J 0H1",
                    // Another hyphen before the numbered street
                    "UNIT 5 - 123 - 99 ST NW       | 5   | 123 | 99   | ST     | NW | EDMONTON AB T5J 0H1",
                    "SUITE 200-123-12TH AVE        | 200 | 123 | 12TH | AVE    |    | EDMONTON AB T5J 0H1",
                    "UNIT 5-123 12 AVE N           | 5   | 123 | 12   | AVE    | N  | SASKATOON SK S7K 1A1",
                    "UNIT 5-123 12TH AVE SUITE 200 | 5   | 123 | 12TH | AVE    |    | EDMONTON AB T5J 0H1"
                })
        @DisplayName("A numbered street can follow a unit word and two numbers joined by a hyphen (#103)")
        void shouldReadNumberedStreetAfterUnitWordAndPair(
                String lines, String unit, String number, String name, String type, String direction, String city) {
            for (String address : List.of(
                    "JOHN SMITH\n" + lines.replace(" / ", "\n") + "\n" + city,
                    lines.replace(" / ", ", ") + ", " + city)) {
                var c = parser.parseAddress(address).components();
                assertThat(c.unitNumber()).as(address).isEqualTo(unit);
                assertThat(c.streetNumber()).as(address).isEqualTo(number);
                assertThat(c.streetName()).as(address).isEqualTo(name);
                assertThat(c.streetType()).as(address).isEqualTo(type);
                assertThat(c.streetDirection()).as(address).isEqualTo(direction == null ? "" : direction);
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT 405-2 12 MAIN ST     | 12  | MAIN     | TORONTO ON M5V 2Y7",
                    "APT 405-2, 99 MAPLE AVE  | 99  | MAPLE    | TORONTO ON M5V 2Y7",
                    // Avenue N is a street in Saskatoon, so 123 is the street number
                    "APT 405-2 123 AVENUE N   | 123 | AVENUE N | SASKATOON SK S7K 1A1",
                    "APT 405-2 123 AVENUE N S | 123 | AVENUE N | SASKATOON SK S7K 1A1"
                })
        @DisplayName("A pair with a street number after it is a compound unit")
        void shouldKeepCompoundUnitBeforeStreetNumber(String line, String number, String name, String city) {
            for (String address : List.of("JOHN SMITH\n" + line + "\n" + city, line + ", " + city)) {
                var c = parser.parseAddress(address).components();
                assertThat(c.unitNumber()).as(address).isEqualTo("405-2");
                assertThat(c.streetNumber()).as(address).isEqualTo(number);
                assertThat(c.streetName()).as(address).isEqualTo(name);
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A compound unit written with spaces
                    "UNIT 5 - 3 123 MAIN ST      |       | 5    | 3 123 MAIN",
                    // Another hyphen and no numbered street, or another mark
                    "UNIT 5-6-123 MAIN ST        |       | 5    | 6-123 MAIN",
                    "UNIT 5-123 & 125 MAIN ST    |       | 5    | 123 & 125 MAIN",
                    // Text after the numbered street that a unit-only line cannot hold
                    "UNIT 5-123 12TH AVE BOX 45  | 5-123 | 12TH | BOX 45"
                })
        @DisplayName("Known limit: other numbers after a unit word and a pair")
        void shouldStillMisreadOtherNumbersAfterUnitWordAndPair(String line, String unit, String number, String name) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @Test
        @DisplayName("Known limit: a comma or a line break before an avenue from 100 up with one direction letter")
        void knownLimitPairThenAvenueFromHundredUpWithDirectionLetter() {
            // The two parts are joined before the province is read, so W may be the avenue's letter
            for (String address :
                    List.of("UNIT 5-123, 150 AVE W, CALGARY AB T2P 1H7", "UNIT 5-123\n150 AVE W\nCALGARY AB T2P 1H7")) {
                var c = parser.parseAddress(address).components();
                assertThat(c.unitNumber()).as(address).isEqualTo("5-123");
                assertThat(c.streetNumber()).as(address).isEqualTo("150");
                assertThat(c.streetName()).as(address).isEqualTo("AVE W");
            }
            var c = parser.parseAddress("UNIT 5-123 150 AVE W, CALGARY AB T2P 1H7")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("150");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "ACME WIDGETS / UNIT 5-123 MAIN ST       | ACME WIDGETS       |",
                    "ACME WIDGETS / UNIT 5 - 123 MAIN ST     | ACME WIDGETS       |",
                    "ACME WIDGETS / UNIT 5-123 / MAIN ST     | ACME WIDGETS       |",
                    "24 HOUR PET CENTRE / UNIT 5-123 MAIN ST | 24 HOUR PET CENTRE |",
                    "MAPLE COURT / UNIT 5-123 MAIN ST        | MAPLE COURT        |",
                    "UNIT 5-123 MAIN ST / MAPLE CENTRE       | MAPLE CENTRE       |",
                    "GD HOLDINGS LTD / UNIT 5-123 MAIN ST    | GD HOLDINGS LTD    |",
                    "C/O BOB JONES / UNIT 5-123 MAIN ST      |                    | BOB JONES",
                    "SUITE 246 / UNIT 5-123 MAIN ST          |                    |",
                    "2ND FLOOR / UNIT 5-123 MAIN ST          |                    |"
                })
        @DisplayName("A name or another unit beside UNIT 5-123 MAIN ST, on lines or between commas (#103)")
        void shouldReadPairAfterUnitWordBesideOtherLines(String lines, String addressee, String careOf) {
            for (String address : List.of(
                    lines.replace(" / ", "\n") + CITY_LINE, lines.replace(" / ", ", ") + ", TORONTO ON M5V 2Y7")) {
                var c = parser.parseAddress(address).components();
                assertThat(c.unitNumber()).as(address).isEqualTo("5");
                assertThat(c.streetNumber()).as(address).isEqualTo("123");
                assertThat(c.streetName()).as(address).isEqualTo("MAIN");
                assertThat(c.streetType()).as(address).isEqualTo("ST");
                assertThat(c.municipality()).as(address).isEqualTo("TORONTO");
                assertThat(c.addressee()).as(address).isEqualTo(addressee == null ? "" : addressee);
                assertThat(c.careOf()).as(address).isEqualTo(careOf == null ? "" : careOf);
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "UNIT 5-123 MAIN ST / GD HOLDINGS LTD | GD HOLDINGS LTD | MAIN",
                    "UNIT 5-123 BROADWAY / MAIN ST        | MAIN ST         | BROADWAY"
                })
        @DisplayName("Below UNIT 5-123 MAIN ST, words that could be a delivery line are a name (#103)")
        void shouldKeepNameBelowPairAfterUnitWord(String lines, String addressee, String name) {
            var c = parser.parseAddress(lines.replace(" / ", "\n") + CITY_LINE).components();
            assertThat(c.addressee()).isEqualTo(addressee);
            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.addressType()).isEqualTo(AddressType.CIVIC);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({
            "123 BROADWAY / SUITE 405-2 COMMERCE COURT, 405-2, 123, BROADWAY",
            "123 MAIN ST / SUITE 405-2 COMMERCE COURT, 405-2, 123, MAIN"
        })
        @DisplayName("Beside a street, a unit word, a pair and other words are a compound unit and a name")
        void shouldKeepStreetBesidePairBeforeOtherWords(String lines, String unit, String number, String name) {
            var c = parser.parseAddress(lines.replace(" / ", "\n") + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @Test
        @DisplayName("Known limit: a pair and the city with no comma between them, after the street, join the city")
        void knownLimitPairAndCityWithNoComma() {
            var c = parser.parseAddress("123 MAIN ST, SUITE 1200-1201 TORONTO, ON M5V 2Y7")
                    .components();
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.municipality()).isEqualTo("SUITE 1200 - 1201 TORONTO");
        }

        @Test
        @DisplayName("A name and UNIT 5-123 MAIN ST can share the line above the city (#103)")
        void shouldSplitNameFromPairAfterUnitWord() {
            var c = parser.parseAddress("ACME WIDGETS, UNIT 5-123 MAIN ST" + CITY_LINE)
                    .components();
            assertThat(c.addressee()).isEqualTo("ACME WIDGETS");
            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        /**
         * A unit written with a unit word is a surer sign of a unit than the first number of a hyphen pair, so it is
         * the unit and the pair is a range of street numbers. In each row " / " stands for a line break.
         */
        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "1236-1238 QUEEN PL N / RM 710D             | 710D",
                    "RM 710D / 1236-1238 QUEEN PL N             | 710D",
                    "1236-1238 QUEEN PL N, / RM 710D,           | 710D",
                    "1236 - 1238 QUEEN PL N / RM 710D           | 710D",
                    "1236-1238 QUEEN PL N / APT4                | 4",
                    "1236-1238 QUEEN PL N / PH 4                | PH4",
                    "1236-1238 QUEEN PL N / APT 3 BSMT          | 3",
                    "1236-1238 QUEEN PL N / APT204 BUZZER 1234  | 204",
                    "1236-1238 QUEEN PL N / SUITE 200 FLOOR 2   | 200",
                    // A floor or building with its word is kept over the first number as well
                    "1236-1238 QUEEN PL N / 2ND FLOOR           | 2",
                    "1236-1238 QUEEN PL N / FLOOR 2             | 2",
                    "FLOOR 2 / 1236-1238 QUEEN PL N             | 2",
                    "BLDG 4 / 1236-1238 QUEEN PL N              | 4",
                    "1236-1238 QUEEN PL N / TOWER B             | B",
                    "1236-1238 QUEEN PL N FLOOR 2               | 2",
                    "FLOOR 2 1236-1238 QUEEN PL N               | 2",
                    "FLOOR2 1236-1238 QUEEN PL N                | 2",
                    "1236-1238 QUEEN PL N / FLOOR 2 / APT 4     | 4",
                    "1236-1238 QUEEN PL N FLOOR 2 / TOWER B     | 2",
                    "FLOOR 2 / 1236-1238 QUEEN PL N / APT 4     | 4",
                    "APT 4 / 1236-1238 QUEEN PL N / UNIT 9      | 4",
                    "1236-1238 QUEEN PL N / APT 4 / UNIT 9      | 4",
                    // On the street line itself, after the street or before the pair
                    "1236-1238 QUEEN PL N RM 710D               | 710D",
                    "1236-1238 QUEEN PL N, RM 710D              | 710D",
                    "1236-1238 QUEEN PL N APT7                  | 7",
                    "1236-1238 QUEEN PL N UNIT PH 4             | PH4",
                    "RM 710D 1236-1238 QUEEN PL N               | 710D",
                    "RM 710D, 1236-1238 QUEEN PL N              | 710D",
                    "APT7 1236-1238 QUEEN PL N                  | 7",
                    "APT7, 1236-1238 QUEEN PL N                 | 7",
                    "APT 405-2 1236-1238 QUEEN PL N             | 405-2",
                    "PH 4 1236-1238 QUEEN PL N                  | PH4",
                    // With a floor on the street line as well, the unit from its own line is still the unit
                    "1236-1238 QUEEN PL N FLOOR 2 / APT 4       | 4",
                    "APT 4 / 1236-1238 QUEEN PL N FLOOR 2       | 4",
                    "APT 4 / FLOOR 2 1236-1238 QUEEN PL N       | 4"
                })
        @DisplayName("Beside a unit that has a unit word, two numbers with a hyphen are a range of street numbers")
        void shouldReadHyphenPairAsRangeBesideUnitWithUnitWord(String lines, String unit) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo("1236-1238");
            assertThat(c.streetName()).isEqualTo("QUEEN");
            assertThat(c.streetType()).isEqualTo("PL");
            assertThat(c.streetDirection()).isEqualTo("N");
            assertThat(c.careOf()).isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "1236-1238 QUEEN PL N, RM 710D, TORONTO ON M5V 2Y7",
                    "RM 710D, 1236-1238 QUEEN PL N, TORONTO ON M5V 2Y7",
                    "1236-1238 QUEEN PL N RM 710D, TORONTO ON M5V 2Y7",
                    "RM 710D 1236-1238 QUEEN PL N, TORONTO ON M5V 2Y7"
                })
        @DisplayName("On a single line too, a unit with a unit word makes the hyphen pair a range")
        void shouldReadHyphenPairAsRangeOnSingleLine(String address) {
            var c = parser.parseAddress(address).components();
            assertThat(c.unitNumber()).isEqualTo("710D");
            assertThat(c.streetNumber()).isEqualTo("1236-1238");
            assertThat(c.streetName()).isEqualTo("QUEEN");
            assertThat(c.streetType()).isEqualTo("PL");
            assertThat(c.streetDirection()).isEqualTo("N");
            assertThat(c.municipality()).isEqualTo("TORONTO");
            assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "5-123 MAIN ST / APT 7       | 7 | 5-123",
                    "APT 7 / 5-123 MAIN ST       | 7 | 5-123",
                    "5-123 MAIN ST APT 7         | 7 | 5-123",
                    "5-123 MAIN ST APT7          | 7 | 5-123",
                    "APT 7 5-123 MAIN ST         | 7 | 5-123",
                    "APT A 5-123 MAIN ST         | A | 5-123",
                    // The first number may repeat the unit: it stays in the street number all the same
                    "4-123 MAIN ST / APT 4       | 4 | 4-123",
                    "APT 4 / 4-123 MAIN ST       | 4 | 4-123",
                    "4-123 MAIN ST APT 4         | 4 | 4-123",
                    "APT 4 4-123 MAIN ST         | 4 | 4-123",
                    "APT4 4-123 MAIN ST          | 4 | 4-123",
                    "4-123 MAIN ST / PH 4        | PH4 | 4-123",
                    // A fraction or a second number after the pair stays with it
                    "5-123 1/2 MAIN ST / APT 7   | 7 | 5-123 1/2",
                    "5-123/125 MAIN ST / APT 7   | 7 | 5-123/125"
                })
        @DisplayName(
                "A unit with a unit word is kept over the first number of a pair, which stays in the street number")
        void shouldKeepUnitWithUnitWordOverFirstNumberOfPair(String lines, String unit, String number) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A pair that goes up is a range, whatever word follows it: a type word that is a street's
                    // whole name, a street with no type, a French street with its type first, a word that is more
                    // often a name than a type, a lettered avenue
                    "APT 7 5-123 ESPLANADE     | 5-123     | ESPLANADE",
                    "APT 7 5-123 PARKWAY       | 5-123     | PARKWAY",
                    "APT 7 5-123 BROADWAY      | 5-123     | BROADWAY",
                    // Rang Nord: a direction word after a French type alone is the street's name
                    "APT 7 1236-1238 RANG NORD | 1236-1238 | NORD",
                    "APT 7 5-123 CRESCENT      | 5-123     | CRESCENT",
                    "APT 7 7-9 FRONT O         | 7-9       | FRONT",
                    "APT 7 5-123 WOOD          | 5-123     | WOOD",
                    "APT 7 1236-1238 GLEN      | 1236-1238 | GLEN",
                    "APT 7 5-123 AVENUE N      | 5-123     | AVENUE N",
                    // Two equal numbers do not go down, and neither does a pair whose second number has a zero in front
                    "APT 7 123-123 LANE        | 123-123   | LANE",
                    "APT 7 99-0123 LANE        | 99-0123   | LANE",
                    "APT 7 0099-123 LANE       | 0099-123  | LANE",
                    // A pair that goes down, before a type word that is a street's whole name in the register
                    "APT 7 123-5 ESPLANADE     | 123-5     | ESPLANADE",
                    "APT 7 123-5 PARKWAY       | 123-5     | PARKWAY",
                    "APT 7 123-5 FAIRWAY       | 123-5     | FAIRWAY",
                    "APT 7 123-5 HIGHLANDS     | 123-5     | HIGHLANDS",
                    "APT 7 123-5 GATEWAY       | 123-5     | GATEWAY",
                    "APT 7 123-5 ISLAND        | 123-5     | ISLAND",
                    // A pair that goes down, before a street whose name comes before its type
                    "APT 7 123-5 PARK ST       | 123-5     | PARK",
                    // A pair that goes down, before a word that is not a street type
                    "APT 7 123-5 BROADWAY      | 123-5     | BROADWAY"
                })
        @DisplayName("After a unit word, two numbers are a range unless the first is larger and a street type follows")
        void shouldReadPairAfterUnitAsRange(String line, String number, String name) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo("7");
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "5-123 MAIN / APT / APT 7                 | 7  | 5-123     | MAIN",
                    // A pair that goes up is a range before a street-type word too, wherever the unit line is
                    "APT 7 / 5-123 CRESCENT                   | 7  | 5-123     | CRESCENT",
                    "5-123 CRESCENT / APT 7                   | 7  | 5-123     | CRESCENT",
                    // The later line gives a unit and no street number: its other words are left out
                    "1236-1238 KINGSWAY / UNIT 5A UPPER LEVEL | 5A | 1236-1238 | KINGSWAY",
                    "5-123 MAIN / APT 5A KING ST W            | 5A | 5-123     | MAIN",
                    "5-123 MAIN / APT5 KING ST W              | 5  | 5-123     | MAIN",
                    "5-123 MAIN / FLOOR 2A KING ST W          | 2A | 5-123     | MAIN",
                    "5-123 MAIN / FLOOR 2 / APT5 KING ST W    | 5  | 5-123     | MAIN",
                    // Beside a pair that is a numbered street, the other line is a name and goes to care-of
                    "123 - 8 COURT / MAIN ST / UNIT 5         | 5  | 123       | 8",
                    "123 - 8 LANE / MAIN ST / UNIT 5          | 5  | 123       | 8",
                    // A second pair took the street number: the first pair's line is not read again
                    "123 - 8 LANE / 5-7 LANE / UNIT 9         | 9  | 5-7       | LANE"
                })
        @DisplayName("A unit line after other lines still sends both numbers of the pair to the street number")
        void shouldGivePairToStreetNumberAfterOtherLines(String lines, String unit, String number, String name) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"APT 4", "APT4", "FLOOR 2", "UNIT 4B", "APT 4,"})
        @DisplayName("A unit line changes nothing, before or after, when the street line has a pair and its own unit")
        void shouldGiveSameResultWhereverUnitLineSitsBesidePairWithTrailingUnit(String unitLine) {
            String streetLine = "5-123 MAIN ST SUITE 9";
            var alone =
                    parser.parseAddress("JOHN SMITH\n" + streetLine + CITY_LINE).components();
            assertThat(alone.unitNumber()).isEqualTo("9");
            assertThat(alone.streetNumber()).isEqualTo("5-123");
            assertThat(alone.streetName()).isEqualTo("MAIN");
            assertThat(alone.streetType()).isEqualTo("ST");

            var unitFirst = parser.parseAddress("JOHN SMITH\n" + unitLine + "\n" + streetLine + CITY_LINE)
                    .components();
            var unitLast = parser.parseAddress("JOHN SMITH\n" + streetLine + "\n" + unitLine + CITY_LINE)
                    .components();
            assertThat(unitFirst).isEqualTo(alone);
            assertThat(unitLast).isEqualTo(alone);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "5-123 MAIN ST / APT 7 100 KING ST W          | 7   | 100",
                    "5-123 MAIN ST / APT7 100 KING ST W           | 7   | 100",
                    "5-123 MAIN ST / FLOOR 2 100 KING ST W        | 2   | 100",
                    "5-123 MAIN ST / FLOOR2 100 KING ST W         | 2   | 100",
                    "5-123 MAIN ST / 100 KING ST W SUITE 500      | 500 | 100",
                    "5-123 MAIN ST / 100 KING ST W FLOOR 2        | 2   | 100",
                    "5-123 MAIN ST / 100 KING ST W                | 5   | 100",
                    "5-123 MAIN ST / 100 KING ST W / APT 9        | 9   | 100",
                    "5-123 MAIN ST / APT 9 / 100 KING ST W        | 9   | 100",
                    "APT 9 / 5-123 MAIN ST / 100 KING ST W        | 9   | 100",
                    "5-123 MAIN ST / 7-100 KING ST W / APT 9      | 9   | 7-100",
                    // A floor after the earlier pair does not stop the search for a unit after the later street
                    "611-8 MAIN ST FLOOR 7 / 91 KING ST W SUITE C16 | C16 | 91"
                })
        @DisplayName("A later street line takes the street number, and the earlier pair is not given back")
        void shouldNotGivePairBackToStreetNumberFromAnotherLine(String lines, String unit, String number) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo("KING");
            assertThat(c.streetType()).isEqualTo("ST");
            assertThat(c.streetDirection()).isEqualTo("W");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "1236A-1238A QUEEN ST / RM 710D  | 710D | 1236A | 1238A QUEEN",
                    "1236A-1238 QUEEN ST / RM 710D   | 710D | 1236A | 1238 QUEEN",
                    "1236-1238A QUEEN ST / RM 710D   | 710D | 1236  | 1238A QUEEN",
                    "UNIT PH 4 1236-1238 QUEEN ST    | PH   | 4     | 1236-1238 QUEEN"
                })
        @DisplayName("Known limit: a pair with letters or after two unit words")
        void shouldStillMisreadOtherHyphenPairs(String lines, String unit, String number, String name) {
            // As before #91. Only two plain numbers are read as a pair.
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        /**
         * Canada Post writes a numbered street with a space and no hyphen ("10123 99 ST NW"). People also write "10123
         * - 99 ST NW". By the rules that is unit 10123 at number 99, which leaves a street with no name, so the second
         * number is read as the street's name and the two are not a pair. In each row " / " stands for a line break.
         */
        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "10123 - 99 ST NW                 |      | 10123 | 99 | ST     | NW",
                    "10123-99 ST NW                   |      | 10123 | 99 | ST     | NW",
                    "APT 10123-99 ST NW               |      | 10123 | 99 | ST     | NW",
                    "10123 - 99 STREET NW             |      | 10123 | 99 | STREET | NW",
                    "10123 - 99 AVENUE N.W.           |      | 10123 | 99 | AVENUE | N.W.",
                    "15300 - 68 AVE                   |      | 15300 | 68 | AVE    |",
                    "123 - 6 ST S                     |      | 123   | 6  | ST     | S",
                    "10123 - 99 ST. NW                |      | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST N.                 |      | 10123 | 99 | ST     | N.",
                    "123 - 5 AV SW                    |      | 123   | 5  | AV     | SW",
                    // The other types that numbered streets use
                    "123 - 8 LINE                     |      | 123   | 8  | LINE   |",
                    "123 - 10 SIDERD                  |      | 123   | 10 | SIDERD |",
                    "123 - 10 SIDEROAD                |      | 123   | 10 | SIDEROAD |",
                    "7471 - 3 RD W                    |      | 7471  | 3  | RD     | W",
                    "123 - 8 ROAD                     |      | 123   | 8  | ROAD   |",
                    "123 - 2 BLVD                     |      | 123   | 2  | BLVD   |",
                    "123 - 4 CONC                     |      | 123   | 4  | CONC   |",
                    "123 - 2 CRES                     |      | 123   | 2  | CRES   |",
                    "123 - 2 DR                       |      | 123   | 2  | DR     |",
                    "123 - 2 DRIVE                    |      | 123   | 2  | DRIVE  |",
                    // A direction written in full, in French, or as a bound
                    "10123 - 99 STREET NORTHWEST      |      | 10123 | 99 | STREET | NORTHWEST",
                    "10123 - 99 AVENUE NORTHWEST      |      | 10123 | 99 | AVENUE | NORTHWEST",
                    "1237 - 4 AVE SOUTH               |      | 1237  | 4  | AVE    | SOUTH",
                    "123 - 2 BLVD EST                 |      | 123   | 2  | BLVD   | EST",
                    "10123 - 99 ST NB                 |      | 10123 | 99 | ST     | NB",
                    // In Alberta a single letter after a numbered avenue is a direction
                    "1237 - 4 AVE S                   |      | 1237  | 4  | AVE    | S",
                    "1237 - 4 AVE S SUITE 1           | 1    | 1237  | 4  | AVE    | S",
                    "UNIT 5 12 - 28 AVE S             | 5    | 12    | 28 | AVE    | S",
                    "SUITE 500 10123 - 99 ST NW       | 500  | 10123 | 99 | ST     | NW",
                    "SUITE 500 10123-99 ST NW         | 500  | 10123 | 99 | ST     | NW",
                    "SUITE 500, 10123 - 99 ST NW      | 500  | 10123 | 99 | ST     | NW",
                    "APT7 10123 - 99 ST NW            | 7    | 10123 | 99 | ST     | NW",
                    "FLOOR 2 10123 - 99 ST NW         | 2    | 10123 | 99 | ST     | NW",
                    // After a unit word, when the first number is the larger, the street may have any type
                    "APT 7 0123-99 LANE               | 7    | 0123  | 99 | LANE   |",
                    "APT 7 20-9 LANE                  | 7    | 20    | 9  | LANE   |",
                    "APT 7 128-123 LANE               | 7    | 128   | 123 | LANE  |",
                    "APT 7 123-0099 LANE              | 7    | 123   | 0099 | LANE |",
                    "SUITE 5 10123 - 99 ST N.E.       | 5    | 10123 | 99 | ST     | N.E.",
                    // The same when the unit word is on another line or after the street
                    "UNIT 5 / 123 - 8 LANE            | 5    | 123   | 8  | LANE   |",
                    "123 - 8 LANE / UNIT 5            | 5    | 123   | 8  | LANE   |",
                    "123 - 8 LANE NW / UNIT 5         | 5    | 123   | 8  | LANE   | NW",
                    "123 - 8 LANE UNIT 5              | 5    | 123   | 8  | LANE   |",
                    "123 - 8 LANE APT5                | 5    | 123   | 8  | LANE   |",
                    "123 - 8 LANE / UNIT 5 UPPER LEVEL | 5   | 123   | 8  | LANE   |",
                    "SUITE 204 / 10123 - 99 STREET NORTHWEST | 204 | 10123 | 99 | STREET | NORTHWEST",
                    "10123 - 99 STREET NORTHWEST / SUITE 204 | 204 | 10123 | 99 | STREET | NORTHWEST",
                    "SUITE 1 1237 - 4 AVE S           | 1    | 1237  | 4  | AVE    | S",
                    "APT7 1237 - 4 AVE S              | 7    | 1237  | 4  | AVE    | S",
                    "FLOOR 2 1237 - 4 AVE S           | 2    | 1237  | 4  | AVE    | S",
                    "SUITE 1 1237 - 4 AVE SOUTH       | 1    | 1237  | 4  | AVE    | SOUTH",
                    "SUITE 5 123 - 8 LINE             | 5    | 123   | 8  | LINE   |",
                    "UNIT 5 123 - 10 SIDERD           | 5    | 123   | 10 | SIDERD |",
                    "UNIT 5 123 - 2 BLVD              | 5    | 123   | 2  | BLVD   |",
                    "UNIT 5 123 - 8 LANE              | 5    | 123   | 8  | LANE   |",
                    "UNIT 5 123 - 8 PL NW             | 5    | 123   | 8  | PL     | NW",
                    // A unit after the street whose value is a code with a digit
                    "10123 - 99 ST NW UNIT A1         | A1   | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST NW SUITE PH04      | PH04 | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST NW SUITE 500       | 500  | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST NW, SUITE 500      | 500  | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST NW APT7            | 7    | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST NW UNIT B          | B    | 10123 | 99 | ST     | NW",
                    "10123 - 99 ST NW / SUITE 500     | 500  | 10123 | 99 | ST     | NW",
                    "SUITE 500 / 10123 - 99 ST NW     | 500  | 10123 | 99 | ST     | NW",
                    // A unit and a street number in front of the numbered street are still a pair
                    "5-10123 99 ST NW                 | 5    | 10123 | 99 | ST     | NW"
                })
        @DisplayName("A hyphen between a street number and a numbered street does not make a pair")
        void shouldReadNumberedStreetAfterHyphenAsStreetName(
                String lines, String unit, String number, String name, String type, String direction) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\nEDMONTON AB T5J 3H1")
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "715 - 5 AVE SW, CALGARY AB T2P 2X6                          |      | 715   | 5  | AVE | SW",
                    "SUITE 2000, 715 - 5 AVE SW, CALGARY AB T2P 2X6              | 2000 | 715   | 5  | AVE | SW",
                    "SUITE 204, 10123 - 99 STREET NORTHWEST, CALGARY AB T2P 2X6  | 204  | 10123 | 99 | STREET | NORTHWEST",
                    "APT 29D, 874 - 28 AVE S, CALGARY AB T2P 2X6                 | 29D  | 874   | 28 | AVE | S",
                    "UNIT 5, 123 - 8 LANE, CALGARY AB T2P 2X6                    | 5    | 123   | 8  | LANE |",
                    "1237 - 4 AVE S, CALGARY AB T2P 2X6                          |      | 1237  | 4  | AVE | S"
                })
        @DisplayName("A numbered street after a hyphen is read the same on a single line with commas")
        void shouldReadNumberedStreetAfterHyphenOnSingleLine(
                String address, String unit, String number, String name, String type, String direction) {
            var c = parser.parseAddress(address).components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
            assertThat(c.municipality()).isEqualTo("CALGARY");
        }

        @ParameterizedTest(name = "{0} / {1}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Alberta and British Columbia have no avenue named by a direction: the letter is a direction
                    "1237 - 4 AVE S           | LETHBRIDGE AB T1J 0P1 |      | 1237   | 4        | S",
                    "5-123 AVENUE N           | VANCOUVER BC V5V 3E2  |      | 5      | 123      | N",
                    "5-123 AVE. S             | CALGARY AB T2P 1J9    |      | 5      | 123      | S",
                    "80040 - 306 AVE E        | FOOTHILLS AB T1S 5E1  |      | 80040  | 306      | E",
                    // The province may come from the postal code alone; a written province comes first
                    "80040 - 306 AVE E        | FOOTHILLS T1S 5E1     |      | 80040  | 306      | E",
                    "80040 - 306 AVE E        | FOOTHILLS AB S7K 1A1  |      | 80040  | 306      | E",
                    "80040 - 306 AVE E        | SASKATOON SK T1S 5E1  | 80040 | 306   | AVE E    |",
                    "2500 - 112 AVE S         | KELOWNA V1Y 1A1       |      | 2500   | 112      | S",
                    // Only an avenue can be named by a letter: after another type the letter is a direction anywhere
                    "123 - 6 ST S             | SASKATOON SK S7K 1A1  |      | 123    | 6        | S",
                    "1000 - 112 ST S          | SASKATOON SK S7K 1A1  |      | 1000   | 112      | S",
                    // In every other province a number below 100 is the avenue's name: where street numbers count
                    // blocks in hundreds, an avenue named by a letter has no number below 100. 1.1.0 read
                    // these as unit and street number.
                    "1237 - 4 AVE S           | SASKATOON SK S7K 1A1  |      | 1237   | 4        | S",
                    "700 - 2 AVE S            | MARTENSVILLE SK S0K 2T0 |    | 700    | 2        | S",
                    "1237 - 4 AVE S           | WINNIPEG MB R3C 1A1   |      | 1237   | 4        | S",
                    "1000 - 3 AVENUE O        | QUÉBEC QC G1L 2X4     |      | 1000   | 3        | O",
                    "5-12 AVE. S              | SASKATOON SK S7K 1A1  |      | 5      | 12       | S",
                    "5-99 AVE S               | SASKATOON SK S7K 1A1  |      | 5      | 99       | S",
                    "5-099 AVE S              | SASKATOON SK S7K 1A1  |      | 5      | 099      | S",
                    "5-0099 AVE S             | SASKATOON SK S7K 1A1  |      | 5      | 0099     | S",
                    // So the province is not needed for such a number: none written, one the parser does not read,
                    // or a postal code on a line of its own above the municipality
                    "1237 - 4 AVE S           | LETHBRIDGE            |      | 1237   | 4        | S",
                    "1237 - 4 AVE S           | LETHBRIDGE, AB.       |      | 1237   | 4        | S",
                    "1237 - 4 AVE S / T1J 0P4 | LETHBRIDGE            |      | 1237   | 4        | S",
                    // A number of 100 or more stays a street number on the avenue named by the letter (Avenue S
                    // in Ottawa starts at 1305)
                    "5-100 AVE S              | SASKATOON SK S7K 1A1  | 5    | 100    | AVE S    |",
                    "5-123 AVENUE N           | SASKATOON SK S7K 1A1  | 5    | 123    | AVENUE N |",
                    "5-1305 AVENUE S          | OTTAWA ON K1G 0B3     | 5    | 1305   | AVENUE S |",
                    "80040 - 306 AVE E        | FOOTHILLS             | 80040 | 306   | AVE E    |",
                    // A second direction after the letter makes the letter the name, whatever the number: Avenue N
                    // South in Saskatoon, Avenue E North East in Moose Jaw. No numbered avenue has two directions.
                    "5-123 AVENUE N S         | SASKATOON SK S7K 1A1  | 5    | 123    | AVENUE N | S",
                    "5-123 AVENUE S N         | SASKATOON SK S7K 1A1  | 5    | 123    | AVENUE S | N",
                    "5-12 AVENUE E NE         | MOOSE JAW SK S6H 1A1  | 5    | 12     | AVENUE E | NE",
                    "5-12 AVENUE E N.E.       | MOOSE JAW SK S6H 1A1  | 5    | 12     | AVENUE E | N.E.",
                    // A period after a two-letter direction: the pair is right, but the direction is not split
                    // from the name (a known limit of every street line)
                    "5-12 AVENUE E NE.        | MOOSE JAW SK S6H 1A1  | 5    | 12     | E NE.    |",
                    "5-12 AVENUE N N          | SASKATOON SK S7K 1A1  | 5    | 12     | AVENUE N | N",
                    "5-12 AVENUE E, NE        | MOOSE JAW SK S6H 1A1  | 5    | 12     | AVENUE E | NE",
                    "5-12 AVENUE W E          | SASKATOON SK S7K 1A1  | 5    | 12     | AVENUE W | E",
                    "5-12 AVENUE E N          | SASKATOON SK S7K 1A1  | 5    | 12     | AVENUE E | N",
                    "5-12 AVENUE E NORTH      | SASKATOON SK S7K 1A1  | 5    | 12     | AVENUE E | NORTH",
                    // Saskatchewan's numbered avenues are written as ordinals, which cannot be a street number
                    "700 - 2ND AVE S          | SASKATOON SK S7K 1A1  |      | 700    | 2ND      | S",
                    // A letter that is not a direction is the avenue's name everywhere
                    "5-123 AVENUE J           | VANCOUVER BC V5V 3E2  | 5    | 123    | AVENUE J |",
                    "5-12 AVENUE J            | SASKATOON SK S7K 1A1  | 5    | 12     | AVENUE J |",
                    // With a unit word the first number is not the unit. A pair that goes down cannot be a range,
                    // so it is a numbered avenue in every province, wherever the unit is written. 1.1.0 read the
                    // first, fifth and sixth of these the same way.
                    "SUITE 1 1237 - 4 AVE S   | SASKATOON SK S7K 1A1  | 1    | 1237   | 4        | S",
                    "1237 - 4 AVE S / SUITE 1 | SASKATOON SK S7K 1A1  | 1    | 1237   | 4        | S",
                    "SUITE 1 / 1237 - 4 AVE S | SASKATOON SK S7K 1A1  | 1    | 1237   | 4        | S",
                    "1237 - 4 AVE S SUITE 1   | SASKATOON SK S7K 1A1  | 1    | 1237   | 4        | S",
                    "UNIT 2 945 - 3 AVE E     | OWEN SOUND ON N4K 2H8 | 2    | 945    | 3        | E",
                    "BUREAU 200 1000 - 3 AVENUE O | QUÉBEC QC G1L 2X4 | 200  | 1000   | 3        | O",
                    "SUITE 1 1237 - 4 AVE S   | LETHBRIDGE            | 1    | 1237   | 4        | S",
                    // With a unit word and a number below 100 the pair may go up as well, wherever the unit is
                    // written. 1.1.0 read the first and the last of these the same way.
                    "SUITE 7 1 - 8 AVE S      | SASKATOON SK S7K 1A1  | 7    | 1      | 8        | S",
                    "1 - 8 AVE S / SUITE 7    | SASKATOON SK S7K 1A1  | 7    | 1      | 8        | S",
                    "SUITE 7 / 1 - 8 AVE S    | SASKATOON SK S7K 1A1  | 7    | 1      | 8        | S",
                    "1 - 8 AVE S SUITE 7      | SASKATOON SK S7K 1A1  | 7    | 1      | 8        | S",
                    "APT 2 5 - 12 AVE S       | OWEN SOUND ON N4K 2H8 | 2    | 5      | 12       | S",
                    // A pair that goes up before a number of 100 or more is a range on the lettered avenue
                    "SUITE 1 5-123 AVENUE N   | SASKATOON SK S7K 1A1  | 1    | 5-123  | AVENUE N |",
                    // With a unit word and a second direction after the letter, the street is the lettered avenue
                    // and both numbers go to the street number, whichever way the pair goes
                    "APT 3 110-112 AVENUE S S | SASKATOON SK S7M 1A1  | 3    | 110-112 | AVENUE S | S",
                    "APT 3 512-110 AVENUE S S | SASKATOON SK S7M 1A1  | 3    | 512-110 | AVENUE S | S",
                    "APT 3 512-110 AVENUE S N | SASKATOON SK S7M 1A1  | 3    | 512-110 | AVENUE S | N",
                    "512-110 AVENUE S S / APT 3 | SASKATOON SK S7M 1A1 | 3   | 512-110 | AVENUE S | S",
                    "APT 3 / 512-110 AVENUE S S | SASKATOON SK S7M 1A1 | 3   | 512-110 | AVENUE S | S",
                    "SUITE 1 123 - 4 AVE E N  | SASKATOON SK S7K 1A1  | 1    | 123-4  | AVE E    | N"
                })
        @DisplayName("A letter after a numbered avenue is a direction in Alberta and British Columbia, after a "
                + "number below 100, and after a pair that goes down beside a unit word; a second direction makes "
                + "it the avenue's name")
        void shouldSettleLetterAfterAvenueWord(
                String lines, String region, String unit, String number, String name, String direction) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\n" + region)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }

        @Test
        @DisplayName("On a single line with commas, a unit word makes a pair that goes down a numbered avenue in "
                + "any province")
        void shouldReadNumberedAvenueAfterUnitSegmentOutsideAlberta() {
            var c = parser.parseAddress("SUITE 1, 1237 - 4 AVE S, OWEN SOUND ON N4K 2H8")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("1");
            assertThat(c.streetNumber()).isEqualTo("1237");
            assertThat(c.streetName()).isEqualTo("4");
            assertThat(c.streetType()).isEqualTo("AVE");
            assertThat(c.streetDirection()).isEqualTo("S");
            assertThat(c.municipality()).isEqualTo("OWEN SOUND");
        }

        @Test
        @DisplayName("When a later unit line makes the pair's line a numbered street, nothing of an earlier street "
                + "line is left")
        void shouldClearEarlierStreetFieldsWhenPairLineIsReadAgain() {
            var c = parser.parseAddress("JOHN SMITH\n100 KING ST W\n123 - 8 LANE\nUNIT 5\nTORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("8");
            assertThat(c.streetType()).isEqualTo("LANE");
            assertThat(c.streetDirection()).isEmpty();
        }

        @Test
        @DisplayName("A postal code on a line of its own below the municipality still gives the province")
        void shouldTakeProvinceFromPostalCodeLineBelowMunicipality() {
            var c = parser.parseAddress("JOHN SMITH\n80040 - 306 AVE E\nFOOTHILLS\nT1S 5E1")
                    .components();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo("80040");
            assertThat(c.streetName()).isEqualTo("306");
            assertThat(c.streetDirection()).isEqualTo("E");
        }

        @ParameterizedTest(name = "{0} / {1}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A street number below 100 on an avenue named by a letter, with no second direction: unit 3
                    // at 8 avenue E in Mont-Louis, which has the register's only 12 such addresses. 1.1.0
                    // gave unit 3 at 8.
                    "3-8 AVENUE E             | MONT-LOUIS QC G0E 1T0 |       | 3     | 8        | E",
                    // The same on Avenue E North East in Moose Jaw (16 addresses, numbered 1 to 23) when the
                    // writer leaves the second direction off. 1.1.0 gave unit 5 at 12.
                    "5-12 AVENUE E            | MOOSE JAW SK S6H 1A1  |       | 5     | 12       | E",
                    // A numbered avenue of 100 or more with one direction letter, outside Alberta and British
                    // Columbia (Blainville's 100e to 111e avenues, street numbers 1 to 110), or in Alberta when
                    // the province is not seen: a period after the code, or the postal code on a line of its
                    // own above the municipality
                    "50 - 111 AVENUE O        | BLAINVILLE QC J7C 1A1 | 50    | 111   | AVENUE O |",
                    // With a unit word such a line is a range, because the pair goes up. With the unit in front
                    // of the pair, 1.1.0 gave number 50 on 111 AVENUE O and number 25 on 306 AVE E.
                    "APP 2 50 - 111 AVENUE O  | BLAINVILLE QC J7C 1A1 | 2     | 50-111 | AVENUE O |",
                    "50 - 111 AVENUE O / APP 2 | BLAINVILLE QC J7C 1A1 | 2    | 50-111 | AVENUE O |",
                    "SUITE 1 25 - 306 AVE E   | FOOTHILLS, AB.        | 1     | 25-306 | AVE E    |",
                    "80040 - 306 AVE E        | FOOTHILLS, AB.        | 80040 | 306   | AVE E    |",
                    "80040 - 306 AVE E / T1S 5E1 | FOOTHILLS          | 80040 | 306   | AVE E    |",
                    // With a unit word, a pair that goes down before an avenue named by a letter with no second
                    // direction is taken for a numbered avenue: Avenue S in Ottawa, and Avenue S South in Saskatoon
                    // written without its direction. As on 1.1.0.
                    "APT 3 1400-1305 AVENUE S | OTTAWA ON K1G 0A1     | 3     | 1400  | 1305     | S",
                    "APT 3 512-110 AVENUE S   | SASKATOON SK S7M 1A1  | 3     | 512   | 110      | S",
                    // One direction written as two letters with a space is not a second direction, so the line is
                    // a numbered avenue, but the first letter stays in the street name
                    "123 - 4 AVE S W          | MOOSE JAW SK S6H 1A1  |       | 123   | 4 AVE S  | W",
                    "123 - 4 AVE S. W.        | MOOSE JAW SK S6H 1A1  |       | 123   | 4 AVE S. | W.",
                    "SUITE 1 123 - 4 AVE N E  | MOOSE JAW SK S6H 1A1  | 1     | 123   | 4 AVE N  | E",
                    "SUITE 1 1000 - 3 AVENUE S O | QUÉBEC QC G1L 2X4  | 1     | 1000  | 3 AVENUE S | O"
                })
        @DisplayName("Known limit: a hyphen before an avenue and a direction letter that neither the province nor "
                + "the numbers settle")
        void shouldStillMisreadSomeNumberedAvenuesAfterHyphen(
                String lines, String region, String unit, String number, String name, String direction) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\n" + region)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // The street has a name after the type word, or the type word is part of the name
                    "5-123 AVENUE RD          | 5  | 123 | AVENUE     | RD",
                    "5-123 ST CLAIR AVE W     | 5  | 123 | ST CLAIR   | AVE",
                    "5-123 ST. GEORGE ST      | 5  | 123 | ST. GEORGE | ST",
                    "12-14 AVENUE DES PINS O  | 12 | 14  | DES PINS   | AVENUE",
                    "5-123 AVENUE STE CROIX   | 5  | 123 | STE CROIX  | AVENUE",
                    // A lettered avenue: an avenue word and a single letter, outside Alberta and British Columbia
                    "5-123 AVENUE N           | 5  | 123 | AVENUE N   | AVENUE",
                    "5-123 AVENUE N S         | 5  | 123 | AVENUE N   | AVENUE",
                    "5-123 AV N               | 5  | 123 | AV N       | AV",
                    "5-123 AVENUE, N          | 5  | 123 | AVENUE N   | AVENUE",
                    "5-123 AVENUE N. S        | 5  | 123 | N.         | AVENUE",
                    "5-123 AVE. S             | 5  | 123 | AVE. S     | AVE",
                    // A street type that numbered streets do not use, and a street with no type
                    "5-123 ESPLANADE E        | 5  | 123 | ESPLANADE  |",
                    "5-123 PARKWAY            | 5  | 123 | PARKWAY    |",
                    "123 - 8 LANE             | 123 | 8  | LANE       |",
                    "123 - 8 PL               | 123 | 8  | PL         |",
                    "5-123 RUE                | 5  | 123 | RUE        |",
                    "5-123 RANG               | 5  | 123 | RANG       |",
                    // A long type word that names streets of its own: the writer left the street's type out
                    // (rue Crescent in Montréal, Concession St in Hamilton)
                    "202-1455 CRESCENT        | 202 | 1455 | CRESCENT |",
                    "5-560 CONCESSION E       | 5  | 560 | CONCESSION |",
                    "5-123 LOOP               | 5  | 123 | LOOP       |",
                    "5-123 BOULEVARD          | 5  | 123 | BOULEVARD  |",
                    "5-123 BOULEVARD EST      | 5  | 123 | EST        | BOULEVARD",
                    // A direction written in a form the street splitter does not know
                    "5-123 ST S.W             | 5  | 123 | ST S.W     |",
                    // A word that is far more often a street's name than its type
                    "7-9 FRONT O              | 7  | 9   | FRONT      |",
                    "9123-4567 WOOD           | 9123 | 4567 | WOOD     |",
                    // A type that numbered streets do not use, before a direction word that is the street's name
                    // (rang Nord, rue Nord)
                    "5-123 RANG NORD          | 5  | 123 | NORD       | RANG",
                    "5-123 RUE NORD           | 5  | 123 | NORD       | RUE",
                    "5-123 HIGHWAY 7          | 5  | 123 | HIGHWAY 7  |",
                    // After the type comes a word that is not a direction, or a unit word with no value
                    "5-123 AVE MARIA 4        | 5  | 123 | MARIA 4    | AVE",
                    "5-123 ST NW UNIT         | 5  | 123 | ST NW UNIT |",
                    // A pair with nothing after it on the line
                    "5-123 / MAIN ST          | 5  | 123 | MAIN       | ST"
                })
        @DisplayName("Two numbers with a hyphen stay unit and street number when the street has a name of its own")
        void shouldKeepPairWhenStreetHasItsOwnName(String lines, String unit, String number, String name, String type) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "BLDG 4 100-102 MAIN ST UNIT 12      | 12 | 100-102",
                    "BLDG 4, 100-102 MAIN ST UNIT 12     | 12 | 100-102",
                    "FLOOR 2 5-123 MAIN ST APT 4         | 4  | 5-123",
                    "FLOOR2 5-123 MAIN ST APT 4          | 4  | 5-123",
                    "TOWER B 5-123 MAIN ST SUITE 900     | 900 | 5-123",
                    "BLDG 4 100-102 MAIN ST FLOOR 3      | 3  | 100-102",
                    // With one street number as well: the parser before #91 read the unit into the street name here
                    "BLDG 4 100 MAIN ST UNIT 12          | 12 | 100",
                    "FLOOR 2 123 MAIN ST SUITE 9         | 9  | 123"
                })
        @DisplayName("A floor or building before the street number does not hide a unit written after the street")
        void shouldFindUnitAfterStreetWhenFloorOrBuildingComesFirst(String line, String unit, String number) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // COTE and PARK are street-type words, so the search for a unit after the street starts there
                    "3755 CH DE LA COTE STE CATHERINE         | MONTRÉAL QC H3T 1A1 |   | 3755 | DE LA COTE STE CATHERINE | CH |",
                    "3755 CHEMIN DE LA CÔTE STE CATHERINE     | MONTRÉAL QC H3T 1A1 |   | 3755 | DE LA CÔTE STE CATHERINE | CHEMIN |",
                    "3755 CH DE LA COTE STE. CATHERINE        | MONTRÉAL QC H3T 1A1 |   | 3755 | DE LA COTE STE. CATHERINE | CH |",
                    "3755 CH DE LA COTE STE CATHERINE O       | MONTRÉAL QC H3T 1A1 |   | 3755 | DE LA COTE STE CATHERINE | CH | O",
                    "12 AV PARK STE ANNE                      | MONTRÉAL QC H3T 1A1 |   | 12   | PARK STE ANNE | AV |",
                    "45 MONTEE DU PARC STE ROSE               | LAVAL QC H7L 1A1    |   | 45   | DU PARC STE ROSE | MONTEE |",
                    // A type word after DU or DE LA is part of the name, whatever the word
                    "123 CH DU MT STE ANNE                    | BEAUPRÉ QC G0A 1E0  |   | 123  | DU MT STE ANNE | CH |",
                    "123 CH DE LA POINTE STE ANNE             | SOREL-TRACY QC J3P 1A1 | | 123 | DE LA POINTE STE ANNE | CH |",
                    // A French adjective or ordinal in front of the type. The register records these streets as a
                    // name with no type
                    "123 GRAND RANG STE CATHERINE             | SAINT-CUTHBERT QC J0K 2C0 | | 123 | GRAND RANG STE CATHERINE | |",
                    "123 PETIT RANG STE CATHERINE             | SAINT-CUTHBERT QC J0K 2C0 | | 123 | PETIT RANG STE CATHERINE | |",
                    "123 1ER RANG STE CÉCILE                  | SAINT-CUTHBERT QC J0K 2C0 | | 123 | 1ER RANG STE CÉCILE | |",
                    "123 1RE AV STE AGATHE                    | SAINT-CUTHBERT QC J0K 2C0 | | 123 | 1RE AV STE AGATHE | |",
                    "123 VIEUX CHEMIN STE ANNE                | SAINT-CUTHBERT QC J0K 2C0 | | 123 | VIEUX CHEMIN STE ANNE | |",
                    // The type left out
                    "3755 DE LA COTE STE CATHERINE            | MONTRÉAL QC H3T 1A1 |   | 3755 | DE LA COTE STE CATHERINE | |",
                    "123 GRAND RANG STE CATHERINE / APP 2     | SAINT-CUTHBERT QC J0K 2C0 | 2 | 123 | GRAND RANG STE CATHERINE | |",
                    "2-123 GRAND RANG STE CATHERINE           | SAINT-CUTHBERT QC J0K 2C0 | 2 | 123 | GRAND RANG STE CATHERINE | |",
                    // The unit written elsewhere is the unit
                    "3755 CH DE LA COTE STE CATHERINE / APP 4 | MONTRÉAL QC H3T 1A1 | 4 | 3755 | DE LA COTE STE CATHERINE | CH |",
                    "APP 4 / 3755 CH DE LA COTE STE CATHERINE | MONTRÉAL QC H3T 1A1 | 4 | 3755 | DE LA COTE STE CATHERINE | CH |",
                    "4-3755 CH DE LA COTE STE CATHERINE       | MONTRÉAL QC H3T 1A1 | 4 | 3755 | DE LA COTE STE CATHERINE | CH |",
                    "3755 CH DE LA COTE STE CATHERINE APP 4   | MONTRÉAL QC H3T 1A1 | 4 | 3755 | DE LA COTE STE CATHERINE | CH |",
                    "123 GRAND RANG STE CATHERINE APP 2       | SAINT-CUTHBERT QC J0K 2C0 | 2 | 123 | GRAND RANG STE CATHERINE | |",
                    // A building or a floor in front of the street number
                    "BLDG B 5000 CH DE LA COTE STE CATHERINE  | MONTRÉAL QC H3T 1A1 | B | 5000 | DE LA COTE STE CATHERINE | CH |",
                    "FLOOR 2 5000 CH DE LA COTE STE CATHERINE | MONTRÉAL QC H3T 1A1 | 2 | 5000 | DE LA COTE STE CATHERINE | CH |"
                })
        @DisplayName("STE before a name is Sainte after a street-type word that is part of a French street name")
        void shouldReadSteBeforeNameAsSainte(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @Test
        @DisplayName("STE before a name is Sainte on a single line with commas")
        void shouldReadSteBeforeNameAsSainteOnSingleLine() {
            var c = parser.parseAddress("3755 CH DE LA COTE STE CATHERINE, APP 4, MONTRÉAL QC H3T 1A1")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.streetNumber()).isEqualTo("3755");
            assertThat(c.streetName()).isEqualTo("DE LA COTE STE CATHERINE");
            assertThat(c.streetType()).isEqualTo("CH");
            assertThat(c.municipality()).isEqualTo("MONTRÉAL");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 MAIN ST STE 200        | TORONTO ON M5V 2Y7  | 200  | 123  | MAIN       | ST |",
                    "123 MAIN ST STE. 200       | TORONTO ON M5V 2Y7  | 200  | 123  | MAIN       | ST |",
                    "123 MAIN ST STE200         | TORONTO ON M5V 2Y7  | 200  | 123  | MAIN       | ST |",
                    "123 MAIN ST STE B          | TORONTO ON M5V 2Y7  | B    | 123  | MAIN       | ST |",
                    "123 MAIN ST STE 4B         | TORONTO ON M5V 2Y7  | 4B   | 123  | MAIN       | ST |",
                    // A period after a letter is dropped, as on a line of its own
                    "123 MAIN ST STE B.         | TORONTO ON M5V 2Y7  | B    | 123  | MAIN       | ST |",
                    "123 MAIN ST W STE 200      | TORONTO ON M5V 2Y7  | 200  | 123  | MAIN       | ST | W",
                    "123 MAIN ST STE PH 4       | TORONTO ON M5V 2Y7  | PH4  | 123  | MAIN       | ST |",
                    "123 MAIN ST UNIT STE 5     | TORONTO ON M5V 2Y7  | 5    | 123  | MAIN       | ST |",
                    // After a street-type word inside a French street name: a number, a letter, a word that
                    // units are known by, another unit word
                    "12 AV DU PARC STE 4        | MONTRÉAL QC H3T 1A1 | 4    | 12   | DU PARC    | AV |",
                    "3755 CH DE LA COTE STE 200 | MONTRÉAL QC H3T 1A1 | 200  | 3755 | DE LA COTE | CH |",
                    "12 AV DU PARC STE B        | MONTRÉAL QC H3T 1A1 | B    | 12   | DU PARC    | AV |",
                    "12 AV DU PARC STE B.       | MONTRÉAL QC H3T 1A1 | B    | 12   | DU PARC    | AV |",
                    "12 AV DU PARC STE BSMT     | MONTRÉAL QC H3T 1A1 | BSMT | 12   | DU PARC    | AV |",
                    "12 AV DU PARC STE PH       | MONTRÉAL QC H3T 1A1 | PH   | 12   | DU PARC    | AV |",
                    // Only STE is also Sainte: after another unit word a word is taken as the unit
                    "12 AV DU PARC BUREAU DIRECTION | MONTRÉAL QC H3T 1A1 | DIRECTION | 12 | DU PARC | AV |",
                    // After a direction the street name is over, and so it is with another unit word in front
                    "12 AV DU PARC O STE RC     | MONTRÉAL QC H3T 1A1 | RC   | 12   | DU PARC    | AV | O",
                    "12 AV DU PARC UNIT STE RC  | MONTRÉAL QC H3T 1A1 | RC   | 12   | DU PARC    | AV |",
                    // An English street that starts with a word French uses as a type ends with its type
                    "1235 AVENUE RD STE PHA     | TORONTO ON M5N 1A1  | PHA  | 1235 | AVENUE     | RD |",
                    "25 PROMENADE CIR STE PHB   | THORNHILL ON L4J 7Y3 | PHB | 25   | PROMENADE  | CIR |",
                    "5000 PARC AVE STE RC       | MONTRÉAL QC H2V 4G9 | RC   | 5000 | PARC       | AVE |",
                    // A French street written name first ends with its type, and so does GRAND AVE
                    "135 SÉVIGNY RUE STE STH    | QUÉBEC QC G1R 3Z2   | STH  | 135  | SÉVIGNY    | RUE |",
                    "100 GRAND AVE STE RC       | TORONTO ON M5V 2Y7  | RC   | 100  | GRAND      | AVE |",
                    // An ordinal before a type word French does not use
                    "250 3E ST STE RC           | TORONTO ON M5V 2Y7  | RC   | 250  | 3E         | ST |",
                    // PARK is a word that streets are named with, but this street does not start with a type
                    "100 QUEENS PARK STE RC     | TORONTO ON M7A 1A1  | RC   | 100  | QUEENS     | PARK |",
                    // RD is not a word that streets are named with, so it ends the street
                    "6900 CH DE LIESSE RD STE RC | MONTRÉAL QC H4T 2A7 | RC  | 6900 | DE LIESSE RD | CH |"
                })
        @DisplayName("STE before a unit value is a suite")
        void shouldReadSteBeforeUnitValueAsSuite(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @Test
        @DisplayName("Known limit: after a street that ends with its type, STE and a name is read as a suite")
        void shouldStillReadSteAndNameAsSuiteAfterStreetThatEndsWithType() {
            // The words after MAIN ST are not part of the street. The parser cannot tell a suite known by a word
            // from a city written with no comma
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST STE ANNE\nMB R5H 1A1")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("ANNE");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A suite known by letters, or by a word that is not listed, gives no unit
                    "12 AV DU PARC STE PHA      | MONTRÉAL QC H3T 1A1 |   | 12  | DU PARC STE PHA    | AV |",
                    "12 AV DU PARC STE RC       | MONTRÉAL QC H3T 1A1 |   | 12  | DU PARC STE RC     | AV |",
                    "12 AV DU PARC STE NO 200   | MONTRÉAL QC H3T 1A1 |   | 12  | DU PARC STE NO 200 | AV |",
                    // After an ordinal and a type the street loses its type as well
                    "2200 12E AVENUE STE STH    | MONTRÉAL QC H1T 1A1 |   | 2200 | 12E AVENUE STE STH | |",
                    // A city written with no comma joins the street name
                    "123 RUE DU PARC STE ADELE  | QC J8B 1A1          |   | 123 | DU PARC STE ADELE  | RUE |"
                })
        @DisplayName("Known limit: after a French street name, STE and a word that is a suite or a city joins the name")
        void shouldStillReadSuiteOrCityAfterFrenchStreetNameAsSainte(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @Test
        @DisplayName("Known limit: a name line that starts with a building word and a number gives a unit")
        void shouldStillReadUnitFromNameThatStartsWithBuildingWord() {
            // Before #91 the parser returned unit 5 at 123. The name line gives "unit" 7 as any such line does beside
            // a clear street line, and a unit with a unit word is kept over the first number of a pair. Worse than
            // before #91; #99.
            var c = parser.parseAddress("JOHN SMITH\nBUILDING 7 MANAGEMENT INC\n5-123 MAIN ST" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("7");
            assertThat(c.streetNumber()).isEqualTo("5-123");
        }

        @Test
        @DisplayName("Known limit: when the later of two street lines has no unit, the earlier line's unit stays")
        void shouldStillKeepUnitOfEarlierStreetLineWhenLaterHasNone() {
            // As before #91
            var c = parser.parseAddress("JOHN SMITH\n100 KING ST W SUITE 500\n123 MAIN ST" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("500");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "100 KING ST W SUITE 500 / 5-123 MAIN ST  | 5 | 123   | MAIN",
                    "5-123 MAIN ST APT 7 / 9-100 KING ST W    | 9 | 100   | KING",
                    "5-123 MAIN ST / APT 9 / 7-100 KING ST W  | 9 | 7-100 | KING"
                })
        @DisplayName("Known limit: a unit on an earlier street line is not kept over the pair of a later street line")
        void shouldStillTakeUnitFromLaterStreetLine(String lines, String unit, String number, String name) {
            // As before #91: of two street lines the later is kept, with its unit. A unit line is still kept over
            // the later pair (the last row).
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A period after a two-letter direction: the street number is right, the rest is not split.
                    // Differs from the parser before #91, which gave unit 10123 at number 99.
                    "10123 - 99 ST NW.                       |      | 10123 | 99 ST NW.",
                    // After a numbered street written with a hyphen: a unit word, a hyphen and the value
                    "10123 - 99 ST NW UNIT - 5               | 10123 | 99   | ST NW UNIT - 5",
                    // A period after a two-letter direction, with a unit word in front. As before #91.
                    "SUITE 500 10123 - 99 ST NW.             | 500  | 10123 | 99 ST NW.",
                    // Two directions after a numbered avenue: the number is right, the rest is not split.
                    // Differs from the parser before #91, which gave unit 10123 at number 99.
                    "10123 - 99 AVE NW S                     |      | 10123 | 99 AVE NW",
                    "10123 - 112 AVE NW S                    |      | 10123 | 112 AVE NW",
                    // Outside Alberta and British Columbia a numbered avenue of 100 or more with a one-letter
                    // direction is taken for a lettered avenue
                    "10123 - 112 AVE N                       | 10123 | 112  | AVE N",
                    // The lexer drops "#", and a bare number after the direction is not a unit
                    "10123 - 99 ST NW #500                   | 10123 | 99   | ST NW 500",
                    // With a unit word, a pair that goes up is a range even before a numbered street whose type
                    // numbered streets rarely have. Differs from the parser before #91, which gave number 1 on 8 LANE.
                    "SUITE 7 1 - 8 LANE                      | 7    | 1-8   | LANE",
                    // With a unit word, a pair that goes down before a street named by a type word
                    "APT 7 123-5 PARK                        | 7    | 123   | 5"
                })
        @DisplayName("Known limit: units, floors and directions beside a hyphen pair that are not read")
        void shouldStillMissSomeUnitsAndDirectionsBesideHyphenPair(
                String lines, String unit, String number, String name) {
            // As before #91, except the rows marked
            var c = parser.parseAddress("JOHN SMITH\n" + lines + CITY_LINE).components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @Test
        @DisplayName("Known limit: a telephone line with a unit word turns a unit and number into a range")
        void shouldStillReadTelephoneLineAsUnitOverPair() {
            // An earlier version of #91 kept unit 5 at 123 here; the parser before #91 gave number 416. The parser
            // does not tell a telephone number from a unit, and a unit with a unit word is kept over the first number
            // of a pair.
            var c = parser.parseAddress("JOHN SMITH\n5-123 MAIN ST\nPH: 416-555-1234" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("PH416-555-1234");
            assertThat(c.streetNumber()).isEqualTo("5-123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("Known limit: a unit of several letters with text after it, above the street, goes to care-of")
        void shouldStillLoseUnitOfSeveralLettersWithTextAfterIt() {
            // Before #91 the parser returned unit PHA. A unit on a line of its own must be a number, a single letter,
            // a code with a digit or a listed word; "PH A" and "APT PHA 123 MAIN ST" do give PHA. Worse than before
            // #91; see issue #98.
            var c = parser.parseAddress("JOHN SMITH\nAPT PHA 2ND FLOOR\n123 MAIN ST" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.careOf()).isEqualTo("APT PHA 2ND FLOOR");
            assertThat(c.streetNumber()).isEqualTo("123");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "PH 7 SALON",
                    "UNIT 4 MEDIA INC",
                    "SUITE Y INC",
                    "13TH FLOOR CANNABIS",
                    "2ND FLOOR VIEW PRODUCTIONS INC"
                })
        @DisplayName("On the first line, above the street, a unit or a floor and then ordinary words are a name")
        void shouldReadBusinessNameThatStartsWithUnitWordAndNumber(String name) {
            var c = parser.parseAddress(name + "\n965 DES RIVIERES RTE\nLEVIS QC G6V 1A1")
                    .components();
            assertThat(c.addressee()).isEqualTo(name);
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo("965");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {"OFFICE 416 555 1234 | 416 | ''", "OFFICE (416) 555-1234 | '' | OFFICE ( 416 ) 555-1234"})
        @DisplayName("Known limit: a telephone number written with spaces or parentheses is not returned whole")
        void shouldStillSplitTelephoneNumberWrittenWithSpaces(String line, String unit, String careOf) {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + line + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.careOf()).isEqualTo(careOf);
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("A number ending in E is a street number in front of a street written without a type")
        void shouldReadNumberEndingInEBeforeStreetWithoutType() {
            var c = parser.parseAddress("24 HOUR PET CENTRE\nUNIT 4 20E KINGSWAY\nKITCHENER ON N2G 1B6")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.streetNumber()).isEqualTo("20E");
            assertThat(c.streetName()).isEqualTo("KINGSWAY");
        }

        @Test
        @DisplayName("A unit on the street line is kept over a joined unit on a line with other text")
        void shouldKeepStreetLineUnitOverJoinedUnitOnMixedLine() {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST APT 7\nAPT204 BUZZER 1234" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("7");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("A comma may stand between a joined unit and the street number")
        void shouldReadStreetNumberAfterJoinedUnitAndComma() {
            var c = parser.parseAddress("JOHN SMITH\nAPT204, 250 KING ST W" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("204");
            assertThat(c.streetNumber()).isEqualTo("250");
            assertThat(c.streetName()).isEqualTo("KING");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"PENTHOUSE FLOOR 30\nSUITE 200", "SUITE 200\nPENTHOUSE FLOOR 30"})
        @DisplayName("A penthouse word in front of a floor is a floor, and a suite on another line is kept over it")
        void shouldKeepSuiteOverPenthouseFloor(String unitLines) {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + unitLines + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("200");
            assertThat(c.streetNumber()).isEqualTo("123");
        }

        @Test
        @DisplayName("Known limit: a joined unit and a street without a number, under a business name that reads "
                + "like a street")
        void shouldStillSetAsideJoinedUnitLineUnderBusinessNameThatReadsLikeStreet() {
            // Before #91 the parser returned street QUEEN ST. Worse than before #91: the same shape as "APT394 FIRST
            // CANADIAN PLACE" under a real street line, which must be set aside.
            var c = parser.parseAddress("24 HOUR PET CENTRE\nAPT394 QUEEN ST\nKITCHENER ON N2G 1B6")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("394");
            assertThat(c.streetNumber()).isEqualTo("24");
            assertThat(c.streetName()).isEqualTo("HOUR PET");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {"APT 5 12E AVENUE 2 | 12E | AVENUE 2"})
        @DisplayName("Known limit: a unit and a numbered street with a number after its type replaces the street")
        void shouldStillReplaceStreetWithUnusualOrdinalLine(String line, String number, String name) {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + line + CITY_LINE)
                    .components();
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
        }

        @Test
        @DisplayName("Known limit: on a single line, a unit with text after it joins the municipality")
        void shouldStillPutUnitWithTextInMunicipalityOnSingleLine() {
            var c = parser.parseAddress("123 MAIN ST, APT204 BUZZER 1234, TORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.municipality()).isEqualTo("APT204 BUZZER 1234 TORONTO");
        }

        @Test
        @DisplayName("A long unit joined to its word is read between commas on a single line")
        void shouldReadLongJoinedUnitBetweenCommas() {
            var c = parser.parseAddress("123 MAIN ST, APT1234567, TORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("1234567");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.municipality()).isEqualTo("TORONTO");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "OFFICE 416-555-1234 | 416-555-1234",
                    "PH: 416-555-1234    | PH416-555-1234",
                    "APT 1234567         | 1234567",
                    "APT1234567          | 1234567",
                    "PH 416-555-1234     | PH416-555-1234",
                    "PH 4165551234       | PH4165551234",
                    "PH4165551234        | PH4165551234"
                })
        @DisplayName(
                "Known limit: a telephone number after a unit word is returned as the unit; the street is left alone")
        void shouldStillReadTelephoneNumberAfterUnitWordAsUnit(String line, String unit) {
            // The length of a value is not checked. Whatever follows the unit word on a unit line is the unit, and
            // the street line keeps its own fields, with a street type on it or not.
            for (String street : List.of("123 MAIN ST", "2200 KINGSWAY")) {
                var alone =
                        parser.parseAddress("JOHN SMITH\n" + street + CITY_LINE).components();
                var c = parser.parseAddress("JOHN SMITH\n" + street + "\n" + line + CITY_LINE)
                        .components();
                assertThat(c.unitNumber()).as(street).isEqualTo(unit);
                assertThat(c.streetNumber()).as(street).isEqualTo(street.substring(0, street.indexOf(' ')));
                assertThat(c.streetName()).as(street).isEqualTo(alone.streetName());
                assertThat(c.careOf()).as(street).isEmpty();
            }
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT A, TORONTO ON M5V 2Y7, CANADA             | TORONTO",
                    "APT A, TORONTO ON M5V 2Y7,                    | TORONTO",
                    "APT A, FLOOR 3 TORONTO ON M5V 2Y7, CANADA     | FLOOR 3 TORONTO",
                    "APT A, 123, RUE PRINCIPALE TORONTO ON M5V 2Y7 | RUE PRINCIPALE TORONTO"
                })
        @DisplayName("Known limit: words with no comma between them and the city join it; the unit is still read")
        void shouldKeepRegionWhenNoStreetFollowsLeadingUnitOnSingleLine(String address, String municipality) {
            var c = parser.parseAddress(address).components();
            assertThat(c.addressee()).isEmpty();
            assertThat(c.unitNumber()).isEqualTo("A");
            assertThat(c.municipality()).isEqualTo(municipality);
            assertThat(c.province()).isEqualTo("ON");
            assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
        }

        @Test
        @DisplayName("Beside a street written without a street type, a line with a unit and a word gives its unit")
        void shouldKeepStreetWrittenWithoutTypeBesideUnitAndWord() {
            var c = parser.parseAddress("JOHN SMITH\n2200 KINGSWAY\nAPT 3 BSMT\nVANCOUVER BC V5N 2T5")
                    .components();
            assertThat(c.streetNumber()).isEqualTo("2200");
            assertThat(c.streetName()).isEqualTo("KINGSWAY");
            assertThat(c.unitNumber()).isEqualTo("3");
        }

        @ParameterizedTest
        @ValueSource(strings = {"APP4", "APP 4B", "BUREAU 200"})
        @DisplayName("A unit line is kept over the first number of a numbered company name")
        void shouldKeepUnitLineOverNumberedCompanyName(String unitLine) {
            // "9123-4567" looks like unit 9123 at number 4567. The street line gives the real number and the unit
            // line the real unit, wherever the unit line sits. The company's numbers do not come back as a range.
            String unit = unitLine.replaceAll("^[A-Z]+ ?", "");
            for (String lines : List.of(
                    "9123-4567 QUÉBEC INC\n" + unitLine + "\n123 RUE PRINCIPALE",
                    "9123-4567 QUÉBEC INC\n123 RUE PRINCIPALE\n" + unitLine,
                    unitLine + "\n9123-4567 QUÉBEC INC\n123 RUE PRINCIPALE",
                    "9123-4567 QUÉBEC INC\n4567 RUE PRINCIPALE\n" + unitLine)) {
                var c = parser.parseAddress(lines + "\nMONTRÉAL QC H3B 1A1").components();
                assertThat(c.streetNumber()).as(lines).isEqualTo(lines.contains("\n4567 ") ? "4567" : "123");
                assertThat(c.streetName()).as(lines).isEqualTo("PRINCIPALE");
                assertThat(c.unitNumber()).as(lines).isEqualTo(unit);
            }
        }

        @Test
        @DisplayName("A numbered company's number is not a unit and a street number")
        void shouldReadNumberedCompanyAsName() {
            var c = parser.parseAddress("9123-4567 QUÉBEC INC\n123 RUE PRINCIPALE\nMONTRÉAL QC H3B 1A1")
                    .components();
            assertThat(c.addressee()).isEqualTo("9123-4567 QUÉBEC INC");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.unitNumber()).isEmpty();
        }

        @Test
        @DisplayName("A unit that is a letter and the region alone on one line")
        void shouldReadLetteredUnitAndRegionOnSingleLine() {
            var c = parser.parseAddress("APT A, TORONTO ON M5V 2Y7").components();
            assertThat(c.unitNumber()).isEqualTo("A");
            assertThat(c.municipality()).isEqualTo("TORONTO");
            assertThat(c.province()).isEqualTo("ON");
            assertThat(c.postalCode()).isEqualTo("M5V 2Y7");
        }

        @Test
        @DisplayName("A postal code on its own line does not make the municipality line a street line")
        void shouldNotCountRegionLineAsNumberedStreetLine() {
            // "100 MILE HOUSE BC" starts with a number but is the region line, so TOWER RD is the street
            var c = parser.parseAddress("JOHN SMITH\nTOWER RD\n100 MILE HOUSE BC\nV0K 2E0")
                    .components();
            assertThat(c.streetName()).isEqualTo("TOWER");
            assertThat(c.streetType()).isEqualTo("RD");
            assertThat(c.careOf()).isEmpty();
            assertThat(c.municipality()).isEqualTo("100 MILE HOUSE");

            // The same when the municipality's name ends in a word that is also a street type (an invented place)
            var park = parser.parseAddress("JOHN SMITH\nTOWER RD\n12 MILE PARK BC\nV0K 2E0")
                    .components();
            assertThat(park.streetName()).isEqualTo("TOWER");
            assertThat(park.streetType()).isEqualTo("RD");
            assertThat(park.careOf()).isEmpty();
            assertThat(park.municipality()).isEqualTo("12 MILE PARK");
        }

        @Test
        @DisplayName("A floor line with more after it is not a numbered street line")
        void shouldNotCountFloorLineAsNumberedStreetLine() {
            var c = parser.parseAddress("JOHN SMITH\nSTE CATHERINE\n4TH FLOOR EAST" + CITY_LINE)
                    .components();
            assertThat(c.careOf()).isNotEqualTo("STE CATHERINE");
        }

        @ParameterizedTest
        @ValueSource(strings = {"2ND FLOOR", "FLOOR 2"})
        @DisplayName("A floor line with no street line gives a unit and an incomplete address, rejected by strict mode")
        void shouldNotInventStreetFromFloorLineAlone(String floorLine) {
            String address = "JOHN SMITH\n" + floorLine + CITY_LINE;
            var c = parser.parseAddress(address).components();
            assertThat(c.unitNumber()).isEqualTo("2");
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.addressType()).isEqualTo(AddressType.INCOMPLETE);
            assertThat(parser.parseAddress(address, AddressParserService.ParsingStrategy.STRICT)
                            .successful())
                    .isFalse();
        }

        @Test
        @DisplayName("Known limit: #4 on its own line replaces the street number, because # is dropped before parsing")
        void shouldStillReadHashNumberAsStreetNumber() {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n#4" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo("4");
        }

        @Test
        @DisplayName("Known limit: a floor written in words is kept as care-of, not as a unit")
        void shouldKeepFloorInWordsAsCareOf() {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\nSECOND FLOOR" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.careOf()).isEqualTo("SECOND FLOOR");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
        }

        @Test
        @DisplayName("On a single line with commas, a name before the street is the addressee")
        void shouldReadNameFirstOnSingleLine() {
            for (String region : List.of("TORONTO ON M5V 2Y7", "TORONTO ON")) {
                var c = parser.parseAddress("JOHN SMITH, 123 MAIN ST, " + region)
                        .components();
                assertThat(c.addressee()).isEqualTo("JOHN SMITH");
                assertThat(c.streetNumber()).isEqualTo("123");
                assertThat(c.streetName()).isEqualTo("MAIN");
                assertThat(c.municipality()).isEqualTo("TORONTO");
                assertThat(c.province()).isEqualTo("ON");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Streets from the register, written with no street number on the line
                    "STE ANNE RD                 | WINNIPEG MB R2M 4Z2      |    |      | STE ANNE        | RD   |",
                    "STE. ANNE RD                | WINNIPEG MB R2M 4Z2      |    |      | STE. ANNE       | RD   |",
                    "TOWER HILL RD               | RICHMOND HILL ON L4E 0K6 |    |      | TOWER HILL      | RD   |",
                    "BUR OAK AVE                 | MARKHAM ON L6C 0A2       |    |      | BUR OAK         | AVE  |",
                    "BUILDING SUPPLY RD          | TORONTO ON M5V 2Y7       |    |      | BUILDING SUPPLY | RD   |",
                    // The unit word is the whole name
                    "TOWER RD                    | HALIFAX NS B3H 2Y3       |    |      | TOWER           | RD   |",
                    "OFFICE ST                   | TORONTO ON M5V 2Y7       |    |      | OFFICE          | ST   |",
                    "PORTE RD                    | TORONTO ON M5V 2Y7       |    |      | PORTE           | RD   |",
                    "APARTMENT AVE               | TORONTO ON M5V 2Y7       |    |      | APARTMENT       | AVE  |",
                    "UNIT ST                     | TORONTO ON M5V 2Y7       |    |      | UNIT            | ST   |",
                    // A direction after the type, and a street with no type
                    "TOWER ST N                  | TORONTO ON M5V 2Y7       |    |      | TOWER           | ST   | N",
                    "STE CATHERINE ST W          | TORONTO ON M5V 2Y7       |    |      | STE CATHERINE   | ST   | W",
                    "STE ANNE                    | TORONTO ON M5V 2Y7       |    |      | STE ANNE        |      |",
                    // The street number, or a unit and a street number, on the line above
                    "1001 / BUR OAK AVE          | MARKHAM ON L6C 0A2       |    | 1001 | BUR OAK         | AVE  |",
                    "5-123 / TOWER HILL RD       | RICHMOND HILL ON L4E 0K6 | 5  | 123  | TOWER HILL      | RD   |",
                    // A unit line above or below
                    "STE MARIE RD / APT 4        | TORONTO ON M5V 2Y7       | 4  |      | STE MARIE       | RD   |",
                    "APT 4 / STE CATHERINE ST W  | TORONTO ON M5V 2Y7       | 4  |      | STE CATHERINE   | ST   | W",
                    // A floor line starts with a number but is not a street line
                    "TOWER RD / 2ND FLOOR        | TORONTO ON M5V 2Y7       | 2  |      | TOWER           | RD   |",
                    // A unit after the street
                    "TOWER RD SUITE 9            | TORONTO ON M5V 2Y7       | 9  |      | TOWER           | RD   |",
                    "STE ANNE RD UNIT 4          | WINNIPEG MB R2M 4Z2      | 4  |      | STE ANNE        | RD   |",
                    // The rule is the same for a unit word that starts no register street
                    "PH MAIN ST                  | TORONTO ON M5V 2Y7       |    |      | PH MAIN         | ST   |",
                    "TOWER MAIN ST               | TORONTO ON M5V 2Y7       |    |      | TOWER MAIN      | ST   |"
                })
        @DisplayName("A unit word with no value and no street number after it is the first word of the street's name")
        void shouldKeepUnitWordThatStartsStreetName(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A word that is a unit's value after an apartment, suite or unit word
                    "APT MAIN ST     | MAIN  | ST",
                    "APT. MAIN ST    | MAIN  | ST",
                    "UNIT FRONT ST   | FRONT | ST",
                    // Another unit word
                    "OFFICE TOWER    | TOWER |",
                    // A comma or a hyphen
                    "STE, ANNE RD    | ANNE  | RD",
                    "APT - QUEEN ST  | QUEEN | ST"
                })
        @DisplayName("A unit word followed by a value it can have, a unit word or punctuation stays out of the name")
        void shouldLeaveUnitWordOutOfStreetNameBeforeValueOrUnitWord(String line, String name, String type) {
            assertStreetFields(line, "TORONTO ON M5V 2Y7", null, null, name, type, null);
        }

        @Test
        @DisplayName("A word between the unit word and the street number is the unit, and the unit word is not part "
                + "of the street name")
        void shouldLeaveUnitWordOutOfStreetNameWhenWordUnitAndStreetNumberFollow() {
            assertStreetFields("BLDG EAST 123 MAIN ST", "TORONTO ON M5V 2Y7", "EAST", "123", "MAIN", "ST", null);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {"APT B QUEEN ST | B QUEEN", "TOWER B MAIN ST | B MAIN", "SUITE BSMT QUEEN ST | BSMT QUEEN"})
        @DisplayName("Known limit: a unit word, its value and a street with no number gives no unit; the value joins "
                + "the street name")
        void shouldStillPutUnitValueInNameOfStreetWithNoNumber(String line, String name) {
            assertStreetFields(line, "TORONTO ON M5V 2Y7", null, null, name, "ST", null);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "APT GAS BAR 115 MARQUIS DR W  | SASKATOON SK S7R 1C4 | APT GAS BAR 115 MARQUIS  | DR | W",
                    "APT ACC BLDG 3022 LOUISE ST   | SASKATOON SK S7J 3L8 | APT ACC BLDG 3022 LOUISE | ST |"
                })
        @DisplayName("Known limit: a unit of several words before the street number is not read, and the line up to "
                + "the street type is the street name")
        void shouldStillReadUnitOfSeveralWordsBeforeStreetNumberAsStreetName(
                String line, String region, String name, String type, String direction) {
            assertStreetFields(line, region, null, null, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"BUREAU RUE PRINCIPALE", "APP RUE PRINCIPALE"})
        @DisplayName("Known limit: a unit word with no value before a French street with no number joins the street "
                + "name, and the street has no type")
        void shouldStillJoinUnitWordToFrenchStreetWithNoNumber(String line) {
            assertStreetFields(line, "MONTRÉAL QC H3B 1A1", null, null, line, null, null);
        }

        @ParameterizedTest(name = "{0} above {1}")
        @CsvSource(
                delimiter = '|',
                value = {"DEPARTMENT OF JUSTICE | PO BOX 123", "OFFICE DEPOT | PO BOX 123", "TOWER RECORDS | RR 2"})
        @DisplayName("Beside a box or a rural route, words that start with a unit word and are no street are a name")
        void shouldReadNameThatStartsWithUnitWordBesideBox(String name, String deliveryLine) {
            assertStreetFields(name + " / " + deliveryLine, "OTTAWA ON K1A 0H8", null, null, null, null, null);
            var c = parser.parseAddress(name + "\n" + deliveryLine + "\nOTTAWA ON K1A 0H8")
                    .components();
            assertThat(c.addressee()).isEqualTo(name);
        }

        @Test
        @DisplayName("A street line that starts with a unit word is read even when another line starts with a number")
        void shouldReadUnitWordStreetLineBesideAnotherNumberedLine() {
            // "3M CANADA" starts with a number, so it counts as a numbered line; the real street line follows
            var c = parser.parseAddress("3M CANADA\nSUITE 200 300 TARTAN DR\nLONDON ON N5V 4M9")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("200");
            assertThat(c.streetNumber()).isEqualTo("300");
            assertThat(c.streetName()).isEqualTo("TARTAN");
            assertThat(c.streetType()).isEqualTo("DR");
        }

        @ParameterizedTest
        @ValueSource(strings = {"4TH LINE", "2ND AVE", "5E RANG"})
        @DisplayName("An ordinal before a word other than a floor word is not a unit line")
        void shouldNotTakeOrdinalStreetAsFloor(String line) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + "\nORO-MEDONTE ON L0L 2E0")
                    .components();
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo(line.substring(0, line.indexOf(' ')));
        }

        @Test
        @DisplayName("A street line that starts with a unit word is still a street line")
        void shouldKeepReadingStreetLineThatStartsWithUnitWord() {
            // Another line starts with a number here ("2ND FLOOR"), but it is a floor, not the street
            var c = parser.parseAddress("JOHN SMITH\nAPT 394 QUEEN ST\n2ND FLOOR" + CITY_LINE)
                    .components();
            assertThat(c.streetNumber()).isEqualTo("394");
            assertThat(c.streetName()).isEqualTo("QUEEN");
            assertThat(c.streetType()).isEqualTo("ST");
            assertThat(c.unitNumber()).isEqualTo("2");
        }

        @Test
        @DisplayName("Known limit: a street number written after a unit word, above a street with no number")
        void shouldReadNumberAboveNumberlessStreetAsUnit() {
            // On one line ("APT 394 QUEEN ST") 394 is the street number. Split over two lines it is read as a unit.
            var c = parser.parseAddress("JOHN SMITH\nAPT 394\nQUEEN ST" + CITY_LINE)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("394");
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.streetName()).isEqualTo("QUEEN");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // After the street, a unit followed by text that a unit-only line cannot hold takes all of it
                    "123 MAIN ST APT 4 BUZZER 12        | TORONTO ON M5V 2Y7  | 4 BUZZER 12 | 123 | MAIN | ST |",
                    "123 MAIN ST APT PHA 2ND FLOOR      | TORONTO ON M5V 2Y7  | PHA 2ND FLOOR | 123 | MAIN | ST |",
                    // A unit joined to its word drops the text
                    "123 MAIN ST APT5 BUZZER 12         | TORONTO ON M5V 2Y7  | 5  | 123 | MAIN | ST |",
                    // After a street with no type, or with its type first, such a unit is not found. Nor is a unit
                    // of several letters, or a penthouse word before a value that starts with PH
                    "123 BROADWAY APT 4 BUZZER 12       | TORONTO ON M5V 2Y7  |    | 123 | BROADWAY APT 4 BUZZER 12 | |",
                    "123 RUE PRINCIPALE APP 4 SONNETTE 12 | MONTRÉAL QC H3B 1A1 |  | 123 | PRINCIPALE APP 4 SONNETTE 12 | RUE |",
                    "123 BROADWAY APT PHA               | TORONTO ON M5V 2Y7  |    | 123 | BROADWAY APT PHA | |",
                    "2200 KINGSWAY PENTHOUSE PH2        | TORONTO ON M5V 2Y7  |    | 2200 | KINGSWAY PENTHOUSE PH2 | |",
                    // A second unit after the text is taken, and the first stays in the street name
                    "2200 KINGSWAY APT 4 BUZZER 12 SUITE 9 | TORONTO ON M5V 2Y7 | 9 | 2200 | KINGSWAY APT 4 BUZZER 12 | |",
                    // Nor is it found when the line starts with a unit, which is kept
                    "APT 5 123 MAIN ST SUITE 9 BUZZER 12 | TORONTO ON M5V 2Y7 | 5  | 123 | MAIN ST SUITE 9 BUZZER 12 | |",
                    // A direction in full after the unit, after a street with no type
                    "11580 HIGHWAY 7 UNIT 4 NORTH       | TORONTO ON M5V 2Y7  |    | 11580 | HIGHWAY 7 UNIT 4 | | NORTH",
                    // Words between the street and the unit stay in the street name, which loses its type
                    "123 MAIN ST REAR APT 4             | TORONTO ON M5V 2Y7  | 4  | 123 | MAIN ST REAR | |",
                    "123 MAIN ST 2ND FLOOR W            | TORONTO ON M5V 2Y7  | W  | 123 | MAIN ST 2ND | |",
                    // A street that does not end with its type and whose last word is a unit word loses that word
                    // when a value follows it: a direction letter or a number
                    "123 CLOCK TOWER N                  | TORONTO ON M5V 2Y7  | N  | 123 | CLOCK | |",
                    "123 CLOCK TOWER 2                  | TORONTO ON M5V 2Y7  | 2  | 123 | CLOCK | |",
                    "123 RUE DU VIEUX BUREAU O          | MONTRÉAL QC H3B 1A1 | O  | 123 | DU VIEUX | RUE |",
                    // The same when an English street named by a unit word is written type first
                    "123 ST TOWER N                     | TORONTO ON M5V 2Y7  | N  | 123 | ST | |",
                    // TOWER, OFFICE, PORTE, BUREAU or BUILDING with no value, in front of a unit, joins a street
                    // name that does not end with its type, a direction, a number, a comma or a hyphen
                    "123 RUE SAINT-DENIS PORTE APP 4    | MONTRÉAL QC H3B 1A1 | 4  | 123 | SAINT-DENIS PORTE | RUE |",
                    "2200 KINGSWAY TOWER SUITE 9        | TORONTO ON M5V 2Y7  | 9  | 2200 | KINGSWAY TOWER | |",
                    // A floor word with no number, after a street that ends in a number, takes that number
                    "11580 HIGHWAY 7 FLOOR              | TORONTO ON M5V 2Y7  | 7  | 11580 | HIGHWAY | |",
                    // A street that is only a type word, with a unit after it
                    "123 AVENUE APT 4                   | TORONTO ON M5V 2Y7  |    | 123 | APT 4 | AVENUE |",
                    "123 AVENUE - APT 4                 | TORONTO ON M5V 2Y7  |    | 123 | - APT 4 | AVENUE |",
                    // Of two street lines that each have a unit after the street, the earlier line's unit stays
                    "100 KING ST W SUITE 500 / 88 QUEEN ST E APT 4 | TORONTO ON M5V 2Y7 | 500 | 88 | QUEEN | ST | E",
                    // Two unit words and a letter at the start of a street line give no unit and no street number
                    "UNIT PH A 123 MAIN ST              | TORONTO ON M5V 2Y7  |    |     | PH A 123 MAIN | ST |",
                    // On a line of its own, several unit words before a penthouse number are all passed over
                    "123 MAIN ST / UNIT APT PH 4        | TORONTO ON M5V 2Y7  | PH4 | 123 | MAIN | ST |",
                    // A telephone line with no unit word is read as a pair
                    "123 MAIN ST / 555-1234             | TORONTO ON M5V 2Y7  | 555 | 1234 | MAIN | ST |",
                    // A pair with letters is not read as a pair
                    "1236A-1238A QUEEN ST               | TORONTO ON M5V 2Y7  |    | 1236A | 1238A QUEEN | ST |",
                    // A street named AVENUE, LINE or STREET and written without its type (Avenue Rd) is taken
                    // for a numbered street
                    "5-123 AVENUE                       | TORONTO ON M5R 2E3  |    | 5   | 123 | AVENUE |",
                    "5-123 LINE                         | TORONTO ON M5R 2E3  |    | 5   | 123 | LINE |",
                    "5-123 STREET                       | TORONTO ON M5R 2E3  |    | 5   | 123 | STREET |",
                    // An English street named by a direction and written type first (East St) is taken for a
                    // numbered street
                    "5-123 ST EAST                      | TORONTO ON M5V 2Y7  |    | 5   | 123 | ST | EAST",
                    // A numbered street whose type is LOOP written in full stays unit and street number
                    "123 - 2 LOOP                       | TORONTO ON M5V 2Y7  | 123 | 2  | LOOP | |",
                    // One direction written as two letters with a space keeps its first letter in the street name
                    "10123 - 99 AVE N W                 | EDMONTON AB T5J 0N3 |    | 10123 | 99 AVE N | | W",
                    // After a numbered street written with a hyphen, text after the unit's value stays in the unit
                    "10123 - 99 ST NW UNIT 4 MAIN FLOOR | EDMONTON AB T5J 0N3 | 4 MAIN FLOOR | 10123 | 99 | ST | NW",
                    // A street whose name is a unit word and a number is taken for a numbered street with a unit
                    "5-123 AVENUE BUREAU 4              | MONTRÉAL QC H3B 1A1 | 4  | 5   | 123 | AVENUE |"
                })
        @DisplayName("Known limit: the examples in docs/units-and-hyphen-pairs.md that no other test reads")
        void shouldStillReadDocumentedLimitExamplesAsDescribed(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A unit of several letters is read in front of the street number
                    "APT PHA 123 MAIN ST       | TORONTO ON M5V 2Y7    | PHA | 123  | MAIN | ST |",
                    // Two unit words at the start of a street line, when the unit is itself a unit word and the
                    // street name starts with a number
                    "APT APT 14 15E AV         | TORONTO ON M5V 2Y7    | APT | 14   | 15E | AV |"
                })
        @DisplayName("The examples given beside the known limits in docs/units-and-hyphen-pairs.md that read correctly")
        void shouldReadExamplesGivenBesideKnownLimits(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A telephone or buzzer line after the region line is taken for the region line (issue #94)
                    "JOHN SMITH / 123 MAIN ST / TORONTO ON M5V 2Y7 / 416-555-1234 |   | 123 | MAIN | 416 - 555 - 1234 |",
                    "JOHN SMITH / 123 MAIN ST / TORONTO ON M5V 2Y7 / BUZZER 1234  |   | 123 | MAIN | BUZZER 1234 |",
                    // On a single line, a unit with text after it joins the municipality
                    "123 MAIN ST, APT204 BUZZER 1234, TORONTO ON |   | 123 | MAIN | APT204 BUZZER 1234 TORONTO | ON",
                    // On a single line, a name after a leading unit joins the municipality
                    "2ND FLOOR, ACME WIDGETS, TORONTO ON | 2 |     |      | ACME WIDGETS TORONTO | ON"
                })
        @DisplayName(
                "Known limit: the examples in docs/units-and-hyphen-pairs.md where text ends up in the municipality")
        void shouldStillPutTextInMunicipalityAsDescribed(
                String lines, String unit, String number, String name, String municipality, String province) {
            var c = parser.parseAddress(lines.replace(" / ", "\n")).components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
            assertThat(c.streetName()).isEqualTo(name == null ? "" : name);
            assertThat(c.municipality()).isEqualTo(municipality);
            assertThat(c.province()).isEqualTo(province == null ? "" : province);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // The later line is a street number and a numbered street
                    "5-123 MAIN ST / 10123 - 99 ST NW / APT 4 | TORONTO ON M5V 2Y7 | 4 | 10123 | 99 | ST | NW",
                    "5-123 MAIN ST / 123 - 8 LANE UNIT 5      | TORONTO ON M5V 2Y7 | 5 | 123 | 8 | LANE |",
                    // The later line gives its street number straight after a unit word
                    "5-123 MAIN / APT 394 QUEEN ST / APT 4     | TORONTO ON M5V 2Y7 | 4 | 394 | QUEEN | ST |"
                })
        @DisplayName("A later line's street number ends an earlier line's pair: a unit word does not bring its first"
                + " number back")
        void shouldForgetEarlierPairWhenLaterLineGivesStreetNumber(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A street with no type, or with a number after its type (issue #117)
                    "11580 HIGHWAY 7 SUITE 9        | TORONTO ON M5V 2Y7  | 9    | 11580 | HIGHWAY 7      |        |",
                    "11580 HIGHWAY 7 APT5           | TORONTO ON M5V 2Y7  | 5    | 11580 | HIGHWAY 7      |        |",
                    "11580 HIGHWAY 7, SUITE 9       | TORONTO ON M5V 2Y7  | 9    | 11580 | HIGHWAY 7      |        |",
                    "11580 HIGHWAY 7 - SUITE 9      | TORONTO ON M5V 2Y7  | 9    | 11580 | HIGHWAY 7      |        |",
                    "2200 KINGSWAY APT 4            | TORONTO ON M5V 2Y7  | 4    | 2200  | KINGSWAY       |        |",
                    "123 BROADWAY UNIT 3            | TORONTO ON M5V 2Y7  | 3    | 123   | BROADWAY       |        |",
                    "123 BROADWAY APT BSMT          | TORONTO ON M5V 2Y7  | BSMT | 123   | BROADWAY       |        |",
                    "3255 BROADWAY E UNIT 91        | TORONTO ON M5V 2Y7  | 91   | 3255  | BROADWAY       |        | E",
                    "4665 PICCADILLY NORTH UNIT 9   | TORONTO ON M5V 2Y7  | 9    | 4665  | PICCADILLY     |        | NORTH",
                    "56501 RANGE ROAD 140 UNIT 53   | TORONTO ON M5V 2Y7  | 53   | 56501 | RANGE ROAD 140 |        |",
                    "1839 COUNTY RD 35 APT 607      | TORONTO ON M5V 2Y7  | 607  | 1839  | COUNTY RD 35   |        |",
                    "70 SCUGOG LINE 6 UNIT 2338     | TORONTO ON M5V 2Y7  | 2338 | 70    | SCUGOG LINE 6  |        |",
                    // A lettered avenue keeps its letter and its direction
                    "238 AVENUE K N UNIT 62         | SASKATOON SK S7L 2M3 | 62  | 238   | AVENUE K       | AVENUE | N",
                    "123 AVENUE N APT 3             | SASKATOON SK S7L 2M3 | 3   | 123   | AVENUE N       | AVENUE |",
                    // A French street that puts the type first (issue #100)
                    "123 RUE PRINCIPALE APP 4       | MONTRÉAL QC H3B 1A1 | 4    | 123   | PRINCIPALE     | RUE    |",
                    "123 RUE PRINCIPALE PH 12       | MONTRÉAL QC H3B 1A1 | PH12 | 123   | PRINCIPALE     | RUE    |",
                    "4735E RUE PRINCIPALE APP 5     | MONTRÉAL QC H3B 1A1 | 5    | 4735E | PRINCIPALE     | RUE    |",
                    "123 RUE DE LA PLACE APP 4      | MONTRÉAL QC H3B 1A1 | 4    | 123   | DE LA PLACE    | RUE    |",
                    "100 RUE KING O BUREAU 500      | MONTRÉAL QC H3B 1A1 | 500  | 100   | KING           | RUE    | O",
                    "100 RUE KING O, BUREAU 500     | MONTRÉAL QC H3B 1A1 | 500  | 100   | KING           | RUE    | O",
                    // The unit's value is a letter that is also a direction
                    "123 MAIN ST APT E              | TORONTO ON M5V 2Y7  | E    | 123   | MAIN           | ST     |",
                    "123 KING ST E APT W            | TORONTO ON M5V 2Y7  | W    | 123   | KING           | ST     | E",
                    "123 MAIN ST BLDG E             | TORONTO ON M5V 2Y7  | E    | 123   | MAIN           | ST     |",
                    // A floor written as an ordinal
                    "123 QUEEN ST W 2ND FLOOR       | TORONTO ON M5V 2Y7  | 2    | 123   | QUEEN          | ST     | W",
                    "100 RUE KING O 2E ÉTAGE        | MONTRÉAL QC H3B 1A1 | 2    | 100   | KING           | RUE    | O",
                    // A direction in front of the street: COTE is the type and STE CATHERINE the name, and STE is
                    // not taken for a suite left in the street
                    "2200 E COTE STE CATHERINE PH 4 | CALGARY AB T2P 1A1  | PH4  | 2200  | STE CATHERINE  | COTE   | E",
                    // A street that ends with its type
                    "123 MAIN ST SUITE 9           | TORONTO ON M5V 2Y7  | 9    | 123   | MAIN           | ST     |",
                    "123 MAIN ST APT B              | TORONTO ON M5V 2Y7  | B    | 123   | MAIN           | ST     |",
                    "123 MAIN ST APT B.             | TORONTO ON M5V 2Y7  | B    | 123   | MAIN           | ST     |"
                })
        @DisplayName(
                "A unit after the street is read as a unit line, whatever the street's type or where it is written")
        void shouldReadUnitAfterStreetAsUnitLine(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "11580 HIGHWAY 7           | TORONTO ON M5V 2Y7",
                    "2200 KINGSWAY             | TORONTO ON M5V 2Y7",
                    "3255 BROADWAY E           | VANCOUVER BC V5M 1Z9",
                    "4665 PICCADILLY NORTH     | WEST VANCOUVER BC V7W 1E3",
                    "56501 RANGE ROAD 140      | YELLOWHEAD COUNTY AB T7E 3Z7",
                    "1839 COUNTY RD 35         | TORONTO ON M5V 2Y7",
                    "70 SCUGOG LINE 6          | PORT PERRY ON L9L 1B2",
                    "238 AVENUE K N            | SASKATOON SK S7L 2M3",
                    "1880 E KENT AVE SOUTH     | VANCOUVER BC V5P 2S7",
                    "52 PROMENADE RICHELIEU    | WELLAND ON L3B 6C4",
                    "123 MAIN ST               | TORONTO ON M5V 2Y7",
                    "123 MAIN ST W             | TORONTO ON M5V 2Y7",
                    "10123 99 ST NW            | EDMONTON AB T5J 0N3",
                    "123 RUE PRINCIPALE        | MONTRÉAL QC H3B 1A1",
                    "1200 RUE SHERBROOKE O     | MONTRÉAL QC H3B 1A1",
                    "100 RUE STE CATHERINE O   | MONTRÉAL QC H3B 1A1",
                    "3755 CH DE LA COTE STE CATHERINE | MONTRÉAL QC H3T 1A1",
                    "123 1RE AVENUE            | QUÉBEC QC G1L 3K9",
                    "123 GRANDE ALLÉE E        | QUÉBEC QC G1R 2J5"
                })
        @DisplayName("A unit after the street leaves the street as it is read with no unit")
        void shouldLeaveStreetAsReadWithoutUnit(String street, String region) {
            var alone =
                    parser.parseAddress("JOHN SMITH\n" + street + "\n" + region).components();
            String[][] units = {
                {"APT 4", "4"}, {"SUITE 9", "9"}, {"UNIT 12B", "12B"}, {"APT E", "E"}, {"APT5", "5"},
                {"APP 4", "4"}, {"BUREAU 300", "300"}, {"PH 2", "PH2"}, {"2ND FLOOR", "2"}, {"FLOOR 2 SUITE 9", "9"},
                {", APT 4", "4"}
            };
            for (String[] unit : units) {
                String line = unit[0].startsWith(",") ? street + unit[0] : street + " " + unit[0];
                var c = parser.parseAddress("JOHN SMITH\n" + line + "\n" + region)
                        .components();
                assertThat(c.unitNumber()).as(line).isEqualTo(unit[1]);
                assertThat(c.streetNumber()).as(line).isEqualTo(alone.streetNumber());
                assertThat(c.streetName()).as(line).isEqualTo(alone.streetName());
                assertThat(c.streetType()).as(line).isEqualTo(alone.streetType());
                assertThat(c.streetDirection()).as(line).isEqualTo(alone.streetDirection());
                assertThat(c.municipality()).as(line).isEqualTo(alone.municipality());
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // An apartment, suite or unit is kept over a floor or building, whichever comes first
                    "123 QUEEN ST W FLOOR 2 SUITE 9         | TORONTO ON M5V 2Y7 | 9   | 123       | QUEEN | ST | W",
                    "123 QUEEN ST W SUITE 9 FLOOR 2         | TORONTO ON M5V 2Y7 | 9   | 123       | QUEEN | ST | W",
                    "1236-1238 QUEEN ST W, FLOOR 2, SUITE 9 | TORONTO ON M5V 2Y7 | 9   | 1236-1238 | QUEEN | ST | W",
                    "100 KING ST W SUITE 500 2ND FLOOR      | TORONTO ON M5V 2Y7 | 500 | 100       | KING  | ST | W",
                    "123 MAIN ST APT 4 2ND FLOOR            | TORONTO ON M5V 2Y7 | 4   | 123       | MAIN  | ST |",
                    // Of two of the same kind the first is kept
                    "123 MAIN ST STE 5 SUITE 1203           | TORONTO ON M5V 2Y7 | 5   | 123       | MAIN  | ST |",
                    // Any number of unit words in front of the last only introduce it
                    "123 MAIN ST UNIT APT PH 4              | TORONTO ON M5V 2Y7 | PH4 | 123       | MAIN  | ST |",
                    "123 MAIN ST UNIT SUITE FLOOR 2         | TORONTO ON M5V 2Y7 | 2   | 123       | MAIN  | ST |",
                    // A unit as long as any that is written, well within the 16 words and marks that are tried
                    "123 MAIN ST PENTHOUSE SUITE 4, FLOOR 30, TOWER B, BLDG 2 | TORONTO ON M5V 2Y7 | PH4 | 123 | MAIN | ST |",
                    "2200 KINGSWAY PENTHOUSE SUITE 4, FLOOR 30, TOWER B, BLDG 2 | TORONTO ON M5V 2Y7 | PH4 | 2200 | KINGSWAY | |",
                    // After a street that ends with its type, a unit of which only the last part is a unit-only
                    // line is left to the search after the street type, so its unit word does not stay in the
                    // street name
                    "123 MAIN ST PENTHOUSE PH2              | TORONTO ON M5V 2Y7 | PH2 | 123       | MAIN  | ST |",
                    "123 MAIN ST PH PH2                     | TORONTO ON M5V 2Y7 | PH2 | 123       | MAIN  | ST |",
                    "2875 PANDORA ST, PENTHOUSE PH2         | TORONTO ON M5V 2Y7 | PH2 | 2875      | PANDORA | ST |",
                    // The same with a unit joined to its word after the street type, and a hyphen before the
                    // second unit
                    "123 MAIN ST APT5 - SUITE 3400          | TORONTO ON M5V 2Y7 | 5   | 123       | MAIN  | ST |",
                    // The same when a character that is part of no word stands between the two unit words
                    "123 MAIN ST STE ) APT4                 | TORONTO ON M5V 2Y7 | APT4 | 123      | MAIN  | ST |"
                })
        @DisplayName("Several units after the street are read as on a unit line")
        void shouldReadSeveralUnitsAfterStreet(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // The register has RUE BUREAU, AV BUREAU, CH BUREAU, RUE TOWER and RUE DE LA PORTE
                    "123 RUE BUREAU APP 4        | MONTRÉAL QC H3B 1A1 | 4 | 123 | BUREAU      | RUE |",
                    "123 AV BUREAU APP 4         | MONTRÉAL QC H3B 1A1 | 4 | 123 | BUREAU      | AV  |",
                    "123 CH BUREAU APP 4         | MONTRÉAL QC H3B 1A1 | 4 | 123 | BUREAU      | CH  |",
                    "123 RUE TOWER APP 4         | MONTRÉAL QC H3B 1A1 | 4 | 123 | TOWER       | RUE |",
                    "123 RUE DE LA PORTE APP 4   | MONTRÉAL QC H3B 1A1 | 4 | 123 | DE LA PORTE | RUE |",
                    "123 RUE DU BUREAU APP 4     | MONTRÉAL QC H3B 1A1 | 4 | 123 | DU BUREAU   | RUE |",
                    "123 CH DU BUREAU DE POSTE APP 4 | MONTRÉAL QC H3B 1A1 | 4 | 123 | DU BUREAU DE POSTE | CH |",
                    // Whatever the unit after it: joined to its word, after a comma or a hyphen, a floor
                    "123 RUE BUREAU APP5         | MONTRÉAL QC H3B 1A1 | 5 | 123 | BUREAU      | RUE |",
                    "123 RUE BUREAU, APP 4       | MONTRÉAL QC H3B 1A1 | 4 | 123 | BUREAU      | RUE |",
                    "123 RUE BUREAU - APP 4      | MONTRÉAL QC H3B 1A1 | 4 | 123 | BUREAU      | RUE |",
                    "123 RUE BUREAU 2E ÉTAGE     | MONTRÉAL QC H3B 1A1 | 2 | 123 | BUREAU      | RUE |",
                    "123 RUE DE LA PORTE APP5    | MONTRÉAL QC H3B 1A1 | 5 | 123 | DE LA PORTE | RUE |",
                    // The same streets with no unit after them
                    "123 RUE BUREAU              | MONTRÉAL QC H3B 1A1 |   | 123 | BUREAU      | RUE |",
                    "123 RUE DE LA PORTE         | MONTRÉAL QC H3B 1A1 |   | 123 | DE LA PORTE | RUE |",
                    // A direction letter after such a name is the street's direction, with a unit after it or not
                    "123 RUE BUREAU O            | MONTRÉAL QC H3B 1A1 |   | 123 | BUREAU      | RUE | O",
                    "123 RUE DE LA PORTE E       | MONTRÉAL QC H3B 1A1 |   | 123 | DE LA PORTE | RUE | E",
                    "123 RUE DE LA PORTE E APP 4 | MONTRÉAL QC H3B 1A1 | 4 | 123 | DE LA PORTE | RUE | E",
                    // A unit word with no value of its own is the last word of the name when the street's type
                    // does not come before it. The register has CH POIRIER OFFICE in New Brunswick
                    "123 CH POIRIER OFFICE APP 4 | MONCTON NB E1A 1A1  | 4 | 123 | POIRIER OFFICE | CH |",
                    "123 RUE DU VIEUX BUREAU APP 4 | MONTRÉAL QC H3B 1A1 | 4 | 123 | DU VIEUX BUREAU | RUE |",
                    "123 CLOCK TOWER APT 4       | TORONTO ON M5V 2Y7  | 4 | 123 | CLOCK TOWER |     |",
                    "123 OLD POST OFFICE, APT 4  | TORONTO ON M5V 2Y7  | 4 | 123 | OLD POST OFFICE |  |",
                    "123 OLD POST OFFICE - APT 4 | TORONTO ON M5V 2Y7  | 4 | 123 | OLD POST OFFICE |  |",
                    "123 OLD POST OFFICE APT4    | TORONTO ON M5V 2Y7  | 4 | 123 | OLD POST OFFICE |  |",
                    // After the street's type the word belongs to the unit
                    "123 MAIN ST OFFICE SUITE 4  | TORONTO ON M5V 2Y7  | 4 | 123 | MAIN        | ST  |",
                    "123 MAIN ST - OFFICE SUITE 4 | TORONTO ON M5V 2Y7 | 4 | 123 | MAIN        | ST  |",
                    "123 MAIN ST W TOWER SUITE 4 | TORONTO ON M5V 2Y7  | 4 | 123 | MAIN        | ST  | W",
                    // So it does after a direction, after a number, and after a comma or a hyphen
                    "4755 RUE SHERBROOKE E BUREAU APP 22 | MONTRÉAL QC H3B 1A1 | 22 | 4755 | SHERBROOKE | RUE | E",
                    "11580 HIGHWAY 7 BUILDING UNIT 4 | TORONTO ON M5V 2Y7 | 4 | 11580 | HIGHWAY 7 |    |",
                    "2200 RUE DUPONT, BUILDING RM 12 | MONTRÉAL QC H3B 1A1 | 12 | 2200 | DUPONT | RUE |",
                    "2200 RUE DUPONT - BUILDING RM 12 | MONTRÉAL QC H3B 1A1 | 12 | 2200 | DUPONT | RUE |",
                    // Only TOWER, OFFICE, PORTE, BUREAU and BUILDING end a name: not a floor or room word, an
                    // abbreviation, or an apartment, suite, unit or penthouse word
                    "1 PLACE VILLE MARIE FLOOR BUREAU 12 | MONTRÉAL QC H3B 1A1 | 12 | 1 | VILLE MARIE | PLACE |",
                    "2200 KINGSWAY BLDG APT 4B   | TORONTO ON M5V 2Y7  | 4B | 2200 | KINGSWAY   |     |",
                    "2200 KINGSWAY RM SUITE 4    | TORONTO ON M5V 2Y7  | 4  | 2200 | KINGSWAY   |     |",
                    "2200 KINGSWAY PENTHOUSE SUITE 4 | TORONTO ON M5V 2Y7 | PH4 | 2200 | KINGSWAY |    |",
                    "2200 KINGSWAY APT PH 4      | TORONTO ON M5V 2Y7  | PH4 | 2200 | KINGSWAY  |     |",
                    "2200 KINGSWAY STE PH 4      | TORONTO ON M5V 2Y7  | PH4 | 2200 | KINGSWAY  |     |",
                    // Nor is a unit joined to its word, or a unit word with a value of its own
                    "2200 KINGSWAY TOWER2 SUITE 9 | TORONTO ON M5V 2Y7 | 9   | 2200 | KINGSWAY  |     |",
                    "2200 KINGSWAY TOWER 2 SUITE 9 | TORONTO ON M5V 2Y7 | 9  | 2200 | KINGSWAY  |     |",
                    // A street with no type whose only word is a unit word
                    "123 TOWER APT 4             | TORONTO ON M5V 2Y7  | 4 | 123 | TOWER       |     |",
                    // An English street named by a unit word ends with its type
                    "123 TOWER RD APT 4          | TORONTO ON M5V 2Y7  | 4 | 123 | TOWER       | RD  |",
                    "123 OFFICE RD APT 4         | TORONTO ON M5V 2Y7  | 4 | 123 | OFFICE      | RD  |",
                    "123 APARTMENT RD UNIT 3     | TORONTO ON M5V 2Y7  | 3 | 123 | APARTMENT   | RD  |"
                })
        @DisplayName("A street named by a unit word keeps its name when a unit follows it")
        void shouldKeepStreetNamedByUnitWordWhenUnitFollows(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // With a unit word the two numbers of a pair both go to the street number
                    "5-123 HIGHWAY 7 UNIT 3     | TORONTO ON M5V 2Y7    | 3    | 5-123   | HIGHWAY 7 |        |",
                    "5-123 BROADWAY UNIT 3      | TORONTO ON M5V 2Y7    | 3    | 5-123   | BROADWAY  |        |",
                    "5-123 AVENUE N APT 3       | SASKATOON SK S7L 2M3  | 3    | 5-123   | AVENUE N  | AVENUE |",
                    "512-110 AVENUE S S APT 3   | SASKATOON SK S7M 1A1  | 3    | 512-110 | AVENUE S  | AVENUE | S",
                    // After a numbered street written with a hyphen: a word, an ordinal floor, a direction letter
                    "10123 - 99 ST NW UNIT BSMT | EDMONTON AB T5J 0N3   | BSMT | 10123   | 99        | ST     | NW",
                    "10123 - 99 ST NW, UNIT BSMT | EDMONTON AB T5J 0N3  | BSMT | 10123   | 99        | ST     | NW",
                    "10123 - 99 ST NW 2ND FLOOR | EDMONTON AB T5J 0N3   | 2    | 10123   | 99        | ST     | NW",
                    "1237 - 4 AVE S APT E       | LETHBRIDGE AB T1J 0P1 | E    | 1237    | 4         | AVE    | S",
                    "1237 - 4 AVE S APT B       | LETHBRIDGE AB T1J 0P1 | B    | 1237    | 4         | AVE    | S",
                    // Outside Alberta and British Columbia too: the unit's letter is not a second direction
                    "1237 - 4 AVE S APT E       | SASKATOON SK S7K 1A1  | E    | 1237    | 4         | AVE    | S",
                    "1237 - 4 AVE S APT N       | SASKATOON SK S7K 1A1  | N    | 1237    | 4         | AVE    | S"
                })
        @DisplayName("A unit after the street is read beside a hyphen pair and after a numbered street")
        void shouldReadUnitAfterStreetBesideHyphenPair(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A unit in front of the street number is kept
                    "APT 3 11580 HIGHWAY 7 SUITE 9                   | TORONTO ON M5V 2Y7 | 3   | 11580 | HIGHWAY 7 |    |",
                    "UNIT 3 123 RUE PRINCIPALE APP 4                 | MONTRÉAL QC H3B 1A1 | 3  | 123   | PRINCIPALE | RUE |"
                })
        @DisplayName("A unit after the street is left out of the street when another unit is kept")
        void shouldLeaveUnitAfterStreetOutOfStreetWhenAnotherUnitIsKept(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // The text joins the value, and the unit word is read by its own rules: a penthouse word
                    // stays, a first unit word only introduces the second, and a penthouse word does not stay in
                    // front of a tower
                    "123 MAIN ST PENTHOUSE SUITE 4 BUZZER 12 | TORONTO ON M5V 2Y7  | PH4 BUZZER 12 | 123 | MAIN | ST |",
                    "123 MAIN ST UNIT PH 4 BUZZER 12         | TORONTO ON M5V 2Y7  | PH4 BUZZER 12 | 123 | MAIN | ST |",
                    "123 MAIN ST PH TOWER B BUZZER 12        | TORONTO ON M5V 2Y7  | B BUZZER 12   | 123 | MAIN | ST |",
                    // A unit on a line of its own is kept over a tower on the street line, and the text goes
                    // with the tower
                    "APT 7 / 123 MAIN ST TOWER 2 BUZZER 12   | TORONTO ON M5V 2Y7  | 7             | 123 | MAIN | ST |",
                    // STE before a number, or a letter and a period, is a suite after a French street name
                    "12 AV DU PARC STE 200 SONNETTE 4        | MONTRÉAL QC H3T 1A1 | 200 SONNETTE 4 | 12 | DU PARC | AV |",
                    "12 AV DU PARC STE B. SONNETTE 4         | MONTRÉAL QC H3T 1A1 | B. SONNETTE 4 | 12  | DU PARC | AV |",
                    // After a numbered street written with a hyphen: a unit joined to its word, which drops the
                    // text; a letter; and a type that numbered streets rarely have
                    "10123 - 99 ST NW APT5 BUZZER 12         | EDMONTON AB T5J 0N3 | 5             | 10123 | 99 | ST | NW",
                    "10123 - 99 ST NW UNIT B MAIN FLOOR      | EDMONTON AB T5J 0N3 | B MAIN FLOOR  | 10123 | 99 | ST | NW",
                    "123 - 8 LANE UNIT 5 MAIN FLOOR          | TORONTO ON M5V 2Y7  | 5 MAIN FLOOR  | 123 | 8 | LANE |"
                })
        @DisplayName("Known limit: after the street, text that a unit-only line cannot hold joins the unit's value, "
                + "or is dropped after a unit joined to its word")
        void shouldStillKeepTextInUnitAfterStreet(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A direction letter after the unit's value is part of the value, as on a unit line
                    "123 MAIN ST UNIT 4 N       | TORONTO ON M5V 2Y7    | 4 N | 123  | MAIN | ST  |",
                    "123 MAIN ST W UNIT 4 N     | TORONTO ON M5V 2Y7    | 4 N | 123  | MAIN | ST  | W",
                    "1237 - 4 AVE S UNIT 4 N    | LETHBRIDGE AB T1J 0P1 | 4 N | 1237 | 4    | AVE | S",
                    // A direction written in full is not: it is the street's direction
                    "123 MAIN ST UNIT 4 NORTH   | TORONTO ON M5V 2Y7    | 4   | 123  | MAIN | ST  | NORTH"
                })
        @DisplayName("A direction letter after the value of a unit after the street belongs to the unit")
        void shouldKeepDirectionLetterAfterUnitValueInUnit(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        /**
         * Each place a unit could start is tried by reading the rest of the line. With no limit on how far back from
         * the end of the line the parser tries, this line takes over half a minute; with the limit it takes well under
         * a second. The allowance is wide so that a slow machine does not fail the test.
         */
        @Test
        @DisplayName("A very long street line is read in time in proportion to its length")
        void shouldReadVeryLongStreetLineQuickly() {
            String line = "123 MAIN" + " 2 FLOOR".repeat(2000) + " ZED";
            var c = org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
                    java.time.Duration.ofSeconds(10),
                    () -> parser.parseAddress("JOHN SMITH\n" + line + CITY_LINE).components());
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.unitNumber()).isEmpty();
        }

        /** Parses the lines (separated by " / ") above the region line and compares the unit and street fields. */
        private void assertStreetFields(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\n" + region)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
            assertThat(c.streetName()).isEqualTo(name == null ? "" : name);
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }
    }

    @Nested
    @DisplayName("Street Type And Direction Come From The Line That Gives The Street Name")
    class StreetFieldsFromOneLineTests {

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // The later line has a direction of its own, or none
                    "100 KING ST W / 88 QUEEN ST E           | TORONTO ON M5V 2Y7  |   | 88    | QUEEN    | ST  | E",
                    "100 KING ST W / 88 QUEEN ST             | TORONTO ON M5V 2Y7  |   | 88    | QUEEN    | ST  |",
                    // Its direction is between the name and the type, or before a unit after the street
                    "100 KING ST W / 88 QUEEN E ST           | TORONTO ON M5V 2Y7  |   | 88    | QUEEN    | ST  | E",
                    "100 KING ST W / 88 MAIN DR NW APT 5     | CALGARY AB T2P 1J9  | 5 | 88    | MAIN     | DR  | NW",
                    "100 KING ST W / 88 QUEEN ST APT 5       | TORONTO ON M5V 2Y7  | 5 | 88    | QUEEN    | ST  |",
                    // It starts with its unit
                    "APT 7 100 KING ST W / 5-123 MAIN ST     | TORONTO ON M5V 2Y7  | 5 | 123   | MAIN     | ST  |",
                    // It has two numbers with a hyphen, or follows a line that has
                    "100 KING ST W / 10123 - 99 AVE / UNIT 4 | EDMONTON AB T5J 0N3 | 4 | 10123 | 99       | AVE |",
                    // A French street, type first
                    "100 RUE PRINCIPALE O / 88 CH DU LAC     | MONTRÉAL QC H3B 1A1 |   | 88    | DU LAC   | CH  |"
                })
        @DisplayName("Of two street lines the later gives the type and the direction, or they stay empty")
        void shouldTakeTypeAndDirectionFromLaterStreetLine(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "100 KING ST W / 88 QUEEN E       | TORONTO ON M5V 2Y7  |   | 100   | KING | ST | W",
                    "88 QUEEN E / 100 KING ST W       | TORONTO ON M5V 2Y7  |   | 100   | KING | ST | W",
                    "100 KING ST W / 88 BROADWAY      | TORONTO ON M5V 2Y7  |   | 100   | KING | ST | W",
                    "100 KING ST W / 729 STUDIO       | TORONTO ON M5V 2Y7  |   | 100   | KING | ST | W",
                    "123 MAIN ST / 5-123 QUEEN / APT 4 | TORONTO ON M5V 2Y7 | 4 | 123   | MAIN | ST |",
                    "10123 - 99 ST NW / 88 QUEEN      | EDMONTON AB T5J 0N3 |   | 10123 | 99   | ST | NW",
                    // The line with no type still gives its unit
                    "100 KING ST W / UNIT 4 250 QUEEN | TORONTO ON M5V 2Y7  | 4 | 100   | KING | ST | W",
                    "100 KING ST W / APT4 250 QUEEN   | TORONTO ON M5V 2Y7  | 4 | 100   | KING | ST | W",
                    // Nor is the unit of a line that is not the street kept over the street's own
                    "2200 KINGSWAY APT 4 / 123 MAIN ST SUITE 500     | TORONTO ON M5V 2Y7 | 500 | 123 | MAIN | ST |",
                    "1234567 ONTARIO INC SUITE 5 / 123 MAIN ST APT 9 | TORONTO ON M5V 2Y7 | 9   | 123 | MAIN | ST |",
                    // CENTRE, PLACE and COURT end the names of buildings too, so an ordinary street type is surer
                    "100 KING ST W / 24 HOUR PET CENTRE | TORONTO ON M5V 2Y7 |   | 100 | KING | ST | W",
                    "100 KING ST W / 200 MAPLE PLACE    | TORONTO ON M5V 2Y7 |   | 100 | KING | ST | W"
                })
        @DisplayName("A street with an ordinary street type is the street, above or below a numbered line without one")
        void shouldPreferStreetWithOrdinaryType(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // A title that is also a street type (DR), with a surname that is also a direction
                    "DR PETER NORTH / 123 MAIN ST W            | TORONTO ON M5V 2Y7   |      | 123       | MAIN     | ST | W",
                    "DR PETER NORTH / 123 MAIN ST              | TORONTO ON M5V 2Y7   |      | 123       | MAIN     | ST |",
                    // A direction as the first word of a name that has a street-type word
                    "NORTH PARK HOLDINGS / 123 MAIN ST         | TORONTO ON M5V 2Y7   |      | 123       | MAIN     | ST |",
                    "NORTH YORK MEDICAL CENTRE / 123 MAIN ST   | TORONTO ON M5V 2Y7   |      | 123       | MAIN     | ST |",
                    // A surname that is also a street type, above a street written without a type
                    "JANE LANE / 2200 KINGSWAY                 | VANCOUVER BC V5N 2T2 |      | 2200      | KINGSWAY |    |",
                    // Above a street line whose pair is read again when the unit line is reached
                    "NORTH PARK HOLDINGS / 1236-1238 QUEEN PL / RM 710D | TORONTO ON M5V 2Y7 | 710D | 1236-1238 | QUEEN | PL |"
                })
        @DisplayName(
                "A name line with a direction or a street-type word, above the street, leaves neither on the street")
        void shouldNotLeaveWordsOfNameLineOnStreet(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            // Only the street is checked here. NameBesideDeliveryLineTests checks where the name goes.
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Under a name line with a direction or a street-type word
                    "DR PETER NORTH / MAIN STREET     | ELORA ON N0B 1S0   |  |     | MAIN        | STREET |",
                    "JANE LANE / THE PARKWAY          | ELORA ON N0B 1S0   |  |     | THE PARKWAY |        |",
                    // The same, with the street number on a line of its own
                    "WEST PARK CENTRE / 123 / MAIN ST | TORONTO ON M5V 2Y7 |  | 123 | MAIN        | ST     |",
                    // Two street lines, neither with a number
                    "KING ST W / QUEEN ST E           | TORONTO ON M5V 2Y7 |  |     | QUEEN       | ST     | E",
                    "KING ST W / QUEEN ST             | TORONTO ON M5V 2Y7 |  |     | QUEEN       | ST     |"
                })
        @DisplayName("A street line with no street number gives the type and the direction as well as the name")
        void shouldTakeTypeAndDirectionFromStreetLineWithoutNumber(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 / MAIN ST W | TORONTO ON M5V 2Y7 |  | 123 | MAIN | ST | W",
                    "MAIN ST W / 123 | TORONTO ON M5V 2Y7 |  | 123 | MAIN | ST | W"
                })
        @DisplayName("A street number on a line of its own leaves the street's type and direction alone")
        void shouldKeepTypeAndDirectionBesideNumberOnItsOwnLine(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            assertStreetFields(lines, region, unit, number, name, type, direction);
        }

        /** Parses the lines (separated by " / ") above the region line and compares the unit and street fields. */
        private void assertStreetFields(
                String lines, String region, String unit, String number, String name, String type, String direction) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\n" + region)
                    .components();
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
            assertThat(c.streetName()).isEqualTo(name == null ? "" : name);
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }
    }

    @Nested
    @DisplayName("Name With A Street-Type Word Beside The Delivery Line")
    class NameBesideDeliveryLineTests {

        /** Lines that have a street-type word and are names wherever they are beside another delivery line. */
        private static final List<String> NAMES = List.of(
                "TOWN CENTRE",
                "FIRST CANADIAN PLACE",
                "MAPLE COURT",
                "MARKET SQUARE",
                "GREEN PARK",
                "ROYAL GARDENS",
                "FOREST HEIGHTS",
                "COMMERCE COURT WEST",
                "MAIN STREET BAKERY",
                "LANE & ASSOCIATES",
                "PR HOLDINGS LTD",
                "SMITH & CO",
                "PARC SAFARI",
                "GARAGE DU PONT",
                "THE BAY",
                "DR PETER SMITH",
                // The type word is written with a period
                "MAPLE COURT.",
                // A number or a letter at the end, after a building word or a word that is not a street type
                "COMMERCE COURT 2",
                "MARKET SQUARE B",
                "LANE MOTORS 2000",
                // Like a concession or a French street at the start
                "CONCESSION STREET BAKERY",
                "GRAND PLACE BAKERY",
                "GRAND HOTEL COURT",
                "JARDIN BOTANIQUE",
                "PONT ROUGE INC",
                "GENERAL CENTRE",
                "ATTN JANE LANE",
                "ATT JANE LANE",
                "ATTENTION JANE LANE");

        /** Street-type words that end the names of buildings, businesses and farms. */
        private static final List<String> WORDS_THAT_END_NAMES = List.of(
                "CENTRE", "CTR", "PLAZA", "MALL", "SQUARE", "PLACE", "COURT", "PARK", "PARC", "GARDENS", "VILLAGE",
                "ESTATES", "HEIGHTS", "TOWERS", "FARM", "ORCHARD", "CO", "LP", "CA");

        static Stream<String> names() {
            return Stream.concat(NAMES.stream(), WORDS_THAT_END_NAMES.stream().map(word -> "MAPLE " + word));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("names")
        @DisplayName("Above or below a street with a number, a name goes to care-of and the street stays")
        void shouldKeepNameAndStreetBesideNumberedStreet(String name) {
            for (String street : List.of("100 KING ST W", "APT 5 100 KING ST W", "5-100 KING ST W")) {
                for (String lines : List.of(name + "\n" + street, street + "\n" + name)) {
                    var c = parse(lines);
                    assertThat(c.careOf()).as(lines).isEqualTo(name);
                    assertThat(c.streetNumber()).as(lines).isEqualTo("100");
                    assertStreet(c, "KING", "ST", "W");
                }
            }
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("names")
        @DisplayName("Above or below a box, a route or general delivery, a name goes to care-of and there is no street")
        void shouldReadNameBesideBoxRouteOrGeneralDelivery(String name) {
            for (String delivery : List.of("PO BOX 100", "RR 2", "SITE 6 COMP 10 RR 2", "GD STN A")) {
                for (String lines : List.of(name + "\n" + delivery, delivery + "\n" + name)) {
                    var c = parse(lines);
                    assertThat(c.careOf()).as(lines).isEqualTo(name);
                    assertStreet(c, "", "", "");
                }
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Below a line that is the street, or may be, a name that ends in a street type goes to care-of too
                    "123 MAIN ST W / DR PETER NORTH        | DR PETER NORTH | 123  | MAIN     | ST    | W",
                    "123 MAIN ST / JANE LANE               | JANE LANE      | 123  | MAIN     | ST    |",
                    "A-100 KING ST W / JANE LANE           | JANE LANE      |      | A-100 KING | ST  | W",
                    "APT 5 100 KING ST W / JANE LANE       | JANE LANE      | 100  | KING     | ST    | W",
                    "123 ESPLANADE / JANE LANE             | JANE LANE      | 123  | ESPLANADE |      |",
                    "JANE LANE / 2200 KINGSWAY             | JANE LANE      | 2200 | KINGSWAY |       |",
                    "2200 KINGSWAY / GENERAL CURRIE RD     | GENERAL CURRIE RD | 2200 | KINGSWAY |    |",
                    "JANE LANE / 123 MAPLE COURT           | JANE LANE      | 123  | MAPLE    | COURT |",
                    "2200 KINGSWAY / TOWN CENTRE           | TOWN CENTRE    | 2200 | KINGSWAY |       |",
                    "123 MAPLE COURT / TOWN CENTRE         | TOWN CENTRE    | 123  | MAPLE    | COURT |",
                    // Of two lines with no number beside a box, the one that reads like a street is the street
                    "TOWN CENTRE / MAIN ST / PO BOX 100    | TOWN CENTRE    |      | MAIN     | ST    |",
                    "MAIN ST / TOWN CENTRE / PO BOX 100    | TOWN CENTRE    |      | MAIN     | ST    |",
                    // A unit on a line of its own is not a street number
                    "APT 4 / TOWN CENTRE / PO BOX 100      | TOWN CENTRE    |      |          |       |",
                    // Care-of is taken: the name is dropped and does not become the street
                    "C/O BOB JONES / TOWN CENTRE / PO BOX 100 | BOB JONES   |      |          |       |",
                    "C/O BOB JONES / TOWN CENTRE / 123 MAIN ST | BOB JONES  | 123  | MAIN     | ST    |"
                })
        @DisplayName("A name with a street-type word never takes the street fields from the delivery line")
        void shouldKeepNameOutOfStreetFields(
                String lines, String careOf, String number, String name, String type, String direction) {
            var c = parse(lines);
            assertThat(c.careOf()).isEqualTo(careOf);
            assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
            assertStreet(c, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // The type is last, with a direction or a unit after it or not
                    "MAIN ST                    | MAIN            | ST        |",
                    "MAIN ST W                  | MAIN            | ST        | W",
                    "MAPLE CRT                  | MAPLE           | CRT       |",
                    "MAIN ST NORTH WEST         | MAIN ST NORTH   |           | WEST",
                    "AVENUE N                   | AVENUE N        | AVENUE    |",
                    "GENERAL CURRIE RD          | GENERAL CURRIE  | RD        |",
                    // After a word that is also a French linking word
                    "HUA DU AVE                 | HUA DU          | AVE       |",
                    "SHANGRI LA LANE            | SHANGRI LA      | LANE      |",
                    "LA MONTÉE                  | LA MONTÉE       |           |",
                    "HARVEST HILLS PLACE NE     | HARVEST HILLS   | PLACE     | NE",
                    "MAIN ST APT 4              | MAIN ST APT 4   |           |",
                    // A road number
                    "HIGHWAY 7                  | HIGHWAY 7       |           |",
                    "HWY 7 & 12                 | HWY 7 & 12      |           |",
                    "HIGHWAY NO 18              | HIGHWAY NO 18   |           |",
                    "PR 206                     | PR 206          |           |",
                    "CONCESSION 6 WALPOLE       | CONCESSION 6 WALPOLE |      |",
                    "CONC 6 WALPOLE             | CONC 6 WALPOLE  |           |",
                    // The type is first
                    "RUE PRINCIPALE             | PRINCIPALE      | RUE       |",
                    "PLACE DU COMMERCE          | DU COMMERCE     | PLACE     |",
                    "PROM DES ÎLES              | DES ÎLES        | PROM      |",
                    "PASS DU LAC                | DU LAC          | PASS      |",
                    "ESPL RAVEL                 | RAVEL           | ESPL      |",
                    "PR DES ÉRABLES             | PR DES ÉRABLES  |           |",
                    "GRAND RANG SAINT-FRANÇOIS  | GRAND RANG SAINT-FRANÇOIS | |",
                    // The type word is the whole name, or a word that is not read as a type ends it
                    "THE PARKWAY                | THE PARKWAY     |           |",
                    "THE WEST MALL              | THE WEST        | MALL      |",
                    "FOREST LANEWAY             | FOREST LANEWAY  |           |",
                    "FOREST GREENWAY            | FOREST GREENWAY |           |"
                })
        @DisplayName("Beside a box, a route or general delivery, a line that reads like a street stays the street")
        void shouldKeepStreetBesideBoxRouteOrGeneralDelivery(
                String street, String name, String type, String direction) {
            for (String delivery : List.of("PO BOX 100", "RR 2", "SITE 6 COMP 10 RR 2", "GD STN A")) {
                for (String lines : List.of(street + "\n" + delivery, delivery + "\n" + street)) {
                    var c = parse(lines);
                    assertThat(c.careOf()).as(lines).isEmpty();
                    assertStreet(c, name, type, direction);
                }
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "123 / MAPLE COURT",
                    "MAPLE COURT / 123",
                    "123 / MAPLE COURT / PO BOX 100",
                    "MAPLE COURT / 123 / PO BOX 100",
                    "PO BOX 100 / 123 / MAPLE COURT",
                    "123 APT 4 / MAPLE COURT / PO BOX 100",
                    "123, APT 4 / MAPLE COURT / PO BOX 100",
                    "APT 4 123 / MAPLE COURT / PO BOX 100",
                    "123 MAPLE COURT / PO BOX 100",
                    "123 MAPLE COURT / GD STN A"
                })
        @DisplayName("With a street number on a line of its own, or on the line itself, the line is the street")
        void shouldKeepStreetWhenAnotherLineGivesOnlyItsNumber(String lines) {
            var c = parse(lines);
            assertThat(c.careOf()).isEmpty();
            assertThat(c.streetNumber()).isEqualTo("123");
            assertStreet(c, "MAPLE", "COURT", "");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"24 HOUR PET CENTRE / 123 / MAIN ST", "24 HOUR LANE / 123 / MAIN ST"})
        @DisplayName("A number on its own line gives its street even under a business name that starts with a number")
        void shouldGiveNumberItsStreetUnderBusinessNameWithNumber(String lines) {
            var c = parse(lines);
            assertThat(c.streetNumber()).isEqualTo("123");
            assertStreet(c, "MAIN", "ST", "");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "MAPLE COURT",
                    "MAPLE COURT / APT 4",
                    "APT 4 / MAPLE COURT",
                    "MAPLE COURT / 2ND FLOOR",
                    "2ND FLOOR / MAPLE COURT",
                    "BOB JONES / MAPLE COURT"
                })
        @DisplayName(
                "With no other delivery line, the line is the street, and a unit or a floor is not a delivery line")
        void shouldKeepStreetWithNoOtherDeliveryLine(String lines) {
            assertStreet(parse(lines), "MAPLE", "COURT", "");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"A1 AUTO PARTS", "K9 GROOMING", "B2B SOLUTIONS", "BOB JONES"})
        @DisplayName("A name that starts with a letter and a digit is not a delivery line")
        void shouldKeepStreetBesideNameThatStartsWithLetterAndDigit(String name) {
            for (String street : List.of("MAPLE COURT", "MAPLE ST")) {
                for (String lines : List.of(name + "\n" + street, street + "\n" + name)) {
                    var c = parse(lines);
                    assertThat(c.careOf()).as(lines).isEqualTo(name);
                    assertThat(c.isComplete()).as(lines).isTrue();
                    assertStreet(c, "MAPLE", street.substring(6), "");
                }
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"A1 GLASS LANE", "A-1 GLASS LANE"})
        @DisplayName("With no person above it, a name like a street that starts with a letter is the addressee")
        void shouldKeepStreetBelowAddresseeThatStartsWithLetterAndDigit(String name) {
            var c = parser.parseAddress(name + "\nMAIN ST\nTORONTO ON M5V 2Y7").components();
            assertThat(c.addressee()).isEqualTo(name);
            assertThat(c.isComplete()).isTrue();
            assertStreet(c, "MAIN", "ST", "");
        }

        @Test
        @DisplayName("With no person above it, a unit joined to the street number is still the street")
        void shouldKeepNameBelowFirstLineWithUnitJoinedToNumber() {
            var c = parser.parseAddress("PH01-2511 BLOOR ST W\nJANE LANE\nTORONTO ON M5V 2Y7")
                    .components();
            assertStreet(c, "BLOOR", "ST", "W");
        }

        @Test
        @DisplayName("A name that starts with a letter and a digit and ends like a street is not a street")
        void shouldKeepStreetBelowNameWithLetterAndDigitLikeStreet() {
            assertStreet(parse("A1 GLASS LANE / MAIN ST"), "MAIN", "ST", "");
        }

        @Test
        @DisplayName("An ordinal with other words is not a street with a number")
        void shouldKeepStreetBesideOrdinalWithOtherWords() {
            assertStreet(parse("2ND FLOOR REAR / MAPLE COURT"), "MAPLE", "COURT", "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "JANE LANE / PO BOX 100           | JANE        | LANE",
                    "PETER HILL / RR 2                | PETER       | HILL",
                    "PLACE VILLE MARIE / PO BOX 100   | VILLE MARIE | PLACE"
                })
        @DisplayName(
                "Known limit: a name written exactly like a street is the street, with no certain street beside it")
        void shouldStillReadNameWrittenLikeStreetAsStreet(String lines, String name, String type) {
            var c = parse(lines);
            assertThat(c.careOf()).isEmpty();
            assertStreet(c, name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "2200 KINGSWAY / JANE LANE   | 2200 | KINGSWAY |",
                    "123 MAPLE COURT / JANE LANE | 123  | MAPLE    | COURT"
                })
        @DisplayName("Beside a line with a street number, a name written like a street is a name")
        void shouldReadNameWrittenLikeStreetBesideNumberedLine(String lines, String number, String name, String type) {
            var c = parse(lines);
            assertThat(c.careOf()).isEqualTo("JANE LANE");
            assertThat(c.streetNumber()).isEqualTo(number);
            assertStreet(c, name, type, "");
        }

        @Test
        @DisplayName("Known limit: a street with no number, beside a name that starts with a number, goes to care-of")
        void shouldStillReadNumberedNameAsStreetBesideStreetWithNoNumber() {
            var c = parse("24 HOUR PET CENTRE / MAIN STREET");
            assertThat(c.careOf()).isEqualTo("MAIN STREET");
            assertThat(c.streetNumber()).isEqualTo("24");
            assertStreet(c, "HOUR PET", "CENTRE", "");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "WESBROOK MALL",
                    "GOSLING GARDENS",
                    "SANDALWOOD PLACE",
                    "FIRST LINE NASSAGAWEYA",
                    "MAIN STREET OF DELHI"
                })
        @DisplayName("Known limit: a street written like a name, with no street number beside a box, goes to care-of")
        void shouldStillReadStreetWrittenLikeNameAsName(String street) {
            var c = parse(street + " / PO BOX 100");
            assertThat(c.careOf()).isEqualTo(street);
            assertStreet(c, "", "", "");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "TOWN CENTRE / BOB JONES / 123 MAIN ST",
                    "BOB JONES / TOWN CENTRE / 123 MAIN ST",
                    "TOWN CENTRE / 123 MAIN ST / BOB JONES",
                    "123 MAIN ST / TOWN CENTRE / BOB JONES",
                    "MAIN STREET BAKERY / BOB JONES / 123 MAIN ST",
                    "TOWN CENTRE / FIRST CANADIAN PLACE / BOB JONES / 123 MAIN ST"
                })
        @DisplayName("A name with a street-type word gives care-of to a name without one, in either order")
        void shouldKeepNameWithoutStreetTypeWord(String lines) {
            var c = parse(lines);
            assertThat(c.careOf()).isEqualTo("BOB JONES");
            assertStreet(c, "MAIN", "ST", "");
        }

        @ParameterizedTest(name = "{0} gives care-of {1}")
        @CsvSource({
            "TOWN CENTRE / MARKETING DEPARTMENT / PO BOX 100, MARKETING DEPARTMENT",
            "TOWN CENTRE / GENERAL HOSPITAL / PO BOX 100, GENERAL HOSPITAL",
            "TOWN CENTRE / TOWER RD / 123 MAIN ST, TOWER RD",
            // A line that says it is a care-of line is kept over any name, before it or after it
            "TOWN CENTRE / C/O MARY BROWN / BOB JONES / 123 MAIN ST, MARY BROWN",
            "C/O MARY BROWN / TOWN CENTRE / BOB JONES / 123 MAIN ST, MARY BROWN",
            "TOWN CENTRE / BOB JONES / C/O MARY BROWN / 123 MAIN ST, MARY BROWN"
        })
        @DisplayName("A name with a street-type word gives care-of to any other name line and to a care-of line")
        void shouldKeepOtherNameOrCareOfLine(String lines, String careOf) {
            assertThat(parse(lines).careOf()).isEqualTo(careOf);
        }

        @ParameterizedTest(name = "{0} gives care-of {1}")
        @CsvSource({
            "TOWN CENTRE / FIRST CANADIAN PLACE / 123 MAIN ST, TOWN CENTRE",
            "ACME WIDGETS / BOB JONES / 123 MAIN ST, ACME WIDGETS",
            "BOB JONES / ACME WIDGETS / TOWN CENTRE / 123 MAIN ST, BOB JONES"
        })
        @DisplayName("Known limit: of two name lines of the same kind only the first is kept")
        void shouldStillKeepOnlyFirstOfTwoNameLines(String lines, String careOf) {
            // Issue #94: care-of holds one line
            assertThat(parse(lines).careOf()).isEqualTo(careOf);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({
            "123 STREET / MAPLE COURT, STREET, ''",
            "2200 UNIT BR / QUEEN AVENUE, UNIT, BR",
        })
        @DisplayName(
                "Known limit: a line that starts with a number is the street line even when its words are no street")
        void shouldStillTakeNumberedLineForTheStreet(String lines, String name, String type) {
            var c = parse(lines);
            assertStreet(c, name, type, "");
            assertThat(c.careOf()).isEqualTo(lines.substring(lines.indexOf(" / ") + 3));
        }

        @Test
        @DisplayName("Known limit: beside a street with no type, a company's name of ordinary words is the street")
        void shouldReadCompanyNameAsStreetBesideStreetWithNoType() {
            for (String street : List.of("88 QUEEN", "123 MAPLE PLACE")) {
                var c = parser.parseAddress(street + "\n729 STUDIO\nTORONTO ON M5V 2Y7")
                        .components();
                assertThat(c.streetNumber()).as(street).isEqualTo("729");
                assertThat(c.streetName()).as(street).isEqualTo("STUDIO");
            }
        }

        @Test
        @DisplayName("Known limit: a unit in an odd form between the street number and the street's line is lost")
        void shouldLoseOddUnitBetweenNumberAndStreet() {
            for (String number : List.of("123-C70", "123 SUIT 140", "123 SECOND FLOOR", "123-UNIT NO. 5")) {
                var c = parser.parseAddress(number + "\nMAIN ST\nTORONTO ON M5V 2Y7")
                        .components();
                assertThat(c.streetNumber()).as(number).isEqualTo("123");
                assertThat(c.streetName()).as(number).isEqualTo("MAIN");
                assertThat(c.unitNumber()).as(number).isEmpty();
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"UNIT 5-123", "UNIT 5 - 123", "UNIT 5- 123", "UNIT 5 -123"})
        @DisplayName("A unit and street number joined by a hyphen can stand above the street (#103)")
        void shouldReadUnitHyphenNumberAboveStreet(String line) {
            var c = parser.parseAddress(line + "\nMAIN ST\nTORONTO ON M5V 2Y7").components();

            assertThat(c.unitNumber()).isEqualTo("5");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
            assertThat(c.addressee()).isEmpty();
        }

        @Test
        @DisplayName("A compound unit stays together when the next line gives its own street number")
        void shouldKeepCompoundUnitAboveNumberedLine() {
            var c = parser.parseAddress("APT 405-2\n123 MAIN ST\nTORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("405-2");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.streetType()).isEqualTo("ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Another line gives the street
                    "APT 405-2 / MAIN ST / 100 KING ST W  | MAIN ST      |         | 405-2 | 100 | KING",
                    "APT 405-2 / 12TH AVE / 100 KING ST W | 12TH AVE     |         | 405-2 | 100 | KING",
                    "100 KING ST W / APT 405-2 / MAIN ST  | MAIN ST      |         | 405-2 | 100 | KING",
                    // The next line is no street
                    "APT 405-2 / ACME WIDGETS             | ACME WIDGETS |         | 405-2 |     |",
                    "APT 405-2 / C/O MAIN ST              |              | MAIN ST | 405-2 |     |",
                    // The first word is no unit word
                    "ACME 5-123 / MAIN ST                 | ACME 5-123   |         |       |     | MAIN"
                })
        @DisplayName("Two numbers with a hyphen above a line are joined only to a street without a number")
        void shouldNotJoinPairToOtherLines(
                String lines, String addressee, String careOf, String unit, String number, String name) {
            var c = parser.parseAddress(lines.replace(" / ", "\n") + "\nTORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.addressee()).isEqualTo(addressee == null ? "" : addressee);
            assertThat(c.careOf()).isEqualTo(careOf == null ? "" : careOf);
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.streetNumber()).isEqualTo(number == null ? "" : number);
            assertThat(c.streetName()).isEqualTo(name == null ? "" : name);
        }

        @Test
        @DisplayName("The last line is the city line, also below UNIT 5-123")
        void shouldNotJoinPairToCityLine() {
            var c = parser.parseAddress("JOHN SMITH\nUNIT 5-123\nMAIN ST").components();
            assertThat(c.addressee()).isEqualTo("JOHN SMITH");
            assertThat(c.unitNumber()).isEqualTo("5-123");
            assertThat(c.municipality()).isEqualTo("MAIN ST");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"MAIN ST, 24", "12TH AVE, 12TH"})
        @DisplayName(
                "Known limit: under a name that could be a street, UNIT 5-123 is not joined to the street below it")
        void knownLimitPairAboveStreetUnderNameWithNumber(String street, String number) {
            var c = parser.parseAddress("24 HOUR PET CENTRE\nUNIT 5-123\n" + street + "\nTORONTO ON M5V 2Y7")
                    .components();

            assertThat(c.unitNumber()).isEqualTo("5-123");
            assertThat(c.streetNumber()).isEqualTo(number);
        }

        @Test
        @DisplayName("Known limit: beside a box, a street with a lettered number and no type is a name")
        void knownLimitLetteredNumberBesideBox() {
            var c = parser.parseAddress("12B BROADWAY\nPO BOX 100\nTORONTO ON M5V 2Y7")
                    .components();

            assertThat(c.addressee()).isEqualTo("12B BROADWAY");
            assertThat(c.streetNumber()).isEmpty();
        }

        @Test
        @DisplayName("Known limit: beside a box, a street of four ordinary words is a name")
        void knownLimitFourWordsBesideBox() {
            var c = parser.parseAddress("JOHN SMITH\n123 EAGLE LAKE FIRST NATION\nPO BOX 10\nTORONTO ON M5V 2Y7")
                    .components();

            assertThat(c.careOf()).isEqualTo("123 EAGLE LAKE FIRST NATION");
            assertThat(c.streetNumber()).isEmpty();
        }

        @Test
        @DisplayName("A building's name with a short type gives way to a street with an ordinary type")
        void shortTypeBuildingNameGivesWay() {
            var c = parser.parseAddress("123 KING ST W\n1 HARBOUR VIEW PL\nTORONTO ON M5X 1A1")
                    .components();

            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("KING");
            assertThat(c.addressee()).isEqualTo("1 HARBOUR VIEW PL");
        }

        @Test
        @DisplayName("Known limit: a French PLACE written first is as sure as any street")
        void knownLimitFrenchPlaceFirst() {
            var c = parser.parseAddress("3500 BOUL DE MAPLE O\n2 PLACE DUPONT BUREAU 800\nMONTREAL QC H3A 1A1")
                    .components();

            assertThat(c.streetNumber()).isEqualTo("2");
            assertThat(c.streetName()).isEqualTo("DUPONT");
        }

        @Test
        @DisplayName("Known limit: a floor and a name below a person's name give a unit")
        void knownLimitFloorNameBelowPerson() {
            var c = parser.parseAddress("JOHN SMITH\n13TH FLOOR CANNABIS\n1 MAPLE LANE\nTORONTO ON M5V 2Y7")
                    .components();

            assertThat(c.unitNumber()).isEqualTo("13");
            assertThat(c.streetName()).isEqualTo("MAPLE");
        }

        @Test
        @DisplayName("Known limit: a unit written after its number is not read as the unit")
        void shouldNotReadUnitWrittenAfterItsNumber() {
            for (String unit : List.of("1605 APT", "4 IEME ETAGE")) {
                var c = parser.parseAddress("88 QUEEN\n" + unit + "\nTORONTO ON M5V 2Y7")
                        .components();
                assertThat(c.streetNumber()).as(unit).isEqualTo("88");
                assertThat(c.streetName()).as(unit).isEqualTo("QUEEN");
                assertThat(c.unitNumber()).as(unit).isEmpty();
                assertThat(c.addressee()).as(unit).isEqualTo(unit);
            }
        }

        @Test
        @DisplayName("Known limit: a unit after a building's name stays with the name")
        void shouldStillKeepUnitInBuildingName() {
            var c = parse("FIRST CANADIAN PLACE SUITE 3400 / 100 KING ST W");
            assertThat(c.careOf()).isEqualTo("FIRST CANADIAN PLACE SUITE 3400");
            assertThat(c.unitNumber()).isEmpty();
            assertStreet(c, "KING", "ST", "W");
        }

        private AddressComponents parse(String lines) {
            return parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\nTORONTO ON M5V 2Y7")
                    .components();
        }

        private void assertStreet(AddressComponents c, String name, String type, String direction) {
            assertThat(c.streetName()).isEqualTo(name == null ? "" : name);
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }
    }

    @Nested
    @DisplayName("Words From Canada Post's Lists And The Register")
    class CanadaPostWordTests {

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "UNITÉ 12 / 123 MAIN ST            | 12 | 123 | MAIN       | ST",
                    "123 MAIN ST / UNITÉ 12            | 12 | 123 | MAIN       | ST",
                    "123 MAIN ST UNITÉ 12              | 12 | 123 | MAIN       | ST",
                    "UNITÉ 12 123 MAIN ST              | 12 | 123 | MAIN       | ST",
                    "UNITE 12 123 MAIN ST              | 12 | 123 | MAIN       | ST",
                    "UNITÉ12 123 MAIN ST               | 12 | 123 | MAIN       | ST",
                    "123 RUE PRINCIPALE UNITÉ B        | B  | 123 | PRINCIPALE | RUE",
                    "123 RUE PRINCIPALE / UNITE 4      | 4  | 123 | PRINCIPALE | RUE",
                    // A word value, as after UNIT
                    "UNITÉ BSMT / 123 MAIN ST          | BSMT | 123 | MAIN     | ST",
                    "123 MAIN ST UNITE BSMT            | BSMT | 123 | MAIN     | ST",
                    "UNITE BSMT / 123 MAIN ST          | BSMT | 123 | MAIN     | ST"
                })
        @DisplayName("UNITÉ, Canada Post's French unit word, gives the unit wherever UNIT does")
        void shouldReadUnite(String lines, String unit, String number, String name, String type) {
            var c = parse(lines);
            assertThat(c.unitNumber()).isEqualTo(unit);
            assertThat(c.streetNumber()).isEqualTo(number);
            assertStreet(c, name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Canada Post's French: Nord-Ouest NO, Sud-Ouest SO. The field keeps the word as written.
                    "123 RUE PRINCIPALE NO          | PRINCIPALE  | RUE  | NO",
                    "123 RUE PRINCIPALE SO          | PRINCIPALE  | RUE  | SO",
                    "123 1ER RANG SO                | 1ER         | RANG | SO",
                    // Edmonton and Calgary written in French; SO for South in Ontario
                    "10123 106 AV NO                 | 106         | AV   | NO",
                    "10123 12 AV SO                  | 12          | AV   | SO",
                    "123 CENTRE ST SO               | CENTRE      | ST   | SO",
                    // The long forms with a hyphen
                    "123 RANG SAINT-JEAN SUD-EST    | SAINT-JEAN  | RANG | SUD-EST",
                    "123 RUE PRINCIPALE NORD-OUEST  | PRINCIPALE  | RUE  | NORD-OUEST",
                    "123 CH DU LAC NORD-EST         | DU LAC      | CH   | NORD-EST",
                    "123 RANG SAINT-ANDRÉ SUD-OUEST | SAINT-ANDRÉ | RANG | SUD-OUEST"
                })
        @DisplayName("NO, SO and the French directions with a hyphen are read after the street")
        void shouldReadFrenchDirections(String line, String name, String type, String direction) {
            assertStreet(parse(line), name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // No. 3 Road in Richmond, No. 2 Side Road in Burlington: before a number NO is "number"
                    "123 NO 3 RD        | NO 3          | RD",
                    "123 NO 2 SIDE RD   | NO 2 SIDE     | RD",
                    "123 SPUR NO 1 RD    | SPUR NO 1     | RD",
                    "123 HIGHWAY NO 18   | HIGHWAY NO 18 | ''"
                })
        @DisplayName("NO before a number stays in the street's name")
        void shouldKeepNoBeforeNumberInName(String line, String name, String type) {
            assertStreet(parse(line), name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // At the start of a street line with no number of its own
                    "NO 3 MAPLE SQ / SUITE 900                 | NO 3 MAPLE                 | SQ",
                    "SO 6 MAPLE RD / SUITE 900                 | SO 6 MAPLE                 | RD",
                    "NORD-EST MAIN ST / SUITE 900              | NORD-EST MAIN              | ST",
                    "NORD-OUEST MAIN ST / SUITE 900            | NORD-OUEST MAIN            | ST",
                    "SUD-EST MAIN ST / SUITE 900               | SUD-EST MAIN               | ST",
                    "SUD-OUEST MAIN ST / SUITE 900             | SUD-OUEST MAIN             | ST",
                    // Between the name and the type
                    "123 CONCESSION NO RD                      | CONCESSION NO              | RD",
                    "123 CONCESSION SO RD                      | CONCESSION SO              | RD"
                })
        @DisplayName("NO, SO and the French directions with a hyphen are never read before the type")
        void shouldReadNewDirectionsAfterStreetOnly(String lines, String name, String type) {
            assertStreet(parse(lines), name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Register streets: Rang Nord, Rang Sud-Est, rue North, boulevard Est
                    "123 RANG NORD       | NORD       | RANG   | ''",
                    "123 RANG SUD        | SUD        | RANG   | ''",
                    "123 RANG SUD-EST    | SUD-EST    | RANG   | ''",
                    "123 RANG NORD-OUEST | NORD-OUEST | RANG   | ''",
                    "123 RUE NORTH       | NORTH      | RUE    | ''",
                    "123 CH NORD         | NORD       | CH     | ''",
                    // West Avenue in Sackville, as New Brunswick's address file writes it
                    "52 AVENUE WEST      | WEST       | AVENUE | ''",
                    "123 BOUL EST        | EST        | BOUL   | ''",
                    "123 MONTÉE OUEST    | OUEST      | MONTÉE | ''",
                    "123 RANG EST        | EST        | RANG   | ''",
                    "123 RANG NORD-EST   | NORD-EST   | RANG   | ''",
                    "123 RANG SUD-OUEST  | SUD-OUEST  | RANG   | ''",
                    "123 RUE SOUTH       | SOUTH      | RUE    | ''",
                    "123 RUE EAST        | EAST       | RUE    | ''",
                    "123 RUE WEST        | WEST       | RUE    | ''",
                    "123 RUE NORTHEAST   | NORTHEAST  | RUE    | ''",
                    "123 RUE NORTHWEST   | NORTHWEST  | RUE    | ''",
                    "123 RUE SOUTHEAST   | SOUTHEAST  | RUE    | ''",
                    "123 RUE SOUTHWEST   | SOUTHWEST  | RUE    | ''",
                    // A letter, as before (Avenue N)
                    "123 AVENUE N        | AVENUE N   | AVENUE | ''",
                    // Two letters stay a direction
                    "123 RANG NE         | RANG       | ''     | NE",
                    // After a type the register never names so, a word stays a direction (chemin de la Côte Sud)
                    "123 COTE SUD        | COTE       | ''     | SUD",

                    // With a name before it the word is a direction again
                    "123 RANG ST-JEAN NORD | ST-JEAN  | RANG   | NORD",
                    // After a French linking word it is the name's last word (Rang du Nord-Ouest, rue du Nord)
                    "123 RANG DU NORD-OUEST | DU NORD-OUEST | RANG | ''",
                    "123 RANG DU NORD-EST  | DU NORD-EST | RANG   | ''",
                    "123 RTE DU NORD-OUEST | DU NORD-OUEST | RTE  | ''",
                    "123 RUE DU NORD       | DU NORD    | RUE    | ''",
                    "123 RUE DU SUD        | DU SUD     | RUE    | ''",
                    "123 RANG DU NORD      | DU NORD    | RANG   | ''",
                    "123 CANAL DU NORD DR  | CANAL DU NORD | DR  | ''",
                    "123 RUE DU N          | DU N       | RUE    | ''",
                    // After any other word it is a direction
                    "123 RUE DU PARC E     | DU PARC    | RUE    | E"
                })
        @DisplayName(
                "A direction word after a French street type alone, or after a French linking word, is the street's name")
        void shouldReadDirectionWordAfterBareFrenchTypeAsName(String line, String name, String type, String direction) {
            assertStreet(parse(line), name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "HALIFAX NOUVELLE-ÉCOSSE B3H 1A1                  | HALIFAX       | NS | B3H 1A1",
                    "HALIFAX NOUVELLE-ECOSSE                          | HALIFAX       | NS | ''",
                    "HALIFAX NOUVELLE ÉCOSSE B3H 1A1                  | HALIFAX       | NS | B3H 1A1",
                    "MONCTON NOUVEAU-BRUNSWICK E1C 1A1                | MONCTON       | NB | E1C 1A1",
                    "MONCTON NOUVEAU BRUNSWICK                        | MONCTON       | NB | ''",
                    "YELLOWKNIFE TERRITOIRES DU NORD-OUEST X1A 1A1    | YELLOWKNIFE   | NT | X1A 1A1",
                    "YELLOWKNIFE TERRITOIRES DU NORD OUEST            | YELLOWKNIFE   | NT | ''",
                    "CHARLOTTETOWN ÎLE-DU-PRINCE-ÉDOUARD C1A 1A1      | CHARLOTTETOWN | PE | C1A 1A1",
                    "CHARLOTTETOWN ILE DU PRINCE EDOUARD              | CHARLOTTETOWN | PE | ''",
                    "VANCOUVER COLOMBIE-BRITANNIQUE V6B 1A1           | VANCOUVER     | BC | V6B 1A1",
                    "GANDER TERRE-NEUVE-ET-LABRADOR A1V 1A1           | GANDER        | NL | A1V 1A1",
                    "GANDER TERRE NEUVE ET LABRADOR                   | GANDER        | NL | ''"
                })
        @DisplayName("Canada Post's French province names are read as the province")
        void shouldReadFrenchProvinceNames(String region, String city, String province, String postalCode) {
            var c = parser.parseAddress("JOHN SMITH\n123 MAIN ST\n" + region).components();
            assertThat(c.municipality()).isEqualTo(city);
            assertThat(c.province()).isEqualTo(province);
            assertThat(c.postalCode()).isEqualTo(postalCode);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Canada Post's list
                    "123 CHILTON SUBDIV        | CHILTON         | SUBDIV",
                    "123 SCOTCH CRNRS          | SCOTCH          | CRNRS",
                    "123 TOMS TRNABT           | TOMS            | TRNABT",
                    "123 BEARSPAW PLAT         | BEARSPAW        | PLAT",
                    "123 BROOK LMTS            | BROOK           | LMTS",
                    "123 HARBOUR EXPY          | HARBOUR         | EXPY",
                    "123 HARBOUR EXPRESSWAY    | HARBOUR         | EXPRESSWAY",
                    "123 STAFF HOUSE GRNDS     | STAFF HOUSE     | GRNDS",
                    "123 LANGLEY BY-PASS     | LANGLEY         | BY-PASS",
                    "123 APPLE ORCH            | APPLE           | ORCH",
                    "123 BIRCH THICK           | BIRCH           | THICK",
                    "123 MISTY MOOR             | MISTY           | MOOR",
                    // The register's types that Canada Post does not list
                    "123 MITCHELLS CRSSRD      | MITCHELLS       | CRSSRD",
                    "123 FIRESIDE BURROW       | FIRESIDE        | BURROW",
                    "123 WESTWOOD TRACE       | WESTWOOD        | TRACE",
                    "123 EASTMAN GTWY          | EASTMAN         | GTWY",
                    "123 FLOURISH HEIGHT       | FLOURISH        | HEIGHT"
                })
        @DisplayName("Street types from Canada Post's list and the register are read after the name")
        void shouldReadNewTypesAfterName(String line, String name, String type) {
            assertStreet(parse(line), name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 PROM PATON                  | PATON                   | PROM       | ''",
                    "123 PROM. RIVERSIDE              | RIVERSIDE               | PROM       | ''",
                    "123 PROM DE LA POINTE            | DE LA POINTE            | PROM       | ''",
                    "123 PASS DU MOULIN               | DU MOULIN               | PASS       | ''",
                    "123 ESPL RAVEL                   | RAVEL                   | ESPL       | ''",
                    "123 CDS DES PINS                 | DES PINS                | CDS        | ''",
                    "123 PLAT CLÉMENT-FLEURY          | CLÉMENT-FLEURY          | PLAT       | ''",
                    "123 CUL-DE-SAC DES PINS          | DES PINS                | CUL-DE-SAC | ''",
                    "123 CARREFOUR DES ÉRABLES        | DES ÉRABLES            | CARREFOUR  | ''",
                    "123 CARREF DU PARC               | DU PARC                 | CARREF     | ''",
                    "123 ÉCH DES LAURENTIDES          | DES LAURENTIDES         | ÉCH        | ''",
                    "123 ÉCHANGEUR TURCOT             | TURCOT                  | ÉCHANGEUR  | ''",
                    "123 ECH DES LAURENTIDES          | DES LAURENTIDES         | ECH        | ''",
                    "123 ECHANGEUR TURCOT             | TURCOT                  | ECHANGEUR  | ''",
                    "123 RDPT DES PATRIOTES           | DES PATRIOTES           | RDPT       | ''",
                    "123 ROND-POINT DES PATRIOTES     | DES PATRIOTES           | ROND-POINT | ''",
                    "123 DESSTE CHOMEDEY O           | CHOMEDEY                | DESSTE     | O",
                    "123 AUT. FÉLIX-LECLERC         | FÉLIX-LECLERC           | AUT        | ''",
                    "123 AUT 40                       | 40                      | AUT        | ''"
                })
        @DisplayName("French street types from Canada Post's list and the register are read in front of the name")
        void shouldReadNewFrenchTypesFirst(String line, String name, String type, String direction) {
            assertStreet(parse(line), name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Rue du Carrefour, written without its type
                    "123 DU CARREFOUR     | DU CARREFOUR  | ''",
                    // After another French type, CARREFOUR and ROND-POINT are the name (Route du Carrefour)
                    "123 RUE CARREFOUR    | CARREFOUR     | RUE",
                    "123 BOULEVARD CARREFOUR | CARREFOUR | BOULEVARD",
                    "123 RUE CARREF       | CARREF        | RUE",
                    "123 AVENUE ROND-POINT | ROND-POINT   | AVENUE",
                    "123 DU CARREF        | DU CARREF     | ''",
                    "123 DE LA PROMENADE  | DE LA PROMENADE | ''",
                    // In Quebec a type shared with English too
                    "123 DU BOULEVARD     | DU BOULEVARD  | ''"
                })
        @DisplayName(
                "A French type word after nothing but linking words, or after another French type, is part of the name")
        void shouldKeepTypeAfterLinkingWordsInName(String line, String name, String type) {
            assertStreet(parse(line), name, type, "");
        }

        @Test
        @DisplayName("Outside Quebec, a type shared with English after a linking word is still the type")
        void shouldReadSharedTypeAfterLinkingWordOutsideQuebec() {
            var c = parser.parseAddress("JOHN SMITH\n123 DU BOULEVARD\nBARRIE ON L4N 1A1")
                    .components();
            assertStreet(c, "DU", "BOULEVARD", "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Register streets named Pass, Prom and Carrefour: the English type at the end is the type
                    "123 PASS COURT          | PASS       | COURT",
                    "123 PASS CREEK RD    | PASS CREEK | RD",
                    "123 PASS CRT          | PASS       | CRT",
                    "123 PROM ST           | PROM       | ST",
                    "123 CARREFOUR BOUL.  | CARREFOUR  | BOUL",
                    "123 CAMPUS DR         | CAMPUS     | DR",
                    "123 PROM HILL RD      | PROM HILL  | RD",
                    "123 ESPL VIEW DR      | ESPL VIEW  | DR",
                    "123 CDS RIDGE RD      | CDS RIDGE  | RD",
                    "123 PLAT CREEK RD     | PLAT CREEK | RD",
                    // Prom la Fontaine Drive in New Brunswick
                    "8 PROM LA FONTAINE DRIVE | PROM LA FONTAINE | DRIVE",
                    // With no English type at the end the word is the type
                    "123 PASS DU PARC      | DU PARC    | PASS"
                })
        @DisplayName("Outside Quebec, a street named by one of those words keeps its English type")
        void shouldKeepEnglishTypeAfterNewTypeWord(String line, String name, String type) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + "\nBARRIE ON L4N 1A1")
                    .components();
            assertStreet(c, name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Promenade Crescent in Gatineau, as the register writes it. In Quebec the French reading wins:
                    // the register's streets named Pass are in Ontario and British Columbia.
                    "123 PROM CRESCENT / GATINEAU QC J9H 0T2 | CRESCENT | PROM",
                    "123 PROM CRESCENT / GATINEAU J9H 0T2    | CRESCENT | PROM"
                })
        @DisplayName("In Quebec, one of those words before an English type word is still the type")
        void shouldReadSharedTypeFirstInQuebec(String lines, String name, String type) {
            var c = parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n"))
                    .components();
            assertStreet(c, name, type, "");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"STAFF GRNDS", "CARREFOUR LAVAL", "CARREF LAVAL"})
        @DisplayName("Beside a PO box, a name that ends with GRNDS or starts with CARREFOUR is a name")
        void shouldKeepNameBesideBox(String name) {
            for (String lines : List.of(name + " / PO BOX 100", "PO BOX 100 / " + name)) {
                var c = parse(lines);
                assertThat(c.careOf()).as(lines).isEqualTo(name);
                assertStreet(c, "", "", "");
                assertThat(c.postalBoxNumber()).isEqualTo("100");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // ÎLE: the register has streets named Île X with no type (Île Frigon)
                    "123 ÎLE BELL              | ÎLE BELL          | ''         | ''",
                    // SUBDIVISION: the register has a street named X Subdivision with no type
                    "123 SNYE SUBDIVISION      | SNYE SUBDIVISION  | ''         | ''",
                    // C, Canada Post's French Centre: a single letter, nearly always a unit
                    "123 4E RANG C             | 4E RANG C         | ''         | ''",
                    // VIA: the register writes these streets with VIA in the name (Via Teodoro)
                    "123 VIA TEODORO            | VIA TEODORO       | ''         | ''",
                    // Before a name these start real names whose type was left off
                    "123 ESPLANADE            | ESPLANADE         | ''         | ''",
                    "123 PLATEAU OUIMET        | PLATEAU OUIMET    | ''         | ''",
                    "123 POINTE LANGLOIS        | POINTE LANGLOIS   | ''         | ''",
                    "123 CENTRE DUPUIS         | CENTRE DUPUIS     | ''         | ''",
                    // Register types that far more register streets have as a word of their name
                    "123 PRASAD UNION          | PRASAD UNION      | ''         | ''",
                    "123 MADELENE BAIE         | MADELENE BAIE     | ''         | ''",
                    "123 CRANE LAKE WATER ACCESS | CRANE LAKE WATER ACCESS | ''   | ''",
                    "123 DU LAC-BIBITE RIVE    | DU LAC-BIBITE RIVE | ''        | ''",
                    "123 JOHN NEIL GEORGE BROOK | JOHN NEIL GEORGE BROOK | ''    | ''",
                    "123 EAGLE SUMMIT          | EAGLE SUMMIT      | ''         | ''",
                    // CROSSROAD is on neither list; the register writes such streets with no type
                    "123 LUCKS CROSSROAD       | LUCKS CROSSROAD   | ''         | ''",
                    // CAMPUS and GROUNDS: no register street has either as its type; they end names of places
                    "123 FRANCFORT CAMPUS       | FRANCFORT CAMPUS  | ''         | ''",
                    "123 FAIR GROUNDS          | FAIR GROUNDS      | ''         | ''"
                })
        @DisplayName("Known limit: these words are not read as a street type")
        void shouldStillNotReadTheseWordsAsTypes(String line, String name, String type, String direction) {
            assertStreet(parse(line), name, type, direction);
        }

        @Test
        @DisplayName("Known limit: PLAT at the end of a French name written without its hyphen is read as the type")
        void shouldReadPlatAtEndOfNameAsType() {
            // Chemin du Rapide-Plat Nord, written without DU, the type or the hyphen
            assertStreet(parse("123 RAPIDE PLAT NORD"), "RAPIDE", "PLAT", "NORD");
        }

        @Test
        @DisplayName("Known limit: SO is read as southwest in an English address, where it may mean south")
        void shouldReadSoAsSouthwestInEnglishAddress() {
            // SO here is an old short form of SOUTH, but SO is read as Canada Post's Sud-Ouest everywhere
            AddressComponents c = parser.parseAddress("JOHN SMITH\n123 MAPLE ROAD SO\nTRURO NS B2N 1A1")
                    .components();
            assertStreet(c, "MAPLE", "ROAD", "SO");
        }

        private AddressComponents parse(String lines) {
            return parser.parseAddress("JOHN SMITH\n" + lines.replace(" / ", "\n") + "\nMONTRÉAL QC H2X 1Y4")
                    .components();
        }

        private void assertStreet(AddressComponents c, String name, String type, String direction) {
            assertThat(c.streetName()).isEqualTo(name == null ? "" : name);
            assertThat(c.streetType()).isEqualTo(type == null ? "" : type);
            assertThat(c.streetDirection()).isEqualTo(direction == null ? "" : direction);
        }
    }

    private void assertStreet(
            String address, AddressComponents c, String number, String name, String type, String direction) {
        assertThat(c.streetNumber()).as("number, %s", address).isEqualTo(number);
        assertThat(c.streetName()).as("name, %s", address).isEqualTo(name);
        assertThat(c.streetType()).as("type, %s", address).isEqualTo(type == null ? "" : type);
        assertThat(c.streetDirection()).as("direction, %s", address).isEqualTo(direction == null ? "" : direction);
    }

    @Nested
    @DisplayName("Street Type Joined To Its Number, And A Street Named By A Number Alone")
    class JoinedStreetTypeTests {

        private static final List<String> LAYOUTS = List.of(
                "%s, EDMONTON AB T5J 0H1",
                "%s, EDMONTON, AB T5J 0H1",
                "%s\nEDMONTON AB T5J 0H1",
                "JOHN SMITH, %s, EDMONTON AB T5J 0H1",
                "JOHN SMITH\n%s, EDMONTON AB T5J 0H1",
                "JOHN SMITH\n%s\nEDMONTON\nAB\nT5J 0H1");

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "10123 99ST         | 99  | ST     |    |",
                    "10123 99st         | 99  | ST     |    |",
                    "10123 99St.        | 99  | ST     |    |",
                    "10123 99AVE        | 99  | AVE    |    |",
                    "10123 99AV         | 99  | AV     |    |",
                    "10123 99AVENUE     | 99  | AVENUE |    |",
                    "10123 99STREET     | 99  | STREET |    |",
                    "10123 99ST NW      | 99  | ST     | NW |",
                    "10123 99ST N.W.    | 99  | ST     | N.W. |",
                    "10123 99AVE SW     | 99  | AVE    | SW |",
                    // The street's number may have a letter
                    "10123 99AST        | 99A | ST     |    |",
                    "10123 99ASTREET    | 99A | STREET |    |",
                    "10123 99AAVE NW    | 99A | AVE    | NW |",
                    // A hyphen before the street, and a comma
                    "10123 - 99ST       | 99  | ST     |    |",
                    "10123-99ST         | 99  | ST     |    |",
                    "10123, 99ST        | 99  | ST     |    |",
                    // A unit in front or after
                    "APT 4, 10123 99ST  | 99  | ST     |    | 4",
                    "APT 4 10123 99ST   | 99  | ST     |    | 4",
                    "4-10123 99ST       | 99  | ST     |    | 4",
                    "10123 99ST APT 4   | 99  | ST     |    | 4",
                    "10123 99ST, APT 4  | 99  | ST     |    | 4",
                    "10123 99ST - APT 4 | 99  | ST     |    | 4",
                    "10123 99ST APT BSMT | 99 | ST     |    | BSMT",
                    "10123 99ST NW #APT4 | 99 | ST     | NW | 4",
                    // 21 St and 111 St in Alberta
                    "10123 21ST         | 21  | ST     |    |",
                    "10123 111ST        | 111 | ST     |    |"
                })
        @DisplayName("A type written against the street's number is the type, in every layout")
        void shouldReadJoinedType(String street, String name, String type, String direction, String unit) {
            for (String layout : LAYOUTS) {
                String address = layout.formatted(street);
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, "10123", name, type, direction);
                assertThat(c.unitNumber()).as(address).isEqualTo(unit == null ? "" : unit);
                assertThat(c.municipality()).as(address).isEqualTo("EDMONTON");
                assertThat(c.province()).as(address).isEqualTo("AB");
                assertThat(c.addressee()).as(address).isEqualTo(address.startsWith("JOHN") ? "JOHN SMITH" : "");
            }
        }

        @Test
        @DisplayName("A joined type gives the same result as one written with a space, whatever is around it")
        void shouldReadJoinedTypeLikeSpacedOne() {
            List<String> around = List.of(
                    "%d %s\nEDMONTON AB T5J 0H1",
                    "%d %s, EDMONTON AB T5J 0H1",
                    "%d %s, 200, EDMONTON AB T5J 0H1",
                    "%d %s, MAPLE COURT, EDMONTON AB T5J 0H1",
                    "%d - %s NW\nEDMONTON AB T5J 0H1",
                    "%d %s SW UNIT 12\nEDMONTON AB T5J 0H1",
                    "SUITE 300\n%d %s\nEDMONTON AB T5J 0H1",
                    "%d %s APT 4 BUZZER 12\nEDMONTON AB T5J 0H1",
                    "JOHN SMITH\nA308-%d %s\nEDMONTON AB T5J 0H1",
                    "JOHN SMITH\nC/O JANE DOE\n%d %s\nPO BOX 100\nEDMONTON AB T5J 0H1",
                    "ACME WIDGETS\n%d %s\nEDMONTON AB T5J 0H1",
                    "%d\n%s\nEDMONTON AB T5J 0H1");
            Random random = new Random(143);
            for (int i = 0; i < 2_000; i++) {
                String number =
                        1 + random.nextInt(250) + List.of("", "", "", "A").get(random.nextInt(4));
                String type = List.of("ST", "AVE", "AV", "STREET", "AVENUE").get(random.nextInt(5));
                String address = around.get(random.nextInt(around.size()));
                int civic = 100 + random.nextInt(20_000);
                var joined = parser.parseAddress(address.formatted(civic, number + type));
                var spaced = parser.parseAddress(address.formatted(civic, number + " " + type));
                assertThat(joined.components())
                        .as(address.formatted(civic, number + type))
                        .isEqualTo(spaced.components());
            }
        }

        @ParameterizedTest(name = "{0}, {1}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Alberta and the Northwest Territories write a plain number
                    "21ST    | CALGARY AB          | 21   | ST | ''",
                    "1ST SW  | CALGARY AB          | 1    | ST | SW",
                    "21ST    | YELLOWKNIFE NT      | 21   | ST | ''",
                    // With no province written, the postal code gives it
                    "21ST    | CALGARY T2P 1J9     | 21   | ST | ''",
                    "101ST   | SURREY V3T 1A1      | 101  | ST | ''",
                    "21ST    | TORONTO M5V 2Y7     | 21ST | '' | ''",
                    // The province written in full
                    "21ST    | CALGARY ALBERTA     | 21   | ST | ''",
                    // British Columbia: a plain number from 100 up, or with one of these directions
                    "101ST   | SURREY BC           | 101  | ST | ''",
                    "21ST NW | SALMON ARM BC       | 21   | ST | NW",
                    "21ST SOUTHEAST | SALMON ARM BC | 21  | ST | SOUTHEAST",
                    "21ST E  | NORTH VANCOUVER BC  | 21ST | '' | E",
                    // The ordinal everywhere else
                    "21ST    | TORONTO ON          | 21ST | '' | ''",
                    "101ST   | TORONTO ON          | 101ST | '' | ''",
                    "1ST     | TORONTO ON          | 1ST  | '' | ''",
                    "21ST E  | SASKATOON SK        | 21ST | '' | E",
                    // 11, 12 and 13 take TH, and so does 99: ST is the type in any province
                    "11ST    | TORONTO ON          | 11   | ST | ''",
                    "111ST   | TORONTO ON          | 111  | ST | ''",
                    "99ST    | TORONTO ON          | 99   | ST | ''",
                    "22ST    | SASKATOON SK        | 22   | ST | ''",
                    // No ordinal ends with these: a type in any province
                    "21AVE   | TORONTO ON          | 21   | AVE | ''",
                    "21STREET | TORONTO ON         | 21   | STREET | ''",
                    // RD is an ordinal's ending and not Road
                    "3RD     | CALGARY AB          | 3RD  | '' | ''",
                    "22ND    | CALGARY AB          | 22ND | '' | ''",
                    "24TH    | CALGARY AB          | 24TH | '' | ''"
                })
        @DisplayName("21ST is 21 St where the province writes its streets so, and the ordinal elsewhere")
        void shouldReadOrdinalByProvince(String street, String city, String name, String type, String direction) {
            for (String address : List.of("123 " + street + ", " + city, "JOHN SMITH\n123 " + street + "\n" + city)) {
                assertStreet(address, parser.parseAddress(address).components(), "123", name, type, direction);
            }
        }

        @Test
        @DisplayName("With no province and no postal code, 21ST is the ordinal")
        void shouldKeepOrdinalWithoutProvince() {
            var c = parser.parseAddress("123 21ST\nCALGARY").components();
            assertStreet("123 21ST", c, "123", "21ST", "", "");
            assertThat(c.municipality()).isEqualTo("CALGARY");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 21ST AVE          | 21ST    | AVE",
                    "10123 99ST ST         | 99ST    | ST",
                    "123 1ST ST            | 1ST     | ST",
                    "123 21ST STREET       | 21ST    | STREET",
                    "123 99ST PARK RD      | 99ST PARK | RD",
                    // An ordinary word in front
                    "123 OLD 99ST          | OLD 99ST | ''",
                    // EST is a direction
                    "123 99EST             | 99EST   | ''"
                })
        @DisplayName("With another word of the street after it or in front, the word stays whole")
        void shouldKeepWordWhole(String street, String name, String type) {
            for (String layout : List.of("%s, EDMONTON AB", "%s\nEDMONTON AB")) {
                String address = layout.formatted(street);
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, street.substring(0, street.indexOf(' ')), name, type, "");
                assertThat(c.municipality()).as(address).isEqualTo("EDMONTON");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "1ST CHOICE AUTO CENTRE / 100 KING ST W | 1ST CHOICE AUTO CENTRE | '' | ''",
                    "99ST PIZZA / 100 KING ST W             | 99ST PIZZA             | '' | ''",
                    "5AVE BAKERY / 100 KING ST W            | 5AVE BAKERY            | '' | ''",
                    "CLUB 99AVE / 100 KING ST W             | CLUB 99AVE             | '' | ''",
                    "JOHN SMITH / CLUB 99AVE / 100 KING ST W | JOHN SMITH            | CLUB 99AVE | ''",
                    "JOHN SMITH / C/O 99AVE / 100 KING ST W | JOHN SMITH             | 99AVE | ''",
                    "JOHN SMITH / 99ST / 100 KING ST W      | JOHN SMITH             | 99ST | ''",
                    "3RD FL / 100 KING ST W                 | ''                     | '' | 3",
                    "21ST FLOOR / 100 KING ST W             | ''                     | '' | 21",
                    "21ST FLOOR SUITE 9 / 100 KING ST W     | ''                     | '' | 9",
                    "21ST FLOOR 100 KING ST W               | ''                     | '' | 21",
                    "APT 99ST / 100 KING ST W               | ''                     | '' | 99ST"
                })
        @DisplayName("Names are returned as written, and a floor is a floor, in Alberta too")
        void shouldKeepNamesAndFloors(String lines, String addressee, String careOf, String unit) {
            String address = lines.replace(" / ", "\n") + "\nCALGARY AB T2P 1J9";
            var c = parser.parseAddress(address).components();
            assertStreet(address, c, "100", "KING", "ST", "W");
            assertThat(c.addressee()).isEqualTo(addressee);
            assertThat(c.careOf()).isEqualTo(careOf);
            assertThat(c.unitNumber()).isEqualTo(unit);
        }

        @Test
        @DisplayName("A crossing named on its own line does not replace the street")
        void shouldNotReadCrossingAsStreet() {
            String address = "123 MAPLE PARK NW\n99ST AND 100AVE\nEDMONTON AB T5J 0H1";
            var c = parser.parseAddress(address).components();
            assertStreet(address, c, "123", "MAPLE", "PARK", "NW");
            assertThat(c.addressee()).isEqualTo("99ST AND 100AVE");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "1234AV DU PARC / MONTRÉAL QC H2X 1Y4      | 1234   | DU PARC | AV     | ''",
                    "1234AV DU PARC, MONTRÉAL QC H2X 1Y4       | 1234   | DU PARC | AV     | ''",
                    "1234AVENUE DU PARC / MONTRÉAL H2X 1Y4     | 1234   | DU PARC | AVENUE | ''",
                    "4-1234AVE DU PARC / MONTRÉAL QC H2X 1Y4   | 1234   | DU PARC | AVE    | 4",
                    // Rue St-Denis without its type or hyphen: ST is Saint there
                    "123ST DENIS / MONTRÉAL QC H2X 1Y4         | 123ST  | DENIS   | ''     | ''",
                    // Outside Quebec the name comes first, so the word is left whole
                    "1234AV DU PARC / TORONTO ON M5V 2Y7       | 1234AV | DU PARC | ''     | ''"
                })
        @DisplayName("In Quebec an avenue word joined to the street number is the type, with the name after it")
        void shouldReadFrenchTypeJoinedToStreetNumber(
                String lines, String number, String name, String type, String unit) {
            var c = parser.parseAddress(lines.replace(" / ", "\n")).components();
            assertStreet(lines, c, number, name, type, "");
            assertThat(c.unitNumber()).isEqualTo(unit);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 99A             | 123     | 99A  |",
                    "123 100             | 123     | 100  |",
                    "123 4B              | 123     | 4B   |",
                    "123 2E              | 123     | 2E   |",
                    "123 3RD             | 123     | 3RD  |",
                    "123 21ST            | 123     | 21ST |",
                    "123 - 21ST          | 123     | 21ST |",
                    "123A 100            | 123A    | 100  |",
                    "123 1/2 99A         | 123 1/2 | 99A  |",
                    "4-123 99A           | 123     | 99A  | 4",
                    "APT 4 123 99A       | 123     | 99A  | 4",
                    "APT 4, 123 99A      | 123     | 99A  | 4",
                    "123 99A, APT 4      | 123     | 99A  | 4",
                    // The type words that are not split: the city is right all the same
                    "123 99BLVD          | 123     | 99BLVD |",
                    // A comma between the street number and the ordinal
                    "123, 21ST           | 123     | 21ST |",
                    "123, 2E             | 123     | 2E   |",
                    "123, 21ST, APT 4    | 123     | 21ST | 4",
                    "123 APT 4, 3RD      | 123     | 3RD  | 4",
                    "APT 4, 123, 3RD     | 123     | 3RD  | 4"
                })
        @DisplayName("A street number and one more number are the street when a comma comes before the city")
        void shouldReadNumberAsStreetName(String street, String number, String name, String unit) {
            for (String layout : List.of(
                    "%s, TORONTO ON M5V 2Y7",
                    "%s, TORONTO, ON M5V 2Y7",
                    "JOHN SMITH, %s, TORONTO ON M5V 2Y7",
                    "JOHN SMITH\n%s, TORONTO ON M5V 2Y7")) {
                String address = layout.formatted(street);
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, number, name, "", "");
                assertThat(c.unitNumber()).as(address).isEqualTo(unit == null ? "" : unit);
                assertThat(c.municipality()).as(address).isEqualTo("TORONTO");
                assertThat(c.addressee()).as(address).isEqualTo(address.startsWith("JOHN") ? "JOHN SMITH" : "");
            }
        }

        @Test
        @DisplayName("A street number on the line above an ordinal is its street number")
        void shouldReadNumberAboveOrdinal() {
            for (String below : List.of("", "PO BOX 100\n", "ACME WIDGETS\n", "APT 4\n")) {
                String address = "JOHN SMITH\n123\n21ST\n" + below + "TORONTO ON M5V 2Y7";
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, "123", "21ST", "", "");
                assertThat(c.municipality()).as(address).isEqualTo("TORONTO");
            }
        }

        @Test
        @DisplayName("A city with a street word in its name is not the type of the numbered street before it")
        void shouldReadNumberAsStreetBeforeCityWithStreetWord() {
            for (String address : List.of(
                    "123 21ST, BARRYS BAY ON K0J 1B0",
                    "123 21ST, BARRYS BAY, ON K0J 1B0",
                    "JOHN SMITH, 123 21ST, BARRYS BAY, ON, K0J 1B0",
                    "123, 21ST, BARRYS BAY ON K0J 1B0",
                    "JOHN SMITH\n123\n21ST\nBARRYS BAY ON K0J 1B0")) {
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, "123", "21ST", "", "");
                assertThat(c.municipality()).as(address).isEqualTo("BARRYS BAY");
            }
        }

        @Test
        @DisplayName("An ordinal is not a street of its own before its type, or beside another street")
        void shouldNotReadOrdinalAsStreetBesideTypeOrStreet() {
            String type = "123, 28TH, AVENUE, MONTRÉAL QC H2X 1Y4";
            assertStreet(type, parser.parseAddress(type).components(), "123", "28TH", "AVENUE", "");
            String above = "123\n21ST\nMAIN ST\nTORONTO ON M5V 2Y7";
            assertThat(parser.parseAddress(above).components().streetName()).isEqualTo("MAIN");
            for (String floor :
                    List.of("1ST FL N\n3RD\nTORONTO ON M5V 2Y7", "20TH FLOOR 2200\n3RD\nTORONTO ON M5V 2Y7")) {
                assertThat(parser.parseAddress(floor).components().streetNumber())
                        .as(floor)
                        .isEqualTo("3RD");
            }
            String beside = "100 KING ST W\n4\n2E\nTORONTO ON M5V 2Y7";
            var c = parser.parseAddress(beside).components();
            assertThat(c.streetName()).isEqualTo("KING");
            assertThat(c.streetDirection()).isEqualTo("W");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "100 KING ST W, 4 5B, TORONTO ON M5V 2Y7                | 100 | KING   | ST   | W",
                    "JOHN SMITH / 100 KING ST W / 5B 323, TORONTO ON M5V 2Y7 | 100 | KING  | ST   | W",
                    "100 KING ST W / 13MP 302, TORONTO ON M5V 2Y7           | 100 | KING   | ST   | W",
                    "THE WEST MALL, 555 208, TORONTO ON M5V 2Y7              | ''  | THE WEST | MALL | ''"
                })
        @DisplayName("Beside a street, a number and a number are not the street")
        void shouldNotReadTwoNumbersBesideStreet(
                String lines, String number, String name, String type, String direction) {
            var c = parser.parseAddress(lines.replace(" / ", "\n")).components();
            assertStreet(lines, c, number, name, type, direction);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "JOHN SMITH / 10123 99ST, EDMONTON AB T5J 0H1 | true",
                    "JOHN SMITH / 10123 99A, EDMONTON AB T5J 0H1  | true",
                    "JOHN SMITH / 123 100, EDMONTON AB T5J 0H1    | true",
                    "JOHN SMITH / 123, EDMONTON AB T5J 0H1        | false",
                    "JOHN SMITH / 4-123A, EDMONTON AB T5J 0H1     | false",
                    "JOHN SMITH / 416-555-1234, EDMONTON AB T5J 0H1 | false",
                    "JOHN SMITH / EDMONTON AB T5J 0H1             | false"
                })
        @DisplayName("Strict parsing accepts these streets, and still rejects an address with no street")
        void shouldAcceptOnlyStreetsInStrictParsing(String lines, boolean accepted) {
            assertThat(parser.parseAddress(lines.replace(" / ", "\n"), ParsingStrategy.STRICT)
                            .successful())
                    .isEqualTo(accepted);
        }

        @Test
        @DisplayName("Known limit: in British Columbia, 21ST with no other sign is the ordinal")
        void shouldKeepOrdinalBelowHundredInBritishColumbia() {
            String address = "123 21ST, VERNON BC V1T 1A1";
            assertStreet(address, parser.parseAddress(address).components(), "123", "21ST", "", "");
        }

        @Test
        @DisplayName("Known limit: 21ST is the ordinal when the postal code is alone on the line above the city")
        void shouldKeepOrdinalWithPostalCodeAboveCity() {
            String address = "123 21ST\nT2P 1J9\nCALGARY";
            var c = parser.parseAddress(address).components();
            assertStreet(address, c, "123", "21ST", "", "");
            assertThat(c.province()).isEqualTo("AB");
        }

        @Test
        @DisplayName("Known limit: a numbered street with no street number gives its number as the street number")
        void shouldReadNumberedStreetWithoutStreetNumber() {
            for (String street : List.of("99ST", "99 ST")) {
                String box = street + "\nPO BOX 100\nEDMONTON AB T5J 0H1";
                var c = parser.parseAddress(box).components();
                assertStreet(box, c, "99", "ST", "", "");
                assertThat(c.postalBoxNumber()).isEqualTo("100");
                String alone = "JOHN SMITH\n" + street + "\nEDMONTON AB T5J 0H1";
                assertThat(parser.parseAddress(alone, ParsingStrategy.STRICT).successful())
                        .as(alone)
                        .isTrue();
            }
        }

        @Test
        @DisplayName("Known limit: a street number joined to ST, with a comma before a French street, loses the street")
        void shouldLoseFrenchStreetAfterNumberJoinedToSt() {
            for (String number : List.of("123ST", "123 ST")) {
                String address = number + ", RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4";
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, "123", "ST", "", "");
                assertThat(c.municipality()).isEqualTo("RUE PRINCIPALE MONTRÉAL");
            }
        }

        @Test
        @DisplayName("Known limit: in Quebec, a name that starts with a joined avenue word is lost beside the street")
        void shouldLoseNameStartingWithJoinedAvenueWordInQuebec() {
            String address = "5AVE BAKERY\n100 RUE PRINCIPALE\nMONTRÉAL QC H2X 1Y4";
            var c = parser.parseAddress(address).components();
            assertStreet(address, c, "100", "PRINCIPALE", "RUE", "");
            assertThat(c.addressee()).isEmpty();
        }

        @Test
        @DisplayName("Known limit: two numbers and a comma before a French street stay in the number and the name")
        void shouldKeepTwoNumbersBeforeFrenchStreet() {
            assertStreetName("123 4B, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4", "123", "4B RUE PRINCIPALE");
            assertStreetName("123 125, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4", "123", "125 RUE PRINCIPALE");
            // French writes 1250 with a space (#145)
            assertStreetName("1 250, RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4", "1", "250 RUE PRINCIPALE");
            assertStreetName("1 250 RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4", "1", "250 RUE PRINCIPALE");
        }

        @Test
        @DisplayName("Known limit: a hyphen before a number with a letter, and a comma before the city, is not read")
        void shouldNotReadHyphenBeforeNumberWithLetter() {
            var c = parser.parseAddress("10123 - 99A, EDMONTON AB T5J 0H1").components();
            assertThat(c.streetNumber()).isEmpty();
            assertThat(c.municipality()).isEmpty();
        }

        @Test
        @DisplayName("Known limit: a direction or BASEMENT between commas after the street joins the city (#144)")
        void shouldJoinDirectionAfterCommaToCity() {
            for (String street : List.of("10123 99ST", "10123 99 ST")) {
                for (String word : List.of("NW", "BASEMENT")) {
                    String address = street + ", " + word + ", EDMONTON AB T5J 0H1";
                    var c = parser.parseAddress(address).components();
                    assertStreet(address, c, "10123", "99", "ST", "");
                    assertThat(c.municipality()).isEqualTo(word + " EDMONTON");
                }
            }
        }

        private void assertStreetName(String address, String number, String name) {
            var c = parser.parseAddress(address).components();
            assertThat(c.streetNumber()).as(address).isEqualTo(number);
            assertThat(c.streetName()).as(address).isEqualTo(name);
        }
    }

    @Nested
    @DisplayName("City, Province And Postal Code, Read From The End")
    class RegionFromTheEndTests {

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "CALGARY\\nAB T2P 1J9",
                    "CALGARY AB\\nT2P 1J9",
                    "CALGARY\\nAB\\nT2P 1J9",
                    "CALGARY\\nT2P 1J9\\nAB",
                    "CALGARY\\nALBERTA\\nT2P 1J9\\nCANADA",
                    "CALGARY\\nALTA.\\nT2P 1J9",
                    "T2P 1J9 CALGARY AB",
                    "AB T2P 1J9 CALGARY",
                    "CALGARY, AB, T2P 1J9",
                    "CALGARY,\\nAB, T2P 1J9, CANADA"
                })
        @DisplayName("The breaks between the city, the province and the postal code do not matter")
        void shouldFindRegionWhateverTheBreaks(String region) {
            String lines = region.replace("\\n", "\n");
            for (String address : List.of(
                    "JOHN SMITH\n123 MAIN ST\nAPT 4\n" + lines,
                    "JOHN SMITH\n123 MAIN ST, APT 4\n" + lines,
                    "JOHN SMITH\n123 MAIN ST, APT 4, " + lines,
                    "JOHN SMITH, 123 MAIN ST, APT 4, " + lines)) {
                var c = parser.parseAddress(address).components();
                assertThat(c.addressee()).as(address).isEqualTo("JOHN SMITH");
                assertThat(c.careOf()).as(address).isEmpty();
                assertThat(c.streetNumber()).as(address).isEqualTo("123");
                assertThat(c.streetName()).as(address).isEqualTo("MAIN");
                assertThat(c.unitNumber()).as(address).isEqualTo("4");
                assertThat(c.municipality()).as(address).isEqualTo("CALGARY");
                assertThat(c.province()).as(address).isEqualTo("AB");
                assertThat(c.postalCode()).as(address).isEqualTo("T2P 1J9");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "CALGARY / AB T2P 1J9                         | CALGARY        |",
                    "JOHN SMITH / PO BOX 100 / CALGARY / AB T2P 1J9 | CALGARY      | JOHN SMITH",
                    "123 RUE DU LAC / QUÉBEC / QC G1R 4P5          | QUÉBEC         |",
                    "5 RUE QUÉBEC / QC G1R 4P5                     |                |",
                    "123 MAIN ST / 100 MILE HOUSE / BC V0K 2E0     | 100 MILE HOUSE |",
                    "123 MAIN ST / GRAND FALLS / NB E3Z 1A1        | GRAND FALLS    |",
                    "123 MAIN ST / T2P 1J9 AB T2P 1J9              |                |",
                    "123 MAIN ST / CALGARY / T2P1J9 AB T2P 1J9     | CALGARY        |",
                    "123 MAIN ST / CALGARY CANADA AREA AB T2P 1J9  | CALGARY        |",
                    "JOHN SMITH / B123 SHORE ROAD ALLOWANCE / AB   |                | JOHN SMITH",
                    "123 MAIN ST / RR 1 BELLEVILLE, ON K8N 4Z1     | RR 1 BELLEVILLE |",
                    "123 MAIN ST / CANADA CREEK NS B0P 1V0         | CANADA CREEK   |",
                    "123 MAIN ST / CANADA CREEK / NS B0P 1V0 / CANADA | CANADA CREEK |",
                    "123 MAIN ST / RM OF DUNDURN / SK S7C 0C3      | RM OF DUNDURN  |"
                })
        @DisplayName("The line next to the province is the city, whatever its words")
        void shouldReadLineNextToProvinceAsCity(String lines, String city, String name) {
            var c = parser.parseAddress(lines.replace(" / ", "\n")).components();
            assertThat(c.municipality()).isEqualTo(city == null ? "" : city);
            assertThat(c.addressee()).isEqualTo(name == null ? "" : name);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "JOHN SMITH\\n123 MAIN ST\\nAB T2P 1J9",
                    "JOHN SMITH\\n123 MAIN ST\\nT2P 1J9",
                    "JOHN SMITH\\n123\\nMAIN ST\\nAB T2P 1J9",
                    "JOHN SMITH\\nMAIN ST\\nAB T2P 1J9",
                    "JOHN SMITH\\nMAIN ST\\nACME WIDGETS LTD\\nAB T2P 1J9"
                })
        @DisplayName("A street or a company's name next to the province is not the city")
        void shouldNotReadStreetOrCompanyAsCity(String address) {
            var c = parser.parseAddress(address.replace("\\n", "\n")).components();
            assertThat(c.municipality()).isEmpty();
            assertThat(c.addressee()).isEqualTo("JOHN SMITH");
            assertThat(c.streetName()).isEqualTo("MAIN");
            assertThat(c.province()).isEqualTo("AB");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"QC G1R 4P5", "G1R 4P5 QC", "G1R 4P5"})
        @DisplayName("A unit after a comma, straight above the province, is the unit and not the city")
        void shouldReadUnitAboveProvinceAsUnit(String region) {
            var c = parser.parseAddress("JOHN SMITH\n123 RUE PRINCIPALE, SUITE 400\n" + region)
                    .components();
            assertThat(c.unitNumber()).isEqualTo("400");
            assertThat(c.streetName()).isEqualTo("PRINCIPALE");
            assertThat(c.municipality()).isEmpty();
            assertThat(c.province()).isEqualTo("QC");
        }

        @Test
        @DisplayName("On one line, a company's name that starts with a complete street is still the name")
        void shouldReadCompanyNamedLikeStreetOnOneLine() {
            var c = parser.parseAddress("21 RUE DU LAC HOLDINGS INC., 123 RUE PRINCIPALE, QUÉBEC QC G1R 4P5")
                    .components();
            assertThat(c.addressee()).isEqualTo("21 RUE DU LAC HOLDINGS INC.");
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEqualTo("PRINCIPALE");
            assertThat(c.municipality()).isEqualTo("QUÉBEC");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"FIRST CANADIAN PLACE", "TOWN CENTRE", "MAPLE COURT", "NORTHERN TOWER", "HARBOUR MALL"})
        @DisplayName("A building's name is not the city, whether the city is written or not")
        void shouldNotReadBuildingAsCity(String building) {
            for (String address : List.of(
                    "JOHN SMITH\n123 MAIN ST\n" + building + "\nON M5V 2Y7",
                    "JOHN SMITH\n123 MAIN ST\n" + building + "\nTORONTO\nON M5V 2Y7",
                    "JOHN SMITH, 123 MAIN ST, " + building + ", ON M5V 2Y7",
                    "JOHN SMITH, 123 MAIN ST, " + building + ", TORONTO ON M5V 2Y7")) {
                var c = parser.parseAddress(address).components();
                assertThat(c.addressee()).as(address).isEqualTo("JOHN SMITH");
                assertThat(c.careOf()).as(address).isEqualTo(building);
                assertStreet(address, c, "123", "MAIN", "ST", "");
                assertThat(c.municipality()).as(address).isEqualTo(address.contains("TORONTO") ? "TORONTO" : "");
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"CARLETON PLACE", "PAIN COURT", "HOLLAND CENTRE", "SHERWOOD PARK"})
        @DisplayName("A city whose name ends like a building's is the city")
        void shouldReadCityNamedLikeBuilding(String city) {
            for (String address : List.of(
                    "JOHN SMITH\n123 MAIN ST\n" + city + "\nON K7C 1A1",
                    "JOHN SMITH\n123 MAIN ST, " + city + "\nON K7C 1A1",
                    "JOHN SMITH, 123 MAIN ST, " + city + ", ON K7C 1A1")) {
                var c = parser.parseAddress(address).components();
                assertThat(c.municipality()).as(address).isEqualTo(city);
                assertThat(c.careOf()).as(address).isEmpty();
                assertStreet(address, c, "123", "MAIN", "ST", "");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123, 102 AVE, EDMONTON AB T2P 1J9          | 102  | AVE    |    |",
                    "123, 102 AVE NW, EDMONTON AB T2P 1J9       | 102  | AVE    | NW |",
                    "123, 21ST AVENUE, EDMONTON AB T2P 1J9      | 21ST | AVENUE |    |",
                    "123, 8E RUE, EDMONTON AB T2P 1J9           | 8E   | RUE    |    |",
                    "123, 4E RANG EST, EDMONTON AB T2P 1J9      | 4E   | RANG   | EST |",
                    "123, 2IÈME BOUL., EDMONTON AB T2P 1J9      | 2IÈME | BOUL  |    |",
                    "APT 4, 123, 102 AVE, EDMONTON AB T2P 1J9   | 102  | AVE    |    | 4",
                    "123, 102 AVE SUITE 4, EDMONTON AB T2P 1J9  | 102  | AVE    |    | 4"
                })
        @DisplayName("A number and a comma before a numbered street is its street number")
        void shouldReadNumberBeforeNumberedStreet(
                String line, String name, String type, String direction, String unit) {
            for (String address : List.of(line, "JOHN SMITH, " + line, "JOHN SMITH\n" + line)) {
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, "123", name, type, direction == null ? "" : direction);
                assertThat(c.unitNumber()).as(address).isEqualTo(unit == null ? "" : unit);
                assertThat(c.municipality()).as(address).isEqualTo("EDMONTON");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 / 102 AVE / EDMONTON AB T2P 1J9             | 102 | AVE | |",
                    "123 / 102 AVE NW, EDMONTON AB T2P 1J9           | 102 | AVE | NW |",
                    "123 / 8E RUE / EDMONTON / AB / T2P 1J9          | 8E  | RUE | |",
                    "4-123 / 102 AVE / EDMONTON AB T2P 1J9           | 102 | AVE | | 4",
                    "APT 4 / 123 / 102 AVE / EDMONTON AB T2P 1J9     | 102 | AVE | | 4",
                    "123 / 102 AVE SUITE 4 / EDMONTON AB T2P 1J9     | 102 | AVE | | 4"
                })
        @DisplayName("A number on the line above a numbered street is its street number")
        void shouldReadNumberAboveNumberedStreet(
                String lines, String name, String type, String direction, String unit) {
            String address = "JOHN SMITH\n" + lines.replace(" / ", "\n");
            var c = parser.parseAddress(address).components();
            assertThat(c.addressee()).isEqualTo("JOHN SMITH");
            assertStreet(address, c, "123", name, type, direction == null ? "" : direction);
            assertThat(c.unitNumber()).isEqualTo(unit == null ? "" : unit);
            assertThat(c.municipality()).isEqualTo("EDMONTON");
        }

        @Test
        @DisplayName("A unit above a numbered street with no street number is not the street number")
        void shouldKeepUnitAboveNumberedStreet() {
            var c = parser.parseAddress("JOHN SMITH\nAPT 4\n102 AVE\nEDMONTON AB T2P 1J9")
                    .components();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.streetNumber()).isNotEqualTo("4");
        }

        @Test
        @DisplayName("A number and a comma before a street with its own number is not the street number")
        void shouldKeepStreetNumberAfterOtherNumber() {
            for (String street : List.of("123 MAIN ST", "123 AVENUE RD")) {
                var c = parser.parseAddress("4, " + street + ", TORONTO ON M5V 2Y7")
                        .components();
                assertThat(c.streetNumber()).as(street).isEqualTo("123");
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "UNIT 4, MAIN ST           | MAIN      | ST     |",
                    "MAIN ST, UNIT 4           | MAIN      | ST     |",
                    "VICTORIA SQUARE, SUITE 4  | VICTORIA  | SQUARE |",
                    "UNIT 4, RUE PRINCIPALE    | PRINCIPALE | RUE   |",
                    "TOWN CENTRE, UNIT 4, MAIN ST | MAIN   | ST     | TOWN CENTRE"
                })
        @DisplayName("On one line, a street with no number beside a unit is the street")
        void shouldReadStreetWithoutNumberBesideUnit(String parts, String name, String type, String addressee) {
            String line = parts + ", TORONTO ON M5V 2Y7";
            for (String address : List.of(line, "JOHN SMITH, " + line, "JOHN SMITH\n" + line)) {
                var c = parser.parseAddress(address).components();
                assertStreet(address, c, "", name, type, "");
                assertThat(c.unitNumber()).as(address).isEqualTo("4");
                assertThat(c.municipality()).as(address).isEqualTo("TORONTO");
                String first = address.startsWith("JOHN") ? "JOHN SMITH" : addressee == null ? "" : addressee;
                assertThat(c.addressee()).as(address).isEqualTo(first);
            }
        }

        @Test
        @DisplayName("After a unit, a city whose name holds a street-type word is the city when no other is written")
        void shouldReadCityWithStreetTypeWordAfterUnit() {
            var c = parser.parseAddress("UNIT 4, THUNDER BAY, ON P7B 1A1").components();
            assertThat(c.unitNumber()).isEqualTo("4");
            assertThat(c.streetName()).isEmpty();
            assertThat(c.municipality()).isEqualTo("THUNDER BAY");
        }

        @Test
        @DisplayName("Known limit: with no city, a name next to the province is read as the city")
        void shouldReadNameNextToProvinceAsCity() {
            var c = parser.parseAddress("123 MAIN ST\nACME WIDGETS\nON M5V 2Y7").components();
            assertThat(c.municipality()).isEqualTo("ACME WIDGETS");
            var street = parser.parseAddress("123, BROADWAY, ON M5V 2Y7").components();
            assertThat(street.streetNumber()).isEqualTo("123");
            assertThat(street.municipality()).isEqualTo("BROADWAY");
        }

        @Test
        @DisplayName(
                "Known limit: after a street number and a comma, a street with no comma before the city joins the city")
        void shouldKeepStreetWithCityWithoutComma() {
            var c = parser.parseAddress("123, RUE PRINCIPALE MONTRÉAL QC H2X 1Y4")
                    .components();
            assertThat(c.streetNumber()).isEqualTo("123");
            assertThat(c.streetName()).isEmpty();
            assertThat(c.municipality()).isEqualTo("RUE PRINCIPALE MONTRÉAL");
        }

        @Test
        @DisplayName(
                "Known limit: on one line, a number alone after a street with its number joins the city or the box")
        void shouldKeepNumberAfterStreetWithCityOrBox() {
            var c = parser.parseAddress("100 KING ST W, 4, TORONTO ON M5V 2Y7").components();
            assertThat(c.streetNumber()).isEqualTo("100");
            assertThat(c.unitNumber()).isEmpty();
            assertThat(c.municipality()).isEqualTo("4 TORONTO");
            var box = parser.parseAddress("100 KING ST W, 4, PO BOX 100, TORONTO ON M5V 2Y7")
                    .components();
            assertThat(box.streetNumber()).isEqualTo("100");
            assertThat(box.addressee()).isEqualTo("4 PO BOX 100");
            assertThat(box.postalBoxNumber()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Names That Start With A Number, And The Street")
    class NumberedNameTests {

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "1234567 CANADA INC",
                    "1234567 ONTARIO LTD",
                    "9123-4567 QUÉBEC INC",
                    "12345 CANADA",
                    "3M CANADA",
                    "7-ELEVEN",
                    "42MIND",
                    "1ST CHOICE AUTO CENTRE",
                    "24 HOUR PET CENTRE",
                    "777 PIZZA & DONAIR",
                    "4 SEASONS SERVICES",
                    "729 STUDIO"
                })
        @DisplayName("Beside a street, a name that starts with a number is a name in every layout")
        void shouldReadNumberedNameBesideStreet(String name) {
            String region = "TORONTO ON M5V 2Y7";
            for (String address : List.of(
                    name + "\n100 KING ST W\n" + region,
                    name + "\nSUITE 400\n100 KING ST W\n" + region,
                    "100 KING ST W\n" + name + "\n" + region,
                    name + ", 100 KING ST W, " + region)) {
                var c = parser.parseAddress(address).components();
                assertThat(c.addressee()).as(address).isEqualTo(name);
                assertStreet(address, c, "100", "KING", "ST", "W");
                assertThat(c.unitNumber()).as(address).isEqualTo(address.contains("SUITE") ? "400" : "");
            }
            var second = parser.parseAddress("JOHN SMITH\n" + name + "\n100 KING ST W\n" + region)
                    .components();
            assertThat(second.addressee()).isEqualTo("JOHN SMITH");
            assertThat(second.careOf()).isEqualTo(name);
            assertStreet(name, second, "100", "KING", "ST", "W");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(
                strings = {
                    "1234567 CANADA INC",
                    "3M CANADA",
                    "7-ELEVEN",
                    "42MIND",
                    "1ST CHOICE AUTO CENTRE",
                    "777 PIZZA & DONAIR",
                    "4 SEASONS SERVICES",
                    "1STEP 2SUCCESS",
                    "8X8 DEVELOPMENT",
                    "2-4-1 PIZZA",
                    "2 4 1 PIZZA",
                    "1 PLUS 2 PIZZA",
                    "5 FRIENDS BAKING FRESH BREAD"
                })
        @DisplayName("Beside a box, a line with a sign of a company's name is a name")
        void shouldReadCompanyNameBesideBox(String name) {
            var c = parser.parseAddress(name + "\nPO BOX 100\nTORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.addressee()).isEqualTo(name);
            assertThat(c.postalBoxNumber()).isEqualTo("100");
            assertStreet(name, c, "", "", "", "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "729 STUDIO              | 729  | STUDIO                |      |",
                    "123 RUE PRINCIPALE      | 123  | PRINCIPALE            | RUE  |",
                    // Words of company names that belong to a French street or a highway
                    "123 BLVD DU QUEBEC      | 123  | BLVD DU QUEBEC        |      |",
                    "123 ONTARIO 6           | 123  | ONTARIO 6             |      |",
                    "123 NOTRE DAME DE GRACE | 123  | NOTRE DAME DE GRACE   |      |",
                    // A street, then a comma and the name of a building: the name is read as its own line
                    "123 MAIN STREET, SMITH & JONES TOWER | 123 | MAIN        | STREET |",
                    // Nothing tells this from a street written without its type
                    "241 PIZZA               | 241  | PIZZA                 |      |"
                })
        @DisplayName("Beside a box, a numbered line with no sign of a company's name is the street")
        void shouldReadNumberedLineBesideBoxAsStreet(
                String line, String number, String name, String type, String direction) {
            var c = parser.parseAddress("JOHN SMITH\n" + line + "\nPO BOX 100\nTORONTO ON M5V 2Y7")
                    .components();
            assertThat(c.addressee()).isEqualTo("JOHN SMITH");
            assertThat(c.postalBoxNumber()).isEqualTo("100");
            assertStreet(line, c, number, name, type, direction);
        }

        @Test
        @DisplayName("With no other line for the street, a name's sign does not take the street away")
        void shouldKeepOnlyNumberedLineAsStreet() {
            for (String line : List.of("8TH CONSESSION WEST", "123KING", "1234 5678 ALBERTA PLC")) {
                var c = parser.parseAddress(line + "\nTORONTO ON M5V 2Y7").components();
                assertThat(c.streetNumber()).as(line).isNotEmpty();
            }
        }

        @Test
        @DisplayName("Known limit: beside a box, a numbered name that ends in a street-type word is the street")
        void shouldStillReadNameWithStreetTypeBesideBoxAsStreet() {
            var c = parser.parseAddress("24 HOUR PET CENTRE\nPO BOX 100\nTORONTO ON M5V 2Y7")
                    .components();
            assertStreet("24 HOUR PET CENTRE", c, "24", "HOUR PET", "CENTRE", "");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "2ND FLOOR 100 KING ST W           | 2 | 100       | KING  | ST | W",
                    "2ND FLOOR, 100 KING ST W          | 2 | 100       | KING  | ST | W",
                    "2ND FLOOR 5-100 KING ST W         | 2 | 5-100     | KING  | ST | W",
                    "2ND FLOOR 1236-1238 QUEEN PL N    | 2 | 1236-1238 | QUEEN | PL | N",
                    // A unit is more exact than a floor
                    "2ND FLOOR, UNIT 1, 100 KING ST W  | 1 | 100       | KING  | ST | W"
                })
        @DisplayName("A floor in front of the street on its line is the unit")
        void shouldReadFloorInFrontOfStreet(
                String line, String unit, String number, String name, String type, String direction) {
            for (String above : List.of("", "JOHN SMITH\n")) {
                var c = parser.parseAddress(above + line + "\nTORONTO ON M5V 2Y7")
                        .components();
                assertThat(c.unitNumber()).isEqualTo(unit);
                assertStreet(line, c, number, name, type, direction);
            }
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 A / MAIN ST            | 123 | MAIN       | ST  |",
                    "123-B / KING ST W          | 123 | KING       | ST  | W",
                    "123 BASEMENT / MAIN ST     | 123 | MAIN       | ST  |",
                    "12B UPPER / MAIN ST        | 12B | MAIN       | ST  |",
                    "123, UNIT-9 / MAIN ST      | 123 | MAIN       | ST  |",
                    // The same street on both lines, with its type on the second
                    "123 HAVEN / HAVEN RD       | 123 | HAVEN      | RD  |",
                    "123 ELMO MAPLE / RUE ELMO-MAPLE | 123 | ELMO-MAPLE | RUE |"
                })
        @DisplayName("A street number on one line and its street on the next are one street")
        void shouldReadStreetSplitOverTwoLines(
                String lines, String number, String name, String type, String direction) {
            var c = parser.parseAddress(lines.replace(" / ", "\n") + "\nTORONTO ON M5V 2Y7")
                    .components();
            assertStreet(lines, c, number, name, type, direction);
            assertThat(c.addressee()).isEmpty();
        }
    }

    /**
     * The table of addresses in issue #99, with the street, unit and name lines written as they are there. The issue
     * gives a city for the last one only, so the others have one added here.
     */
    @Nested
    @DisplayName("The addresses in the table of issue #99")
    class IssueTableTests {

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "24 HOUR PET CENTRE / APT 394 QUEEN ST / TORONTO ON M5V 2Y7 | 24 HOUR PET CENTRE | | 394 | QUEEN | ST | | TORONTO",
                    "100 KING ST W / SUITE 3400 FIRST CANADIAN PLACE / TORONTO ON M5X 1A1 | | 3400 | 100 | KING | ST | W | TORONTO",
                    "9123-4567 QUÉBEC INC / 123 RUE PRINCIPALE / APP 4B / MONTRÉAL QC H2X 1Y4 | 9123-4567 QUÉBEC INC | 4B | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "PH 7 SALON / 965 DES RIVIERES RTE / VAL-DES-MONTS QC J8N 1A1 | PH 7 SALON | | 965 | DES RIVIERES | RTE | | VAL-DES-MONTS",
                    "1236-1238 QUEEN PL N / RM 710D / TORONTO ON M5V 2Y7 | | 710D | 1236-1238 | QUEEN | PL | N | TORONTO",
                    "2200 KINGSWAY / APT 3 BSMT / VANCOUVER BC V5N 2T7 | | 3 | 2200 | KINGSWAY | | | VANCOUVER",
                    "JOHN SMITH, 123 MAIN ST, TORONTO ON M5V 2Y7 | JOHN SMITH | | 123 | MAIN | ST | | TORONTO"
                })
        @DisplayName("Each gives the result in the issue's last column")
        void shouldReadTheIssueTable(
                String address,
                String addressee,
                String unit,
                String number,
                String name,
                String type,
                String direction,
                String municipality) {
            var c = parser.parseAddress(address.replace(" / ", "\n")).components();

            assertThat(c.addressee()).isEqualTo(orEmpty(addressee));
            assertThat(c.unitNumber()).isEqualTo(orEmpty(unit));
            assertThat(c.streetNumber()).isEqualTo(number);
            assertThat(c.streetName()).isEqualTo(name);
            assertThat(c.streetType()).isEqualTo(orEmpty(type));
            assertThat(c.streetDirection()).isEqualTo(orEmpty(direction));
            assertThat(c.municipality()).isEqualTo(municipality);
        }

        private static String orEmpty(String value) {
            return value == null ? "" : value;
        }
    }

    @Nested
    @DisplayName("LOCAL, PIÈCE, SALLE, CHAMBRE, TOUR and ÉDIFICE are unit words when a unit follows (#128)")
    class FrenchUnitWordTests {

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // On a line of its own, after the street or before it
                    "123 RUE PRINCIPALE / LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "LOCAL C-10 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | C-10 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "JEAN ROY / PIÈCE 4B / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | JEAN ROY | | 4B | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "JEAN ROY / 123 RUE PRINCIPALE / PIECE B / MONTRÉAL QC H2X 1Y4 | JEAN ROY | | B | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 MAIN ST W / SALLE 12 / TORONTO ON M5V 2Y7 | | | 12 | 123 | MAIN | ST | W | TORONTO",
                    "123 RUE PRINCIPALE / CHAMBRE 5 / MONTRÉAL QC H2X 1Y4 | | | 5 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / TOUR A / MONTRÉAL QC H2X 1Y4 | | | A | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / ÉDIFICE 2 / MONTRÉAL QC H2X 1Y4 | | | 2 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / LOCAL 12 C.P. 100 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 MAPLE / LOCAL B 12 AILE NORD / MONTRÉAL QC H2X 1Y4 | | | B | 123 | MAPLE | | | MONTRÉAL",
                    "JEAN ROY / LOCAL 12 P.O. BOX 100 STN A / MONTRÉAL QC H2X 1Y4 | JEAN ROY | | 12 | | | | | MONTRÉAL",
                    "COMPLEXE MAPLE / LOCAL 12 C.P. 100 / MONTRÉAL QC H2X 1Y4 | COMPLEXE MAPLE | | 12 | | | | | MONTRÉAL",
                    "COMPLEXE MAPLE / LOCAL 12 / MONTRÉAL QC H2X 1Y4 | COMPLEXE MAPLE | | 12 | | | | | MONTRÉAL",
                    "123 HAVEN LOCAL 4 / HAVEN RD / TORONTO ON M5V 2Y7 | | | 4 | 123 | HAVEN | RD | | TORONTO",
                    "123 8E LOCAL 4 / HAVEN RD / TORONTO ON M5V 2Y7 | | | 4 | 123 | HAVEN | RD | | TORONTO",
                    // On the street line
                    "123 RUE PRINCIPALE LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE O LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | O | MONTRÉAL",
                    "123 8E RUE, LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | 8E | RUE | | MONTRÉAL",
                    "123 MAIN ST LOCAL 4 BUZZER 12 / TORONTO ON M5V 2Y7 | | | 4 BUZZER 12 | 123 | MAIN | ST | | TORONTO",
                    "LOCAL 12 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "LOCAL 12, 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "SALLE A 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | A | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "JEAN ROY / LOCAL 12 2200 KINGSWAY / TORONTO ON M5V 2Y7 | JEAN ROY | | 12 | 2200 | KINGSWAY | | | TORONTO",
                    // As after APT, one number before a street is the street's
                    "LOCAL 394 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | | 394 | PRINCIPALE | RUE | | MONTRÉAL",
                    // On one line
                    "123 RUE PRINCIPALE, LOCAL 12, MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "LOCAL 12, 123 RUE PRINCIPALE, MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE, TOUR EST, MONTRÉAL QC H2X 1Y4 | | | EST | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    // In one word
                    "123 RUE PRINCIPALE / LOCAL12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE LOCAL12B / MONTRÉAL QC H2X 1Y4 | | | 12B | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "LOCAL12 GRILL / 123 MAIN ST / TORONTO ON M5V 2Y7 | LOCAL12 GRILL | | | 123 | MAIN | ST | | TORONTO",
                    // A tower named by its side
                    "123 RUE PRINCIPALE / TOUR EST / MONTRÉAL QC H2X 1Y4 | | | EST | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE E, TOUR OUEST / MONTRÉAL QC H2X 1Y4 | | | OUEST | 123 | PRINCIPALE | RUE | E | MONTRÉAL",
                    "123 RUE PRINCIPALE / TOUR SUD C.P. 100 / MONTRÉAL QC H2X 1Y4 | | | SUD | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    // TOUR and ÉDIFICE give the unit only when nothing else does
                    "123 RUE PRINCIPALE / TOUR A / APP 4 / MONTRÉAL QC H2X 1Y4 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / APP 4 / TOUR A / MONTRÉAL QC H2X 1Y4 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / TOUR A / 2E ÉTAGE / MONTRÉAL QC H2X 1Y4 | | | 2 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / 2E ÉTAGE / TOUR A / MONTRÉAL QC H2X 1Y4 | | | 2 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE, TOUR A, 2E ÉTAGE / MONTRÉAL QC H2X 1Y4 | | | 2 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "2E ÉTAGE 123 RUE PRINCIPALE TOUR EST / MONTRÉAL QC H2X 1Y4 | | | 2 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "ÉDIFICE 2 / 4-123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "4-123 RUE PRINCIPALE / TOUR A / MONTRÉAL QC H2X 1Y4 | | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / LOCAL 12 / TOUR A / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    // With a pair
                    "LOCAL 5-123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 5 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "LOCAL 5-123 MAPLE / MONTRÉAL QC H2X 1Y4 | | | 5 | 123 | MAPLE | | | MONTRÉAL",
                    "PIÈCE 5 - 123, RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 5 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "TOUR 2-100 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 2 | 100 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123-125 RUE PRINCIPALE / LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123-125 | PRINCIPALE | RUE | | MONTRÉAL",
                    // A building's name is a name
                    "123 RUE PRINCIPALE / TOUR DES PINS / MONTRÉAL QC H2X 1Y4 | TOUR DES PINS | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "ÉDIFICE LAFONTAINE / 123 RUE PRINCIPALE / APP 4 / MONTRÉAL QC H2X 1Y4 | ÉDIFICE LAFONTAINE | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "JEAN ROY / 123 RUE PRINCIPALE / TOUR PETITE COUR / MONTRÉAL QC H2X 1Y4 | JEAN ROY | TOUR PETITE COUR | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE, TOUR DES PINS, MONTRÉAL QC H2X 1Y4 | TOUR DES PINS | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE, BUREAU 4, ÉDIFICE LAFONTAINE, MONTRÉAL QC H2X 1Y4 | ÉDIFICE LAFONTAINE | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "JEAN ROY / ÉDIFICE DU LAC / MONTRÉAL QC H2X 1Y4 | JEAN ROY | ÉDIFICE DU LAC | | | | | | MONTRÉAL",
                    "123 RUE PRINCIPALE, TOUR PETITE COUR, MONTRÉAL QC H2X 1Y4 | TOUR PETITE COUR | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE, ÉDIFICE GL, MONTRÉAL QC H2X 1Y4 | ÉDIFICE GL | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    // A building's name and the street on one line
                    "JEAN ROY / TOUR MAPLE, 123 PINE AVENUE WEST / SUITE 200 / MONTRÉAL QC H2X 1Y4 | JEAN ROY | TOUR MAPLE | 200 | 123 | PINE | AVENUE | WEST | MONTRÉAL",
                    "JEAN ROY / TOUR MAPLE, 123, AVENUE DES PINS OUEST / MONTRÉAL QC H2X 1Y4 | JEAN ROY | TOUR MAPLE | | 123 | DES PINS | AVENUE | OUEST | MONTRÉAL",
                    "ÉDIFICE DU LAC 123 AVENUE DES PINS OUEST BUREAU 200 / MONTRÉAL QC H2X 1Y4 | ÉDIFICE DU LAC | | 200 | 123 | DES PINS | AVENUE | OUEST | MONTRÉAL",
                    "TOUR DES PINS 2 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | TOUR DES PINS 2 | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "TOUR MAPLE 2 AILE NORD / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | TOUR MAPLE 2 AILE NORD | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "JEAN ROY / ÉDIFICE PLACE MAPLE / MONTRÉAL QC H2X 1Y4 | JEAN ROY | ÉDIFICE PLACE MAPLE | | | | | | MONTRÉAL",
                    // Part of a street's name
                    "123 CH DE LA TOUR / MONTRÉAL QC H2X 1Y4 | | | | 123 | DE LA TOUR | CH | | MONTRÉAL",
                    "123 CH DU LAC-LA SALLE N / MONTRÉAL QC H2X 1Y4 | | | | 123 | DU LAC-LA SALLE | CH | N | MONTRÉAL",
                    "123 AV 100E LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | 100E | AV | | MONTRÉAL",
                    "123 AV 100E TOUR EST / MONTRÉAL QC H2X 1Y4 | | | EST | 123 | 100E | AV | | MONTRÉAL",
                    "123 CH DE LA TOUR N / MONTRÉAL QC H2X 1Y4 | | | | 123 | DE LA TOUR | CH | N | MONTRÉAL",
                    "123 RUE DE LA SALLE LOCAL 12 / MONTRÉAL QC H2X 1Y4 | | | 12 | 123 | DE LA SALLE | RUE | | MONTRÉAL",
                    "123 RUE DU GRAND TOUR E / MONTRÉAL QC H2X 1Y4 | | | | 123 | DU GRAND TOUR | RUE | E | MONTRÉAL",
                    "JEAN ROY / TOUR RD / TORONTO ON M5V 2Y7 | JEAN ROY | | | | TOUR | RD | | TORONTO",
                    "JEAN ROY / TOUR HILL RD / TORONTO ON M5V 2Y7 | JEAN ROY | | | | TOUR HILL | RD | | TORONTO",
                    "123 RUE PRINCIPALE, BUREAU 4, 9E TOUR EST, MONTRÉAL QC H2X 1Y4 | 9E TOUR EST | | 4 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    // Part of a name
                    "LOCAL HEROES PIZZA / 123 MAIN ST / TORONTO ON M5V 2Y7 | LOCAL HEROES PIZZA | | | 123 | MAIN | ST | | TORONTO",
                    "LOCAL 41 GRILL AND TAPS / 123 MAIN ST / TORONTO ON M5V 2Y7 | LOCAL 41 GRILL AND TAPS | | | 123 | MAIN | ST | | TORONTO",
                    "PIECE 2 PEACE / 123 MAIN ST / TORONTO ON M5V 2Y7 | PIECE 2 PEACE | | | 123 | MAIN | ST | | TORONTO",
                    "SALLE À MANGER LAVOIE / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | SALLE À MANGER LAVOIE | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / CHAMBRE A COUCHER LAVOIE / MONTRÉAL QC H2X 1Y4 | CHAMBRE A COUCHER LAVOIE | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / ÉDIFICE 1234 MÉLÈZE / MONTRÉAL QC H2X 1Y4 | ÉDIFICE 1234 MÉLÈZE | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "ÉDIFICE 1234 (2020) INC / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | ÉDIFICE 1234 ( 2020 ) INC | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "ACME INC / LOCAL 41 GRILL / 123 MAIN ST / TORONTO ON M5V 2Y7 | ACME INC | LOCAL 41 GRILL | | 123 | MAIN | ST | | TORONTO",
                    "123 RUE PRINCIPALE / SALLE À MANGER LAVOIE / MONTRÉAL QC H2X 1Y4 | SALLE À MANGER LAVOIE | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 RUE PRINCIPALE / LOCAL OUEST / MONTRÉAL QC H2X 1Y4 | LOCAL OUEST | | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    // A union's local
                    "UNIFOR / LOCAL 1-234 / 123 MAIN ST / TORONTO ON M5V 2Y7 | UNIFOR | LOCAL 1-234 | | 123 | MAIN | ST | | TORONTO",
                    "UNIFOR, LOCAL 12, 123 MAIN ST, TORONTO ON M5V 2Y7 | UNIFOR | LOCAL 12 | | 123 | MAIN | ST | | TORONTO",
                    "UNIFOR / SALLE 12 / 123 MAIN ST / TORONTO ON M5V 2Y7 | UNIFOR | | 12 | 123 | MAIN | ST | | TORONTO",
                    "UNIFOR / LOCAL 12 / 123 MAIN ST / TORONTO ON M5V 2Y7 | UNIFOR | LOCAL 12 | | 123 | MAIN | ST | | TORONTO",
                    "SYNDICAT DES MÉTALLOS / LOCAL 12 / 123 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | SYNDICAT DES MÉTALLOS | LOCAL 12 | | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "UNIFOR / 123 MAIN ST / LOCAL 12 / TORONTO ON M5V 2Y7 | UNIFOR | | 12 | 123 | MAIN | ST | | TORONTO",
                    "UNIFOR / LOCAL 12 123 MAIN ST / TORONTO ON M5V 2Y7 | UNIFOR | | 12 | 123 | MAIN | ST | | TORONTO",
                    "LOCAL 12 / PO BOX 100 / TORONTO ON M5V 2Y7 | LOCAL 12 | | | | | | | TORONTO",
                    "JEAN ROY / LOCAL 12 / PO BOX 100 / TORONTO ON M5V 2Y7 | JEAN ROY | LOCAL 12 | | | | | | TORONTO"
                })
        @DisplayName("Gives the unit, and leaves the word alone in names and streets")
        void shouldReadFrenchUnitWords(
                String address,
                String addressee,
                String careOf,
                String unit,
                String number,
                String name,
                String type,
                String direction,
                String municipality) {
            assertFields(address, addressee, careOf, unit, number, name, type, direction, municipality);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "123 BOUL MAPLE EST, 2ETAGE, LOCAL 200, MONTRÉAL QC H2X 1Y4 | | | 200 | 123 | MAPLE | BOUL | EST | MONTRÉAL",
                    "123 BOUL MAPLE EST, 2ETAGE, BUREAU 200, MONTRÉAL QC H2X 1Y4 | | | 200 | 123 | MAPLE | BOUL | EST | MONTRÉAL",
                    "123 RUE PRINCIPALE / 2ÉTAGE / MONTRÉAL QC H2X 1Y4 | | | 2 | 123 | PRINCIPALE | RUE | | MONTRÉAL",
                    "123 MAIN ST / 2NDFLOOR / TORONTO ON M5V 2Y7 | | | 2 | 123 | MAIN | ST | | TORONTO",
                    "123 MAIN ST / SUITE 200, 2FLR / TORONTO ON M5V 2Y7 | | | 200 | 123 | MAIN | ST | | TORONTO",
                    "2NDFLR-123 MAIN ST / TORONTO ON M5V 2Y7 | | | 2 | 123 | MAIN | ST | | TORONTO",
                    "APT 8FLR 123 MAIN ST / REGINA SK S4P 3Y2 | | | 8FLR | 123 | MAIN | ST | | REGINA",
                    "123 MAIN ST, UNIT 10 - 2NDFLOOR, TORONTO ON M5V 2Y7 | | | 10-2NDFLOOR | 123 | MAIN | ST | | TORONTO",
                    "123 MAIN ST - 2NDFLOOR / TORONTO ON M5V 2Y7 | | | 2 | 123 | MAIN | ST | | TORONTO"
                })
        @DisplayName("Reads a floor written in one word with its number")
        void shouldReadFloorJoinedToItsNumber(
                String address,
                String addressee,
                String careOf,
                String unit,
                String number,
                String name,
                String type,
                String direction,
                String municipality) {
            assertFields(address, addressee, careOf, unit, number, name, type, direction, municipality);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    "PIÈCE 4B-301 RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | 4B | 301 | PRINCIPALE | RUE | | MONTRÉAL",
                    "UNIT 4B-301 MAIN ST / TORONTO ON M5V 2Y7 | | | 4B | 301 | MAIN | ST | | TORONTO",
                    "UNIT 4B - 301 MAIN ST / TORONTO ON M5V 2Y7 | | | 4B | 301 | MAIN | ST | | TORONTO",
                    "UNIT 4E-301 MAIN ST / TORONTO ON M5V 2Y7 | | | 4E | 301 | MAIN | ST | | TORONTO",
                    "UNIT B - 301 MAIN ST / TORONTO ON M5V 2Y7 | | | B | 301 | MAIN | ST | | TORONTO",
                    "LOCAL B - 301, RUE PRINCIPALE / MONTRÉAL QC H2X 1Y4 | | | B | 301 | PRINCIPALE | RUE | | MONTRÉAL",
                    "UNIT 4B-301 / MAIN ST / TORONTO ON M5V 2Y7 | | | 4B | 301 | MAIN | ST | | TORONTO",
                    "SUITE 2B14-301 12TH AVE / VANCOUVER BC V5N 2T7 | | | 2B14 | 301 | 12TH | AVE | | VANCOUVER",
                    "123 MAIN ST / 2ND-301 HALL / TORONTO ON M5V 2Y7 | 2ND-301 HALL | | | 123 | MAIN | ST | | TORONTO"
                })
        @DisplayName("Reads a unit with a letter, after its unit word, before a hyphen and the street number")
        void shouldReadLetteredUnitBeforeHyphen(
                String address,
                String addressee,
                String careOf,
                String unit,
                String number,
                String name,
                String type,
                String direction,
                String municipality) {
            assertFields(address, addressee, careOf, unit, number, name, type, direction, municipality);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(
                delimiter = '|',
                value = {
                    // Below the street and before an ordinary word, the number is still the unit
                    "123 MAIN ST / PIECE 2 PEACE / TORONTO ON M5V 2Y7 | | | 2 | 123 | MAIN | ST | | TORONTO",
                    "123 MAIN ST / LOCAL 41 GRILL / TORONTO ON M5V 2Y7 | | | 41 | 123 | MAIN | ST | | TORONTO",
                    // A union with no such word in its name
                    "ACME BUILDERS / LOCAL 12 / 123 MAIN ST / TORONTO ON M5V 2Y7 | ACME BUILDERS | | 12 | 123 | MAIN | ST | | TORONTO",
                    // A street that ends with one of the words, before a number with no unit word
                    "123 TOURNAMENT TOUR 4 / TORONTO ON M5V 2Y7 | | | 4 | 123 | TOURNAMENT | | | TORONTO",
                    "123 TOURNAMENT TOUR N / TORONTO ON M5V 2Y7 | | | N | 123 | TOURNAMENT | | | TORONTO",
                    // A floor in one word, with no ordinal, before a hyphen
                    "2FLR-123 MAIN ST / TORONTO ON M5V 2Y7 | | | | 2 | FLR-123 MAIN | ST | | TORONTO",
                    "123 MAIN ST / 5FL / TORONTO ON M5V 2Y7 | | | | 5FL | MAIN | ST | | TORONTO",
                    "UNIT B-301 MAIN ST / TORONTO ON M5V 2Y7 | | | | | B-301 MAIN | ST | | TORONTO",
                    // A unit with a letter before a hyphen, with no unit word
                    "4B-301 MAIN ST / TORONTO ON M5V 2Y7 | | | | 4B | 301 MAIN | ST | | TORONTO",
                    // The suite after the tower, with a box after it
                    "123 RUE PRINCIPALE / TOUR EST, BUREAU 200 C.P. 100 / MONTRÉAL QC H2X 1Y4 | | | EST | 123 | PRINCIPALE | RUE | | MONTRÉAL"
                })
        @DisplayName("Known limit: names, streets and floors in one word that are not read as written")
        void shouldReadUnitFromNameWithFrenchUnitWord(
                String address,
                String addressee,
                String careOf,
                String unit,
                String number,
                String name,
                String type,
                String direction,
                String municipality) {
            assertFields(address, addressee, careOf, unit, number, name, type, direction, municipality);
        }

        private void assertFields(String address, String... expected) {
            var c = parser.parseAddress(address.replace(" / ", "\n")).components();
            assertThat(List.of(
                            c.addressee(),
                            c.careOf(),
                            c.unitNumber(),
                            c.streetNumber(),
                            c.streetName(),
                            c.streetType(),
                            c.streetDirection(),
                            c.municipality()))
                    .as(address)
                    .isEqualTo(Stream.of(expected)
                            .map(value -> value == null ? "" : value)
                            .toList());
        }
    }
}
