package com.guidedbyte.address.parser;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.model.AddressComponents.AddressType;
import com.guidedbyte.address.model.AddressComponents.ParsingMode;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ANTLR visitor for extracting Canadian address components using the grammar.
 *
 * <p>The v3 grammar is deliberately minimal — the lexer only produces structural tokens (WORD, NUMBER, POSTAL_CODE,
 * ALPHANUMERIC, punctuation). All semantic interpretation happens here in the visitor using lookup tables and
 * anchor-based classification.
 *
 * <p>Line interpretation strategy (anchor-based classification):
 *
 * <ul>
 *   <li>Last line → region (municipality / province / postal code) — positional, per Canada Post convention
 *   <li>Pre-region lines → classified by content anchors (delivery keywords, care-of markers, etc.)
 *   <li>Lines with no recognizable anchors → addressee (first) or delivery (subsequent)
 * </ul>
 */
public class AddressComponentVisitor extends CanadianAddressBaseVisitor<AddressComponents> {

    private static final Logger logger = LoggerFactory.getLogger(AddressComponentVisitor.class);

    // ---- Anchor-based line classification ----

    /** Role assigned to each address line based on content anchors */
    private enum LineRole {
        REGION,
        DELIVERY,
        CARE_OF,
        SITE_INFO,
        ADDRESSEE,
        COUNTRY,
        POSTAL_CODE_ONLY
    }

    /** A line paired with its classified role */
    private record ClassifiedLine(LineTokens line, LineRole role) {}

    // ---- Lookup tables (updatable, not hardcoded in grammar) ----

    /** All 13 province/territory codes */
    private static final Set<String> PROVINCE_CODES =
            Set.of("AB", "BC", "MB", "NB", "NL", "NT", "NS", "NU", "ON", "PE", "QC", "SK", "YT");

    /** FSA first-letter → province mapping (for inferring province from postal code) */
    private static final Map<Character, String> POSTAL_PREFIX_TO_PROVINCE = Map.ofEntries(
            Map.entry('A', "NL"),
            Map.entry('B', "NS"),
            Map.entry('C', "PE"),
            Map.entry('E', "NB"),
            Map.entry('G', "QC"),
            Map.entry('H', "QC"),
            Map.entry('J', "QC"),
            Map.entry('K', "ON"),
            Map.entry('L', "ON"),
            Map.entry('M', "ON"),
            Map.entry('N', "ON"),
            Map.entry('P', "ON"),
            Map.entry('R', "MB"),
            Map.entry('S', "SK"),
            Map.entry('T', "AB"),
            Map.entry('V', "BC"),
            Map.entry('X', "NT"), // X can be NT or NU
            Map.entry('Y', "YT"));

    /** Common English street type abbreviations and full names */
    private static final Set<String> STREET_TYPES_EN = Set.of(
            "STREET",
            "ST",
            "AVENUE",
            "AVE",
            "AV",
            "BOULEVARD",
            "BLVD",
            "BV",
            "DRIVE",
            "DR",
            "DV",
            "ROAD",
            "RD",
            "PLACE",
            "PL",
            "COURT",
            "CRT",
            "CT",
            "CRESCENT",
            "CRES",
            "CR",
            "CIRCLE",
            "CIR",
            "CI",
            "WAY",
            "WY",
            "LANE",
            "LN",
            "TERRACE",
            "TERR",
            "TRAIL",
            "TRL",
            "PARKWAY",
            "PKY",
            "PY",
            "HIGHWAY",
            "HWY",
            "HY",
            "CLOSE",
            "CL",
            "CLO",
            "GATE",
            "GT",
            "GA",
            "GREEN",
            "GR",
            "GRN",
            "GROVE",
            "GV",
            "GRV",
            "HEATH",
            "HE",
            "HEIGHTS",
            "HTS",
            "HT",
            "HILL",
            "HL",
            "LANDING",
            "LANDNG",
            "LD",
            "MEWS",
            "MS",
            "PARADE",
            "PARK",
            "PK",
            "PA",
            "PATH",
            "POINT",
            "PT",
            "RIDGE",
            "ROW",
            "SQUARE",
            "SQ",
            "WALK",
            "WK",
            "ABBEY",
            "ACRES",
            "ALLEY",
            "BAY",
            "BA",
            "BEACH",
            "BEND",
            "BRANCH",
            "BR",
            "BYPASS",
            "BYWAY",
            "CAPE",
            "CENTRE",
            "CHASE",
            "CIRCUIT",
            "CIRC",
            "COMMON",
            "CM",
            "CONCESSION",
            "CON",
            "CORNERS",
            "COVE",
            "CO",
            "CV",
            "CREEK",
            "CRK",
            "CROSS",
            "CROSSING",
            "XG",
            "CDS",
            "DALE",
            "DELL",
            "DIVERSION",
            "DOWNS",
            "END",
            "ESPLANADE",
            "ESPL",
            "ESTATES",
            "ESTS",
            "EXTENSION",
            "EXTEN",
            "FAIRWAY",
            "FARM",
            "FIELD",
            "FORD",
            "FOREST",
            "FREEWAY",
            "FWY",
            "FRONT",
            "GARDEN",
            "GARDENS",
            "GDNS",
            "GDN",
            "GLADE",
            "GLEN",
            "GRANGE",
            "HARBOUR",
            "HAVEN",
            "HOLLOW",
            "INLET",
            "INL",
            "ISLAND",
            "KEY",
            "KNOLL",
            "LIMITS",
            "LINE",
            "LI",
            "LINK",
            "LOOKOUT",
            "LKOUT",
            "LOOP",
            "MALL",
            "MANOR",
            "MR",
            "MAZE",
            "ME",
            "MEADOW",
            "MEADOWS",
            "MOUNT",
            "MT",
            "MOUNTAIN",
            "MTN",
            "ORCHARD",
            "PARKLAND",
            "PASSAGE",
            "PASS",
            "PINES",
            "PLATEAU",
            "PLAZA",
            "PORT",
            "PRIVATE",
            "PVT",
            "PR",
            "PROMENADE",
            "PROM",
            "QUAY",
            "RAMP",
            "RANGE",
            "RG",
            "REACH",
            "RISE",
            "RI",
            "RO",
            "RUN",
            "SHORE",
            "SHORES",
            "SHORELINE",
            "SIDEROAD",
            "SDRD",
            "SR",
            "SPRING",
            "STROLL",
            "TC",
            "TE",
            "THICKET",
            "TOWERS",
            "TOWNLINE",
            "TL",
            "TRUNK",
            "TR",
            "TUNNEL",
            "TURNABOUT",
            "VALE",
            "VIEW",
            "VW",
            "VI",
            "VILLAGE",
            "VILLAS",
            "VISTA",
            "WHARF",
            "WOOD",
            "WOODS",
            "WYND",
            // v1.1.1: Common types and Calgary/Edmonton abbreviations
            "PKWY",
            "CREST",
            "BLUFF",
            "SPUR",
            "ESTATE",
            "GATEWAY",
            "GY",
            "WALKWAY",
            "OUTLOOK",
            "GD",
            "CA",
            "CX",
            "PS",
            "PZ",
            "LP",
            "AL",
            "HI",
            "GL",
            "PW",
            "CE",
            "LK",
            "GW",
            // NAR-validated: additional abbreviations and types
            "SIDERD",
            "CONC",
            "TLINE",
            "CIRCT",
            "VILLGE",
            "PATHWAY",
            "PTWAY",
            "DRIVEWAY",
            "DRWY",
            "CTR",
            "POINTE",
            "HIGHLANDS",
            "HGHLDS",
            "HARBR",
            // Canada Post's list
            "SUBDIV",
            "CRNRS",
            "TRNABT",
            "LMTS",
            "EXPY",
            "EXPRESSWAY",
            "GRNDS",
            "BY-PASS",
            "ORCH",
            "THICK",
            "MOOR",
            // The register's types that Canada Post does not list, and that no register street has in its name
            "CRSSRD",
            "BURROW",
            "TRACE",
            "GTWY",
            "HEIGHT");

    /** Common French street type abbreviations and full names */
    private static final Set<String> STREET_TYPES_FR = Set.of(
            "RUE",
            "AVENUE",
            "AVE",
            "AV",
            "BOULEVARD",
            "BOUL",
            "BL",
            "CHEMIN",
            "CH",
            "CMN",
            "ROUTE",
            "RTE",
            "PLACE",
            "RANG",
            "MONTÉE",
            "MONTEE",
            "CÔTE",
            "COTE",
            "CROISSANT",
            "IMPASSE",
            "IMP",
            "PASSAGE",
            "PROMENADE",
            "TERRASSE",
            "TSSE",
            "ALLÉE",
            "ALLEE",
            "CARRÉ",
            "CARRE",
            "CAR",
            "CERCLE",
            "CIRCUIT",
            "COUR",
            "COURS",
            "CRÊTE",
            "CRETE",
            "PARC",
            "PONT",
            "SENTIER",
            "TUNNEL",
            "VOIE",
            "RUELLE",
            "AUTOROUTE",
            "DESSERTE",
            "JARDIN",
            "QUAI",
            "DIVERS",
            // NAR-validated: additional abbreviations
            "CROIS",
            "RLE",
            "SENT",
            // Canada Post's French list. PROM, PASS, ESPL, CDS and PLAT are English abbreviations too; see
            // SHARED_TYPES_WRITTEN_FIRST.
            "PROM",
            "PASS",
            "ESPL",
            "CDS",
            "PLAT",
            "CUL-DE-SAC",
            "CARREF",
            "CARREFOUR",
            "ÉCH",
            "ECH",
            "ÉCHANGEUR",
            "ECHANGEUR",
            "RDPT",
            "ROND-POINT",
            // The register's short forms of DESSERTE and AUTOROUTE
            "DESSTE",
            "AUT");

    /** Combined street types for quick lookup */
    private static final Set<String> ALL_STREET_TYPES;

    static {
        Set<String> combined = new HashSet<>();
        combined.addAll(STREET_TYPES_EN);
        combined.addAll(STREET_TYPES_FR);
        ALL_STREET_TYPES = Collections.unmodifiableSet(combined);
    }

    /**
     * Street type words that are commonly used as actual street names after a French type (e.g., RUE PARK, RUE ACRES,
     * CHEMIN RIDGE). These should NOT trigger the type-as-name guard — when they appear after a French type, the French
     * type-first split is correct. Derived from NAR QC data where these words appear as MAIL_STREET_NAME with a
     * separate type.
     */
    private static final Set<String> TYPE_WORDS_USED_AS_NAMES = Set.of(
            "ACRES",
            "BAY",
            "BEACH",
            "BEND",
            "CAPE",
            "CARREF",
            "CARREFOUR",
            "CENTRE",
            "CHASE",
            "COMMON",
            "COURT",
            "COVE",
            "CREEK",
            "CRESCENT",
            "CROSSING",
            "DALE",
            "DELL",
            "DOWNS",
            "END",
            "ESTATE",
            "ESTATES",
            "FARM",
            "FIELD",
            "FORD",
            "FOREST",
            "FRONT",
            "GARDEN",
            "GARDENS",
            "GLEN",
            "GRANGE",
            "GREEN",
            "GROVE",
            "HARBOUR",
            "HAVEN",
            "HEATH",
            "HEIGHTS",
            "HILL",
            "HOLLOW",
            "ISLAND",
            "KEY",
            "KNOLL",
            "LANDING",
            "LINK",
            "LOOKOUT",
            "MALL",
            "MANOR",
            "MEADOW",
            "MEADOWS",
            "MOUNT",
            "MOUNTAIN",
            "ORCHARD",
            "PARK",
            "PINES",
            "PLATEAU",
            "POINT",
            "PORT",
            "RANCH",
            "REACH",
            "RIDGE",
            "RISE",
            "ROND-POINT",
            "RUN",
            "SHORE",
            "SHORES",
            "SPRING",
            "SQUARE",
            "TERRACE",
            "TOWERS",
            "VALE",
            "VIEW",
            "VILLAGE",
            "VISTA",
            "WALK",
            "WHARF",
            "WOOD",
            "WOODS",
            // Also exclude French type words — double French type (PARC RUE, JARDIN RUE)
            // is a classification issue, not a type-as-name issue
            "RUE",
            "CHEMIN",
            "ROUTE",
            "RANG",
            "PLACE",
            "BOULEVARD",
            "AVENUE",
            "ALLÉE",
            "ALLEE",
            "CÔTE",
            "COTE",
            "PARC",
            "PASSAGE",
            "PROMENADE",
            "CROISSANT",
            "IMPASSE",
            "SENTIER",
            "CIRCUIT",
            "CERCLE",
            "TUNNEL",
            "MONTÉE",
            "MONTEE",
            "VOIE",
            "RUELLE",
            "TERRASSE");

    /**
     * Checks if a word is a known street type, stripping a trailing period if needed. Returns the canonical form
     * (without period) on match, or null if not a recognized type. This handles Ontario-style abbreviations like DR.,
     * RD., CRES., AVE. without polluting the type lookup tables.
     */
    private static String normalizeStreetType(String word) {
        if (ALL_STREET_TYPES.contains(word)) return word;
        if (word.endsWith(".")) {
            String stripped = word.substring(0, word.length() - 1);
            if (ALL_STREET_TYPES.contains(stripped)) return stripped;
        }
        return null;
    }

    private static boolean isStreetType(String word) {
        return normalizeStreetType(word) != null;
    }

    private static boolean isFrenchStreetType(String word) {
        if (STREET_TYPES_FR.contains(word)) return true;
        if (word.endsWith(".")) {
            return STREET_TYPES_FR.contains(word.substring(0, word.length() - 1));
        }
        return false;
    }

    /** Strips a trailing period from a word, if present. Used for period-safe set lookups. */
    private static String stripPeriod(String word) {
        return word.endsWith(".") ? word.substring(0, word.length() - 1) : word;
    }

    /**
     * Returns true if the word is a bare identifier (single letter, or short number/alphanumeric code like 3, 4A).
     * Limited to 1-2 digit numbers to avoid matching French ordinals (100E = 100ème).
     */
    private static boolean isBareName(String word) {
        if (word.length() == 1 && Character.isLetter(word.charAt(0))) return true;
        return word.matches("\\d{1,2}[A-Za-z]?");
    }

    /** Checks if a word is a unit designator, stripping trailing period if needed. */
    private static boolean isUnitDesignator(String word) {
        if (UNIT_DESIGNATORS.contains(word)) return true;
        if (word.endsWith(".")) {
            return UNIT_DESIGNATORS.contains(word.substring(0, word.length() - 1));
        }
        return false;
    }

    /**
     * Plan 4: Try to extract a unit designator prefix from a concatenated token like "APT5" or "STE200". Returns a
     * UnitSplit with the designator and unit number, or null if no match. Checks longest designators first to avoid
     * "APT" matching inside "APARTMENT". Validates that the remainder starts with a digit to avoid false positives
     * ("STEW").
     */
    private record UnitSplit(String designator, String unitNumber) {}

    private static UnitSplit tryExtractUnitPrefix(String word) {
        String upper = word.toUpperCase();
        for (String designator : UNIT_DESIGNATORS_BY_LENGTH) {
            if (upper.startsWith(designator) && upper.length() > designator.length()) {
                String remainder = upper.substring(designator.length());
                // Check for period between designator and number (e.g., "APT.5")
                if (remainder.startsWith(".")) {
                    remainder = remainder.substring(1);
                }
                if (!remainder.isEmpty() && Character.isDigit(remainder.charAt(0))) {
                    return new UnitSplit(designator, remainder);
                }
            }
        }
        return null;
    }

    /**
     * Plan 2: Try to parse a fraction pattern (NUMBER SLASH NUMBER) starting at startIdx. Returns the fraction string
     * (e.g., "1/2") and number of tokens consumed, or null. Only matches valid fractions: denominator in {2,3,4,8},
     * numerator < denominator.
     */
    private record FractionResult(String fraction, int tokensConsumed) {}

    private static FractionResult tryParseFraction(List<TokenInfo> tokens, int startIdx) {
        if (startIdx + 2 >= tokens.size()) return null;
        TokenInfo t0 = tokens.get(startIdx);
        TokenInfo t1 = tokens.get(startIdx + 1);
        TokenInfo t2 = tokens.get(startIdx + 2);
        if (t0.type == CanadianAddressParser.NUMBER
                && t1.type == CanadianAddressParser.SLASH
                && t2.type == CanadianAddressParser.NUMBER) {
            try {
                int numerator = Integer.parseInt(t0.text);
                int denominator = Integer.parseInt(t2.text);
                Set<Integer> validDenominators = Set.of(2, 3, 4, 8);
                if (validDenominators.contains(denominator) && numerator < denominator) {
                    return new FractionResult(t0.text + "/" + t2.text, 3);
                }
            } catch (NumberFormatException e) {
                // Not a valid fraction
            }
        }
        return null;
    }

    /** Short directional abbreviations safe to treat as prefix directions (e.g., "N MAIN ST") */
    private static final Set<String> PREFIX_DIRECTIONS =
            Set.of("N", "S", "E", "W", "O", "NE", "NW", "SE", "SW", "N.", "S.", "E.", "W.");

    /** Directional indicators (English and French) — full set for suffix detection */
    private static final Set<String> DIRECTIONS = Set.of(
            "N",
            "S",
            "E",
            "W",
            "O",
            "NE",
            "NW",
            "SE",
            "SW",
            "NB",
            "SB",
            "EB",
            "WB",
            "NORTH",
            "SOUTH",
            "EAST",
            "WEST",
            "NORTHEAST",
            "NORTHWEST",
            "SOUTHEAST",
            "SOUTHWEST",
            "NORTHBOUND",
            "SOUTHBOUND",
            "EASTBOUND",
            "WESTBOUND",
            "N.",
            "S.",
            "E.",
            "W.",
            "N.E.",
            "N.W.",
            "S.E.",
            "S.W.",
            "EST",
            "OUEST",
            "NORD",
            "SUD",
            // Canada Post's French: Nord-Ouest and Sud-Ouest. After the street only: before it, NO is "number"
            // ("NO 3 RD"), so they are not in PREFIX_DIRECTIONS. With a period ("NO.") the word stays "number".
            "NO",
            "SO",
            "NORD-EST",
            "NORD-OUEST",
            "SUD-EST",
            "SUD-OUEST");

    /**
     * Directions written in full. When one would leave a French street type standing alone it is the street's name:
     * {@code RANG NORD} and {@code RANG SUD-EST} are register streets named Nord and Sud-Est, as {@code AVENUE N} is
     * Avenue N.
     */
    private static final Set<String> DIRECTION_WORDS = Set.of(
            "NORTH",
            "SOUTH",
            "EAST",
            "WEST",
            "NORTHEAST",
            "NORTHWEST",
            "SOUTHEAST",
            "SOUTHWEST",
            "NORD",
            "SUD",
            "EST",
            "OUEST",
            "NORD-EST",
            "NORD-OUEST",
            "SUD-EST",
            "SUD-OUEST");

    /**
     * Directions read only after the street, never before it or between the name and the type: {@code NO 3 RD} is
     * number 3 road.
     */
    private static final Set<String> DIRECTIONS_AFTER_STREET_ONLY =
            Set.of("NO", "SO", "NORD-EST", "NORD-OUEST", "SUD-EST", "SUD-OUEST");

    /**
     * The French types that the register gives a street named by a direction word alone: Rang Nord, rue Sud, chemin
     * Nord, boulevard Est, montée Ouest, and Avenue, which New Brunswick's address file writes first ({@code 52 AVENUE
     * WEST} is West Avenue in Sackville). No register street is a Côte named so ({@code COTE SUD} in Boisbriand is
     * chemin de la Côte, direction south).
     */
    private static final Set<String> TYPES_NAMED_BY_DIRECTION_WORD = Set.of(
            "RANG", "RUE", "CH", "CHEMIN", "BOUL", "BOULEVARD", "BLVD", "MONTÉE", "MONTEE", "AVENUE", "AV", "AVE");

    /**
     * True when the direction at the end of a street's words is its name instead: one letter or a word written in full,
     * after a French street type and nothing else ({@code AVENUE N}, {@code RANG NORD}, {@code RANG SUD-EST}; a word
     * only after one of {@link #TYPES_NAMED_BY_DIRECTION_WORD}), or any direction after a French linking word
     * ({@code RUE DU NORD}, {@code RANG DU NORD-OUEST}). The register gives no such street a direction.
     */
    private static boolean directionNamesStreet(List<String> words, String direction) {
        String type = stripPeriod(words.get(0).toUpperCase());
        if (words.size() >= 2
                && FRENCH_LINKING_WORDS.contains(words.get(words.size() - 2).toUpperCase())) {
            return true;
        }
        if (words.size() != 2 || !isFrenchStreetType(type)) return false;
        return direction.length() == 1
                || (DIRECTION_WORDS.contains(direction) && TYPES_NAMED_BY_DIRECTION_WORD.contains(type));
    }

    /**
     * Checks if two direction words form an opposing pair (EAST-WEST, NORTH-SOUTH). Per USPS Pub 28 §234: opposing
     * direction pairs in a street name are part of the name, not directional indicators. Only applies to full words —
     * abbreviated forms (E, W, N, S) in combination are ambiguous and handled normally.
     */
    private static boolean isOpposingDirectionPair(String first, String second) {
        return switch (first) {
            case "EAST", "EST" -> Set.of("WEST", "OUEST").contains(second);
            case "WEST", "OUEST" -> Set.of("EAST", "EST").contains(second);
            case "NORTH", "NORD" -> Set.of("SOUTH", "SUD").contains(second);
            case "SOUTH", "SUD" -> Set.of("NORTH", "NORD").contains(second);
            default -> false;
        };
    }

