package io.github.akileshd.communis.feature.share

import java.util.Locale

/**
 * What the exported share activity accepts (ARCHITECTURE.md → Share target, DECISIONS.md #108,
 * #110, #124). Pure, so every rule is unit-tested: one image or one audio file, `ACTION_SEND`, an
 * `image/` or `audio/` type, and a `content://` URI that some other app owns. Never a file path,
 * never our own provider. The type only picks the route; the bytes are checked on import.
 */
object ShareIntentRules {
    const val ACTION_SEND = "android.intent.action.SEND"
    private const val CONTENT = "content"

    /** A URI's parts, so this file needs no Android classes. */
    data class UriParts(val raw: String, val scheme: String?, val authority: String?)

    enum class Rejection { WrongAction, UnsupportedType, NoImage, NotContentUri, OwnAuthority }

    sealed interface Decision {
        data class Accept(val uri: String, val kind: ShareKind = ShareKind.Image) : Decision
        data class Reject(val why: Rejection) : Decision
    }

    /**
     * [stream] is `EXTRA_STREAM`; [clipItems] the URIs in the intent's ClipData, used only when
     * there is no stream. Only the first image is taken.
     */
    fun decide(action: String?, type: String?, stream: UriParts?, clipItems: List<UriParts>, ownPackage: String): Decision {
        if (action != ACTION_SEND) return Decision.Reject(Rejection.WrongAction)
        val kind = when {
            isImageType(type) -> ShareKind.Image
            isAudioType(type) -> ShareKind.Audio
            else -> return Decision.Reject(Rejection.UnsupportedType)
        }
        val uri = stream ?: clipItems.firstOrNull() ?: return Decision.Reject(Rejection.NoImage)
        return check(uri, ownPackage)?.let { Decision.Reject(it) } ?: Decision.Accept(uri.raw, kind)
    }

    /** Also used for pasted and keyboard-inserted images. */
    fun acceptsUri(uri: UriParts, ownPackage: String): Boolean = check(uri, ownPackage) == null

    fun isImageType(type: String?): Boolean = type?.lowercase(Locale.ROOT)?.startsWith("image/") == true

    fun isAudioType(type: String?): Boolean = type?.lowercase(Locale.ROOT)?.startsWith("audio/") == true

    private fun check(uri: UriParts, ownPackage: String): Rejection? {
        if (!CONTENT.equals(uri.scheme, ignoreCase = true)) return Rejection.NotContentUri
        // "10@media" style authorities carry a user id; compare the host part.
        val host = uri.authority?.substringAfterLast('@')?.lowercase(Locale.ROOT)
        if (host.isNullOrEmpty()) return Rejection.NotContentUri
        val own = ownPackage.lowercase(Locale.ROOT)
        if (host == own || host.startsWith("$own.")) return Rejection.OwnAuthority
        return null
    }
}

/** What a share holds (#124): decides where the app sends it. */
enum class ShareKind { Image, Audio }
