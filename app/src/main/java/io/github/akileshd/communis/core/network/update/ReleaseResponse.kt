package io.github.akileshd.communis.core.network.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The three fields read from GitHub's "latest release" answer; everything else in it is ignored (DECISIONS.md #206). */
@Serializable
internal data class ReleaseResponse(
    @SerialName("tag_name") val tagName: String,
    val draft: Boolean,
    val prerelease: Boolean,
)

/** Why a check found no usable version. Never shown in detail; only Check now says it couldn't reach GitHub. */
enum class UpdateFailure { Refused, Network, Http, TooLarge, Malformed, NotARelease }

sealed interface UpdateCheckResult {
    data class Latest(val version: ReleaseVersion) : UpdateCheckResult

    data class Failed(val reason: UpdateFailure) : UpdateCheckResult
}

/** Parses the response body: hostile input from the network, so every way it can be wrong is a quiet failure. */
internal object ReleaseParser {
    /**
     * `ignoreUnknownKeys = true` here only (#206): GitHub's answer has dozens of fields and gains more; backups
     * stay strict (#192). The three fields read are required and must have the right types.
     */
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        coerceInputValues = false
        explicitNulls = true
    }

    fun parse(body: String): UpdateCheckResult = try {
        val release = json.decodeFromString(ReleaseResponse.serializer(), body)
        val version = ReleaseVersion.parseTag(release.tagName)
        when {
            release.draft || release.prerelease -> UpdateCheckResult.Failed(UpdateFailure.NotARelease)
            version == null -> UpdateCheckResult.Failed(UpdateFailure.Malformed)
            else -> UpdateCheckResult.Latest(version)
        }
    } catch (e: SerializationException) {
        UpdateCheckResult.Failed(UpdateFailure.Malformed)
    } catch (e: IllegalArgumentException) {
        UpdateCheckResult.Failed(UpdateFailure.Malformed)
    }
}
