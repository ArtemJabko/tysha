package ua.rienquunreve.tysha.domain.threats

import kotlin.math.atan2

data class GeoPoint(
    val nameUk: String,
    val mapX: Float,
    val mapY: Float,
    val isCity: Boolean,
)

internal data class GeoMatch(
    val point: GeoPoint,
    val start: Int,
    val end: Int,
)

object UkraineGazetteer {

    private const val COS_LAT = 0.6626200482
    private const val MIN_X = 14.6656553967
    private const val MIN_Y = -52.3689270020
    private const val SCALE = 83.7181254092

    const val MAP_WIDTH: Float = 1000.0f
    const val MAP_HEIGHT: Float = 668.7f

    private const val MAP_MARGIN: Float = 8.0f
    private const val DIAG_SCALE: Float = 0.70710677f

    private const val LEFT_BOUND = "(?<![а-яіїєґa-z0-9])"
    private const val RIGHT_BOUND = "(?![а-яіїєґa-z0-9])"
    private const val OBL_SUFFIX = "(?:\\s+обл(?:аст[іюь]|асть|\\.)?)?"

    fun projectLonLat(lon: Double, lat: Double): Pair<Float, Float> =
        ((lon * COS_LAT - MIN_X) * SCALE).toFloat() to ((-lat - MIN_Y) * SCALE).toFloat()

    private data class GazetteerEntry(
        val point: GeoPoint,
        val regex: Regex,
        val offsetX: Float = 0f,
        val offsetY: Float = 0f,
    )

    private fun region(
        nameUk: String,
        lon: Double,
        lat: Double,
        offsetX: Float,
        offsetY: Float,
        pattern: String,
    ): GazetteerEntry {
        val (x, y) = projectLonLat(lon, lat)
        return GazetteerEntry(
            point = GeoPoint(nameUk = nameUk, mapX = x, mapY = y, isCity = false),
            regex = Regex("$LEFT_BOUND(?:$pattern)$RIGHT_BOUND"),
            offsetX = offsetX,
            offsetY = offsetY,
        )
    }

    private fun city(
        nameUk: String,
        lon: Double,
        lat: Double,
        pattern: String,
    ): GazetteerEntry {
        val (x, y) = projectLonLat(lon, lat)
        return GazetteerEntry(
            point = GeoPoint(nameUk = nameUk, mapX = x, mapY = y, isCity = true),
            regex = Regex("$LEFT_BOUND(?:$pattern)$RIGHT_BOUND"),
            offsetX = 18f,
            offsetY = 18f,
        )
    }

