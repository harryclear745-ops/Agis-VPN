package com.example.model

enum class CountryRegion(val label: String) {
    ALL("All"),
    AMERICAS("Americas"),
    EUROPE("Europe"),
    ASIA_PACIFIC("Asia-Pacific"),
    MIDDLE_EAST_AFRICA("MEA")
}

data class CountryNode(
    val code: String,
    val name: String,
    val city: String,
    val region: CountryRegion,
    val isAutoWarp: Boolean = false,
    val isRewardedPreferred: Boolean = false
) {
    val flagEmoji: String
        get() = if (isAutoWarp || code == "AUTO") "⚡" else CountryCatalog.flagForCountryCode(code)
}

object CountryCatalog {

    val AUTO_NODE = CountryNode(
        code = "AUTO",
        name = "Fastest Server (Auto)",
        city = "Cloudflare Anycast Edge",
        region = CountryRegion.ALL,
        isAutoWarp = true,
        isRewardedPreferred = false
    )

    val ALL_COUNTRIES: List<CountryNode> = listOf(
        AUTO_NODE,
        CountryNode("US", "United States", "New York / Ashburn", CountryRegion.AMERICAS),
        CountryNode("GB", "United Kingdom", "London", CountryRegion.EUROPE),
        CountryNode("DE", "Germany", "Frankfurt", CountryRegion.EUROPE),
        CountryNode("SG", "Singapore", "Singapore", CountryRegion.ASIA_PACIFIC),
        CountryNode("JP", "Japan", "Tokyo", CountryRegion.ASIA_PACIFIC),
        CountryNode("NL", "Netherlands", "Amsterdam", CountryRegion.EUROPE),
        CountryNode("CA", "Canada", "Toronto", CountryRegion.AMERICAS),
        CountryNode("FR", "France", "Paris", CountryRegion.EUROPE),
        CountryNode("AU", "Australia", "Sydney", CountryRegion.ASIA_PACIFIC),
        CountryNode("IN", "India", "Mumbai", CountryRegion.ASIA_PACIFIC),
        CountryNode("KR", "South Korea", "Seoul", CountryRegion.ASIA_PACIFIC, isRewardedPreferred = true),
        CountryNode("CH", "Switzerland", "Zurich", CountryRegion.EUROPE, isRewardedPreferred = true),
        CountryNode("SE", "Sweden", "Stockholm", CountryRegion.EUROPE),
        CountryNode("BR", "Brazil", "São Paulo", CountryRegion.AMERICAS),
        CountryNode("AE", "United Arab Emirates", "Dubai", CountryRegion.MIDDLE_EAST_AFRICA, isRewardedPreferred = true),
        CountryNode("TR", "Turkey", "Istanbul", CountryRegion.EUROPE),
        CountryNode("ES", "Spain", "Madrid", CountryRegion.EUROPE),
        CountryNode("IT", "Italy", "Milan", CountryRegion.EUROPE),
        CountryNode("PL", "Poland", "Warsaw", CountryRegion.EUROPE),
        CountryNode("HK", "Hong Kong", "Hong Kong", CountryRegion.ASIA_PACIFIC, isRewardedPreferred = true),
        CountryNode("IE", "Ireland", "Dublin", CountryRegion.EUROPE),
        CountryNode("NO", "Norway", "Oslo", CountryRegion.EUROPE),
        CountryNode("FI", "Finland", "Helsinki", CountryRegion.EUROPE),
        CountryNode("ID", "Indonesia", "Jakarta", CountryRegion.ASIA_PACIFIC),
        CountryNode("TH", "Thailand", "Bangkok", CountryRegion.ASIA_PACIFIC),
        CountryNode("MY", "Malaysia", "Kuala Lumpur", CountryRegion.ASIA_PACIFIC),
        CountryNode("VN", "Vietnam", "Ho Chi Minh City", CountryRegion.ASIA_PACIFIC),
        CountryNode("PK", "Pakistan", "Karachi / Lahore", CountryRegion.ASIA_PACIFIC),
        CountryNode("ZA", "South Africa", "Johannesburg", CountryRegion.MIDDLE_EAST_AFRICA),
        CountryNode("IL", "Israel", "Tel Aviv", CountryRegion.MIDDLE_EAST_AFRICA),
        CountryNode("MX", "Mexico", "Mexico City", CountryRegion.AMERICAS),
        CountryNode("AR", "Argentina", "Buenos Aires", CountryRegion.AMERICAS),
        CountryNode("UA", "Ukraine", "Kyiv", CountryRegion.EUROPE),
        CountryNode("RU", "Russia", "Moscow", CountryRegion.EUROPE)
    )