    /** Unit designators (English and French) */
    private static final Set<String> UNIT_DESIGNATORS = Set.of(
            "APT",
            "APARTMENT",
            "SUITE",
            "STE",
            "UNIT",
            "BUREAU",
            "BUR",
            "ROOM",
            "RM",
            "FLOOR",
            "FL",
            "OFFICE",
            "DEPT",
            "DEPARTMENT",
            "BLDG",
            "BUILDING",
            "TOWER",
            "TWR",
            "PH",
            "PENTHOUSE",
            "APP",
            "APPARTEMENT",
            "PORTE",
            "ÉTAGE",
            "ETAGE",
            "UNITÉ",
            "UNITE");

    /**
     * Unit designators that name part of a building, not the unit itself. When an address gives one of these and a unit
     * proper ("FLOOR 2" and "SUITE 200"), the unit proper is kept.
     */
    private static final Set<String> BUILDING_PART_DESIGNATORS =
            Set.of("FLOOR", "FL", "ÉTAGE", "ETAGE", "BLDG", "BUILDING", "TOWER", "TWR", "DEPT", "DEPARTMENT");

    private static boolean isBuildingPartDesignator(String word) {
        String upper = word.toUpperCase();
        return BUILDING_PART_DESIGNATORS.contains(upper.endsWith(".") ? upper.substring(0, upper.length() - 1) : upper);
    }

    /**
     * Unit designators after which a word can be the unit value ("APT BSMT", "UNIT UPPER", "SUITE PH"). STE is left out
     * because "STE ANNE" is far more often Sainte-Anne than a suite.
     */
    private static final Set<String> WORD_VALUE_DESIGNATORS =
            Set.of("APT", "APARTMENT", "UNIT", "SUITE", "APP", "APPARTEMENT", "UNITÉ", "UNITE");

    /**
     * The unit words that end the name of a street in the National Address Register ("RADIO TOWER RD", "CH POIRIER
     * OFFICE", "RUE DE LA PORTE", "TOURIST BUREAU RD", "SHIP BUILDING RD"). No register street name ends with a floor
     * or room word or with an abbreviated unit word.
     */
    private static final Set<String> NAME_ENDING_UNIT_WORDS = Set.of("TOWER", "OFFICE", "PORTE", "BUREAU", "BUILDING");

    /** Words that follow a number or an ordinal to name a floor ("2ND FLOOR", "3E ÉTAGE", "2 FLR"). */
    private static final Set<String> FLOOR_WORDS = Set.of("FLOOR", "FL", "FLR", "ÉTAGE", "ETAGE");

    /**
     * Street types that the numbered streets of the National Address Register have after their name ("99 ST", "68 AVE",
     * "8 LINE", "10 SIDERD"). When no unit word is in the address, only these are trusted to follow a street's number,
     * because a word such as FRONT, WOOD or PARK is far more often a street's name than its type. The register's
     * numbered streets with these types hold 880,000 of the 952,000 addresses on a street named by a number; most of
     * the rest put the type first ("HIGHWAY 7", "ROUTE 132").
     *
     * <p>A long form is left out when the word is also the name of streets that hold many addresses, because a writer
     * who drops such a street's type leaves the word alone after the number: "202-1455 CRESCENT" is unit 202 at 1455
     * rue Crescent. Addresses on streets named by the word, against addresses on numbered streets of that type:
     * CRESCENT 5,295 against 253, CONCESSION 2,916 against 1,451, LOOP 341 against 184, BOULEVARD 43 against 293. The
     * abbreviations stay (CRES, CONC, BLVD), since no street is named by one. Three long forms that name a few streets
     * are kept, because their numbered streets outnumber those by far: AVENUE 5,381 against 436,380, LINE 89 against
     * 2,042, STREET 53 against 432,681.
     */
    private static final Set<String> NUMBERED_STREET_TYPES = Set.of(
            "ST",
            "STREET",
            "AVE",
            "AVENUE",
            "AV",
            "RD",
            "ROAD",
            "LINE",
            "SIDERD",
            "SIDEROAD",
            "CONC",
            "BLVD",
            "CRES",
            "DR",
            "DRIVE");

    /**
     * Street-type words that are also the whole name of a street that has no type. The register has streets called just
     * ESPLANADE (822 addresses), PARKWAY (84), FAIRWAY, HIGHLANDS, GATEWAY and ISLAND, and no street with no type that
     * is called by any other type word alone. A street that has a type can be named by a type word as well ("CRESCENT
     * ST"); see {@link #NUMBERED_STREET_TYPES} for those.
     */
    private static final Set<String> TYPE_WORDS_THAT_NAME_A_STREET =
            Set.of("ESPLANADE", "PARKWAY", "FAIRWAY", "HIGHLANDS", "GATEWAY", "ISLAND");

    /**
     * Street-type words that also end the names of buildings, businesses and farms. Beside a PO box, a rural route or
     * general delivery, a line that ends with one is a name ({@code TOWN CENTRE}, {@code MAPLE COURT}, {@code SMITH &
     * CO}) unless a direction letter follows ({@code HARVEST HILLS PLACE NE}); see {@link #readsAsStreet}. Short forms
     * that the register uses for streets are left out ({@code CRT}, {@code PL}, {@code SQ}, {@code PK}), and so are
     * words that many register streets end with, though names use them too: {@code MANOR}, {@code BAY}, {@code LANE}.
     */
    private static final Set<String> TYPE_WORDS_THAT_END_NAMES = Set.of(
            "CENTRE", "CTR", "PLAZA", "MALL", "SQUARE", "PLACE", "COURT", "PARK", "PARC", "GARDENS", "VILLAGE",
            "ESTATES", "HEIGHTS", "TOWERS", "FARM", "ORCHARD", "CO", "LP", "CA", "GRNDS");

    /**
     * French street-type words that no Quebec street in the register starts with, and names do ({@code PARC SAFARI},
     * {@code CARREFOUR LAVAL}).
     */
    private static final Set<String> FRENCH_TYPE_WORDS_THAT_START_NAMES =
            Set.of("PARC", "JARDIN", "PONT", "CARREFOUR", "CARREF");

    /**
     * French street types that are also English abbreviations ({@code PROM DES ÎLES}, {@code SECORD PROM NW}). Written
     * first, one is the type, but outside Quebec not when the words after it end with an English street type:
     * {@code PASS COURT} and {@code PASS CREEK RD} are register streets named Pass, and {@code PROM LA FONTAINE DRIVE}
     * one in New Brunswick.
     */
    private static final Set<String> SHARED_TYPES_WRITTEN_FIRST = Set.of("PROM", "PASS", "ESPL", "CDS", "PLAT");

    /** Words that end a street's name in the register and are not read as street types ({@code FOREST LANEWAY}). */
    private static final Set<String> STREET_ENDINGS_NOT_READ_AS_TYPES = Set.of("LANEWAY", "GREENWAY");

    /** Words that start an attention line, which names a person or a department ({@code ATTN JANE LANE}). */
    private static final Set<String> ATTENTION_WORDS = Set.of("ATTN", "ATT", "ATTENTION");

    /** The avenue words. A single letter after one of them can be the avenue's name ("AVENUE N" in Saskatoon). */
    private static final Set<String> AVENUE_WORDS = Set.of("AVENUE", "AVE", "AV");

    /**
     * Provinces where a single direction letter after a numbered avenue is always a direction ("4 AVE S" in
     * Lethbridge). The register's 12,667 addresses on an avenue whose name is a bare number, with a one-letter
     * direction, are all in Alberta and British Columbia but one, and neither province has an avenue named N, S, E, W
     * or O. The 2,013 addresses on avenues named by one of those letters are in Saskatchewan (1,910), Ontario and
     * Quebec. Those provinces write their numbered avenues as ordinals ("2ND AVE S", 10,277 addresses in Saskatchewan),
     * which is not a pair of numbers and so never reaches this check. Outside these two provinces the numbers and a
     * second direction settle most lines; see {@link #endOfNumberedStreet}.
     *
     * <p>That the letter is the name there is on record: the register keeps a street's name and its direction in
     * separate columns, and Saskatoon, which has an avenue for every letter from A to Y, has 300 addresses with name
     * "AVENUE N" and direction "S" (Avenue N South). Saskatoon's lettered avenues always carry that direction. The
     * letter alone is the whole street only in Ottawa (AVENUE N, O and S, 91 addresses) and Mont-Louis QC (12).
     */
    private static final Set<String> PROVINCES_WITHOUT_AVENUE_NAMED_BY_DIRECTION = Set.of("AB", "BC");

    private static final Pattern ORDINAL = Pattern.compile("(\\d+)(ST|ND|RD|TH|E|ER|RE|EME|ÈME|IEME|IÈME)");

    /** Digits and the letter E: a French ordinal ({@code 3E}) or a street number with a letter ({@code 20E}). */
    private static final Pattern NUMBER_WITH_E = Pattern.compile("\\d+E");

    /**
     * Unit words that are part of the unit itself: penthouse 12 is a different unit from unit 12, so the value is
     * recorded with {@code PH} in front. The register writes penthouse units the same way ({@code PH04}).
     */
    private static final Set<String> PENTHOUSE_WORDS = Set.of("PH", "PENTHOUSE");

    /**
     * Words that are unit values in the National Address Register, with their spelled-out forms. With the other forms
     * {@link #isUnitValueWord} accepts they cover 96% of the register's units that are words, and 99% when a unit word
     * used as the value ({@code APT}, {@code PHA}) is counted; the rest are one-off names.
     */
    private static final Set<String> UNIT_VALUE_WORDS = Set.of(
            "BSMT",
            "BASEMENT",
            "UPPR",
            "UPPER",
            "LWR",
            "LOWR",
            "LOWER",
            "REAR",
            "MAIN",
            "FRONT",
            "FRNT",
            "ANNEX",
            "SIDE",
            "RIGHT",
            "LEFT",
            "TH",
            "HOUSE",
            "TRLR",
            "TRAILER",
            "COACH",
            "GARAGE",
            "GROUND",
            "GRND",
            "LOBBY",
            "LBBY",
            "STUDIO",
            "PENTHOUSE");

    /**
     * The unit words that are also read with a compass letter added ({@code BSMTW}, {@code UPPRS}). The register writes
     * {@code SIDE} and {@code MAIN} that way too, on 34 addresses; they are left out so that {@code MAINE} and
     * {@code SIDES} stay ordinary words.
     */
    private static final Set<String> COMPASS_UNIT_WORDS = Set.of("BSMT", "UPPR", "LWR", "REAR");

    /**
     * True for a word that can be a unit value after an apartment, suite or unit word: one of
     * {@link #UNIT_VALUE_WORDS}, one of {@link #COMPASS_UNIT_WORDS} with a compass letter added, or one letter repeated
     * ({@code AA}, {@code BBB}). Any other word is not taken as a unit, so {@code APARTMENT THERAPY} and {@code SUITE
     * DREAMS} are left alone.
     */
    private static boolean isUnitValueWord(String word) {
        String upper = word.toUpperCase();
        if (UNIT_VALUE_WORDS.contains(upper)) return true;
        if (upper.chars().distinct().count() == 1) return true;
        int last = upper.length() - 1;
        return "NSEW".indexOf(upper.charAt(last)) >= 0 && COMPASS_UNIT_WORDS.contains(upper.substring(0, last));
    }

    /**
     * Returns the unit as it is recorded: the value as written, or with {@code PH} in front when the unit word is a
     * penthouse word ({@code PH 12}, {@code PH12} and {@code PENTHOUSE 12} all give {@code PH12}). A value that already
     * starts with {@code PH} is left as it is ({@code PENTHOUSE PH2}). So is a value that is a word: {@code PH} goes
     * only in front of a value with a digit or of a single letter, so {@code PH APT 123 MAIN ST} does not give
     * {@code PHAPT}.
     *
     * @param designator the unit word the value followed, or null when there was none
     */
    private static String unitAsRecorded(String value, String designator) {
        if (designator == null
                || !isPenthouseWord(designator)
                || value.toUpperCase().startsWith("PH")) return value;
        // "PH APT4": the value is itself a unit joined to its word, not a penthouse number
        if (tryExtractUnitPrefix(value) != null) return value;
        String letter = stripTrailingDots(value);
        if (letter.length() == 1 && Character.isLetter(letter.charAt(0))) return "PH" + letter;
        return value.chars().anyMatch(Character::isDigit) ? "PH" + value : value;
    }

    private static boolean isPenthouseWord(String word) {
        return PENTHOUSE_WORDS.contains(stripPeriod(word.toUpperCase()));
    }

    /** Designators sorted by length descending for longest-match-first (Plan 4) */
    private static final List<String> UNIT_DESIGNATORS_BY_LENGTH;

    static {
        List<String> sorted = new ArrayList<>(UNIT_DESIGNATORS);
        sorted.sort((a, b) -> b.length() - a.length());
        UNIT_DESIGNATORS_BY_LENGTH = Collections.unmodifiableList(sorted);
    }

    /**
     * Province/territory full names and informal abbreviations → 2-letter code. Multi-word names (e.g., "BRITISH
     * COLUMBIA") are stored with space separators; the lookup logic handles matching multiple consecutive tokens.
     * Dotted abbreviations like "B.C." are single WORD tokens (lexer's WORD rule includes '.' as a continuation char),
     * so they appear as-is.
     */
    private static final Map<String, String> PROVINCE_NAMES = new LinkedHashMap<>();

    static {
        // Longest names first for correct matching order
        PROVINCE_NAMES.put("NEWFOUNDLAND AND LABRADOR", "NL");
        PROVINCE_NAMES.put("PRINCE EDWARD ISLAND", "PE");
        PROVINCE_NAMES.put("BRITISH COLUMBIA", "BC");
        PROVINCE_NAMES.put("NEW BRUNSWICK", "NB");
        PROVINCE_NAMES.put("NORTHWEST TERRITORIES", "NT");
        PROVINCE_NAMES.put("NOVA SCOTIA", "NS");
        PROVINCE_NAMES.put("SASKATCHEWAN", "SK");
        PROVINCE_NAMES.put("NEWFOUNDLAND", "NL");
        PROVINCE_NAMES.put("MANITOBA", "MB");
        PROVINCE_NAMES.put("ONTARIO", "ON");
        PROVINCE_NAMES.put("ALBERTA", "AB");
        PROVINCE_NAMES.put("NUNAVUT", "NU");
        PROVINCE_NAMES.put("QUEBEC", "QC");
        PROVINCE_NAMES.put("QUÉBEC", "QC");
        PROVINCE_NAMES.put("YUKON", "YT");
        // Canada Post's French names, with hyphens or spaces, with accents or without
        putFrenchProvinceName("TERRE-NEUVE-ET-LABRADOR", "NL");
        putFrenchProvinceName("ÎLE-DU-PRINCE-ÉDOUARD", "PE");
        putFrenchProvinceName("COLOMBIE-BRITANNIQUE", "BC");
        putFrenchProvinceName("NOUVEAU-BRUNSWICK", "NB");
        putFrenchProvinceName("TERRITOIRES DU NORD-OUEST", "NT");
        putFrenchProvinceName("NOUVELLE-ÉCOSSE", "NS");
        // Informal abbreviations (single-word, including dotted forms)
        PROVINCE_NAMES.put("NFLD.", "NL");
        PROVINCE_NAMES.put("NFLD", "NL");
        PROVINCE_NAMES.put("P.E.I.", "PE");
        PROVINCE_NAMES.put("PEI", "PE");
        PROVINCE_NAMES.put("N.S.", "NS");
        PROVINCE_NAMES.put("N.B.", "NB");
        PROVINCE_NAMES.put("QUE.", "QC");
        PROVINCE_NAMES.put("QUE", "QC");
        PROVINCE_NAMES.put("ONT.", "ON");
        PROVINCE_NAMES.put("ONT", "ON");
        PROVINCE_NAMES.put("MAN.", "MB");
        PROVINCE_NAMES.put("MAN", "MB");
        PROVINCE_NAMES.put("SASK.", "SK");
        PROVINCE_NAMES.put("SASK", "SK");
        PROVINCE_NAMES.put("ALTA.", "AB");
        PROVINCE_NAMES.put("ALTA", "AB");
        PROVINCE_NAMES.put("B.C.", "BC");
        PROVINCE_NAMES.put("N.W.T.", "NT");
        PROVINCE_NAMES.put("NWT", "NT");
        PROVINCE_NAMES.put("Y.T.", "YT");
    }

    private static void putFrenchProvinceName(String name, String code) {
        for (String spelling : List.of(name, name.replace('Î', 'I').replace('É', 'E'))) {
            PROVINCE_NAMES.put(spelling, code);
            PROVINCE_NAMES.put(spelling.replace('-', ' '), code);
        }
    }

    /** Country keywords */
    private static final Set<String> COUNTRY_KEYWORDS = Set.of("CANADA", "CAN", "CA");

    /** PO Box keywords (English and French) */
    private static final Set<String> PO_BOX_KEYWORDS = Set.of("PO", "P.O.", "CP", "C.P", "C.P.", "BOX");

    /** Words that name the post office after a general delivery identifier ({@code GD STN A}, {@code PR SUCC A}) */
    private static final Set<String> STATION_WORDS =
            Set.of("STN", "STATION", "RPO", "LCD", "SUCC", "SUCCURSALE", "COP");

    /** The French ones, the only station words after {@code PR} and {@code POSTE RESTANTE} */
    private static final Set<String> FRENCH_STATION_WORDS = Set.of("SUCC", "SUCCURSALE", "COP");

    /** Station words that a name can have too ({@code G.D. STATION CAFE}, {@code G.D. LCD DISPLAYS}) */
    private static final Set<String> STATION_WORDS_IN_NAMES = Set.of("STATION", "LCD");

    /** Postal code pattern: A1A 1A1 or A1A1A1 */
    private static final Pattern POSTAL_CODE_FSA = Pattern.compile("[A-Z]\\d[A-Z]");

    private static final Pattern POSTAL_CODE_LDU = Pattern.compile("\\d[A-Z]\\d");

    // ---- Instance state ----

    private final AddressComponents.Builder builder = AddressComponents.builder();

    /**
     * True while the unit number in the builder came from a unit written on a line of its own ("APT 4"); see
     * {@link #recordUnitFromOwnLine}.
     */
    private boolean unitFromOwnLine;

    /** True while the unit number in the builder came from a building or floor word ("FLOOR 2", "TOWER B"). */
    private boolean unitIsBuildingPart;

    /**
     * True while the unit number in the builder is the first number of a hyphen pair ("1236" from "1236-1238 QUEEN PL
     * N"), which no unit word marks as a unit; see {@link #recordUnitFromOwnLine}.
     */
    private boolean unitWithoutWord;

    /**
     * The first number of a hyphen pair that was taken as the unit, while the street number in the builder is still the
     * second number of that pair; null otherwise. A unit written with a unit word replaces that unit, and the pair is
     * then given back as the street number ("1236-1238").
     */
    private String hyphenPairFirst;

    /**
     * The tokens of the line whose hyphen pair was taken as unit and street number, when a unit word elsewhere in the
     * address would make that line a street number and a numbered street ("123 - 8 LANE" with "UNIT 5" on another line
     * is number 123 on 8 LANE); null otherwise. See {@link #giveHyphenPairToStreetNumber}.
     */
    private List<TokenInfo> pairLineOfNumberedStreet;

    /** The street name that the line in {@link #pairLineOfNumberedStreet} gave when it was read as unit and number. */
    private String pairLineStreetName;

    /** True when a line before the region line is clearly the street line; see {@link #isNumberedStreetLine}. */
    private boolean addressHasNumberedStreetLine;

    /**
     * True while the care-of in the builder is a name that has a street-type word ({@code TOWN CENTRE}); see
     * {@link #keepAsName}.
     */
    private boolean careOfHasStreetTypeWord;

    /** The lines before the region line; empty for an address written on one line. */
    private final List<List<TokenInfo>> linesBeforeRegion = new ArrayList<>();

    public AddressComponentVisitor() {
        this(ParsingMode.LENIENT);
    }

    public AddressComponentVisitor(ParsingMode parsingMode) {
        builder.parsingMode(parsingMode);
    }

    // ---- Visitor entry point ----