    private val entries: List<GazetteerEntry> = listOf(
        // ==================== 25 Regions (24 Oblasts + AR Crimea) ====================
        // (Kyiv city & Sevastopol city are included in the cities list below for all 27 regions)
        region(
            nameUk = "Київська область",
            lon = 30.4053, lat = 50.3240, offsetX = 36f, offsetY = 44f,
            pattern = "київщин[аиіуоюе]?|київськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Черкаська область",
            lon = 31.1732, lat = 49.2418, offsetX = 40f, offsetY = 34f,
            pattern = "черкащин[аиіуоюе]?|черкаськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Кіровоградська область",
            lon = 32.1016, lat = 48.4761, offsetX = 50f, offsetY = 28f,
            pattern = "кіровоградщин[аиіуоюе]?|кіровоградськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Чернігівська область",
            lon = 32.0908, lat = 51.3679, offsetX = 38f, offsetY = 38f,
            pattern = "чернігівщин[аиіуоюе]?|чернігівськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Сумська область",
            lon = 34.0629, lat = 51.1577, offsetX = 34f, offsetY = 42f,
            pattern = "сумщин[аиіуоюе]?|сумськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Полтавська область",
            lon = 34.0016, lat = 49.7231, offsetX = 42f, offsetY = 34f,
            pattern = "полтавщин[аиіуоюе]?|полтавськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Дніпропетровська область",
            lon = 35.0832, lat = 48.2993, offsetX = 48f, offsetY = 32f,
            pattern = "дніпропетровщин[аиіуоюе]?|дніпропетровськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Харківська область",
            lon = 36.4046, lat = 49.4902, offsetX = 40f, offsetY = 36f,
            pattern = "харківщин[аиіуоюе]?|харківськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Одеська область",
            lon = 29.7257, lat = 46.6199, offsetX = 36f, offsetY = 56f,
            pattern = "одещин[аиіуоюе]?|одеськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Миколаївська область",
            lon = 31.8889, lat = 47.3903, offsetX = 36f, offsetY = 30f,
            pattern = "миколаївщин[аиіуоюе]?|миколаївськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Херсонська область",
            lon = 33.3184, lat = 46.6306, offsetX = 40f, offsetY = 34f,
            pattern = "херсонщин[аиіуоюе]?|херсонськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Запорізька область",
            lon = 35.8836, lat = 47.2470, offsetX = 38f, offsetY = 36f,
            pattern = "запоріжчин[аиіуоюе]?|запорізьк[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Донецька область",
            lon = 37.5691, lat = 48.1022, offsetX = 32f, offsetY = 44f,
            pattern = "донеччин[аиіуоюе]?|донецьк(?:ої|ій|ою)$OBL_SUFFIX|донецьк[ау]\\s+обл(?:аст[іюь]|асть|\\.)?",
        ),
        region(
            nameUk = "Луганська область",
            lon = 38.9373, lat = 49.0136, offsetX = 28f, offsetY = 42f,
            pattern = "луганщин[аиіуоюе]?|луганськ(?:ої|ій|ою)$OBL_SUFFIX|луганськ[ау]\\s+обл(?:аст[іюь]|асть|\\.)?",
        ),
        region(
            nameUk = "Житомирська область",
            lon = 28.6333, lat = 50.6536, offsetX = 32f, offsetY = 40f,
            pattern = "житомирщин[аиіуоюе]?|житомирськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Вінницька область",
            lon = 28.7757, lat = 48.8858, offsetX = 34f, offsetY = 36f,
            pattern = "віннич?чин[аиіуоюе]?|вінницьк[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Хмельницька область",
            lon = 27.0217, lat = 49.3636, offsetX = 22f, offsetY = 40f,
            pattern = "хмельнич?чин[аиіуоюе]?|хмельницьк(?:а|ої|ій|у|ою)$OBL_SUFFIX",
        ),
        region(
            nameUk = "Рівненська область",
            lon = 26.1870, lat = 50.9487, offsetX = 32f, offsetY = 36f,
            pattern = "рівненщин[аиіуоюе]?|рівненськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Волинська область",
            lon = 24.9486, lat = 50.9702, offsetX = 32f, offsetY = 32f,
            pattern = "волин(?:ь|і|ню|щин[аиіуоюе]?|ськ[аоїуюіий]+$OBL_SUFFIX)",
        ),
        region(
            nameUk = "Львівська область",
            lon = 24.1590, lat = 49.7231, offsetX = 34f, offsetY = 36f,
            pattern = "львівщин[аиіуоюе]?|львівськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Тернопільська область",
            lon = 25.6498, lat = 49.2752, offsetX = 22f, offsetY = 34f,
            pattern = "тернопільщин[аиіуоюе]?|тернопільськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Івано-Франківська область",
            lon = 24.7287, lat = 48.7126, offsetX = 26f, offsetY = 34f,
            pattern = "(?:івано[- ])?франківщин[аиіуоюе]?|прикарпатт[яюі](?:ям)?|(?:івано[- ])?франківськ(?:ої|ій|ою)$OBL_SUFFIX|(?:івано[- ])?франківськ[ау]\\s+обл(?:аст[іюь]|асть|\\.)?",
        ),
        region(
            nameUk = "Чернівецька область",
            lon = 26.3655, lat = 48.3973, offsetX = 32f, offsetY = 18f,
            pattern = "чернівеччин[аиіуоюе]?|буковин[аиіуоюе]?|чернівецьк[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Закарпатська область",
            lon = 23.3406, lat = 48.3698, offsetX = 30f, offsetY = 22f,
            pattern = "закарпатт[яюі](?:ям)?|закарпатськ[аоїуюіий]+$OBL_SUFFIX",
        ),
        region(
            nameUk = "Автономна Республіка Крим",
            lon = 34.6470, lat = 45.3083, offsetX = 48f, offsetY = 34f,
            pattern = "(?:ар\\s+)?крим(?:у|ом|і|ськ[аоїуюіий]+)?",
        ),

        // ==================== 130+ Ukrainian Cities & Towns ====================
        // Kyiv & Kyiv Oblast
        city("Київ", 30.5234, 50.4501, "(?:м\\.\\s*)?(?:київ|києв[аіу]|києвом)"),
        city("Бровари", 30.7909, 50.5111, "бровар(?:и|ів|ах|ам|ами)?"),
        city("Бориспіль", 30.9558, 50.3510, "борисп[іо]л[ьяюі](?:ем)?"),
        city("Біла Церква", 30.1128, 49.7989, "біл[аоїуюі]+\\s+церкв[аиіуою]+"),
        city("Васильків", 30.3158, 50.1774, "васильк[іо]в(?:а|у|і|ом)?"),
        city("Ірпінь", 30.2447, 50.5188, "ірп[іе]н[ьяюі](?:ем)?"),
        city("Буча", 30.2120, 50.5434, "буч(?:а|і|у|ею)"),
        city("Фастів", 29.9181, 50.0794, "фаст[іо]в(?:а|у|і|ом)?"),
        city("Обухів", 30.6225, 50.1100, "обух[іо]в(?:а|у|і|ом)?"),
        city("Вишгород", 30.4860, 50.5833, "вишгород(?:а|у|і|ом)?"),
        city("Переяслав", 31.4450, 50.0725, "переяслав(?:а|у|і|ом)?"),
        city("Яготин", 31.7819, 50.2564, "яготин(?:а|у|і|ом)?"),
        city("Славутич", 30.7450, 51.5228, "славутич(?:а|у|і|ем)?"),
        city("Чорнобиль", 30.2219, 51.2763, "чорнобил[ьяюі](?:ем)?"),
        city("Макарів", 29.8142, 50.4642, "макар[іо]в(?:а|у|і|ом)?"),
        city("Бородянка", 29.9347, 50.6447, "бородян[кц][аиіуою]+"),
        city("Іванків", 29.9033, 50.9353, "іванк[іо]в(?:а|у|і|ом)?"),

        // Cherkasy Oblast
        city("Черкаси", 32.0598, 49.4444, "черкас(?:и|ах|ам|ами)?"),
        city("Умань", 30.2219, 48.7487, "уман[ьяюі](?:ню)?"),
        city("Тальне", 30.6964, 48.8886, "тальн(?:е|ого|ому|им|ім)"),
        city("Звенигородка", 30.9675, 49.0703, "звенигород[кц][аиіуою]+"),
        city("Сміла", 31.8831, 49.2225, "сміл(?:а|и|і|у|ою)"),
        city("Канів", 31.4608, 49.7544, "кан[іе]в(?:а|у|і|ом)?"),
        city("Золотоноша", 32.0439, 49.6694, "золотонош(?:а|і|у|ею)"),
        city("Корсунь-Шевченківський", 31.2581, 49.4236, "корсун[ьяюі][- ]шевченківськ[а-яіїєґ]*"),
        city("Шпола", 31.3944, 49.0069, "шпол(?:а|и|і|у|ою)"),
        city("Жашків", 30.1114, 49.2458, "жашк[іо]в(?:а|у|і|ом)?"),

        // Dnipropetrovsk Oblast
        city("Дніпро", 35.0462, 48.4647, "дніпр(?:о|а|і|у|ом|ові)"),
        city("Кривий Ріг", 33.3918, 47.9105, "крив(?:ий|ого|ому|им|ім)\\s+р[іо][гз](?:у|а|і|ом)?"),
        city("Кам'янське", 34.6021, 48.5113, "кам'янськ(?:е|ого|ому|им|ім)"),
        city("Павлоград", 35.8700, 48.5343, "павлоград(?:а|у|і|ом)?"),
        city("Нікополь", 34.3976, 47.5772, "нікопол[ьяюі](?:ем)?"),
        city("Самар", 35.2553, 48.6378, "новомосковськ(?:а|у|і|ом)?|самар(?:а|у|і|ом)?"),
        city("Синельникове", 35.5122, 48.3186, "синельников(?:е|ого|ому|им|ім)"),
        city("Марганець", 34.6256, 47.6447, "марган(?:ець|ця|цю|ці|цем)"),
        city("Жовті Води", 33.5025, 48.3489, "жовт[іи][а-яіїєґ]*\\s+вод[аиу]?[а-яіїєґ]*"),
        city("П'ятихатки", 33.7028, 48.4142, "п'ятихат[ок][а-яіїєґ]*"),

        // Zaporizhzhia Oblast
        city("Запоріжжя", 35.1396, 47.8388, "запоріжж[яюі](?:ям)?"),
        city("Мелітополь", 35.3653, 46.8489, "мелітопол[ьяюі](?:ем)?"),
        city("Бердянськ", 36.7844, 46.7556, "бердянськ(?:а|у|і|ом)?"),
        city("Енергодар", 34.6561, 47.4989, "енергодар(?:а|у|і|ом)?"),
        city("Токмак", 35.7058, 47.2514, "токма[кц](?:а|у|і|ом)?"),
        city("Оріхів", 35.7867, 47.5664, "оріх[іо]в(?:а|у|і|ом)?"),
        city("Гуляйполе", 36.2564, 47.6639, "гуляйпол[яюіе](?:ем)?"),

        // Kharkiv Oblast
        city("Харків", 36.2304, 49.9935, "харків|харков[аіу]|харково?м"),
        city("Чугуїв", 36.6861, 49.8358, "чугу[їє]в(?:а|у|і|ом)?"),
        city("Ізюм", 37.2567, 49.2128, "ізюм(?:а|у|і|ом)?"),
        city("Лозова", 36.3164, 48.8894, "лозов(?:а|ої|ій|у|ою)"),
        city("Куп'янськ", 37.6161, 49.7106, "куп'янськ(?:а|у|і|ом)?"),
        city("Богодухів", 35.5244, 50.1614, "богодух[іо]в(?:а|у|і|ом)?"),
        city("Балаклія", 36.8672, 49.4658, "балаклі[яїю](?:єю)?"),
        city("Мерефа", 36.0592, 49.8167, "мереф(?:а|и|і|у|ою)"),
        city("Берестин", 35.4567, 49.3719, "берестин(?:а|у|і|ом)?|красноград(?:а|у|і|ом)?"),
        city("Вовчанськ", 36.9411, 50.2881, "вовчанськ(?:а|у|і|ом)?"),
        city("Златопіль", 36.2144, 49.3869, "златоп[іо]л[ьяюі](?:ем)?|первомайськ(?:ий|ого|ому|им|ім)"),

        // Poltava Oblast
        city("Полтава", 34.5514, 49.5883, "полтав(?:а|и|і|у|ою)"),
        city("Кременчук", 33.4100, 49.0658, "кременчу[кгц](?:а|у|і|ом)?"),
        city("Миргород", 33.6061, 49.9658, "миргород(?:а|у|і|ом)?"),
        city("Лубни", 32.9889, 50.0161, "луб(?:ни|ен|нів|нах|нам|нами)"),
        city("Горішні Плавні", 33.6589, 49.0047, "горішн[іи][а-яіїєґ]*\\s+плавн[іия][а-яіїєґ]*"),
        city("Гадяч", 33.9889, 50.3669, "гадяч(?:а|у|і|ем)?"),
        city("Пирятин", 32.5019, 50.2442, "пирятин(?:а|у|і|ом)?"),
        city("Решетилівка", 34.0758, 49.5661, "решетилів[кц][аиіуою]+"),
        city("Кобеляки", 34.1981, 49.1461, "кобеляк(?:и|ах|ам|ами)?"),

        // Sumy Oblast
        city("Суми", 34.7981, 50.9077, "сум(?:и|ах|ам|ами)?"),
        city("Конотоп", 33.2028, 51.2369, "конотоп(?:а|у|і|ом)?"),
        city("Шостка", 33.4697, 51.8631, "шост[кц][аиіуою]+"),
        city("Охтирка", 34.8922, 50.3075, "охтир[кц][аиіуою]+"),
        city("Ромни", 33.4750, 50.7428, "ром(?:ни|ен|нів|нах|нам|нами)"),
        city("Глухів", 33.9164, 51.6789, "глух[іо]в(?:а|у|і|ом)?"),
        city("Кролевець", 33.3811, 51.5522, "кролев(?:ець|ця|цю|ці|цем)"),
        city("Білопілля", 34.3067, 51.1475, "білопілл[яюі](?:ям)?"),
        city("Тростянець", 34.9617, 50.4819, "тростян(?:ець|ця|цю|ці|цем)"),

        // Chernihiv Oblast
        city("Чернігів", 31.2893, 51.4982, "чернігів|чернігов[аіу]|чернігово?м"),
        city("Ніжин", 31.8861, 51.0481, "ніжин(?:а|у|і|ом)?"),
        city("Прилуки", 32.3861, 50.5936, "прилук(?:и|ах|ам|ами)?"),
        city("Корюківка", 32.2564, 51.7717, "корюків[кц][аиіуою]+"),
        city("Бахмач", 32.8300, 51.1819, "бахмач(?:а|у|і|ем)?"),
        city("Новгород-Сіверський", 33.2667, 52.0083, "новгород[аіу]?[- ]сіверськ[а-яіїєґ]*"),

        // Zhytomyr Oblast
        city("Житомир", 28.6587, 50.2547, "житомир(?:а|у|і|ом)?"),
        city("Бердичів", 28.5900, 49.8989, "бердич[іе]в(?:а|у|і|ом)?"),
        city("Коростень", 28.6475, 50.9531, "коростен[ьяюі](?:ем)?"),
        city("Звягель", 27.6203, 50.5950, "звягел[ьяюі](?:ем)?|новоград[аіу]?[- ]волинськ[а-яіїєґ]*"),
        city("Малин", 29.2439, 50.7689, "малин(?:а|у|і|ом)?"),
        city("Овруч", 28.8086, 51.3247, "овруч(?:а|у|і|ем)?"),
        city("Олевськ", 27.6486, 51.2275, "олевськ(?:а|у|і|ом)?"),
        city("Озерне", 28.7381, 50.1806, "озерн(?:е|ого|ому|им|ім)"),

        // Vinnytsia Oblast
        city("Вінниця", 28.4682, 49.2331, "вінниц(?:я|і|ю|ею)"),
        city("Жмеринка", 28.1128, 49.0372, "жмерин[кц][аиіуою]+"),
        city("Могилів-Подільський", 27.7986, 48.4450, "могил[іе]в[аіу]?[- ]подільськ[а-яіїєґ]*"),
        city("Козятин", 28.8336, 49.7167, "козятин(?:а|у|і|ом)?"),
        city("Ладижин", 29.2414, 48.6908, "ладижин(?:а|у|і|ом)?"),
        city("Гайсин", 29.3842, 48.8103, "гайсин(?:а|у|і|ом)?"),
        city("Хмільник", 27.9572, 49.5569, "хмільни[кц](?:а|у|і|ом)?"),
        city("Тульчин", 28.8478, 48.6744, "тульчин(?:а|у|і|ом)?"),

        // Khmelnytskyi Oblast
        city("Хмельницький", 26.9871, 49.4230, "хмельницьк(?:ий|ого|ому|им|ім)"),
        city("Старокостянтинів", 27.2206, 49.7556, "старокостянтин[іо]в(?:а|у|і|ом)?"),
        city("Кам'янець-Подільський", 26.5850, 48.6833, "кам'ян(?:ець|ц[яюіе][а-яіїєґ]*)[- ]подільськ[а-яіїєґ]*"),
        city("Шепетівка", 27.0653, 50.1833, "шепетів[кц][аиіуою]+"),
        city("Славута", 26.8686, 50.3028, "славут(?:а|и|і|у|ою)"),
        city("Нетішин", 26.6394, 50.3300, "нетішин(?:а|у|і|ом)?"),

        // Kirovohrad Oblast
        city("Кропивницький", 32.2623, 48.5079, "кропивницьк(?:ий|ого|ому|им|ім)"),
        city("Олександрія", 33.1156, 48.6694, "олександрі[яїю](?:єю)?"),
        city("Світловодськ", 33.2147, 49.0519, "світловодськ(?:а|у|і|ом)?"),
        city("Знам'янка", 32.6733, 48.7136, "знам'ян[кц][аиіуою]+"),
        city("Долинська", 32.7647, 48.1108, "долинськ(?:а|ої|ій|у|ою)"),
        city("Новоукраїнка", 31.5269, 48.3164, "новоукраїн[кц][аиіуою]+"),

        // Mykolaiv Oblast
        city("Миколаїв", 31.9946, 46.9750, "миколаїв|миколаєв[аіу]|миколаєвом"),
        city("Вознесенськ", 31.3369, 47.5647, "вознесенськ(?:а|у|і|ом)?"),
        city("Первомайськ", 30.8492, 48.0439, "первомайськ(?:а|у|і|ом)?"),
        city("Очаків", 31.5494, 46.6186, "очак[іо]в(?:а|у|і|ом)?"),
        city("Баштанка", 32.4358, 47.4050, "баштан[кц][аиіуою]+"),
        city("Південноукраїнськ", 31.1753, 47.8219, "(?:південно|южно)українськ(?:а|у|і|ом)?"),
        city("Снігурівка", 32.7997, 47.0711, "снігурів[кц][аиіуою]+"),

        // Odesa Oblast
        city("Одеса", 30.7233, 46.4825, "одес(?:а|и|і|у|ою)"),
        city("Чорноморськ", 30.6542, 46.3017, "чорноморськ(?:а|у|і|ом)?"),
        city("Ізмаїл", 28.8364, 45.3492, "ізмаїл(?:а|у|і|ом)?"),
        city("Білгород-Дністровський", 30.3414, 46.1969, "білгород[аіу]?[- ]дністровськ[а-яіїєґ]*"),
        city("Затока", 30.4567, 46.0669, "зато[кц][аиіуою]+"),
        city("Подільськ", 29.5350, 47.7419, "подільськ(?:а|у|і|ом)?"),
        city("Южне", 31.1014, 46.6236, "южн(?:е|ого|ому|им|ім)|м\\.\\s*південн(?:е|ого|ому)"),
        city("Рені", 28.2886, 45.4578, "рені"),
        city("Кілія", 29.2639, 45.4550, "кілі[яїю](?:єю)?"),
        city("Арциз", 29.4317, 45.9964, "арциз(?:а|у|і|ом)?"),
        city("Роздільна", 30.0750, 46.8511, "роздільн(?:а|ої|ій|у|ою)"),

        // Kherson Oblast
        city("Херсон", 32.6169, 46.6354, "херсон(?:а|у|і|ом)?"),
        city("Берислав", 33.4283, 46.8414, "берислав(?:а|у|і|ом)?"),
        city("Нова Каховка", 33.3606, 46.7544, "(?:нов[аоїуюі]+\\s+)?кахов[кц][аиіуою]+"),
        city("Генічеськ", 34.8058, 46.1764, "генічеськ(?:а|у|і|ом)?"),
        city("Скадовськ", 32.9125, 46.1194, "скадовськ(?:а|у|і|ом)?"),

        // Rivne Oblast
        city("Рівне", 26.2516, 50.6199, "рівн(?:е|ого|ому|им|ім)"),
        city("Дубно", 25.7350, 50.4169, "дубн(?:о|а|у|і|ом)"),
        city("Сарни", 26.6019, 51.3381, "сарн(?:и|ах|ам|ами)?"),
        city("Вараш", 25.8508, 51.3450, "вараш(?:а|у|і|ем)?"),
        city("Костопіль", 26.4478, 50.8819, "костоп[іо]л[ьяюі](?:ем)?"),
        city("Острог", 26.5194, 50.3292, "остро[гз](?:а|у|і|ом)?"),

        // Volyn Oblast
        city("Луцьк", 25.3254, 50.7472, "луцьк(?:а|у|і|ом)?"),
        city("Ковель", 24.7144, 51.2156, "ковел[ьяюі](?:ем)?"),
        city("Нововолинськ", 24.1650, 50.7272, "нововолинськ(?:а|у|і|ом)?"),
        city("Володимир-Волинський", 24.3222, 50.8481, "володимир[аіу]?[- ]волинськ[а-яіїєґ]*"),

        // Lviv Oblast
        city("Львів", 24.0297, 49.8397, "львів|львов[аіу]|львовом"),
        city("Стрий", 23.8503, 49.2625, "стри(?:й|я|ю|ї|єм)"),
        city("Дрогобич", 23.5056, 49.3500, "дрогобич(?:а|у|і|ем)?"),
        city("Шептицький", 24.2289, 50.3867, "шептицьк(?:ий|ого|ому|им|ім)|червоноград(?:а|у|і|ом)?"),
        city("Яворів", 23.3931, 49.9469, "явор[іо]в(?:а|у|і|ом)?"),
        city("Самбір", 23.2028, 49.5167, "самб[іо]р(?:а|у|і|ом)?"),
        city("Броди", 25.1478, 50.0861, "брод(?:и|ів|ах|ам|ами)"),
        city("Золочів", 24.9011, 49.8075, "золоч[іе]в(?:а|у|і|ом)?"),
        city("Трускавець", 23.5064, 49.2806, "трускав(?:ець|ця|цю|ці|цем)"),

        // Ternopil Oblast
        city("Тернопіль", 25.5948, 49.5535, "терноп[іо]л[ьяюі](?:ем)?"),
        city("Чортків", 25.7981, 49.0175, "чортк[іо]в(?:а|у|і|ом)?"),
        city("Кременець", 25.7275, 50.1086, "кремен(?:ець|ця|цю|ці|цем)"),

        // Ivano-Frankivsk Oblast
        city("Івано-Франківськ", 24.7111, 48.9226, "(?:івано[- ])?франківськ(?:а|у|і|ом)?"),
        city("Коломия", 25.0403, 48.5306, "коломи[яїю](?:єю)?"),
        city("Калуш", 24.3656, 49.0119, "калуш(?:а|у|і|ем)?"),
        city("Бурштин", 24.6278, 49.2606, "бурштин(?:а|у|і|ом)?"),
        city("Надвірна", 24.5764, 48.6331, "надвірн(?:а|ої|ій|у|ою)"),

        // Chernivtsi Oblast
        city("Чернівці", 25.9358, 48.2921, "чернівц(?:і|ів|ях|ям|ями)"),
        city("Хотин", 26.4922, 48.5094, "хотин(?:а|у|і|ом)?"),
        city("Новодністровськ", 27.4369, 48.5797, "новодністровськ(?:а|у|і|ом)?"),

        // Zakarpattia Oblast
        city("Ужгород", 22.2879, 48.6208, "ужгород(?:а|у|і|ом)?"),
        city("Мукачево", 22.7117, 48.4414, "мукачев[оеаіу]|мукачевом|мукачів[аіу]"),
        city("Хуст", 23.2981, 48.1742, "хуст(?:а|у|і|ом)?"),
        city("Берегове", 22.6442, 48.2056, "берегов(?:е|ого|ому|им|ім)"),

        // Donetsk Oblast
        city("Краматорськ", 37.5844, 48.7389, "краматорськ(?:а|у|і|ом)?"),
        city("Слов'янськ", 37.6167, 48.8667, "слов'янськ(?:а|у|і|ом)?"),
        city("Покровськ", 37.1758, 48.2820, "покровськ(?:а|у|і|ом)?"),
        city("Костянтинівка", 37.7069, 48.5264, "костянтинів[кц][аиіуою]+"),
        city("Дружківка", 37.5278, 48.6175, "дружків[кц][аиіуою]+"),
        city("Добропілля", 37.0828, 48.4689, "добропілл[яюі](?:ям)?"),
        city("Бахмут", 38.0006, 48.5956, "бахмут(?:а|у|і|ом)?"),
        city("Маріуполь", 37.5434, 47.0971, "маріупол[ьяюі](?:ем)?"),
        city("Донецьк", 37.8028, 48.0159, "донецьк(?:а|у|і|ом)?"),
        city("Мирноград", 37.2681, 48.2911, "мирноград(?:а|у|і|ом)?"),

        // Luhansk Oblast
        city("Луганськ", 39.3078, 48.5740, "луганськ(?:а|у|і|ом)?"),
        city("Сіверськодонецьк", 38.4917, 48.9481, "(?:сіверсько|сєвєро|северо)донецьк(?:а|у|і|ом)?"),
        city("Лисичанськ", 38.4311, 48.9044, "лисичанськ(?:а|у|і|ом)?"),

        // Crimea & Sevastopol
        city("Севастополь", 33.5254, 44.6167, "севастопол[ьяюі](?:ем)?"),
        city("Сімферополь", 34.1024, 44.9521, "сімферопол[ьяюі](?:ем)?"),
        city("Джанкой", 34.3933, 45.7086, "джанко(?:й|я|ю|ї|єм)"),
        city("Керч", 36.4675, 45.3573, "керч(?:і|чю|ю)?"),
        city("Феодосія", 35.3822, 45.0319, "феодосі[яїю](?:єю)?"),
        city("Євпаторія", 33.3669, 45.1904, "євпаторі[яїю](?:єю)?"),
        city("Ялта", 34.1667, 44.4952, "ялт(?:а|и|і|у|ою)"),
    )

