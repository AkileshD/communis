package io.github.akileshd.communis.feature.voice.domain

/** Clock text for voice notes: "0:42", "4:59", "1:02:03". Pure. */
object VoiceTime {
    fun format(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** Whole minutes and seconds, for TalkBack ("2 minutes 14 seconds"). */
    fun minutesSeconds(ms: Long): Pair<Int, Int> {
        val total = (ms.coerceAtLeast(0) / 1000).toInt()
        return total / 60 to total % 60
    }
}
