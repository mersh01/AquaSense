package com.aquasense.customer.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Parses tenant customer batch import CSV (FR-CUS-007). Header row required; supports quoted fields.
 */
public final class CustomerCsvImportParser {

    private static final Map<String, String> HEADER_ALIASES = Map.ofEntries(
            Map.entry("customernumber", "customerNumber"),
            Map.entry("customer_number", "customerNumber"),
            Map.entry("customertype", "customerType"),
            Map.entry("customer_type", "customerType"),
            Map.entry("fullname", "fullName"),
            Map.entry("full_name", "fullName"),
            Map.entry("phone", "phone"),
            Map.entry("email", "email"),
            Map.entry("address", "address"),
            Map.entry("connectionnumber", "connectionNumber"),
            Map.entry("connection_number", "connectionNumber"),
            Map.entry("organizationunitid", "organizationUnitId"),
            Map.entry("organization_unit_id", "organizationUnitId"),
            Map.entry("servicetype", "serviceType"),
            Map.entry("service_type", "serviceType"),
            Map.entry("serviceaddress", "serviceAddress"),
            Map.entry("service_address", "serviceAddress"),
            Map.entry("servicelatitude", "serviceLatitude"),
            Map.entry("service_latitude", "serviceLatitude"),
            Map.entry("servicelongitude", "serviceLongitude"),
            Map.entry("service_longitude", "serviceLongitude"),
            Map.entry("servicelocationsource", "serviceLocationSource"),
            Map.entry("service_location_source", "serviceLocationSource"),
            Map.entry("servicelocationaccuracymeters", "serviceLocationAccuracyMeters"),
            Map.entry("service_location_accuracy_meters", "serviceLocationAccuracyMeters"));

    private CustomerCsvImportParser() {}

    public static List<CustomerImportService.CustomerImportRow> parse(String csvText) {
        if (csvText == null || csvText.isBlank()) {
            throw new InvalidCustomerImportException("CSV input is empty");
        }
        String normalized = stripBom(csvText);
        List<List<String>> rows = new ArrayList<>();
        for (String line : normalized.split("\\r?\\n", -1)) {
            if (line.isBlank()) {
                continue;
            }
            rows.add(parseLine(line));
        }
        if (rows.isEmpty()) {
            throw new InvalidCustomerImportException("CSV input is empty");
        }
        List<String> headerCells = rows.getFirst();
        Map<String, Integer> columnIndex = mapHeader(headerCells);
        requireHeader(columnIndex, "customerNumber");
        requireHeader(columnIndex, "customerType");
        requireHeader(columnIndex, "fullName");

        List<CustomerImportService.CustomerImportRow> result = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> cells = rows.get(i);
            String customerNumber = cell(cells, columnIndex, "customerNumber");
            String customerType = cell(cells, columnIndex, "customerType");
            String fullName = cell(cells, columnIndex, "fullName");
            String phone = cell(cells, columnIndex, "phone");
            String email = cell(cells, columnIndex, "email");
            String address = cell(cells, columnIndex, "address");
            String connectionNumber = cell(cells, columnIndex, "connectionNumber");
            String organizationUnitIdRaw = cell(cells, columnIndex, "organizationUnitId");
            String serviceType = cell(cells, columnIndex, "serviceType");
            String serviceAddress = cell(cells, columnIndex, "serviceAddress");
            String serviceLatitudeRaw = cell(cells, columnIndex, "serviceLatitude");
            String serviceLongitudeRaw = cell(cells, columnIndex, "serviceLongitude");
            String serviceLocationSource = blankToNull(cell(cells, columnIndex, "serviceLocationSource"));
            String serviceLocationAccuracyRaw = cell(cells, columnIndex, "serviceLocationAccuracyMeters");

            CustomerImportService.ConnectionImportRow connection = null;
            if (!connectionNumber.isBlank() || !organizationUnitIdRaw.isBlank() || !serviceType.isBlank()) {
                if (connectionNumber.isBlank() || organizationUnitIdRaw.isBlank() || serviceType.isBlank()) {
                    throw new InvalidCustomerImportException(
                            "CSV data row " + i + " must include connectionNumber, organizationUnitId, and serviceType together when importing a connection");
                }
                UUID organizationUnitId;
                try {
                    organizationUnitId = UUID.fromString(organizationUnitIdRaw);
                } catch (IllegalArgumentException e) {
                    throw new InvalidCustomerImportException(
                            "CSV data row " + i + " has invalid organizationUnitId: " + organizationUnitIdRaw);
                }
                BigDecimal serviceLatitude = parseOptionalDecimal(i, "serviceLatitude", serviceLatitudeRaw);
                BigDecimal serviceLongitude = parseOptionalDecimal(i, "serviceLongitude", serviceLongitudeRaw);
                BigDecimal serviceLocationAccuracyMeters =
                        parseOptionalDecimal(i, "serviceLocationAccuracyMeters", serviceLocationAccuracyRaw);
                if ((serviceLatitude == null) != (serviceLongitude == null)) {
                    throw new InvalidCustomerImportException(
                            "CSV data row " + i + " must include both serviceLatitude and serviceLongitude when setting a location");
                }
                connection = new CustomerImportService.ConnectionImportRow(
                        connectionNumber,
                        organizationUnitId,
                        serviceType,
                        blankToNull(serviceAddress),
                        serviceLatitude,
                        serviceLongitude,
                        serviceLocationSource,
                        serviceLocationAccuracyMeters);
            }

            result.add(new CustomerImportService.CustomerImportRow(
                    customerNumber,
                    customerType,
                    fullName,
                    blankToNull(phone),
                    blankToNull(email),
                    blankToNull(address),
                    connection));
        }
        if (result.isEmpty()) {
            throw new InvalidCustomerImportException("CSV must include at least one data row after the header");
        }
        if (result.size() > CustomerImportService.MAX_ROWS_PER_REQUEST) {
            throw new InvalidCustomerImportException(
                    "CSV exceeds maximum of " + CustomerImportService.MAX_ROWS_PER_REQUEST + " data rows");
        }
        return result;
    }

    private static String stripBom(String text) {
        if (text.startsWith("\uFEFF")) {
            return text.substring(1);
        }
        return text;
    }

    private static Map<String, Integer> mapHeader(List<String> headerCells) {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < headerCells.size(); i++) {
            String key = normalizeHeader(headerCells.get(i));
            if (key.isEmpty()) {
                continue;
            }
            String field = HEADER_ALIASES.getOrDefault(key, key);
            index.putIfAbsent(field, i);
        }
        return index;
    }

    private static String normalizeHeader(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replace("-", "_");
    }

    private static void requireHeader(Map<String, Integer> columnIndex, String field) {
        if (!columnIndex.containsKey(field)) {
            throw new InvalidCustomerImportException("CSV header must include column: " + field);
        }
    }

    private static String cell(List<String> cells, Map<String, Integer> columnIndex, String field) {
        Integer idx = columnIndex.get(field);
        if (idx == null || idx >= cells.size()) {
            return "";
        }
        String value = cells.get(idx);
        return value == null ? "" : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static BigDecimal parseOptionalDecimal(int rowIndex, String field, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            throw new InvalidCustomerImportException(
                    "CSV data row " + rowIndex + " has invalid " + field + ": " + raw);
        }
    }

    static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (inQuotes) {
            throw new InvalidCustomerImportException("CSV has unclosed quoted field");
        }
        fields.add(current.toString());
        return fields;
    }
}