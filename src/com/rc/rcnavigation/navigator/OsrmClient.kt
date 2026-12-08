/*
 * Robotics Corner - Automotive GPS Navigation Project (Android 17)
 * Author: Mohamed Saied
 *
 * Route requests to an OSRM server (self-hosted for the lab: routing/osrm_egypt.sh).
 */
package com.roboticscorner.navigator

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class OsrmClient(private val baseUrl: String) {

    suspend fun route(from: LatLon, to: LatLon): Route = withContext(Dispatchers.IO) {
        // OSRM takes lon,lat (x,y) order
        val url = URL("$baseUrl/route/v1/driving/${from.lon},${from.lat};${to.lon},${to.lat}" +
            "?steps=true&geometries=geojson&overview=false")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("User-Agent", "RcNavigator/1.0 (Robotics Corner training)")
        try {
            parse(JSONObject(conn.inputStream.bufferedReader().use { it.readText() }))
        } finally {
            conn.disconnect()
        }
    }

    internal fun parse(json: JSONObject): Route {
        require(json.getString("code") == "Ok") { "OSRM: ${json.optString("message")}" }
        val route = json.getJSONArray("routes").getJSONObject(0)
        val steps = route.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")
        val points = ArrayList<LatLon>()
        val maneuvers = ArrayList<Maneuver>()
        for (s in 0 until steps.length()) {
            val step = steps.getJSONObject(s)
            val m = step.getJSONObject("maneuver")
            maneuvers += Maneuver(maxOf(0, points.size - 1), instruction(m, step.optString("name")))
            val coords = step.getJSONObject("geometry").getJSONArray("coordinates")
            for (c in 0 until coords.length()) {
                val xy = coords.getJSONArray(c)
                points += LatLon(xy.getDouble(1), xy.getDouble(0))
            }
        }
        return Route(points, maneuvers, route.getDouble("duration"))
    }

    private fun instruction(m: JSONObject, road: String): String {
        val type = m.getString("type")
        val modifier = m.optString("modifier").replace('_', ' ')
        val onto = if (road.isNotBlank()) " onto $road" else ""
        return when (type) {
            "depart" -> "Head out$onto"
            "arrive" -> "You have arrived"
            "roundabout", "rotary" -> "Take exit ${m.optInt("exit", 1)} at the roundabout"
            else -> "${type.replaceFirstChar { it.uppercase() }} $modifier$onto".replace("  ", " ")
        }
    }
}
