package io.github.kouseki224.petitdiary.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ImportOwnerRelationTest {
    @Test
    fun ownerRelationClassifiesSourceAndTarget() {
        assertEquals(ImportOwnerRelation.UNSPECIFIED, importOwnerRelation("", "123456789"))
        assertEquals(ImportOwnerRelation.UNSPECIFIED, importOwnerRelation("12345678", "123456789"))
        assertEquals(ImportOwnerRelation.MATCH, importOwnerRelation("123456789", "123456789"))
        assertEquals(ImportOwnerRelation.MATCH, importOwnerRelation(" 123456789 ", "123456789"))
        assertEquals(ImportOwnerRelation.MISMATCH, importOwnerRelation("123456789", "987654321"))
        assertEquals(ImportOwnerRelation.MISMATCH, importOwnerRelation("123456789", ""))
    }
}
