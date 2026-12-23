package com.vector.mibandnav.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceOemAndUpdaterTest {

    @Test
    fun detectOemBrandRecognizesAllMajorVietnamAndroidBrands() {
        assertEquals(PhoneOemBrand.SAMSUNG, DeviceOemHelper.detectOemBrand("samsung"))
        assertEquals(PhoneOemBrand.XIAOMI, DeviceOemHelper.detectOemBrand("Xiaomi"))
        assertEquals(PhoneOemBrand.XIAOMI, DeviceOemHelper.detectOemBrand("Redmi"))
        assertEquals(PhoneOemBrand.XIAOMI, DeviceOemHelper.detectOemBrand("POCO"))
        assertEquals(PhoneOemBrand.OPPO_FAMILY, DeviceOemHelper.detectOemBrand("OPPO"))
        assertEquals(PhoneOemBrand.OPPO_FAMILY, DeviceOemHelper.detectOemBrand("realme"))
        assertEquals(PhoneOemBrand.OPPO_FAMILY, DeviceOemHelper.detectOemBrand("OnePlus"))
        assertEquals(PhoneOemBrand.VIVO, DeviceOemHelper.detectOemBrand("vivo"))
        assertEquals(PhoneOemBrand.VIVO, DeviceOemHelper.detectOemBrand("iQOO"))
        assertEquals(PhoneOemBrand.GENERIC_ANDROID, DeviceOemHelper.detectOemBrand("Google"))
    }

    @Test
    fun isNewerVersionComparesSemverTagsAccurately() {
        assertTrue(GitHubReleaseUpdater.isNewerVersion("1.0.0", "v1.1.0"))
        assertTrue(GitHubReleaseUpdater.isNewerVersion("1.1.0", "v1.1.1"))
        assertTrue(GitHubReleaseUpdater.isNewerVersion("1.9.0", "2.0.0"))
        assertFalse(GitHubReleaseUpdater.isNewerVersion("1.1.0", "v1.1.0"))
        assertFalse(GitHubReleaseUpdater.isNewerVersion("1.2.0", "v1.1.9"))
    }

    @Test
    fun parseLatestReleaseJsonExtractsPreferredReleaseApk() {
        val sampleJson = """
            {
              "tag_name": "v1.2.0",
              "name": "MiBandNav v1.2.0",
              "body": "Setup Wizard + Multi-OEM",
              "html_url": "https://github.com/VectorNguyen/miband-navigation/releases/tag/v1.2.0",
              "assets": [
                {
                  "name": "MiBandNav-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://example.com/MiBandNav-debug.apk"
                },
                {
                  "name": "MiBandNav-release.apk",
                  "size": 11500000,
                  "browser_download_url": "https://example.com/MiBandNav-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseUpdater.parseLatestReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.2.0", parsed?.tagName)
        assertEquals("https://example.com/MiBandNav-release.apk", parsed?.apkDownloadUrl)
        assertEquals(11500000L, parsed?.apkSizeBytes)
    }
}
