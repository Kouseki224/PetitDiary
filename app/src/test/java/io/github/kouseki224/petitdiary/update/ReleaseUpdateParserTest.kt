package io.github.kouseki224.petitdiary.update

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ReleaseUpdateParserTest {
    @Test
    fun parsesAndComparesSemanticVersions() {
        assertEquals(listOf(1, 2, 3), ReleaseUpdateParser.parseVersion("v1.2.3"))
        assertEquals(listOf(1, 2), ReleaseUpdateParser.parseVersion("1.2"))
        assertEquals(listOf(1, 2, 3), ReleaseUpdateParser.parseVersion("1.2.3-rc1"))
        assertNull(ReleaseUpdateParser.parseVersion("nightly"))
        assertNull(ReleaseUpdateParser.parseVersion("1..3"))

        assertEquals(0, ReleaseUpdateParser.compareVersions(listOf(1, 2, 3), listOf(1, 2, 3)))
        assertEquals(1, ReleaseUpdateParser.compareVersions(listOf(1, 2, 3), listOf(1, 2)))
        assertEquals(-1, ReleaseUpdateParser.compareVersions(listOf(1, 2), listOf(1, 2, 1)))
        assertEquals(1, ReleaseUpdateParser.compareVersions(listOf(2, 0, 0), listOf(1, 9, 9)))
    }

    @Test
    fun selectsArm64ApkAssetAndChecksumAsset() {
        val assets = listOf(
            ReleaseUpdateParser.Asset("SHA256SUMS.txt", "https://example.com/SHA256SUMS.txt", 97, ""),
            ReleaseUpdateParser.Asset("PetitDiary-1.1.3-arm64-v8a.apk", "https://example.com/a.apk", 123, "a".repeat(64)),
        )
        assertEquals("PetitDiary-1.1.3-arm64-v8a.apk", ReleaseUpdateParser.selectApkAsset(assets, "1.1.3")?.name)
        assertEquals("SHA256SUMS.txt", ReleaseUpdateParser.selectChecksumsAsset(assets)?.name)
        val fallback = listOf(ReleaseUpdateParser.Asset("custom-1.1.3-arm64-v8a.apk", "https://example.com/b.apk", 1, ""))
        assertEquals("custom-1.1.3-arm64-v8a.apk", ReleaseUpdateParser.selectApkAsset(fallback, "1.1.3")?.name)
        val wrongAbi = listOf(ReleaseUpdateParser.Asset("PetitDiary-1.1.3-x86_64.apk", "https://example.com/c.apk", 1, ""))
        assertNull(ReleaseUpdateParser.selectApkAsset(wrongAbi, "1.1.3"))
        val longerVersion = listOf(ReleaseUpdateParser.Asset("PetitDiary-1.1.30-arm64-v8a.apk", "https://example.com/d.apk", 1, ""))
        assertNull(ReleaseUpdateParser.selectApkAsset(longerVersion, "1.1.3"))
        assertNull(ReleaseUpdateParser.selectApkAsset(listOf(assets[0]), "1.1.3"))
    }

    @Test
    fun parsesSha256SumsLines() {
        val hash = "341f6a2c7e903a80322f20de591337b8c4c78ec3603e8a6f218712f821ee579d"
        val sums = "$hash  PetitDiary-1.1.3-arm64-v8a.apk\n${"b".repeat(64)} *Other.apk\n"
        assertEquals(hash, ReleaseUpdateParser.parseShaForApk(sums, "PetitDiary-1.1.3-arm64-v8a.apk"))
        assertNull(ReleaseUpdateParser.parseShaForApk(sums, "PetitDiary-1.1.4-arm64-v8a.apk"))
    }

    @Test
    fun extractsOnlyUpdateSectionBullets() {
        val body = """
            ### 版本信息
            - 版本：`1.1.3`（`versionCode 149`）

            ### 更新内容
            #### 修复
            - 修复 A
            - 修复 `B`
            #### 界面
            - 补充 C

            ### 下载
            - 不应出现
        """.trimIndent()
        assertEquals(listOf("修复 A", "修复 B", "补充 C"), ReleaseUpdateParser.parseNotes(body))
    }

    @Test
    fun supportsLegacyUpdateLogHeading() {
        val body = """
            ### 更新日志
            - 修复 D
            ### 发布文件
            - 不应出现
        """.trimIndent()
        assertEquals(listOf("修复 D"), ReleaseUpdateParser.parseNotes(body))
    }
}
