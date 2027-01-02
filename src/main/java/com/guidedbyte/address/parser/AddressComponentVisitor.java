package com.guidedbyte.address.parser;

import com.guidedbyte.address.model.AddressComponents;
import com.guidedbyte.address.model.AddressComponents.AddressType;
import com.guidedbyte.address.model.AddressComponents.ParsingMode;
import com.guidedbyte.address.model.AddressComponents.StreetTypePosition;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
 *
 * <p>There is no limit on the length of the address here. {@code AddressParserService} checks it before the text is
 * split into tokens; code that uses this class without that service has to do so itself.
 */
public class AddressComponentVisitor extends CanadianAddressBaseVisitor<AddressComponents> {

    private static final Logger logger = LoggerFactory.getLogger(AddressComponentVisitor.class);

    // ---- Line roles ----

    /** What a line before the region line gives. Every line gets its role before any line is read. */
    private enum LineRole {
        /** The first line that is a name. */
        ADDRESSEE,
        /** Any other name; see {@link #keepAsName}. */
        NAME,
        /** The name of a building that starts with a number: {@code 1900 MAPLE TOWER} beside another street. */
        BUILDING,
        CARE_OF,
        COUNTRY,
        POSTAL_CODE_ONLY,
        SITE_INFO,
        POSTAL_BOX,
        RURAL_ROUTE,
        GENERAL_DELIVERY,
        /** Holds only units: {@code APT 4}. */
        UNITS,
        /** Gives the unit it starts with; the rest is left out: {@code SUITE 3400 FIRST CANADIAN PLACE}. */
        LEADING_UNIT,
        /** A street with its number, with a unit in front or not. */
        STREET,
        STREET_WITHOUT_NUMBER
    }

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

    /**
     * True for a unit word. This is the only test for one: {@link #markUnitWords} settles, when the address is split
     * into words, which of them are. {@code LOCAL} is one in {@code LOCAL 12} and not in {@code LOCAL HEROES}.
     */
    private static boolean isUnitDesignator(TokenInfo token) {
        return token.unitWord;
    }

    /**
     * Plan 4: Try to extract a unit designator prefix from a concatenated token like "APT5" or "STE200". Returns a
     * UnitSplit with the designator and unit number, or null if no match. A designator holds only letters, so it is all
     * the letters in front of the number.
     */
    private record UnitSplit(String designator, String unitNumber) {}

    private static UnitSplit tryExtractUnitPrefix(String word) {
        String upper = word.toUpperCase();
        int letters = lettersInFront(upper);
        int number = upper.startsWith(".", letters) ? letters + 1 : letters; // "APT.5"
        if (number >= upper.length() || !Character.isDigit(upper.charAt(number))) return null;
        String designator = upper.substring(0, letters);
        return UNIT_DESIGNATORS.contains(designator) ? new UnitSplit(designator, upper.substring(number)) : null;
    }

