package com.snake.mobilespoofing.core.location

import android.location.Location
import android.os.SystemClock
import com.snake.mobilespoofing.core.geo.GeoMath
import com.snake.mobilespoofing.core.model.Fix

/**
 * Converts a [Fix] into the platform's `Location`.
 *
 * Stamped here, at the moment of injection, rather than when the fix was generated: a sample
 * produced early but pushed late would otherwise claim a freshness it does not have.
 *
 * `elapsedRealtimeNanos` uses the boot-relative clock that consumers subtract from when they
 * compute fix age. `System.nanoTime()` has an arbitrary origin and makes that subtraction garbage.
 */
fun Fix.toLocation(provider: String): Location = Location(provider).apply {
    latitude = this@toLocation.point.latitude
    longitude = this@toLocation.point.longitude
    accuracy = this@toLocation.accuracyMeters
    time = System.currentTimeMillis()
    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()

    // Speed is a magnitude, so a negative value would be nonsensical to consumers; clamp it.
    speed = this@toLocation.speedMetersPerSecond.coerceAtLeast(0f)

    // A stationary receiver reports no heading at all rather than due north, so only set one when
    // the source says it is meaningful. Bearing is an angle, so normalize it into [0, 360) via the
    // shared helper (one source of truth, no drift). A non-finite bearing is treated as "no
    // heading" rather than written as NaN into the platform Location.
    if (this@toLocation.hasBearing && this@toLocation.bearingDegrees.isFinite()) {
        bearing = GeoMath.normalizeBearing(this@toLocation.bearingDegrees.toDouble()).toFloat()
    } else {
        removeBearing()
    }

    this@toLocation.altitudeMeters?.let { altitude = it }
    this@toLocation.verticalAccuracyMeters?.let { verticalAccuracyMeters = it }
    this@toLocation.speedAccuracyMetersPerSecond?.let { speedAccuracyMetersPerSecond = it }
    // Bearing accuracy without a bearing is meaningless; only report it when a heading exists.
    if (this@toLocation.hasBearing) {
        this@toLocation.bearingAccuracyDegrees?.let { bearingAccuracyDegrees = it }
    }
}