    @Override
    public AddressComponents visitAddress(CanadianAddressParser.AddressContext ctx) {
        logger.debug("Visiting address");

        var bodyCtx = ctx.addressBody();
        if (bodyCtx == null) {
            return builder.build();
        }

        // Collect all non-empty address lines
        List<CanadianAddressParser.AddressLineContext> lines = bodyCtx.addressLine();
        if (lines == null || lines.isEmpty()) {
            return builder.build();
        }

        // Extract token lists for each line (uppercased text with token types)
        List<LineTokens> parsedLines = new ArrayList<>();
        for (var line : lines) {
            LineTokens lt = extractLineTokens(line);
            if (!lt.tokens.isEmpty()) {
                parsedLines.add(lt);
            }
        }

        if (parsedLines.isEmpty()) {
            return builder.build();
        }

        logger.debug("Found {} non-empty lines", parsedLines.size());

        // Plan 7: Split comma-delimited single-line addresses
        // When a single line is split by commas, the result has NO addressee —
        // the first part is delivery and the last part is region.
        boolean commaSplit = false;
        if (parsedLines.size() == 1) {
            List<LineTokens> splitLines = tryCommaSplit(parsedLines.get(0), true);
            if (splitLines == null) {
                // Passing over a unit written first found no place to split: read the line as it was read before
                splitLines = tryCommaSplit(parsedLines.get(0), false);
            }
            if (splitLines != null) {
                parsedLines = splitLines;
                commaSplit = true;
                logger.debug("Comma-split produced {} lines", parsedLines.size());
            }
        }

        // Interpret lines by classification
        if (commaSplit && parsedLines.size() == 1) {
            // Comma-split resolved to a region-only line (e.g., "ST. JOHN'S, NL A1A 1A1")
            interpretRegionLine(parsedLines.get(0));
        } else if (parsedLines.size() == 1) {
            // Single line — could be just a postal code, or a full single-line address
            interpretSingleLine(parsedLines.get(0));
        } else if (commaSplit) {
            // Comma-split: no addressee, first part(s) are delivery, last part is region
            int regionLineIndex = parsedLines.size() - 1;
            interpretRegionLine(parsedLines.get(regionLineIndex));
            for (int i = 0; i < regionLineIndex; i++) {
                interpretDeliveryLine(parsedLines.get(i));
            }
        } else {
            // ---- Phase 1: Region identification (last line, per Canada Post convention) ----
            int regionLineIndex = parsedLines.size() - 1;

            // Peel country line from tail
            if (isCountryLine(parsedLines.get(regionLineIndex))) {
                builder.country(parsedLines.get(regionLineIndex).text);
                regionLineIndex--;
            }

            // Peel postal-code-only line from tail
            if (regionLineIndex >= 1 && isPostalCodeOnlyLine(parsedLines.get(regionLineIndex))) {
                String pc = findPostalCode(parsedLines.get(regionLineIndex));
                if (pc != null) {
                    builder.postalCode(pc);
                    logger.debug("Peeled postal-code-only line: '{}'", pc);
                    regionLineIndex--;
                }
            }

            // Last remaining line → region
            interpretRegionLine(parsedLines.get(regionLineIndex));
            noteLinesBeforeRegion(parsedLines, regionLineIndex);

            // ---- Phase 2: Classify pre-region lines by content anchors ----
            List<ClassifiedLine> classified = new ArrayList<>();
            for (int i = 0; i < regionLineIndex; i++) {
                LineTokens line = parsedLines.get(i);
                LineRole role = classifyLine(line);
                classified.add(new ClassifiedLine(line, role));
                logger.debug("Line {} classified as {}: '{}'", i, role, line.text);
            }

            // ---- Phase 3: Dispatch by classification ----
            boolean addresseeSeen = false;
            for (ClassifiedLine cl : classified) {
                switch (cl.role()) {
                    case DELIVERY -> interpretDeliveryLine(cl.line());
                    case CARE_OF -> setCareOf(extractAfterCareOf(cl.line().tokens));
                    case SITE_INFO -> interpretSiteLine(cl.line());
                    case COUNTRY -> builder.country(cl.line().text);
                    case POSTAL_CODE_ONLY -> {
                        String pc = findPostalCode(cl.line());
                        if (pc != null) builder.postalCode(pc);
                    }
                    case ADDRESSEE -> {
                        if (!addresseeSeen) {
                            interpretAddresseeLine(cl.line());
                            addresseeSeen = true;
                        } else {
                            // Subsequent unanchored lines → route through delivery interpretation
                            interpretDeliveryLine(cl.line());
                        }
                    }
                    default -> interpretDeliveryLine(cl.line());
                }
            }
        }

        // Infer province from postal code if missing
        if (!builder.build().hasProvince() && builder.build().hasPostalCode()) {
            String pc = builder.build().postalCode().replaceAll("\\s", "");
            if (!pc.isEmpty()) {
                String inferred = POSTAL_PREFIX_TO_PROVINCE.get(pc.charAt(0));
                if (inferred != null) {
                    logger.debug("Inferred province {} from postal code {}", inferred, pc);
                    builder.province(inferred);
                }
            }
        }

        return finalizeComponents();
    }

    // ---- Line interpretation methods ----

    private void interpretSingleLine(LineTokens line) {
        // Check if it looks like just a postal code
        if (line.tokens.size() <= 3 && findPostalCode(line) != null) {
            String pc = findPostalCode(line);
            builder.postalCode(pc);
            return;
        }
        // Otherwise, treat the whole line as the addressee and attempt region extraction
        // from the tail end if we can detect postal code / province patterns
        interpretAddresseeLine(line);
    }

    private void interpretAddresseeLine(LineTokens line) {
        builder.addressee(line.text);
    }

    private void interpretRegionLine(LineTokens line) {
        logger.debug("Interpreting region line: '{}'", line.text);
        List<TokenInfo> tokens = line.tokens;

        // Find postal code (either a POSTAL_CODE token, or FSA + LDU split pattern)
        // Skip if already pre-set (Plan 3: postal code peeled from its own line)
        String postalCode = null;
        int postalCodeStartIdx = -1;
        int postalCodeEndIdx = -1;

        boolean postalCodePreSet = builder.build().hasPostalCode();
        if (!postalCodePreSet) {
            for (int i = 0; i < tokens.size(); i++) {
                TokenInfo t = tokens.get(i);
                if (t.type == CanadianAddressParser.POSTAL_CODE) {
                    postalCode = formatPostalCode(t.text);
                    postalCodeStartIdx = i;
                    postalCodeEndIdx = i;
                    break;
                }
                // Split postal code: WORD(A1A) + ALPHANUMERIC(1A1) or NUMBER(1) + WORD(A1) etc.
                if (i < tokens.size() - 1 && isFSA(t.text)) {
                    TokenInfo next = tokens.get(i + 1);
                    if (isLDU(next.text)) {
                        postalCode = t.text + " " + next.text;
                        postalCodeStartIdx = i;
                        postalCodeEndIdx = i + 1;
                        break;
                    }
                    if (i < tokens.size() - 2) {
                        String combined = next.text + tokens.get(i + 2).text;
                        if (isLDU(combined)) {
                            postalCode = t.text + " " + next.text + tokens.get(i + 2).text;
                            postalCodeStartIdx = i;
                            postalCodeEndIdx = i + 2;
                            break;
                        }
                    }
                }
            }

            if (postalCode != null) {
                builder.postalCode(postalCode);
                logger.debug("Found postal code: '{}'", postalCode);
            }
        }

        // Find the province. Scan right-to-left so the province marker nearest the postal code wins:
        // a municipality can itself contain a province code or name ("NIAGARA ON THE LAKE ON L0S 1J0",
        // "NIAGARA ON THE LAKE ONTARIO L0S 1J0"), and the real province is always the last one before
        // the postal code. At each position a 2-letter code is tried first, then full names and informal
        // abbreviations (Plan 1), longest match first so "NEWFOUNDLAND AND LABRADOR" beats "NEWFOUNDLAND".
        // Postal code tokens are skipped rather than used as a bound so a province written after the
        // postal code is still found.
        String province = null;
        int provinceStartIdx = -1;
        int provinceEndIdx = -1;
        for (int i = tokens.size() - 1; i >= 0 && province == null; i--) {
            if (postalCodeStartIdx >= 0 && i >= postalCodeStartIdx && i <= postalCodeEndIdx) continue;
            if (tokens.get(i).type != CanadianAddressParser.WORD) continue;

            String codeCandidate = tokens.get(i).text.toUpperCase();
            if (PROVINCE_CODES.contains(codeCandidate)) {
                province = codeCandidate;
                provinceStartIdx = i;
                provinceEndIdx = i;
                break;
            }

            for (Map.Entry<String, String> entry : PROVINCE_NAMES.entrySet()) {
                String name = entry.getKey();
                String[] nameParts = name.split("\\s+");

                // Check if enough tokens exist starting at position (i - nameParts.length + 1)
                int startPos = i - nameParts.length + 1;
                if (startPos < 0) continue;

                boolean match = true;
                for (int j = 0; j < nameParts.length; j++) {
                    int tokenIdx = startPos + j;
                    if (tokenIdx >= postalCodeStartIdx && tokenIdx <= postalCodeEndIdx && postalCodeStartIdx >= 0) {
                        match = false;
                        break;
                    }
                    String tokenText = tokens.get(tokenIdx).text.toUpperCase();
                    // Strip trailing period for comparison
                    String compareText =
                            tokenText.endsWith(".") ? tokenText.substring(0, tokenText.length() - 1) : tokenText;
                    String namePartCompare = nameParts[j].endsWith(".")
                            ? nameParts[j].substring(0, nameParts[j].length() - 1)
                            : nameParts[j];
                    if (!compareText.equals(namePartCompare) && !tokenText.equals(nameParts[j])) {
                        match = false;
                        break;
                    }
                }

                if (match) {
                    province = entry.getValue();
                    provinceStartIdx = startPos;
                    provinceEndIdx = i;
                    logger.debug("Matched province name '{}' → '{}'", name, province);
                    break;
                }
            }
        }

        if (province != null) {
            // The same 2-letter province code written again before the province ("LANGLEY BC BC",
            // "TORONTO ON ONTARIO", "LANGLEY BC V1M 2B3 BC") is an extra copy, not the end of the
            // municipality, so the province starts at the earliest copy. Commas and the postal code
            // between copies are skipped; any other token between them ends the search. Only a code
            // is dropped this way, never a province name: in "QUEBEC QC" the word before the
            // province is the municipality. The cost: a municipality whose name really ends in its
            // own province code loses that word.
            for (int i = provinceStartIdx - 1; i >= 0; i--) {
                TokenInfo t = tokens.get(i);
                if (t.type == CanadianAddressParser.COMMA) continue;
                if (postalCodeStartIdx >= 0 && i >= postalCodeStartIdx && i <= postalCodeEndIdx) continue;
                if (t.type != CanadianAddressParser.WORD || !t.text.equalsIgnoreCase(province)) break;
                provinceStartIdx = i;
            }

            builder.province(province);
            logger.debug("Found province: '{}'", province);
        }

        // Find country (check last tokens)
        int countryIdx = -1;
        for (int i = tokens.size() - 1; i >= 0; i--) {
            if (i >= postalCodeStartIdx && i <= postalCodeEndIdx) continue;
            if (i >= provinceStartIdx && i <= provinceEndIdx) continue;
            if (tokens.get(i).type == CanadianAddressParser.WORD
                    && COUNTRY_KEYWORDS.contains(tokens.get(i).text.toUpperCase())) {
                builder.country(tokens.get(i).text.toUpperCase());
                countryIdx = i;
                break;
            }
        }

        // Everything before province/postalCode/country is the municipality
        int municipalityEnd = tokens.size();
        if (provinceStartIdx >= 0) municipalityEnd = Math.min(municipalityEnd, provinceStartIdx);
        if (postalCodeStartIdx >= 0) municipalityEnd = Math.min(municipalityEnd, postalCodeStartIdx);
        if (countryIdx >= 0) municipalityEnd = Math.min(municipalityEnd, countryIdx);

        StringBuilder munBuilder = new StringBuilder();
        for (int i = 0; i < municipalityEnd; i++) {
            TokenInfo t = tokens.get(i);
            // Skip commas in municipality (e.g., "TORONTO, ON")
            if (t.type == CanadianAddressParser.COMMA) continue;
            if (!munBuilder.isEmpty()) munBuilder.append(" ");
            munBuilder.append(t.text);
        }
        String municipality = munBuilder.toString().trim();
        if (!municipality.isEmpty()) {
            builder.municipality(municipality);
            logger.debug("Found municipality: '{}'", municipality);
        }

        // Check for country after postal code
        if (countryIdx < 0 && postalCodeEndIdx >= 0) {
            for (int i = postalCodeEndIdx + 1; i < tokens.size(); i++) {
                if (tokens.get(i).type == CanadianAddressParser.WORD
                        && COUNTRY_KEYWORDS.contains(tokens.get(i).text.toUpperCase())) {
                    builder.country(tokens.get(i).text.toUpperCase());
                    break;
                }
            }
        }
    }

    private void interpretDeliveryLine(LineTokens line) {
        logger.debug("Interpreting delivery line: '{}'", line.text);
        List<TokenInfo> tokens = line.tokens;

        if (tokens.isEmpty()) return;

        TokenInfo firstToken = tokens.get(0);
        String firstText = firstToken.text.toUpperCase();

        // Check for care-of: C/O or A/S pattern
        if (isCareOfLine(tokens)) {
            // Extract the name after C/O or A/S
            String careOfName = extractAfterCareOf(tokens);
            setCareOf(careOfName);
            return;
        }

        // Check for PO Box: starts with PO, CP, BOX, P.O., C.P.
        if (isPostalBoxLine(tokens)) {
            interpretPoBoxLine(tokens);
            return;
        }

        if (isRuralRouteLine(tokens)) {
            interpretRuralRouteLine(tokens);
            return;
        }

        if (isGeneralDeliveryLine(tokens)) {
            interpretGeneralDeliveryLine();
            return;
        }

        if (isNameLikeGeneralDelivery(tokens)) {
            // Kept where the parser keeps lines it cannot place. GD is also a street type, so without this the line
            // would be read as a street and replace the one the street line gives
            keepAsName(line.text, false);
            return;
        }

        // Check for site info: starts with SITE or COMP
        if (isSiteLine(tokens)) {
            interpretSiteLine(line);
            return;
        }

        // A line that holds only units ("APT 4", "SUITE 200 FLOOR 2", "2ND FLOOR") sets the unit and leaves the
        // street fields to the street line. Read as a street line it would take the unit value for the street
        // number or name and overwrite what the street line set. recordUnitFromOwnLine says which unit is kept
        // when the address gives more than one.
        List<UnitPart> unitParts = unitOnlyLine(tokens);
        if (unitParts != null) {
            for (UnitPart part : unitParts) {
                recordUnitFromOwnLine(part.value(), part.designator());
            }
            return;
        }

        // Check if line starts with a unit designator (APT 5, APT. 5, etc.)
        if (isUnitDesignator(firstText)) {
            if (addressHasNumberedStreetLine && !hasStreetNumberAfterLeadingUnit(tokens)) {
                // Another line is clearly the street and this one gives no street number of its own
                // ("APT 3 BSMT", "SUITE 3400 FIRST CANADIAN PLACE", "TOWER RD"). Keep the unit it starts with,
                // when it starts with one, and leave the street fields alone.
                String leadingUnit = leadingUnitValue(tokens);
                if (leadingUnit != null) {
                    recordUnitFromOwnLine(leadingUnit, firstText);
                } else {
                    // Nothing was taken from the line: keep it where the parser keeps lines it cannot place
                    keepAsName(line.text, false);
                }
                return;
            }
            interpretCivicLineWithLeadingUnit(tokens);
            return;
        }

        // Plan 4: Check for concatenated unit+number (APT5, STE200, APT.5)
        UnitSplit unitSplit = tryExtractUnitPrefix(firstText);
        if (unitSplit != null) {
            if (addressHasNumberedStreetLine && !startsWithStreetNumberAndWord(tokens, 1)) {
                // "APT204 BUZZER 1234" beside a line that is clearly the street: as for "APT 204 BUZZER 1234",
                // keep the unit and leave the street fields alone
                recordUnitFromOwnLine(unitSplit.unitNumber, unitSplit.designator);
                return;
            }
            recordUnitFromStreetLine(unitSplit.unitNumber, unitSplit.designator);
            // Continue parsing remaining tokens as civic line (skip first token)
            int idx = 1;
            int afterComma = skipCommas(tokens, 1);
            if (isNumberToken(tokens, afterComma)) {
                // "APT204, 250 KING ST W": a comma may set the unit off from the street number
                idx = afterComma;
            }
            if (idx < tokens.size()
                    && (tokens.get(idx).type == CanadianAddressParser.NUMBER
                            || tokens.get(idx).type == CanadianAddressParser.ALPHANUMERIC)) {
                idx = takeStreetNumber(tokens, idx, true);
                builder.addressType(AddressType.CIVIC);
                idx = handlePostCivicSlashPattern(tokens, idx);
            }
            interpretStreetTokens(tokens, idx);
            return;
        }

        // Check if line starts with NUMBER or ALPHANUMERIC → likely civic address
        // Also handle parenthetical civic numbers: (3195) SOME ST → skip leading parens
        if (firstToken.type == CanadianAddressParser.NUMBER || firstToken.type == CanadianAddressParser.ALPHANUMERIC) {
            interpretCivicLine(tokens);
            return;
        }
        if (firstToken.type == CanadianAddressParser.LPAREN && tokens.size() >= 2) {
            TokenInfo second = tokens.get(1);
            if (second.type == CanadianAddressParser.NUMBER || second.type == CanadianAddressParser.ALPHANUMERIC) {
                // Strip leading/trailing parens and parse as civic: (3195) ST → 3195 ST
                List<TokenInfo> stripped = new ArrayList<>();
                for (TokenInfo tk : tokens) {
                    if (tk.type != CanadianAddressParser.LPAREN && tk.type != CanadianAddressParser.RPAREN) {
                        stripped.add(tk);
                    }
                }
                interpretCivicLine(stripped);
                return;
            }
        }

        // Check if this looks like a street name without a number (e.g., "MAIN STREET"). Beside the line that is the
        // delivery line it may be a name instead ("TOWN CENTRE" with "PO BOX 100"), which is kept in care-of below
        if (looksLikeStreetLine(tokens) && !isNameBesideDeliveryLine(tokens)) {
            interpretStreetOnlyLine(tokens);
            return;
        }

        // Default: additional addressee or delivery information, such as an organization, a department or a building
        keepAsName(line.text, looksLikeStreetLine(tokens));
    }

    /**
     * Keeps a line that is a name in care-of, which holds one line. The first name line is kept, but a name with a
     * street-type word gives way to one without: of {@code TOWN CENTRE} and {@code BOB JONES}, in either order,
     * {@code BOB JONES} is kept.
     */
    private void keepAsName(String name, boolean hasStreetTypeWord) {
        if (!builder.build().hasCareOf() || (careOfHasStreetTypeWord && !hasStreetTypeWord)) {
            builder.careOf(name);
            careOfHasStreetTypeWord = hasStreetTypeWord;
        }
    }

    /** Sets the care-of from a line that says it is one ({@code C/O BOB JONES}). No name line replaces it. */
    private void setCareOf(String name) {
        builder.careOf(name);
        careOfHasStreetTypeWord = false;
    }

    // ---- Delivery line sub-interpreters ----

    private void interpretCivicLine(List<TokenInfo> tokens) {
        // One street number (possibly with a suffix like 123A), or two numbers joined by a hyphen. A unit from a
        // line of its own ("RM 710D", "2ND FLOOR") came with a unit word.
        int idx = takeStreetNumber(tokens, 0, unitFromOwnLine);
        builder.addressType(AddressType.CIVIC);

        // Plan 2+6: Check for fraction or dual civic after street number
        idx = handlePostCivicSlashPattern(tokens, idx);

        // Remaining tokens: street name, type, direction
        interpretStreetTokens(tokens, idx);

        if (hyphenPairFirst != null && readHyphenPair(tokens, 0, true) == PairReading.NUMBER_AND_NUMBERED_STREET) {
            // The line's pair was taken as unit and street number, and with a unit word it would be a street
            // number and a numbered street: a unit word on another line will make it one. Asking again here
            // gives the answer takeStreetNumber would have had, because reading the street words changes
            // neither the tokens nor the province and postal code that the answer depends on
            pairLineOfNumberedStreet = tokens;
            pairLineStreetName = builder.build().streetName();
        }
    }

    /**
     * Plans 2+6: After extracting civic number, check for fraction (1/2) or dual civic (123/125). Fractions:
     * denominator in {2,3,4,8} and numerator < denominator → append to street number. Dual civics: otherwise → append
     * "/{number}" to street number. Returns the updated index past consumed tokens.
     */
    private int handlePostCivicSlashPattern(List<TokenInfo> tokens, int idx) {
        if (idx >= tokens.size()) return idx;

        // Plan 2: fraction — NUMBER SLASH NUMBER pattern (e.g., "123 1/2 MAIN ST")
        FractionResult fraction = tryParseFraction(tokens, idx);
        if (fraction != null) {
            String currentStreetNum = builder.build().streetNumber();
            builder.streetNumber(currentStreetNum + " " + fraction.fraction);
            return idx + fraction.tokensConsumed;
        }

        // Plan 6: dual civic — SLASH NUMBER pattern directly after civic (e.g., "123/125 MAIN ST")
        // Tokens: NUMBER(123) SLASH(/) NUMBER(125) WORD(MAIN) WORD(ST)
        // At this point idx is right after civic number, so tokens[idx] is SLASH
        if (idx + 1 < tokens.size()
                && tokens.get(idx).type == CanadianAddressParser.SLASH
                && tokens.get(idx + 1).type == CanadianAddressParser.NUMBER) {
            String currentStreetNum = builder.build().streetNumber();
            builder.streetNumber(currentStreetNum + "/" + tokens.get(idx + 1).text);
            return idx + 2;
        }

        return idx;
    }

    private void interpretCivicLineWithLeadingUnit(List<TokenInfo> tokens) {
        // Pattern: DESIGNATOR [unitValue] civicNumber streetName [streetType] [direction]
        int idx = 1; // skip the designator
        if (idx >= tokens.size()) return;

        String designator = tokens.get(0).text;

        // Try to coalesce adjacent compound tokens into a single unit value (1/2, 405-2, 1101.1)
        // A comma may separate the unit value from the civic number in the French form (APP 4, 123, RUE ...).
        CompoundResult compound = tryCoalesceAdjacentCompound(tokens, idx);
        if (compound != null) {
            int afterCompound = skipCommas(tokens, idx + compound.tokensConsumed);
            boolean hasFollowingCivic = afterCompound < tokens.size()
                    && (tokens.get(afterCompound).type == CanadianAddressParser.NUMBER
                            || tokens.get(afterCompound).type == CanadianAddressParser.ALPHANUMERIC);
            if (hasFollowingCivic) {
                recordUnitFromStreetLine(compound.text, designator);
                idx = afterCompound;
            }
            // else: no following civic — fall through to existing single-token logic
        }

        // Existing single-token heuristic (only if compound didn't consume)
        if (idx == 1) {
            TokenInfo candidate = tokens.get(idx);
            int afterCandidate = skipCommas(tokens, idx + 1);
            boolean hasFollowingCivic = afterCandidate < tokens.size()
                    && (tokens.get(afterCandidate).type == CanadianAddressParser.NUMBER
                            || tokens.get(afterCandidate).type == CanadianAddressParser.ALPHANUMERIC);

            if (candidate.type == CanadianAddressParser.ALPHANUMERIC) {
                // Digit-starting mixed token (5A, 2B) — always a unit identifier when designator is present
                recordUnitFromStreetLine(candidate.text, designator);
                idx = afterCandidate;
            } else if ((candidate.type == CanadianAddressParser.WORD || candidate.type == CanadianAddressParser.NUMBER)
                    && hasFollowingCivic) {
                // WORD or NUMBER followed by civic number → unit value (APT A 394, APT 5 394, APP 4, 123)
                recordUnitFromStreetLine(candidate.text, designator);
                idx = afterCandidate;
            }
            // else: single NUMBER with no following civic → it IS the civic (APT 394 QUEEN ST)
            // else: WORD with no following civic → street parsing, from the unit word or after it (see below)
        }

        // Next should be the civic/street number
        if (idx < tokens.size()
                && (tokens.get(idx).type == CanadianAddressParser.NUMBER
                        || tokens.get(idx).type == CanadianAddressParser.ALPHANUMERIC)) {
            if (idx > 1) {
                // A unit and its unit word came first: "RM 710D 1236-1238 QUEEN PL N"
                idx = takeStreetNumber(tokens, idx, true);
            } else {
                // "APT 394 QUEEN ST": the number straight after the unit word is the street number. Two numbers
                // with a hyphen are not read as a pair there ("APT 394-396 QUEEN ST" gives number 394)
                setStreetNumber(tokens.get(idx).text);
                idx++;
            }
            builder.addressType(AddressType.CIVIC);
            idx = handlePostCivicSlashPattern(tokens, idx);
        }

        if (idx == 1 && unitWordStartsStreetName(tokens)) {
            // "TOWER HILL RD", "STE ANNE RD": neither a unit value nor a street number came after the unit word
            idx = 0;
        }

        // Remaining: street name, type, direction
        interpretStreetTokens(tokens, idx);
    }

