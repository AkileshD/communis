package io.github.akileshd.communis.feature.share

import java.util.Locale

/**
 * What the exported share activity accepts (ARCHITECTURE.md → Share target, DECISIONS.md #108,
 * #110). Pure, so every rule is unit-tested: one image, `ACTION_SEND`, an `image/` type, and a
 * `content://` URI that some other app owns. Never a file path, never our own provider.
 */
object ShareIntentRules {
    const val ACTION_SEND = "android.intent.action.SEND"
    private const val CONTENT = "content"

    /** A URI's parts, so this file needs no Android classes. */
    data class UriParts(val raw: String, val scheme: String?, val authority: String?)

    enum class Rejection { WrongAction, NotAnImage, NoImage, NotContentUri, OwnAuthority }

    sealed interface Decision {
        data class Accept(val uri: String) : Decision
        data class Reject(val why: Rejection) : Decision
    }

    /**
     * [stream] is `EXTRA_STREAM`; [clipItems] the URIs in the intent's ClipData, used only when
     * there is no stream. Only the first image is taken.
     */
    fun decide(action: String?, type: String?, stream: UriParts?, clipItems: List<UriParts>, ownPackage: String): Decision {
        if (action != ACTION_SEND) return Decision.Reject(Rejection.WrongAction)
        if (!isImageType(type)) return Decision.Reject(Rejection.NotAnImage)
        val uri = stream ?: clipItems.firstOrNull() ?: return Decision.Reject(Rejection.NoImage)
        return check(uri, ownPackage)?.let { Decision.Reject(it) } ?: Decision.Accept(uri.raw)
    }

    /** Also used for pasted and keyboard-inserted images. */
    fun acceptsUri(uri: UriParts, ownPackage: String): Boolean = check(uri, ownPackage) == null

    fun isImageType(type: String?): Boolean = type?.lowercase(Locale.ROOT)?.startsWith("image/") == true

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
