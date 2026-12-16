package com.aquasense.gis.application;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;

import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;

final class GeoJsonGeometryValidator {

    private GeoJsonGeometryValidator() {}

    static void validatePointCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            throw new InvalidGeometryException("POINT geometry requires latitude and longitude");
        }
        validateLatLon(latitude, longitude);
    }

    static void validateLineString(JsonNode geojson) {
        requireType(geojson, "LineString");
        JsonNode coordinates = geojson.get("coordinates");
        if (coordinates == null || !coordinates.isArray() || coordinates.size() < 2) {
            throw new InvalidGeometryException("LineString requires at least two coordinate positions");
        }
        for (JsonNode position : coordinates) {
            validatePosition(position);
        }
    }

    static void validatePolygon(JsonNode geojson) {
        requireType(geojson, "Polygon");
        validatePolygonCoordinates(geojson.get("coordinates"));
    }

    static void validateServiceBoundary(JsonNode geojson) {
        String type = geojson.path("type").asText();
        if ("Polygon".equals(type)) {
            validatePolygon(geojson);
            return;
        }
        if ("MultiPolygon".equals(type)) {
            JsonNode polygons = geojson.get("coordinates");
            if (polygons == null || !polygons.isArray() || polygons.isEmpty()) {
                throw new InvalidGeometryException("MultiPolygon requires at least one polygon");
            }
            for (JsonNode ringSet : polygons) {
                validatePolygonCoordinates(ringSet);
            }
            return;
        }
        throw new InvalidGeometryException("Service boundary must be GeoJSON Polygon or MultiPolygon");
    }

    private static void validatePolygonCoordinates(JsonNode rings) {
        if (rings == null || !rings.isArray() || rings.isEmpty()) {
            throw new InvalidGeometryException("Polygon requires at least one linear ring");
        }
        JsonNode outer = rings.get(0);
        if (outer == null || !outer.isArray() || outer.size() < 4) {
            throw new InvalidGeometryException("Polygon outer ring requires at least four positions");
        }
        for (JsonNode position : outer) {
            validatePosition(position);
        }
    }

    private static void requireType(JsonNode geojson, String expected) {
        if (geojson == null || geojson.isNull() || !expected.equals(geojson.path("type").asText())) {
            throw new InvalidGeometryException("Expected GeoJSON type " + expected);
        }
    }

    private static void validatePosition(JsonNode position) {
        if (position == null || !position.isArray() || position.size() < 2) {
            throw new InvalidGeometryException("Each coordinate position must be [longitude, latitude]");
        }
        BigDecimal lon = position.get(0).decimalValue();
        BigDecimal lat = position.get(1).decimalValue();
        validateLatLon(lat, lon);
    }

    private static void validateLatLon(BigDecimal latitude, BigDecimal longitude) {
        if (latitude.compareTo(new BigDecimal("-90")) < 0 || latitude.compareTo(new BigDecimal("90")) > 0) {
            throw new InvalidGeometryException("Latitude must be between -90 and 90");
        }
        if (longitude.compareTo(new BigDecimal("-180")) < 0 || longitude.compareTo(new BigDecimal("180")) > 0) {
            throw new InvalidGeometryException("Longitude must be between -180 and 180");
        }
    }
}