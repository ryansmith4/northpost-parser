package com.guidedbyte.address.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Represents the parsed components of a Canadian postal address. This class uses Java 21 features including records for
 * immutability and pattern matching capabilities.
 *
 * @param unitNumber the apartment, suite or unit; the floor when the address gives a floor and no unit
 * @param floor the floor as written, without its word: {@code 12} from {@code 12TH FLOOR}, {@code MAIN} from
 *     {@code MAIN FLOOR}
 * @param building the building as written, with its word: {@code TOWER B}, {@code SOUTH TOWER}, {@code TOUR DES PINS}
 * @param streetTypePosition where the street type stands beside the street name; the printed address has it there. It
 *     is never null: see {@link StreetTypePosition} for what it is when nobody gives one
 * @param addressType the delivery types in one word: the type itself when {@code deliveryTypes} has one,
 *     {@link AddressType#MIXED} when it has more, {@link AddressType#INCOMPLETE} when it has none
 * @param deliveryTypes every delivery type the address has: {@link AddressType#CIVIC}, {@link AddressType#POSTAL_BOX},
 *     {@link AddressType#RURAL_ROUTE} and {@link AddressType#GENERAL_DELIVERY}, always in this order. The set cannot be
 *     changed. With a street and a box or a route, the mail goes to the box or the route, and the street says where the
 *     place is. See {@link Builder#deliveryTypes} for what it is in an address you make yourself
 */
public record AddressComponents(
        String addressee,
        String careOf,
        String unitNumber,
        String floor,
        String building,
        String streetNumber,
        String streetName,
        String streetType,
        StreetTypePosition streetTypePosition,
        String streetDirection,
        String postalBoxNumber,
        String ruralRoute,
        String siteInfo,
        String municipality,
        String province,
        String postalCode,
        String country,
        AddressType addressType,
        Set<AddressType> deliveryTypes,
        ParsingMode parsingMode,
        boolean isComplete) {

    /** The ways mail is delivered, and two words for an address with more than one of them or none. */
    public enum AddressType {
        /** A street, or a street number alone */
        CIVIC,
        POSTAL_BOX,
        RURAL_ROUTE,
        GENERAL_DELIVERY,
        /** More than one of the four above; {@link AddressComponents#deliveryTypes()} says which */
        MIXED,
        /** None of the four */
        INCOMPLETE
    }

    /** Enumeration of parsing modes used */
    public enum ParsingMode {
        STRICT,
        LENIENT
    }

    /**
     * Where the street type stands beside the street name.
     *
     * <p>The parser sets it to where the address has the type. An address with a type that is made without a position
     * (null or {@link #NONE}) gets one: a type that only French uses, such as {@code RUE} or {@code CHEMIN}, goes
     * before the name, and any other type after it. When the name is an ordinal number, every type goes after it:
     * {@code 5E RANG}.
     */
    public enum StreetTypePosition {
        /** {@code RUE PRINCIPALE} */
        BEFORE_NAME,
        /** {@code MAIN ST}, {@code 5E AVENUE} */
        AFTER_NAME,
        /** The type is a word of the name and is not printed again: {@code AVENUE P}, with type {@code AVENUE} */
        IN_NAME,
        /** There is no street type */
        NONE
    }

    /** Street types that only French uses. Those English uses too ({@code AVENUE}, {@code PLACE}) are not here. */
    private static final Set<String> FRENCH_ONLY_STREET_TYPES = Set.of(
            "ALLEE",
            "ALLÉE",
            "AUT",
            "AUTOROUTE",
            "BL",
            "BOUL",
            "CAR",
            "CARRE",
            "CARREF",
            "CARREFOUR",
            "CARRÉ",
            "CERCLE",
            "CH",
            "CHEMIN",
            "CMN",
            "COTE",
            "COUR",
            "COURS",
            "CRETE",
            "CROIS",
            "CROISSANT",
            "CRÊTE",
            "CUL-DE-SAC",
            "CÔTE",
            "DESSERTE",
            "DESSTE",
            "DIVERS",
            "ECH",
            "ECHANGEUR",
            "IMP",
            "IMPASSE",
            "JARDIN",
            "MONTEE",
            "MONTÉE",
            "PARC",
            "PLAT",
            "PONT",
            "QUAI",
            "RANG",
            "RDPT",
            "RLE",
            "ROND-POINT",
            "ROUTE",
            "RTE",
            "RUE",
            "RUELLE",
            "SENT",
            "SENTIER",
            "TERRASSE",
            "TSSE",
            "VOIE",
            "ÉCH",
            "ÉCHANGEUR");

    /** A French ordinal number: {@code 1RE}, {@code 5E}, {@code 5 E}, {@code 3IEME}. */
    private static final Pattern FRENCH_ORDINAL =
            Pattern.compile("\\d+ ?(E|È|ER|RE|ERE|ÈRE|IERE|IÈRE|EME|ÈME|IEME|IÈME)");

    /** Every set of delivery types, made once. A type is in the set at index {@code n} when its bit is 1 in n. */
    private static final List<Set<AddressType>> DELIVERY_TYPE_SETS = IntStream.range(0, 16)
            .mapToObj(bits -> {
                Set<AddressType> types = EnumSet.noneOf(AddressType.class);
                for (AddressType type : AddressType.values()) {
                    if ((bits & bitOf(type)) != 0) types.add(type);
                }
                return Collections.unmodifiableSet(types);
            })
            .toList();

    /** Compact constructor with validation */
    public AddressComponents {
        // Normalize null values to empty strings for consistency
        addressee = normalize(addressee);
        careOf = normalize(careOf);
        unitNumber = normalize(unitNumber);
        floor = normalize(floor);
        building = normalize(building);
        streetNumber = normalize(streetNumber);
        streetName = normalize(streetName);
        streetType = normalize(streetType);
        streetDirection = normalize(streetDirection);
        postalBoxNumber = normalize(postalBoxNumber);
        ruralRoute = normalize(ruralRoute);
        siteInfo = normalize(siteInfo);
        municipality = normalize(municipality);
        province = normalize(province);
        postalCode = normalize(postalCode);
        country = normalize(country);
        streetTypePosition = positionOrDefault(streetTypePosition, streetType, streetName);

        // Validate required parameters
        Objects.requireNonNull(addressType, "Address type cannot be null");
        Objects.requireNonNull(parsingMode, "Parsing mode cannot be null");

        int types = typesGiven(addressType, deliveryTypes);
        if (!streetNumber.isEmpty() || !streetName.isEmpty()) types |= bitOf(AddressType.CIVIC);
        if (!postalBoxNumber.isEmpty()) types |= bitOf(AddressType.POSTAL_BOX);
        if (!ruralRoute.isEmpty()) types |= bitOf(AddressType.RURAL_ROUTE);
        deliveryTypes = DELIVERY_TYPE_SETS.get(types);
        addressType = summaryOf(deliveryTypes);
    }

    /**
     * Creates components with no floor and no building. The street type goes before or after the name as
     * {@link StreetTypePosition} says for an address made without a position, and the delivery types are those of an
     * address made without them; see {@link Builder#deliveryTypes}.
     */
    public AddressComponents(
            String addressee,
            String careOf,
            String unitNumber,
            String streetNumber,
            String streetName,
            String streetType,
            String streetDirection,
            String postalBoxNumber,
            String ruralRoute,
            String siteInfo,
            String municipality,
            String province,
            String postalCode,
            String country,
            AddressType addressType,
            ParsingMode parsingMode,
            boolean isComplete) {
        this(
                addressee,
                careOf,
                unitNumber,
                "",
                "",
                streetNumber,
                streetName,
                streetType,
                null,
                streetDirection,
                postalBoxNumber,
                ruralRoute,
                siteInfo,
                municipality,
                province,
                postalCode,
                country,
                addressType,
                null,
                parsingMode,
                isComplete);
    }

    private static int bitOf(AddressType type) {
        return switch (type) {
            case CIVIC -> 1;
            case POSTAL_BOX -> 2;
            case RURAL_ROUTE -> 4;
            case GENERAL_DELIVERY -> 8;
            case MIXED, INCOMPLETE -> 0;
        };
    }

    /** The bits of the delivery types the caller gave: those of the set, or of the type when there is no set. */
    private static int typesGiven(AddressType type, Set<AddressType> set) {
        if (set == null || set.isEmpty()) return bitOf(type);
        int types = 0;
        for (AddressType each : set) {
            if (bitOf(each) == 0) throw new IllegalArgumentException(each + " is not a delivery type");
            types |= bitOf(each);
        }
        return types;
    }

    private static AddressType summaryOf(Set<AddressType> types) {
        return switch (types.size()) {
            case 0 -> AddressType.INCOMPLETE;
            case 1 -> types.iterator().next();
            default -> AddressType.MIXED;
        };
    }

    private static StreetTypePosition positionOrDefault(StreetTypePosition given, String type, String name) {
        if (type.isEmpty()) return StreetTypePosition.NONE;
        if (given != null && given != StreetTypePosition.NONE) return given;
        boolean beforeName = FRENCH_ONLY_STREET_TYPES.contains(type)
                && !FRENCH_ORDINAL.matcher(name).matches();
        return beforeName ? StreetTypePosition.BEFORE_NAME : StreetTypePosition.AFTER_NAME;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }

    /** Builder pattern for creating AddressComponents */
    public static class Builder {
        private String addressee = "";
        private String careOf = "";
        private String unitNumber = "";
        private String floor = "";
        private String building = "";
        private String streetNumber = "";
        private String streetName = "";
        private String streetType = "";
        private StreetTypePosition streetTypePosition;
        private String streetDirection = "";
        private String postalBoxNumber = "";
        private String ruralRoute = "";
        private String siteInfo = "";
        private String municipality = "";
        private String province = "";
        private String postalCode = "";
        private String country = "";
        private AddressType addressType = AddressType.INCOMPLETE;
        private Set<AddressType> deliveryTypes;
        private ParsingMode parsingMode = ParsingMode.LENIENT;
        private boolean isComplete = false;

        public Builder addressee(String addressee) {
            this.addressee = addressee;
            return this;
        }

        public Builder careOf(String careOf) {
            this.careOf = careOf;
            return this;
        }

        public Builder unitNumber(String unitNumber) {
            this.unitNumber = unitNumber;
            return this;
        }

        public Builder floor(String floor) {
            this.floor = floor;
            return this;
        }

        public Builder building(String building) {
            this.building = building;
            return this;
        }

        public Builder streetNumber(String streetNumber) {
            this.streetNumber = streetNumber;
            return this;
        }

        public Builder streetName(String streetName) {
            this.streetName = streetName;
            return this;
        }

        public Builder streetType(String streetType) {
            this.streetType = streetType;
            return this;
        }

        /** Sets where the type stands beside the name. It can be left out; see {@link StreetTypePosition}. */
        public Builder streetTypePosition(StreetTypePosition streetTypePosition) {
            this.streetTypePosition = streetTypePosition;
            return this;
        }

        public Builder streetDirection(String streetDirection) {
            this.streetDirection = streetDirection;
            return this;
        }

        public Builder postalBoxNumber(String postalBoxNumber) {
            this.postalBoxNumber = postalBoxNumber;
            return this;
        }

        public Builder ruralRoute(String ruralRoute) {
            this.ruralRoute = ruralRoute;
            return this;
        }

        public Builder siteInfo(String siteInfo) {
            this.siteInfo = siteInfo;
            return this;
        }

        public Builder municipality(String municipality) {
            this.municipality = municipality;
            return this;
        }

        public Builder province(String province) {
            this.province = province;
            return this;
        }

        public Builder postalCode(String postalCode) {
            this.postalCode = postalCode;
            return this;
        }

        public Builder country(String country) {
            this.country = country;
            return this;
        }

        /**
         * Adds a delivery type that the fields do not show, such as {@link AddressType#GENERAL_DELIVERY}. It can be
         * left out: {@link AddressComponents#addressType()} is always worked out from
         * {@link AddressComponents#deliveryTypes()}.
         */
        public Builder addressType(AddressType addressType) {
            this.addressType = addressType;
            return this;
        }

        /**
         * Sets the delivery types. It can be left out, because an address always has the type of each field that is
         * filled: {@link AddressType#CIVIC} for a street number or name, {@link AddressType#POSTAL_BOX} for a box and
         * {@link AddressType#RURAL_ROUTE} for a route. The types given here are added to those. General delivery has no
         * field, so give it here or with {@link #addressType}. When this set has a type in it, the one given with
         * {@link #addressType} is not used.
         *
         * <p>{@link #build()} throws an {@link IllegalArgumentException} when the set holds {@link AddressType#MIXED}
         * or {@link AddressType#INCOMPLETE}, which are not delivery types.
         */
        public Builder deliveryTypes(Set<AddressType> deliveryTypes) {
            this.deliveryTypes = deliveryTypes;
            return this;
        }

        public Builder parsingMode(ParsingMode parsingMode) {
            this.parsingMode = parsingMode;
            return this;
        }

        public Builder isComplete(boolean isComplete) {
            this.isComplete = isComplete;
            return this;
        }

        public AddressComponents build() {
            return new AddressComponents(
                    addressee,
                    careOf,
                    unitNumber,
                    floor,
                    building,
                    streetNumber,
                    streetName,
                    streetType,
                    streetTypePosition,
                    streetDirection,
                    postalBoxNumber,
                    ruralRoute,
                    siteInfo,
                    municipality,
                    province,
                    postalCode,
                    country,
                    addressType,
                    deliveryTypes,
                    parsingMode,
                    isComplete);
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Convenience methods for checking component availability */
    public boolean hasAddressee() {
        return !addressee.isEmpty();
    }

    public boolean hasCareOf() {
        return !careOf.isEmpty();
    }

    public boolean hasUnitNumber() {
        return !unitNumber.isEmpty();
    }

    public boolean hasFloor() {
        return !floor.isEmpty();
    }

    public boolean hasBuilding() {
        return !building.isEmpty();
    }

    public boolean hasStreetNumber() {
        return !streetNumber.isEmpty();
    }

    public boolean hasStreetName() {
        return !streetName.isEmpty();
    }

    public boolean hasStreetType() {
        return !streetType.isEmpty();
    }

    public boolean hasStreetDirection() {
        return !streetDirection.isEmpty();
    }

    public boolean hasPostalBoxNumber() {
        return !postalBoxNumber.isEmpty();
    }

    public boolean hasRuralRoute() {
        return !ruralRoute.isEmpty();
    }

    public boolean hasMunicipality() {
        return !municipality.isEmpty();
    }

    public boolean hasProvince() {
        return !province.isEmpty();
    }

    public boolean hasPostalCode() {
        return !postalCode.isEmpty();
    }

    public boolean hasCountry() {
        return !country.isEmpty();
    }

    /** Floors written with no word after them. */
    private static final Set<String> FLOORS_WITHOUT_WORD = Set.of(
            "BASEMENT",
            "BSMT",
            "BSMNT",
            "MEZZANINE",
            "MEZZ",
            "RDC",
            "REZ-DE-CHAUSSÉE",
            "REZ-DE-CHAUSSEE",
            "REZ DE CHAUSSÉE",
            "REZ DE CHAUSSEE",
            "SOUS-SOL",
            "SOUS SOL");

    /** Floors that are called a level: {@code LOBBY LEVEL}. */
    private static final Set<String> LEVELS = Set.of("CONCOURSE", "LOBBY");

    /**
     * Returns the building and the floor as one line, in English: {@code TOWER B, FLOOR 12}, {@code MAIN FLOOR}. Canada
     * Post places it above the street line.
     */
    public Optional<String> getFormattedBuildingAndFloor() {
        String line =
                Stream.of(building, floorWithWord()).filter(s -> !s.isEmpty()).collect(Collectors.joining(", "));
        return line.isEmpty() ? Optional.empty() : Optional.of(line);
    }

    private String floorWithWord() {
        if (!hasFloor() || FLOORS_WITHOUT_WORD.contains(floor)) return floor;
        if (LEVELS.contains(floor)) return floor + " LEVEL";
        boolean word = floor.length() > 2 && floor.chars().noneMatch(Character::isDigit);
        return word ? floor + " FLOOR" : "FLOOR " + floor;
    }

    /**
     * Returns the street line as a formatted string: {@code 5-123 MAIN ST}, {@code 123 RUE PRINCIPALE}. The street is
     * printed as {@link #getFullStreetName()} gives it. A unit that is only the floor is left out, since
     * {@link #getFormattedBuildingAndFloor()} gives it.
     */
    public Optional<String> getFormattedStreetAddress() {
        StringBuilder sb = new StringBuilder();

        if (hasUnitNumber() && !unitNumber.equals(floor)) {
            sb.append(unitNumber).append("-");
        }

        if (hasStreetNumber()) {
            sb.append(streetNumber).append(" ");
        }

        getFullStreetName().ifPresent(sb::append);

        String result = sb.toString().trim();
        return result.isEmpty() ? Optional.empty() : Optional.of(result);
    }

    /**
     * Returns the street's name, type and direction as one text, with the type on the side of the name that
     * {@link #streetTypePosition()} gives: {@code EVERITT DRIVE NORTH}, {@code MAIN STREET}, {@code RUE PRINCIPALE O}.
     * A type that is a word of the name is printed once: {@code AVENUE P}. This is the complete street identifier as it
     * would appear on signage.
     */
    public Optional<String> getFullStreetName() {
        if (!hasStreetName()) return Optional.empty();

        String street =
                switch (streetTypePosition) {
                    case BEFORE_NAME -> streetType + " " + streetName;
                    case AFTER_NAME -> streetName + " " + streetType;
                    case IN_NAME, NONE -> streetName;
                };
        return Optional.of(hasStreetDirection() ? street + " " + streetDirection : street);
    }

    /**
     * Returns the line that says where the mail goes: the street, the rural route, the PO box or general delivery. Of
     * an address with more than one it is the last in that order, so with a street and a box it is the box.
     * {@link #getFormattedAddress()} gives them all.
     */
    public Optional<String> getFormattedCivicLine() {
        List<String> lines = deliveryLines();
        return lines.isEmpty() ? Optional.empty() : Optional.of(lines.getLast());
    }

    /**
     * The delivery lines in the order they are printed: the street, the rural route, the box, general delivery. Canada
     * Post wants the street above the box or the route. A box or a route with no number has no line.
     */
    private List<String> deliveryLines() {
        List<String> lines = new ArrayList<>();
        if (hasStreetNumber() || hasStreetName()) getFormattedStreetAddress().ifPresent(lines::add);
        if (hasRuralRoute()) lines.add("RR " + ruralRoute);
        if (hasPostalBoxNumber()) lines.add("PO BOX " + postalBoxNumber);
        if (deliveryTypes.contains(AddressType.GENERAL_DELIVERY)) lines.add("GENERAL DELIVERY");
        return lines;
    }

    /** Returns the formatted municipality/province/postal code line */
    public Optional<String> getFormattedLastLine() {
        StringBuilder sb = new StringBuilder();

        if (hasMunicipality()) {
            sb.append(municipality);
        }

        if (hasProvince()) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(province);
        }

        if (hasPostalCode()) {
            if (!sb.isEmpty()) sb.append("  ");
            sb.append(postalCode);
        }

        String result = sb.toString().trim();
        return result.isEmpty() ? Optional.empty() : Optional.of(result);
    }

    /**
     * Returns a formatted multi-line address string, with a line for each delivery type: the street first, then the
     * rural route, the PO box and general delivery. The building and the floor are on a line above them.
     */
    public String getFormattedAddress() {
        StringBuilder sb = new StringBuilder();

        if (hasAddressee()) {
            sb.append(addressee).append("\n");
        }

        if (hasCareOf()) {
            sb.append("C/O ").append(careOf).append("\n");
        }

        getFormattedBuildingAndFloor().ifPresent(line -> sb.append(line).append("\n"));
        deliveryLines().forEach(line -> sb.append(line).append("\n"));
        getFormattedLastLine().ifPresent(line -> sb.append(line).append("\n"));

        if (hasCountry()) {
            sb.append(country).append("\n");
        }

        return sb.toString().trim();
    }

    /**
     * Returns a new AddressComponents with street type and direction normalized to canonical forms.
     *
     * <p>The parser preserves input forms by default. Use this method to convert to a consistent canonical form for
     * address matching, deduplication, or storage.
     *
     * <p>Only these two fields change. The type keeps its {@link #streetTypePosition()}, and a type that is a word of
     * the name stays there as written: {@code AV P} keeps its name and gets type {@code AVENUE}.
     *
     * <p>Example:
     *
     * <pre>
     *   var normalized = components.normalize(NormalizationStrategy.FULL_FORM);
     *   normalized.streetType();      // "BOULEVARD" (was "BLVD")
     *   normalized.streetDirection(); // "NORTH" (was "N")
     * </pre>
     *
     * @param strategy the normalization strategy to apply
     * @return a new AddressComponents with normalized street type and direction
     */
    public AddressComponents normalize(NormalizationStrategy strategy) {
        return new AddressComponents(
                addressee,
                careOf,
                unitNumber,
                floor,
                building,
                streetNumber,
                streetName,
                AddressNormalizer.normalizeStreetType(streetType, strategy),
                streetTypePosition,
                AddressNormalizer.normalizeDirection(streetDirection, strategy),
                postalBoxNumber,
                ruralRoute,
                siteInfo,
                municipality,
                province,
                postalCode,
                country,
                addressType,
                deliveryTypes,
                parsingMode,
                isComplete);
    }

    /**
     * Validates that the address has minimum required components for mailing: something to deliver to (a street, a PO
     * box, a rural route or general delivery), a municipality, a province and a postal code. A name is not required,
     * because the address says where to deliver without one; {@link #hasAddressee()} tells whether there is a name.
     */
    public boolean isMailingValid() {
        return (hasStreetName()
                        || hasPostalBoxNumber()
                        || hasRuralRoute()
                        || deliveryTypes.contains(AddressType.GENERAL_DELIVERY))
                && hasMunicipality()
                && hasProvince()
                && hasPostalCode();
    }

    @Override
    public String toString() {
        return "AddressComponents{" + "addressType="
                + addressType
                + (addressType == AddressType.MIXED ? ", deliveryTypes=" + deliveryTypes : "") + ", parsingMode="
                + parsingMode + ", isComplete="
                + isComplete + ", addressee='"
                + addressee + '\'' + (hasCareOf() ? ", careOf='" + careOf + '\'' : "")
                + (hasFloor() ? ", floor='" + floor + '\'' : "")
                + (hasBuilding() ? ", building='" + building + '\'' : "")
                + (hasStreetNumber() ? ", streetNumber='" + streetNumber + '\'' : "")
                + (hasStreetName() ? ", streetName='" + streetName + '\'' : "")
                + (hasStreetType() ? ", streetType='" + streetType + "', streetTypePosition=" + streetTypePosition : "")
                + (hasMunicipality() ? ", municipality='" + municipality + '\'' : "")
                + (hasProvince() ? ", province='" + province + '\'' : "")
                + (hasPostalCode() ? ", postalCode='" + postalCode + '\'' : "")
                + '}';
    }
}
