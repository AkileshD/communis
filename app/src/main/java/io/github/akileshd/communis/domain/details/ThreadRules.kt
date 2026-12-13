package io.github.akileshd.communis.domain.details

/**
 * Threads (DECISIONS.md #167): entries sharing a thread id are one thread. Pure: each function
 * takes the current thread ids of the entries involved (every member of the threads concerned,
 * plus the entries named) and returns only the ids that change (null = cleared). The repository
 * applies the result in one transaction.
 */
object ThreadRules {
    sealed interface LinkResult {
        /** Entry id → its new thread id; empty when the two are already together. */
        data class Changes(val threadIds: Map<String, String>) : LinkResult

        /** An entry can't be linked to itself. */
        data object SelfLink : LinkResult
    }

    /**
     * Links [entry] to [target]: both, and everyone in their threads, end in one thread: the
     * target's, else the entry's, else a new one from [newThreadId] (two threads merge).
     */
    fun link(current: Map<String, String?>, entry: String, target: String, newThreadId: () -> String): LinkResult {
        if (entry == target) return LinkResult.SelfLink
        val mine = current[entry]
        val theirs = current[target]
        if (mine != null && mine == theirs) return LinkResult.Changes(emptyMap())
        val thread = theirs ?: mine ?: newThreadId()
        val members = current.filter { (id, t) -> id == entry || id == target || (t != null && (t == mine || t == theirs)) }.keys + setOf(entry, target)
        return LinkResult.Changes(members.filter { current[it] != thread }.associateWith { thread })
    }

    /** Takes [entry] out of its thread; a thread left with one entry is cleared. Entry id → null. */
    fun unlink(current: Map<String, String?>, entry: String): Map<String, String?> {
        val thread = current[entry] ?: return emptyMap()
        return mapOf<String, String?>(entry to null) + leftAlone(current, entry, thread)
    }

    /** [entry] is being deleted: the thread shrinks like [unlink], but the entry itself isn't updated. */
    fun remove(current: Map<String, String?>, entry: String): Map<String, String?> {
        val thread = current[entry] ?: return emptyMap()
        return leftAlone(current, entry, thread)
    }

    private fun leftAlone(current: Map<String, String?>, leaving: String, thread: String): Map<String, String?> {
        val rest = current.filter { (id, t) -> id != leaving && t == thread }.keys
        return if (rest.size == 1) mapOf(rest.first() to null) else emptyMap()
    }
}