    /**
     * True when the unit word a line starts with is the first word of the street's name: the token after it is a word
     * that is neither a value this unit word can have nor another unit word ({@code TOWER HILL RD}, {@code STE ANNE
     * RD}, {@code BUR OAK AVE}, {@code TOWER RD}). The caller has already found that no street number follows.
     *
     * <p>A letter after the unit word is a value it can have ({@code APT B QUEEN ST}), and so is a word from
     * {@link #isUnitValueWord} after an apartment, suite or unit word ({@code APT MAIN ST}). On those lines the unit
     * word is not part of the name.
     */
    private static boolean unitWordStartsStreetName(List<TokenInfo> tokens) {
        TokenInfo next = tokens.get(1);
        if (next.type != CanadianAddressParser.WORD || isUnitDesignator(next.text.toUpperCase())) return false;
        boolean wordValueAllowed =
                WORD_VALUE_DESIGNATORS.contains(stripPeriod(tokens.get(0).text.toUpperCase()));
        return unitValue(tokens, 1, 2, wordValueAllowed) == null;
    }

    /**
     * True when the tokens from {@code idx} are two numbers joined by a hyphen ("1236-1238", "5-123", "10123 - 99").
     */
    private static boolean isNumberHyphenNumber(List<TokenInfo> tokens, int idx) {
        return idx + 2 < tokens.size()
                && tokens.get(idx).type == CanadianAddressParser.NUMBER
                && tokens.get(idx + 1).type == CanadianAddressParser.HYPHEN
                && tokens.get(idx + 2).type == CanadianAddressParser.NUMBER;
    }

    /** How a street ends when the number in front of its type is its name; see {@link #endOfNumberedStreet}. */
    private enum StreetEnd {
        /** The number is not certainly a street's name. */
        NOT_A_NUMBERED_STREET,
        /** A street type follows the number and nothing follows the type but directions. */
        END_OF_LINE,
        /** A street type follows the number, and after the type and its directions comes a unit with a unit word. */
        UNIT
    }

    /**
     * Says whether the number at {@code idx}, the second of two numbers joined by a hyphen, is the name of a numbered
     * street, and how that street ends.
     *
     * <p>Canada Post writes a unit and a street number with a hyphen ("5-123 MAIN ST") and a numbered street with a
     * space and no hyphen ("10123 99 ST NW"), so by its rules two numbers with a hyphen are unit and street number.
     * People also write the hyphen before a numbered street ("10123 - 99 ST NW"). The number is read as a street's name
     * when a street type comes next and the street ends there: nothing follows the type but direction words, and then a
     * unit ("99 ST NW", "68 AVE", "8 LINE", "99 STREET NORTHWEST", "99 ST NW SUITE 500", "99 ST NW 2ND FLOOR"). The
     * unit is anything a line that holds only units may hold ({@link #unitOnlyLine}), or a unit word whose value starts
     * with a single letter or with a code that has a digit. Read as a street number, the number would leave the street
     * with no name.
     *
     * <p>Which type words count depends on {@code unitKnown}. When no unit word gives the unit, the two numbers may be
     * unit and street number, and only a type that numbered streets use is trusted ({@link #NUMBERED_STREET_TYPES}):
     * "7-9 FRONT O" is unit 7 at 9 on Front. When a unit word gives the unit, the two numbers are not unit and number,
     * and any street type counts but the few that are whole street names ({@link #TYPE_WORDS_THAT_NAME_A_STREET}); the
     * caller then also requires the first number to be the larger, since the other reading is a range of street numbers
     * and a range goes up.
     *
     * <p>An avenue word followed by a single letter is not settled by the words, because the letter can be the avenue's
     * name: "4 AVE S" is 4 Avenue South in Lethbridge and "AVENUE S" is a street in Saskatoon. Three things settle it.
     * In Alberta and British Columbia the letter is always a direction
     * ({@link #PROVINCES_WITHOUT_AVENUE_NAMED_BY_DIRECTION}). Elsewhere, a second direction after the letter makes the
     * letter the name ({@link #secondDirectionFollows}: "512-110 AVENUE S S" is on Avenue S South), and a number below
     * 100 is the avenue's name and the letter its direction ({@link #isBelowHundred}: "1237 - 4 AVE S" is number 1237
     * on 4 AVE S in Saskatoon). That leaves a number of 100 or more before one letter ("5-123 AVENUE N"). With no unit
     * word the letter is then the name, and the two numbers stay unit and street number. When a unit word gives the
     * unit the letter is a direction: the caller asks only about a pair that goes down, and on an avenue named by the
     * letter such a pair would be a range that goes down.
     *
     * @param unitKnown true when a unit word gives the address its unit, so the first number is not the unit
     */
    private StreetEnd endOfNumberedStreet(List<TokenInfo> tokens, int idx, boolean unitKnown) {
        int next = idx + 1;
        if (next >= tokens.size() || tokens.get(next).type != CanadianAddressParser.WORD) {
            return StreetEnd.NOT_A_NUMBERED_STREET;
        }
        String type = stripPeriod(tokens.get(next).text.toUpperCase());
        if (unitKnown
                ? !isStreetType(type) || TYPE_WORDS_THAT_NAME_A_STREET.contains(type)
                : !NUMBERED_STREET_TYPES.contains(type)) {
            return StreetEnd.NOT_A_NUMBERED_STREET;
        }
        boolean letterMayNameAvenue = AVENUE_WORDS.contains(type) && !avenueLetterIsDirection();
        boolean first = true;
        for (int i = next + 1; i < tokens.size(); i++) {
            TokenInfo t = tokens.get(i);
            if (isPunctuation(t)) continue;
            String word = t.text.toUpperCase();
            if (first
                    && letterMayNameAvenue
                    && isSingleLetter(stripPeriod(word))
                    && (secondDirectionFollows(tokens, i) || (!unitKnown && !isBelowHundred(tokens.get(idx).text)))) {
                return StreetEnd.NOT_A_NUMBERED_STREET;
            }
            first = false;
            // The list holds "N.E." with its periods and "N" without, so try the word both ways
            if (DIRECTIONS.contains(word) || DIRECTIONS.contains(stripPeriod(word))) continue;
            if (tryExtractUnitPrefix(word) != null) return StreetEnd.UNIT;
            // A unit after the street is whatever a unit-only line may hold: "UNIT BSMT", "2ND FLOOR"
            if (unitOnlyLine(tokens.subList(i, tokens.size())) != null) return StreetEnd.UNIT;
            // A unit word counts only with a value after it: "AVENUE STE CROIX" is a street, STE is not a suite
            if (!isUnitDesignator(word) || i + 1 >= tokens.size()) return StreetEnd.NOT_A_NUMBERED_STREET;
            String value = tokens.get(i + 1).text;
            return isSingleLetter(value) || value.chars().anyMatch(Character::isDigit)
                    ? StreetEnd.UNIT
                    : StreetEnd.NOT_A_NUMBERED_STREET;
        }
        return StreetEnd.END_OF_LINE;
    }

    /**
     * True when the region line puts the address in a province where a direction letter after an avenue word is never
     * the avenue's name. The province is the one written, or else the one the postal code's first letter gives.
     */
    private boolean avenueLetterIsDirection() {
        return PROVINCES_WITHOUT_AVENUE_NAMED_BY_DIRECTION.contains(provinceOfRegion());
    }

    /** The province written on the region line, or else the one its postal code's first letter gives, or "". */
    private String provinceOfRegion() {
        AddressComponents region = builder.build();
        String province = region.province();
        if (province.isEmpty() && region.hasPostalCode()) {
            province =
                    POSTAL_PREFIX_TO_PROVINCE.getOrDefault(region.postalCode().charAt(0), "");
        }
        return province;
    }

    /**
     * True when another direction follows the single letter at {@code idx}, which makes the letter an avenue's name:
     * "AVENUE S S" is Avenue S South in Saskatoon, and no numbered avenue has two directions. All 1,910 register
     * addresses in Saskatchewan on an avenue named N, S, E, W or O are written with a direction after the letter. Two
     * letters that spell one direction with a space between them ("N W", "S O") do not count.
     */
    private static boolean secondDirectionFollows(List<TokenInfo> tokens, int idx) {
        String letter = stripPeriod(tokens.get(idx).text.toUpperCase());
        for (int i = idx + 1; i < tokens.size(); i++) {
            if (isPunctuation(tokens.get(i))) continue;
            String word = tokens.get(i).text.toUpperCase();
            String bare = stripPeriod(word);
            boolean oneDirectionInTwoLetters = (letter.equals("N") || letter.equals("S"))
                    && (bare.equals("E") || bare.equals("W") || bare.equals("O"));
            return (DIRECTIONS.contains(word) || DIRECTIONS.contains(bare)) && !oneDirectionInTwoLetters;
        }
        return false;
    }

    /**
     * True when a whole number, written in digits, is below 100. Such a number before an avenue word and a direction
     * letter is the avenue's name and not a street number on an avenue named by the letter: where street numbers count
     * blocks in hundreds, a street has none below 100. Of the register's 2,013 addresses on an avenue named N, S, E, W
     * or O, Saskatoon's 1,894 start at 101 and Ottawa's 91 at 1305; the 28 with a lower number are in Moose Jaw, where
     * a second direction follows the letter, and in Mont-Louis QC (12). Outside Alberta and British Columbia, 37,216 of
     * the 37,548 addresses on a numbered avenue with a one-letter direction are on an avenue numbered below 100.
     */
    private static boolean isBelowHundred(String number) {
        return number.replaceFirst("^0+", "").length() <= 2;
    }

    private static boolean isSingleLetter(String text) {
        return text.length() == 1 && Character.isLetter(text.charAt(0));
    }

    /** True when the first of two whole numbers, written in digits, is the larger. */
    private static boolean isGreater(String first, String second) {
        String a = first.replaceFirst("^0+", "");
        String b = second.replaceFirst("^0+", "");
        return a.length() != b.length() ? a.length() > b.length() : a.compareTo(b) > 0;
    }

    /** What two numbers joined by a hyphen mean; see {@link #readHyphenPair}. */
    private enum PairReading {
        /** A unit and a street number, as Canada Post writes them: "5-123 MAIN ST" is unit 5 at 123. */
        UNIT_AND_NUMBER,
        /** A range of street numbers, both kept as the street number: "1236-1238". */
        RANGE,
        /** A street number, then a street named by the second number: "10123 - 99 ST NW". */
        NUMBER_AND_NUMBERED_STREET
    }

    /**
     * Says what the two numbers joined by a hyphen at {@code idx} mean, from the words read so far. A unit word found
     * later, after the street on the same line or on another line, changes the reading in
     * {@link #giveHyphenPairToStreetNumber}.
     *
     * <p>They are a street number and a numbered street when the words after the second number settle it with no unit
     * word at all ("10123 - 99 ST NW"; see {@link #endOfNumberedStreet}). They are that too when a unit word gives the
     * unit, the first number is the larger, and a street type follows the second with nothing after it but a direction
     * or a unit: the other reading is a range of street numbers, and a range goes up ("SUITE 1 1237 - 4 AVE S" is
     * number 1237 on 4 AVE S). The unit word may come before the pair, on a line of its own, or after the street on the
     * pair's own line ("123 - 8 LANE UNIT 5").
     *
     * <p>Otherwise, when a unit word gives the unit, the first number is not the unit and the two are a range ("RM 710D
     * 1236-1238 QUEEN PL N", "FLOOR 2 5-123 MAIN ST", "APP 4 1236-1238 RANG NORD"). With no unit word they are unit and
     * street number.
     *
     * @param unitKnown true when a unit word has already given the address its unit, on a line of its own or earlier on
     *     this line
     */
    private PairReading readHyphenPair(List<TokenInfo> tokens, int idx, boolean unitKnown) {
        int second = idx + 2;
        if (endOfNumberedStreet(tokens, second, false) != StreetEnd.NOT_A_NUMBERED_STREET) {
            return PairReading.NUMBER_AND_NUMBERED_STREET;
        }
        // How the street ends if the second number is a numbered street's name and a unit word gives the unit
        StreetEnd withUnitWord = isGreater(tokens.get(idx).text, tokens.get(second).text)
                ? endOfNumberedStreet(tokens, second, true)
                : StreetEnd.NOT_A_NUMBERED_STREET;
        if (withUnitWord == StreetEnd.UNIT || (unitKnown && withUnitWord == StreetEnd.END_OF_LINE)) {
            return PairReading.NUMBER_AND_NUMBERED_STREET;
        }
        return unitKnown ? PairReading.RANGE : PairReading.UNIT_AND_NUMBER;
    }

    /**
     * Sets the street number from the tokens at {@code idx} and returns the index of the first street token after it.
     * Two numbers joined by a hyphen are read as {@link #readHyphenPair} says: the first is the unit and the second the
     * street number, or both are the street number, or the first is the street number and the street starts at the
     * second.
     *
     * @param unitKnown true when a unit word has already given the address its unit, on a line of its own or earlier on
     *     this line
     */
    private int takeStreetNumber(List<TokenInfo> tokens, int idx, boolean unitKnown) {
        String first = tokens.get(idx).text;
        if (!isNumberHyphenNumber(tokens, idx)) {
            setStreetNumber(first);
            return idx + 1;
        }
        String second = tokens.get(idx + 2).text;
        return switch (readHyphenPair(tokens, idx, unitKnown)) {
            case UNIT_AND_NUMBER -> {
                takePairAsUnitAndNumber(first, second);
                yield idx + 3;
            }
            case RANGE -> {
                setStreetNumber(first + "-" + second);
                yield idx + 3;
            }
            case NUMBER_AND_NUMBERED_STREET -> {
                // The street tokens start at the hyphen, which is passed over: "10123 - 99 ST NW" is number 10123
                // on 99 ST NW
                setStreetNumber(first);
                yield idx + 1;
            }
        };
    }

    /** Reads a hyphen pair the way Canada Post writes it: "5-123" is unit 5 at street number 123. */
    private void takePairAsUnitAndNumber(String first, String second) {
        recordUnitFromStreetLine(first, null);
        setStreetNumber(second);
        hyphenPairFirst = first;
    }

    /** Sets the street number from a street line. The number no longer belongs to an earlier hyphen pair. */
    private void setStreetNumber(String text) {
        builder.streetNumber(text);
        hyphenPairFirst = null;
        pairLineOfNumberedStreet = null;
    }

    /**
     * Records a unit written on a line of its own ("APT 4"). When the address has already given a unit, the one kept
     * is, in order: a unit proper with its unit word on the street line ("123 MAIN ST APT 7"); a unit proper on a line
     * of its own; a building or floor word on the street line ("123 MAIN ST FLOOR 2"); a building or floor word on a
     * line of its own; the first number of a hyphen pair ("5-123 MAIN ST"), which no unit word marks as a unit. Between
     * two of the same kind on lines of their own, the first is kept. The order of the lines does not matter otherwise.
     *
     * <p>When a unit with a unit word replaces the first number of a hyphen pair, the pair is read as a range of street
     * numbers and both go to the street number ("1236-1238 QUEEN PL N" with "RM 710D" gives unit 710D at 1236-1238, and
     * with "2ND FLOOR" unit 2 at 1236-1238).
     *
     * @param designator the unit word the value followed
     */
    private void recordUnitFromOwnLine(String value, String designator) {
        boolean buildingPart = isBuildingPartDesignator(designator);
        boolean replacesBuildingPart = unitIsBuildingPart && !buildingPart;
        if (!builder.build().hasUnitNumber() || replacesBuildingPart || unitWithoutWord) {
            builder.unitNumber(unitAsRecorded(value, designator));
            if (unitWithoutWord) {
                giveHyphenPairToStreetNumber();
            }
            unitFromOwnLine = true;
            unitIsBuildingPart = buildingPart;
            unitWithoutWord = false;
        }
    }

    /**
     * Records a unit found on a line that holds more than the unit, normally the street line. It replaces a unit that
     * came from a line of its own, except that a building or floor word here ("123 MAIN ST FLOOR 2") does not replace a
     * unit proper from its own line ("UNIT 4B"). After a hyphen pair on the same line, a unit with a unit word replaces
     * the pair's first number and the pair becomes the street number ("5-123 MAIN ST APT 7" is unit 7 at 5-123, "5-123
     * MAIN ST FLOOR 2" is unit 2 at 5-123).
     *
     * @param designator the unit word the value followed, or null when there was none ("5-123 MAIN ST")
     */
    private void recordUnitFromStreetLine(String value, String designator) {
        boolean buildingPart = designator != null && isBuildingPartDesignator(designator);
        if (unitFromOwnLine && !unitIsBuildingPart && buildingPart) {
            return;
        }
        builder.unitNumber(unitAsRecorded(value, designator));
        if (designator != null) {
            giveHyphenPairToStreetNumber();
        }
        unitFromOwnLine = false;
        unitIsBuildingPart = buildingPart;
        unitWithoutWord = designator == null;
    }

    /**
     * Called when a unit with a unit word has just replaced the first number of a hyphen pair. Puts that number back in
     * front of the street number ("1238" becomes "1236-1238") when the street number is still the one the pair gave.
     * The number goes back even when it repeats the new unit ("4-123 MAIN ST" with "APT 4" is unit 4 at 4-123): the
     * unit word is the surer sign, and the pair may be a range all the same.
     *
     * <p>When the pair's line would have been a street number and a numbered street had the unit word come first, the
     * line is read again that way, so that the order of the lines does not matter: "123 - 8 LANE" then "UNIT 5" is
     * number 123 on 8 LANE, as "UNIT 5" then "123 - 8 LANE" is. This cannot be settled when the pair's line is first
     * read, because it depends on what the lines in between say: a line with a street number of its own replaces the
     * pair's line altogether, and a line that names another street makes the pair a range.
     */
    private void giveHyphenPairToStreetNumber() {
        String first = hyphenPairFirst;
        List<TokenInfo> line = pairLineOfNumberedStreet;
        hyphenPairFirst = null;
        pairLineOfNumberedStreet = null;
        if (first == null) return;
        if (line != null && pairLineStreetName.equals(builder.build().streetName())) {
            // The name, the type and the direction are this line's already, and reading it again replaces all three
            builder.streetNumber(first);
            interpretStreetTokens(line, 1);
        } else {
            builder.streetNumber(first + "-" + builder.build().streetNumber());
        }
    }

    /** The number of tokens on the line, not counting commas at its end ("APT 4," has two). */
    private static int countWithoutTrailingCommas(List<TokenInfo> tokens) {
        int count = tokens.size();
        while (count > 1 && tokens.get(count - 1).type == CanadianAddressParser.COMMA) {
            count--;
        }
        return count;
    }

    /** Removes periods from the end of a unit value ("4." from "APT 4.", "A." from "APT A."). */
    private static String stripTrailingDots(String text) {
        int end = text.length();
        while (end > 1 && text.charAt(end - 1) == '.') {
            end--;
        }
        return text.substring(0, end);
    }

    /** One unit read from a line that holds only units: the unit word and the value that followed it. */
    private record UnitPart(String designator, String value) {}

