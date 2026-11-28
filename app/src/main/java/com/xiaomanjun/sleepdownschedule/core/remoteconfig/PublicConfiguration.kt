package com.xiaomanjun.sleepdownschedule.core.remoteconfig

import java.net.URI
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class PublicSwitches(
    val forceUpdates: Boolean = true,
    val iconAnimations: Boolean = true,
    val liveActivities: Boolean = true,
    val ai: Boolean = true,
    val fireworks: Boolean = true,
    val presence: Boolean = true
)

@Serializable
internal data class AccentRecommendation(val name: String, val rgb: String)

@Serializable
internal data class SupporterBadge(val code: String, val title: String)

@Serializable
internal data class PublicConfiguration(
    val schemaVersion: Int = 1,
    val switches: PublicSwitches = PublicSwitches(),
    val notices: List<RemoteNotice> = emptyList(),
    val recommendedAccent: String? = null,
    val accents: List<AccentRecommendation> = emptyList(),
    val donations: RemoteDonationSection = RemoteDonationSection(),
    val supporterBadges: List<SupporterBadge> = emptyList(),
    val presenceBaseUrl: String? = null
)

internal val publicConfigJson = Json
internal val rgbPattern = Regex("#[0-9A-Fa-f]{6}")

internal fun decodePublicConfiguration(body: String): PublicConfiguration {
    val config = publicConfigJson.decodeFromString<PublicConfiguration>(body)
    require(config.schemaVersion == 1)
    require(config.accents.size <= 12 && config.accents.all { it.name.isNotBlank() && it.name.length <= 24 && rgbPattern.matches(it.rgb) })
    require(config.recommendedAccent == null || rgbPattern.matches(config.recommendedAccent))
    require(config.notices.size <= 20 && config.notices.map { it.id }.distinct().size == config.notices.size)
    require(config.notices.all {
        it.id > 0 && it.title.length in 1..80 && it.content.length in 1..3000 &&
            it.displayMode in setOf("dialog", "banner") && it.startAt >= 0 &&
            (it.endAt == null || it.endAt > it.startAt) &&
            (it.minVersionCode ?: 0) in 0..(it.maxVersionCode ?: Long.MAX_VALUE)
    })
    require(config.donations.title.length <= 80 && config.donations.message.length <= 1000)
    require(config.donations.entries.size <= 200 && config.donations.entries.all {
        it.id > 0 && it.supporterId.length in 1..32 && it.amountCents in 1..100_000_000 && it.currency == "CNY"
    })
    require(config.donations.entries.map { it.id }.distinct().size == config.donations.entries.size)
    require(config.supporterBadges.size <= 100 && config.supporterBadges.all {
        it.code.matches(Regex("[A-Za-z0-9_-]{8,64}")) && it.title.length in 1..24
    } && config.supporterBadges.map { it.code }.distinct().size == config.supporterBadges.size)
    require(config.presenceBaseUrl.isNullOrEmpty() || isPresenceOrigin(config.presenceBaseUrl))
    return config
}

internal fun isPresenceOrigin(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
        uri.port in listOf(-1, 443) && uri.rawQuery == null && uri.rawFragment == null &&
        uri.rawPath in listOf("", "/")
}.getOrDefault(false)

internal data class DonationTotal(val supporter: String, val amountCents: Long)

internal fun RemoteDonationSection.podium(): List<DonationTotal> =
    if (!published) emptyList() else entries.filter { it.enabled }
        .groupBy(RemoteDonationEntry::supporterId)
        .map { (name, donations) -> DonationTotal(name, donations.sumOf { it.amountCents }) }
        .sortedWith(compareByDescending<DonationTotal> { it.amountCents }.thenBy { it.supporter })
        .take(3)
