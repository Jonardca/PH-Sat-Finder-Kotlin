package com.jonardca.phsatfinder

import kotlin.math.*

data class SatelliteTarget(
    val name: String,
    val provider: String,
    val orbitalLongitude: Double
)

data class DishAlignment(
    val azimuth: Double,
    val elevation: Double,
    val lnbSkew: Double
)

object SatelliteMath {
    val PH_SATELLITES = listOf(
        SatelliteTarget("SES-7 / SES-9 (108.2°E)", "Cignal / Satlite", 108.2),
        SatelliteTarget("Koreasat 5A (113.0°E)", "GSAT Main", 113.0),
        SatelliteTarget("Koreasat 7 (116.0°E)", "GSAT / Satlite", 116.0),
        SatelliteTarget("ABS-2 (75.0°E)", "Sky / Free-to-Air", 75.0)
    )

    fun calculateAlignment(userLat: Double, userLon: Double, satLon: Double): DishAlignment {
        val latRad = Math.toRadians(userLat)
        val diffLonRad = Math.toRadians(satLon - userLon)

        var azimuth = Math.toDegrees(atan2(tan(diffLonRad), sin(latRad))) + 180.0
        azimuth = (azimuth + 360.0) % 360.0

        val rRatio = 6378.14 / 42164.17
        val cosPsi = cos(latRad) * cos(diffLonRad)
        val elevation = Math.toDegrees(atan((cosPsi - rRatio) / sqrt(1.0 - cosPsi * cosPsi)))

        val lnbSkew = Math.toDegrees(atan(-sin(diffLonRad) / tan(latRad)))

        return DishAlignment(azimuth, elevation, lnbSkew)
    }
}
