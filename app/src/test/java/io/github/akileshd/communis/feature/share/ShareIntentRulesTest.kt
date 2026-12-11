package io.github.akileshd.communis.feature.share

import io.github.akileshd.communis.feature.share.ShareIntentRules.Decision
import io.github.akileshd.communis.feature.share.ShareIntentRules.Rejection
import io.github.akileshd.communis.feature.share.ShareIntentRules.UriParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntentRulesTest {
    private val own = "io.github.akileshd.communis.debug"
    private val media = UriParts("content://media/external/images/media/42", "content", "media")

    private fun decide(
        action: String? = ShareIntentRules.ACTION_SEND,
        type: String? = "image/jpeg",
        stream: UriParts? = media,
        clip: List<UriParts> = emptyList(),
    ) = ShareIntentRules.decide(action, type, stream, clip, own)

    @Test fun acceptsAnImageFromAnotherAppsProvider() = assertEquals(Decision.Accept(media.raw), decide())

    @Test fun acceptsAnyImageSubtype() {
        assertEquals(Decision.Accept(media.raw), decide(type = "image/*"))
        assertEquals(Decision.Accept(media.raw), decide(type = "IMAGE/PNG"))
    }

    @Test fun rejectsOtherActions() {
        assertEquals(Decision.Reject(Rejection.WrongAction), decide(action = "android.intent.action.SEND_MULTIPLE"))
        assertEquals(Decision.Reject(Rejection.WrongAction), decide(action = "android.intent.action.VIEW"))
        assertEquals(Decision.Reject(Rejection.WrongAction), decide(action = null))
    }

    @Test fun rejectsNonImageTypes() {
        assertEquals(Decision.Reject(Rejection.UnsupportedType), decide(type = "text/plain"))
        assertEquals(Decision.Reject(Rejection.UnsupportedType), decide(type = "video/mp4"))
        assertEquals(Decision.Accept(media.raw, ShareKind.Audio), decide(type = "audio/mpeg"))
        assertEquals(Decision.Accept(media.raw, ShareKind.Audio), decide(type = "AUDIO/*"))
        assertEquals(Decision.Reject(Rejection.UnsupportedType), decide(type = "*/*"))
        assertEquals(Decision.Reject(Rejection.UnsupportedType), decide(type = null))
    }

    @Test fun rejectsAMissingExtra() = assertEquals(Decision.Reject(Rejection.NoImage), decide(stream = null))

    @Test fun fallsBackToClipData() {
        val clip = UriParts("content://com.android.chrome.FileProvider/images/x.jpg", "content", "com.android.chrome.FileProvider")
        assertEquals(Decision.Accept(clip.raw), decide(stream = null, clip = listOf(clip, media)))
    }

    @Test fun rejectsFileAndOtherSchemes() {
        assertEquals(Decision.Reject(Rejection.NotContentUri), decide(stream = UriParts("file:///sdcard/Download/x.jpg", "file", "")))
        assertEquals(Decision.Reject(Rejection.NotContentUri), decide(stream = UriParts("https://example.com/x.jpg", "https", "example.com")))
        assertEquals(Decision.Reject(Rejection.NotContentUri), decide(stream = UriParts("/data/data/x", null, null)))
        assertEquals(Decision.Reject(Rejection.NotContentUri), decide(stream = UriParts("content:///x", "content", null)))
    }

    @Test fun rejectsOurOwnAuthorities() {
        assertEquals(Decision.Reject(Rejection.OwnAuthority), decide(stream = UriParts("content://$own/x", "content", own)))
        assertEquals(
            Decision.Reject(Rejection.OwnAuthority),
            decide(stream = UriParts("content://$own.androidx-startup/x", "content", "$own.androidx-startup")),
        )
        assertEquals(Decision.Reject(Rejection.OwnAuthority), decide(stream = UriParts("content://0@$own/x", "content", "0@$own")))
        assertEquals(Decision.Reject(Rejection.OwnAuthority), decide(stream = UriParts("content://X", "CONTENT", own.uppercase())))
    }

    @Test fun userPrefixedAuthorityOfAnotherAppIsFine() =
        assertTrue(ShareIntentRules.acceptsUri(UriParts("content://10@media/x", "content", "10@media"), own))

    @Test fun aSimilarPackageNameIsNotOurs() =
        assertTrue(ShareIntentRules.acceptsUri(UriParts("content://x", "content", "${own}evil.provider"), own))

    @Test fun pasteUsesTheSameUriRules() {
        assertFalse(ShareIntentRules.acceptsUri(UriParts("file:///sdcard/x.png", "file", null), own))
        assertTrue(ShareIntentRules.acceptsUri(media, own))
    }
}
