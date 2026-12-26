package com.twiggy.genie.commerce;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;

/**
 * Computes dynamic delivery ETA using Haversine great-circle distance and dish preparation time.
 * Formula: ETA = prepMinutes + max(5, ceil((distanceKm / 25 km/h) * 60) + 5 min handoff buffer).
 */
@Component
public class EtaCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double AVG_CITY_SPEED_KMH = 25.0;
    private static final int HANDOFF_BUFFER_MINUTES = 5;
    private static final int MIN_TRAVEL_MINUTES = 5;

    // Approximate city center coordinates for the 6 official dataset cities
    private static final Map<String, double[]> CITY_CENTERS = Map.of(
            "bengaluru", new double[]{12.9716, 77.5946},
            "mumbai", new double[]{19.0760, 72.8777},
            "delhi", new double[]{28.6139, 77.2090},
            "hyderabad", new double[]{17.3850, 78.4867},
            "chennai", new double[]{13.0827, 80.2707},
            "pune", new double[]{18.5204, 73.8567}
    );

    public EtaResult estimate(
            int prepMinutes,
            BigDecimal restaurantLat,
            BigDecimal restaurantLng,
            String restaurantCity,
            BigDecimal fallbackDistanceKm,
            Double userLat,
            Double userLng,
            String userCity
    ) {
        double distanceKm = computeDistanceKm(
                restaurantLat, restaurantLng, restaurantCity,
                fallbackDistanceKm, userLat, userLng, userCity
        );
        int travelMinutes = Math.max(
                MIN_TRAVEL_MINUTES,
                (int) Math.ceil((distanceKm / AVG_CITY_SPEED_KMH) * 60.0) + HANDOFF_BUFFER_MINUTES
        );
        int totalMinutes = Math.max(0, prepMinutes) + travelMinutes;
        double roundedDistance = Math.round(distanceKm * 100.0) / 100.0;
        return new EtaResult(roundedDistance, travelMinutes, totalMinutes);
    }

    public double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double sinLat = Math.sin(dLat / 2.0);
        double sinLng = Math.sin(dLng / 2.0);
        double a = sinLat * sinLat
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * sinLng * sinLng;
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_KM * c;
    }

    private double computeDistanceKm(
            BigDecimal restaurantLat,
            BigDecimal restaurantLng,
            String restaurantCity,
            BigDecimal fallbackDistanceKm,
            Double userLat,
            Double userLng,
            String userCity
    ) {
        if (restaurantLat != null && restaurantLng != null) {
            if (userLat != null && userLng != null) {
                return haversineKm(
                        restaurantLat.doubleValue(), restaurantLng.doubleValue(),
                        userLat, userLng
                );
            }
            // Only use userCity center when it matches the restaurant's city;
            // otherwise fall back to the restaurant's own city center to avoid
            // unrealistic inter-city straight-line ETAs (e.g. 500–1,700 km).
            double[] center = sameCity(userCity, restaurantCity)
                    ? lookupCityCenter(userCity)
                    : lookupCityCenter(restaurantCity);
            if (center == null) {
                center = lookupCityCenter(userCity);
            }
            if (center != null) {
                return haversineKm(
                        restaurantLat.doubleValue(), restaurantLng.doubleValue(),
                        center[0], center[1]
                );
            }
        }
        return fallbackDistanceKm != null ? Math.max(0.5, fallbackDistanceKm.doubleValue()) : 3.0;
    }

    public boolean sameCity(String a, String b) {
        if (a == null || a.isBlank() || b == null || b.isBlank()) {
            return false;
        }
        return a.trim().equalsIgnoreCase(b.trim());
    }

    private double[] lookupCityCenter(String city) {
        if (city == null || city.isBlank()) {
            return null;
        }
        return CITY_CENTERS.get(city.trim().toLowerCase(Locale.ROOT));
    }

    public record EtaResult(double distanceKm, int travelMinutes, int estimatedMinutes) {}
}
