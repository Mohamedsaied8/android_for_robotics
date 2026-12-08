/*
 * Robotics Corner - Automotive GPS Navigation Project (Android 17)
 * Author: Mohamed Saied
 *
 * Geodesy helpers. Pure Kotlin: unit-tested on the JVM (NavMathTest).
 */
package com.roboticscorner.navigator

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

object GeoMath {
    const val EARTH_RADIUS_M = 6_371_008.8

    /** Great-circle distance: d = 2R asin(sqrt(sin²(Δφ/2) + cosφ1 cosφ2 sin²(Δλ/2))). */
    fun haversineM(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dPhi = p2 - p1
        val dLambda = Math.toRadians(b.lon - a.lon)
        val h = sin(dPhi / 2) * sin(dPhi / 2) + cos(p1) * cos(p2) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(h))
    }

    /** Initial bearing from a to b, degrees clockwise from north. */
    fun bearingDeg(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lon - a.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Dead reckoning: move p by speed x dt along bearing theta. */
    fun deadReckon(p: LatLon, speedMps: Double, bearingDeg: Double, dtSec: Double): LatLon {
        val d = speedMps * dtSec
        val theta = Math.toRadians(bearingDeg)
        val dLat = d * cos(theta) / EARTH_RADIUS_M
        val dLon = d * sin(theta) / (EARTH_RADIUS_M * cos(Math.toRadians(p.lat)))
        return LatLon(p.lat + Math.toDegrees(dLat), p.lon + Math.toDegrees(dLon))
    }

    /** Distance from p to segment ab (local flat projection; fine below a few km). */
    fun distanceToSegmentM(p: LatLon, a: LatLon, b: LatLon): Double {
        val k = cos(Math.toRadians(p.lat))
        val ax = Math.toRadians(a.lon - p.lon) * k * EARTH_RADIUS_M
        val ay = Math.toRadians(a.lat - p.lat) * EARTH_RADIUS_M
        val bx = Math.toRadians(b.lon - p.lon) * k * EARTH_RADIUS_M
        val by = Math.toRadians(b.lat - p.lat) * EARTH_RADIUS_M
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0)
        val cx = ax + t * dx
        val cy = ay + t * dy
        return sqrt(cx * cx + cy * cy)
    }
}
