package com.fang.hotspotpilot.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    private const val EARTH_RADIUS_KM = 6371.0088

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }

    fun distanceKm(a: LatLng, b: LatLng): Double = distanceKm(a.lat, a.lng, b.lat, b.lng)

    fun circlePoints(lat: Double, lng: Double, radiusKm: Double, segments: Int = 64): List<LatLng> {
        val dLat = radiusKm / 111.32
        val dLng = radiusKm / (111.32 * cos(Math.toRadians(lat)).coerceAtLeast(0.01))
        val out = ArrayList<LatLng>(segments)
        for (i in 0 until segments) {
            val angle = 2 * Math.PI * i / segments
            out.add(LatLng(lat + dLat * sin(angle), lng + dLng * cos(angle)))
        }
        return out
    }
}
