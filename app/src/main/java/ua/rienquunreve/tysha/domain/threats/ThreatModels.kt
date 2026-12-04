package ua.rienquunreve.tysha.domain.threats

enum class AirTargetType { JET_UAV, UAV, MISSILE, BALLISTIC, KAB, RECON, UNKNOWN }

data class AirTargetMarker(
    val id: String,
    val type: AirTargetType,
    val labelUk: String,
    val labelEn: String,
    val labelRu: String,
    val rawText: String,
    val placeLabel: String,
    val mapX: Float,
    val mapY: Float,
    val bearingDeg: Float, // 0f = North (up), 90f = East (right), 180f = South, 270f = West
    val timestampMs: Long,
    val sourceChannel: String = "@kpszsu",
)

data class AirForcePost(
    val id: String,
    val timestampMs: Long,
    val text: String,
    val detectedType: AirTargetType,
    val placeLabel: String,
    val sourceChannel: String = "@kpszsu",
)

data class KpszsuFeedResult(
    val fetchedAtMs: Long,
    val activeTargets: List<AirTargetMarker>,
    val recentPosts: List<AirForcePost>,
)
