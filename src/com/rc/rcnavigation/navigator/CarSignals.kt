/*
 * Robotics Corner - Automotive GPS Navigation Project (Android 17)
 * Author: Mohamed Saied
 *
 * Everything the app reads from the platform, exposed as Kotlin Flows:
 * GPS fixes (LocationManager), vehicle speed (VHAL via CarPropertyManager)
 * and driving restrictions (CarUxRestrictionsManager).
 */
package com.roboticscorner.navigator

import android.annotation.SuppressLint
import android.car.Car
import android.car.VehiclePropertyIds
import android.car.drivingstate.CarUxRestrictions
import android.car.drivingstate.CarUxRestrictionsManager
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class CarSignals(private val car: Car, private val locations: LocationManager) {

    /** 1 Hz GNSS fixes. No Play services on AOSP: use the platform LocationManager. */
    @SuppressLint("MissingPermission")  // MainActivity checks ACCESS_FINE_LOCATION first
    fun gpsFixes(): Flow<Location> = callbackFlow {
        val listener = LocationListener { trySend(it) }
        locations.requestLocationUpdates(
            LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
        awaitClose { locations.removeUpdates(listener) }
    }

    /** PERF_VEHICLE_SPEED from the VHAL, in m/s (needs android.car.permission.CAR_SPEED). */
    fun speedMps(): Flow<Float> = callbackFlow {
        val props = car.getCarManager(Car.PROPERTY_SERVICE) as CarPropertyManager
        val callback = object : CarPropertyManager.CarPropertyEventCallback {
            override fun onChangeEvent(value: CarPropertyValue<*>) { trySend(value.value as Float) }
            override fun onErrorEvent(propertyId: Int, areaId: Int) {}
        }
        props.subscribePropertyEvents(
            VehiclePropertyIds.PERF_VEHICLE_SPEED, CarPropertyManager.SENSOR_RATE_NORMAL, callback)
        awaitClose { props.unsubscribePropertyEvents(callback) }
    }

    /** true while the car allows keyboard input (parked); false while driving. */
    fun keyboardAllowed(): Flow<Boolean> = callbackFlow {
        val uxr = car.getCarManager(Car.CAR_UX_RESTRICTION_SERVICE) as CarUxRestrictionsManager
        fun allowed(r: CarUxRestrictions) = !r.isRequiresDistractionOptimization ||
            (r.activeRestrictions and CarUxRestrictions.UX_RESTRICTIONS_NO_KEYBOARD) == 0
        uxr.registerListener { trySend(allowed(it)) }
        uxr.currentCarUxRestrictions?.let { trySend(allowed(it)) }
        awaitClose { uxr.unregisterListener() }
    }
}