    fun findByCode(code: String?): CountryNode {
        if (code.isNullOrBlank()) return AUTO_NODE
        return ALL_COUNTRIES.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: AUTO_NODE
    }

    fun flagForCountryCode(countryCode: String?): String {
        val code = countryCode?.trim()?.uppercase().orEmpty()
        if (code == "AUTO") return "⚡"
        if (code.length != 2 || !code[0].isLetter() || !code[1].isLetter()) return "🌐"
        val first = Character.codePointAt(code, 0) - 'A'.code + 0x1F1E6
        val second = Character.codePointAt(code, 1) - 'A'.code + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    fun inferCountryFromText(text: String): CountryNode? {
        val lower = text.lowercase()
        val explicitKeywords = mapOf(
            "united states" to "US",
            "usa" to "US",
            "new york" to "US",
            "ashburn" to "US",
            "los angeles" to "US",
            "dallas" to "US",
            "chicago" to "US",
            "united kingdom" to "GB",
            "uk" to "GB",
            "london" to "GB",
            "germany" to "DE",
            "frankfurt" to "DE",
            "berlin" to "DE",
            "singapore" to "SG",
            "japan" to "JP",
            "tokyo" to "JP",
            "netherlands" to "NL",
            "amsterdam" to "NL",
            "canada" to "CA",
            "toronto" to "CA",
            "france" to "FR",
            "paris" to "FR",
            "australia" to "AU",
            "sydney" to "AU",
            "india" to "IN",
            "mumbai" to "IN",
            "korea" to "KR",
            "seoul" to "KR",
            "switzerland" to "CH",
            "zurich" to "CH",
            "sweden" to "SE",
            "stockholm" to "SE",
            "brazil" to "BR",
            "paulo" to "BR",
            "dubai" to "AE",
            "uae" to "AE",
            "emirates" to "AE",
            "turkey" to "TR",
            "istanbul" to "TR",
            "spain" to "ES",
            "madrid" to "ES",
            "italy" to "IT",
            "milan" to "IT",
            "poland" to "PL",
            "warsaw" to "PL",
            "hong kong" to "HK",
            "ireland" to "IE",
            "dublin" to "IE",
            "norway" to "NO",
            "oslo" to "NO",
            "finland" to "FI",
            "helsinki" to "FI",
            "indonesia" to "ID",
            "jakarta" to "ID",
            "thailand" to "TH",
            "bangkok" to "TH",
            "malaysia" to "MY",
            "vietnam" to "VN",
            "pakistan" to "PK",
            "karachi" to "PK",
            "lahore" to "PK",
            "south africa" to "ZA",
            "israel" to "IL",
            "mexico" to "MX",
            "argentina" to "AR",
            "ukraine" to "UA",
            "russia" to "RU"
        )
        for ((keyword, code) in explicitKeywords) {
            if (lower.contains(keyword)) return findByCode(code)
        }
        val tokens = lower.split(Regex("[^a-z0-9]+")).filter { it.length == 2 }
        for (token in tokens) {
            val match = ALL_COUNTRIES.firstOrNull { !it.isAutoWarp && it.code.equals(token, ignoreCase = true) }
            if (match != null) return match
        }
        return null
    }
}