    /**
     * Reads a line that holds only units, or returns null when the line holds anything else. Such a line is one or more
     * unit words, each followed by its value: {@code APT 4}, {@code APT4}, {@code SUITE 200 FLOOR 2}, {@code BLDG 4,
     * UNIT 12}. An ordinal before a floor word counts too ({@code 2ND FLOOR}, {@code 3E ÉTAGE}). Commas between units
     * and at the end of the line are ignored.
     *
     * <p>A value is made of numbers, single letters and codes that contain a digit ({@code 4}, {@code A}, {@code 4B},
     * {@code B2}, {@code A-101}, {@code 4-A}, {@code 405-2}, {@code 1/2}, {@code 12 B}); see {@link #unitValue}. Any
     * other word means the line is not a unit line, which is what keeps {@code APT 394 QUEEN ST} and {@code TOWER RD}
     * out. Two exceptions, both only after an apartment, suite or unit word: a single word from the list in
     * {@link #isUnitValueWord} ({@code APT BSMT}, {@code UNIT UPPER}), and a second unit word used as the value
     * ({@code UNIT PH}).
     */
    private static List<UnitPart> unitOnlyLine(List<TokenInfo> tokens) {
        int end = countWithoutTrailingCommas(tokens);

        List<UnitPart> parts = new ArrayList<>();
        // A penthouse word that introduced the next unit word ("PENTHOUSE SUITE 4"); it stays the unit word
        String penthouseAhead = null;
        int i = 0;
        while (i < end) {
            TokenInfo t = tokens.get(i);
            if (t.type == CanadianAddressParser.COMMA) {
                i++;
                continue;
            }
            String floor = floorNumberAt(tokens, i, end);
            if (floor != null) {
                // "2ND FLOOR": the number comes before the floor word
                parts.add(new UnitPart("FLOOR", floor));
                penthouseAhead = null;
                i += 2;
                continue;
            }
            if (t.type != CanadianAddressParser.WORD) return null;
            String word = t.text.toUpperCase();

            if (!isUnitDesignator(word)) {
                // "APT4": unit word and value written together
                UnitSplit joined = tryExtractUnitPrefix(word);
                if (joined == null) return null;
                parts.add(new UnitPart(joined.designator(), stripTrailingDots(joined.unitNumber())));
                penthouseAhead = null;
                i++;
                continue;
            }

            boolean wordValueAllowed = WORD_VALUE_DESIGNATORS.contains(stripPeriod(word));
            int valueStart = i + 1;
            int valueEnd = valueStart;
            while (valueEnd < end && !startsUnitPart(tokens, valueEnd, end)) {
                valueEnd++;
            }

            if (valueEnd == valueStart) {
                // No value: the line ends here, or a comma or another unit word follows
                boolean unitWordFollows = valueStart < end && tokens.get(valueStart).type == CanadianAddressParser.WORD;
                if (!unitWordFollows) return null;
                if (valueStart < end - 1) {
                    // "APT PH 2": the first unit word only introduces the second
                    // A penthouse word stays the unit word in front of an apartment, suite or unit word, but
                    // not in front of a floor, tower or building: "PENTHOUSE FLOOR 30" is floor 30
                    if (isPenthouseWord(word) && !isBuildingPartDesignator(tokens.get(valueStart).text)) {
                        penthouseAhead = word;
                    }
                    i = valueStart;
                    continue;
                }
                if (!wordValueAllowed) return null;
                // "UNIT PH": the second unit word is the value
                parts.add(new UnitPart(word, stripTrailingDots(tokens.get(valueStart).text)));
                return parts;
            }

            String value = unitValue(tokens, valueStart, valueEnd, wordValueAllowed);
            if (value == null) return null;
            parts.add(new UnitPart(penthouseAhead != null ? penthouseAhead : word, value));
            penthouseAhead = null;
            i = valueEnd;
        }
        return parts.isEmpty() ? null : parts;
    }

    /**
     * True when the token at {@code i} begins another unit on a unit-only line: a comma, a unit word, "APT4", or a
     * floor number before its floor word ("2ND FLOOR").
     */
    private static boolean startsUnitPart(List<TokenInfo> tokens, int i, int end) {
        TokenInfo t = tokens.get(i);
        if (t.type == CanadianAddressParser.COMMA) return true;
        if (floorNumberAt(tokens, i, end) != null) return true;
        if (t.type != CanadianAddressParser.WORD) return false;
        String word = t.text.toUpperCase();
        return isUnitDesignator(word) || tryExtractUnitPrefix(word) != null;
    }

    /**
     * Returns the floor number when the tokens at {@code i} are a number or an ordinal followed by a floor word
     * ({@code 2ND FLOOR}, {@code 3E ÉTAGE}, {@code 2 FLOOR}), or null. The floor word must end the line or be followed
     * by a comma or another unit: in {@code APT 5 FLOOR 2} the 5 belongs to APT and the 2 to FLOOR.
     */
    private static String floorNumberAt(List<TokenInfo> tokens, int i, int end) {
        if (i + 1 >= end || tokens.get(i + 1).type != CanadianAddressParser.WORD) return null;
        if (!FLOOR_WORDS.contains(stripPeriod(tokens.get(i + 1).text.toUpperCase()))) return null;
        if (i + 2 < end && !startsUnitPart(tokens, i + 2, end)) return null;

        TokenInfo t = tokens.get(i);
        if (t.type == CanadianAddressParser.NUMBER) {
            return t.text;
        }
        if (t.type == CanadianAddressParser.ALPHANUMERIC) {
            Matcher ordinal = ORDINAL.matcher(t.text.toUpperCase());
            return ordinal.matches() ? ordinal.group(1) : null;
        }
        return null;
    }

    /**
     * Returns the unit a line starts with when the line is not a unit-only line: the value written straight after the
     * unit word, up to the first space ({@code 3} from {@code APT 3 BSMT}, {@code 200} from {@code SUITE 200 NORTH
     * TOWER}), or null when that is not a unit value ({@code TOWER RD}).
     */
    private static String leadingUnitValue(List<TokenInfo> tokens) {
        int end = 1;
        while (end < tokens.size()
                && tokens.get(end).type != CanadianAddressParser.COMMA
                && (end == 1 || areAdjacent(tokens.get(end - 1), tokens.get(end)))) {
            end++;
        }
        return end > 1 ? unitValue(tokens, 1, end, false) : null;
    }

    /**
     * Reads the tokens from {@code start} to {@code end} as one unit value, or returns null when they are not one.
     *
     * <p>Tokens written without a space between them form one group ({@code 405-2}, {@code A-101}). The first group
     * must contain a digit or be a single letter. After it the value may go on with a single letter ({@code 12 B}) or
     * with a hyphen or slash standing alone and one more group ({@code 405 - 2}, read as {@code 405-2}). A second
     * number after a space ends the value: in {@code APT 6 1236 4E-ET-5E-RANG} the 1236 is the street number, so that
     * line is not a unit line. The length is not checked: a telephone number written after a unit word is returned as
     * the unit ({@code OFFICE 416-555-1234}), which leaves the street alone.
     *
     * @param wordValueAllowed whether a single word from {@link #isUnitValueWord} is accepted ({@code BSMT})
     */
    private static String unitValue(List<TokenInfo> tokens, int start, int end, boolean wordValueAllowed) {
        if (wordValueAllowed && end - start == 1 && tokens.get(start).type == CanadianAddressParser.WORD) {
            String word = stripTrailingDots(tokens.get(start).text);
            boolean letters = word.chars().allMatch(Character::isLetter);
            if (letters && word.length() > 1 && isUnitValueWord(word)) {
                return word;
            }
        }

        List<String> groups = new ArrayList<>();
        StringBuilder group = new StringBuilder();
        for (int i = start; i < end; i++) {
            TokenInfo t = tokens.get(i);
            boolean part = t.type == CanadianAddressParser.NUMBER
                    || t.type == CanadianAddressParser.ALPHANUMERIC
                    || t.type == CanadianAddressParser.WORD;
            boolean joiner = t.type == CanadianAddressParser.HYPHEN
                    || t.type == CanadianAddressParser.SLASH
                    || t.type == CanadianAddressParser.DOT;
            if (!part && !joiner) return null;
            if (i > start && !areAdjacent(tokens.get(i - 1), t)) {
                groups.add(group.toString());
                group.setLength(0);
            }
            group.append(t.text);
        }
        groups.add(group.toString());

        StringBuilder value = new StringBuilder();
        boolean afterJoiner = false;
        for (int g = 0; g < groups.size(); g++) {
            String text = stripTrailingDots(groups.get(g));
            boolean joinerAlone = text.equals("-") || text.equals("/");
            boolean singleLetter = text.length() == 1 && Character.isLetter(text.charAt(0));
            boolean hasDigit = text.chars().anyMatch(Character::isDigit);
            if (joinerAlone) {
                if (g == 0 || g == groups.size() - 1) return null;
            } else if (!singleLetter && !hasDigit) {
                return null;
            } else if (g > 0 && !afterJoiner && !singleLetter) {
                return null;
            }
            if (g > 0 && !joinerAlone && !afterJoiner) {
                value.append(' ');
            }
            value.append(text);
            afterJoiner = joinerAlone;
        }
        return value.toString();
    }

    /**
     * True when a line that starts with a unit word goes on to give a street of its own: a unit value, then a street
     * number, then at least one word ({@code UNIT 4 250 KING ST W}, {@code UNIT B 2200 KINGSWAY}, {@code APP 4, 123,
     * RUE PRINCIPALE}). Such a line is read as a street line whatever the other lines hold. A line with one number does
     * not qualify ({@code APT 3 BSMT}, {@code SUITE 3400 FIRST CANADIAN PLACE}, {@code APT 394 QUEEN ST}), and neither
     * does one whose second number is an ordinal ({@code APT 5 3RD FLOOR REAR}). The street number must be set off from
     * the unit by a space or a comma: {@code UNIT 4-250 KING ST W} does not qualify. Any line with two such numbers and
     * a word qualifies, street or not ({@code RM 204 3 WEST WING}).
     *
     * <p>The unit value and the street number are found the way {@link #interpretCivicLineWithLeadingUnit} finds them.
     */
    private boolean hasStreetNumberAfterLeadingUnit(List<TokenInfo> tokens) {
        if (tokens.size() < 2) return false;
        if (tokens.get(1).type != CanadianAddressParser.WORD && !isNumberToken(tokens, 1)) return false;

        // The unit value is one token, or several written together ("405-2")
        CompoundResult compound = tryCoalesceAdjacentCompound(tokens, 1);
        return startsWithStreetNumberAndWord(tokens, compound == null ? 2 : 1 + compound.tokensConsumed);
    }

    /** True when the tokens from {@code from}, after any commas, are a street number and, somewhere later, a word. */
    private boolean startsWithStreetNumberAndWord(List<TokenInfo> tokens, int from) {
        int civic = skipCommas(tokens, from);
        if (!isStreetNumberToken(tokens, civic)) return false;
        for (int i = civic + 1; i < tokens.size(); i++) {
            if (tokens.get(i).type == CanadianAddressParser.WORD) return true;
        }
        return false;
    }

    private static boolean isNumberToken(List<TokenInfo> tokens, int i) {
        return i < tokens.size()
                && (tokens.get(i).type == CanadianAddressParser.NUMBER
                        || tokens.get(i).type == CanadianAddressParser.ALPHANUMERIC);
    }

    /**
     * True for a token that can be a street number: a number, with letters or not ({@code 123A}, {@code 20E}), but not
     * an ordinal ({@code 2ND}, {@code 1ER}, {@code 3EME}). A number with the single letter E can be either one; the
     * register has 4,063 street numbers that end in E. It is an ordinal when a floor word comes next ({@code 3E ÉTAGE},
     * {@code 14E. FLOOR}), or a street type with nothing after it but a direction ({@code 12E AVENUE}, {@code 12E
     * AVENUE O}). It is a street number otherwise: {@code 20E MAPLE CRT}; {@code 250E ST CLAIR AVE W}, where {@code ST}
     * is part of the name; and {@code 4735E RUE PRINCIPALE}, where the name follows the street type.
     */
    private static boolean isStreetNumberToken(List<TokenInfo> tokens, int i) {
        if (!isNumberToken(tokens, i)) return false;
        String text = tokens.get(i).text.toUpperCase();
        if (!ORDINAL.matcher(text).matches()) return true;
        if (!NUMBER_WITH_E.matcher(text).matches()) return false;

        // A period, comma or hyphen may stand between the number and the word ("14E. FLOOR", "18E - ETAGE")
        int next = i + 1;
        while (next < tokens.size() && isPunctuation(tokens.get(next))) {
            next++;
        }
        if (next >= tokens.size()) return true;
        String word = stripPeriod(tokens.get(next).text.toUpperCase());
        if (FLOOR_WORDS.contains(word)) return false;
        if (!isStreetType(word)) return true;
        // The street type ends the street, but for a direction: the number is the street's own ordinal. A name after
        // the type word means a street number in front of a street ("250E ST CLAIR AVE W", "4735E RUE PRINCIPALE").
        for (int later = next + 1; later < tokens.size(); later++) {
            TokenInfo t = tokens.get(later);
            if (isPunctuation(t)) continue;
            // The list holds "N.E." with its periods and "N" without, so try the word both ways
            String after = t.text.toUpperCase();
            if (!DIRECTIONS.contains(after) && !DIRECTIONS.contains(stripPeriod(after))) return true;
        }
        return false;
    }

    private static boolean isPunctuation(TokenInfo token) {
        return token.type == CanadianAddressParser.DOT
                || token.type == CanadianAddressParser.COMMA
                || token.type == CanadianAddressParser.HYPHEN;
    }

    /**
     * True when a line is clearly the street line: it starts with a street number, in parentheses or not, and has a
     * street type ({@code 123 MAIN ST}, {@code 123A RUE PRINCIPALE}, {@code (3195) MAIN ST}). An ordinal is not a
     * street number ({@code 1ST CHOICE AUTO CENTRE}, {@code 2ND FLOOR PLACE DU MARCHE}). A name that starts with a
     * number and has no street-type word does not count ({@code 3M CANADA}, {@code 1234567 ONTARIO INC}), and neither
     * does a street written without a type ({@code 2200 KINGSWAY}); for those the other lines are read as they were
     * before.
     *
     * <p>A business name can pass this test ({@code 24 HOUR PET CENTRE}, {@code 3M CANADA CO}), because the street-type
     * list holds words that names use. That is why a line with a street number of its own is never set aside on the
     * strength of it; see {@link #hasStreetNumberAfterLeadingUnit}.
     */
    private static boolean isNumberedStreetLine(List<TokenInfo> tokens) {
        if (tokens.isEmpty()) return false;
        int first = tokens.size() >= 2 && tokens.get(0).type == CanadianAddressParser.LPAREN ? 1 : 0;
        if (!isStreetNumberToken(tokens, first)) return false;
        for (int i = first + 1; i < tokens.size(); i++) {
            TokenInfo t = tokens.get(i);
            if (t.type == CanadianAddressParser.WORD && isStreetType(t.text.toUpperCase())) return true;
        }
        return false;
    }

    /** Records the lines before the region line, and whether one of them is clearly the street line. */
    private void noteLinesBeforeRegion(List<LineTokens> lines, int regionLineIndex) {
        for (int i = 0; i < regionLineIndex; i++) {
            linesBeforeRegion.add(lines.get(i).tokens);
            if (isNumberedStreetLine(lines.get(i).tokens)) {
                addressHasNumberedStreetLine = true;
            }
        }
    }

    /**
     * Collect street words from tokens, preserving adjacent hyphens, slashes, and ampersands. Adjacent
     * hyphen/slash-connected tokens (no whitespace: {@code 2E-ET-3E}, {@code 36/37}) are joined into a single word.
     * Ampersands are preserved as {@code &} in the word list. Other punctuation is skipped.
     *
     * <p>Slashes that form fractions or dual civics are already consumed by {@link #handlePostCivicSlashPattern} before
     * this method is called, so any remaining slash in the street tokens is a compound identifier (sideroad numbers,
     * bilingual names, highway designations).
     *
     * @param tokens the full token list
     * @param startIdx index to start collecting from
     * @return the collected words
     */
    private static List<String> collectStreetWords(List<TokenInfo> tokens, int startIdx) {
        List<String> words = new ArrayList<>();
        for (int i = startIdx; i < tokens.size(); i++) {
            TokenInfo t = tokens.get(i);
            if (t.type == CanadianAddressParser.WORD
                    || t.type == CanadianAddressParser.ALPHANUMERIC
                    || t.type == CanadianAddressParser.NUMBER) {
                // Check if this token is hyphen/slash-connected to the previous word
                // (e.g., 2E-ET, ET-3E, 36/37, PETIT/LITTLE)
                if (!words.isEmpty() && i >= 2) {
                    TokenInfo sep = tokens.get(i - 1);
                    boolean isJoiner =
                            sep.type == CanadianAddressParser.HYPHEN || sep.type == CanadianAddressParser.SLASH;
                    if (isJoiner && areAdjacent(tokens.get(i - 2), sep) && areAdjacent(sep, t)) {
                        // Append to previous word: "2E" + "-" + "ET" → "2E-ET"
                        // or "36" + "/" + "37" → "36/37"
                        String prev = words.remove(words.size() - 1);
                        words.add(prev + sep.text + t.text);
                        continue;
                    }
                }
                words.add(t.text);
            } else if (t.type == CanadianAddressParser.AMPERSAND) {
                words.add("&");
            } else if (t.type == CanadianAddressParser.LPAREN) {
                // Collect parenthesized group: (THE), (A-13), etc.
                // Attach to previous word: "DRIVEWAY" + " (THE)" → "DRIVEWAY (THE)"
                StringBuilder paren = new StringBuilder("(");
                for (int j = i + 1; j < tokens.size(); j++) {
                    TokenInfo pt = tokens.get(j);
                    if (pt.type == CanadianAddressParser.RPAREN) {
                        paren.append(")");
                        i = j; // advance past closing paren
                        break;
                    } else if (pt.type == CanadianAddressParser.WORD
                            || pt.type == CanadianAddressParser.ALPHANUMERIC
                            || pt.type == CanadianAddressParser.NUMBER
                            || pt.type == CanadianAddressParser.HYPHEN) {
                        if (paren.length() > 1) paren.append(pt.type == CanadianAddressParser.HYPHEN ? "-" : " ");
                        paren.append(pt.text);
                    }
                }
                if (!words.isEmpty()) {
                    String prev = words.remove(words.size() - 1);
                    words.add(prev + " " + paren);
                } else {
                    words.add(paren.toString());
                }
            } else if (t.type == CanadianAddressParser.HYPHEN && !words.isEmpty()) {
                // Spaced hyphens (not adjacent to neighbors) are preserved as dash separators.
                // PE dual-name: "DRUMMOND RD - RTE 113", ON boundary: "TALLY HO - SWORDS RD"
                // Adjacent hyphens (no spaces) are already handled above by joining compounds.
                boolean adjacentToPrev = i > 0 && areAdjacent(tokens.get(i - 1), t);
                boolean adjacentToNext = i + 1 < tokens.size() && areAdjacent(t, tokens.get(i + 1));
                if (!adjacentToPrev && !adjacentToNext) {
                    words.add("-");
                }
            }
            // Skip other punctuation tokens (COMMA, DOT, non-spaced SLASH)
        }
        return words;
    }

    private void interpretStreetTokens(List<TokenInfo> tokens, int startIdx) {
        if (startIdx >= tokens.size()) return;

        // A unit after the street is recorded unless a unit with its unit word is already kept, from the start of
        // this line ("APT 3 11580 HIGHWAY 7 SUITE 9") or from an earlier street line. A unit that came from a line
        // of its own ("TOWER 2" above "100 KING ST W SUITE 500") is replaced by the one after the street. So is
        // the first number of a hyphen pair ("5-123 MAIN ST APT 7"), and so is a floor or building ("BLDG 4 100
        // MAIN ST UNIT 12"): a unit proper is kept over both.
        boolean unitWanted =
                !builder.build().hasUnitNumber() || unitFromOwnLine || unitWithoutWord || unitIsBuildingPart;

        // A unit after the street is a unit line written at the end of the street line ("11580 HIGHWAY 7 SUITE 9",
        // "123 RUE PRINCIPALE APP 4"). It is taken off before the street words are read, so the street comes back
        // as it does with no unit after it. That holds when the unit is not wanted too: it is left out of the
        // street and not recorded ("APT 3 11580 HIGHWAY 7 SUITE 9" is unit 3 on HIGHWAY 7).
        List<UnitPart> unitAfterStreet = null;
        int unitStart = unitStartAfterStreet(tokens, startIdx);
        if (unitStart > 0) {
            if (unitWanted) unitAfterStreet = unitOnlyLine(tokens.subList(unitStart, tokens.size()));
            int streetEnd = unitStart;
            while (streetEnd > startIdx && isCommaOrHyphen(tokens.get(streetEnd - 1))) {
                // "123 MAIN ST, APT 4", "123 MAIN ST - APT 4"
                streetEnd--;
            }
            tokens = tokens.subList(0, streetEnd);
        }

        List<String> words = collectStreetWords(tokens, startIdx);

        if (words.isEmpty()) return;

        // These words give the street name, so the type and the direction come from them too, or stay empty.
        // An earlier line read as a street may have left its own: "100 KING ST W" then "88 QUEEN E" is 88 QUEEN
        // with direction E and no type.
        builder.streetType("").streetDirection("");

        String direction = takeStreetDirection(words);

        if (unitAfterStreet != null) {
            recordUnitFromStreetLine(unitAfterStreet);
        } else if (unitWanted && words.size() >= 3) {
            // No end of the line reads as a unit-only line, or one does and leaves a unit in front of it ("APT 4
            // BUZZER 12"): look for a unit word after the street type
            extractTrailingUnit(words);
        }

        classifyStreetNameAndType(words);

        // A direction this line has already set is kept: the one before a unit after the street ("DR NW APT 5",
        // from extractTrailingUnit) or between the name and the type ("KING W ST", from classifyStreetNameAndType)
        if (direction != null && !builder.build().hasStreetDirection()) {
            builder.streetDirection(direction);
        }
    }

    /**
     * Takes the street's direction off the words of a street line and returns it, or returns null when the words give
     * none. A direction after the street is preferred to one before it: after the street a word such as W is
     * unambiguously a direction, while before it a single letter could be a unit or part of the street name.
     */
    private static String takeStreetDirection(List<String> words) {
        String direction = null;
        boolean hasPrefixDir =
                words.size() > 1 && PREFIX_DIRECTIONS.contains(words.get(0).toUpperCase());

        // Check suffix first (higher confidence — unambiguously a direction)
        if (words.size() > 1) {
            String lastWord = words.get(words.size() - 1).toUpperCase();
            if (DIRECTIONS.contains(lastWord)) {
                // Guard: a direction that would leave only a French type word is the street's name
                // (AVENUE N, RANG NORD, RANG SUD-EST)
                boolean wouldLeaveBareFrenchType = directionNamesStreet(words, lastWord);

                // Guard: opposing direction pairs form a street name, not a direction
                // "EAST WEST RD" → name=EAST WEST, not dir=WEST (USPS Pub 28 §234)
                boolean isOpposingPair = words.size() >= 2
                        && isOpposingDirectionPair(words.get(words.size() - 2).toUpperCase(), lastWord);

                if (!wouldLeaveBareFrenchType && !isOpposingPair) {
                    direction = lastWord;
                    words.remove(words.size() - 1);
                }
            }
        }

        // Fallback: use prefix only when no suffix was found
        if (direction == null && hasPrefixDir) {
            direction = words.get(0).toUpperCase();
            words.remove(0);
        }
        return direction;
    }

