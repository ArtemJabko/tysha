package ua.rienquunreve.tysha.domain.model

enum class AlertState {
    CLEAR,
    PARTIAL,
    ACTIVE
}

enum class ThreatType {
    AIR_RAID,
    ARTILLERY,
    URBAN_FIGHTS,
    CHEMICAL,
    NUCLEAR,
    UNKNOWN
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    NIGHT
}

data class UaRegion(
    val id: String,
    val nameUk: String,
    val nameEn: String,
    val nameRu: String,
    val ubillingKey: String,
    val aiuUid: Int
) {
    fun localizedName(languageTag: String): String {
        val lang = languageTag.lowercase().substringBefore('-').substringBefore('_')
        return when (lang) {
            "en" -> nameEn
            "ru" -> nameRu
            else -> nameUk
        }
    }
}

object UkraineRegions {
    const val DEFAULT_REGION_ID = "kyiv_city"

    val all: List<UaRegion> = listOf(
        UaRegion(
            id = "kyiv_city",
            nameUk = "м. Київ",
            nameEn = "Kyiv",
            nameRu = "г. Киев",
            ubillingKey = "м. Київ",
            aiuUid = 31
        ),
        UaRegion(
            id = "kyiv_oblast",
            nameUk = "Київська область",
            nameEn = "Kyiv Oblast",
            nameRu = "Киевская область",
            ubillingKey = "Київська область",
            aiuUid = 14
        ),
        UaRegion(
            id = "vinnytsia",
            nameUk = "Вінницька область",
            nameEn = "Vinnytsia Oblast",
            nameRu = "Винницкая область",
            ubillingKey = "Вінницька область",
            aiuUid = 4
        ),
        UaRegion(
            id = "volyn",
            nameUk = "Волинська область",
            nameEn = "Volyn Oblast",
            nameRu = "Волынская область",
            ubillingKey = "Волинська область",
            aiuUid = 8
        ),
        UaRegion(
            id = "dnipro",
            nameUk = "Дніпропетровська область",
            nameEn = "Dnipropetrovsk Oblast",
            nameRu = "Днепропетровская область",
            ubillingKey = "Дніпропетровська область",
            aiuUid = 9
        ),
        UaRegion(
            id = "donetsk",
            nameUk = "Донецька область",
            nameEn = "Donetsk Oblast",
            nameRu = "Донецкая область",
            ubillingKey = "Донецька область",
            aiuUid = 28
        ),
        UaRegion(
            id = "zhytomyr",
            nameUk = "Житомирська область",
            nameEn = "Zhytomyr Oblast",
            nameRu = "Житомирская область",
            ubillingKey = "Житомирська область",
            aiuUid = 10
        ),
        UaRegion(
            id = "zakarpattia",
            nameUk = "Закарпатська область",
            nameEn = "Zakarpattia Oblast",
            nameRu = "Закарпатская область",
            ubillingKey = "Закарпатська область",
            aiuUid = 11
        ),
        UaRegion(
            id = "zaporizhzhia",
            nameUk = "Запорізька область",
            nameEn = "Zaporizhzhia Oblast",
            nameRu = "Запорожская область",
            ubillingKey = "Запорізька область",
            aiuUid = 12
        ),
        UaRegion(
            id = "ivano_frankivsk",
            nameUk = "Івано-Франківська область",
            nameEn = "Ivano-Frankivsk Oblast",
            nameRu = "Ивано-Франковская область",
            ubillingKey = "Івано-Франківська область",
            aiuUid = 13
        ),
        UaRegion(
            id = "kirovohrad",
            nameUk = "Кіровоградська область",
            nameEn = "Kirovohrad Oblast",
            nameRu = "Кировоградская область",
            ubillingKey = "Кіровоградська область",
            aiuUid = 15
        ),
        UaRegion(
            id = "luhansk",
            nameUk = "Луганська область",
            nameEn = "Luhansk Oblast",
            nameRu = "Луганская область",
            ubillingKey = "Луганська область",
            aiuUid = 16
        ),
        UaRegion(
            id = "lviv",
            nameUk = "Львівська область",
            nameEn = "Lviv Oblast",
            nameRu = "Львовская область",
            ubillingKey = "Львівська область",
            aiuUid = 27
        ),
        UaRegion(
            id = "mykolaiv",
            nameUk = "Миколаївська область",
            nameEn = "Mykolaiv Oblast",
            nameRu = "Николаевская область",
            ubillingKey = "Миколаївська область",
            aiuUid = 17
        ),
        UaRegion(
            id = "odesa",
            nameUk = "Одеська область",
            nameEn = "Odesa Oblast",
            nameRu = "Одесская область",
            ubillingKey = "Одеська область",
            aiuUid = 18
        ),
        UaRegion(
            id = "poltava",
            nameUk = "Полтавська область",
            nameEn = "Poltava Oblast",
            nameRu = "Полтавская область",
            ubillingKey = "Полтавська область",
            aiuUid = 19
        ),
        UaRegion(
            id = "rivne",
            nameUk = "Рівненська область",
            nameEn = "Rivne Oblast",
            nameRu = "Ровенская область",
            ubillingKey = "Рівненська область",
            aiuUid = 5
        ),
        UaRegion(
            id = "sumy",
            nameUk = "Сумська область",
            nameEn = "Sumy Oblast",
            nameRu = "Сумская область",
            ubillingKey = "Сумська область",
            aiuUid = 20
        ),
        UaRegion(
            id = "ternopil",
            nameUk = "Тернопільська область",
            nameEn = "Ternopil Oblast",
            nameRu = "Тернопольская область",
            ubillingKey = "Тернопільська область",
            aiuUid = 21
        ),
        UaRegion(
            id = "kharkiv",
            nameUk = "Харківська область",
            nameEn = "Kharkiv Oblast",
            nameRu = "Харьковская область",
            ubillingKey = "Харківська область",
            aiuUid = 22
        ),
        UaRegion(
            id = "kherson",
            nameUk = "Херсонська область",
            nameEn = "Kherson Oblast",
            nameRu = "Херсонская область",
            ubillingKey = "Херсонська область",
            aiuUid = 23
        ),
        UaRegion(
            id = "khmelnytskyi",
            nameUk = "Хмельницька область",
            nameEn = "Khmelnytskyi Oblast",
            nameRu = "Хмельницкая область",
            ubillingKey = "Хмельницька область",
            aiuUid = 3
        ),
        UaRegion(
            id = "cherkasy",
            nameUk = "Черкаська область",
            nameEn = "Cherkasy Oblast",
            nameRu = "Черкасская область",
            ubillingKey = "Черкаська область",
            aiuUid = 24
        ),
        UaRegion(
            id = "chernivtsi",
            nameUk = "Чернівецька область",
            nameEn = "Chernivtsi Oblast",
            nameRu = "Черновицкая область",
            ubillingKey = "Чернівецька область",
            aiuUid = 26
        ),
        UaRegion(
            id = "chernihiv",
            nameUk = "Чернігівська область",
            nameEn = "Chernihiv Oblast",
            nameRu = "Черниговская область",
            ubillingKey = "Чернігівська область",
            aiuUid = 25
        ),
        UaRegion(
            id = "crimea",
            nameUk = "Автономна Республіка Крим",
            nameEn = "AR Crimea",
            nameRu = "Автономная Республика Крым",
            ubillingKey = "Автономна Республіка Крим",
            aiuUid = 29
        ),
        UaRegion(
            id = "sevastopol",
            nameUk = "Севастополь",
            nameEn = "Sevastopol",
            nameRu = "Севастополь",
            ubillingKey = "Севастополь",
            aiuUid = 30
        )
    )

