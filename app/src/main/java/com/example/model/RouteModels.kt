package com.example.model

data class LatLon(
    val lat: Double,
    val lon: Double
)

data class Waypoint(
    val id: Int,
    val lat: Double,
    val lon: Double,
    val name: String,
    val origName: String = "",
    val ele: String? = null,
    val rawText: String = ""
)

enum class ExportMode(val label: String) {
    ROUTE_ONLY("Route (<rte>)"),
    TRK_ONLY("Track (<trk>)"),
    BOTH("Pins + Route")
}

enum class RegionMode(val label: String) {
    HOTSPOT("Auto-Pick Densest City / Hotspot"),
    RADIUS("Only Within Radius of Center Coord"),
    ALL("Keep All Feed Regions (Global Snipes)")
}

enum class TravelSpeedOption(val kmh: Double, val label: String) {
    WALK_18(18.0, "Auto-Walk 18 km/h"),
    WALK_9(9.0, "Auto-Walk 9 km/h"),
    WALK_30(30.0, "Auto-Walk 30 km/h"),
    TELEPORT(0.0, "Teleport (CD Wait Only)")
}

enum class ActionMode {
    RAW,
    SORT,
    TRIM,
    IMPROVE
}

enum class AuditSeverity {
    INFO,
    WARN,
    ERROR
}

data class AuditTip(
    val text: String,
    val severity: AuditSeverity = AuditSeverity.INFO
)

data class AuditResult(
    val score: Int,
    val tips: List<AuditTip>
)

data class TimeSummary(
    val waitMin: Double,
    val runMin: Double,
    val totalCost: Double
)

data class RouteStats(
    val keptCount: Int = 0,
    val originalCount: Int = 0,
    val distanceKm: Double = 0.0,
    val runMin: Double = 0.0,
    val waitMin: Double = 0.0,
    val maxWaitSeenMin: Double = 0.0,
    val maxHopKm: Double = 0.0,
    val overCount: Int = 0,
    val cutCount: Int = 0
)

data class OptimizationDelta(
    val prevScore: Int?,
    val newScore: Int,
    val keptCount: Int,
    val totalCount: Int,
    val dupCount: Int,
    val cutCount: Int,
    val savedKm: Double,
    val savedWaitMin: Double,
    val bridgedOverCount: Int,
    val maxWaitMin: Double,
    val minStopsTarget: Int
)

data class StatusBanner(
    val isOk: Boolean,
    val message: String
)
