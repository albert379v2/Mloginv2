package com.albert379v2.mlogin.ui.components

import java.util.Locale

data class CityLocationOption(
    val id: String,
    val city: String,
    val country: String,
    val countryCode: String,
    val region: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String
) {
    val displayLabel: String get() = "$city, $country"
    val shortLabel: String get() = "$city, $countryCode"
}

/**
 * Curated offline catalog of major world cities for the Geolocation "Ubicación"
 * picker sheet. Coordinates are city centers; timezone IDs match IANA names so
 * selecting a city can also hint or align context without any network request.
 */
object CityLocationCatalog {

    val all: List<CityLocationOption> = listOf(
        // North America
        CityLocationOption("us_nyc", "New York", "United States", "US", "North America", 40.7128, -74.0060, "America/New_York"),
        CityLocationOption("us_lax", "Los Angeles", "United States", "US", "North America", 34.0522, -118.2437, "America/Los_Angeles"),
        CityLocationOption("us_chi", "Chicago", "United States", "US", "North America", 41.8781, -87.6298, "America/Chicago"),
        CityLocationOption("us_mia", "Miami", "United States", "US", "North America", 25.7617, -80.1918, "America/New_York"),
        CityLocationOption("us_dal", "Dallas", "United States", "US", "North America", 32.7767, -96.7970, "America/Chicago"),
        CityLocationOption("us_hou", "Houston", "United States", "US", "North America", 29.7604, -95.3698, "America/Chicago"),
        CityLocationOption("us_phx", "Phoenix", "United States", "US", "North America", 33.4484, -112.0740, "America/Phoenix"),
        CityLocationOption("us_sfo", "San Francisco", "United States", "US", "North America", 37.7749, -122.4194, "America/Los_Angeles"),
        CityLocationOption("us_sea", "Seattle", "United States", "US", "North America", 47.6062, -122.3321, "America/Los_Angeles"),
        CityLocationOption("us_atl", "Atlanta", "United States", "US", "North America", 33.7490, -84.3880, "America/New_York"),
        CityLocationOption("us_den", "Denver", "United States", "US", "North America", 39.7392, -104.9903, "America/Denver"),
        CityLocationOption("us_bos", "Boston", "United States", "US", "North America", 42.3601, -71.0589, "America/New_York"),
        CityLocationOption("us_las", "Las Vegas", "United States", "US", "North America", 36.1699, -115.1398, "America/Los_Angeles"),
        CityLocationOption("ca_tor", "Toronto", "Canada", "CA", "North America", 43.6532, -79.3832, "America/Toronto"),
        CityLocationOption("ca_van", "Vancouver", "Canada", "CA", "North America", 49.2827, -123.1207, "America/Vancouver"),
        CityLocationOption("ca_mtl", "Montreal", "Canada", "CA", "North America", 45.5017, -73.5673, "America/Toronto"),
        CityLocationOption("mx_cdmx", "Ciudad de México", "Mexico", "MX", "North America", 19.4326, -99.1332, "America/Mexico_City"),
        CityLocationOption("mx_gdl", "Guadalajara", "Mexico", "MX", "North America", 20.6597, -103.3496, "America/Mexico_City"),
        CityLocationOption("mx_mty", "Monterrey", "Mexico", "MX", "North America", 25.6866, -100.3161, "America/Monterrey"),
        CityLocationOption("mx_cun", "Cancún", "Mexico", "MX", "North America", 21.1619, -86.8515, "America/Cancun"),
        CityLocationOption("mx_tij", "Tijuana", "Mexico", "MX", "North America", 32.5149, -117.0382, "America/Tijuana"),

        // Latin America & Caribbean
        CityLocationOption("co_bog", "Bogotá", "Colombia", "CO", "Latin America", 4.7110, -74.0721, "America/Bogota"),
        CityLocationOption("co_med", "Medellín", "Colombia", "CO", "Latin America", 6.2442, -75.5812, "America/Bogota"),
        CityLocationOption("ar_bue", "Buenos Aires", "Argentina", "AR", "Latin America", -34.6037, -58.3816, "America/Argentina/Buenos_Aires"),
        CityLocationOption("ar_cor", "Córdoba", "Argentina", "AR", "Latin America", -31.4201, -64.1888, "America/Argentina/Cordoba"),
        CityLocationOption("br_sao", "São Paulo", "Brazil", "BR", "Latin America", -23.5505, -46.6333, "America/Sao_Paulo"),
        CityLocationOption("br_rio", "Rio de Janeiro", "Brazil", "BR", "Latin America", -22.9068, -43.1729, "America/Sao_Paulo"),
        CityLocationOption("cl_scl", "Santiago", "Chile", "CL", "Latin America", -33.4489, -70.6693, "America/Santiago"),
        CityLocationOption("pe_lim", "Lima", "Peru", "PE", "Latin America", -12.0464, -77.0428, "America/Lima"),
        CityLocationOption("ec_uio", "Quito", "Ecuador", "EC", "Latin America", -0.1807, -78.4678, "America/Guayaquil"),
        CityLocationOption("pa_pty", "Ciudad de Panamá", "Panama", "PA", "Latin America", 8.9824, -79.5199, "America/Panama"),
        CityLocationOption("cr_sjo", "San José", "Costa Rica", "CR", "Latin America", 9.9281, -84.0907, "America/Costa_Rica"),
        CityLocationOption("do_sdq", "Santo Domingo", "Dominican Republic", "DO", "Latin America", 18.4861, -69.9312, "America/Santo_Domingo"),
        CityLocationOption("uy_mvd", "Montevideo", "Uruguay", "UY", "Latin America", -34.9011, -56.1645, "America/Montevideo"),

        // Europe
        CityLocationOption("es_mad", "Madrid", "Spain", "ES", "Europe", 40.4168, -3.7038, "Europe/Madrid"),
        CityLocationOption("es_bcn", "Barcelona", "Spain", "ES", "Europe", 41.3874, 2.1686, "Europe/Madrid"),
        CityLocationOption("es_vlc", "Valencia", "Spain", "ES", "Europe", 39.4699, -0.3763, "Europe/Madrid"),
        CityLocationOption("pt_lis", "Lisboa", "Portugal", "PT", "Europe", 38.7223, -9.1393, "Europe/Lisbon"),
        CityLocationOption("gb_lon", "London", "United Kingdom", "GB", "Europe", 51.5072, -0.1276, "Europe/London"),
        CityLocationOption("gb_man", "Manchester", "United Kingdom", "GB", "Europe", 53.4808, -2.2426, "Europe/London"),
        CityLocationOption("ie_dub", "Dublin", "Ireland", "IE", "Europe", 53.3498, -6.2603, "Europe/Dublin"),
        CityLocationOption("fr_par", "Paris", "France", "FR", "Europe", 48.8566, 2.3522, "Europe/Paris"),
        CityLocationOption("fr_mrs", "Marseille", "France", "FR", "Europe", 43.2965, 5.3698, "Europe/Paris"),
        CityLocationOption("de_ber", "Berlin", "Germany", "DE", "Europe", 52.5200, 13.4050, "Europe/Berlin"),
        CityLocationOption("de_fra", "Frankfurt", "Germany", "DE", "Europe", 50.1109, 8.6821, "Europe/Berlin"),
        CityLocationOption("de_muc", "Munich", "Germany", "DE", "Europe", 48.1351, 11.5820, "Europe/Berlin"),
        CityLocationOption("nl_ams", "Amsterdam", "Netherlands", "NL", "Europe", 52.3676, 4.9041, "Europe/Amsterdam"),
        CityLocationOption("be_bru", "Brussels", "Belgium", "BE", "Europe", 50.8503, 4.3517, "Europe/Brussels"),
        CityLocationOption("ch_zrh", "Zurich", "Switzerland", "CH", "Europe", 47.3769, 8.5417, "Europe/Zurich"),
        CityLocationOption("at_vie", "Vienna", "Austria", "AT", "Europe", 48.2082, 16.3738, "Europe/Vienna"),
        CityLocationOption("it_rom", "Roma", "Italy", "IT", "Europe", 41.9028, 12.4964, "Europe/Rome"),
        CityLocationOption("it_mil", "Milano", "Italy", "IT", "Europe", 45.4642, 9.1900, "Europe/Rome"),
        CityLocationOption("pl_waw", "Warsaw", "Poland", "PL", "Europe", 52.2297, 21.0122, "Europe/Warsaw"),
        CityLocationOption("cz_prg", "Prague", "Czech Republic", "CZ", "Europe", 50.0755, 14.4378, "Europe/Prague"),
        CityLocationOption("ro_buh", "Bucharest", "Romania", "RO", "Europe", 44.4268, 26.1025, "Europe/Bucharest"),
        CityLocationOption("se_sto", "Stockholm", "Sweden", "SE", "Europe", 59.3293, 18.0686, "Europe/Stockholm"),
        CityLocationOption("no_osl", "Oslo", "Norway", "NO", "Europe", 59.9139, 10.7522, "Europe/Oslo"),
        CityLocationOption("dk_cph", "Copenhagen", "Denmark", "DK", "Europe", 55.6761, 12.5683, "Europe/Copenhagen"),
        CityLocationOption("fi_hel", "Helsinki", "Finland", "FI", "Europe", 60.1699, 24.9384, "Europe/Helsinki"),
        CityLocationOption("ua_iev", "Kyiv", "Ukraine", "UA", "Europe", 50.4501, 30.5234, "Europe/Kyiv"),
        CityLocationOption("ru_mow", "Moscow", "Russia", "RU", "Europe", 55.7558, 37.6173, "Europe/Moscow"),
        CityLocationOption("tr_ist", "Istanbul", "Turkey", "TR", "Europe", 41.0082, 28.9784, "Europe/Istanbul"),

        // Middle East & Africa
        CityLocationOption("ae_dxb", "Dubai", "United Arab Emirates", "AE", "Middle East", 25.2048, 55.2708, "Asia/Dubai"),
        CityLocationOption("sa_ruh", "Riyadh", "Saudi Arabia", "SA", "Middle East", 24.7136, 46.6753, "Asia/Riyadh"),
        CityLocationOption("il_tlv", "Tel Aviv", "Israel", "IL", "Middle East", 32.0853, 34.7818, "Asia/Jerusalem"),
        CityLocationOption("eg_cai", "Cairo", "Egypt", "EG", "Africa", 30.0444, 31.2357, "Africa/Cairo"),
        CityLocationOption("za_jnb", "Johannesburg", "South Africa", "ZA", "Africa", -26.2041, 28.0473, "Africa/Johannesburg"),
        CityLocationOption("ng_los", "Lagos", "Nigeria", "NG", "Africa", 6.5244, 3.3792, "Africa/Lagos"),

        // Asia & Oceania
        CityLocationOption("in_bom", "Mumbai", "India", "IN", "Asia", 19.0760, 72.8777, "Asia/Kolkata"),
        CityLocationOption("in_del", "New Delhi", "India", "IN", "Asia", 28.6139, 77.2090, "Asia/Kolkata"),
        CityLocationOption("sg_sin", "Singapore", "Singapore", "SG", "Asia", 1.3521, 103.8198, "Asia/Singapore"),
        CityLocationOption("hk_hkg", "Hong Kong", "Hong Kong", "HK", "Asia", 22.3193, 114.1694, "Asia/Hong_Kong"),
        CityLocationOption("tw_tpe", "Taipei", "Taiwan", "TW", "Asia", 25.0330, 121.5654, "Asia/Taipei"),
        CityLocationOption("cn_sha", "Shanghai", "China", "CN", "Asia", 31.2304, 121.4737, "Asia/Shanghai"),
        CityLocationOption("jp_tyo", "Tokyo", "Japan", "JP", "Asia", 35.6762, 139.6503, "Asia/Tokyo"),
        CityLocationOption("jp_osa", "Osaka", "Japan", "JP", "Asia", 34.6937, 135.5023, "Asia/Tokyo"),
        CityLocationOption("kr_sel", "Seoul", "South Korea", "KR", "Asia", 37.5665, 126.9780, "Asia/Seoul"),
        CityLocationOption("th_bkk", "Bangkok", "Thailand", "TH", "Asia", 13.7563, 100.5018, "Asia/Bangkok"),
        CityLocationOption("id_jkt", "Jakarta", "Indonesia", "ID", "Asia", -6.2088, 106.8456, "Asia/Jakarta"),
        CityLocationOption("ph_mnl", "Manila", "Philippines", "PH", "Asia", 14.5995, 120.9842, "Asia/Manila"),
        CityLocationOption("au_syd", "Sydney", "Australia", "AU", "Oceania", -33.8688, 151.2093, "Australia/Sydney"),
        CityLocationOption("au_mel", "Melbourne", "Australia", "AU", "Oceania", -37.8136, 144.9631, "Australia/Melbourne"),
        CityLocationOption("nz_akl", "Auckland", "New Zealand", "NZ", "Oceania", -36.8485, 174.7633, "Pacific/Auckland")
    )

    fun filter(rawQuery: String, source: List<CityLocationOption> = all): List<CityLocationOption> {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return source
        val matchTimezone = q.contains('/')
        return source.filter { option ->
            option.city.lowercase(Locale.ROOT).contains(q) ||
                option.country.lowercase(Locale.ROOT).contains(q) ||
                option.countryCode.lowercase(Locale.ROOT).contains(q) ||
                option.region.lowercase(Locale.ROOT).contains(q) ||
                (matchTimezone && option.timezoneId.lowercase(Locale.ROOT).contains(q))
        }
    }
}