    val byId: Map<String, UaRegion> = all.associateBy { it.id }

    val byUbillingKey: Map<String, UaRegion> = all.associateBy { it.ubillingKey }

    val byAiuUid: Map<Int, UaRegion> = all.associateBy { it.aiuUid }

    private val normalizedAliases: Map<String, UaRegion> = buildMap {
        all.forEach { region ->
            put(normalize(region.ubillingKey), region)
            put(normalize(region.nameUk), region)
            put(normalize(region.nameEn), region)
            put(normalize(region.nameRu), region)
            put(normalize(region.id), region)
        }
        byId["kyiv_city"]?.let { kyiv ->
            put(normalize("Київ"), kyiv)
            put(normalize("м.Київ"), kyiv)
            put(normalize("місто Київ"), kyiv)
        }
        byId["sevastopol"]?.let { sevastopol ->
            put(normalize("м. Севастополь"), sevastopol)
            put(normalize("м.Севастополь"), sevastopol)
            put(normalize("місто Севастополь"), sevastopol)
            put(normalize("г. Севастополь"), sevastopol)
        }
        byId["crimea"]?.let { crimea ->
            put(normalize("АР Крим"), crimea)
            put(normalize("Крим"), crimea)
            put(normalize("Crimea"), crimea)
            put(normalize("Autonomous Republic of Crimea"), crimea)
        }
    }

    fun findById(id: String): UaRegion? = byId[id]

    fun findByUbillingKey(key: String): UaRegion? =
        byUbillingKey[key] ?: normalizedAliases[normalize(key)]

    fun findByAiuUid(uid: Int): UaRegion? = byAiuUid[uid]

    fun findByOblastName(name: String): UaRegion? =
        byUbillingKey[name] ?: normalizedAliases[normalize(name)]

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")
}

data class RegionAlertStatus(
    val regionId: String,
    val state: AlertState,
    val threatType: ThreatType = ThreatType.AIR_RAID,
    val changedAtMs: Long? = null,
    val details: String = ""
)

data class AlertsSnapshot(
    val fetchedAtMs: Long,
    val sourceName: String,
    val statuses: Map<String, RegionAlertStatus>
) {
    val activeCount: Int
        get() = statuses.values.count { it.state == AlertState.ACTIVE }

    val partialCount: Int
        get() = statuses.values.count { it.state == AlertState.PARTIAL }

    val alertedCount: Int
        get() = statuses.values.count { it.state != AlertState.CLEAR }

    fun statusFor(regionId: String): RegionAlertStatus =
        statuses[regionId] ?: RegionAlertStatus(
            regionId = regionId,
            state = AlertState.CLEAR
        )
}

data class AlertHistoryEvent(
    val id: Long = 0,
    val regionId: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val threatType: ThreatType = ThreatType.AIR_RAID
)

data class SleepAlertStats(
    val totalAlertMinutes: Int,
    val nightAlertMinutes: Int,
    val alertCount: Int,
    val longestMinutes: Int,
    val dailyMinutes: List<DailyAlertMinutes>
)

data class DailyAlertMinutes(
    val dateIso: String,
    val dayLabel: String,
    val totalMinutes: Int,
    val nightMinutes: Int
)