    /**
     * Records the unit written after the street. When the words give more than one ("FLOOR 2 SUITE 9"), an apartment,
     * suite or unit is kept over a floor, building or tower, and of two of the same kind the first.
     */
    private void recordUnitFromStreetLine(List<UnitPart> parts) {
        UnitPart kept = parts.get(0);
        for (UnitPart part : parts) {
            if (!isBuildingPartDesignator(part.designator())) {
                kept = part;
                break;
            }
        }
        recordUnitFromStreetLine(kept.value(), kept.designator());
    }

    private static boolean isCommaOrHyphen(TokenInfo token) {
        return token.type == CanadianAddressParser.COMMA || token.type == CanadianAddressParser.HYPHEN;
    }

    private static boolean isStreetWord(TokenInfo token) {
        return token.type == CanadianAddressParser.WORD
                || token.type == CanadianAddressParser.NUMBER
                || token.type == CanadianAddressParser.ALPHANUMERIC;
    }

    /**
     * How many tokens at the end of a street line are tried as a unit after the street. No unit comes near it
     * ({@code PENTHOUSE SUITE 4, FLOOR 30, TOWER B, BLDG 2} is twelve), and without it the time a line takes would grow
     * much faster than its length: each token tried reads the rest of the line.
     */
    private static final int MAX_TOKENS_OF_UNIT_AFTER_STREET = 16;

    /**
     * Finds a unit written after the street on a street line and returns the index of its first token, or -1 when the
     * line has none that can be read this way. The unit is an end of the line that {@link #unitOnlyLine} accepts, the
     * longest one that leaves a street in front of it. So a unit is read after the street by the rules that read it on
     * a line of its own: {@code 11580 HIGHWAY 7 SUITE 9}, {@code 123 RUE PRINCIPALE APP 4}, {@code 123 MAIN ST APT E},
     * {@code 123 QUEEN ST W 2ND FLOOR}, {@code 123 QUEEN ST W FLOOR 2 SUITE 9}. It does not depend on the street having
     * a type, or on where the type is written.
     *
     * <p>Two things must hold for what is left in front of the unit.
     *
     * <ul>
     *   <li><b>It is a street.</b> A unit word that no street comes before is part of the street's name, and the unit
     *       starts later. That is so for the street's first word ({@code 123 TOWER APT 4}), after a French type
     *       standing alone ({@code 123 RUE BUREAU APP 4} is unit 4 on rue Bureau) and after a French linking word
     *       ({@code 123 RUE DE LA PORTE APP 4}). It is also so for the last word of a name that the street's type does
     *       not follow; see {@link #isLastWordOfName}.
     *   <li><b>No unit word is left at its end.</b> {@code unitOnlyLine} may accept only the last part of what follows
     *       the street: of {@code 123 MAIN ST PENTHOUSE PH2} it accepts {@code PH2}, and of {@code 123 MAIN ST APT PHA
     *       2ND FLOOR} it accepts {@code 2ND FLOOR}. Taking that part alone would leave a unit word in the street name,
     *       so the line is left to {@link #extractTrailingUnit}. {@link #isUnitLeftInStreet} says what is checked.
     * </ul>
     *
     * @param startIdx the index of the first street token, after the street number
     */
    private static int unitStartAfterStreet(List<TokenInfo> tokens, int startIdx) {
        boolean streetWordSeen = false;
        // The index of the last unit word known to be part of the street's name
        int nameWord = -1;
        int firstTried = tokens.size() - MAX_TOKENS_OF_UNIT_AFTER_STREET;
        for (int k = startIdx; k < tokens.size(); k++) {
            TokenInfo t = tokens.get(k);
            if (streetWordSeen
                    && k >= firstTried
                    && t.type != CanadianAddressParser.COMMA
                    && startsUnitPart(tokens, k, tokens.size())) {
                List<String> street = streetWordsBefore(tokens, startIdx, k);
                if (!isStreetBeforeUnit(street) || isLastWordOfName(tokens, k, street)) {
                    nameWord = k;
                } else if (unitOnlyLine(tokens.subList(k, tokens.size())) != null) {
                    return isUnitLeftInStreet(tokens, k, nameWord, street) ? -1 : k;
                }
            }
            if (isStreetWord(t)) {
                if (!streetWordSeen) {
                    nameWord = k;
                }
                streetWordSeen = true;
            }
        }
        return -1;
    }

    /** The street words from {@code startIdx} up to the token at {@code end}, without a hyphen left at their end. */
    private static List<String> streetWordsBefore(List<TokenInfo> tokens, int startIdx, int end) {
        List<String> street = collectStreetWords(tokens.subList(0, end), startIdx);
        while (!street.isEmpty() && street.get(street.size() - 1).equals("-")) {
            // "123 MAIN ST - APT 4"
            street.remove(street.size() - 1);
        }
        return street;
    }

    /**
     * True when the words in front of a unit can be the whole street: not a French type standing alone ({@code RUE}),
     * and not words that end in a French linking word ({@code RUE DE LA}), after which the name is still to come.
     */
    private static boolean isStreetBeforeUnit(List<String> street) {
        if (street.isEmpty()) return false;
        if (street.size() == 1 && isFrenchStreetType(street.get(0).toUpperCase())) return false;
        return !FRENCH_LINKING_WORDS.contains(street.get(street.size() - 1).toUpperCase());
    }

    /**
     * True when the unit word at {@code k} is the last word of the street's name and not the start of the unit. Three
     * things must hold. The word has no value of its own: another unit comes straight after it ({@code OFFICE} in
     * {@code 123 OLD POST OFFICE APT 4}, {@code BUREAU} in {@code 123 RUE DU VIEUX BUREAU APP 4}). The street is not
     * already complete in front of it: the words before it do not end with the street's type, a direction or a number,
     * and no comma or hyphen stands before it ({@code 123 MAIN ST OFFICE SUITE 4}, {@code 11580 HIGHWAY 7 BUILDING UNIT
     * 4} and {@code 2200 RUE DUPONT, BUILDING RM 12} have their unit start at the word). And it is one of the
     * {@link #NAME_ENDING_UNIT_WORDS}: {@code 2200 KINGSWAY PENTHOUSE SUITE 4} is a penthouse on Kingsway, and {@code 1
     * PLACE VILLE MARIE FLOOR BUREAU 12} is office 12 at Place Ville Marie.
     *
     * @param street the street words in front of the word; they are not changed
     */
    private static boolean isLastWordOfName(List<TokenInfo> tokens, int k, List<String> street) {
        TokenInfo t = tokens.get(k);
        if (t.type != CanadianAddressParser.WORD) return false;
        if (!NAME_ENDING_UNIT_WORDS.contains(t.text.toUpperCase())) return false;
        int next = k + 1;
        while (next < tokens.size() && isCommaOrHyphen(tokens.get(next))) {
            next++;
        }
        if (next >= tokens.size() || !startsUnitPart(tokens, next, tokens.size())) return false;
        // "2200 RUE DUPONT, BUILDING RM 12": the comma ends the street
        if (isCommaOrHyphen(tokens.get(k - 1))) return false;
        List<String> words = new ArrayList<>(street);
        takeStreetDirection(words);
        // A direction taken off the end leaves the words before it: "4755 RUE SHERBROOKE E BUREAU APP 22"
        boolean endsWithDirection = words.size() < street.size() && words.equals(street.subList(0, words.size()));
        String last = stripPeriod(words.get(words.size() - 1).toUpperCase());
        return !endsWithDirection && !isStreetType(last) && !last.chars().allMatch(Character::isDigit);
    }

    /**
     * True when the street words in front of the unit at {@code unitStart} still hold a unit, so that the end of the
     * line that reads as a unit-only line is not the whole unit. Two cases are seen: the word straight before it is a
     * unit word that is not the street's name ({@code MAIN ST PENTHOUSE} before {@code PH2}), or a unit word and its
     * value follow the street type ({@code MAIN ST APT PHA} before {@code 2ND FLOOR}). A unit further back in a street
     * that does not end with its type is not seen ({@code KINGSWAY APT 4 BUZZER 12} before {@code SUITE 9}).
     *
     * @param nameWord the index of the last word known to be part of the street's name, or -1
     * @param street the street words in front of the unit; they are not changed
     */
    private static boolean isUnitLeftInStreet(
            List<TokenInfo> tokens, int unitStart, int nameWord, List<String> street) {
        // Commas, hyphens and characters that are not part of any word are passed over: "STE ) APT4"
        int last = unitStart - 1;
        while (last > 0 && !isStreetWord(tokens.get(last))) {
            last--;
        }
        TokenInfo before = tokens.get(last);
        if (last != nameWord
                && before.type == CanadianAddressParser.WORD
                && isUnitDesignator(before.text.toUpperCase())) {
            return true;
        }
        List<String> words = new ArrayList<>(street);
        takeStreetDirection(words);
        return words.size() >= 3 && findTrailingUnit(words) != null;
    }

    /**
     * Looks for a unit after the street type with {@link #findTrailingUnit} and, when there is one, records it and
     * takes its words, and the direction before them, off the street words. This is the search used when
     * {@link #unitStartAfterStreet} finds no end of the line that reads whole as a unit-only line.
     */
    private void extractTrailingUnit(List<String> words) {
        TrailingUnit unit = findTrailingUnit(words);
        if (unit == null) return;
        recordUnitFromStreetLine(unit.value(), unit.designator());
        if (unit.direction() != null) {
            builder.streetDirection(unit.direction());
        }
        while (words.size() > unit.removeFrom()) {
            words.remove(words.size() - 1);
        }
    }

    /**
     * A unit found after the street type by {@link #findTrailingUnit}.
     *
     * @param removeFrom the index of the first street word that belongs to the unit, or to the direction before it
     * @param direction the direction between the street type and the unit word ("DR E APT 5"), or null
     */
    private record TrailingUnit(int removeFrom, String designator, String value, String direction) {}

    /**
     * Scans for a unit designator and its value after the street type. E.g., words = [MAIN, ST, APT, 5] → finds APT 5,
     * which leaves [MAIN, ST]. Also handles concatenated form via tryExtractUnitPrefix (e.g., [MAIN, ST, APT5]).
     * Returns null if no trailing unit is found. Changes nothing.
     */
    private static TrailingUnit findTrailingUnit(List<String> words) {
        // Need at least: streetName + streetType + unitDesignator + unitNumber = 4 words
        // or: streetName + streetType + concatenatedUnit = 3 words
        if (words.size() < 3) return null;

        // Find the rightmost street type in the words (must exist to anchor the search)
        int streetTypeIdx = -1;
        for (int i = words.size() - 1; i >= 1; i--) {
            if (isStreetType(words.get(i).toUpperCase())) {
                streetTypeIdx = i;
                break;
            }
        }
        if (streetTypeIdx < 0 || streetTypeIdx >= words.size() - 1) return null;

        // Check tokens after the street type, possibly with a direction in between
        int afterType = streetTypeIdx + 1;
        String directionFound = null;

        // Check if the first token after street type is a direction (e.g., "DR E APT 5")
        if (afterType < words.size() && DIRECTIONS.contains(words.get(afterType).toUpperCase())) {
            directionFound = words.get(afterType).toUpperCase();
            afterType++;
        }

        // Case 1: Separate designator + number (APT 5, SUITE 200)
        if (afterType + 1 < words.size()) {
            String possibleDesignator = words.get(afterType).toUpperCase();
            if (isUnitDesignator(possibleDesignator)) {
                if (directionFound == null
                        && isTypeWordInsideName(words, streetTypeIdx)
                        && isSteForSainte(possibleDesignator, words.get(afterType + 1))) {
                    // "CH DE LA COTE STE CATHERINE": COTE is part of the street name, and the name goes on.
                    // After a direction the name is over, so "AV DU PARC O STE ANNE" is not read this way.
                    return null;
                }
                int valueFrom = afterType + 1;
                if (valueFrom + 1 < words.size()
                        && isUnitDesignator(words.get(valueFrom).toUpperCase())) {
                    // "UNIT PH 4": the first unit word only introduces the second, as on a line of its own.
                    // A penthouse word written first stays the unit word ("PENTHOUSE SUITE 4" is PH4), but not
                    // in front of a floor, tower or building ("PENTHOUSE FLOOR 30" is floor 30).
                    if (!isPenthouseWord(possibleDesignator) || isBuildingPartDesignator(words.get(valueFrom))) {
                        possibleDesignator = words.get(valueFrom).toUpperCase();
                    }
                    valueFrom++;
                }
                // Collect remaining as unit number (could be "5", "5A", etc.)
                StringBuilder unitNum = new StringBuilder();
                for (int i = valueFrom; i < words.size(); i++) {
                    if (!unitNum.isEmpty()) unitNum.append(" ");
                    unitNum.append(words.get(i));
                }
                // The direction and the unit's words are taken off the street words
                int removeFrom = directionFound != null ? streetTypeIdx + 1 : afterType;
                return new TrailingUnit(removeFrom, possibleDesignator, unitNum.toString(), directionFound);
            }
        }

        // Case 2: Concatenated unit (APT5, STE200) — single token after street type
        if (afterType < words.size()) {
            UnitSplit split = tryExtractUnitPrefix(words.get(afterType));
            if (split != null) {
                int removeFrom = directionFound != null ? streetTypeIdx + 1 : afterType;
                return new TrailingUnit(removeFrom, split.designator, split.unitNumber, directionFound);
            }
        }

        return null;
    }

    /** The French words that join a street's type to its name, or one part of the name to the next. */
    private static final Set<String> FRENCH_LINKING_WORDS = Set.of("DE", "DU", "DES", "LA", "LE", "LES", "AU", "AUX");

    /**
     * The French adjectives that are written in front of a street's type ({@code GRAND RANG}, {@code VIEUX CHEMIN}).
     */
    private static final Set<String> FRENCH_ADJECTIVES_BEFORE_TYPE = Set.of(
            "GRAND",
            "GRANDE",
            "PETIT",
            "PETITE",
            "VIEUX",
            "VIEILLE",
            "ANCIEN",
            "ANCIENNE",
            "HAUT",
            "HAUTE",
            "BAS",
            "BASSE",
            "NOUVEAU",
            "NOUVELLE");

    /** A unit that starts with a letter, joined to the street number by a hyphen ({@code A-100}, {@code PH01-2511}). */
    private static final Pattern UNIT_JOINED_TO_NUMBER = Pattern.compile("[A-Z][A-Z0-9]*-\\d+[A-Z]?");

    /** A French ordinal: {@code 1ER}, {@code 1RE}, {@code 2E}, {@code 3EME}. */
    private static final Pattern FRENCH_ORDINAL = Pattern.compile("\\d+(E|ER|RE|EME|ÈME|IEME|IÈME)");

    /**
     * True when the street-type word at {@code typeIdx} is part of a French street name and does not end the street, so
     * that the name may go on after it. The word before it, or the line's first word, shows it:
     *
     * <ul>
     *   <li>a French linking word before any type word: {@code CH DU MT STE ANNE}, {@code DE LA COTE STE CATHERINE};
     *   <li>a French ordinal before a type word French uses: {@code 1ER RANG STE CECILE}, {@code 1RE AV STE AGATHE};
     *   <li>a French adjective before a type word only French uses: {@code GRAND RANG STE CATHERINE}. {@code GRAND AVE}
     *       is an English street that ends with its type;
     *   <li>a French type as the line's first word, when the type word is one that streets are named with: {@code AV
     *       PARK STE ANNE}, {@code CH COTE STE ANNE}.
     * </ul>
     *
     * <p>{@code AVENUE RD}, {@code PARC AVE}, {@code COTE ST LUC RD} and {@code SEVIGNY RUE} meet none of these and end
     * with their type.
     */
    private static boolean isTypeWordInsideName(List<String> words, int typeIdx) {
        String typeWord = stripPeriod(words.get(typeIdx).toUpperCase());
        String before = words.get(typeIdx - 1).toUpperCase();
        if (FRENCH_LINKING_WORDS.contains(before)) return true;
        if (STREET_TYPES_FR.contains(typeWord)) {
            if (FRENCH_ORDINAL.matcher(before).matches()) return true;
            if (!STREET_TYPES_EN.contains(typeWord) && FRENCH_ADJECTIVES_BEFORE_TYPE.contains(before)) return true;
        }
        return isFrenchStreetType(words.get(0).toUpperCase()) && TYPE_WORDS_USED_AS_NAMES.contains(typeWord);
    }

    /**
     * True when the unit word is {@code STE} and the word after it shows that it means Sainte and not suite. A suite is
     * followed by a value with a digit, by a word that {@link #isUnitValueWord} accepts (a single letter is one) or by
     * another unit word: {@code STE 200}, {@code STE 4B}, {@code STE B}, {@code STE BSMT}, {@code STE PH}. Any other
     * word is a name: {@code STE CATHERINE}.
     */
    private static boolean isSteForSainte(String unitWord, String next) {
        if (!stripPeriod(unitWord.toUpperCase()).equals("STE")) return false;
        String value = stripTrailingDots(next);
        if (value.chars().anyMatch(Character::isDigit)) return false;
        return !isUnitValueWord(value) && !isUnitDesignator(value.toUpperCase());
    }

    /**
     * Classifies a list of street words into street name and street type, applying three disambiguation rules:
     *
     * <p>Rule 1 — "THE" prefix (English): If the word immediately before a trailing street type word is "THE", the
     * entire phrase is the street name, not a type. E.g., "THE PARKWAY" → name="THE PARKWAY", type=(none).
     *
     * <p>Rule 2 — Two consecutive street types (USPS Pub 28 §234.2): If there are two consecutive words that are both
     * in the street type set, the LAST one is the type and the FIRST is part of the name. E.g., "PARK DRIVE" →
     * name="PARK", type="DRIVE".
     *
     * <p>Rule 3 — French linking particles (Commission de toponymie "no double generic"): When the first word is a
     * French street type (generic), everything after it is the specific (name) — even if it contains other street type
     * words after a linking particle (DE, DU, DE LA, DES, etc.). E.g., "CHEMIN DE LA CÔTE-DES-NEIGES" → type="CHEMIN",
     * name="DE LA CÔTE-DES-NEIGES". E.g., "AVENUE DU PARC" → type="AVENUE", name="DU PARC".
     */
    private void classifyStreetNameAndType(List<String> words) {
        if (words.isEmpty()) return;

        if (words.size() == 1) {
            builder.streetName(words.get(0));
            return;
        }

        String firstWord = words.get(0).toUpperCase();

        // ---- Rule 3: French pattern — type comes BEFORE name ----
        // If the first word is a French street type, treat it as the generic.
        // Everything after it is the specific (name), even if it contains street type
        // words after linking particles. The Commission de toponymie du Québec
        // prohibits double generics, so only the first word is the type.
        if (isFrenchStreetType(firstWord) && words.size() > 1 && !isSharedTypeStartingName(words, provinceOfRegion())) {
            String normalized = normalizeStreetType(firstWord);
            List<String> nameWords = words.subList(1, words.size());

            // Guard: remaining name is a recognized type AND not a word commonly used as a
            // street name → use English pattern instead of French type-first.
            // "AVENUE RD" → name=AVENUE, type=RD (not type=AVENUE, name=RD)
            // "PROMENADE CIR" → name=PROMENADE, type=CIR
            // "COTE CLOSE" → name=COTE, type=CLOSE
            // But NOT "ROUTE ACRES" → ACRES is a legitimate name (RUE ACRES exists in QC)
            String nameStripped = stripPeriod(nameWords.get(0).toUpperCase());
            if (nameWords.size() == 1
                    && isStreetType(nameStripped)
                    && !TYPE_WORDS_USED_AS_NAMES.contains(nameStripped)) {
                // Fall through to English pattern below
            }
            // Guard: AVENUE + bare name (single letter or number) → keep type word in name
            // "AVENUE P" → name=AVENUE P, type=AVENUE (not name=P, type=AVENUE)
            // "AVENUE 3" → name=AVENUE 3, type=AVENUE (not name=3, type=AVENUE)
            // Does NOT apply to other French types (ROUTE 465 → QC convention is name=465, type=ROUTE)
            else {
                boolean isAvenueFamily = Set.of("AVENUE", "AVE", "AV").contains(stripPeriod(firstWord));
                if (isAvenueFamily && nameWords.size() == 1 && isBareName(nameWords.get(0))) {
                    builder.streetType(normalized != null ? normalized : firstWord);
                    builder.streetName(String.join(" ", words));
                    return;
                }

                builder.streetType(normalized != null ? normalized : firstWord);
                builder.streetName(String.join(" ", nameWords));
                return;
            }
        }

        // ---- English pattern — type comes AFTER name (rightmost street type wins) ----
        String lastStreetWord = words.get(words.size() - 1).toUpperCase();
        String normalizedLast = normalizeStreetType(lastStreetWord);
        if (normalizedLast == null) {
            // No recognizable street type at end — entire phrase is the street name
            builder.streetName(String.join(" ", words));
            return;
        }

        // We have a trailing street type word. Apply disambiguation rules.
        String precedingWord = words.get(words.size() - 2).toUpperCase();

        // ---- Rule 1: Article/adjective prefix ----
        // "THE" + street-type-word = proper street name (THE PARKWAY, THE BOULEVARD)
        String precedingStripped = stripPeriod(precedingWord);
        if (precedingStripped.equals("THE")) {
            builder.streetName(String.join(" ", words));
            return;
        }

        // French articles/adjectives + French type word = proper name
        // (GRANDE ALLÉE, GRANDE CÔTE, GRAND RANG, GRAND BOULEVARD in QC).
        // For types shared with English (BOULEVARD, PLACE), only fires when the
        // province is known to be QC — avoids regressing English-province streets
        // like "GRAND AVE" or "LE BLVD" where the trailing word IS the type.
        // Use normalizedLast for the EN check since lastStreetWord may have a period.
        // Nothing but linking words before the type word is the same: DU CARREFOUR is rue du Carrefour.
        boolean onlyLinkingWordsBefore = words.subList(0, words.size() - 1).stream()
                .allMatch(w -> FRENCH_LINKING_WORDS.contains(w.toUpperCase()));
        if ((Set.of("GRAND", "GRANDE", "LE", "LA", "LES").contains(precedingStripped) || onlyLinkingWordsBefore)
                && isFrenchStreetType(lastStreetWord)
                && (!STREET_TYPES_EN.contains(normalizedLast)
                        || "QC".equals(builder.build().province()))) {
            builder.streetName(String.join(" ", words));
            return;
        }

        // ---- Mid-name direction (e.g., "VICTORIA E ST", "KING W ST") ----
        // If the word before the type is a short direction abbreviation (≤ 2 chars) and
        // there's still a name before it, extract the direction and exclude it from the name.
        // Full words (WEST, NORTH, etc.) are NOT consumed — they're more likely part of the
        // street name (e.g., "THE WEST MALL", "PARK EAST DR").
        if (words.size() >= 3
                && precedingStripped.length() <= 2
                && DIRECTIONS.contains(precedingStripped)
                && !DIRECTIONS_AFTER_STREET_ONLY.contains(precedingStripped)) {
            builder.streetType(normalizedLast);
            builder.streetDirection(precedingWord);
            builder.streetName(String.join(" ", words.subList(0, words.size() - 2)));
            return;
        }

        // ---- Rule 2 / Default: standard English pattern ----
        // Last word is the type, everything before is the name.
        // This also covers two consecutive street types (e.g., "PARK DRIVE"),
        // where the last one wins as the type and the first is part of the name.
        builder.streetType(normalizedLast);
        builder.streetName(String.join(" ", words.subList(0, words.size() - 1)));
    }

