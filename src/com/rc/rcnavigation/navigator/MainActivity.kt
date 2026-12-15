/*
 * Robotics Corner - Automotive GPS Navigation Project (Android 17)
 * Author: Mohamed Saied
 *
 * One distraction-optimized activity: map, live position, route, turn-by-turn banner,
 * VHAL speed, dead reckoning when GNSS drops out, destination entry only while parked.
 */
package com.roboticscorner.navigator

import android.Manifest
import android.annotation.SuppressLint
import android.car.Car
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.os.SystemProperties
import android.app.Activity
import android.widget.TextView
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

class MainActivity : Activity() {
    private val scope = MainScope()
    // OSRM server: `adb shell setprop persist.rc.osrm_url http://<host>:5000` overrides res/values/strings.xml.
    private val osrm by lazy {
        OsrmClient(SystemProperties.get("persist.rc.osrm_url", "").ifBlank { getString(R.string.osrm_url) })
    }
    private lateinit var mapView: MapView
    private lateinit var banner: TextView
    private lateinit var speedView: TextView
    private lateinit var hint: TextView
    private var map: MapLibreMap? = null
    private var engine: NavEngine? = null
    private var here: Location? = null
    private var lastFixMs = 0L
    private var keyboardAllowed = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        setContentView(R.layout.activity_main)
        banner = findViewById(R.id.banner)
        speedView = findViewById(R.id.speed)
        hint = findViewById(R.id.hint)
        mapView = findViewById(R.id.map)
        mapView.onCreate(savedInstanceState)
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Car.PERMISSION_SPEED), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) start()
    }

    @SuppressLint("MissingPermission")
    private fun start() {
        val car = Car.createCar(this) ?: return   // car service not ready
        val signals = CarSignals(car, getSystemService(LocationManager::class.java))
        mapView.getMapAsync { m ->
            map = m
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                style.addSource(GeoJsonSource(ROUTE_SOURCE))
                style.addLayer(LineLayer("route-line", ROUTE_SOURCE).withProperties(
                    PropertyFactory.lineColor("#2E75B6"), PropertyFactory.lineWidth(9f)))
                val options = LocationComponentActivationOptions.builder(this@MainActivity, style)
                    .useDefaultLocationEngine(false)    // we push fixes ourselves
                    .build()
                m.locationComponent.apply {
                    activateLocationComponent(options)
                    isLocationComponentEnabled = true
                    cameraMode = CameraMode.TRACKING_GPS
                    renderMode = RenderMode.GPS
                }
            }
            m.addOnMapLongClickListener { target ->
                if (keyboardAllowed) planRoute(LatLon(target.latitude, target.longitude))
                keyboardAllowed
            }
        }
        scope.launch { signals.gpsFixes().collect { lastFixMs = SystemClock.elapsedRealtime(); onPosition(it) } }
        scope.launch { signals.speedMps().collect { onSpeed(it) } }
        scope.launch {
            signals.keyboardAllowed().collect { allowed ->
                keyboardAllowed = allowed
                hint.setText(if (allowed) R.string.hint_parked else R.string.hint_driving)
            }
        }
    }

    private fun onPosition(fix: Location) {
        val firstFix = here == null
        here = fix
        map?.locationComponent?.forceLocationUpdate(fix)
        if (firstFix) {   // jump from world view to street level once we know where we are
            map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fix.latitude, fix.longitude), 15.0))
        }
        val state = engine?.update(LatLon(fix.latitude, fix.longitude))
        if (state == null) { banner.setText(R.string.gps_ready); return }
        banner.text = when {
            state.arrived -> "You have arrived"
            else -> "${state.instruction}\nin ${state.distanceToManeuverM.toInt()} m" +
                " · ${"%.1f".format(state.remainingM / 1000)} km left"
        }
        if (state.offRoute && !routing) destination?.let { planRoute(it) }   // reroute once
    }

    /** VHAL speed: shown on screen, and used for dead reckoning when GNSS drops out. */
    private fun onSpeed(speedMps: Float) {
        speedView.text = "${(speedMps * 3.6f).toInt()} km/h"
        val last = here ?: return
        if (SystemClock.elapsedRealtime() - lastFixMs < 2_000 || speedMps < 1f) return
        val from = LatLon(last.latitude, last.longitude)
        val p = GeoMath.deadReckon(from, speedMps.toDouble(), last.bearing.toDouble(), 1.0)
        onPosition(Location(last).apply { latitude = p.lat; longitude = p.lon; accuracy = 50f })
    }

    private var destination: LatLon? = null
    private var routing = false

    private fun planRoute(to: LatLon) {
        val from = here ?: return
        destination = to
        routing = true
        scope.launch {
            runCatching { osrm.route(LatLon(from.latitude, from.longitude), to) }
                .onSuccess { route ->
                    engine = NavEngine(route)
                    map?.style?.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)
                        ?.setGeoJson(LineString.fromLngLats(route.points.map { Point.fromLngLat(it.lon, it.lat) }))
                }
                .onFailure { banner.text = "No route: ${it.message}" }
            routing = false
        }
    }

    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() { super.onResume(); mapView.onResume() }
    override fun onPause() { mapView.onPause(); super.onPause() }
    override fun onStop() { mapView.onStop(); super.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); mapView.onSaveInstanceState(out) }
    override fun onDestroy() { scope.cancel(); mapView.onDestroy(); super.onDestroy() }

    companion object {
        const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"   // free, no API key
        const val ROUTE_SOURCE = "route"
    }
}
