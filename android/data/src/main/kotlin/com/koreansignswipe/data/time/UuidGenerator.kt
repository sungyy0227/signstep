package com.koreansignswipe.data.time

import com.koreansignswipe.domain.port.IdGenerator
import java.util.UUID

/** Random (version 4) UUIDs for command and session ids. */
class UuidGenerator : IdGenerator {
    override fun next(): String = UUID.randomUUID().toString()
}