    /**
     * True when the first word is one of the {@link #SHARED_TYPES_WRITTEN_FIRST} and starts the street's name, because
     * the words end with an English street type: {@code PASS COURT}, {@code PASS CREEK RD}, {@code PROM LA FONTAINE
     * DRIVE}, but not {@code PROM DES ÉRABLES}. Never in Quebec, where the register's streets that start with one of
     * these words all have it as their type ({@code PROM CRESCENT} in Gatineau, 67 addresses); the streets named Pass
     * are in Ontario and British Columbia.
     */
    private static boolean isSharedTypeStartingName(List<String> words, String province) {
        if (province.equals("QC")) return false;
        if (!SHARED_TYPES_WRITTEN_FIRST.contains(stripPeriod(words.get(0).toUpperCase()))) return false;
        return STREET_TYPES_EN.contains(stripPeriod(words.get(words.size() - 1).toUpperCase()));
    }

    private void interpretStreetOnlyLine(List<TokenInfo> tokens) {
        // Line with words that look like a street (contains a street type but no civic number)
        List<String> words = collectStreetWords(tokens, 0);

        if (words.isEmpty()) return;

        // As in interpretStreetTokens: the type and the direction come from the line that gives the street name.
        // "DR PETER NORTH" above "MAIN STREET" must not leave NORTH on the street. The street number is left
        // alone, because it may be on a line of its own ("123" then "MAIN ST W").
        builder.streetType("").streetDirection("");

        // Direction detection: suffix preferred over prefix
        String direction = null;
        boolean hasPrefixDir = words.size() > 1
                && DIRECTIONS.contains(words.get(0).toUpperCase())
                && !DIRECTIONS_AFTER_STREET_ONLY.contains(words.get(0).toUpperCase());

        // Suffix first (higher confidence)
        if (words.size() > 1) {
            String lastWord = words.get(words.size() - 1).toUpperCase();
            if (DIRECTIONS.contains(lastWord)) {
                boolean wouldLeaveBareFrenchType = directionNamesStreet(words, lastWord);
                boolean isOpposingPair = words.size() >= 2
                        && isOpposingDirectionPair(words.get(words.size() - 2).toUpperCase(), lastWord);
                if (!wouldLeaveBareFrenchType && !isOpposingPair) {
                    direction = lastWord;
                    words.remove(words.size() - 1);
                }
            }
        }

        // Prefix fallback
        if (direction == null && hasPrefixDir) {
            direction = words.get(0).toUpperCase();
            words.remove(0);
        }

        // Use shared disambiguation logic
        classifyStreetNameAndType(words);

        // A direction between the name and the type ("KING W ST", from classifyStreetNameAndType) is kept
        if (direction != null && !builder.build().hasStreetDirection()) {
            builder.streetDirection(direction);
        }

        if (builder.build().addressType() == AddressType.INCOMPLETE) {
            builder.addressType(AddressType.CIVIC);
        }
    }

    private void interpretPoBoxLine(List<TokenInfo> tokens) {
        builder.addressType(AddressType.POSTAL_BOX);
        // Find the box number (first NUMBER token after PO/BOX/CP keywords)
        for (int i = 0; i < tokens.size(); i++) {
            TokenInfo t = tokens.get(i);
            if (t.type == CanadianAddressParser.NUMBER) {
                builder.postalBoxNumber(t.text);
                break;
            }
        }
    }

    private void interpretRuralRouteLine(List<TokenInfo> tokens) {
        builder.addressType(AddressType.RURAL_ROUTE);
        // Find the route number after RR, R.R., or the spaced R R form.
        for (int i = ruralRoutePrefixLength(tokens); i < tokens.size(); i++) {
            TokenInfo t = tokens.get(i);
            if (t.type == CanadianAddressParser.NUMBER) {
                builder.ruralRoute(t.text);
                break;
            }
        }
    }

    private void interpretGeneralDeliveryLine() {
        builder.addressType(AddressType.GENERAL_DELIVERY);
    }

    // ---- Helper methods ----

    private void interpretSiteLine(LineTokens line) {
        List<TokenInfo> tokens = line.tokens;
        int route = ruralRouteAfterSite(tokens);
        if (route < 0) {
            builder.siteInfo(line.text);
            return;
        }
        builder.siteInfo(buildText(tokens.subList(0, route)));
        interpretRuralRouteLine(tokens.subList(route, tokens.size()));
    }

    /** Where a numbered rural route starts after the site on a line ({@code SITE 6 COMP 10 RR 2}); -1 without one. */
    private static int ruralRouteAfterSite(List<TokenInfo> tokens) {
        for (int i = 1; i < tokens.size(); i++) {
            int prefixLength = ruralRoutePrefixLength(tokens.subList(i, tokens.size()));
            if (prefixLength > 0
                    && i + prefixLength < tokens.size()
                    && tokens.get(i + prefixLength).type == CanadianAddressParser.NUMBER) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isSiteLine(List<TokenInfo> tokens) {
        String first = tokens.get(0).text;
        return first.equals("SITE") || first.equals("COMP") || first.equals("EMPL");
    }

    private static boolean isPostalBoxLine(List<TokenInfo> tokens) {
        if (tokens.isEmpty()) return false;
        return PO_BOX_KEYWORDS.contains(tokens.get(0).text.toUpperCase())
                || (tokens.size() >= 2
                        && tokens.get(0).text.equalsIgnoreCase("CASE")
                        && tokens.get(1).text.equalsIgnoreCase("POSTALE"));
    }

    private static boolean isRuralRouteLine(List<TokenInfo> tokens) {
        return ruralRoutePrefixLength(tokens) > 0;
    }

    private static int ruralRoutePrefixLength(List<TokenInfo> tokens) {
        if (tokens.isEmpty()) return 0;
        String first = tokens.get(0).text.toUpperCase();
        if (first.equals("RR") || first.equals("R.R.")) return 1;
        if (tokens.size() >= 2
                && stripPeriod(first).equals("R")
                && stripPeriod(tokens.get(1).text.toUpperCase()).equals("R")) {
            return 2;
        }
        return 0;
    }

    private boolean isCareOfLine(List<TokenInfo> tokens) {
        // Pattern: WORD('C') SLASH WORD('O') or WORD('A') SLASH WORD('S')
        // Or: WORD('C/O') or WORD('A/S') — but slash is a separate token in v3
        if (tokens.size() < 3) return false;
        String t0 = tokens.get(0).text.toUpperCase();
        boolean isSlash = tokens.get(1).type == CanadianAddressParser.SLASH;
        String t2 = tokens.get(2).text.toUpperCase();
        return isSlash && ((t0.equals("C") && t2.equals("O")) || (t0.equals("A") && t2.equals("S")));
    }

    private String extractAfterCareOf(List<TokenInfo> tokens) {
        // Skip C/O or A/S (3 tokens), collect the rest as the name
        StringBuilder sb = new StringBuilder();
        for (int i = 3; i < tokens.size(); i++) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(tokens.get(i).text);
        }
        return sb.toString().trim();
    }

    /**
     * How many tokens the general delivery identifier at the start of a line takes; 0 without one. Canada Post's
     * identifiers are {@code GD} and, in French, {@code PR}; the words they stand for are read too. Periods do not
     * matter ({@code G.D.}, {@code GEN. DEL.}).
     */
    private static int generalDeliveryIdentifierLength(List<TokenInfo> tokens) {
        if (tokens.isEmpty()) return 0;
        String first = withoutPeriods(tokens.get(0));
        if (first.equals("GD") || first.equals("PR")) return 1;
        if (tokens.size() < 2) return 0;
        String second = withoutPeriods(tokens.get(1));
        return switch (first) {
            case "GENERAL", "GEN" -> second.equals("DELIVERY") || second.equals("DEL") ? 2 : 0;
            case "POSTE" -> second.equals("RESTANTE") ? 2 : 0;
            default -> 0;
        };
    }

    private static String withoutPeriods(TokenInfo token) {
        return token.text.replace(".", "");
    }

    /**
     * True for a general delivery identifier written with periods ({@code G.D.}, {@code GEN. DEL.}) or as {@code GEN
     * DELIVERY}. These are read as general delivery only where nothing points to a name, since {@code G.D.} is also a
     * person's initials.
     */
    private static boolean isLooseIdentifier(List<TokenInfo> tokens) {
        if (generalDeliveryIdentifierLength(tokens) == 0) return false;
        String first = tokens.get(0).text;
        return first.contains(".")
                || (first.equals("GEN") && withoutPeriods(tokens.get(1)).equals("DELIVERY"));
    }

    private static boolean isStationWord(TokenInfo token) {
        return STATION_WORDS.contains(withoutPeriods(token));
    }

    /**
     * True for Canada Post's form of a general delivery line: the identifier alone, or before a station ({@code GD},
     * {@code GD STN A}, {@code PR SUCC A}). A comma or hyphen may stand between the two.
     */
    private static boolean isGeneralDeliveryForm(List<TokenInfo> tokens) {
        int next = generalDeliveryIdentifierLength(tokens);
        if (next == 0) return false;
        while (next < tokens.size() && isPunctuation(tokens.get(next))) {
            next++;
        }
        if (next == tokens.size()) return true;
        String word = withoutPeriods(tokens.get(next));
        // STATION and LCD are English, so PR STATION INC and PR LCD DISPLAYS are names
        if (isFrenchIdentifier(tokens)) return FRENCH_STATION_WORDS.contains(word);
        if (isLooseIdentifier(tokens) && STATION_WORDS_IN_NAMES.contains(word)) return false;
        return STATION_WORDS.contains(word);
    }

    /** True for a line that starts with {@code PR} or {@code POSTE RESTANTE}. */
    private static boolean isFrenchIdentifier(List<TokenInfo> tokens) {
        return generalDeliveryIdentifierLength(tokens) > 0 && tokens.get(0).text.startsWith("P");
    }

    /**
     * True for a line that starts with a general delivery identifier and goes on with words that can be a post office
     * or a name: {@code GD MAIN}, {@code GD HOLDINGS LTD}, {@code POSTE RESTANTE CAFE}, {@code G.D. SMITH}. Not
     * {@code PR}, which then starts a street ({@code PR 206}, {@code PR DES ERABLES}).
     */
    private static boolean isIdentifierWithOtherWords(List<TokenInfo> tokens) {
        return generalDeliveryIdentifierLength(tokens) > 0
                && !isGeneralDeliveryForm(tokens)
                && !withoutPeriods(tokens.get(0)).equals("PR");
    }

    /**
     * True when a line is general delivery. Canada Post's form always is. An identifier with other words is only when
     * no other line can be the delivery line: {@code GD MAIN} is, under a name, and {@code GD HOLDINGS LTD} above
     * {@code 123 MAIN ST} is a name. After a French identifier or a loose spelling other words are always a name
     * ({@code POSTE RESTANTE CAFE}, {@code G.D. SMITH}, {@code GEN DELIVERY SERVICES INC}).
     */
    private boolean isGeneralDeliveryLine(List<TokenInfo> tokens) {
        return isGeneralDeliveryForm(tokens)
                || (isIdentifierWithOtherWords(tokens)
                        && !isFrenchIdentifier(tokens)
                        && !isLooseIdentifier(tokens)
                        && !anotherLineCanBeDelivery(tokens));
    }

    /**
     * True when a line starts like general delivery, is not general delivery, and must not be read as a street:
     * {@code GD HOLDINGS LTD} and {@code G.D. SMITH}, and a line starting with {@code GENERAL} beside a line that
     * starts with a number ({@code GENERAL CENTRE} beside {@code 2200 KINGSWAY}). Beside a box or a route
     * {@code GENERAL} is like any other word: {@link #isNameBesideDeliveryLine} decides.
     */
    private boolean isNameLikeGeneralDelivery(List<TokenInfo> tokens) {
        String first = tokens.get(0).text;
        if (first.equals("GENERAL") && generalDeliveryIdentifierLength(tokens) == 0) {
            return linesBeforeRegion.stream().anyMatch(AddressComponentVisitor::startsWithNumber);
        }
        return isIdentifierWithOtherWords(tokens);
    }

    /**
     * True when a line other than this one is clearly the delivery line, or a line below it can be. Names come before
     * the delivery line, so below a name a street with no number ({@code MAIN ST}) or no type ({@code 2200 KINGSWAY},
     * {@code A-655 THE QUEENSWAY}) counts. Above, it does not: {@code DR JOHN SMITH} and {@code 1234567 ONTARIO INC}
     * look the same.
     */
    private boolean anotherLineCanBeDelivery(List<TokenInfo> line) {
        boolean below = false;
        for (List<TokenInfo> other : linesBeforeRegion) {
            if (other == line) {
                below = true;
            } else if (isClearlyDeliveryLine(other) || (below && canBeStreetLine(other))) {
                return true;
            }
        }
        return false;
    }

    /** True for a numbered street, with or without a unit before it, a PO box, a rural route or general delivery. */
    private boolean isClearlyDeliveryLine(List<TokenInfo> tokens) {
        if (isNumberedStreetLine(tokens) || isGeneralDeliveryForm(tokens)) return true;
        if (isPostalBoxLine(tokens) || isRuralRouteLine(tokens)) {
            // "CP HOTELS" is a name
            return tokens.stream().anyMatch(AddressComponentVisitor::hasDigit);
        }
        if (isSiteLine(tokens)) return ruralRouteAfterSite(tokens) > 0;
        String first = tokens.get(0).text;
        if (isUnitDesignator(first)) return hasStreetNumberAfterLeadingUnit(tokens);
        return tryExtractUnitPrefix(first) != null && startsWithStreetNumberAndWord(tokens, 1);
    }

    /**
     * True when a line that has a street-type word and no street number is a name, because another line is the delivery
     * line. The street fields are then left to that line.
     *
     * <ul>
     *   <li>Beside a street with a number it is a name: {@code FIRST CANADIAN PLACE} above or below {@code 100 KING ST
     *       W}. Below a line that starts with a number and may be a name itself ({@code 24 HOUR PET CENTRE},
     *       {@code 2200 KINGSWAY}), it is a name only when it does not read like a street.
     *   <li>Beside a PO box, a rural route or general delivery it is a name when it does not read like a street
     *       ({@code TOWN CENTRE}, {@code MAIN STREET BAKERY}); {@code MAIN ST} stays the street. See
     *       {@link #readsAsStreet}.
     *   <li>When another line holds only a street number, this line is its street: {@code 123} then {@code MAPLE
     *       COURT}.
     * </ul>
     */
    private boolean isNameBesideDeliveryLine(List<TokenInfo> line) {
        boolean besideDeliveryLine = false;
        boolean besideNumberedStreet = false;
        boolean otherIsBelow = false;
        for (List<TokenInfo> other : linesBeforeRegion) {
            if (other == line) {
                otherIsBelow = true;
                continue;
            }
            // A unit says nothing about the street, and neither does an ordinal: "2ND FLOOR", "2ND FLOOR REAR"
            if (unitOnlyLine(other) != null || startsWithOrdinal(other)) continue;
            if (isNumberWithoutStreet(other)) return false;
            if (isCertainlyNumberedStreet(other)) {
                besideNumberedStreet = true;
            } else if (isNumberToken(other, 0)) {
                besideDeliveryLine = true;
                besideNumberedStreet |= otherIsBelow;
            } else if (isClearlyDeliveryLine(other)) {
                besideDeliveryLine = true;
                // The one that is none of these is a street with a unit in front: "APT 5 100 KING ST W"
                besideNumberedStreet |= !isBoxRouteOrGeneralDelivery(other);
            }
        }
        return besideNumberedStreet || (besideDeliveryLine && !readsAsStreet(line));
    }

    private static boolean startsWithOrdinal(List<TokenInfo> tokens) {
        return isNumberToken(tokens, 0) && !isStreetNumberToken(tokens, 0);
    }

    private static boolean isBoxRouteOrGeneralDelivery(List<TokenInfo> tokens) {
        return isPostalBoxLine(tokens)
                || isRuralRouteLine(tokens)
                || isSiteLine(tokens)
                || isGeneralDeliveryForm(tokens);
    }

    /**
     * True for a line that gives a street number and no street: the number alone, or with a unit ({@code 123},
     * {@code 4-123}, {@code 123 APT 4}). The caller has ruled out a line that holds only units.
     */
    private static boolean isNumberWithoutStreet(List<TokenInfo> tokens) {
        if (isCivicNumberSegment(tokens)) return true;
        return isNumberToken(tokens, 0) && tokens.size() > 1 && unitOnlyLine(tokens.subList(1, tokens.size())) != null;
    }

    /**
     * True when a line that starts with a number is a street and not a name that starts with one: {@code 100 KING ST W}
     * and {@code A-100 KING ST W}, not {@code 24 HOUR PET CENTRE} or {@code A1 AUTO PARTS}. A street that a name could
     * be as well is not certain ({@code 2200 KINGSWAY}, {@code 123 MAPLE COURT}). With a letter in front, the first
     * line of the address is not certain either: it is read as the addressee.
     */
    private boolean isCertainlyNumberedStreet(List<TokenInfo> tokens) {
        boolean numbered = isNumberedStreetLine(tokens)
                || (UNIT_JOINED_TO_NUMBER.matcher(tokens.get(0).text).matches() && tokens != linesBeforeRegion.get(0));
        return numbered && readsAsStreet(tokens.subList(1, tokens.size()));
    }

    /**
     * True when words with no street number are written like a street. The line has a street-type word somewhere, and
     * what matters is where. A unit after the street and the directions at the end are passed over.
     *
     * <ul>
     *   <li>The type word is last: {@code MAIN ST W}, {@code MAPLE CRT}. Not when names end with that word too
     *       ({@link #TYPE_WORDS_THAT_END_NAMES}), and not after a French linking word ({@code GARAGE DU PONT}).
     *   <li>A road number follows it: {@code HIGHWAY 7}, {@code COUNTY RD 5}, {@code HWY 7 & 12}.
     *   <li>It is first, as French writes it: {@code RUE PRINCIPALE}, {@code PLACE DU COMMERCE}, {@code GRAND RANG
     *       SAINT-FRANÇOIS}.
     * </ul>
     */
    private static boolean readsAsStreet(List<TokenInfo> tokens) {
        int unitStart = unitStartAfterStreet(tokens, 0);
        List<String> words = new ArrayList<>(streetWordsBefore(tokens, 0, unitStart > 0 ? unitStart : tokens.size()));
        words.replaceAll(word -> word.replace(".", ""));
        boolean directionLetter = false;
        while (words.size() > 2 && DIRECTIONS.contains(words.get(words.size() - 1))) {
            directionLetter |= PREFIX_DIRECTIONS.contains(words.remove(words.size() - 1));
        }
        if (words.isEmpty() || ATTENTION_WORDS.contains(words.get(0))) return false;

        String last = words.get(words.size() - 1);
        if (TYPE_WORDS_THAT_NAME_A_STREET.contains(last)) return true;
        if (words.size() < 2) return false;
        if (startsLikeFrenchStreet(words) || startsWithConcession(words)) return true;

        int end = words.size();
        while (end > 1 && isPartOfRoadNumber(words.get(end - 1))) {
            end--;
        }
        if (end < words.size()) {
            String type = words.get(end - 1);
            return isStreetType(type) && !TYPE_WORDS_THAT_END_NAMES.contains(type);
        }

        String beforeLast = words.get(words.size() - 2);
        if (last.equals("MALL") && DIRECTIONS.contains(beforeLast)) return true; // "THE WEST MALL"
        if (STREET_ENDINGS_NOT_READ_AS_TYPES.contains(last)) return true;
        if (!isStreetType(last) || words.equals(List.of("THE", "BAY"))) return false;
        if (words.size() > 2 && FRENCH_LINKING_WORDS.contains(beforeLast) && endsFrenchName(last)) return false;
        return directionLetter || !TYPE_WORDS_THAT_END_NAMES.contains(last);
    }

    /**
     * True when the words start with a street type, as French writes it: {@code RUE PRINCIPALE}, {@code PROM PATON}.
     */
    private static boolean startsLikeFrenchStreet(List<String> words) {
        String first = words.get(0);
        String second = words.get(1);
        if (isFrenchStreetType(first)) return !FRENCH_TYPE_WORDS_THAT_START_NAMES.contains(first);
        // PR is also general delivery and starts company names: "PR DES ERABLES" is a street, "PR HOLDINGS LTD" is not
        if (first.equals("PR")) return FRENCH_LINKING_WORDS.contains(second);
        return FRENCH_ADJECTIVES_BEFORE_TYPE.contains(first)
                && STREET_TYPES_FR.contains(second)
                && !STREET_TYPES_EN.contains(second);
    }

    /**
     * True for a numbered concession, which Ontario writes with the township after it ({@code CONCESSION 6 WALPOLE}).
     */
    private static boolean startsWithConcession(List<String> words) {
        return Set.of("CONCESSION", "CONC").contains(words.get(0))
                && Character.isDigit(words.get(1).charAt(0));
    }

    /**
     * True for the words of a road number: {@code 7}, {@code 12A}, {@code B}, {@code NO} and the {@code &} between two.
     */
    private static boolean isPartOfRoadNumber(String word) {
        return word.length() == 1 || Character.isDigit(word.charAt(0)) || word.equals("NO");
    }

    /** True for a French type word that ends a name after a linking word. {@code HUA DU AVE} is a street in Ontario. */
    private static boolean endsFrenchName(String typeWord) {
        return STREET_TYPES_FR.contains(typeWord) && !AVENUE_WORDS.contains(typeWord);
    }

    private boolean canBeStreetLine(List<TokenInfo> tokens) {
        return !isCareOfLine(tokens)
                && !isIdentifierWithOtherWords(tokens)
                && unitOnlyLine(tokens) == null
                && (startsWithNumber(tokens) || looksLikeStreetLine(tokens));
    }

    /** True when a line starts with a number, alone or joined to a unit ({@code A-655}), and has a word after it. */
    private static boolean startsWithNumber(List<TokenInfo> tokens) {
        return hasDigit(tokens.get(0)) && tokens.stream().skip(1).anyMatch(t -> t.type == CanadianAddressParser.WORD);
    }

    private static boolean hasDigit(TokenInfo token) {
        return token.text.chars().anyMatch(Character::isDigit);
    }

    /**
     * True when a comma-delimited segment is just a civic or unit number, as in the French forms {@code 123, RUE
     * PRINCIPALE} and {@code APP 4, 123, RUE PRINCIPALE}: at least one NUMBER or ALPHANUMERIC token and no WORD other
     * than a leading unit designator. Hyphens and slashes are tolerated so {@code 4-123,} and {@code 123 1/2,} qualify.
     */
    private static boolean isCivicNumberSegment(List<TokenInfo> segment) {
        boolean hasNumber = false;
        for (int i = 0; i < segment.size(); i++) {
            TokenInfo t = segment.get(i);
            switch (t.type) {
                case CanadianAddressParser.NUMBER, CanadianAddressParser.ALPHANUMERIC -> hasNumber = true;
                case CanadianAddressParser.WORD -> {
                    if (i != 0 || !isUnitDesignator(t.text.toUpperCase())) return false;
                }
                case CanadianAddressParser.HYPHEN, CanadianAddressParser.SLASH, CanadianAddressParser.COMMA -> {
                    // separators inside a compound civic (4-123, 123 1/2) or a stray comma
                }
                default -> {
                    return false;
                }
            }
        }
        return hasNumber;
    }

    /** Index of the first token at or after {@code idx} that is not a COMMA (or {@code tokens.size()}). */
    private static int skipCommas(List<TokenInfo> tokens, int idx) {
        while (idx < tokens.size() && tokens.get(idx).type == CanadianAddressParser.COMMA) {
            idx++;
        }
        return idx;
    }

    /**
     * Plan 7: Attempt to split a single-line comma-delimited address into synthetic delivery + region lines. Scans
     * comma positions right-to-left, looking for a province code/name or postal code after the comma. The rightmost
     * comma that satisfies this heuristic is the split point.
     *
     * <p>Returns the delivery line, then one line for each unit written between commas, then the region line; or null
     * if no valid split point was found.
     *
     * @param unitMayComeFirst whether a unit segment at the start of the line is passed over to reach the street
     *     ({@code APT A, 123 MAIN ST, TORONTO ON})
     */
    private List<LineTokens> tryCommaSplit(LineTokens line, boolean unitMayComeFirst) {
        List<TokenInfo> tokens = line.tokens;

        // Find all comma positions
        List<Integer> commaPositions = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            if (tokens.get(i).type == CanadianAddressParser.COMMA) {
                commaPositions.add(i);
            }
        }
        if (commaPositions.isEmpty()) return null;

        // Scan comma positions to find the best split point.
        // Strategy: find the leftmost comma where everything after it forms a valid
        // region (municipality + province + postal code). This ensures municipality
        // is included in the region, not the delivery part.
        int bestCommaIdx = -1;
        int bestAfterIdx = -1;
        boolean onlyNumberSegmentsSoFar = true;
        for (int ci = 0; ci < commaPositions.size(); ci++) {
            int commaIdx = commaPositions.get(ci);
            // Get first significant token after comma
            int afterIdx = commaIdx + 1;
            while (afterIdx < tokens.size() && tokens.get(afterIdx).type == CanadianAddressParser.COMMA) {
                afterIdx++;
            }
            if (afterIdx >= tokens.size()) continue;

            // French civic-number comma ("123, RUE PRINCIPALE" or "APP 4, 123, RUE PRINCIPALE"):
            // when the segment since the previous comma is only a civic or unit number, this comma
            // follows the number and is not the delivery/region boundary. That holds only at the start of
            // the line: once the street has been written, a number segment is a unit that follows it
            // ("123 MAIN ST, APT 4, TORONTO ON"), and the comma after it can be the boundary.
            // A unit written before the street ("APT A, 123 MAIN ST, TORONTO ON") is passed over the same way,
            // but only when what follows starts like a delivery line: in "APT A, TORONTO ON M5V 2Y7, CANADA"
            // it does not. No city starts with GENERAL, so "2ND FLOOR, GENERAL HOSPITAL, TORONTO ON" counts too.
            int segmentStart = ci == 0 ? 0 : commaPositions.get(ci - 1) + 1;
            List<TokenInfo> segmentBefore = tokens.subList(segmentStart, commaIdx);
            int nextComma = ci + 1 < commaPositions.size() ? commaPositions.get(ci + 1) : tokens.size();
            List<TokenInfo> segmentAfter = tokens.subList(afterIdx, Math.max(afterIdx + 1, nextComma));
            if (onlyNumberSegmentsSoFar
                    && (isCivicNumberSegment(segmentBefore)
                            || (unitMayComeFirst
                                    && unitOnlyLine(segmentBefore) != null
                                    && (looksLikeDeliveryLine(segmentAfter)
                                            || segmentAfter.get(0).text.equals("GENERAL"))))) {
                continue;
            }
            onlyNumberSegmentsSoFar = false;

            // "GD, STN A, CALGARY AB": the comma stands between the identifier and its station
            if (isGeneralDeliveryForm(segmentBefore) && isStationWord(segmentAfter.get(0))) continue;

            // A unit between two commas ("123 MAIN ST, APT 4, TORONTO ON"): the segment after this comma is a
            // unit, so the region starts at a later comma.
            if (ci + 1 < commaPositions.size()
                    && afterIdx < commaPositions.get(ci + 1)
                    && unitOnlyLine(tokens.subList(afterIdx, commaPositions.get(ci + 1))) != null) {
                continue;
            }

            // Check if tokens from afterIdx to end contain a province code/name or postal code
            boolean hasRegionMarker = false;
            for (int j = afterIdx; j < tokens.size(); j++) {
                TokenInfo tj = tokens.get(j);
                if (tj.type == CanadianAddressParser.COMMA) continue;
                if (tj.type == CanadianAddressParser.WORD) {
                    String tjText = tj.text.toUpperCase();
                    if (PROVINCE_CODES.contains(tjText)) {
                        hasRegionMarker = true;
                        break;
                    }
                    String tjStripped = tjText.endsWith(".") ? tjText.substring(0, tjText.length() - 1) : tjText;
                    if (PROVINCE_NAMES.containsKey(tjText) || PROVINCE_NAMES.containsKey(tjStripped)) {
                        hasRegionMarker = true;
                        break;
                    }
                }
                if (tj.type == CanadianAddressParser.POSTAL_CODE || isFSA(tj.text.toUpperCase())) {
                    hasRegionMarker = true;
                    break;
                }
            }

            if (hasRegionMarker) {
                // Also verify the delivery part (before comma) has some content
                boolean hasDeliveryContent = false;
                for (int j = 0; j < commaIdx; j++) {
                    int tokenType = tokens.get(j).type;
                    if (tokenType == CanadianAddressParser.WORD
                            || tokenType == CanadianAddressParser.NUMBER
                            || tokenType == CanadianAddressParser.ALPHANUMERIC) {
                        hasDeliveryContent = true;
                        break;
                    }
                }
                if (hasDeliveryContent) {
                    bestCommaIdx = commaIdx;
                    bestAfterIdx = afterIdx;
                    break; // Use first (leftmost) valid split
                }
            }
        }

        if (bestCommaIdx >= 0) {
            List<TokenInfo> deliveryTokens = new ArrayList<>(tokens.subList(0, bestCommaIdx));
            List<TokenInfo> regionTokens = new ArrayList<>(tokens.subList(bestAfterIdx, tokens.size()));

            if (deliveryTokens.isEmpty() || regionTokens.isEmpty()) return null;

            // Check if the delivery part looks like an actual delivery line.
            // A delivery line must contain a street number (NUMBER or ALPHANUMERIC).
            // Without a number, it's likely a municipality name and the whole line
            // is really a region line (e.g., "ST. JOHN'S, NL A1A 1A1" — "ST." is
            // not a street type here, it's part of the city name). General delivery
            // in Canada Post's form needs no number ("GD STN A, CALGARY AB").
            boolean hasNumber = false;
            for (TokenInfo dt : deliveryTokens) {
                if (dt.type == CanadianAddressParser.NUMBER || dt.type == CanadianAddressParser.ALPHANUMERIC) {
                    hasNumber = true;
                    break;
                }
            }
            if (!hasNumber && !isGeneralDeliveryForm(deliveryTokens)) {
                // Treat as region-only: municipality is before comma, rest is province/postal
                List<TokenInfo> combinedRegion = new ArrayList<>(deliveryTokens);
                combinedRegion.addAll(regionTokens);
                String combinedText = buildText(combinedRegion);
                logger.debug("Comma split: region-only='{}'", combinedText);
                return List.of(new LineTokens(combinedRegion, combinedText));
            }

            // A unit segment ("123 MAIN ST, APT 4" or "APT 4, 123 MAIN ST") becomes a line of its own, read like
            // a unit written on its own line. The other segments stay together as the street line.
            List<TokenInfo> streetTokens = new ArrayList<>();
            List<LineTokens> result = new ArrayList<>();
            int segmentStart = 0;
            for (int k = 0; k <= deliveryTokens.size(); k++) {
                if (k < deliveryTokens.size() && deliveryTokens.get(k).type != CanadianAddressParser.COMMA) continue;
                List<TokenInfo> segment = new ArrayList<>(deliveryTokens.subList(segmentStart, k));
                if (!segment.isEmpty() && unitOnlyLine(segment) != null) {
                    result.add(new LineTokens(segment, buildText(segment)));
                } else {
                    if (segmentStart > 0 && !streetTokens.isEmpty()) {
                        streetTokens.add(deliveryTokens.get(segmentStart - 1)); // the comma before this segment
                    }
                    streetTokens.addAll(segment);
                }
                segmentStart = k + 1;
            }
            // With units and no street ("2ND FLOOR, TORONTO, ON M5V 2Y7") this line is empty and sets nothing
            result.add(0, new LineTokens(streetTokens, buildText(streetTokens)));

            String regionText = buildText(regionTokens);
            result.add(new LineTokens(regionTokens, regionText));
            logger.debug("Comma split: {} delivery line(s), region='{}'", result.size() - 1, regionText);
            return result;
        }

        return null;
    }

