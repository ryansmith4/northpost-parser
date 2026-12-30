package com.guidedbyte.address;

import com.guidedbyte.address.model.AddressComponents;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Writes an address and its fields on one row, for tests that check every field. */
final class AddressFields {

    private AddressFields() {}

    /** The address of a row, with {@code /} between its lines. A row with no postal code gets a line for Toronto. */
    static String addressOf(String row) {
        boolean hasRegion = row.matches(".* [A-Z]\\d[A-Z] ?\\d[A-Z]\\d");
        String text = row.replaceAll(" */ (?=\\S)", "\n");
        return hasRegion ? text : text + "\nTORONTO ON M5V 2Y7";
    }

    /**
     * Every field that is not empty, in a fixed order: {@code unit=12; number=123; name=MAIN; type=ST}. The city is
     * left out when it is Toronto or Montréal.
     */
    static String of(AddressComponents c) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("addressee", c.addressee());
        fields.put("careOf", c.careOf());
        fields.put("unit", c.unitNumber());
        fields.put("floor", c.floor());
        fields.put("building", c.building());
        fields.put("number", c.streetNumber());
        fields.put("name", c.streetName());
        fields.put("type", c.streetType());
        fields.put("direction", c.streetDirection());
        fields.put("box", c.postalBoxNumber());
        fields.put("route", c.ruralRoute());
        fields.put("site", c.siteInfo());
        fields.put("city", List.of("TORONTO", "MONTRÉAL").contains(c.municipality()) ? "" : c.municipality());
        fields.put("country", c.country());
        return fields.entrySet().stream()
                .filter(field -> !field.getValue().isEmpty())
                .map(field -> field.getKey() + "=" + field.getValue())
                .collect(Collectors.joining("; "));
    }
}
