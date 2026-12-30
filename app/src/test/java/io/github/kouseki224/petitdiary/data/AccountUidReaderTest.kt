package io.github.kouseki224.petitdiary.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AccountUidReaderTest {
    @Test
    fun uidRoiIsBottomRight() {
        val roi = AccountUidReader.uidRoi(1280, 720)
        assertEquals(1040, roi[0])
        assertEquals(680, roi[1])
        assertEquals(240, roi[2])
        assertEquals(40, roi[3])
    }

    @Test
    fun strictNineDigitUidParsing() {
        assertEquals("123456789", AccountUidReader.parseUid(listOf("UID:123456789" to 0.95f)))
        assertEquals("123456789", AccountUidReader.parseUid(listOf("ID：" to 0.9f, "123456789" to 0.9f)))
        assertEquals("123456789", AccountUidReader.parseUid(listOf("1D:123456789" to 0.9f)))
        assertNull(AccountUidReader.parseUid(listOf("UID:12345678" to 0.99f)))
        assertNull(AccountUidReader.parseUid(listOf("UID:1234567890" to 0.99f)))
        assertNull(AccountUidReader.parseUid(listOf("UID:123456789" to 0.40f)))
        assertNull(AccountUidReader.parseUid(listOf("UID:12A456789" to 0.99f)))
    }

    @Test
    fun truncatedUidRepairsOnlyAgainstUniqueKnownUid() {
        val known = setOf("123456789", "987654321")
        assertEquals("123456789", AccountUidReader.parseUid(listOf("UID:12345678" to 0.95f), known))
        assertEquals("123456789", AccountUidReader.parseUid(listOf("UID:" to 0.9f, "123456" to 0.9f), known))
        assertNull(AccountUidReader.parseUid(listOf("UID:12345" to 0.95f), known))
        assertNull(AccountUidReader.parseUid(listOf("UID:1234567890" to 0.99f), known))
        // 多个已知 UID 同前缀时无法唯一修复，拒绝绑定
        assertNull(AccountUidReader.parseUid(listOf("UID:1234567" to 0.95f), setOf("123456701", "123456702")))
    }

    @Test
    fun saltedHashIsStableAndSanitized() {
        val salt = "a".repeat(64)
        val hash = AccountUidReader.hashUid("123456789", salt)
        assertTrue(Regex("^acct_[0-9a-f]{16}$").matches(hash))
        assertEquals(hash, AccountUidReader.hashUid("123456789", salt))
        assertEquals("unrecognized", AccountUidReader.hashUid("12345678", salt))
        assertEquals("default", AccountUidReader.sanitizeAccountHash("123456789"))
        assertEquals(hash, AccountUidReader.sanitizeAccountHash(hash))
        assertFalse(AccountUidReader.isValidUid("1234567890"))
        assertTrue(AccountUidReader.isValidUid("123456789"))
    }
}
