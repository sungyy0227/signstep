package com.koreansignswipe.data.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UuidGeneratorTest {
    @Test fun idsAreUniqueRandomUuids() {
        val generator = UuidGenerator()
        val ids = List(1_000) { generator.next() }
        assertEquals(1_000, ids.toSet().size)
        val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
        assertTrue(ids.first(), ids.all(uuid::matches))
    }
}