    /** How many letters a word starts with: 3 for {@code APT5}. */
    private static int lettersInFront(String word) {
        int letters = 0;
        while (letters < word.length() && Character.isLetter(word.charAt(letters))) {
            letters++;
        }
        return letters;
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

    /** Unit designators (English and French) that are unit words wherever they stand */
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
            "FLR",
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
     * French words for a room or a building that are unit words only when a unit follows them: {@code LOCAL 12},
     * {@code TOUR A}. Elsewhere they are ordinary words: {@code LOCAL HEROES}, {@code CH DE LA TOUR}. See
     * {@link #markUnitWords} and docs/units-and-hyphen-pairs.md.
     */
    private static final Set<String> UNIT_WORDS_BEFORE_A_UNIT =
            Set.of("LOCAL", "PIÈCE", "PIECE", "SALLE", "CHAMBRE", "TOUR", "ÉDIFICE", "EDIFICE");

    /** The French words for a building. Its number, letter, side or name comes after the word: {@code TOUR A}. */
    private static final Set<String> FRENCH_BUILDING_WORDS = Set.of("TOUR", "ÉDIFICE", "EDIFICE");

    /** The English words for a building: {@code TOWER B}, {@code SOUTH TOWER}, {@code LARKSPUR BUILDING}. */
    private static final Set<String> ENGLISH_BUILDING_WORDS = Set.of("TOWER", "TWR", "BUILDING", "BLDG");

    /** A department with a number ({@code DEPT 5}) is a name and not a unit. */
    private static final Set<String> DEPARTMENT_WORDS = Set.of("DEPT", "DEPARTMENT");

    /** The French sides that name a building: {@code TOUR EST}. */
    private static final Set<String> TOWER_SIDES = Set.of("EST", "OUEST", "NORD", "SUD");

    /** The sides that name a building, before or after the word: {@code SOUTH TOWER}, {@code TOWER N}. */
    private static final Set<String> BUILDING_SIDES =
            Set.of("NORTH", "SOUTH", "EAST", "WEST", "NORD", "SUD", "EST", "OUEST", "N", "S", "E", "W", "O");

    /** The numbers written in words after a building word: {@code TOWER ONE}, {@code TOWER II}. */
    private static final Set<String> BUILDING_NUMBERS_IN_WORDS =
            Set.of("ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "II", "III", "IV");

    /** Unit designators that name a floor, a building or a department, not the unit itself. */
    private static final Set<String> BUILDING_PART_DESIGNATORS =
            Set.of("FLOOR", "FL", "FLR", "ÉTAGE", "ETAGE", "BLDG", "BUILDING", "TOWER", "TWR", "DEPT", "DEPARTMENT");

    private static boolean isBuildingPartDesignator(String word) {
        String upper = word.toUpperCase();
        return BUILDING_PART_DESIGNATORS.contains(upper.endsWith(".") ? upper.substring(0, upper.length() - 1) : upper)
                || isFrenchBuildingWord(word);
    }

    private static boolean isFrenchBuildingWord(String word) {
        return FRENCH_BUILDING_WORDS.contains(stripPeriod(word.toUpperCase()));
    }

    private static boolean isEnglishBuildingWord(String word) {
        return ENGLISH_BUILDING_WORDS.contains(stripPeriod(word.toUpperCase()));
    }

    private static boolean isBuildingWord(String word) {
        return isEnglishBuildingWord(word) || isFrenchBuildingWord(word);
    }

    private static boolean isDepartmentWord(String word) {
        return DEPARTMENT_WORDS.contains(stripPeriod(word.toUpperCase()));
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

    private static final Set<String> AND_WORDS = Set.of("AND", "&", "ET");

    /** Words that follow a number or an ordinal to name a floor ("2ND FLOOR", "3E ÉTAGE", "2 FLR"). */
    private static final Set<String> FLOOR_WORDS = Set.of("FLOOR", "FL", "FLR", "ÉTAGE", "ETAGE");

    /** Words for a level. They name a floor only on a line or between commas of their own ({@code LEVEL 2}). */
    private static final Set<String> LEVEL_WORDS = Set.of("LEVEL", "LVL", "NIVEAU");

    /** The ordinals from first to twentieth, in order and without accents: {@code SECOND FLOOR}. */
    private static final List<String> ENGLISH_ORDINALS = List.of(
            "FIRST",
            "SECOND",
            "THIRD",
            "FOURTH",
            "FIFTH",
            "SIXTH",
            "SEVENTH",
            "EIGHTH",
            "NINTH",
            "TENTH",
            "ELEVENTH",
            "TWELFTH",
            "THIRTEENTH",
            "FOURTEENTH",
            "FIFTEENTH",
            "SIXTEENTH",
            "SEVENTEENTH",
            "EIGHTEENTH",
            "NINETEENTH",
            "TWENTIETH");

    private static final List<String> FRENCH_ORDINALS = List.of(
            "PREMIER",
            "DEUXIEME",
            "TROISIEME",
            "QUATRIEME",
            "CINQUIEME",
            "SIXIEME",
            "SEPTIEME",
            "HUITIEME",
            "NEUVIEME",
            "DIXIEME",
            "ONZIEME",
            "DOUZIEME",
            "TREIZIEME",
            "QUATORZIEME",
            "QUINZIEME",
            "SEIZIEME",
            "DIX-SEPTIEME",
            "DIX-HUITIEME",
            "DIX-NEUVIEME",
            "VINGTIEME");

    /** Words that name a floor before {@code FLOOR} or {@code LEVEL}: {@code MAIN FLOOR}, {@code LOBBY LEVEL}. */
    private static final Set<String> WORDS_BEFORE_FLOOR =
            Set.of("MAIN", "GROUND", "LOWER", "UPPER", "TOP", "CONCOURSE", "LOBBY");

    /** An accent that {@link Normalizer} has taken off its letter. */
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");

    /** Words that name a floor by themselves, without accents. */
    private static final Set<String> FLOOR_NAMES = Set.of(
            "BASEMENT",
            "BSMT",
            "BSMNT",
            "MEZZANINE",
            "MEZZ",
            "RDC",
            "REZ-DE-CHAUSSEE",
            "REZ DE CHAUSSEE",
            "SOUS-SOL",
            "SOUS SOL");

    /**
     * The words for floors, levels, buildings and departments; of a word such as {@code SOUS-SOL} the letters it starts
     * with. An address with none of them has no floor and no building; see {@link #hasPlaceWord}. It looks a word up
     * without its accents, so a word with an accent must be in its list without it too, as {@code ETAGE} is.
     */
    private static final Set<String> PLACE_WORDS = Stream.of(
                    BUILDING_PART_DESIGNATORS, FRENCH_BUILDING_WORDS, LEVEL_WORDS, FLOOR_NAMES)
            .flatMap(Set::stream)
            .map(word -> word.substring(0, lettersInFront(word)))
            .collect(Collectors.toUnmodifiableSet());

    /** Titles in front of a person's name. {@code DR PETER TOWER} is a person and not a building. */
    private static final Set<String> TITLES = Set.of(
            "DR", "DR.", "DRE", "MR", "MR.", "MRS", "MRS.", "MS", "MS.", "MISS", "MME", "MLLE", "M.", "ME", "REV",
            "REV.", "PROF", "PROF.");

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
     * Types that many streets named by a number alone have: {@code 102 AVE} can be a whole street, but {@code 585
     * DRIVE} has no name. See docs/which-line-is-the-street.md for the register's counts.
     */
    private static final Set<String> TYPES_WITH_NUMBERED_STREETS = Set.of(
            "ST",
            "STREET",
            "AVE",
            "AVENUE",
            "AV",
            "RUE",
            "RTE",
            "ROUTE",
            "RANG",
            "HWY",
            "HIGHWAY",
            "LINE",
            "SIDERD",
            "SIDEROAD",
            "CONC",
            "CONCESSION");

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
     * Words that end the names of buildings far more often than the names of streets. A numbered line that ends with
     * one is the street only when no other line can be. Of the real addresses with one numbered line, 36% of those that
     * end with {@code CENTRE} are a street in the register, 14% with {@code PLAZA} and 3% with {@code TOWER}; for
     * {@code COURT} and {@code MALL} it is 95%.
     */
    private static final Set<String> MOSTLY_BUILDING_WORDS =
            Set.of("CENTRE", "CENTER", "CTR", "PLAZA", "TOWER", "TOWERS", "BUILDING");

    /**
     * Street-type words that say little when another line has a number too. {@code 123 MAPLE PLACE} alone is nearly
     * always a street, but beside a second numbered line it is often an office building.
     */
    private static final Set<String> STREET_OR_BUILDING_WORDS = Set.of("PLACE", "PARK", "VILLAGE", "ESTATES");

    /**
     * Short forms of street-type words that also end names. Canada Post writes streets with them, so a line that ends
     * with one is a street, but one with an ordinary type ({@code ST}, {@code AVE}) is surer, as it is than
     * {@code COURT} or {@code PLACE}. Of the real addresses with both, the ordinary street was the one in the register
     * each time.
     */
    private static final Set<String> SHORT_NAME_ENDINGS = Set.of("CRT", "CT", "PL", "SQ", "GDNS", "HTS", "PK");

    /**
     * Words that end the names of buildings. A line that ends with one is not the city, but for
     * {@link #PLACES_NAMED_LIKE_BUILDINGS}. {@code PARK}, {@code VILLAGE}, {@code HEIGHTS} and {@code ESTATES} are left
     * out, because many places end with them ({@code SHERWOOD PARK}).
     */
    private static final Set<String> BUILDING_NAME_ENDINGS = Set.of(
            "CENTRE", "CENTER", "CTR", "PLAZA", "MALL", "SQUARE", "PLACE", "COURT", "TOWER", "TOWERS", "BUILDING");

    /**
     * All the register's mailing cities that end with one of the {@link #BUILDING_NAME_ENDINGS}, with {@code CENTRE}
     * for {@code CENTER} ({@link #placeKey}).
     */
    private static final Set<String> PLACES_NAMED_LIKE_BUILDINGS = Set.of(
            "BACK CENTRE",
            "BIG POND CENTRE",
            "BOULARDERIE CENTRE",
            "CAISTOR CENTRE",
            "CARLETON PLACE",
            "CARRYING PLACE",
            "DOVER CENTRE",
            "FRONT CENTRE",
            "GRANVILLE CENTRE",
            "GREENWOOD SQUARE",
            "HARBOUR CENTRE",
            "HOLLAND CENTRE",
            "HOWIE CENTRE",
            "MADELEINE CENTRE",
            "MAIN CENTRE",
            "MALAGASH CENTRE",
            "MARGAREE CENTRE",
            "MELVERN SQUARE",
            "METEGHAN CENTRE",
            "MINE CENTRE",
            "NAIRN CENTRE",
            "NEWCASTLE CENTRE",
            "PAIN COURT",
            "ROUND LAKE CENTRE",
            "UNION CENTRE",
            "VALHALLA CENTRE",
            "WASHABUCK CENTRE",
            "WELLINGTON CENTRE",
            "WEST BAY CENTRE",
            "WINDHAM CENTRE");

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

    /**
     * Words that end a company's name and no street's. {@code ENR}, {@code CIE}, {@code CO}, {@code LP},
     * {@code COMPANY} and {@code CORPORATION} are left out because register streets end with them.
     */
    private static final Set<String> COMPANY_ENDINGS = Set.of(
            "INC",
            "LTD",
            "LTEE",
            "LTÉE",
            "LIMITED",
            "LIMITEE",
            "LIMITÉE",
            "CORP",
            "INCORPORATED",
            "INCORPOREE",
            "INCORPORÉE",
            "LLP",
            "ULC",
            "SENC",
            "SENCRL");

    /**
     * Words of company names. On a line with a number and no street type they make it a name, but only when another
     * line can be the delivery line; see {@link #hasCompanySign}.
     */
    private static final Set<String> COMPANY_WORDS = Set.of(
            "COMPANY",
            "CORPORATION",
            "HOLDING",
            "HOLDINGS",
            "ENTERPRISE",
            "ENTERPRISES",
            "SERVICE",
            "SERVICES",
            "GROUP",
            "CANADA",
            "INVESTMENT",
            "INVESTMENTS",
            "PROPERTIES",
            "CONSULTING",
            "SOLUTIONS",
            "RESTAURANT",
            "LOGISTICS",
            "TRANSPORT",
            "CONSTRUCTION",
            "PRODUCTIONS",
            "MARKETING",
            "ASSOCIATES",
            "STORES",
            "ONTARIO",
            "QUEBEC",
            "QUÉBEC",
            "ALBERTA",
            "MANITOBA",
            "SASKATCHEWAN");

    /** Words of a union's name, and the unions' own short names. */
    private static final Set<String> UNION_WORDS = Set.of(
            "UNION",
            "UNIONS",
            "SYNDICAT",
            "SYNDICATS",
            "SYNDICALE",
            "BROTHERHOOD",
            "FRATERNITÉ",
            "FRATERNITE",
            "WORKERS",
            "TRAVAILLEURS",
            "TRAVAILLEUSES",
            "EMPLOYEES",
            "EMPLOYÉS",
            "EMPLOYÉES",
            "STEELWORKERS",
            "MÉTALLOS",
            "TEAMSTERS",
            "UNIFOR",
            "CUPE",
            "SCFP",
            "IBEW",
            "FIOE",
            "UFCW",
            "TUAC",
            "USW",
            "CAW",
            "TCA",
            "SEIU",
            "UIES",
            "LIUNA",
            "IATSE",
            "AIEST",
            "OPSEU",
            "SEFPO",
            "PSAC",
            "AFPC",
            "ILWU",
            "COPE",
            "SEPB",
            "MÉTIS",
            "METIS");

    /** Words that start the names of buildings and places: {@code PAVILLON MAPLE}, {@code PLACE DU MAPLE}. */
    private static final Set<String> WORDS_THAT_START_PLACE_NAMES =
            Set.of("CENTRE", "PLACE", "COMPLEXE", "PAVILLON", "CARREFOUR", "STADE");

    /** Words that make {@code OFFICE} part of a name: {@code HEAD OFFICE 12}, {@code POST OFFICE A}. */
    private static final Set<String> WORDS_BEFORE_OFFICE = Set.of("HEAD", "POST");

    /** A unit written as a letter and a number: {@code C70}. */
    private static final Pattern LETTER_AND_NUMBER = Pattern.compile("[A-Z]\\d+");

    /**
     * {@code 123}, {@code 123A}, {@code 4 - 123}, {@code 123 1 / 2} and {@code 123 / 125}, with a space between tokens.
     * Not {@code 4 - 123A}, which is read as number 4 on a street named 123A.
     */
    private static final Pattern ONLY_STREET_NUMBER =
            Pattern.compile("\\d+[A-Z]|\\d+( - \\d+)?( / \\d+| [1-7] / [2348])?");

    /**
     * A street number and then the number that is the street's name, with a space between tokens: {@code 123 100},
     * {@code 10123 99A}, {@code 4 - 123 99A} and {@code 123 1 / 2 99A}. After a hyphen only an ordinal is the name
     * ({@code 10123 - 21ST}), because {@code 4 - 123A} can be a unit and a street number.
     */
    private static final Pattern NUMBER_THEN_NUMBER =
            Pattern.compile("(\\d+\\p{L}*|\\d+ - \\d+)( [1-7] / [2348])? \\d+\\p{L}*|\\d+ - \\d+(ST|ND|RD|TH)");

    /**
     * A street type written against the number in front of it: {@code 99ST}, {@code 99AVE}, {@code 99AST}. The number
     * may have a letter, as streets do ({@code 99A ST}). {@code 99EST} is not one: {@code EST} is a direction.
     */
    private static final Pattern NUMBER_JOINED_TO_TYPE =
            Pattern.compile("(\\d+(?!EST$)[A-E]?)(STREET|AVENUE|AVE|AV|ST)");

    /** A floor word written against its number: {@code 2ETAGE}, {@code 2NDFLOOR}. */
    private static final Pattern NUMBER_JOINED_TO_FLOOR =
            Pattern.compile("(\\d{1,2}(?:ST|ND|RD|TH|ER|E|È|IEME|IÈME|EME|ÈME)?)(FLOOR|FLR|ÉTAGE|ETAGE)");

    /** A floor word and the street number after it: {@code FLOOR-20}. */
    private static final Pattern FLOOR_JOINED_TO_NUMBER = Pattern.compile("(FLOOR|FLR|FL|ÉTAGE|ETAGE)-(\\d+[A-Z]?)?");

    /** One of the {@link #UNIT_WORDS_BEFORE_A_UNIT} written against its number: {@code LOCAL12}, {@code LOCAL12B}. */
    private static final Pattern UNIT_WORD_JOINED_TO_NUMBER =
            Pattern.compile("(" + String.join("|", UNIT_WORDS_BEFORE_A_UNIT) + ")(\\d+[A-Z]?)");

    /** Provinces that write their numbered streets with a plain number: {@code 21 ST} and not {@code 21ST ST}. */
    private static final Set<String> PROVINCES_WITH_PLAIN_STREET_NUMBERS = Set.of("AB", "NT");

    /** The directions that a numbered street of type {@code ST} in British Columbia has after a plain number. */
    private static final Set<String> QUADRANTS =
            Set.of("NW", "NE", "SW", "SE", "NORTHWEST", "NORTHEAST", "SOUTHWEST", "SOUTHEAST");

    /** A number joined to a word: {@code 42MIND}. */
    private static final Pattern NUMBER_JOINED_TO_WORD = Pattern.compile("\\d+(\\p{L}{2,}[\\p{L}\\d]*)");

    /** Unit values that people write straight after the street number: {@code 202 BASEMENT}. */
    private static final Set<String> UNIT_VALUES_BESIDE_NUMBER =
            Set.of("BSMT", "BASEMENT", "UPPR", "UPPER", "LWR", "LOWER", "REAR");

    /**
     * Misspelled unit words that stand between a street number and its unit in real addresses: {@code 123 SUIT 140}.
     */
    private static final Set<String> MISSPELLED_UNIT_WORDS = Set.of("SUIT", "APPT");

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

    private static final Pattern ONE_OR_TWO_DIGITS = Pattern.compile("\\d{1,2}");

    private static final Pattern FOUR_DIGITS = Pattern.compile("\\d{4}");

    private static final Pattern FIVE_DIGITS_OR_MORE = Pattern.compile("\\d{5,}");

    private static final Pattern SIX_DIGITS_OR_MORE = Pattern.compile("\\d{6,}");

    /** Seven digits or more, {@code 3M} and {@code 8X8}; see {@link #startsWithNumberNoStreetHas}. */
    private static final Pattern NUMBER_NO_STREET_HAS = Pattern.compile("\\d{7,}|\\d{1,2}[A-Z]|\\d+[A-Z]+\\d\\w*");

    /** {@code 24HR} */
    private static final Pattern NUMBER_WITH_LETTERS = Pattern.compile("\\d+[A-Z]{2,}.*");

    private static final Pattern ORDINAL =
            Pattern.compile("(\\d+)(ST|ND|RD|TH|E|ER|RE|ERE|ÈRE|IERE|IÈRE|EME|ÈME|IEME|IÈME)");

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

    /** What follows the number in a numbered company's name: the country, or a province as a code or a name. */
    private static final Set<String> PLACES_IN_COMPANY_NUMBERS = new HashSet<>(PROVINCE_CODES);

    static {
        PLACES_IN_COMPANY_NUMBERS.add("CANADA");
        PROVINCE_NAMES.keySet().forEach(name -> PLACES_IN_COMPANY_NUMBERS.add(name.replace(".", "")));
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

    /** An alphanumeric box number, with at most one internal hyphen (issue #172). */
    private static final Pattern ALPHANUMERIC_BOX_NUMBER =
            Pattern.compile("(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]+(?:-[A-Z0-9]+)?");

    private static final Pattern BOX_NUMBER_PART = Pattern.compile("[A-Z0-9-]+");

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
     * The delivery types read so far that no field shows: general delivery, which has none, and a box or a rural route
     * with no number ({@code PO BOX}). A filled field is enough for {@link AddressComponents#deliveryTypes()} to have
     * its type.
     */
    private final Set<AddressType> deliveryTypes = EnumSet.noneOf(AddressType.class);

    /** The type of the last box or route line that can also be a name; see {@link #noteLineWithoutNumber}. */
    private AddressType typeOfLineLikeName;

    /**
     * True while the unit number in the builder came from a unit written on a line of its own ("APT 4"); see
     * {@link #recordUnitFromOwnLine}.
     */
    private boolean unitFromOwnLine;

    /**
     * True while the unit number in the builder is the one in front of a building's name ("1600-1 HARBOUR VIEW PLACE").
     * Any other unit is kept over it.
     */
    private boolean unitIsFromBuildingName;

    /** The floor the address gives, or "". The first one written is kept. */
    private String floor = "";

    /** The buildings the address gives, as written ("BUILDING 7", "TOWER B"). */
    private final List<String> buildings = new ArrayList<>();

    /** The parts between commas that give a street with its number, before the floors and buildings are taken off. */
    private List<List<TokenInfo>> numberedStreets = List.of();

    /** The departments the address gives ("DEPT 5"). They are names, and come after every other name. */
    private final List<String> departments = new ArrayList<>();

    /** Where the first part that gives a floor or a building starts in the text. */
    private int firstPlaceAt = Integer.MAX_VALUE;

    /**
     * Where the last floor or building taken off the city line stood, or -1. The city comes after it: {@code COMMERCE
     * COURT WEST, 47TH FLOOR, TORONTO ON}.
     */
    private int lastPlaceAt = -1;

    /** The street numbers that a floor or building stood in front of: {@code 123} in {@code 2ND FLOOR 123 KING ST}. */
    private final Set<TokenInfo> numbersAfterPlace = new HashSet<>();

    /** The first tokens of the lines that a floor was taken off; see {@link #chooseStreetLine}. */
    private final Set<TokenInfo> startsOfLinesWithFloor = new HashSet<>();

    /** True for an address in Quebec; set when a line starts with {@code TOUR}. */
    private boolean inQuebec;

    /** True for an address in Saskatchewan or Manitoba, where {@code RM 123} is a rural municipality. */
    private boolean inProvinceWithRuralMunicipalities;

    /** The units written after a name on its line, in the order of the lines; see {@link #setUnitsAfterNamesAside}. */
    private final List<UnitsAfterName> unitsAfterNames = new ArrayList<>();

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
    /**
     * True while the care-of in the builder is a name that has a street-type word ({@code TOWN CENTRE}); see
     * {@link #keepAsName}.
     */
    private boolean careOfHasStreetTypeWord;

    /** The line that gives the street number when the line chosen as the street gives none; null otherwise. */
    private List<TokenInfo> numberLine;

    /** On a line with commas, the part that is the street without a number; see {@link #streetWithoutNumber}. */
    private List<TokenInfo> streetPart;

    /** The line chosen as the street; see {@link #chooseStreetLine}. Null when no line gives a street number. */
    private List<TokenInfo> streetLine;

    /** The first line of an address of several lines. */
    private List<TokenInfo> firstLine;

    /** The lines before the region line but company names; empty for an address written on one line. */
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
        int linesWritten = parsedLines.size();
        parsedLines = joinFloorEndings(splitJoinedTypes(markUnitWords(parsedLines)));
        String province = provinceOf(parsedLines);
        inQuebec = province.equals("QC");
        inProvinceWithRuralMunicipalities = Set.of("SK", "MB").contains(province);
        parsedLines = joinRegionLines(parsedLines);
        int linesJoined = parsedLines.size();
        List<LineTokens> withoutPlaces = takeFloorsAndBuildings(parsedLines);
        boolean placesTaken = withoutPlaces != parsedLines;
        parsedLines = setUnitsAfterNamesAside(withoutPlaces);
        List<LineTokens> split =
                splitAtCommas(parsedLines.get(parsedLines.size() - 1), parsedLines.subList(0, parsedLines.size() - 1));
        if (split != null) {
            // "JOHN SMITH, 123 MAIN ST, TORONTO ON" is read like the same address on several lines
            parsedLines = new ArrayList<>(parsedLines.subList(0, parsedLines.size() - 1));
            parsedLines.addAll(split);
        } else if ((linesWritten > 1 && linesJoined == 1) || (placesTaken && holdsOnlyRegion(parsedLines))) {
            commaSplit = true; // "CALGARY" above "AB T6L 3B7": the city line is all there is
        } else if (parsedLines.size() == 1) {
            List<LineTokens> splitLines = tryCommaSplit(parsedLines.get(0));
            if (splitLines != null) {
                parsedLines = splitLines;
                commaSplit = true;
                logger.debug("Comma-split produced {} lines", parsedLines.size());
            }
        }

        if (!commaSplit && parsedLines.size() > 1) {
            List<LineTokens> expanded = new ArrayList<>();
            for (LineTokens line : parsedLines.subList(0, parsedLines.size() - 1)) {
                List<LineTokens> parts = splitNameFromDelivery(line);
                if (parts == null) expanded.add(line);
                else expanded.addAll(parts);
            }
            expanded.add(parsedLines.get(parsedLines.size() - 1));
            parsedLines = expanded;
        }
        parsedLines = returnUnitsToJoinedStreets(joinNumberToStreetBelow(parsedLines));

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
            for (LineTokens line : parsedLines.subList(0, regionLineIndex)) {
                if (!line.tokens.isEmpty()) readLine(line, deliveryRole(line.tokens));
            }
        } else {
            // ---- Phase 1: The region is the last line; joinRegionLines made it one line ----
            int regionLineIndex = parsedLines.size() - 1;
            interpretRegionLine(parsedLines.get(regionLineIndex));
            noteLinesBeforeRegion(parsedLines, regionLineIndex);

            // ---- Phase 2: Give every line its role, then read the lines in order ----
            List<LineTokens> linesToRead = parsedLines.subList(0, regionLineIndex);
            List<LineRole> roles = assignRoles(linesToRead);
            for (int i = 0; i < linesToRead.size(); i++) {
                logger.debug("Line {} is {}: '{}'", i, roles.get(i), linesToRead.get(i).text);
                readLine(linesToRead.get(i), roles.get(i));
            }
        }

        readUnitsAfterNames();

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

    // ---- French words that are unit words only when a unit follows ----

    /**
     * Marks the words of {@link #UNIT_WORDS_BEFORE_A_UNIT} that are unit words where they stand. From here on every
     * rule for unit words applies to them, and to no other use of the same word.
     */
    private List<LineTokens> markUnitWords(List<LineTokens> lines) {
        List<LineTokens> marked = new ArrayList<>();
        List<List<TokenInfo>> parts = new ArrayList<>();
        for (LineTokens line : lines) {
            List<TokenInfo> tokens = splitJoinedUnitWords(line.tokens);
            for (int i = 0; i < tokens.size(); i++) {
                if (isUnitWordBeforeUnit(tokens, i)) tokens.set(i, tokens.get(i).asUnitWord(true));
                if (startsDepartmentName(tokens, i)) tokens.set(i, tokens.get(i).asUnitWord(false));
            }
            marked.add(new LineTokens(tokens, line.text));
            parts.addAll(partsBetweenCommas(tokens));
        }
        for (int i = 0; i < parts.size(); i++) {
            // The part is a view of its line, so this changes the line
            if (isNameWithUnitWord(parts, i))
                parts.get(i).set(0, parts.get(i).get(0).asUnitWord(false));
        }
        return marked;
    }

    /** True for {@code DEPT OF BIOLOGY} at the start of a line or after a comma, and not for {@code DEPT 5}. */
    private static boolean startsDepartmentName(List<TokenInfo> tokens, int i) {
        boolean startsPart = i == 0 || tokens.get(i - 1).type == CanadianAddressParser.COMMA;
        return startsPart
                && isDepartmentWord(tokens.get(i).text)
                && i + 1 < tokens.size()
                && isOrdinaryWord(tokens.get(i + 1));
    }

    /** Takes {@code LOCAL12} apart, so that it is read by the same rules as {@code LOCAL 12}. */
    private static List<TokenInfo> splitJoinedUnitWords(List<TokenInfo> tokens) {
        List<TokenInfo> result = new ArrayList<>();
        for (TokenInfo t : tokens) {
            Matcher joined = UNIT_WORD_JOINED_TO_NUMBER.matcher(t.text);
            if (!joined.matches()) {
                result.add(t);
                continue;
            }
            String number = joined.group(2);
            int type = number.matches("\\d+") ? CanadianAddressParser.NUMBER : CanadianAddressParser.ALPHANUMERIC;
            int numberStart = t.startIndex + joined.start(2);
            result.add(new TokenInfo(CanadianAddressParser.WORD, joined.group(1), t.startIndex, numberStart - 1));
            result.add(new TokenInfo(type, number, numberStart, t.stopIndex));
        }
        return result;
    }

    /** The parts of a line between its commas, as views of the line. */
    private static List<List<TokenInfo>> partsBetweenCommas(List<TokenInfo> tokens) {
        List<List<TokenInfo>> parts = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= tokens.size(); i++) {
            if (i < tokens.size() && tokens.get(i).type != CanadianAddressParser.COMMA) continue;
            if (i > start) parts.add(tokens.subList(start, i));
            start = i + 1;
        }
        return parts;
    }

    /**
     * True when the word at {@code i} is one of the {@link #UNIT_WORDS_BEFORE_A_UNIT} and a unit follows it: a number,
     * a code with a digit or one letter ({@code LOCAL 12}, {@code PIÈCE B-4}, {@code TOUR A}), or the side of a tower
     * ({@code TOUR EST}). Not when the word is part of a name:
     *
     * <ul>
     *   <li>after a French linking word or adjective: {@code CH DE LA TOUR N}, {@code RUE DU GRAND TOUR E};
     *   <li>after an ordinal that starts the building's name: {@code 9E TOUR EST};
     *   <li>when an ordinary word follows a building's number or the letter A: {@code ÉDIFICE 1234 MAPLE INC},
     *       {@code CHAMBRE A COUCHER};
     *   <li>at the start of a company's name: {@code ÉDIFICE 1234 (2020) INC}.
     * </ul>
     */
    private static boolean isUnitWordBeforeUnit(List<TokenInfo> tokens, int i) {
        String word = stripPeriod(tokens.get(i).text);
        if (!UNIT_WORDS_BEFORE_A_UNIT.contains(word) || i + 1 == tokens.size()) return false;
        TokenInfo unit = tokens.get(i + 1);
        String value = stripTrailingDots(unit.text);
        boolean letter = unit.type == CanadianAddressParser.WORD && value.length() == 1 && !value.equals("À");
        if (!hasDigit(unit) && !letter && !isTowerSide(tokens, i)) return false;
        boolean building = FRENCH_BUILDING_WORDS.contains(word);
        if (i > 0) {
            String before = tokens.get(i - 1).text;
            String lastPart = before.substring(before.lastIndexOf('-') + 1); // "CH DU LAC-LA SALLE N"
            if (FRENCH_LINKING_WORDS.contains(lastPart) || FRENCH_ADJECTIVES_BEFORE_TYPE.contains(before)) return false;
            boolean startsPart = i == 1 || tokens.get(i - 2).type == CanadianAddressParser.COMMA;
            if (building && startsPart && FRENCH_ORDINAL.matcher(before).matches()) return false;
        }
        if ((building || value.equals("A")) && i + 2 < tokens.size() && isWordOfName(tokens.get(i + 2))) return false;
        return !isCompanyNameFrom(tokens, i);
    }

    /** True when the part between commas that starts at {@code i} ends with a company ending. */
    private static boolean isCompanyNameFrom(List<TokenInfo> tokens, int i) {
        if (i > 0 && tokens.get(i - 1).type != CanadianAddressParser.COMMA) return false;
        int end = i + 1;
        while (end < tokens.size() && tokens.get(end).type != CanadianAddressParser.COMMA) {
            end++;
        }
        return COMPANY_ENDINGS.contains(withoutPeriods(tokens.get(end - 1)));
    }

    /** True for an ordinary word that is not part of a box either: {@code GRILL}, not {@code CP} or {@code C.P.100}. */
    private static boolean isWordOfName(TokenInfo token) {
        return isOrdinaryWord(token) && !hasDigit(token) && !PO_BOX_KEYWORDS.contains(token.text);
    }

    /**
     * True when the part starts with one of the {@link #UNIT_WORDS_BEFORE_A_UNIT} and its number and is a name all the
     * same. Below the street, and before a street number, it is a unit. Above the street it is a name when other words
     * follow and no second number ({@code LOCAL 41 GRILL}, {@code PIECE 2 PEACE}).
     *
     * <p>A union writes its local like a room, so {@code LOCAL 12} alone takes a sign: a union's word above it
     * ({@code UNIFOR} / {@code LOCAL 12}), or an address with no street, where a room has nothing to be in.
     */
    private boolean isNameWithUnitWord(List<List<TokenInfo>> parts, int part) {
        List<TokenInfo> own = parts.get(part);
        String word = stripPeriod(own.get(0).text);
        if (!isUnitDesignator(own.get(0)) || !UNIT_WORDS_BEFORE_A_UNIT.contains(word)) return false;
        List<List<TokenInfo>> above = parts.subList(0, part);
        if (above.stream().anyMatch(p -> isNumberToken(p, 0))) return false;

        int end = 2;
        while (end < own.size() && areAdjacent(own.get(end - 1), own.get(end))) {
            end++; // "LOCAL 1-234"
        }
        List<TokenInfo> after = own.subList(end, own.size());
        boolean unit = hasStreetNumberAfterLeadingUnit(own) // "LOCAL 5-123 RUE PRINCIPALE"
                || readsAsStreet(after) // "LOCAL 394 RUE PRINCIPALE"
                || after.stream().anyMatch(AddressComponentVisitor::hasDigit);
        if (unit) return false;
        if (after.stream().anyMatch(AddressComponentVisitor::isWordOfName)) return true;
        if (!word.equals("LOCAL")) return false;

        boolean union = above.stream().anyMatch(AddressComponentVisitor::holdsUnionWord);
        boolean streetBelow = parts.subList(part + 1, parts.size()).stream().anyMatch(p -> isNumberToken(p, 0));
        boolean noStreet = !streetBelow
                && (part == 0 || parts.stream().anyMatch(AddressComponentVisitor::isBoxRouteOrGeneralDelivery));
        return union || noStreet;
    }

    // ---- Floors and buildings ----

    /**
     * Joins an ordinal's ending to its number in front of a floor word ({@code 12 TH FLOOR}, {@code 2 IEME ETAGE}) and
     * drops a period or hyphen between the two ({@code 14E. FLOOR}), so that both read like {@code 12TH FLOOR}. The
     * misspelled {@code 2È ÉTAGE} is read as {@code 2E ÉTAGE}.
     */
    private static List<LineTokens> joinFloorEndings(List<LineTokens> lines) {
        return lines.stream()
                .map(line -> {
                    List<TokenInfo> tokens = withFloorEndingsJoined(line.tokens);
                    return tokens.equals(line.tokens) ? line : new LineTokens(tokens, buildTextOf(tokens));
                })
                .toList();
    }

    private static List<TokenInfo> withFloorEndingsJoined(List<TokenInfo> written) {
        List<TokenInfo> line = splitFloorFromNumber(written);
        List<TokenInfo> tokens = new ArrayList<>();
        for (int i = 0; i < line.size(); i++) {
            TokenInfo t = line.get(i);
            int ending = endOfApartOrdinal(line, i);
            if (ending > 0) {
                TokenInfo last = line.get(ending - 1);
                t = new TokenInfo(
                        CanadianAddressParser.ALPHANUMERIC,
                        t.text + withoutPeriods(last),
                        t.startIndex,
                        last.stopIndex);
                i = ending - 1;
            }
            tokens.add(t);
            int next = i + 1;
            while (next < line.size() && isPunctuation(line.get(next))) {
                next++;
            }
            if (next == line.size() || !isFloorWord(line.get(next))) continue;
            if (t.text.matches("\\d+È")) {
                t = new TokenInfo(t.type, t.text.replace('È', 'E'), t.startIndex, t.stopIndex);
                tokens.set(tokens.size() - 1, t);
            }
            if (ORDINAL.matcher(t.text).matches()) i = next - 1;
        }
        return tokens;
    }

    /** Takes {@code 6TH FLOOR-20} and {@code 6TH FLOOR- 20} apart, where the 20 is the street number. */
    private static List<TokenInfo> splitFloorFromNumber(List<TokenInfo> line) {
        List<TokenInfo> tokens = new ArrayList<>();
        for (int i = 0; i < line.size(); i++) {
            TokenInfo t = line.get(i);
            Matcher joined = FLOOR_JOINED_TO_NUMBER.matcher(t.text);
            if (!joined.matches() || !isNumberToken(line, i - 1)) {
                tokens.add(t);
                continue;
            }
            String number = t.text.substring(joined.end(1) + 1);
            int hyphen = t.startIndex + joined.end(1);
            int type = number.matches("\\d+") ? CanadianAddressParser.NUMBER : CanadianAddressParser.ALPHANUMERIC;
            tokens.add(new TokenInfo(CanadianAddressParser.WORD, joined.group(1), t.startIndex, hyphen - 1));
            tokens.add(new TokenInfo(CanadianAddressParser.HYPHEN, "-", hyphen, hyphen));
            if (!number.isEmpty()) tokens.add(new TokenInfo(type, number, hyphen + 1, t.stopIndex));
        }
        return tokens;
    }

    /**
     * Where {@code 12 TH} ends when it is an ordinal in front of a floor word, or -1. {@code ST} and {@code RD} are
     * street types too: {@code 10123 21 ST FLOOR 2} is on 21 St. {@code E} may be East: {@code 100 CONCESSION 10 E
     * FLOOR 2}. A French ordinal may be the street's: {@code 100 RUE 17 IÈME ÉTAGE 2}.
     */
    private static int endOfApartOrdinal(List<TokenInfo> tokens, int i) {
        if (i + 2 >= tokens.size()
                || !ONE_OR_TWO_DIGITS.matcher(tokens.get(i).text).matches()) return -1;
        String ending = withoutPeriods(tokens.get(i + 1));
        if (hasDigit(tokens.get(i + 1))
                || (i > 0 && isUnitDesignator(tokens.get(i - 1))) // "ROOM 42 E FLOOR"
                || !isFloorWord(tokens.get(i + 2))
                || !ORDINAL.matcher(tokens.get(i).text + ending).matches()) return -1;
        boolean startsPart = i == 0 || tokens.get(i - 1).type == CanadianAddressParser.COMMA;
        if (startsPart || !isNumberToken(tokens, i + 3)) return i + 2;
        boolean frenchStreet = isFrenchStreetType(withoutPeriods(tokens.get(i - 1)))
                && FRENCH_ORDINAL.matcher(tokens.get(i).text + ending).matches();
        return frenchStreet || Set.of("ST", "RD", "E").contains(ending) ? -1 : i + 2;
    }

    private static boolean isFloorWord(TokenInfo token) {
        return FLOOR_WORDS.contains(withoutPeriods(token));
    }

    /**
     * What is left of a part between commas once its floors and buildings are taken off it.
     *
     * @param rest the tokens left, none when the part held nothing else
     * @param numberLeft true when a number with no unit word is all that is left: {@code 528 5TH FLOOR}
     * @param buildingPair true when the rest is the second number of {@code BUILDING 7-201}
     * @param placeAtEnd true when a floor or a building was the last thing in the part
     */
    private record PartLeft(List<TokenInfo> rest, boolean numberLeft, boolean buildingPair, boolean placeAtEnd) {
        PartLeft(List<TokenInfo> rest) {
            this(rest, false, false, rest.isEmpty());
        }
    }

    /**
     * Takes the floors and the buildings off the lines and keeps them, so that the rest is read as if they had not been
     * written: {@code 5-123 MAIN ST} with {@code TOWER B} is unit 5 at 123. A line that held nothing else is left out.
     * The city line is not touched. Returns the same list when the address gives no floor and no building.
     *
     * <p>{@code DEPT 5} is taken off too and is a name. The rules are in docs/floors-and-buildings.md.
     */
    private List<LineTokens> takeFloorsAndBuildings(List<LineTokens> lines) {
        if (!hasPlaceWord(lines)) return lines;
        List<List<PartLeft>> left = new ArrayList<>();
        numberedStreets = lines.stream()
                .flatMap(line -> partsBetweenCommas(line.tokens).stream())
                .filter(this::givesNumberAndMore)
                .toList();

        boolean taken = false;
        for (int i = 0; i < lines.size(); i++) {
            List<List<TokenInfo>> parts = partsBetweenCommas(lines.get(i).tokens);
            int end = i < lines.size() - 1 ? parts.size() : Math.max(0, regionStart(parts));
            List<PartLeft> partsLeft = new ArrayList<>();
            String floorBefore = floor;

            for (int p = 0; p < end; p++) {
                List<TokenInfo> part = parts.get(p);
                boolean twoFloors = (p + 1 < end && isTwoFloors(part, parts.get(p + 1)))
                        || (p > 0 && isTwoFloors(parts.get(p - 1), part));
                List<TokenInfo> before = p > 0 ? parts.get(p - 1) : i > 0 ? lines.get(i - 1).tokens : List.of();
                PartLeft after = twoFloors ? new PartLeft(part) : takeFromPart(part, isOnlyStreetNumber(before));
                if (after.rest != part) {
                    taken = true;
                    firstPlaceAt = Math.min(firstPlaceAt, part.get(0).startIndex);
                    if (i == lines.size() - 1) lastPlaceAt = part.get(part.size() - 1).startIndex;
                }
                partsLeft.add(after);
            }
            for (int p = 0; p + 1 < partsLeft.size(); p++) {
                if (partsLeft.get(p + 1).rest.isEmpty()) partsLeft.set(p, takeFloorInFront(partsLeft.get(p)));
            }
            left.add(partsLeft);
            if (!floor.equals(floorBefore)) {
                startsOfLinesWithFloor.add(lines.get(i).tokens.get(0));
            }
        }
        if (!taken) return lines;

        List<LineTokens> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {

            List<TokenInfo> tokens = new ArrayList<>();
            List<TokenInfo> unitLine = new ArrayList<>(); // the 1900 of "LARKSPUR CENTRE, EAST TOWER, 1900"
            for (int p = 0; p < left.get(i).size(); p++) {
                List<TokenInfo> rest = left.get(i).get(p).rest;
                if (p > 0) rest = withoutHyphenInFront(rest);
                if (rest.isEmpty()) continue;
                boolean unit = isUnitWithoutWord(left, i, p);
                if (i < lines.size() - 1 && !tokens.isEmpty() && followsStreetAndPlace(left.get(i), p)) {
                    result.add(new LineTokens(tokens, buildText(tokens)));
                    tokens = new ArrayList<>();
                }
                List<TokenInfo> line = unit && i < lines.size() - 1 ? unitLine : tokens;
                if (!line.isEmpty()) line.add(commaBefore(rest.get(0)));
                if (unit) line.add(unitWordBefore(rest.get(0)));
                line.addAll(rest);
            }
            int box = boxAfterUnits(tokens);
            if (box > 0) {
                List<TokenInfo> units = withoutPunctuationAtEnd(tokens.subList(0, box));
                result.add(new LineTokens(units, buildText(units)));
                tokens = new ArrayList<>(withoutApartPO(tokens.subList(box, tokens.size())));
            }
            if (i == lines.size() - 1) {
                List<List<TokenInfo>> parts = partsBetweenCommas(lines.get(i).tokens);
                List<List<TokenInfo>> region = parts.subList(left.get(i).size(), parts.size());
                if (!tokens.isEmpty()) tokens.add(commaBefore(region.get(0).get(0)));
                int regionAt = lines.get(i).tokens.indexOf(region.get(0).get(0));
                tokens.addAll(lines.get(i)
                        .tokens
                        .subList(regionAt, lines.get(i).tokens.size()));
            }
            if (!tokens.isEmpty()) result.add(new LineTokens(tokens, buildText(tokens)));
            if (!unitLine.isEmpty()) result.add(new LineTokens(unitLine, buildText(unitLine)));
        }
        return result;
    }

    /**
     * Takes the floor off {@code 10TH FLOOR LARKSPUR HALL} when a building follows it ({@code WEST TOWER}). Without
     * one, {@code 13TH FLOOR CANNABIS} is a name.
     */
    private PartLeft takeFloorInFront(PartLeft part) {
        if (!startsWithOrdinalFloor(part.rest)) return part;
        keepFloor(part.rest.get(0).text);
        return new PartLeft(withoutHyphenInFront(part.rest.subList(2, part.rest.size())));
    }

    /** True for {@code BOX 100} in {@code 100 KING ST W, 5TH FLOOR, BOX 100}, but not for a direction. */
    private boolean followsStreetAndPlace(List<PartLeft> parts, int part) {
        List<TokenInfo> own = parts.get(part).rest;
        if (own.size() > 1 && isUnitDesignator(own.get(0))) return false;
        if (own.size() == 1 && DIRECTIONS.contains(withoutPeriods(own.get(0)))) return false;
        int before = part - 1;
        while (parts.get(before).rest.isEmpty()) {
            before--;
        }
        PartLeft street = parts.get(before);
        return (street.placeAtEnd || before < part - 1) && givesNumberAndMore(street.rest);
    }

    /** True for {@code 3RD, 4TH FLOOR}, which is left as it is written. */
    private static boolean isTwoFloors(List<TokenInfo> part, List<TokenInfo> next) {
        return part.size() == 1 && startsWithOrdinal(part) && startsWithOrdinalFloor(next);
    }

    /** Where the box starts in {@code SUITE 700, PO BOX 100}, or -1 when the line is not units and then a box. */
    private int boxAfterUnits(List<TokenInfo> tokens) {
        for (int box = 2; box < tokens.size(); box++) {
            List<TokenInfo> units = withoutPunctuationAtEnd(tokens.subList(0, box));
            List<TokenInfo> after = withoutApartPO(tokens.subList(box, tokens.size()));
            if (isPostalBoxLine(after) && isClearlyDeliveryLine(after) && unitOnlyLine(units) != null) return box;
        }
        return -1;
    }

    /** {@code 400 KING ST} from {@code 9TH FLOOR, - 400 KING ST}. */
    private static List<TokenInfo> withoutHyphenInFront(List<TokenInfo> tokens) {
        return tokens.stream()
                .dropWhile(t -> t.type == CanadianAddressParser.HYPHEN)
                .toList();
    }

    private static TokenInfo commaBefore(TokenInfo token) {
        return new TokenInfo(CanadianAddressParser.COMMA, ",", token.startIndex - 1, token.startIndex - 1);
    }

    private static TokenInfo unitWordBefore(TokenInfo token) {
        return new TokenInfo(CanadianAddressParser.WORD, "UNIT", token.startIndex - 2, token.startIndex - 2);
    }

    /**
     * True when the number left in a part is a unit that has no unit word: {@code SOUTH TOWER, #2350} and {@code 528
     * 5TH FLOOR} beside {@code 100 KING ST W}. With no such street it is the street number, as in {@code 123 2ND FLOOR}
     * above {@code MAIN ST}. The 201 of {@code BUILDING 7-201} is the unit unless the street below it needs a number.
     */
    private boolean isUnitWithoutWord(List<List<PartLeft>> left, int line, int part) {
        PartLeft own = left.get(line).get(part);
        List<PartLeft> ofLine = left.get(line);
        PartLeft before = part > 0 ? ofLine.get(part - 1) : own;
        boolean besidePlace = before.rest.isEmpty()
                || (before.placeAtEnd && givesNumberAndMore(before.rest)) // "100 KING ST W TOWER B, #501"
                || (part + 1 < ofLine.size() && ofLine.get(part + 1).rest.isEmpty());
        boolean pairAlone = own.rest.size() == 3 && isNumberHyphenNumber(own.rest, 0); // "9TH FLOOR, 9-050"
        boolean numberAlone = pairAlone
                || (own.rest.size() == 1 && (isStreetNumberToken(own.rest, 0) || startsWithOrdinal(own.rest)));
        if (!own.buildingPair && !own.numberLeft && !(numberAlone && besidePlace)) return false;
        // "100, 9TH FLOOR, KING ST W" above "1 MAPLE PLACE"
        boolean streetFollows = numberAlone
                && !own.numberLeft
                && part + 2 < ofLine.size()
                && ofLine.get(part + 1).rest.isEmpty()
                && !isNumberToken(ofLine.get(part + 2).rest, 0)
                && readsAsStreet(ofLine.get(part + 2).rest);
        if (streetFollows) return false;

        boolean numberedStreet = left.stream()
                .flatMap(List::stream)
                .filter(other -> !other.rest.isEmpty())
                .anyMatch(other -> givesNumberAndMore(other.rest)
                        && !isNumberedStreetAlone(other.rest)); // "8661 2ND FLOOR, 201 STREET"
        // "450, RUE PRINCIPALE"
        numberedStreet |= left.stream()
                .anyMatch(parts -> IntStream.range(1, parts.size())
                        .anyMatch(i -> parts.get(i - 1) != own && isOnlyStreetNumber(parts.get(i - 1).rest)));
        if (numberedStreet) return true;
        if (!own.buildingPair) return false;
        List<TokenInfo> below = Stream.concat(
                        ofLine.subList(part + 1, ofLine.size()).stream(),
                        left.subList(line + 1, left.size()).stream().flatMap(List::stream))
                .map(PartLeft::rest)
                .filter(rest -> !rest.isEmpty())
                .findFirst()
                .orElse(List.of());
        return !readsAsStreet(below);
    }

    /** True when the floors and buildings taken off left only the city line, or a line that holds only the city. */
    private boolean holdsOnlyRegion(List<LineTokens> lines) {
        return lines.size() == 1 && regionStart(partsBetweenCommas(lines.get(0).tokens)) == 0;
    }

    /**
     * True when a word of the lines can be part of a floor, a building or a department: {@code TOWER}, {@code FLR2},
     * {@code BASEMENT}. Most addresses have none, and then there is nothing to take off.
     */
    private static boolean hasPlaceWord(List<LineTokens> lines) {
        for (LineTokens line : lines) {
            for (TokenInfo t : line.tokens) {
                if (t.type != CanadianAddressParser.WORD) continue;
                String word = withoutAccents(withoutPeriods(t));
                if (PLACE_WORDS.contains(word.substring(0, lettersInFront(word)))) return true;
            }
        }
        return false;
    }

    /**
     * Takes the floors and buildings off one part between commas. They stand on their own ({@code TOWER B 12TH FLOOR}),
     * in front of the street number or a box ({@code TOWER B 100 KING ST W}), or after them ({@code 100 KING ST W TOWER
     * B}). A floor in words and a building's name count only when they are the whole part, or follow its unit
     * ({@code RM 204 SCIENCE BLDG}).
     *
     * @param afterNumber true right after a street number, where words are the street and not a name: {@code 123, RUE
     *     LARKSPUR TOWER PORTE 12}
     * @return the part itself when it gives none
     */
    private PartLeft takeFromPart(List<TokenInfo> part, boolean afterNumber) {
        List<TokenInfo> tokens = withoutPlacesInParentheses(part);
        PartLeft whole = takeWholePart(tokens);
        if (whole != null) return whole;

        int number = streetNumberAfterFrenchBuilding(tokens);
        if (number > 0 && isNamedFrenchBuilding(tokens.subList(0, number))) {
            keepBuilding(tokens.subList(0, number));
            tokens = tokens.subList(number, tokens.size());
        }
        tokens = takeInFront(tokens);
        tokens = takeAfterStreet(tokens);
        // "123 MAIN ST TOWER SUITE 900" is a street, also beside another one
        if (!afterNumber && !isNumberToken(tokens, 0)) {
            PartLeft afterName = takeAfterName(tokens);
            if (afterName != null) return afterName;
        }
        boolean numberLeft = tokens != part && isOnlyStreetNumber(tokens);
        boolean placeAtEnd = tokens.get(tokens.size() - 1) != part.get(part.size() - 1);
        return new PartLeft(tokens, numberLeft, false, placeAtEnd);
    }

    /** A part that holds only floors, buildings and units, or null. */
    private PartLeft takeWholePart(List<TokenInfo> part) {
        if (part.isEmpty()) return new PartLeft(part);
        String floorWord = floorInWords(part);
        if (floorWord != null) {
            keepFloor(floorWord);
            return new PartLeft(List.of());
        }
        List<UnitPart> units = unitOnlyLine(part);
        if (units != null) {
            if (!holdsPlace(units)) return new PartLeft(part);
            List<TokenInfo> rest = takePlaces(part, units);
            boolean pair = units.stream().anyMatch(unit -> isBuildingAndUnit(part, unit));
            return new PartLeft(rest, false, pair, rest.isEmpty());
        }
        int name = buildingNameStart(part);
        if (name >= 0) {
            int unitsEnd = name > 0 && part.get(name - 1).type == CanadianAddressParser.HYPHEN ? name - 1 : name;
            List<UnitPart> before = unitsEnd == 0 ? List.of() : unitOnlyLine(part.subList(0, unitsEnd));
            List<TokenInfo> rest = takePlaces(part, before);
            keepBuilding(part.subList(name, part.size()));
            return new PartLeft(rest);
        }
        // "528 5TH FLOOR", "5-12TH FLOOR"
        if (!isStreetNumberToken(part, 0) || part.size() < 3) return null;
        int next = part.get(1).type == CanadianAddressParser.HYPHEN ? 2 : 1;
        List<UnitPart> after = unitOnlyLine(part.subList(next, part.size()));
        if (after == null || !after.stream().allMatch(AddressComponentVisitor::isPlace)) return null;
        takePlaces(part.subList(next, part.size()), after);
        return new PartLeft(part.subList(0, 1), true, false, true);
    }

    /** Takes the floors and buildings off the front of a part when a street number or a box comes next. */
    private List<TokenInfo> takeInFront(List<TokenInfo> tokens) {

        for (int end = tokens.size() - 1; end > 1; end--) {
            int next = end;
            while (next < tokens.size() && isPunctuation(tokens.get(next))) {
                next++;
            }
            List<TokenInfo> after = tokens.subList(next, tokens.size());
            if (startsWithApartBox(tokens.subList(end - 1, tokens.size()))) continue;
            after = withoutApartPO(after);
            if (after.isEmpty() || isPunctuation(tokens.get(end - 1))) continue;
            boolean box = isBoxRouteOrGeneralDelivery(after) && isClearlyDeliveryLine(after);
            boolean delivery = box
                    || startsWithStreetNumberAndWord(after, 0)
                    || isOnlyStreetNumber(after)
                    || (after.size() > 1
                            && UNIT_JOINED_TO_NUMBER.matcher(after.get(0).text).matches());
            if (!delivery) continue;
            List<UnitPart> units = unitOnlyLine(tokens.subList(0, end));
            List<TokenInfo> rest = new ArrayList<>();
            if (box && buildingNameStart(tokens.subList(0, end)) >= 0) {
                // "MAPLE TOWER PO BOX 100", "26TH FLOOR MAPLE TOWER PO BOX 100"
                rest.addAll(takeWholePart(tokens.subList(0, end)).rest);
                rest.addAll(after);
                return rest;
            }
            if (units == null || !holdsPlace(units)) continue;
            if (!box && units.stream().anyMatch(unit -> isWordBeforeStreetNumber(tokens, unit))) continue;
            rest.addAll(takePlaces(tokens, units));
            if (rest.isEmpty()) numbersAfterPlace.add(after.get(0));
            rest.addAll(after);
            return rest;
        }
        return tokens;
    }

    /**
     * True for {@code FLR 10746} in {@code APT FLR 10746 99 AVE NW}, where {@code FLR} is the apartment and 10746 the
     * street number: no building has 100 floors. The same goes for {@code APT BLDG 10746 99 AVE NW}.
     */
    private static boolean isWordBeforeStreetNumber(List<TokenInfo> tokens, UnitPart unit) {
        boolean afterUnitWord = unit.start > 0 && isUnitDesignator(tokens.get(unit.start - 1));
        return afterUnitWord && unit.value.matches("\\d{3,}");
    }

    private static List<TokenInfo> withoutPunctuationAtEnd(List<TokenInfo> tokens) {
        int end = tokens.size();
        while (end > 0 && isPunctuation(tokens.get(end - 1))) {
            end--;
        }
        return tokens.subList(0, end);
    }

    /** {@code BOX 100} from {@code P O BOX 100}, which is not read as a box. */
    private static List<TokenInfo> withoutApartPO(List<TokenInfo> tokens) {
        return startsWithApartBox(tokens) ? tokens.subList(2, tokens.size()) : tokens;
    }

    /** True for {@code P O BOX 100} and for its second half, {@code O BOX 100}. */
    private static boolean startsWithApartBox(List<TokenInfo> tokens) {
        String words = tokens.stream()
                .limit(3)
                .map(AddressComponentVisitor::withoutPeriods)
                .collect(Collectors.joining(" "));
        return words.equals("P O BOX") || words.startsWith("O BOX");
    }

    /** Takes the floors and buildings off the end of a street or box line. */
    private List<TokenInfo> takeAfterStreet(List<TokenInfo> tokens) {
        int end = tokens.size();
        while (endsWithUnitAfterPlace(tokens.subList(0, end))) {
            end--;
        }
        List<TokenInfo> before = tokens.subList(0, end);
        List<TokenInfo> left = takeFromEnd(before);
        if (left == before) return tokens;
        List<TokenInfo> rest = new ArrayList<>(left);
        for (TokenInfo unit : tokens.subList(end, tokens.size())) {
            rest.add(unitWordBefore(unit));
            rest.add(unit);
        }
        return rest;
    }

    /** True for {@code 123 MAIN ST 3RD FLOOR 630} and {@code 123 MAIN ST TOWER B 630}. */
    private static boolean endsWithUnitAfterPlace(List<TokenInfo> tokens) {
        int last = tokens.size() - 1;
        return last > 3
                && isStreetNumberToken(tokens, last)
                && (ORDINAL.matcher(tokens.get(last - 2).text).matches()
                        || (isBuildingWord(tokens.get(last - 2).text) && !isUnitDesignator(tokens.get(last - 1))));
    }

    /**
     * Takes the floors and buildings that end a street or box line off it. Returns the list itself when there are none.
     */
    private List<TokenInfo> takeFromEnd(List<TokenInfo> tokens) {
        int street = afterStreetNumber(tokens);
        boolean numbered = street > 0; // "18TH FLOOR3" starts with an ordinal and is no street
        if (!numbered) {
            boolean unitWord = isUnitDesignator(tokens.get(0)); // "APT 394 QUEEN ST"
            numbered = unitWord || isBoxRouteOrGeneralDelivery(tokens);
            street = unitWord ? 2 : numbered ? 1 : 0;
        }
        int start = unitStartAfterStreet(tokens, street);
        if (start < 0 || (!numbered && !readsAsStreet(tokens.subList(0, start)))) return tokens;
        if (AND_WORDS.contains(tokens.get(start - 1).text)) return tokens; // "2 ET 3E ÉTAGE"

        List<TokenInfo> end = tokens.subList(start, tokens.size());
        List<UnitPart> units = unitOnlyLine(end);
        if (!holdsPlace(units)) return tokens;
        List<TokenInfo> unitsLeft = takePlaces(end, units);
        if (unitsLeft.size() == 1)
            unitsLeft = List.of(unitWordBefore(unitsLeft.get(0)), unitsLeft.get(0)); // "BLDG 7-201"
        while (isCommaOrHyphen(tokens.get(start - 1))) {
            start--;
        }
        List<TokenInfo> rest = new ArrayList<>(tokens.subList(0, start));
        rest.addAll(unitsLeft);
        return rest;
    }

    /**
     * Takes the floor or the building off a part that is a name and then units, as if a comma stood between the two:
     * {@code MAPLE PLAZA 2ND FLOOR}, {@code LARKSPUR TOWER - SUITE 900}, {@code LOWER LEVEL UNIT 5}. Null when the part
     * holds neither. A room stays after the name; see {@link #setUnitsAfterNamesAside}.
     */
    private PartLeft takeAfterName(List<TokenInfo> tokens) {
        for (int start = 1; start < tokens.size(); start++) {
            List<UnitPart> units = unitsAt(tokens, start);
            if (units == null) continue;
            List<TokenInfo> name = withoutPunctuationAtEnd(tokens.subList(0, start));
            if (name.isEmpty()) continue;
            String floorWord = floorInWords(name);
            if (floorWord != null) {
                keepFloor(floorWord);
            } else if (units.stream().allMatch(unit -> !isPlace(unit) || isFloor(unit)) && isNamedBuilding(name)) {
                keepBuilding(name);
            } else {
                continue;
            }
            return new PartLeft(takePlaces(tokens.subList(start, tokens.size()), units));
        }
        int start = unitsAfterNameStart(tokens);
        if (start < 0) return null;
        List<TokenInfo> end = tokens.subList(start, tokens.size());
        List<UnitPart> units = unitOnlyLine(end);
        // "HALL 5 TOWER B" is a name
        if (!holdsPlace(units) || units.stream().allMatch(unit -> isBuildingWord(unit.designator))) return null;
        List<TokenInfo> name = withoutPunctuationAtEnd(tokens.subList(0, start));
        List<TokenInfo> rest = new ArrayList<>(isCareOfWithoutName(name) ? List.of() : name);
        rest.addAll(takePlaces(end, units));
        return new PartLeft(rest);
    }

    private static boolean isFloor(UnitPart part) {
        return FLOOR_WORDS.contains(stripPeriod(part.designator.toUpperCase()));
    }

    /**
     * Drops {@code (2ND FLOOR)}, {@code (TOWER B)} and {@code (BASEMENT)} from a part and keeps what they give. After
     * words with no number, RDC is a name's initials: {@code RURAL DEVELOPMENT COUNCIL (RDC)}.
     */
    private List<TokenInfo> withoutPlacesInParentheses(List<TokenInfo> part) {
        for (int open = 0; open < part.size(); open++) {
            if (part.get(open).type != CanadianAddressParser.LPAREN) continue;
            int close = open + 1;
            while (close < part.size() && part.get(close).type != CanadianAddressParser.RPAREN) {
                close++;
            }
            if (close == part.size() || close == open + 1) return part;
            List<TokenInfo> inside = part.subList(open + 1, close);
            List<UnitPart> units = unitOnlyLine(inside);
            boolean places = units != null && units.stream().allMatch(AddressComponentVisitor::isPlace);
            List<TokenInfo> rest = new ArrayList<>(part.subList(0, open));
            rest.addAll(part.subList(close + 1, part.size()));
            boolean acronym = inside.get(0).text.equals("RDC")
                    && !rest.isEmpty()
                    && rest.stream().noneMatch(AddressComponentVisitor::hasDigit);
            boolean floorWord = !acronym && floorInWords(inside) != null;
            if (!places && !floorWord && !isNamedBuilding(inside)) continue;
            takeWholePart(inside);
            return rest;
        }
        return part;
    }

    /** True for a floor, a building or a department, none of which is a unit. */
    private static boolean isPlace(UnitPart part) {
        return isBuildingPartDesignator(part.designator);
    }

    private static boolean holdsPlace(List<UnitPart> parts) {
        return parts.stream().anyMatch(AddressComponentVisitor::isPlace);
    }

    /**
     * Keeps the floors and buildings among the units read from the tokens, and returns the tokens of the other units.
     * {@code BUILDING 7-201} leaves the 201.
     */
    private List<TokenInfo> takePlaces(List<TokenInfo> tokens, List<UnitPart> units) {
        List<TokenInfo> rest = new ArrayList<>();
        for (UnitPart unit : units) {
            List<TokenInfo> own = tokens.subList(unit.start, unit.end);
            if (!isPlace(unit)) {
                rest.addAll(own);
            } else if (isDepartmentWord(unit.designator)) {
                departments.add(asWritten(own));
            } else if (isBuildingAndUnit(tokens, unit)) {
                keepBuilding(own.subList(0, 2));
                if (units.size() > 1) rest.add(unitWordBefore(own.get(3)));
                rest.add(own.get(3));
            } else if (isBuildingWord(unit.designator)) {
                keepBuilding(own);
            } else {
                keepFloor(unit.value);
            }
        }
        return rest;
    }

    /** True for {@code BUILDING 7-201}: a building's number and a unit of three digits or more. */
    private static boolean isBuildingAndUnit(List<TokenInfo> tokens, UnitPart unit) {
        return unit.end - unit.start == 4
                && isBuildingWord(tokens.get(unit.start).text)
                && isNumberHyphenNumber(tokens, unit.start + 1)
                && tokens.get(unit.start + 3).text.length() > 2;
    }

    /** Keeps the first floor the address gives. */
    private void keepFloor(String text) {
        if (!floor.isEmpty()) return;
        Matcher ordinal = ORDINAL.matcher(text);
        floor = ordinal.matches() ? ordinal.group(1) : text;
    }

    /** Keeps a building as written: {@code TOWER B}, {@code BUILDING K-12}, {@code LARKSPUR CENTRE - TOWER B}. */
    private void keepBuilding(List<TokenInfo> tokens) {
        keepBuilding(stripTrailingDots(asWritten(tokens)));
    }

    /** The text of the tokens with the spaces it was written with, without commas and the like at its end. */
    private static String asWritten(List<TokenInfo> tokens) {
        int end = tokens.size();
        while (isPunctuation(tokens.get(end - 1))) {
            end--;
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0 && !areAdjacent(tokens.get(i - 1), tokens.get(i))) text.append(' ');
            text.append(tokens.get(i).text);
        }
        return text.toString();
    }

    private void keepBuilding(String text) {
        if (!buildings.contains(text)) buildings.add(text);
    }

    /**
     * Keeps a floor, building or department that was read as a unit from a line that holds more ({@code 2ND FLOOR
     * REAR}). False for any other unit.
     */
    private boolean keepPlace(String value, String designator) {
        if (designator == null || !isBuildingPartDesignator(designator)) return false;
        String firstWord = value.replaceFirst("^- ", "").split(" ")[0]; // the "B" of "TOWER B BUZZER 12"
        if (isBuildingWord(designator)) {
            keepBuilding(designator + " " + firstWord);
        } else if (isDepartmentWord(designator)) {
            departments.add(designator + " " + value);
        } else {
            keepFloor(firstWord);
        }
        return true;
    }

    /**
     * The floor that a whole part gives in words, or null: {@code 2} from {@code SECOND FLOOR} and {@code LEVEL 2},
     * {@code MAIN} from {@code MAIN FLOOR}, {@code BASEMENT} from {@code BASEMENT} alone.
     */
    private static String floorInWords(List<TokenInfo> part) {
        List<String> words = part.stream()
                .filter(t -> t.type != CanadianAddressParser.DOT)
                .map(AddressComponentVisitor::withoutPeriods)
                .toList();
        String text = String.join(" ", words);
        if (FLOOR_NAMES.contains(withoutAccents(text))) return text;
        if (words.size() != 2) return null;

        String first = withoutAccents(words.get(0));
        String second = withoutAccents(words.get(1));
        if (LEVEL_WORDS.contains(first)) {
            if (FLOOR_NAMES.contains(second)) return words.get(1); // "NIVEAU MEZZANINE"
            return second.matches("\\d{1,2}|[A-Z]\\d?") ? second : null;
        }
        if (!FLOOR_WORDS.contains(second) && !LEVEL_WORDS.contains(second)) return null;
        if (WORDS_BEFORE_FLOOR.contains(first) || FLOOR_NAMES.contains(first)) return words.get(0);
        int ordinal = Math.max(ENGLISH_ORDINALS.indexOf(first), FRENCH_ORDINALS.indexOf(first));
        return ordinal < 0 ? null : String.valueOf(ordinal + 1);
    }

    private static String withoutAccents(String text) {
        if (text.chars().allMatch(c -> c < 128)) return text;
        return ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
    }

    /**
     * Where a building's name starts in a part that holds nothing else but units in front of it, or -1: 0 for
     * {@code SCIENCE BLDG}, 2 for {@code RM 204 SCIENCE BLDG} and 3 for {@code RM 204 - SCIENCE BLDG}.
     */
    private int buildingNameStart(List<TokenInfo> part) {
        for (int start = part.size() - 2; start > 0; start--) {
            if (unitOnlyLine(part.subList(0, start)) == null) continue;
            int name = part.get(start).type == CanadianAddressParser.HYPHEN ? start + 1 : start;
            if (isNamedBuilding(part.subList(name, part.size()))) return name;
        }
        return isNamedBuilding(part) ? 0 : -1;
    }

    /**
     * True for a building known by a name: words that end in a building word ({@code LARKSPUR TOWER}), a French
     * building word and a name ({@code TOUR DES PINS}), or a name, a building word and a number, letter or side
     * ({@code LARKSPUR CENTRE TOWER B}). Not a person with a title, and not words with a company's ending in them.
     */
    private boolean isNamedBuilding(List<TokenInfo> tokens) {

        if (isNamedFrenchBuilding(tokens) || isNumberedBuildingBesideStreet(tokens)) return true;
        TokenInfo first = tokens.get(0);
        boolean canBeName = tokens.size() > 1
                && first.type == CanadianAddressParser.WORD
                && !hasDigit(first)
                && !TITLES.contains(first.text)
                && !ATTENTION_WORDS.contains(withoutPeriods(first))
                && !isCareOfLine(tokens)
                && !isClearlyDeliveryLine(tokens) // "BOX 100 LARKSPUR TOWER", but not "CP TOWER"
                && generalDeliveryIdentifierLength(tokens) == 0 // "GD LARKSPUR TOWER"
                && tokens.stream().noneMatch(t -> COMPANY_ENDINGS.contains(withoutPeriods(t)));
        if (!canBeName) return false;
        int last = tokens.size() - 1;
        if (isEnglishBuildingWord(tokens.get(last).text)) {
            return tokens.stream().noneMatch(t -> isUnitDesignator(t) && !isBuildingWord(t.text));
        }
        for (int word = 1; word < tokens.size() - 1; word++) {
            if (!isUnitDesignator(tokens.get(word))) continue;
            List<UnitPart> value = unitOnlyLine(tokens.subList(word, tokens.size()));
            List<TokenInfo> name = tokens.subList(0, word);
            return value != null
                    && value.size() == 1
                    && isBuildingWord(value.get(0).designator) // not "LARKIN BLDG ROOM 312"
                    && name.stream().noneMatch(AddressComponentVisitor::hasDigit)
                    && (!readsAsStreet(name) || isNumberedStreetBeside(name));
        }
        return false;
    }

    /**
     * True when another part of the address gives a street with its number. Words that read like a street can then be a
     * building's name: {@code LARKSPUR WHARF TOWER 1} beside {@code 100 KING ST W}, but not {@code 100, KING ST TOWER
     * 1}.
     */
    private boolean isNumberedStreetBeside(List<TokenInfo> name) {
        return numberedStreets.stream().anyMatch(part -> !part.contains(name.get(0)));
    }

    /**
     * True for {@code TOUR DES PINS} and {@code ÉDIFICE LAFONTAINE}. Outside Quebec, {@code TOUR} is mostly the English
     * word ({@code TOUR OPERATORS GUILD}), so there a French linking word must follow it.
     */
    private boolean isNamedFrenchBuilding(List<TokenInfo> tokens) {
        if (!isFrenchBuildingName(tokens)) return false;
        boolean french = inQuebec
                || !stripPeriod(tokens.get(0).text).equals("TOUR")
                || FRENCH_LINKING_WORDS.contains(tokens.get(1).text);
        return french && tokens.stream().noneMatch(t -> hasDigit(t) || COMPANY_ENDINGS.contains(withoutPeriods(t)));
    }

    /**
     * True for {@code 1900 MAPLE TOWER} when another part is certainly the street: {@code 100 KING ST W}. In {@code 500
     * NORTH TOWER} the number is a unit.
     */
    private boolean isNumberedBuildingBesideStreet(List<TokenInfo> tokens) {
        if (!isNumberedBuilding(tokens)) return false;
        List<TokenInfo> name = withoutHyphenInFront(tokens.subList(1, tokens.size()));
        return unitOnlyLine(name) == null
                && numberedStreets.stream()
                        .anyMatch(part -> !part.contains(tokens.get(0)) && readsAsStreet(part.subList(1, part.size())));
    }

    /** True for a line that starts with a number and ends like a building: {@code 1900 MAPLE TOWER}. */
    private static boolean isNumberedBuilding(List<TokenInfo> tokens) {
        return isNumberToken(tokens, 0) && endsWithOneOf(tokens, ENGLISH_BUILDING_WORDS);
    }

    // ---- Street types joined to their number ----

    /**
     * Takes a street type off the number it is written against, so that {@code 10123 99ST} is read by the same rules as
     * {@code 10123 99 ST}, and a floor word off its number ({@code 2ETAGE}). The two tokens keep their places in the
     * text, which {@link #wasJoined} looks at.
     */
    private List<LineTokens> splitJoinedTypes(List<LineTokens> lines) {
        List<LineTokens> result = new ArrayList<>();
        for (LineTokens line : lines) {
            List<TokenInfo> tokens = new ArrayList<>();
            for (int i = 0; i < line.tokens.size(); i++) {
                TokenInfo t = line.tokens.get(i);
                Matcher joined = NUMBER_JOINED_TO_FLOOR.matcher(t.text);
                boolean floor = joined.matches() && !isInUnitValue(line.tokens, i);
                if (!floor) joined = NUMBER_JOINED_TO_TYPE.matcher(t.text);
                if (!floor && (!joined.matches() || !isTypeJoinedToNumber(line, i, joined, lines))) {
                    tokens.add(t);
                    continue;
                }
                String number = joined.group(1);
                int type = number.matches("\\d+") ? CanadianAddressParser.NUMBER : CanadianAddressParser.ALPHANUMERIC;
                int typeStart = t.startIndex + number.length();
                tokens.add(new TokenInfo(type, number, t.startIndex, typeStart - 1));
                tokens.add(new TokenInfo(CanadianAddressParser.WORD, joined.group(2), typeStart, t.stopIndex));
            }
            result.add(new LineTokens(tokens, buildText(tokens)));
        }
        return result;
    }

    /** True in {@code APT 8FLR 123 MAIN ST} and {@code UNIT 10-2NDFLOOR}, where the unit is kept as it stands. */
    private static boolean isInUnitValue(List<TokenInfo> tokens, int i) {
        if (i > 0 && isUnitDesignator(tokens.get(i - 1))) return true;
        return i > 2 && tokens.get(i - 1).type == CanadianAddressParser.HYPHEN && isUnitDesignator(tokens.get(i - 3));
    }

    /**
     * True when the letters after the number at {@code i} are the street's type. The street must end there, but for a
     * direction and a unit: in {@code 21ST AVE}, {@code 21ST FLOOR} and {@code 99ST PIZZA} the word is whole. So it is
     * after an ordinary word ({@code CLUB 99AVE}).
     *
     * <p>{@code 21ST} can be 21 St or the ordinal. Alberta and the Northwest Territories write such streets with a
     * plain number. British Columbia does from 100 up and where the street has a direction such as NW, and other
     * provinces write the ordinal. See docs/street-words.md for the counts.
     */
    private boolean isTypeJoinedToNumber(LineTokens line, int i, Matcher joined, List<LineTokens> lines) {
        List<TokenInfo> tokens = line.tokens;
        // "A308-123 99ST": a unit joined to the street number is one word too
        if (i > 0 && isOrdinaryWord(tokens.get(i - 1)) && !hasDigit(tokens.get(i - 1))) return false;

        boolean quadrant = false;
        int end = i + 1;
        while (end < tokens.size()
                && (tokens.get(end).type == CanadianAddressParser.DOT
                        || tokens.get(end).type == CanadianAddressParser.HYPHEN
                        || DIRECTIONS.contains(withoutPeriods(tokens.get(end))))) {
            quadrant |= QUADRANTS.contains(withoutPeriods(tokens.get(end)));
            end++;
        }
        List<TokenInfo> after = tokens.subList(end, tokens.size()).stream()
                .takeWhile(t -> t.type != CanadianAddressParser.COMMA)
                .toList();
        String type = joined.group(2);
        if (!after.isEmpty()) {
            if (FLOOR_WORDS.contains(withoutPeriods(after.get(0)))) return false;
            if (unitOnlyLine(after) == null && startingUnit(after) == null) {
                // "1234AV DU PARC": in Quebec the name follows the type
                return AVENUE_WORDS.contains(type) && provinceOf(lines).equals("QC");
            }
        }

        String number = joined.group(1);
        boolean canBeOrdinal = type.equals("ST") && number.matches("(\\d*[^1])?1");
        if (!canBeOrdinal) return true;
        String province = provinceOf(lines);
        return PROVINCES_WITH_PLAIN_STREET_NUMBERS.contains(province)
                || (province.equals("BC") && (quadrant || number.length() > 2));
    }

    /** The province of an address whose lines are not joined yet; see {@link #provinceOfRegion}. */
    private static String provinceOf(List<LineTokens> lines) {
        AddressComponentVisitor region = new AddressComponentVisitor();
        List<LineTokens> joined = region.joinRegionLines(lines);
        region.interpretRegionLine(joined.get(joined.size() - 1));
        return region.provinceOfRegion();
    }

    /**
     * True for the second half of a word that {@link #splitJoinedTypes} or {@link #splitJoinedUnitWords} took apart. No
     * other word touches a number.
     */
    private static boolean wasJoined(List<TokenInfo> tokens, int i) {
        return i > 0
                && isNumberToken(tokens, i) != isNumberToken(tokens, i - 1)
                && (tokens.get(i).type == CanadianAddressParser.WORD
                        || tokens.get(i - 1).type == CanadianAddressParser.WORD)
                && areAdjacent(tokens.get(i - 1), tokens.get(i));
    }

    // ---- Units after a name ----

    /**
     * A name and the units after it on the same line.
     *
     * @param name the tokens of the name, {@code FIRST CANADIAN PLACE}
     * @param whole the name and the units as written, {@code FIRST CANADIAN PLACE, SUITE 900}
     * @param unitsStart where the units start in {@code whole}
     */
    private record UnitsAfterName(List<TokenInfo> name, List<TokenInfo> whole, int unitsStart) {
        List<TokenInfo> units() {
            return whole.subList(unitsStart, whole.size());
        }

        /** What stands after the name: the units and the comma or hyphen in front of them. */
        List<TokenInfo> afterName() {
            return whole.subList(name.size(), whole.size());
        }
    }

    /**
     * Takes the units off the lines that are a name and then units ({@code FIRST CANADIAN PLACE, SUITE 900}), so that
     * each line gets its role from the name alone. {@link #readUnitsAfterNames} reads the units once every line is
     * read. The rules are in docs/units-and-hyphen-pairs.md.
     */
    private List<LineTokens> setUnitsAfterNamesAside(List<LineTokens> lines) {
        List<LineTokens> result = new ArrayList<>();
        for (LineTokens line : lines.subList(0, lines.size() - 1)) {
            UnitsAfterName whole = unitsAfterName(line.tokens);
            List<UnitsAfterName> found = whole == null ? unitsInParts(partsBetweenCommas(line.tokens)) : List.of(whole);
            LineTokens names = without(line, found);
            // In "ACME WIDGETS, 123 MAIN ST SUITE 5" the unit is the street's. "JOHN SMITH SUITE 5, 123 MAIN ST" is
            // split at its comma once the unit is off the name.
            boolean apply = whole == null ? splitNameFromDelivery(names) != null : splitNameFromDelivery(line) == null;
            if (apply) unitsAfterNames.addAll(found);
            result.add(apply ? names : line);
        }
        LineTokens last = lines.get(lines.size() - 1);
        List<List<TokenInfo>> parts = partsBetweenCommas(last.tokens);
        List<UnitsAfterName> found = unitsInParts(parts.subList(0, Math.max(0, regionStart(parts))));
        for (UnitsAfterName units : found) {
            // The city comes after the unit: "123 MAIN ST, FIRST CANADIAN PLACE SUITE 900, TORONTO ON"
            lastPlaceAt = Math.max(lastPlaceAt, units.whole.get(units.whole.size() - 1).startIndex);
        }
        unitsAfterNames.addAll(found);
        result.add(without(last, found));
        return result;
    }

    private List<UnitsAfterName> unitsInParts(List<List<TokenInfo>> parts) {
        return parts.stream().map(this::unitsAfterName).filter(Objects::nonNull).toList();
    }

    private LineTokens without(LineTokens line, List<UnitsAfterName> found) {
        Set<TokenInfo> units = new HashSet<>();
        found.forEach(u -> units.addAll(u.afterName()));
        List<TokenInfo> tokens =
                line.tokens.stream().filter(t -> !units.contains(t)).toList();
        return new LineTokens(tokens, buildText(tokens));
    }

    /** The name and the units of a line or part that holds nothing else, or null. */
    private UnitsAfterName unitsAfterName(List<TokenInfo> tokens) {
        int start = unitsAfterNameStart(tokens);
        if (start < 0 || holdsPlace(unitsAt(tokens, start))) return null;
        return new UnitsAfterName(withoutPunctuationAtEnd(tokens.subList(0, start)), tokens, start);
    }

    /**
     * Where the units start in a line that is a name and then units, or -1: 3 for {@code FIRST CANADIAN PLACE SUITE
     * 900}. A name that starts with a number is left to {@link #withoutUnitAtEnd}.
     */
    private int unitsAfterNameStart(List<TokenInfo> tokens) {
        boolean careOf = isCareOfLine(tokens);
        // "OFFICE DEPOT UNIT 4", but not "APT PHA 2ND FLOOR" or "BUREAU PH5"
        boolean startsLikeUnit = isUnitDesignator(tokens.get(0));
        boolean canBeName = careOf
                || (startsLikeUnit
                        ? NAME_ENDING_UNIT_WORDS.contains(tokens.get(0).text)
                                && startingUnit(tokens) == null
                                && tokens.size() > 1
                                && isOrdinaryWord(tokens.get(1))
                        : canBeNameLine(tokens));
        if (!canBeName) return -1;
        for (int start = careOf ? 3 : 1; start < tokens.size(); start++) {
            List<UnitPart> units = unitsAt(tokens, start);
            if (units == null) continue;
            List<TokenInfo> name = withoutPunctuationAtEnd(tokens.subList(0, start));
            // "- SUITE 5" holds no name
            if (name.stream().noneMatch(t -> t.type == CanadianAddressParser.WORD)) return -1;
            TokenInfo before = tokens.get(start - 1);
            if (units.stream().noneMatch(unit -> isPartOfName(unit, name, before))) return start;
        }
        return -1;
    }

    /**
     * The units from {@code start} to the end of the line, or null when something else stands there. A word for a
     * floor, a building or an office with no value of its own is the end of the name: {@code MAPLE LAW OFFICE UNIT 5}.
     * A floor with a number on both sides is not read: {@code LARKSPUR TOWER 9TH FLOOR 2040}.
     */
    private static List<UnitPart> unitsAt(List<TokenInfo> tokens, int start) {
        int end = tokens.size();
        String word = stripPeriod(tokens.get(start).text);
        boolean endsName = NAME_ENDING_UNIT_WORDS.contains(word) || isBuildingPartDesignator(word);
        if (endsName && start + 1 < end && unitStarts(tokens, start + 1)[start + 1]) return null;
        for (int i = start; i < end - 1; i++) {
            if (FLOOR_WORDS.contains(stripPeriod(tokens.get(i).text))
                    && ORDINAL.matcher(tokens.get(i - 1).text).matches()
                    && hasDigit(tokens.get(i + 1))) return null;
        }
        List<UnitPart> units = unitOnlyLine(tokens.subList(start, end));
        // "LARKSPUR HOUSE APARTMENT BUILDING" is a name
        return units == null || units.stream().anyMatch(unit -> isBuildingWord(unit.value)) ? null : units;
    }

    /**
     * True when what reads like a unit after a name is part of it: a union's local ({@code UNIFOR LOCAL 12}), a rural
     * municipality ({@code RM 123} in Saskatchewan and Manitoba), a degree ({@code JANE ROY PH D}), {@code HEAD OFFICE
     * 12}, {@code DEPT 5}, and what follows a floor in words ({@code GRD FL W}, {@code GROUND FLOOR 1A}). After a
     * building's or a place's name the first three are units.
     */
    private boolean isPartOfName(UnitPart unit, List<TokenInfo> name, TokenInfo before) {
        String word = stripPeriod(unit.designator.toUpperCase());
        String lastWord = withoutPeriods(name.get(name.size() - 1));
        if (isDepartmentWord(word) || FRENCH_LINKING_WORDS.contains(lastWord) || AND_WORDS.contains(lastWord))
            return true;
        if (isFloor(unit)) {
            return DIRECTIONS.contains(unit.value) || WORDS_BEFORE_FLOOR.contains(lastWord);
        }
        if (word.equals("OFFICE")) return WORDS_BEFORE_OFFICE.contains(lastWord);
        boolean mayBeName =
                (word.equals("LOCAL") && (before.type != CanadianAddressParser.COMMA || holdsUnionWord(name)))
                        || (word.equals("RM") && inProvinceWithRuralMunicipalities)
                        || (word.equals("PH") && unit.value.equals("D"));
        return mayBeName && !isPlaceName(name);
    }

    /**
     * True for the name of a building or a place: {@code MAPLE CENTRE}, {@code LARKSPUR TOWER}, {@code PAVILLON MAPLE}.
     */
    private static boolean isPlaceName(List<TokenInfo> name) {
        List<List<TokenInfo>> parts = partsBetweenCommas(name);
        List<TokenInfo> last = parts.get(parts.size() - 1);
        String end = withoutPeriods(last.get(last.size() - 1));
        return !holdsUnionWord(last)
                && (BUILDING_NAME_ENDINGS.contains(end) || WORDS_THAT_START_PLACE_NAMES.contains(last.get(0).text));
    }

    private static boolean holdsUnionWord(List<TokenInfo> tokens) {
        return tokens.stream().anyMatch(t -> UNION_WORDS.contains(withoutPeriods(t)));
    }

    /** True for {@code C/O} with nothing after it. */
    private static boolean isCareOfWithoutName(List<TokenInfo> tokens) {
        return tokens.size() == 3 && isCareOfLine(tokens);
    }

    /**
     * Puts the unit back after a street that a line above gave its number: {@code 123} above {@code MAIN ST UNIT 5} is
     * read like {@code 123 MAIN ST UNIT 5}.
     */
    private List<LineTokens> returnUnitsToJoinedStreets(List<LineTokens> lines) {
        List<LineTokens> result = new ArrayList<>();
        for (LineTokens line : lines) {
            List<TokenInfo> tokens = new ArrayList<>(line.tokens);
            unitsAfterNames.removeIf(units -> {
                int nameEnd = tokens.indexOf(units.name.get(units.name.size() - 1));
                if (nameEnd < 0 || !isNumberToken(tokens, 0)) return false;
                return tokens.addAll(nameEnd + 1, units.afterName());
            });
            boolean same = tokens.size() == line.tokens.size();
            result.add(same ? line : new LineTokens(tokens, buildText(tokens)));
        }
        return result;
    }

    /** Records the units that were set aside from a line that turned out to be the street: {@code MAIN ST UNIT 5}. */
    private void readUnitsAfterStreet(List<TokenInfo> street) {
        unitsAfterNames.removeIf(units -> {
            if (!units.name.equals(street)) return false;
            for (UnitPart part : unitOnlyLine(units.units())) {
                recordUnitFromStreetLine(part.value(), part.designator());
            }
            return true;
        });
    }

    /**
     * Reads the units that were set aside from the names. They come after every other unit of the address but a floor.
     * When the address has another, the name is whole again: {@code MAPLE PIZZA UNIT 28} above {@code 123 MAIN ST APT
     * 4}.
     */
    private void readUnitsAfterNames() {
        for (UnitsAfterName units : unitsAfterNames) {
            if (!builder.build().hasUnitNumber() || unitIsFromBuildingName) {
                for (UnitPart part : unitOnlyLine(units.units())) {
                    recordUnitFromOwnLine(part.value(), part.designator());
                }
            } else if (isCareOfLine(units.name)) {
                if (builder.build().careOf().equals(extractAfterCareOf(units.name)))
                    builder.careOf(extractAfterCareOf(units.whole));
            } else if (builder.build().careOf().equals(nameText(units.name))) {
                builder.careOf(nameText(units.whole));
            } else if (builder.build().addressee().equals(nameText(units.name))) {
                builder.addressee(nameText(units.whole));
            }
        }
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
        builder.addressee(nameText(withoutUnitAtEnd(line.tokens)));
    }

    /**
     * Takes the unit off the end of a name that starts with a number and records it: {@code 1 FIRST CANADIAN PLACE,
     * SUITE 1600} beside {@code 100 KING ST W} is suite 1600 there. A building's name with a unit and a hyphen in front
     * gives its unit too: {@code 1600-1 HARBOUR VIEW PLACE}. Any other name is returned as it is.
     */
    private List<TokenInfo> withoutUnitAtEnd(List<TokenInfo> tokens) {
        if (isUnitBeforeBuildingName(tokens)) {
            // A unit with no unit word: any other unit in the address is kept before it
            if (!builder.build().hasUnitNumber()) {
                builder.unitNumber(tokens.get(0).text);
                unitFromOwnLine = true;
                unitIsFromBuildingName = true;
            }
            tokens = tokens.subList(2, tokens.size());
        }
        int unit = isNumberToken(tokens, 0) ? unitStartAfterStreet(tokens, 1) : -1;
        if (unit < 0) return tokens;
        for (UnitPart part : unitOnlyLine(tokens.subList(unit, tokens.size()))) {
            recordUnitFromOwnLine(part.value(), part.designator());
        }
        while (isCommaOrHyphen(tokens.get(unit - 1))) {
            unit--;
        }
        return tokens.subList(0, unit);
    }

    /** True for {@code 1600-1 HARBOUR VIEW PLACE}: a unit, a hyphen and a number in front of a building's name. */
    private boolean isUnitBeforeBuildingName(List<TokenInfo> tokens) {
        if (tokens.size() < 5
                || !isNumberToken(tokens, 0)
                || tokens.get(1).type != CanadianAddressParser.HYPHEN
                || !isNumberToken(tokens, 2)
                || tokens.get(3).type != CanadianAddressParser.WORD
                || isCompanyName(tokens)) return false;
        List<TokenInfo> name = tokens.subList(3, tokens.size());
        return endsWithOneOf(name, BUILDING_NAME_ENDINGS) || endsWithOneOf(name, STREET_OR_BUILDING_WORDS);
    }

    /**
     * The text of a name line as written: with the hyphen of {@code 7-ELEVEN} and {@code 9123-4567 QUÉBEC INC}, and
     * with a number joined to a word ({@code 99ST}, {@code LOCAL12}).
     */
    private String nameText(List<TokenInfo> tokens) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) {
            boolean joined = i > 0
                    && areAdjacent(tokens.get(i - 1), tokens.get(i))
                    && (tokens.get(i).type == CanadianAddressParser.HYPHEN
                            || tokens.get(i - 1).type == CanadianAddressParser.HYPHEN);
            if (i > 0 && !joined && !wasJoined(tokens, i)) text.append(' ');
            text.append(tokens.get(i).text);
        }
        return text.toString();
    }

    /** How surely a line with a number is the street, from the words after the number. Later is surer. */
    private enum StreetForm {
        /**
         * {@code 3M CANADA}, {@code 7-ELEVEN}: the street only when no other line is one; see {@link #hasCompanySign}.
         */
        COMPANY_SIGN,
        /** A unit and then text that is no street: {@code SUITE 3400 FIRST CANADIAN PLACE}, {@code APT 3 BSMT}. */
        UNIT_AND_TEXT,
        /** No number, and reads like a street: {@code MAIN ST}. Not for the first line that can be a name. */
        NO_NUMBER,
        /** A number and then a unit, a floor or a box: {@code 1605 APT}, {@code 4 IEME ETAGE}, {@code 3000 PO 15}. */
        NUMBER_AND_UNIT,
        /**
         * Ends like a building's name: {@code 1900 MAPLE CTR}, {@code 1900 MAPLE TOWER}. Or a unit word, a pair and
         * words that may be a building's name after a compound unit: {@code SUITE 405-2 COMMERCE COURT}.
         */
        BUILDING,
        /**
         * No street-type word ({@code 2200 KINGSWAY}, {@code 729 STUDIO}), or one that says little ({@code 123 MAPLE
         * PLACE}).
         */
        NO_TYPE,
        /**
         * A street-type word that a name can have too ({@code 123 MAPLE COURT}), or a unit in front of the number
         * ({@code UNIT 4 2200 KINGSWAY}).
         */
        CAN_BE_NAME,
        /** {@code APT 394 QUEEN ST}: number 394, or unit 394 and a second street when another line reads like one. */
        UNIT_WORD_AND_STREET,
        /**
         * Reads like a street that ends with a short form of a word that also ends names: {@code 123 MAPLE CRT},
         * {@code 1 HARBOUR VIEW PL}. Canada Post writes streets this way, but beside a street with an ordinary type it
         * is mostly a building's name, as {@code COURT} and {@code PLACE} are; see {@link #SHORT_NAME_ENDINGS}.
         */
        STREET_WITH_SHORT_NAME_ENDING,
        /** Reads like a street: {@code 100 KING ST W}; see {@link #readsAsStreet}. */
        STREET
    }

    /** The form of a line that can give a street number and a street, or null for any other line. */
    private StreetForm streetForm(List<TokenInfo> tokens) {
        if (isNumberJoinedToName(tokens)) return StreetForm.COMPANY_SIGN;
        if (unitOnlyLine(tokens) != null || isNumberWithoutStreet(tokens) || startsWithOrdinalFloor(tokens))
            return null;
        int start = afterStreetNumber(tokens);
        if (streetAfterLabeledPair(tokens) >= 0) {
            // "UNIT 4-250 KING ST W" under a business name, but "APT 405-2" may itself be the unit
            // when another line gives a clear street.
            return isPairBeforeOtherWords(tokens) ? StreetForm.BUILDING : StreetForm.UNIT_WORD_AND_STREET;
        }
        if (start < 0) {
            UnitPart unit = startingUnit(tokens);
            if (unit == null) return null;
            boolean unitAndNumber = unit.value().matches(".*-\\d+[A-Z]?") && !isUnitDesignator(tokens.get(0));
            if (unitAndNumber && readsAsStreet(tokens.subList(1, tokens.size()))) {
                return StreetForm.UNIT_WORD_AND_STREET; // "PH01-2511 BLOOR ST W"
            }
            return isUnitDesignator(tokens.get(0))
                            && tokens.size() > 2
                            && tokens.get(1).type == CanadianAddressParser.NUMBER
                            && tokens.get(2).type == CanadianAddressParser.WORD
                            && tokens.get(2).text.length() > 1
                            && readsAsStreet(tokens.subList(2, tokens.size()))
                    ? StreetForm.UNIT_WORD_AND_STREET
                    : givesOnlyUnit(tokens) ? null : StreetForm.UNIT_AND_TEXT;
        }
        List<TokenInfo> street = tokens.subList(start, tokens.size());
        // "585 DRIVE" has no name, and "123 ESPLANADE" is a street
        String only = street.size() == 1 ? withoutPeriods(street.get(0)) : "";
        boolean typeAlone = isStreetType(only)
                && !TYPES_WITH_NUMBERED_STREETS.contains(only)
                && !TYPE_WORDS_THAT_NAME_A_STREET.contains(only);
        if (typeAlone) return StreetForm.NO_TYPE;
        // "6 AVE SW" and "21ST AVE" still need a street number: they rank as "102 AVE" does, whatever follows the type
        if (isNumberedStreetAlone(tokens)) return StreetForm.CAN_BE_NAME;
        if (isFrenchTypeBeforeCompanyName(tokens.subList(start, tokens.size()))) return StreetForm.COMPANY_SIGN;
        if (readsAsStreet(tokens.subList(start, tokens.size()))) return streetFormOf(street);

        // "5-123 RUE PRINCIPALE", "123 1/2 RUE PRINCIPALE", "123 A RUE PRINCIPALE": the words start later
        int word = start;
        while (word < tokens.size() && tokens.get(word).type != CanadianAddressParser.WORD) {
            word++;
        }
        if (word + 1 < tokens.size() && tokens.get(word).text.length() == 1) word++;
        if (word > start && readsAsStreet(tokens.subList(word, tokens.size()))) {
            return streetFormOf(tokens.subList(word, tokens.size()));
        }
        // A floor in front says as much as a suite does: "2ND FLOOR 123 KING & QUEEN" is a street
        boolean placeInFront = numbersAfterPlace.contains(tokens.get(0));
        if (!placeInFront && hasCompanySign(tokens)) return StreetForm.COMPANY_SIGN;
        if (isUnitOrBoxAfterNumber(street)) return StreetForm.NUMBER_AND_UNIT;
        if (endsWithOneOf(street, MOSTLY_BUILDING_WORDS)) return StreetForm.BUILDING;
        // The ST of "199 ST. INDUSTRIAL" is Saint
        boolean saint = street.size() > 1
                && withoutPeriods(street.get(0)).equals("ST")
                && street.stream().skip(1).noneMatch(t -> isStreetType(withoutPeriods(t)));
        if (saint) return StreetForm.NO_TYPE;
        // Names seldom start with a unit and a number, so "UNIT 4 2200 KINGSWAY" is surer than "2200 KINGSWAY"
        boolean unitInFront = placeInFront || (!isNumberToken(tokens, 0) && !startsWithNumberInParentheses(tokens));
        // "LOCAL B 12 AILE NORD" says more about the room, so "123 MAPLE" beside it is the street
        if (unitInFront) return givesOnlyUnit(tokens) ? StreetForm.UNIT_AND_TEXT : StreetForm.CAN_BE_NAME;
        return looksLikeStreetLine(street) && !endsWithOneOf(street, STREET_OR_BUILDING_WORDS)
                ? StreetForm.CAN_BE_NAME
                : StreetForm.NO_TYPE;
    }

    /**
     * True for {@code LOCAL 12 C P 100}. After {@code APT} the number can be the street's, also before words that do
     * not read like a street; after {@code LOCAL} and the like it is the unit.
     */
    private static boolean givesOnlyUnit(List<TokenInfo> tokens) {
        return UNIT_WORDS_BEFORE_A_UNIT.contains(stripPeriod(tokens.get(0).text));
    }

    /** The form of words that read like a street: {@link StreetForm#STREET}, unless they end like {@code MAPLE CRT}. */
    private static StreetForm streetFormOf(List<TokenInfo> street) {
        int unitStart = unitStartAfterStreet(street, 0);
        List<String> words = new ArrayList<>(streetWordsBefore(street, 0, unitStart > 0 ? unitStart : street.size()));
        words.replaceAll(word -> word.replace(".", ""));
        int end = words.size();
        while (end > 2 && DIRECTIONS.contains(words.get(end - 1))) {
            end--; // "57 BIRCH PL E"
        }
        boolean shortEnding = end > 1 && SHORT_NAME_ENDINGS.contains(words.get(end - 1));
        return shortEnding ? StreetForm.STREET_WITH_SHORT_NAME_ENDING : StreetForm.STREET;
    }

    /**
     * True when the words after a number name a unit, a floor or a box and no street: {@code APT} from {@code 1605
     * APT}, {@code IEME ETAGE}, {@code PO 15}, or only {@code D} or {@code C70}. {@code TOWER HILL} and {@code BUILDING
     * 7} can be a street's name.
     */
    private static boolean isUnitOrBoxAfterNumber(List<TokenInfo> tokens) {
        List<TokenInfo> wordTokens =
                tokens.stream().filter(t -> !isPunctuation(t)).toList();
        if (wordTokens.isEmpty()) return false;
        List<String> words =
                wordTokens.stream().map(AddressComponentVisitor::withoutPeriods).toList();
        String first = words.get(0);
        int floor = IntStream.range(0, words.size())
                .filter(i -> FLOOR_WORDS.contains(words.get(i)))
                .findFirst()
                .orElse(-1);
        // "100 KING ST W, 21 ST FLOOR" gives a street too; the ST of "21 ST FLOOR" is no street type
        boolean streetBeforeFloor =
                floor > 1 && words.subList(0, floor - 1).stream().anyMatch(AddressComponentVisitor::isStreetType);
        return (floor >= 0 && !streetBeforeFloor)
                || PO_BOX_KEYWORDS.contains(first)
                || MISSPELLED_UNIT_WORDS.contains(first.split("#")[0])
                || (isUnitDesignator(wordTokens.get(0)) && !isBuildingPartDesignator(first))
                || (words.size() == 1
                        && (first.length() == 1
                                || LETTER_AND_NUMBER.matcher(first).matches()));
    }

    /**
     * True for {@code AVE BAKERY AND CAFE}: a French street type first, then words joined by {@code AND} or {@code &}
     * and no street type at the end. A French street would have {@code ET}.
     */
    private static boolean isFrenchTypeBeforeCompanyName(List<TokenInfo> tokens) {
        List<TokenInfo> words = tokens.stream()
                .takeWhile(t -> t.type != CanadianAddressParser.COMMA)
                .toList();
        if (words.size() < 4
                || !isFrenchStreetType(withoutPeriods(words.get(0)))
                || isStreetType(withoutPeriods(words.get(words.size() - 1)))) return false;
        return IntStream.range(2, words.size() - 1)
                .filter(i -> words.get(i).type == CanadianAddressParser.AMPERSAND
                        || words.get(i).text.equals("AND"))
                .anyMatch(i -> isOrdinaryWord(words.get(i - 1)) && isOrdinaryWord(words.get(i + 1)));
    }

    /** True when the last word, before any unit, is one of the given words and not the only one. */
    private static boolean endsWithOneOf(List<TokenInfo> tokens, Set<String> endings) {
        int unitStart = unitStartAfterStreet(tokens, 0);
        List<String> words = streetWordsBefore(tokens, 0, unitStart > 0 ? unitStart : tokens.size());
        return words.size() > 1 && endings.contains(words.get(words.size() - 1).replace(".", ""));
    }

    /**
     * The unit that a line starts with, or null: {@code 3} from {@code APT 3 BSMT} and from {@code APT3 BSMT}, and
     * {@code 2} from {@code 2ND FLOOR REAR}.
     */
    private static UnitPart startingUnit(List<TokenInfo> tokens) {
        String first = tokens.get(0).text;
        if (startsWithOrdinalFloor(tokens)) return new UnitPart("FLOOR", first.replaceAll("\\D.*", ""));
        if (isUnitDesignator(tokens.get(0))) {
            String value = leadingUnitValue(tokens);
            return value == null ? null : new UnitPart(first, value);
        }
        UnitSplit joined = tryExtractUnitPrefix(first);
        return joined == null ? null : new UnitPart(joined.designator, joined.unitNumber);
    }

    /** True for {@code 2ND FLOOR}, {@code 3E ÉTAGE} and {@code 14E. FLOOR}, whatever comes after. */
    private static boolean startsWithOrdinalFloor(List<TokenInfo> tokens) {
        if (!startsWithOrdinal(tokens)) return false;
        int next = 1;
        while (next < tokens.size() && isPunctuation(tokens.get(next))) {
            next++;
        }
        return next < tokens.size() && FLOOR_WORDS.contains(withoutPeriods(tokens.get(next)));
    }

    /**
     * True for a first line like {@code PH 7 SALON}: a unit and then ordinary words, or words and a company ending,
     * with another line that is the delivery line. It is the addressee. Below another line it gives its unit. The unit
     * is a unit word and a number or a floor ({@code 2ND FLOOR VIEW PRODUCTIONS}). When the line ends with a company
     * ending a unit word is enough ({@code SUITE Y INC}).
     */
    private boolean isNameStartingWithUnit(List<TokenInfo> tokens) {
        boolean floor = startsWithOrdinalFloor(tokens);
        if (tokens != firstLine || !(floor || isUnitDesignator(tokens.get(0)))) return false;
        if (tokens.size() < 3 || !hasOtherDeliveryLine(tokens)) return false;
        boolean company = COMPANY_ENDINGS.contains(withoutPeriods(tokens.get(tokens.size() - 1)));
        if (!floor && !isNumberToken(tokens, 1) && !company) return false;
        List<TokenInfo> after = tokens.subList(2, tokens.size());
        return company
                ? after.stream().noneMatch(t -> isNumberToken(List.of(t), 0))
                : after.stream().allMatch(AddressComponentVisitor::isOrdinaryWord);
    }

    /** True for a word that says nothing about a street or a unit. */
    private static boolean isOrdinaryWord(TokenInfo token) {
        String word = withoutPeriods(token);
        return token.type == CanadianAddressParser.WORD
                && !isStreetType(word)
                && !DIRECTIONS.contains(word)
                && !isUnitDesignator(token)
                && !isUnitValueWord(word);
    }

    private boolean hasOtherDeliveryLine(List<TokenInfo> line) {
        return linesBeforeRegion.stream()
                .anyMatch(other -> other != line
                        && (isClearlyDeliveryLine(other) || (other == streetLine && afterStreetNumber(other) >= 0)));
    }

    /**
     * True when a line that starts with a number and does not read like a street has a sign of a company's name:
     *
     * <ul>
     *   <li>one of the {@link #COMPANY_WORDS}: {@code 4 SEASONS SERVICES};
     *   <li>a number no street has; see {@link #startsWithNumberNoStreetHas};
     *   <li>an ordinal that no street follows: {@code 1ST CHOICE AUTO CENTRE};
     *   <li>words joined by {@code &}: {@code 777 PIZZA & DONAIR};
     *   <li>four ordinary words or more straight after the number, none of them French linking words ({@code 123 NOTRE
     *       DAME DE LOURDES} is a street).
     * </ul>
     */
    private static boolean hasCompanySign(List<TokenInfo> tokens) {
        if (!isNumberToken(tokens, 0)) return false;
        if (isNameStartingWithOrdinal(tokens)) return true;
        List<TokenInfo> after = tokens.subList(1, tokens.size());
        // "123 MAIN STREET, SMITH & JONES TOWER" and "12B UPPER" have no sign
        List<TokenInfo> beforeComma = after.stream()
                .takeWhile(t -> t.type != CanadianAddressParser.COMMA)
                .toList();
        if (beforeComma.size() < after.size() && readsAsStreet(beforeComma)) return false;
        if (after.stream().allMatch(t -> UNIT_VALUES_BESIDE_NUMBER.contains(withoutPeriods(t)))) return false;
        List<TokenInfo> words =
                after.stream().filter(t -> t.type == CanadianAddressParser.WORD).toList();
        if (words.isEmpty() || isStreetType(words.get(words.size() - 1).text)) return false;
        // "123 BLVD DU QUEBEC" and "123CHEMIN MAPLE" are streets, and "123 ONTARIO 7" is a highway
        String number = tokens.get(0).text;
        String firstWord = withoutPeriods(words.get(0));
        boolean frenchStreet = isFrenchStreetType(firstWord)
                || (isStreetType(firstWord)
                        && words.size() > 1
                        && FRENCH_LINKING_WORDS.contains(withoutPeriods(words.get(1))));
        if (frenchStreet || isFrenchStreetType(number.replaceFirst("^\\d+", ""))) return false;
        boolean endsWithNumber = isNumberToken(tokens, tokens.size() - 1);
        // "123 ONTARIO E": a company word with a direction after it is a street's name
        boolean endsWithDirection = DIRECTIONS.contains(withoutPeriods(words.get(words.size() - 1)));
        if (!endsWithDirection
                && words.stream()
                        .map(AddressComponentVisitor::withoutPeriods)
                        .anyMatch(w -> COMPANY_WORDS.contains(w)
                                && !(endsWithNumber && PLACES_IN_COMPANY_NUMBERS.contains(w)))) {
            return true;
        }
        if (joinsWordsWithAmpersand(after) || startsWithNumberNoStreetHas(tokens)) return true;
        List<TokenInfo> ordinary = after.stream()
                .takeWhile(AddressComponentVisitor::isOrdinaryWord)
                .toList();
        return ordinary.size() >= 4
                && ordinary.stream().noneMatch(t -> FRENCH_LINKING_WORDS.contains(withoutPeriods(t)));
    }

    /**
     * True for a number that street numbers do not look like:
     *
     * <ul>
     *   <li>seven digits or more;
     *   <li>with letters: {@code 24HR}, {@code 3M}, {@code 8X8}. Three digits or more and one letter are a street
     *       number: {@code 123A};
     *   <li>joined to a word: {@code 7-ELEVEN}, not to a unit: {@code 123-UNIT NO 5}, {@code 123-C70};
     *   <li>three numbers, or two joined by {@code PLUS} or {@code BY}, and then a word: {@code 2-4-1 PIZZA}, {@code 1
     *       PLUS 2 PIZZA}.
     * </ul>
     */
    private static boolean startsWithNumberNoStreetHas(List<TokenInfo> tokens) {
        String number = tokens.get(0).text;
        if (NUMBER_NO_STREET_HAS.matcher(number).matches()
                || (NUMBER_WITH_LETTERS.matcher(number).matches() && !startsWithOrdinal(tokens))) {
            return true;
        }
        boolean joinedToWord = tokens.size() > 2
                && tokens.get(1).type == CanadianAddressParser.HYPHEN
                && tokens.get(2).type == CanadianAddressParser.WORD
                && tokens.get(2).text.length() > 1
                && !isUnitDesignator(tokens.get(2))
                && !LETTER_AND_NUMBER.matcher(tokens.get(2).text).matches()
                && areAdjacent(tokens.get(0), tokens.get(1))
                && areAdjacent(tokens.get(1), tokens.get(2));
        if (joinedToWord) return true;

        List<TokenInfo> parts = tokens.stream()
                .filter(t -> t.type != CanadianAddressParser.HYPHEN)
                .toList();
        boolean joined = parts.size() > 3 && Set.of("PLUS", "BY").contains(parts.get(1).text);
        return parts.size() > 3
                && (joined || isNumberToken(parts, 1))
                && isNumberToken(parts, 2)
                && isOrdinaryWord(parts.get(3));
    }

    /** True for {@code PIZZA & DONAIR}. Streets join numbers or single letters: {@code 126 & 128}, {@code F & G}. */
    private static boolean joinsWordsWithAmpersand(List<TokenInfo> tokens) {
        for (int i = 1; i + 1 < tokens.size(); i++) {
            if (tokens.get(i).type == CanadianAddressParser.AMPERSAND
                    && isOrdinaryWord(tokens.get(i - 1))
                    && tokens.get(i + 1).type == CanadianAddressParser.WORD) return true;
        }
        return false;
    }

    /**
     * Where the street starts on a line that gives a street number, with a unit in front or not; -1 for a line that
     * gives none. An ordinal is part of the street: {@code 5TH AVE}.
     */
    private int afterStreetNumber(List<TokenInfo> tokens) {
        if (isNumberToken(tokens, 0)) return startsWithOrdinal(tokens) ? 0 : 1;
        if (startsWithNumberInParentheses(tokens)) return 2;
        if (isUnitDesignator(tokens.get(0))) {
            int afterPair = streetAfterLabeledPair(tokens);
            if (afterPair >= 0) return afterPair;
            if (!hasStreetNumberAfterLeadingUnit(tokens)) return -1;
            CompoundResult compound = tryCoalesceAdjacentCompound(tokens, 1);
            return skipCommas(tokens, compound == null ? 2 : 1 + compound.tokensConsumed) + 1;
        }
        boolean joinedUnit = tryExtractUnitPrefix(tokens.get(0).text) != null;
        return joinedUnit && startsWithStreetNumberAndWord(tokens, 1) ? skipCommas(tokens, 1) + 1 : -1;
    }

    /**
     * Chooses the street for the whole address, among the lines that give a street number: the one that is most surely
     * a street, and of two that are equally sure the later one, which is nearer the city line. {@code 100 KING ST W} is
     * chosen above or below {@code 24 HOUR PET CENTRE} and {@code 729 STUDIO}. When a line holds only a number, the
     * line that gives its street is a choice too. Null when no line gives a street number.
     */
    private List<TokenInfo> chooseStreetLine() {
        List<TokenInfo> chosen = null;
        StreetForm chosenForm = StreetForm.COMPANY_SIGN;
        boolean numberAlone = linesBeforeRegion.stream().anyMatch(this::isStreetNumberAlone);
        boolean nameSeen = false;
        for (List<TokenInfo> line : linesBeforeRegion) {
            StreetForm form = streetForm(line);
            boolean canBeName = form != null || canBeNameLine(line);
            if (form == null
                    && looksLikeStreetLine(line)
                    && ((nameSeen && canBeName) || isNameStartingWithUnitWord(line))) {
                boolean street = readsAsStreet(line);
                if (numberAlone) {
                    form = street ? StreetForm.STREET : StreetForm.CAN_BE_NAME;
                } else if (street) {
                    form = StreetForm.NO_NUMBER;
                }
            }
            // "729 STUDIO" above "100 BROADWAY, 5TH FLOOR"
            boolean lessSure = form == StreetForm.NO_TYPE
                    && form == chosenForm
                    && !looksLikeStreetLine(line)
                    && startsOfLinesWithFloor.contains(line.get(0));
            if (form != null && form.compareTo(chosenForm) >= 0 && !lessSure) {
                chosen = line;
                chosenForm = form;
            }
            nameSeen |= canBeName;
        }
        if (chosen != null && chosenForm.compareTo(StreetForm.UNIT_WORD_AND_STREET) < 0) {
            List<TokenInfo> below = streetGivenBelow(chosen);
            if (below != null) {
                numberLine = chosen;
                return below;
            }
        }
        // "3M CANADA" beside "PO BOX 100": there is no street
        boolean noStreet = chosenForm == StreetForm.COMPANY_SIGN
                && linesBeforeRegion.stream().anyMatch(l -> isBoxRouteOrGeneralDelivery(l) && isClearlyDeliveryLine(l));
        return noStreet ? null : chosen;
    }

    /**
     * True for {@code TOWER HILL RD}: the first word is a unit word. The caller has ruled out that a unit follows it.
     */
    private static boolean isNameStartingWithUnitWord(List<TokenInfo> tokens) {
        return tokens.size() > 1 && isUnitDesignator(tokens.get(0));
    }

    /**
     * The line straight below a line with a street number that gives the street the number is for, or null. The
     * numbered line holds no street ({@code 73 A}, {@code 202 BASEMENT}, {@code 123 SECOND FLOOR} above {@code MAIN
     * ST}) or the same one without its type ({@code 123 HAVEN} above {@code HAVEN RD}). Any other line below it is a
     * name: {@code JANE LANE} below {@code 2200 KINGSWAY}.
     */
    private List<TokenInfo> streetGivenBelow(List<TokenInfo> numbered) {
        int next = linesBeforeRegion.indexOf(numbered) + 1;
        if (next == linesBeforeRegion.size() || afterStreetNumber(numbered) < 0) return null;
        List<TokenInfo> below = linesBeforeRegion.get(next);
        if (!canBeNameLine(below)) return null;
        if (isUnitOrBoxAfterNumber(numbered.subList(afterStreetNumber(numbered), numbered.size()))) return below;

        List<String> words = numbered.subList(afterStreetNumber(numbered), numbered.size()).stream()
                .filter(t -> t.type == CanadianAddressParser.WORD && !isUnitDesignator(t))
                .map(AddressComponentVisitor::withoutPeriods)
                .filter(w -> w.length() > 1
                        && !UNIT_VALUES_BESIDE_NUMBER.contains(w)
                        && !UNIT_DESIGNATORS.contains(w.split("-")[0]))
                .toList();
        boolean sameStreet = !words.isEmpty()
                        && below.subList(0, below.size() - 1).stream()
                                .anyMatch(t -> withoutPeriods(t).equals(words.get(0)))
                || (words.size() > 1 && below.stream().anyMatch(t -> t.text.equals(String.join("-", words))));
        return words.isEmpty() || sameStreet ? below : null;
    }

    private boolean isStreetNumberAlone(List<TokenInfo> tokens) {
        return unitOnlyLine(tokens) == null && isNumberWithoutStreet(tokens) && !isNumberJoinedToName(tokens);
    }

    /** True for a line of words with no number and no word that says what the line is. */
    private boolean canBeNameLine(List<TokenInfo> tokens) {
        return !isCareOfLine(tokens) && !isSiteLine(tokens) && !looksLikeDeliveryLine(tokens);
    }

    /** Gives every line before the region line its role, from its own words and from the other lines. */
    private List<LineRole> assignRoles(List<LineTokens> lines) {
        streetLine = chooseStreetLine();
        List<LineRole> roles = new ArrayList<>();
        for (LineTokens line : lines) {
            LineRole role;
            if (isCountryLine(line)) {
                role = LineRole.COUNTRY;
            } else if (isPostalCodeOnlyLine(line)) {
                role = LineRole.POSTAL_CODE_ONLY;
            } else if (!roles.contains(LineRole.ADDRESSEE)
                    && line.tokens != streetLine
                    && line.tokens != streetPart
                    && canBeNameLine(line.tokens)
                    && !isStreetBelowPlace(line.tokens)) {
                role = LineRole.ADDRESSEE;
            } else {
                role = deliveryRole(line.tokens);
                // "1900 MAPLE TOWER" beside "100 KING ST W" leaves the name fields free
                if (role == LineRole.NAME && isNumberedBuilding(line.tokens)) role = LineRole.BUILDING;
                if (role == LineRole.NAME && !roles.contains(LineRole.ADDRESSEE)) role = LineRole.ADDRESSEE;
            }
            roles.add(role);
        }
        return roles;
    }

    /**
     * True for a street with no number below a floor or a building: {@code LARKSPUR BUILDING} above {@code MAIN ST}.
     * With nothing above it the first line is a name, but the building says that this one is not. When another line is
     * the street, this one is a name: {@code HIGHWAY 7} below {@code 100 BROADWAY, TOWER B}.
     */
    private boolean isStreetBelowPlace(List<TokenInfo> tokens) {
        return streetLine == null && tokens.get(0).startIndex > firstPlaceAt && readsAsStreet(tokens);
    }

    /** The role of a line that is not the addressee. */
    private LineRole deliveryRole(List<TokenInfo> tokens) {
        if (isCareOfLine(tokens)) return LineRole.CARE_OF;
        if (isPostalBoxLine(tokens)) return LineRole.POSTAL_BOX;
        if (isRuralRouteLine(tokens)) return LineRole.RURAL_ROUTE;
        if (isGeneralDeliveryLine(tokens)) return LineRole.GENERAL_DELIVERY;
        // GD is also a street type, so without this the line would be read as a street and replace the street line's
        if (isIdentifierWithOtherWords(tokens)) return LineRole.NAME;
        if (isSiteLine(tokens)) return LineRole.SITE_INFO;
        if (isCompanyName(tokens) || isCompanyNamedLikePlace(tokens)) {
            return LineRole.NAME;
        }
        if (unitOnlyLine(tokens) != null) return LineRole.UNITS;

        if (isNameStartingWithUnit(tokens)) return LineRole.NAME;
        if (startsWithOrdinalFloor(tokens)) return LineRole.LEADING_UNIT;

        StreetForm form = streetForm(tokens);
        if (tokens == numberLine) return LineRole.STREET;
        if (form == StreetForm.COMPANY_SIGN && tokens != streetLine && !linesBeforeRegion.isEmpty())
            return LineRole.NAME;
        if (form != null && streetLine != null && tokens != streetLine) {
            // Of two lines that read like a street the later is the street: reading both in order gives that
            // "88 MAPLE CRT" beside "100 KING ST W" is a name, and beside "57 BIRCH PL" a street the later line
            // replaces
            boolean sameShortForm = form == StreetForm.STREET_WITH_SHORT_NAME_ENDING && form == streetForm(streetLine);
            if (form == StreetForm.STREET || sameShortForm) return LineRole.STREET;
            return startingUnit(tokens) != null ? LineRole.LEADING_UNIT : LineRole.NAME;
        }
        // "5 - SUITE 200" beside "100 KING ST W" gives no street
        if (form == null
                && streetLine != null
                && afterStreetNumber(streetLine) >= 0
                && isNumberToken(tokens, 0)
                && !isCivicNumberSegment(tokens)) return LineRole.NAME;
        if (form != null || isNumberToken(tokens, 0)) return LineRole.STREET;

        if (isUnitDesignator(tokens.get(0))) {
            boolean streetKnown = streetLine != null && afterStreetNumber(streetLine) >= 0;
            // "APT 4 123": a number alone, or a second number beside a street that has its own
            if (startingUnit(tokens) != null)
                return streetKnown || givesOnlyUnit(tokens) ? LineRole.LEADING_UNIT : LineRole.STREET;
            if (streetKnown) return LineRole.NAME;
            // "TOWER LOGISTICS" beside a delivery line is a name, "TOWER HILL RD" is a street
            boolean otherStreet = streetLine != null && tokens != streetLine;
            return isNameStartingWithUnitWord(tokens)
                            && !readsAsStreet(tokens)
                            && (otherStreet || hasOtherDeliveryLine(tokens))
                    ? LineRole.NAME
                    : LineRole.STREET;
        }

        // Beside a street with its number, words with no number are a name, also when they read like a street
        // ("JANE LANE"). "A-100 KING ST W" and "N 123 MAIN ST" have a number
        if (streetLine != null
                && afterStreetNumber(streetLine) >= 0
                && tokens.stream().noneMatch(t -> hasDigit(t))) {
            return LineRole.NAME;
        }

        // A street name without a number ("MAIN STREET"). Beside the line that is the delivery line it may be a name
        // instead ("TOWN CENTRE" with "PO BOX 100")
        if (looksLikeStreetLine(tokens) && !isNameBesideDeliveryLine(tokens)) return LineRole.STREET_WITHOUT_NUMBER;
        return LineRole.NAME;
    }

    /**
     * True for {@code DEPT 5}, and for a company whose name starts like a building: {@code BUILDING 7 MANAGEMENT INC}.
     */
    private boolean isCompanyNamedLikePlace(List<TokenInfo> tokens) {
        String first = tokens.get(0).text;
        if (isDepartmentWord(first)) return !hasStreetNumberAfterLeadingUnit(tokens);
        return isBuildingWord(first) && COMPANY_ENDINGS.contains(withoutPeriods(tokens.get(tokens.size() - 1)));
    }

    /**
     * True for a line that starts with a number and is clearly a company's name, whatever the other lines hold: it ends
     * with a company ending ({@code 7 DAYS VARIETIES LTD}), or it is a numbered company ({@code 1234567 CANADA INC},
     * {@code 9123-4567 QUÉBEC}).
     */
    private static boolean isCompanyName(List<TokenInfo> tokens) {
        if (!isNumberToken(tokens, 0) || startsWithOrdinalFloor(tokens)) return false;
        List<String> words = new ArrayList<>();
        for (TokenInfo t : tokens) {
            if (t.type == CanadianAddressParser.WORD || isNumberToken(List.of(t), 0)) words.add(withoutPeriods(t));
        }
        if (words.size() < 2) return false;
        if (startsWithNumberedCompany(words)) return true;
        return COMPANY_ENDINGS.contains(words.get(words.size() - 1)) && !hasStreetBeforeUnit(tokens);
    }

    /**
     * True for an ordinal and then words that are not a street: {@code 1ST CHOICE AUTO CENTRE}. {@code 2ND FLOOR REAR},
     * {@code 12E AVENUE}, {@code 1ST PLACE} and {@code 113ST NW} are no names.
     */
    private static boolean isNameStartingWithOrdinal(List<TokenInfo> tokens) {
        if (tokens.size() < 2 || !startsWithOrdinal(tokens)) return false;
        List<TokenInfo> after = tokens.subList(1, tokens.size());
        return after.get(0).type == CanadianAddressParser.WORD
                && !isStreetType(withoutPeriods(after.get(0)))
                && !after.stream().allMatch(t -> DIRECTIONS.contains(withoutPeriods(t)));
    }

    /**
     * True for a line of numbers joined to words: {@code 42MIND}, {@code 1STEP 2SUCCESS}, not {@code 46AVE} or
     * {@code 25FLOOR}.
     */
    private static boolean isNumberJoinedToName(List<TokenInfo> tokens) {
        return !startsWithOrdinal(tokens)
                && tokens.stream().allMatch(t -> {
                    Matcher joined = NUMBER_JOINED_TO_WORD.matcher(t.text);
                    return joined.matches() && !isStreetType(joined.group(1)) && !FLOOR_WORDS.contains(joined.group(1));
                });
    }

    /** True for a street and a unit with more after it: {@code 100 KING ST W, SUITE 400 ACME CORP}. */
    private static boolean hasStreetBeforeUnit(List<TokenInfo> tokens) {
        boolean[] unitStarts = unitStarts(tokens, 0);
        for (int i = 2; i < tokens.size(); i++) {
            if (tokens.get(i).type != CanadianAddressParser.COMMA
                    && unitStarts[i]
                    && readsAsStreet(tokens.subList(1, i))) return true;
        }
        return false;
    }

    /**
     * True for a company named by its number: six digits or more, or two groups of four, and then {@code CANADA} or a
     * province. A street type or a road number after that makes it a street ({@code 123456 ONTARIO ST}, {@code 123456
     * ONTARIO 6}). Five digits are enough when {@code CANADA} ends the line: {@code 12345 CANADA}.
     */
    private static boolean startsWithNumberedCompany(List<String> words) {
        if (words.size() == 2
                && words.get(1).equals("CANADA")
                && FIVE_DIGITS_OR_MORE.matcher(words.get(0)).matches()) return true;
        int next;
        if (SIX_DIGITS_OR_MORE.matcher(words.get(0)).matches()) {
            next = words.get(1).matches("\\d") ? 2 : 1; // "1234567-1 CANADA"
        } else if (words.size() > 2
                && FOUR_DIGITS.matcher(words.get(0)).matches()
                && FOUR_DIGITS.matcher(words.get(1)).matches()
                && Set.of("QUEBEC", "QUÉBEC").contains(words.get(2))) {
            next = 2; // only Quebec numbers its companies this way
        } else {
            return false;
        }
        for (int end = next + 1; end <= Math.min(words.size(), next + 2); end++) {
            String place = String.join(" ", words.subList(next, end));
            if (!PLACES_IN_COMPANY_NUMBERS.contains(place)) continue;
            if (end == words.size()) return true;
            String after = words.get(end);
            return !Character.isDigit(after.charAt(0))
                    && (!isStreetType(after) || TYPE_WORDS_THAT_END_NAMES.contains(after));
        }
        return false;
    }

    private static boolean startsWithNumberInParentheses(List<TokenInfo> tokens) {
        return tokens.get(0).type == CanadianAddressParser.LPAREN && isNumberToken(tokens, 1);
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

        // A postal code written twice is never part of the city
        Set<Integer> postalCodes = new HashSet<>();
        for (int i = 0; i < tokens.size(); i++) {
            for (int j = postalCodeLength(tokens, i); j > 0; j--) postalCodes.add(i + j - 1);
        }

        // Find country (check last tokens)
        int countryIdx = -1;
        for (int i = tokens.size() - 1; i >= 0; i--) {
            if (i >= postalCodeStartIdx && i <= postalCodeEndIdx) continue;
            if (i >= provinceStartIdx && i <= provinceEndIdx) continue;
            boolean startsCity = i == 0
                    && tokens.size() > 1
                    && tokens.get(1).type == CanadianAddressParser.WORD
                    && provinceStartIdx != 1
                    && !postalCodes.contains(1);
            if (startsCity) continue; // CANADA CREEK is a city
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
        if (munBuilder.isEmpty()) {
            // "T6L 3B7 CALGARY AB", "AB T6L 3B7 CALGARY"
            for (int i = municipalityEnd; i < tokens.size(); i++) {
                boolean found = postalCodes.contains(i)
                        || (i >= provinceStartIdx && i <= provinceEndIdx)
                        || i == countryIdx
                        || tokens.get(i).type == CanadianAddressParser.COMMA;
                if (found) continue;
                if (!munBuilder.isEmpty()) munBuilder.append(" ");
                munBuilder.append(tokens.get(i).text);
            }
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

    /** Reads a line into the fields its role gives. */
    private void readLine(LineTokens line, LineRole role) {
        List<TokenInfo> tokens = line.tokens;
        switch (role) {
            case ADDRESSEE -> interpretAddresseeLine(line);
            case NAME ->
                keepAsName(
                        nameText(withoutUnitAtEnd(tokens)),
                        looksLikeStreetLine(tokens) && !startsLikeUnitOrGeneralDelivery(tokens));
            case BUILDING -> keepBuilding(withoutUnitAtEnd(tokens));
            case CARE_OF -> setCareOf(extractAfterCareOf(tokens));
            case COUNTRY -> builder.country(line.text);
            case POSTAL_CODE_ONLY -> {
                String pc = findPostalCode(line);
                if (pc != null) builder.postalCode(pc);
            }
            case SITE_INFO -> interpretSiteLine(line);
            case POSTAL_BOX -> interpretPoBoxLine(tokens);
            case RURAL_ROUTE -> interpretRuralRouteLine(tokens);
            case GENERAL_DELIVERY -> deliveryTypes.add(AddressType.GENERAL_DELIVERY);
            case UNITS -> {
                // recordUnitFromOwnLine says which unit is kept when the address gives more than one
                for (UnitPart part : unitOnlyLine(tokens)) {
                    recordUnitFromOwnLine(part.value(), part.designator());
                }
            }
            case LEADING_UNIT -> {
                UnitPart unit = startingUnit(tokens);
                recordUnitFromOwnLine(unit.value(), unit.designator());
            }
            case STREET -> {
                interpretStreetLine(tokens);
                readUnitsAfterStreet(tokens);
            }
            case STREET_WITHOUT_NUMBER -> {
                interpretStreetOnlyLine(tokens);
                readUnitsAfterStreet(tokens);
            }
        }
    }

    private boolean startsLikeUnitOrGeneralDelivery(List<TokenInfo> tokens) {
        return isUnitDesignator(tokens.get(0)) || isIdentifierWithOtherWords(tokens);
    }

    /** Reads a street line: a street number, with or without a unit in front, and the street. */
    private void interpretStreetLine(List<TokenInfo> tokens) {
        String first = tokens.get(0).text;
        if (isUnitDesignator(tokens.get(0))) {
            interpretCivicLineWithLeadingUnit(tokens);
            return;
        }

        // Plan 4: Check for concatenated unit+number (APT5, STE200, APT.5)
        UnitSplit unitSplit = tryExtractUnitPrefix(first);
        if (unitSplit != null) {
            recordUnitFromStreetLine(unitSplit.unitNumber, unitSplit.designator);
            // Continue parsing remaining tokens as civic line (skip first token)
            int idx = 1;
            int afterComma = skipCommas(tokens, 1);
            if (isNumberToken(tokens, afterComma)) {
                // "APT204, 250 KING ST W": a comma may set the unit off from the street number
                idx = afterComma;
            }
            if (isNumberToken(tokens, idx)) {
                idx = takeStreetNumber(tokens, idx, true);
                idx = handlePostCivicSlashPattern(tokens, idx);
            }
            interpretStreetTokens(tokens, idx);
            return;
        }

        if (startsWithNumberInParentheses(tokens)) {
            // Strip leading/trailing parens and parse as civic: (3195) ST → 3195 ST
            tokens = tokens.stream()
                    .filter(t -> t.type != CanadianAddressParser.LPAREN && t.type != CanadianAddressParser.RPAREN)
                    .toList();
        }
        interpretCivicLine(tokens);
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

        // "UNIT 5-123 MAIN ST": the unit word labels the first number, with or without spaces around the hyphen.
        if (streetAfterLabeledPair(tokens) >= 0) {
            recordUnitFromStreetLine(tokens.get(1).text, designator);
            idx = 3;
        }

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
        }

        // A single token can still give the unit ("APT A 394 QUEEN ST").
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
                // "APT 394 QUEEN ST": the number straight after the unit word is the street number.
                setStreetNumber(tokens.get(idx).text);
                idx++;
            }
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
        if (next.type != CanadianAddressParser.WORD || isUnitDesignator(next)) return false;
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

    /**
     * After a unit word the first of the two may have a letter or be one: {@code UNIT 4B-301 MAIN ST} is unit 4B at
     * 301, and {@code UNIT B - 301 MAIN ST} is unit B at 301.
     */
    private static boolean startsWithUnitWordAndPair(List<TokenInfo> tokens) {
        return tokens.size() > 3
                && isUnitDesignator(tokens.get(0))
                && (isNumberToken(tokens, 1) || tokens.get(1).text.matches("[A-Z]"))
                && tokens.get(2).type == CanadianAddressParser.HYPHEN
                && tokens.get(3).type == CanadianAddressParser.NUMBER;
    }

    /**
     * Where the street starts after a unit word and a pair, or -1. A street number after the pair makes the pair a
     * compound unit ("APT 405-2 123 MAIN ST"). A numbered street does not ("UNIT 5-123 12TH AVE", "UNIT 5 - 123 99 ST
     * NW"), also after another hyphen ("UNIT 5 - 10123 - 99 ST NW"), but it can take the second number ("APT 10123 - 99
     * ST NW").
     */
    private int streetAfterLabeledPair(List<TokenInfo> tokens) {
        if (!startsWithUnitWordAndPair(tokens)) return -1;
        int street = skipCommas(tokens, 4);
        if (street < tokens.size() && tokens.get(street).type == CanadianAddressParser.HYPHEN) street++;
        if (street == tokens.size()) return -1;
        List<TokenInfo> rest = tokens.subList(street, tokens.size());
        if (isNumberToken(tokens, street)) {
            // "123 AVENUE N" in Saskatoon is number 123 on Avenue N, so the pair in front of it is the unit
            boolean numberedStreet = isNumberedStreetAlone(rest)
                    && (startsWithOrdinal(rest)
                            || endOfNumberedStreet(tokens, street, false) != StreetEnd.NOT_A_NUMBERED_STREET);
            return numberedStreet ? street : -1;
        }
        if (tokens.get(street).type != CanadianAddressParser.WORD) return -1;
        return readHyphenPair(tokens, 1, false) == PairReading.UNIT_AND_NUMBER ? street : -1;
    }

    /** True for a unit word, a pair and words that do not read like a street: {@code SUITE 1200-1201 TORONTO}. */
    private boolean isPairBeforeOtherWords(List<TokenInfo> tokens) {
        int street = streetAfterLabeledPair(tokens);
        return street >= 0 && !readsAsStreet(tokens.subList(street, tokens.size()));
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
            if (!isUnitDesignator(t) || i + 1 >= tokens.size()) return StreetEnd.NOT_A_NUMBERED_STREET;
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
        // A floor or a building says that the address may have no unit: "123 - 8 LANE" with "12TH FLOOR"
        boolean unitMayBeMissing = unitKnown || !floor.isEmpty() || !buildings.isEmpty();
        if (withUnitWord == StreetEnd.UNIT || (unitMayBeMissing && withUnitWord == StreetEnd.END_OF_LINE)) {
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
     * is, in order: one with its unit word on the street line ("123 MAIN ST APT 7"); one on a line of its own, of two
     * the first; the first number of a hyphen pair ("5-123 MAIN ST"), which no unit word marks as a unit. The order of
     * the lines does not matter otherwise.
     *
     * <p>When a unit with a unit word replaces the first number of a hyphen pair, the pair is read as a range of street
     * numbers and both go to the street number ("1236-1238 QUEEN PL N" with "RM 710D" gives unit 710D at 1236-1238).
     *
     * @param designator the unit word the value followed
     */
    private void recordUnitFromOwnLine(String value, String designator) {
        if (keepPlace(value, designator)) return;
        if (!builder.build().hasUnitNumber() || unitIsFromBuildingName || unitWithoutWord) {
            builder.unitNumber(unitAsRecorded(value, designator));
            if (unitWithoutWord) {
                giveHyphenPairToStreetNumber();
            }
            unitFromOwnLine = true;
            unitIsFromBuildingName = false;
            unitWithoutWord = false;
        }
    }

    /**
     * Records a unit found on a line that holds more than the unit, normally the street line. It replaces a unit that
     * came from a line of its own. After a hyphen pair on the same line, a unit with a unit word replaces the pair's
     * first number and the pair becomes the street number ("5-123 MAIN ST APT 7" is unit 7 at 5-123).
     *
     * @param designator the unit word the value followed, or null when there was none ("5-123 MAIN ST")
     */
    private void recordUnitFromStreetLine(String value, String designator) {
        if (keepPlace(value, designator)) return;
        builder.unitNumber(unitAsRecorded(value, designator));
        if (designator != null) {
            giveHyphenPairToStreetNumber();
        }
        unitFromOwnLine = false;
        unitIsFromBuildingName = false;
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
        if (line != null) {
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

    /**
     * One unit, floor or building read from a line that holds only those: the unit word, its value, and the tokens it
     * was read from.
     */
    private record UnitPart(String designator, String value, int start, int end) {
        UnitPart(String designator, String value) {
            this(designator, value, 0, 0);
        }
    }

    /**
     * Reads a line that holds only units, or returns null when the line holds anything else. Such a line is one or more
     * unit words, each followed by its value: {@code APT 4}, {@code APT4}, {@code SUITE 200 FLOOR 2}, {@code BLDG 4,
     * UNIT 12}. An ordinal before a floor word counts too ({@code 2ND FLOOR}, {@code 3E ÉTAGE}). Commas between units
     * and at the end of the line are ignored.
     *
     * <p>A building known by its side counts as well ({@code SOUTH TOWER}, {@code TOWER SOUTH}). A hyphen may stand
     * beside a floor or a building ({@code BUILDING 2 - UNIT 5}), but not between two units ({@code APT 4 - UNIT 5}).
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
        if (!canStartWithUnit(tokens.subList(0, end))) return null;
        boolean[] unitStarts = unitStarts(tokens.subList(0, end), 0);

        List<UnitPart> parts = new ArrayList<>();
        // A penthouse word that introduced the next unit word ("PENTHOUSE SUITE 4"); it stays the unit word
        String penthouseAhead = null;
        // Where the unit read now starts: "APT PH 2" starts at APT
        int start = -1;
        int i = 0;
        while (i < end) {
            TokenInfo t = tokens.get(i);
            if (t.type == CanadianAddressParser.COMMA) {
                i++;
                continue;
            }
            if (t.type == CanadianAddressParser.HYPHEN && !parts.isEmpty()) {
                i++; // "2ND FLOOR - SUITE 5"
                continue;
            }
            if (start < 0 || isBuildingPartDesignator(t.text)) start = i; // "UNIT BLDG 2" is BLDG 2
            String floor = floorNumberAt(tokens, i, unitStarts);
            if (floor != null) {
                // "2ND FLOOR": the number comes before the floor word
                parts.add(new UnitPart("FLOOR", floor, start, i + 2));
                penthouseAhead = null;
                start = -1;
                i += 2;
                continue;
            }
            if (isSideBeforeBuilding(tokens, i, unitStarts)) {
                parts.add(new UnitPart(tokens.get(i + 1).text, t.text, i, i + 2));
                start = -1;
                i += 2;
                continue;
            }
            if (t.type != CanadianAddressParser.WORD) return null;
            String word = t.text.toUpperCase();

            if (!isUnitDesignator(t)) {
                // "APT4": unit word and value written together
                UnitSplit joined = tryExtractUnitPrefix(word);
                if (joined == null) return null;
                parts.add(new UnitPart(joined.designator(), stripTrailingDots(joined.unitNumber()), start, i + 1));
                penthouseAhead = null;
                start = -1;
                i++;
                continue;
            }

            boolean wordValueAllowed = WORD_VALUE_DESIGNATORS.contains(stripPeriod(word));
            int valueStart = i + 1;
            int valueEnd = valueStart;
            while (valueEnd < end && !unitStarts[valueEnd]) {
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
                parts.add(new UnitPart(word, stripTrailingDots(tokens.get(valueStart).text), start, end));
                return parts;
            }

            // "BUILDING 2 - UNIT 5": the hyphen is not part of the value
            int next = valueEnd;
            boolean besidePlace =
                    next < end && (isBuildingPartDesignator(word) || startsPlace(tokens, next, unitStarts));
            while (besidePlace && tokens.get(valueEnd - 1).type == CanadianAddressParser.HYPHEN) {
                valueEnd--;
            }
            boolean buildingWord = isBuildingSide(tokens, i) || isBuildingNumberInWords(tokens, i);
            String value = buildingWord && valueEnd == valueStart + 1
                    ? tokens.get(valueStart).text
                    : unitValue(tokens, valueStart, valueEnd, wordValueAllowed);
            if (value == null) return null;
            parts.add(new UnitPart(penthouseAhead != null ? penthouseAhead : word, value, start, valueEnd));
            penthouseAhead = null;
            start = -1;
            i = next;
        }
        return parts.isEmpty() ? null : parts;
    }

    /**
     * False when the first word shows that the line does not hold only units: it is no unit word ({@code APT},
     * {@code APT4}), no number in front of a floor word and no side in front of a building word. This settles most
     * lines without reading the rest of them.
     */
    private static boolean canStartWithUnit(List<TokenInfo> tokens) {
        int first = 0;
        while (first < tokens.size() && tokens.get(first).type == CanadianAddressParser.COMMA) {
            first++;
        }
        if (first == tokens.size()) return false;
        TokenInfo t = tokens.get(first);
        if (isUnitDesignator(t) || tryExtractUnitPrefix(t.text) != null) return true;
        if (first + 1 == tokens.size()) return false;
        String next = withoutPeriods(tokens.get(first + 1));
        return FLOOR_WORDS.contains(next) || isEnglishBuildingWord(next);
    }

    /**
     * For each token of the line from {@code first} on, whether another unit begins there; see {@link #startsUnitPart}.
     * Whether {@code 2 FLOOR} is a floor depends on what follows it, so the line is read from its end to its start:
     * each answer needs only answers that are already there. The result holds for these tokens and no others.
     */
    private static boolean[] unitStarts(List<TokenInfo> tokens, int first) {
        boolean[] unitStarts = new boolean[tokens.size()];
        for (int i = tokens.size() - 1; i >= first; i--) {
            unitStarts[i] = startsUnitPart(tokens, i, unitStarts);
        }
        return unitStarts;
    }

    /**
     * True when the token at {@code i} begins another unit on a unit-only line: a comma, a unit word, "APT4", or a
     * floor number before its floor word ("2ND FLOOR").
     *
     * @param unitStarts the answers for the tokens after {@code i}; the line ends where they end
     */
    private static boolean startsUnitPart(List<TokenInfo> tokens, int i, boolean[] unitStarts) {
        TokenInfo t = tokens.get(i);
        if (t.type == CanadianAddressParser.COMMA) return true;
        if (floorNumberAt(tokens, i, unitStarts) != null || isSideBeforeBuilding(tokens, i, unitStarts)) return true;
        if (t.type != CanadianAddressParser.WORD) return false;
        String word = t.text.toUpperCase();
        return isUnitDesignator(t) || tryExtractUnitPrefix(word) != null;
    }

    /** True when a floor, a building or a department begins at {@code i}. */
    private static boolean startsPlace(List<TokenInfo> tokens, int i, boolean[] unitStarts) {
        TokenInfo t = tokens.get(i);
        if (floorNumberAt(tokens, i, unitStarts) != null || isSideBeforeBuilding(tokens, i, unitStarts)) return true;
        UnitSplit joined = tryExtractUnitPrefix(t.text);
        return isUnitDesignator(t)
                ? isBuildingPartDesignator(t.text)
                : joined != null && isBuildingPartDesignator(joined.designator);
    }

    /**
     * True when the tokens from {@code i} are the end of the line, a comma or another unit, with or without a hyphen in
     * front of it.
     */
    private static boolean endsUnitPart(List<TokenInfo> tokens, int i, boolean[] unitStarts) {
        int end = unitStarts.length;
        int next = i < end && tokens.get(i).type == CanadianAddressParser.HYPHEN ? i + 1 : i;
        return i >= end || (next < end && unitStarts[next]);
    }

    /** True for {@code SOUTH TOWER} and {@code E BLDG}, with nothing after it but other units. */
    private static boolean isSideBeforeBuilding(List<TokenInfo> tokens, int i, boolean[] unitStarts) {
        return i + 1 < unitStarts.length
                && BUILDING_SIDES.contains(withoutPeriods(tokens.get(i)))
                && isEnglishBuildingWord(tokens.get(i + 1).text)
                && endsUnitPart(tokens, i + 2, unitStarts);
    }

    /**
     * Returns the floor as written, {@code 2ND}, when the tokens at {@code i} are a number or an ordinal and a floor
     * word ({@code 2ND FLOOR}, {@code 3E ÉTAGE}, {@code 2 FLOOR}), or null. The floor word must end the line or be
     * followed by a comma or another unit: in {@code APT 5 FLOOR 2} the 5 belongs to APT and the 2 to FLOOR.
     */
    private static String floorNumberAt(List<TokenInfo> tokens, int i, boolean[] unitStarts) {
        if (i + 1 >= unitStarts.length || tokens.get(i + 1).type != CanadianAddressParser.WORD) return null;
        if (!FLOOR_WORDS.contains(stripPeriod(tokens.get(i + 1).text.toUpperCase()))) return null;
        if (!endsUnitPart(tokens, i + 2, unitStarts)) return null;

        TokenInfo t = tokens.get(i);
        boolean ordinal = t.type == CanadianAddressParser.ALPHANUMERIC
                && ORDINAL.matcher(t.text.toUpperCase()).matches();
        return t.type == CanadianAddressParser.NUMBER || ordinal ? t.text : null;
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

    /** True for {@code TOUR EST} and {@code TOWER SOUTH}: a building word and the side that names it. */
    private static boolean isBuildingSide(List<TokenInfo> tokens, int i) {
        return isBuildingWord(tokens.get(i).text) && BUILDING_SIDES.contains(withoutPeriods(tokens.get(i + 1)));
    }

    /** True for {@code TOWER ONE} and {@code TOWER II}. */
    private static boolean isBuildingNumberInWords(List<TokenInfo> tokens, int i) {
        return isBuildingWord(tokens.get(i).text) && BUILDING_NUMBERS_IN_WORDS.contains(tokens.get(i + 1).text);
    }

    /** True for {@code TOUR EST}: a tower and the side that names it. */
    private static boolean isTowerSide(List<TokenInfo> tokens, int i) {
        return stripPeriod(tokens.get(i).text).equals("TOUR")
                && i + 1 < tokens.size()
                && TOWER_SIDES.contains(tokens.get(i + 1).text);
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
        if (streetAfterLabeledPair(tokens) >= 0) return true; // "UNIT 5-123 MAIN ST"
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
        return i >= 0
                && i < tokens.size()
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
        if (tokens.get(i).type == CanadianAddressParser.NUMBER) return true; // digits only, so no ordinal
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

    /**
     * Records the lines before the region line. A company's name says nothing about the other lines and is left out.
     */
    private void noteLinesBeforeRegion(List<LineTokens> lines, int regionLineIndex) {
        linesBeforeRegion.clear();
        numberLine = null;
        firstLine = lines.get(0).tokens;
        for (int i = 0; i < regionLineIndex; i++) {
            if (!isCompanyName(lines.get(i).tokens)) linesBeforeRegion.add(lines.get(i).tokens);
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
        // of its own ("SUITE 2" above "100 KING ST W SUITE 500") is replaced by the one after the street. So is
        // the first number of a hyphen pair ("5-123 MAIN ST APT 7").
        boolean unitWanted = !builder.build().hasUnitNumber() || unitFromOwnLine || unitWithoutWord;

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
            extractTrailingUnit(words, unitWordsOf(tokens));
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
     * Records the unit written after the street. When the words give more than one ("APT 2 SUITE 9"), the first is
     * kept.
     */
    private void recordUnitFromStreetLine(List<UnitPart> parts) {
        parts.stream()
                .filter(part -> !keepPlace(part.value, part.designator))
                .findFirst()
                .ifPresent(unit -> recordUnitFromStreetLine(unit.value, unit.designator));
    }

    /** The unit words of a line as written, for the search in its street words, which are text and no longer tokens. */
    private static Set<String> unitWordsOf(List<TokenInfo> tokens) {
        return tokens.stream()
                .filter(AddressComponentVisitor::isUnitDesignator)
                .map(TokenInfo::text)
                .collect(Collectors.toSet());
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
        boolean[] unitStarts = unitStarts(tokens, startIdx);
        boolean streetWordSeen = false;
        // The index of the last unit word known to be part of the street's name
        int nameWord = -1;
        for (int k = startIdx; k < tokens.size(); k++) {
            TokenInfo t = tokens.get(k);
            if (streetWordSeen && t.type != CanadianAddressParser.COMMA && unitStarts[k]) {
                List<String> street = streetWordsBefore(tokens, startIdx, k);
                // "123 MAIN ST SOUTH TOWER" has a whole street in front of the side, "123 MAIN SOUTH TOWER" may not.
                // A letter is the street's direction: "123 MAIN ST W TOWER SUITE 4". No unit is looked for in the
                // words in front: one that starts there and goes on to the end of the line was found before this.
                boolean sideOfName = isSideBeforeBuilding(tokens, k, unitStarts)
                        && (isSingleLetter(withoutPeriods(t)) || !isWrittenLikeStreet(street));
                if (!isStreetBeforeUnit(street) || sideOfName || isLastWordOfName(tokens, k, street, unitStarts)) {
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
     * @param unitStarts from {@link #unitStarts}, for these tokens
     */
    private static boolean isLastWordOfName(List<TokenInfo> tokens, int k, List<String> street, boolean[] unitStarts) {
        TokenInfo t = tokens.get(k);
        if (t.type != CanadianAddressParser.WORD) return false;
        if (!NAME_ENDING_UNIT_WORDS.contains(t.text.toUpperCase())) return false;
        int next = k + 1;
        while (next < tokens.size() && isCommaOrHyphen(tokens.get(next))) {
            next++;
        }
        if (next >= tokens.size() || !unitStarts[next]) return false;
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
        if (last != nameWord && before.type == CanadianAddressParser.WORD && isUnitDesignator(before)) {
            return true;
        }
        List<String> words = new ArrayList<>(street);
        takeStreetDirection(words);
        return words.size() >= 3 && findTrailingUnit(words, unitWordsOf(tokens)) != null;
    }

    /**
     * Looks for a unit after the street type with {@link #findTrailingUnit} and, when there is one, records it and
     * takes its words, and the direction before them, off the street words. This is the search used when
     * {@link #unitStartAfterStreet} finds no end of the line that reads whole as a unit-only line.
     */
    private void extractTrailingUnit(List<String> words, Set<String> unitWords) {
        TrailingUnit unit = findTrailingUnit(words, unitWords);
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
     *
     * @param unitWords the unit words of the line, from {@link #unitWordsOf}
     */
    private static TrailingUnit findTrailingUnit(List<String> words, Set<String> unitWords) {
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
            if (unitWords.contains(possibleDesignator)) {
                if (directionFound == null
                        && isTypeWordInsideName(words, streetTypeIdx)
                        && isSteForSainte(possibleDesignator, words.get(afterType + 1), unitWords)) {
                    // "CH DE LA COTE STE CATHERINE": COTE is part of the street name, and the name goes on.
                    // After a direction the name is over, so "AV DU PARC O STE ANNE" is not read this way.
                    return null;
                }
                int valueFrom = afterType + 1;
                if (valueFrom + 1 < words.size()
                        && unitWords.contains(words.get(valueFrom).toUpperCase())) {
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
    private static final Pattern FRENCH_ORDINAL =
            Pattern.compile("\\d+(E|È|ER|RE|ERE|ÈRE|IERE|IÈRE|EME|ÈME|IEME|IÈME)");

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
    private static boolean isSteForSainte(String unitWord, String next, Set<String> unitWords) {
        if (!stripPeriod(unitWord.toUpperCase()).equals("STE")) return false;
        String value = stripTrailingDots(next);
        if (value.chars().anyMatch(Character::isDigit)) return false;
        return !isUnitValueWord(value) && !unitWords.contains(next.toUpperCase());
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
     *
     * <p>Wherever the type is set, its {@link StreetTypePosition} is set with it, so the address can be printed as it
     * was written.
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
                    builder.streetTypePosition(StreetTypePosition.IN_NAME);
                    builder.streetName(String.join(" ", words));
                    return;
                }

                builder.streetType(normalized != null ? normalized : firstWord);
                builder.streetTypePosition(StreetTypePosition.BEFORE_NAME);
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
            builder.streetTypePosition(StreetTypePosition.AFTER_NAME);
            builder.streetDirection(precedingWord);
            builder.streetName(String.join(" ", words.subList(0, words.size() - 2)));
            return;
        }

        // ---- Rule 2 / Default: standard English pattern ----
        // Last word is the type, everything before is the name.
        // This also covers two consecutive street types (e.g., "PARK DRIVE"),
        // where the last one wins as the type and the first is part of the name.
        builder.streetType(normalizedLast);
        builder.streetTypePosition(StreetTypePosition.AFTER_NAME);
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
    }

    private void interpretPoBoxLine(List<TokenInfo> tokens) {
        int words = tokens.get(0).text.equals("CASE") ? 2 : 1;
        while (words < tokens.size() && PO_BOX_KEYWORDS.contains(tokens.get(words).text)) words++;
        JoinedBoxValue joined = joinedBoxValue(tokens, words);
        String value = joined.value;
        boolean shortPrefix = words == 1 && !tokens.get(0).text.equals("BOX");
        // PO BOX12 is PO BOX 12, but PO BOX BOX12 has an explicit box word already.
        if (shortPrefix && value.startsWith("BOX") && value.substring(3).chars().anyMatch(Character::isDigit)) {
            value = value.substring(3);
            shortPrefix = false;
        }
        int station = stationBoundary(value);
        String number = station >= 0 ? value.substring(0, station) : value;
        if (shortPrefix
                && station < 0
                && ALPHANUMERIC_BOX_NUMBER.matcher(number).matches()
                && joined.next < tokens.size()
                && isOrdinaryWord(tokens.get(joined.next))
                && !hasDigit(tokens.get(joined.next))
                && !isStationWord(tokens.get(joined.next))) {
            // CP B12 HOLDINGS LTD is a name, not another box number.
            typeOfLineLikeName = AddressType.POSTAL_BOX;
            return;
        }
        if (!number.matches("[0-9]+")
                && !(number.replace("-", "").length() <= 5
                        && ALPHANUMERIC_BOX_NUMBER.matcher(number).matches())) {
            number = firstNumberBeforeStation(tokens, words);
        }
        if (!number.isEmpty()) builder.postalBoxNumber(number);
        else noteLineWithoutNumber(AddressType.POSTAL_BOX, tokens, words);
    }

    private record JoinedBoxValue(String value, int next) {}

    /**
     * Collects a contiguous value immediately after the box words. The lexer may return several tokens for
     * {@code 12-B}; use their positions so separate words such as {@code 12 B} and {@code B 12} stay separate.
     */
    private static JoinedBoxValue joinedBoxValue(List<TokenInfo> tokens, int start) {
        if (start >= tokens.size() || !isBoxNumberPart(tokens.get(start).text)) {
            return new JoinedBoxValue("", start);
        }
        StringBuilder value = new StringBuilder(tokens.get(start).text);
        int next = start + 1;
        while (next < tokens.size()) {
            TokenInfo token = tokens.get(next);
            if (!areAdjacent(tokens.get(next - 1), token) || !isBoxNumberPart(token.text)) break;
            value.append(token.text);
            next++;
        }
        return new JoinedBoxValue(value.toString(), next);
    }

    /** A period belongs to the joined text only when recognizing a station word, such as {@code B12-STN.}. */
    private static boolean isBoxNumberPart(String text) {
        return BOX_NUMBER_PART.matcher(text).matches()
                || (text.contains(".")
                        && BOX_NUMBER_PART.matcher(text.replace(".", "")).matches()
                        && stationBoundary(text) >= 0);
    }

    /**
     * Position of the station suffix (including its preceding hyphen), or -1 if there is none. A station identifier may
     * be followed by digits without a space, as in {@code STN5} and {@code B12-STN-5}.
     */
    private static int stationBoundary(String value) {
        int start = 0;
        for (String part : value.split("-", -1)) {
            String word = part.replace(".", "");
            for (String station : STATION_WORDS) {
                if (word.startsWith(station)
                        && word.substring(station.length()).chars().allMatch(c -> c >= '0' && c <= '9')) {
                    return Math.max(0, start - 1);
                }
            }
            start += part.length() + 1;
        }
        return -1;
    }

    /** The existing first-number reading, but a station's number never belongs to the box or rural route. */
    private static String firstNumberBeforeStation(List<TokenInfo> tokens, int start) {
        for (int i = start; i < tokens.size(); i++) {
            TokenInfo token = tokens.get(i);
            if (stationBoundary(token.text) >= 0) break;
            if (token.type == CanadianAddressParser.NUMBER) return token.text;
        }
        return "";
    }

    private void interpretRuralRouteLine(List<TokenInfo> tokens) {
        int words = ruralRoutePrefixLength(tokens);
        String number = firstNumberBeforeStation(tokens, words);
        if (!number.isEmpty()) builder.ruralRoute(number);
        else noteLineWithoutNumber(AddressType.RURAL_ROUTE, tokens, words);
    }

    /**
     * Notes the delivery type of a box or route line that gives no number: {@code PO BOX}, {@code PO BOX STN 5},
     * {@code CP SUCC A}. A line that goes on with an ordinary word can be a name ({@code CP HOTELS}, {@code RR SMITH}),
     * so it counts only when the address has no other delivery line.
     *
     * @param words how many tokens the box or route words at the start of the line take
     */
    private void noteLineWithoutNumber(AddressType type, List<TokenInfo> tokens, int words) {
        int next = words;
        while (next < tokens.size() && isPunctuation(tokens.get(next))) next++;
        boolean likeName = next < tokens.size()
                && withoutPeriods(tokens.get(next)).length() > 1
                && !hasDigit(tokens.get(next))
                && stationBoundary(tokens.get(next).text) < 0;
        if (likeName) typeOfLineLikeName = type;
        else deliveryTypes.add(type);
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

    private static boolean isCareOfLine(List<TokenInfo> tokens) {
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
            if (!sb.isEmpty() && !wasJoined(tokens, i)) sb.append(" ");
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
        if (isUnitDesignator(tokens.get(0))) return hasStreetNumberAfterLeadingUnit(tokens);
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
     * {@code 4-123}, {@code 123 APT 4}, {@code 123-UNIT F}, {@code UNIT B, 123}). The caller has ruled out a line that
     * holds only units.
     */
    private static boolean isNumberWithoutStreet(List<TokenInfo> tokens) {
        if (isCivicNumberSegment(tokens) || isUnitThenNumber(tokens)) return true;
        int unit = 1;
        while (unit < tokens.size() && isPunctuation(tokens.get(unit))) {
            unit++;
        }
        return isNumberToken(tokens, 0) && unitOnlyLine(tokens.subList(unit, tokens.size())) != null;
    }

    /** True for {@code UNIT B, 123} and {@code UNIT B 123}: a unit and then a street number. */
    private static boolean isUnitThenNumber(List<TokenInfo> tokens) {
        int number = tokens.size() - 1;
        return number > 1
                && isStreetNumberToken(tokens, number)
                && tokens.get(number - 1).type != CanadianAddressParser.HYPHEN
                && unitOnlyLine(tokens.subList(0, number)) != null;
    }

    /**
     * True when a line that starts with a number is a street and not a name that starts with one: {@code 100 KING ST W}
     * and {@code A-100 KING ST W}, not {@code 24 HOUR PET CENTRE} or {@code A1 AUTO PARTS}. A street that a name could
     * be as well is not certain ({@code 2200 KINGSWAY}, {@code 123 MAPLE COURT}). With a letter in front, the first
     * line of the address is not certain either: it is read as the addressee.
     */
    private boolean isCertainlyNumberedStreet(List<TokenInfo> tokens) {
        boolean numbered = isNumberedStreetLine(tokens)
                || (UNIT_JOINED_TO_NUMBER.matcher(tokens.get(0).text).matches() && tokens != firstLine);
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
        return isWrittenLikeStreet(streetWordsBefore(tokens, 0, unitStart > 0 ? unitStart : tokens.size()));
    }

    /**
     * True when the words are written like a street, by the rules of {@link #readsAsStreet}, with no unit after it.
     *
     * @param street the street words; they are not changed
     */
    private static boolean isWrittenLikeStreet(List<String> street) {
        List<String> words = new ArrayList<>(street);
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

    /** True when a line starts with a number, alone or joined to a unit ({@code A-655}). */
    private static boolean startsWithNumber(List<TokenInfo> tokens) {
        return hasDigit(tokens.get(0));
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
                    if (i != 0 || !isUnitDesignator(t)) return false;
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
     * Joins the lines that give the city, the province, the postal code and the country into one, the last line of the
     * result. Each but the city has a form of its own, so they are found from the end whatever the breaks between them:
     * {@code CALGARY} / {@code AB} / {@code T6L 3B7} / {@code CANADA}.
     */
    private List<LineTokens> joinRegionLines(List<LineTokens> lines) {
        int start = regionStart(lines.stream().map(LineTokens::tokens).toList());
        if (start < 0) {
            // No province and no postal code: the city is the last line, above the country
            start = isCountryLine(lines.get(lines.size() - 1)) ? lines.size() - 2 : lines.size() - 1;
        }
        // "123 MAIN ST, CALGARY" above "AB T6L 3B7": the city is the last part of the line above
        RegionWords region = regionWords(joinLines(lines.subList(start, lines.size())).tokens);
        boolean cityMissing = region.words.isEmpty();
        if (start > 0 && cityMissing) {
            List<TokenInfo> above = lines.get(start - 1).tokens;
            int comma = above.size() - 1;
            while (comma >= 0 && (above.get(comma).type != CanadianAddressParser.COMMA || comma == above.size() - 1)) {
                comma--;
            }
            List<TokenInfo> last = above.subList(comma + 1, above.size());
            // Once the province is known, "QUÉBEC" is the city
            boolean quebec = region.province && Set.of("QUEBEC", "QUÉBEC").contains(buildTextOf(last));
            boolean city =
                    comma > 0 && (quebec || canBeCity(regionWords(last).words, List.of(above.subList(0, comma))));
            if (city
                    && splitAtCommas(joinLines(lines.subList(start - 1, lines.size())), lines.subList(0, start - 1))
                            != null) start--;
        }
        List<LineTokens> result = new ArrayList<>(lines.subList(0, start));
        result.add(joinLines(lines.subList(start, lines.size())));
        return result;
    }

    /**
     * Joins a line that gives only a street number to the street straight below it: {@code 123} above {@code 102 AVE},
     * which is a street and not a number on {@code AVE}, and above {@code MAIN ST}. When another line gives a street
     * with its number, {@code JANE LANE} below {@code 123} is a name and is left alone.
     */
    private List<LineTokens> joinNumberToStreetBelow(List<LineTokens> lines) {
        long streets = lines.subList(0, lines.size() - 1).stream()
                .filter(l -> !l.tokens.isEmpty())
                .filter(l -> afterStreetNumber(l.tokens) >= 0 && !isNumberWithoutStreet(l.tokens))
                .count();
        boolean otherStreet = streets > 0;
        List<LineTokens> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            List<TokenInfo> number = lines.get(i).tokens;
            // "UNIT 5-123" can itself be a compound unit. Join it only to a street without a number: "MAIN ST", or a
            // numbered street such as "12TH AVE", which is then the one line counted as a street.
            if (i + 2 < lines.size() && number.size() == 4 && startsWithUnitWordAndPair(number)) {
                List<TokenInfo> below = lines.get(i + 1).tokens;
                LineTokens joined = joinLines(lines.subList(i, i + 2));
                boolean street = isNumberToken(below, 0)
                        ? streets == 1 && streetAfterLabeledPair(joined.tokens) >= 0
                        : !otherStreet && canBeNameLine(below) && readsAsStreet(below);
                if (street) {
                    result.add(joined);
                    i++;
                    continue;
                }
            }
            boolean joins = false;
            if (i + 2 < lines.size() && isStreetNumberAlone(number)) {
                List<TokenInfo> below = lines.get(i + 1).tokens;
                joins = isNumberedStreetAlone(below)
                        || (!otherStreet
                                && isNumberThenOrdinal(
                                        number, below, i + 3 < lines.size() ? lines.get(i + 2).tokens : List.of()))
                        || (!otherStreet && isOneStreetNumber(number) && canBeNameLine(below) && readsAsStreet(below));
            }
            result.add(joins ? joinNumberToStreet(number, lines.get(++i).tokens) : lines.get(i));
        }
        return result;
    }

    /** True for {@code 123}, {@code 4-123}, {@code 123 APT 4} and {@code UNIT B, 123}, but not for {@code 1905, 25}. */
    private static boolean isOneStreetNumber(List<TokenInfo> tokens) {
        return tokens.size() == 1
                || isUnitThenNumber(tokens)
                || !isCivicNumberSegment(tokens)
                || (tokens.size() == 3
                        && tokens.stream()
                                        .filter(t -> t.type == CanadianAddressParser.NUMBER)
                                        .count()
                                == 2
                        && tokens.get(1).type == CanadianAddressParser.HYPHEN);
    }

    /**
     * True for a street number, with or without a unit in front, and nothing that would be read as a street:
     * {@code 123}, {@code 123 1/2}, {@code 4-123}, {@code APT 4 5-123}. Not {@code 416-555-1234} or {@code 123 APT 4},
     * whose last part would become the street's name.
     */
    private static boolean isOnlyStreetNumber(List<TokenInfo> tokens) {
        return matchesAfterUnit(tokens, ONLY_STREET_NUMBER);
    }

    /**
     * True for a street number and then the number that is the street's name, with or without a unit in front:
     * {@code 10123 99A}, {@code 123 100}, {@code 10123 - 21ST}, {@code APT 4 10123 99A}. Not {@code 416-555-1234} or
     * {@code 123 1/2}.
     */
    private static boolean isNumberThenNumber(List<TokenInfo> tokens) {
        return matchesAfterUnit(tokens, NUMBER_THEN_NUMBER);
    }

    /**
     * True when a part that holds more than units matches the pattern, whole or after the unit in front of it.
     *
     * @param pattern one that holds only numbers, hyphens and slashes, with a space between tokens
     */
    private static boolean matchesAfterUnit(List<TokenInfo> tokens, Pattern pattern) {
        // A match goes to the end of the part, so it starts after the last token of any other kind
        int first = tokens.size();
        while (first > 0 && isNumberHyphenOrSlash(tokens.get(first - 1))) {
            first--;
        }
        String numbers = buildTextOf(tokens.subList(first, tokens.size()));
        Matcher matcher = pattern.matcher(numbers);
        int start = 0;
        for (int i = first; i < tokens.size(); i++) {
            boolean matches = matcher.region(start, numbers.length()).matches()
                    && (i == 0
                            || (tokens.get(i - 1).type != CanadianAddressParser.HYPHEN
                                    && unitOnlyLine(tokens.subList(0, i)) != null));
            if (matches) return unitOnlyLine(tokens) == null;
            start += tokens.get(i).text.length() + 1;
        }
        return false;
    }

    /** True for a hyphen, a slash and a token that starts with a digit: {@code 123}, {@code 99A}, {@code 21ST}. */
    private static boolean isNumberHyphenOrSlash(TokenInfo token) {
        return token.type == CanadianAddressParser.NUMBER
                || token.type == CanadianAddressParser.ALPHANUMERIC
                || token.type == CanadianAddressParser.HYPHEN
                || token.type == CanadianAddressParser.SLASH;
    }

    /**
     * True for a line that gives a street number and something after it: {@code 123 MAIN ST}, {@code 123 BROADWAY},
     * {@code 123 APT 4}, {@code APT 394 QUEEN ST}. A number alone in another part is then not the street's number.
     */
    private boolean givesNumberAndMore(List<TokenInfo> tokens) {
        if (isCompanyName(tokens) || unitOnlyLine(tokens) != null || isOnlyStreetNumber(tokens)) return false;
        if (afterStreetNumber(tokens) >= 0) return true;
        // The number after a unit word is the street's: "APT 394 QUEEN ST", "PH01-2511 BLOOR ST W"
        StreetForm form = streetForm(tokens);
        return form == StreetForm.UNIT_WORD_AND_STREET
                || (form == StreetForm.UNIT_AND_TEXT && isUnitDesignator(tokens.get(0)));
    }

    /**
     * True when a number and the box, route or general delivery after it are two parts: {@code 123, PO BOX 100}. They
     * stay one part after {@code 100 KING ST W}, because a number on a line of its own would replace the 100.
     */
    private boolean isBoxAfterNumber(List<TokenInfo> box, List<TokenInfo> number, List<LineTokens> before) {
        boolean onePart = isStreetNumberAlone(number) && before.stream().anyMatch(l -> givesNumberAndMore(l.tokens));
        return isBoxRouteOrGeneralDelivery(box) && isClearlyDeliveryLine(box) && !onePart;
    }

    /** Joins a line that gives only a street number to its street. A unit after the number goes after the street. */
    private LineTokens joinNumberToStreet(List<TokenInfo> number, List<TokenInfo> street) {
        // "4-123", "2ND FLOOR 123" and "UNIT B, 123" end with the number, "123 APT 4" starts with it
        boolean numberLast = isCivicNumberSegment(number)
                || startsWithOrdinalFloor(number)
                || isOnlyStreetNumber(number)
                || isUnitThenNumber(number);
        int end = numberLast ? number.size() : 1;
        List<TokenInfo> tokens = new ArrayList<>(number.subList(0, end));
        tokens.addAll(street);
        tokens.addAll(number.subList(end, number.size()));
        return new LineTokens(tokens, buildText(tokens));
    }

    private LineTokens joinLines(List<LineTokens> lines) {
        List<TokenInfo> tokens = new ArrayList<>();
        lines.forEach(l -> tokens.addAll(l.tokens));
        return new LineTokens(tokens, buildText(tokens));
    }

    /** What a part of the address says about the region: its other words, and whether it gives a postal code. */
    private record RegionWords(List<TokenInfo> words, boolean postalCode, boolean province) {}

    /** Takes the postal code, the country and a province that stands alone off the tokens. */
    private RegionWords regionWords(List<TokenInfo> tokens) {
        List<TokenInfo> words = new ArrayList<>();
        boolean postalCode = false;
        for (int i = 0; i < tokens.size(); i++) {
            TokenInfo t = tokens.get(i);
            int length = postalCodeLength(tokens, i);
            if (length > 0) {
                postalCode = true;
                i += length - 1;
            } else if (t.type != CanadianAddressParser.COMMA) {
                words.add(t);
            }
        }
        if (!words.isEmpty() && COUNTRY_KEYWORDS.contains(words.get(words.size() - 1).text)) {
            words.remove(words.size() - 1);
        }
        boolean province = isProvince(words);
        return new RegionWords(province ? List.of() : words, postalCode, province);
    }

    /** How many tokens, from {@code i} on, are a postal code: 0 for none, up to 3 for {@code T2P 1 J9}. */
    private int postalCodeLength(List<TokenInfo> tokens, int i) {
        if (tokens.get(i).type == CanadianAddressParser.POSTAL_CODE) return 1;
        if (!isFSA(tokens.get(i).text)) return 0;
        if (i + 1 < tokens.size() && isLDU(tokens.get(i + 1).text)) return 2;
        return i + 2 < tokens.size() && isLDU(tokens.get(i + 1).text + tokens.get(i + 2).text) ? 3 : 0;
    }

    /** True when the tokens hold more than provinces, postal codes and a country. */
    private boolean hasCityWords(List<TokenInfo> tokens) {
        return !regionWords(tokens).words.isEmpty();
    }

    private static boolean isProvince(List<TokenInfo> words) {
        String text = buildTextOf(words);
        return PROVINCE_CODES.contains(text)
                || PROVINCE_NAMES.containsKey(text)
                || (text.endsWith(".") && PROVINCE_NAMES.containsKey(text.substring(0, text.length() - 1)));
    }

    /**
     * The part where the city starts, read from the end. Parts that hold only the country, the postal code or the
     * province are passed over ({@code TORONTO, ON, M5V 2Y7, CANADA}); the next one up is the city unless it is clearly
     * something else. -1 when no part gives a province or a postal code.
     */
    private int regionStart(List<List<TokenInfo>> parts) {
        boolean province = false;
        boolean postalCode = false;
        for (int i = parts.size() - 1; i >= 0; i--) {
            RegionWords part = regionWords(parts.get(i));
            // Once the province is known, "QUÉBEC" is the city
            boolean city =
                    part.province && province && Set.of("QUEBEC", "QUÉBEC").contains(buildTextOf(parts.get(i)));
            if (city) return i;
            if (part.words.isEmpty()) {
                province |= part.province;
                postalCode |= part.postalCode;
                continue;
            }
            List<TokenInfo> words = part.words;
            boolean endsWithProvince =
                    IntStream.range(1, words.size()).anyMatch(j -> isProvince(words.subList(j, words.size())));
            if (part.postalCode || (endsWithProvince && !province)) return i;
            if (!province && !postalCode) return -1;
            return canBeCity(words, parts.subList(0, i)) ? i : i + 1;
        }
        return 0;
    }

    /**
     * True for words that can be the city because of where they stand: straight before the province or the postal code.
     * A street, a box, a unit, a company's name and the like are not the city.
     */
    private boolean canBeCity(List<TokenInfo> words, List<List<TokenInfo>> above) {
        if (words.isEmpty()) return false;
        // "100 MILE HOUSE" and "108 MILE RANCH" are the only places whose name starts with a number
        if (hasDigit(words.get(0))) return buildTextOf(words).matches("\\d+ MILE (HOUSE|RANCH).*");
        if (floorInWords(words) != null) return false;
        // "RM OF DUNDURN": a unit word with no unit after it
        boolean unitWordOnly = isUnitDesignator(words.get(0)) && startingUnit(words) == null;
        if (!canBeNameLine(words) && !unitWordOnly) return false;
        if (COMPANY_ENDINGS.contains(withoutPeriods(words.get(words.size() - 1)))) return false;
        if (isBuildingName(words)) return false;
        if (isStationWord(words.get(0))) return false;
        // "MAIN ST" is the street when nothing above it is, and after a number on its own
        boolean delivered = above.stream()
                .anyMatch(l -> isBoxRouteOrGeneralDelivery(l)
                        || isNumberThenNumber(l)
                        || (afterStreetNumber(l) >= 0 && !isNumberWithoutStreet(l) && !isCompanyName(l)));
        return delivered || !readsAsStreet(words);
    }

    /**
     * True for {@code FIRST CANADIAN PLACE}, and not for {@code CARLETON PLACE}, which is a town. Towns are found
     * whether {@code CENTRE} is written {@code CENTER} or the other way.
     */
    private static boolean isBuildingName(List<TokenInfo> tokens) {
        if (isFrenchBuildingName(tokens)) return true;
        return tokens.size() > 1
                && BUILDING_NAME_ENDINGS.contains(withoutPeriods(tokens.get(tokens.size() - 1)))
                && !PLACES_NAMED_LIKE_BUILDINGS.contains(placeKey(buildTextOf(tokens)));
    }

    /**
     * True for {@code TOUR DES PINS} and {@code ÉDIFICE LAFONTAINE}, not for {@code TOUR A} or for a street such as
     * {@code TOUR HILL RD}.
     */
    private static boolean isFrenchBuildingName(List<TokenInfo> tokens) {
        if (tokens.size() < 2 || !isFrenchBuildingWord(tokens.get(0).text) || isUnitDesignator(tokens.get(0)))
            return false;
        // "TOUR PETITE COUR" is a tower: COUR is a French type, which goes before a street's name
        boolean englishStreet = stripPeriod(tokens.get(0).text).equals("TOUR")
                && readsAsStreet(tokens)
                && tokens.stream().noneMatch(t -> isFrenchStreetType(withoutPeriods(t)));
        return tokens.get(1).type == CanadianAddressParser.WORD && !englishStreet;
    }

    /**
     * The town's name as {@link #PLACES_NAMED_LIKE_BUILDINGS} spells it: {@code HOLLAND CENTER} gives HOLLAND CENTRE.
     */
    private static String placeKey(String name) {
        return name.replaceAll("\\bCENTER\\b", "CENTRE");
    }

    /**
     * True for {@code 102 AVE}, {@code 21ST AVENUE NW} and {@code 8E RUE}: a numbered street that still needs its
     * street number. After an ordinal any street type counts, and a second one may follow ({@code 8TH LINE ROAD}).
     * After a French ordinal and type the name may go on: {@code 2E RUE MAPLE}, {@code 10E RANG DE MAPLE}. A plain
     * number needs a French type or one that numbered streets use, and nothing after it but a direction and a unit:
     * {@code 14 RUE}, not {@code 7 AVENUE DU MAPLE}, where 7 may be the street number.
     */
    private boolean isNumberedStreetAlone(List<TokenInfo> tokens) {
        if (tokens.size() < 2 || !isNumberToken(tokens, 0)) return false;
        String number = tokens.get(0).text;
        int typeAt = 1;
        // "6 E AVENUE" and "6 È. AVENUE", not the second half of "12,345 8E AVENUE"
        String suffix = withoutPeriods(tokens.get(1));
        if (!hasDigit(tokens.get(1)) && FRENCH_ORDINAL.matcher(number + suffix).matches()) {
            number += suffix;
            typeAt++;
        }
        while (typeAt < tokens.size() && tokens.get(typeAt).type == CanadianAddressParser.DOT) {
            typeAt++;
        }
        if (typeAt == tokens.size()) return false;
        String type = withoutPeriods(tokens.get(typeAt));
        boolean ordinal = ORDINAL.matcher(number).matches();
        boolean frenchType = isFrenchStreetType(type);
        if (!NUMBERED_STREET_TYPES.contains(type) && !frenchType && !(ordinal && isStreetType(type))) return false;
        if (FRENCH_ORDINAL.matcher(number).matches() && frenchType) return !isCompanyName(tokens);
        int end = typeAt + 1;
        if (ordinal && end < tokens.size() && isStreetType(withoutPeriods(tokens.get(end)))) end++;
        while (end < tokens.size()
                && (isPunctuation(tokens.get(end)) || DIRECTIONS.contains(withoutPeriods(tokens.get(end))))) {
            end++;
        }
        return end == tokens.size() || unitOnlyLine(tokens.subList(end, tokens.size())) != null;
    }

    /**
     * True for a street number and then {@code 21ST} or {@code 2E} on its own, a numbered street without its type. Not
     * when the type is in the part after it, as in {@code 123, 28TH, AVENUE}, and not after a floor ({@code 1ST FL N}).
     *
     * @param number a part or line with a street number and no street
     * @param after the part or line after the ordinal, empty when that is the city
     */
    private boolean isNumberThenOrdinal(List<TokenInfo> number, List<TokenInfo> ordinal, List<TokenInfo> after) {
        return !startsWithOrdinalFloor(number)
                && ordinal.size() == 1
                && ORDINAL.matcher(ordinal.get(0).text).matches()
                && (after.isEmpty() || !looksLikeStreetLine(after));
    }

    /**
     * The part that is the street when no part gives a street number: one that reads like a street ({@code MAIN ST}),
     * or else one with a street-type word ({@code VICTORIA SQUARE}). Null when there is none.
     */
    private List<TokenInfo> streetWithoutNumber(List<LineTokens> parts) {
        List<List<TokenInfo>> streets = parts.stream()
                .map(LineTokens::tokens)
                .filter(p -> canBeNameLine(p) && looksLikeStreetLine(p))
                .toList();
        return streets.stream()
                .filter(AddressComponentVisitor::readsAsStreet)
                .findFirst()
                .orElse(streets.isEmpty() ? null : streets.get(0));
    }

    /**
     * Splits a line above the region at its commas when it holds a name and a street or a box, as if each part were on
     * its own line: {@code ACME WIDGETS, 123 MAIN ST} and {@code 123 MAIN ST, ACME WIDGETS}. Parts that hold only units
     * may sit between them. The street needs its number and no French street type, since a French street may go on
     * after a comma ({@code 123 AVE, DE L'ACADÉMIE}). Null for any other line, so {@code SMITH, JOHN} stays one name.
     *
     * <p>After a building's name the street may be French, and the comma may be missing: {@code TOUR MAPLE 123 AVENUE
     * DES PINS}.
     */
    private List<LineTokens> splitNameFromDelivery(LineTokens line) {
        int number = streetNumberAfterFrenchBuilding(line.tokens);
        if (number > 0) {
            int nameEnd = line.tokens.get(number - 1).type == CanadianAddressParser.COMMA ? number - 1 : number;
            return Stream.of(line.tokens.subList(0, nameEnd), line.tokens.subList(number, line.tokens.size()))
                    .map(p -> new LineTokens(p, buildText(p)))
                    .toList();
        }
        List<List<TokenInfo>> parts = partsBetweenCommas(line.tokens);
        boolean name = false;
        boolean delivery = false;
        for (List<TokenInfo> part : parts) {
            // "GD, STN A" and "5-123 AVENUE, N" are one line
            boolean directions = part.stream().allMatch(t -> DIRECTIONS.contains(withoutPeriods(t)));
            if (directions || isStationWord(part.get(0))) return null;
            int street = afterStreetNumber(part);
            if (street > 0 && readsAsStreet(part.subList(street, part.size()))) {
                // "123 AVE, DE L'ACADÉMIE" and "123 RUE ST, JACQUES": a French street may go on after a comma
                if (part.stream().anyMatch(t -> isFrenchStreetType(withoutPeriods(t)))) return null;
                delivery = true;
            } else if (isBoxRouteOrGeneralDelivery(part) && isClearlyDeliveryLine(part)) {
                delivery = true;
            } else if (unitOnlyLine(part) == null) {
                if (!isNamePart(part)) return null;
                name = true;
            }
        }
        if (!name || !delivery) return null;
        return parts.stream().map(p -> new LineTokens(p, buildText(p))).toList();
    }

    /** Where the street number stands in {@code TOUR MAPLE, 123 AVENUE DES PINS}, or -1. */
    private static int streetNumberAfterFrenchBuilding(List<TokenInfo> tokens) {
        for (int i = 2; i + 1 < tokens.size(); i++) {
            if (!isNumberToken(tokens, i)) continue;
            boolean streetFollows = readsAsStreet(tokens.subList(i + 1, tokens.size()));
            return streetFollows && isFrenchBuildingName(tokens.subList(0, i)) ? i : -1;
        }
        return -1;
    }

    /**
     * True for a part between commas that can only be a name: words with no digit, not starting with a unit word or a
     * direction, and with no street type unless they end like a building ({@code SMITH & JONES TOWER}). {@code EAST
     * TOWER}, {@code RTE 8}, {@code AUGUSTINE DR} and {@code MARKHAM ON CANADA} after a street are not.
     */
    private boolean isNamePart(List<TokenInfo> part) {
        // "MARKHAM ON CANADA" is a city line
        if (regionWords(part).words().size() < part.size()) return false;
        return part.get(0).type == CanadianAddressParser.WORD
                && part.get(0).text.length() > 1
                && !DIRECTIONS.contains(withoutPeriods(part.get(0)))
                && !isUnitDesignator(part.get(0))
                && part.stream().noneMatch(AddressComponentVisitor::hasDigit)
                && (!looksLikeStreetLine(part) || isBuildingName(part))
                && canBeNameLine(part);
    }

    /**
     * Splits a line with commas that holds more than the region ({@code JOHN SMITH, 123 MAIN ST, APT 4, TORONTO ON M5V
     * 2Y7}) into the lines the same address would have, the region line last. Null when no part before the region is a
     * street with its number, a street number alone ({@code 123, TORONTO ON}), a unit, a box, a route, general delivery
     * or a company's name.
     *
     * <p>A street number and a second number are a street too when nothing else in the address is: {@code 10123 99A,
     * EDMONTON AB}. Other words before the city join it: {@code NORTH YORK, TORONTO ON}. So does a number alone when
     * the line has a street with its number: {@code 100 KING ST W, 4, TORONTO ON}.
     *
     * @param above the lines above this one
     */
    private List<LineTokens> splitAtCommas(LineTokens line, List<LineTokens> above) {
        List<List<TokenInfo>> parts = partsBetweenCommas(line.tokens);
        int region = regionStart(parts);
        if (region < 1) return null;

        List<LineTokens> lines = new ArrayList<>();
        for (int i = 0; i < region; i++) {
            List<TokenInfo> part = parts.get(i);
            List<TokenInfo> next = i + 1 < region ? parts.get(i + 1) : List.of();
            if (!next.isEmpty()
                    && (isStreetNumberAlone(part) || isOnlyStreetNumber(part))
                    && !isBoxAfterNumber(next, part, lines)
                    && (isNumberedStreetAlone(next)
                            || isNumberThenOrdinal(part, next, i + 2 < region ? parts.get(i + 2) : List.of())
                            || (!isNumberToken(next, 0) && unitOnlyLine(next) == null))) {
                // "123, RUE PRINCIPALE" and "123, 102 AVE" are one part, "123, PO BOX 100" is two
                lines.add(joinNumberToStreet(part, next));
                i++;
            } else if (!next.isEmpty()
                    && (isGeneralDeliveryForm(part) || isBoxRouteOrGeneralDelivery(part))
                    && isStationWord(next.get(0))) {
                // "GD, STN A" and "PO BOX 100, STN MAIN" too
                lines.add(joinLines(List.of(new LineTokens(part, ""), new LineTokens(next, ""))));
                i++;
            } else {
                lines.add(new LineTokens(part, buildText(part)));
            }
        }

        noteLinesBeforeRegion(lines, lines.size());
        List<TokenInfo> street = chooseStreetLine();
        boolean numberGiven = lines.stream().anyMatch(l -> givesNumberAndMore(l.tokens));
        // Beside a street, "555 208" is something else: "THE WEST MALL, 555 208", "100 KING ST W, 4 5B"
        boolean streetGiven = Stream.concat(above.stream(), lines.stream())
                        .anyMatch(l -> givesNumberAndMore(l.tokens) && !isNumberThenNumber(l.tokens))
                || lines.stream().anyMatch(l -> canBeNameLine(l.tokens) && readsAsStreet(l.tokens));
        int last = -1;
        boolean delivered = false;
        for (int i = 0; i < lines.size(); i++) {
            List<TokenInfo> part = lines.get(i).tokens;
            if (part.get(0).startIndex < lastPlaceAt) last = i;
            boolean delivery = (part == street && afterStreetNumber(part) >= 0)
                    || (isBoxRouteOrGeneralDelivery(part) && isClearlyDeliveryLine(part));
            delivered |= delivery;
            if (delivery
                    || unitOnlyLine(part) != null
                    || isBuildingName(part)
                    || part.get(0).text.equals("GENERAL") // no city starts with it: "GENERAL HOSPITAL"
                    // "123, TORONTO ON". Beside a street with its number, a number alone may be the unit (issue #97)
                    || (!numberGiven && isOnlyStreetNumber(part))
                    // "10123 99A, EDMONTON AB"
                    || (!streetGiven && isNumberThenNumber(part))
                    // "4 IEME ETAGE": no city starts with a number
                    || (part != street
                            && (isNameStartingWithOrdinal(part)
                                    // "123 MAIN ST, SUITE 1200-1201 TORONTO, ON": the words are the city
                                    || (afterStreetNumber(part) >= 0
                                            && !isNumberWithoutStreet(part)
                                            && !isPairBeforeOtherWords(part))))) last = i;
        }
        linesBeforeRegion.clear();
        // "BUILDING 72, MAPLE LANE, OTTAWA ON": the street without a number is found below
        if (last < 0 && lastPlaceAt < 0) return null;
        // "UNIT 4, MAIN ST, TORONTO ON": a unit does not say where the street is
        streetPart = delivered ? null : streetWithoutNumber(lines);
        for (int i = last + 1; i < lines.size(); i++) {
            if (lines.get(i).tokens != streetPart) continue;
            // "2ND FLOOR, THUNDER BAY, ON P7B 1A1": the last words before the province, with no other city
            boolean city = i == lines.size() - 1
                    && !hasCityWords(parts.subList(region, parts.size()).stream()
                            .flatMap(List::stream)
                            .toList());
            if (city) {
                streetPart = null;
            } else {
                last = i;
            }
        }

        if (last < 0) return null;
        TokenInfo lastToken = Collections.max(lines.get(last).tokens, Comparator.comparingInt(TokenInfo::startIndex));
        List<TokenInfo> regionTokens = new ArrayList<>(line.tokens.stream()
                .dropWhile(t -> t.startIndex <= lastToken.startIndex || t.type == CanadianAddressParser.COMMA)
                .toList());
        // "RR 1 BELLEVILLE, ON K8N 4Z1": the city is in the route's part, with no comma between them
        List<TokenInfo> lastPart = lines.get(last).tokens;
        boolean cityInPart = isBoxRouteOrGeneralDelivery(lastPart) && !hasDigit(lastToken);
        if (cityInPart && !hasCityWords(regionTokens)) return null;

        List<LineTokens> result = new ArrayList<>(lines.subList(0, last + 1));
        result.add(new LineTokens(regionTokens, buildText(regionTokens)));
        return result;
    }

    /**
     * Plan 7: Attempt to split a single-line comma-delimited address into synthetic delivery + region lines. Scans
     * comma positions right-to-left, looking for a province code/name or postal code after the comma. The rightmost
     * comma that satisfies this heuristic is the split point.
     *
     * <p>Returns the delivery line, then one line for each unit written between commas, then the region line; or null
     * if no valid split point was found.
     */
    private List<LineTokens> tryCommaSplit(LineTokens line) {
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
            // it does not.
            int segmentStart = ci == 0 ? 0 : commaPositions.get(ci - 1) + 1;
            List<TokenInfo> segmentBefore = tokens.subList(segmentStart, commaIdx);
            List<TokenInfo> segmentAfter = tokens.subList(afterIdx, tokens.size());
            if (onlyNumberSegmentsSoFar
                    && (isCivicNumberSegment(segmentBefore)
                            || (unitOnlyLine(segmentBefore) != null && looksLikeDeliveryLine(segmentAfter)))) {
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
        return buildTextOf(tokens);
    }

    private static String buildTextOf(List<TokenInfo> tokens) {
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
        if (isUnitDesignator(first)) {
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

    private AddressComponents finalizeComponents() {
        AddressComponents partial = builder.deliveryTypes(deliveryTypes).build();
        if (partial.deliveryTypes().isEmpty() && typeOfLineLikeName != null) builder.addressType(typeOfLineLikeName);
        // A floor is the unit too when the address gives no other: "123 MAIN ST" / "12TH FLOOR"
        if (!partial.hasUnitNumber()) builder.unitNumber(floor);
        builder.floor(floor).building(String.join(", ", buildings));
        for (String department : departments) {
            if (builder.build().hasAddressee()) keepAsName(department, false);
            else builder.addressee(department);
        }
        builder.isComplete(builder.build().isMailingValid());
        return builder.build();
    }

    // ---- Token extraction ----

    /** Represents the tokens and full text of a single address line */
    private record LineTokens(List<TokenInfo> tokens, String text) {}

    /** A single token with its type, uppercased text, and character positions for adjacency detection */
    private record TokenInfo(int type, String text, int startIndex, int stopIndex, boolean unitWord) {
        TokenInfo(int type, String text, int startIndex, int stopIndex) {
            this(type, text, startIndex, stopIndex, UNIT_DESIGNATORS.contains(stripPeriod(text)));
        }

        TokenInfo asUnitWord(boolean isUnitWord) {
            return new TokenInfo(type, text, startIndex, stopIndex, isUnitWord);
        }
    }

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
