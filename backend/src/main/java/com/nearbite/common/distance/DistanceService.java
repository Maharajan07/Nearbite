package com.nearbite.common.distance;

public interface DistanceService {

    /**
     * Computes great-circle distance in kilometers between two WGS84 coordinates.
     */
    double distanceKm(double lat1, double lng1, double lat2, double lng2);
}