    val allPlaces: List<GeoPoint> = entries.map { it.point }
    val regions: List<GeoPoint> = entries.filter { !it.point.isCity }.map { it.point }
    val cities: List<GeoPoint> = entries.filter { it.point.isCity }.map { it.point }

    // Cardinal modifier immediately preceding a region (e.g. "на північ Київщини", "південь Одещини")
    // or preceding a city with "від" (e.g. "на північ від Києва").
    private val prefixCardinalRegexes: List<Pair<Regex, Pair<Float, Float>>> = listOf(
        // Compound diagonals first (must precede single cardinals)
        Regex("""$LEFT_BOUND(?:північно[- ]східн[а-яіїєґ]*|північн[а-яіїєґ]*\s+сх[іо]д[а-яіїєґ]*)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (DIAG_SCALE to -DIAG_SCALE),
        Regex("""$LEFT_BOUND(?:північно[- ]західн[а-яіїєґ]*|північн[а-яіїєґ]*\s+зах[іо]д[а-яіїєґ]*)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (-DIAG_SCALE to -DIAG_SCALE),
        Regex("""$LEFT_BOUND(?:південно[- ]східн[а-яіїєґ]*|південн[а-яіїєґ]*\s+сх[іо]д[а-яіїєґ]*)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (DIAG_SCALE to DIAG_SCALE),
        Regex("""$LEFT_BOUND(?:південно[- ]західн[а-яіїєґ]*|південн[а-яіїєґ]*\s+зах[іо]д[а-яіїєґ]*)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (-DIAG_SCALE to DIAG_SCALE),
        // Single cardinals
        Regex("""$LEFT_BOUND(?:північ(?:н[а-яіїєґ]*)?|півночі)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (0f to -1f),
        Regex("""$LEFT_BOUND(?:півден(?:ь|н[а-яіїєґ]*)|півдні|півдня)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (0f to 1f),
        Regex("""$LEFT_BOUND(?:захід(?:н[а-яіїєґ]*)?|заході|заходу)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (-1f to 0f),
        Regex("""$LEFT_BOUND(?:схід(?:н[а-яіїєґ]*)?|сході|сходу)(?:\s+(?:частин[аиіуою]+|район[аиіуою]*|від))?\s*$""") to (1f to 0f),
    )

    // Compass bearing patterns ordered by specificity so "на північ Київщини західним курсом" resolves to 270f (West).
    private val compoundCompassPatterns: List<Pair<Regex, Float>> = listOf(
        Regex("${LEFT_BOUND}північно[- ]східн[а-яіїєґ]*$RIGHT_BOUND") to 45f,
        Regex("${LEFT_BOUND}північно[- ]західн[а-яіїєґ]*$RIGHT_BOUND") to 315f,
        Regex("${LEFT_BOUND}південно[- ]східн[а-яіїєґ]*$RIGHT_BOUND") to 135f,
        Regex("${LEFT_BOUND}південно[- ]західн[а-яіїєґ]*$RIGHT_BOUND") to 225f,
    )

    private val explicitCoursePatterns: List<Pair<Regex, Float>> = listOf(
        Regex("""(?:північно[- ]східн[а-яіїєґ]*\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)(?:північний\s+схід|північно[- ]східн[а-яіїєґ]*))""") to 45f,
        Regex("""(?:північно[- ]західн[а-яіїєґ]*\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)(?:північний\s+захід|північно[- ]західн[а-яіїєґ]*))""") to 315f,
        Regex("""(?:південно[- ]східн[а-яіїєґ]*\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)(?:південний\s+схід|південно[- ]східн[а-яіїєґ]*))""") to 135f,
        Regex("""(?:південно[- ]західн[а-яіїєґ]*\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)(?:південний\s+захід|південно[- ]західн[а-яіїєґ]*))""") to 225f,
        Regex("""(?:західн(?:им|ій|ому|ого)\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)захід(?:ний|ним)?)""") to 270f,
        Regex("""(?:східн(?:им|ій|ому|ого)\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)схід(?:ний|ним)?)""") to 90f,
        Regex("""(?:північн(?:им|ій|ому|ого)\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)північ(?:ний|ним)?)""") to 0f,
        Regex("""(?:південн(?:им|ій|ому|ого)\s+(?:курсом|напрямк[а-яіїєґ]*)|(?:курс(?:ом)?\s+(?:на\s+)?|напрям(?:ок|ком|ку)?\s*[-:]*\s*)півден(?:ь|ний|ним))""") to 180f,
    )

    private val adjectiveCompassPatterns: List<Pair<Regex, Float>> = listOf(
        Regex("${LEFT_BOUND}західн(?:им|ому|ий)$RIGHT_BOUND") to 270f,
        Regex("${LEFT_BOUND}східн(?:им|ому|ий)$RIGHT_BOUND") to 90f,
        Regex("${LEFT_BOUND}північн(?:им|ому|ий)$RIGHT_BOUND") to 0f,
        Regex("${LEFT_BOUND}південн(?:им|ому|ий)$RIGHT_BOUND") to 180f,
    )

    // Prepositional "на захід/схід/північ/південь" — ignored when immediately followed by a place name
    // (e.g. "на північ Київщини" or "на північ від Києва" describes position, not heading).
    private val prepositionalCompassPatterns: List<Pair<Regex, Float>> = listOf(
        Regex("${LEFT_BOUND}на\\s+північний\\s+схід$RIGHT_BOUND") to 45f,
        Regex("${LEFT_BOUND}на\\s+північний\\s+захід$RIGHT_BOUND") to 315f,
        Regex("${LEFT_BOUND}на\\s+південний\\s+схід$RIGHT_BOUND") to 135f,
        Regex("${LEFT_BOUND}на\\s+південний\\s+захід$RIGHT_BOUND") to 225f,
        Regex("${LEFT_BOUND}на\\s+захід$RIGHT_BOUND") to 270f,
        Regex("${LEFT_BOUND}на\\s+схід$RIGHT_BOUND") to 90f,
        Regex("${LEFT_BOUND}на\\s+північ$RIGHT_BOUND") to 0f,
        Regex("${LEFT_BOUND}на\\s+південь$RIGHT_BOUND") to 180f,
    )

    private val followingPositionalCueRegex = Regex("""^\s+(?:від\s+|частин|район)""")

    fun findOrderedMatches(text: String): List<GeoPoint> =
        findOrderedGeoMatches(text).map { it.point }

    internal fun findOrderedGeoMatches(text: String): List<GeoMatch> {
        if (text.isBlank()) return emptyList()
        val normalized = normalizeForMatch(text)

        data class RawHit(val start: Int, val end: Int, val entry: GazetteerEntry)

        val rawHits = ArrayList<RawHit>()
        for (entry in entries) {
            for (m in entry.regex.findAll(normalized)) {
                rawHits.add(RawHit(m.range.first, m.range.last + 1, entry))
            }
        }
        if (rawHits.isEmpty()) return emptyList()

        // Sort by start position ascending, then longer spans first, then cities before oblasts on ties.
        rawHits.sortWith(
            compareBy<RawHit> { it.start }
                .thenByDescending { it.end - it.start }
                .thenByDescending { it.entry.point.isCity }
        )

        val accepted = ArrayList<RawHit>()
        var lastEnd = -1
        for (hit in rawHits) {
            if (hit.start >= lastEnd) {
                accepted.add(hit)
                lastEnd = hit.end
            }
        }

        val resolved = ArrayList<GeoMatch>(accepted.size)
        var prevEnd = 0
        for (hit in accepted) {
            val basePoint = hit.entry.point
            val shiftedPoint = applyPrefixCardinalOffset(
                normalized = normalized,
                windowStart = prevEnd,
                matchStart = hit.start,
                entry = hit.entry,
            )
            prevEnd = hit.end

            // Avoid consecutive duplicates of the exact same place (e.g. "Дніпра! Дніпро в укриття!")
            val prev = resolved.lastOrNull()
            if (prev != null && prev.point.nameUk == basePoint.nameUk) {
                if (shiftedPoint != basePoint && prev.point == basePoint) {
                    resolved[resolved.lastIndex] = GeoMatch(shiftedPoint, hit.start, hit.end)
                }
            } else {
                resolved.add(GeoMatch(shiftedPoint, hit.start, hit.end))
            }
        }

        return resolved
    }

    fun parseCompassBearing(text: String): Float? {
        if (text.isBlank()) return null
        val normalized = normalizeForMatch(text)

        // 1. Explicit course/direction phrases ("західним курсом", "курс на південь", "у північно-західному напрямку")
        for ((regex, deg) in explicitCoursePatterns) {
            if (regex.containsMatchIn(normalized)) return deg
        }

        // 2. Compound compass adjectives ("північно-західним", "південно-східним") — skip if used as oblast prefix
        val geoSpans = findRawPlaceSpans(normalized)
        for ((regex, deg) in compoundCompassPatterns) {
            for (m in regex.findAll(normalized)) {
                if (!isPositionalModifierBeforePlace(normalized, m.range.last + 1, geoSpans)) {
                    return deg
                }
            }
        }

        // 3. Simple compass adjectives ("західним", "східним", "північним", "південним")
        for ((regex, deg) in adjectiveCompassPatterns) {
            for (m in regex.findAll(normalized)) {
                if (!isPositionalModifierBeforePlace(normalized, m.range.last + 1, geoSpans)) {
                    return deg
                }
            }
        }

        // 4. Prepositional phrases ("на захід", "на схід", "на північ", "на південь")
        for ((regex, deg) in prepositionalCompassPatterns) {
            for (m in regex.findAll(normalized)) {
                if (!isPositionalModifierBeforePlace(normalized, m.range.last + 1, geoSpans)) {
                    return deg
                }
            }
        }

        return null
    }

    fun bearingBetween(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = (x2 - x1).toDouble()
        val dy = (y2 - y1).toDouble()
        if (dx == 0.0 && dy == 0.0) return 0f
        // Map Y increases downward (South), so North is -dy > 0 and East is dx > 0.
        val deg = (Math.toDegrees(atan2(dx, -dy)) + 360.0) % 360.0
        val f = deg.toFloat()
        return if (f >= 360f || f == -0.0f) 0f else f
    }

    internal fun normalizeForMatch(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(
                when (ch) {
                    '\u2019', '\u02BC', '`' -> '\''
                    '\u2013', '\u2014', '\u2011' -> '-'
                    else -> ch.lowercaseChar()
                }
            )
        }
        return sb.toString()
    }

    private fun applyPrefixCardinalOffset(
        normalized: String,
        windowStart: Int,
        matchStart: Int,
        entry: GazetteerEntry,
    ): GeoPoint {
        if (matchStart <= windowStart) return entry.point
        val lookbackStart = maxOf(windowStart, matchStart - 44)
        var slice = normalized.substring(lookbackStart, matchStart)
        // Stop at clause punctuation so a previous sentence cannot shift the next place.
        val punctIdx = slice.lastIndexOfAny(charArrayOf('.', ';', '!', '?', '\n'))
        if (punctIdx >= 0) {
            slice = slice.substring(punctIdx + 1)
        }
        if (slice.isBlank()) return entry.point

        // For cities, only shift if preceded by "від" (e.g. "на північ від Києва"),
        // whereas for oblasts accept both "на північ Київщини" and "південь Одещини".
        if (entry.point.isCity && !slice.contains("від")) {
            return entry.point
        }

        for ((regex, dir) in prefixCardinalRegexes) {
            if (regex.containsMatchIn(slice)) {
                val newX = (entry.point.mapX + dir.first * entry.offsetX)
                    .coerceIn(MAP_MARGIN, MAP_WIDTH - MAP_MARGIN)
                val newY = (entry.point.mapY + dir.second * entry.offsetY)
                    .coerceIn(MAP_MARGIN, MAP_HEIGHT - MAP_MARGIN)
                return entry.point.copy(mapX = newX, mapY = newY)
            }
        }
        return entry.point
    }

    private fun findRawPlaceSpans(normalized: String): List<IntRange> {
        val spans = ArrayList<IntRange>()
        for (entry in entries) {
            for (m in entry.regex.findAll(normalized)) {
                spans.add(m.range)
            }
        }
        return spans
    }

    private fun isPositionalModifierBeforePlace(
        normalized: String,
        endIndex: Int,
        placeSpans: List<IntRange>,
    ): Boolean {
        if (endIndex >= normalized.length) return false
        val tail = normalized.substring(endIndex, minOf(normalized.length, endIndex + 24))
        if (followingPositionalCueRegex.containsMatchIn(tail)) return true

        // Skip whitespace after the compass phrase and see if a gazetteer place starts immediately.
        var idx = endIndex
        while (idx < normalized.length && normalized[idx].isWhitespace()) idx++
        return placeSpans.any { span -> span.first == idx }
    }
}