    /** Build a space-separated text string from a list of tokens */
    private String buildText(List<TokenInfo> tokens) {
        StringBuilder sb = new StringBuilder();
        for (TokenInfo t : tokens) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(t.text);
        }
        return sb.toString();
    }

    /**
     * Checks if a line contains ONLY a postal code (no municipality, province, etc.). Matches single POSTAL_CODE token
     * or the FSA+LDU split pattern with no other significant tokens (commas and dots are tolerated).
     */
    private boolean isPostalCodeOnlyLine(LineTokens line) {
        // Filter to significant tokens (skip COMMA, DOT)
        List<TokenInfo> significant = new ArrayList<>();
        for (TokenInfo t : line.tokens) {
            if (t.type != CanadianAddressParser.COMMA && t.type != CanadianAddressParser.DOT) {
                significant.add(t);
            }
        }
        if (significant.size() == 1 && significant.get(0).type == CanadianAddressParser.POSTAL_CODE) {
            return true;
        }
        // FSA + LDU split: 2 tokens (WORD + ALPHANUMERIC) or 3 tokens (WORD + NUMBER + WORD)
        if (significant.size() == 2 && isFSA(significant.get(0).text) && isLDU(significant.get(1).text)) {
            return true;
        }
        if (significant.size() == 3 && isFSA(significant.get(0).text)) {
            String combined = significant.get(1).text + significant.get(2).text;
            return isLDU(combined);
        }
        return false;
    }

    private boolean isCountryLine(LineTokens line) {
        return line.tokens.size() == 1
                && COUNTRY_KEYWORDS.contains(line.tokens.get(0).text.toUpperCase());
    }

    private boolean looksLikeDeliveryLine(List<TokenInfo> tokens) {
        if (tokens.isEmpty()) return false;
        TokenInfo first = tokens.get(0);
        // Starts with a number → likely a civic address (e.g., "123 MAIN ST")
        if (first.type == CanadianAddressParser.NUMBER || first.type == CanadianAddressParser.ALPHANUMERIC) {
            return true;
        }
        // Starts with parenthetical number → civic address with parens (e.g., "(3195) MAIN ST")
        if (first.type == CanadianAddressParser.LPAREN
                && tokens.size() >= 2
                && (tokens.get(1).type == CanadianAddressParser.NUMBER
                        || tokens.get(1).type == CanadianAddressParser.ALPHANUMERIC)) {
            return true;
        }
        String firstText = first.text.toUpperCase();
        // Starts with PO Box, RR, general delivery, or unit designator → delivery line
        if (isPostalBoxLine(tokens) || isRuralRouteLine(tokens) || isGeneralDeliveryLine(tokens)) {
            return true;
        }
        if (isUnitDesignator(firstText)) {
            return true;
        }
        // Concatenated unit prefix (e.g., "APT5", "STE200")
        if (tryExtractUnitPrefix(firstText) != null) {
            return true;
        }
        // Starts with a short prefix direction followed by a number → likely "N 123 MAIN ST"
        if (tokens.size() >= 2
                && PREFIX_DIRECTIONS.contains(firstText)
                && (tokens.get(1).type == CanadianAddressParser.NUMBER
                        || tokens.get(1).type == CanadianAddressParser.ALPHANUMERIC)) {
            return true;
        }
        return false;
    }

    private boolean looksLikeStreetLine(List<TokenInfo> tokens) {
        // A line looks like a street if any word is a recognized street type
        for (TokenInfo t : tokens) {
            if (t.type == CanadianAddressParser.WORD && isStreetType(t.text.toUpperCase())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Classify a pre-region line by its content anchors. Priority order prevents misclassification (e.g., a country
     * line is checked before delivery keywords). Lines with no recognizable anchors default to ADDRESSEE; the dispatch
     * logic promotes subsequent ADDRESSEE lines to delivery.
     *
     * <p>Note: {@code looksLikeStreetLine()} is deliberately excluded — it would misclassify organization names
     * containing street-type words (e.g., "ABBEY NATIONAL CORP").
     */
    private LineRole classifyLine(LineTokens line) {
        List<TokenInfo> tokens = line.tokens;
        if (tokens.isEmpty()) return LineRole.ADDRESSEE;

        // 1. Country line (CANADA, CAN, CA)
        if (isCountryLine(line)) return LineRole.COUNTRY;

        // 2. Postal-code-only line
        if (isPostalCodeOnlyLine(line)) return LineRole.POSTAL_CODE_ONLY;

        // 3. Care-of (C/O, A/S)
        if (isCareOfLine(tokens)) return LineRole.CARE_OF;

        // 4. Site/compartment/employer info
        if (isSiteLine(tokens)) return LineRole.SITE_INFO;

        // 5. Delivery line (civic number, PO box, RR, GD, general delivery, unit designator, etc.)
        if (looksLikeDeliveryLine(tokens)) return LineRole.DELIVERY;

        // 6. Default — no recognized anchor
        return LineRole.ADDRESSEE;
    }

    private String findPostalCode(LineTokens line) {
        for (int i = 0; i < line.tokens.size(); i++) {
            TokenInfo t = line.tokens.get(i);
            if (t.type == CanadianAddressParser.POSTAL_CODE) {
                return formatPostalCode(t.text);
            }
            if (isFSA(t.text) && i + 1 < line.tokens.size() && isLDU(line.tokens.get(i + 1).text)) {
                return t.text + " " + line.tokens.get(i + 1).text;
            }
        }
        return null;
    }

    private boolean isFSA(String text) {
        return text != null
                && text.length() == 3
                && POSTAL_CODE_FSA.matcher(text.toUpperCase()).matches();
    }

    private boolean isLDU(String text) {
        return text != null
                && text.length() == 3
                && POSTAL_CODE_LDU.matcher(text.toUpperCase()).matches();
    }

    private String formatPostalCode(String raw) {
        // Normalize to A1A 1A1 format (with space)
        String upper = raw.toUpperCase().replaceAll("\\s", "");
        if (upper.length() == 6) {
            return upper.substring(0, 3) + " " + upper.substring(3);
        }
        return upper;
    }

    /** Determine address type from collected components */
    private AddressType determineAddressType() {
        var partial = builder.build();
        boolean hasCivic = partial.hasStreetName() || partial.hasStreetNumber();
        boolean hasBox = partial.hasPostalBoxNumber();
        boolean hasRural = partial.hasRuralRoute();

        if (hasBox && hasCivic) return AddressType.MIXED;
        if (hasBox) return AddressType.POSTAL_BOX;
        if (hasRural) return AddressType.RURAL_ROUTE;
        if (hasCivic) return AddressType.CIVIC;
        return AddressType.INCOMPLETE;
    }

    private AddressComponents finalizeComponents() {
        var partial = builder.build();
        if (partial.addressType() == AddressType.INCOMPLETE) {
            builder.addressType(determineAddressType());
        }
        builder.isComplete(builder.build().isMailingValid());
        return builder.build();
    }

    // ---- Token extraction ----

    /** Represents the tokens and full text of a single address line */
    private record LineTokens(List<TokenInfo> tokens, String text) {}

    /** A single token with its type, uppercased text, and character positions for adjacency detection */
    private record TokenInfo(int type, String text, int startIndex, int stopIndex) {}

    /**
     * Extract tokens from an addressLine context, returning uppercased text and preserving token type info for semantic
     * analysis.
     */
    private LineTokens extractLineTokens(CanadianAddressParser.AddressLineContext lineCtx) {
        List<TokenInfo> tokens = new ArrayList<>();
        StringBuilder fullText = new StringBuilder();

        var contentCtx = lineCtx.lineContent();
        if (contentCtx == null) return new LineTokens(tokens, "");

        for (var tokenCtx : contentCtx.lineToken()) {
            int type = getTokenType(tokenCtx);
            String text = tokenCtx.getText().toUpperCase();
            int startIndex = tokenCtx.getStart().getStartIndex();
            int stopIndex = tokenCtx.getStop().getStopIndex();
            tokens.add(new TokenInfo(type, text, startIndex, stopIndex));
            if (!fullText.isEmpty()) fullText.append(" ");
            fullText.append(text);
        }

        return new LineTokens(tokens, fullText.toString());
    }

    private static boolean areAdjacent(TokenInfo a, TokenInfo b) {
        return a.stopIndex + 1 == b.startIndex;
    }

    private record CompoundResult(String text, int tokensConsumed) {}

    /** Coalesce adjacent NUMBER+SEPARATOR+NUMBER into a compound value (1/2, 405-2, 1101.1). */
    private static CompoundResult tryCoalesceAdjacentCompound(List<TokenInfo> tokens, int startIdx) {
        if (startIdx + 2 >= tokens.size()) return null;
        TokenInfo first = tokens.get(startIdx);
        if (first.type != CanadianAddressParser.NUMBER) return null;

        TokenInfo sep = tokens.get(startIdx + 1);
        TokenInfo third = tokens.get(startIdx + 2);

        boolean isSeparator = sep.type == CanadianAddressParser.SLASH
                || sep.type == CanadianAddressParser.HYPHEN
                || sep.type == CanadianAddressParser.DOT;

        if (isSeparator
                && third.type == CanadianAddressParser.NUMBER
                && areAdjacent(first, sep)
                && areAdjacent(sep, third)) {
            return new CompoundResult(first.text + sep.text + third.text, 3);
        }
        return null;
    }

    /** Determine which terminal token type a lineToken context holds */
    private int getTokenType(CanadianAddressParser.LineTokenContext ctx) {
        if (ctx.WORD() != null) return CanadianAddressParser.WORD;
        if (ctx.NUMBER() != null) return CanadianAddressParser.NUMBER;
        if (ctx.POSTAL_CODE() != null) return CanadianAddressParser.POSTAL_CODE;
        if (ctx.ALPHANUMERIC() != null) return CanadianAddressParser.ALPHANUMERIC;
        if (ctx.HYPHEN() != null) return CanadianAddressParser.HYPHEN;
        if (ctx.SLASH() != null) return CanadianAddressParser.SLASH;
        if (ctx.DOT() != null) return CanadianAddressParser.DOT;
        if (ctx.COMMA() != null) return CanadianAddressParser.COMMA;
        if (ctx.AMPERSAND() != null) return CanadianAddressParser.AMPERSAND;
        if (ctx.LPAREN() != null) return CanadianAddressParser.LPAREN;
        if (ctx.RPAREN() != null) return CanadianAddressParser.RPAREN;
        return -1;
    }
}
