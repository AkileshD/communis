package io.github.akileshd.communis.core.common

import java.util.UUID

/** Creates primary keys. UUID v4 strings so backup import/merge can't collide (DECISIONS.md #29). */
fun interface IdGenerator {
    fun newId(): String
}

class UuidIdGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
