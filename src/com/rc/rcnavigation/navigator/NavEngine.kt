/*
 * Robotics Corner - Automotive GPS Navigation Project (Android 17)
 * Author: Mohamed Saied
 *
 * Turn-by-turn progress: snap each fix to the route, measure the distance to the
 * next maneuver, detect off-route. Pure Kotlin: unit-tested on the JVM.
 */
package com.roboticscorner.navigator

data class Maneuver(val routeIndex: Int, val instruction: String)

data class Route(val points: List<LatLon>, val maneuvers: List<Maneuver>, val durationS: Double)

data class NavState(
    val instruction: String,
    val distanceToManeuverM: Double,
    val remainingM: Double,
    val offRoute: Boolean,
    val arrived: Boolean,
)

class NavEngine(
    private val route: Route,
    private val offRouteThresholdM: Double = 40.0,
    private val offRouteFixes: Int = 3,
) {
    // cumulative[i] = distance from the start to route point i
    private val cumulative = DoubleArray(route.points.size).also { c ->
        for (i in 1 until route.points.size) {
            c[i] = c[i - 1] + GeoMath.haversineM(route.points[i - 1], route.points[i])
        }
    }
    private var segment = 0
    private var offCount = 0

    fun update(p: LatLon): NavState {
        // 1. Snap: nearest segment in a window ahead of the last one (never jump backwards far)
        var best = segment
        var bestD = Double.MAX_VALUE
        val last = minOf(route.points.size - 2, segment + 30)
        for (i in maxOf(0, segment - 2)..last) {
            val d = GeoMath.distanceToSegmentM(p, route.points[i], route.points[i + 1])
            if (d < bestD) { bestD = d; best = i }
        }
        segment = best
        // 2. Off-route needs several bad fixes in a row (one noisy fix is not a detour)
        offCount = if (bestD > offRouteThresholdM) offCount + 1 else 0
        // 3. Next maneuver strictly after the current segment
        val next = route.maneuvers.firstOrNull { it.routeIndex > segment } ?: route.maneuvers.last()
        val segLen = cumulative[segment + 1] - cumulative[segment]
        val along = cumulative[segment] + GeoMath.haversineM(route.points[segment], p).coerceAtMost(segLen)
        val toManeuver = (cumulative[next.routeIndex] - along).coerceAtLeast(0.0)
        val remaining = (cumulative.last() - along).coerceAtLeast(0.0)
        return NavState(next.instruction, toManeuver, remaining,
            offRoute = offCount >= offRouteFixes, arrived = remaining < 20.0)
    }
}
