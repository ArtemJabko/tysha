package ua.rienquunreve.tysha.domain.map

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class MapPolygonData(
    val width: Float,
    val height: Float,
    val regions: List<MapRegionShape>,
    val cities: List<MapCityPin>
)

@Serializable
data class MapRegionShape(
    val id: String,
    val nameUk: String,
    val cx: Float,
    val cy: Float,
    val polygons: List<List<List<Float>>>
)

@Serializable
data class MapCityPin(
    val id: String,
    val nameUk: String,
    val cx: Float,
    val cy: Float
)

object UkraineMapLoader {
    const val DEFAULT_ASSET_NAME = "ukraine_map.json"
    const val CITY_HIT_RADIUS = 22f

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun loadFromJson(json: String): MapPolygonData =
        jsonParser.decodeFromString(MapPolygonData.serializer(), json)

    fun loadFromAssets(
        context: Context,
        assetName: String = DEFAULT_ASSET_NAME
    ): MapPolygonData {
        val raw = context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return loadFromJson(raw)
    }

    fun hitTest(
        map: MapPolygonData,
        x: Float,
        y: Float,
        cityHitRadius: Float = CITY_HIT_RADIUS
    ): String? {
        val maxDistSq = cityHitRadius * cityHitRadius
        var closestCityId: String? = null
        var closestDistSq = Float.MAX_VALUE
        for (city in map.cities) {
            val dx = x - city.cx
            val dy = y - city.cy
            val distSq = dx * dx + dy * dy
            if (distSq <= maxDistSq && distSq < closestDistSq) {
                closestDistSq = distSq
                closestCityId = city.id
            }
        }
        if (closestCityId != null) {
            return closestCityId
        }

        for (region in map.regions) {
            for (polygon in region.polygons) {
                if (isPointInPolygon(x, y, polygon)) {
                    return region.id
                }
            }
        }
        return null
    }

    fun isPointInPolygon(x: Float, y: Float, polygon: List<List<Float>>): Boolean {
        val count = polygon.size
        if (count < 3) return false
        var inside = false
        var j = count - 1
        for (i in 0 until count) {
            val pi = polygon[i]
            val pj = polygon[j]
            if (pi.size >= 2 && pj.size >= 2) {
                val xi = pi[0]
                val yi = pi[1]
                val xj = pj[0]
                val yj = pj[1]
                val intersects = ((yi > y) != (yj > y)) &&
                    (x < (xj - xi) * (y - yi) / (yj - yi) + xi)
                if (intersects) {
                    inside = !inside
                }
            }
            j = i
        }
        return inside
    }
}
