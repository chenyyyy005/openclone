package dev.bill.openclone.spoof

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.util.Base64
import java.util.Properties

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class SpoofRuntimeRobolectricTest {

    private interface FakeIPackageManager {
        @Throws(PackageManager.NameNotFoundException::class)
        fun getPackageInfo(packageName: String, flags: Long, userId: Int): PackageInfo
        fun getPackageInfoVersioned(versioned: Any, flags: Long, userId: Int): PackageInfo
    }

    @Test
    fun `BuildSpoofer updates Build fields and http agent without altering SDK_INT`() {
        val prevBrand = Build.BRAND
        val prevManufacturer = Build.MANUFACTURER
        val prevModel = Build.MODEL
        val prevDevice = Build.DEVICE
        val prevProduct = Build.PRODUCT
        val prevBoard = Build.BOARD
        val prevHardware = Build.HARDWARE
        val prevFingerprint = Build.FINGERPRINT
        val prevSdkInt = Build.VERSION.SDK_INT
        val prevAgent = System.getProperty("http.agent")

        try {
            val props = Properties().apply {
                setProperty("brand", "samsung")
                setProperty("manufacturer", "samsung")
                setProperty("model", "SM-S9380")
                setProperty("device", "pa3q")
                setProperty("product", "pa3qzcx")
                setProperty("board", "sun")
                setProperty("hardware", "qcom")
                setProperty("fingerprint", "samsung/pa3qzcx/pa3q:15/AP3A.240905.015.A2/S9380ZCU1AYB3:user/release-keys")
            }
            System.setProperty(
                "http.agent",
                "Dalvik/2.1.0 (Linux; U; Android 12; $prevModel Build/TEST)",
            )

            val config = SpoofConfig.fromProperties(props)
            assertNotNull(config)
            val updated = BuildSpoofer.apply(config)
            assertTrue("Expected at least 7 fields updated, got $updated", updated >= 7)

            assertEquals("samsung", Build.BRAND)
            assertEquals("samsung", Build.MANUFACTURER)
            assertEquals("SM-S9380", Build.MODEL)
            assertEquals("pa3q", Build.DEVICE)
            assertEquals("pa3qzcx", Build.PRODUCT)
            assertEquals("qcom", Build.HARDWARE)
            assertEquals(prevSdkInt, Build.VERSION.SDK_INT)

            val newAgent = System.getProperty("http.agent")
            assertTrue(
                "Expected http.agent to contain spoofed model, got: $newAgent",
                newAgent?.contains("SM-S9380") == true,
            )
        } finally {
            val restore = Properties().apply {
                setProperty("brand", prevBrand)
                setProperty("manufacturer", prevManufacturer)
                setProperty("model", prevModel)
                setProperty("device", prevDevice)
                setProperty("product", prevProduct)
                setProperty("board", prevBoard)
                setProperty("hardware", prevHardware)
                setProperty("fingerprint", prevFingerprint)
            }
            BuildSpoofer.apply(SpoofConfig.fromProperties(restore))
            if (prevAgent == null) {
                System.clearProperty("http.agent")
            } else {
                System.setProperty("http.agent", prevAgent)
            }
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun `SignatureSpoofer handler replaces own package signatures and preserves other packages and exceptions`() {
        val originalCertBytes = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x0a, 0x11, 0x22, 0x33)
        val cloneCertBytes = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x0a, 0x77, 0x66, 0x55)
        val otherCertBytes = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x0a, 0x44, 0x55, 0x66)

        val spoofSigs = SignatureSpoofer.decodeSignatures(
            arrayOf(Base64.getEncoder().encodeToString(originalCertBytes)),
        )
        assertEquals(1, spoofSigs.size)

        val targetPkg = "com.example.demo.clone1"
        val realPm = object : FakeIPackageManager {
            override fun getPackageInfo(packageName: String, flags: Long, userId: Int): PackageInfo {
                if (packageName == "com.missing.app") {
                    throw PackageManager.NameNotFoundException(packageName)
                }
                return PackageInfo().apply {
                    this.packageName = packageName
                    if ((flags and PackageManager.GET_SIGNATURES.toLong()) != 0L) {
                        signatures = arrayOf(
                            Signature(if (packageName == targetPkg) cloneCertBytes else otherCertBytes),
                        )
                    }
                }
            }

            override fun getPackageInfoVersioned(versioned: Any, flags: Long, userId: Int): PackageInfo {
                return getPackageInfo(versioned.toString(), flags, userId)
            }
        }

        val proxy = Proxy.newProxyInstance(
            FakeIPackageManager::class.java.classLoader,
            arrayOf(FakeIPackageManager::class.java),
            SignatureSpoofer.PackageManagerHandler(realPm, targetPkg, spoofSigs),
        ) as FakeIPackageManager

        // 1. Self package + GET_SIGNATURES -> returns original certificate.
        val selfInfo = proxy.getPackageInfo(targetPkg, PackageManager.GET_SIGNATURES.toLong(), 0)
        assertArrayEquals(originalCertBytes, selfInfo.signatures[0].toByteArray())

        // 2. Versioned lookup for self package -> also spoofed.
        val selfVersioned = proxy.getPackageInfoVersioned(targetPkg, PackageManager.GET_SIGNATURES.toLong(), 0)
        assertArrayEquals(originalCertBytes, selfVersioned.signatures[0].toByteArray())

        // 3. Other package -> untouched.
        val otherInfo = proxy.getPackageInfo("com.other.app", PackageManager.GET_SIGNATURES.toLong(), 0)
        assertArrayEquals(otherCertBytes, otherInfo.signatures[0].toByteArray())

        // 4. Self package without signature flag -> untouched.
        val noSigInfo = proxy.getPackageInfo(targetPkg, 0L, 0)
        assertNull(noSigInfo.signatures)

        // 5. Exceptions are unwrapped cleanly (not wrapped in UndeclaredThrowableException).
        try {
            proxy.getPackageInfo("com.missing.app", PackageManager.GET_SIGNATURES.toLong(), 0)
            fail("Expected NameNotFoundException")
        } catch (expected: PackageManager.NameNotFoundException) {
            assertEquals("com.missing.app", expected.message)
        }
    }

    @Test
    fun `OpenCloneSpoofProvider and helpers never crash on missing assets or corrupted inputs`() {
        OpenCloneSpoofProvider.resetForTest()
        val provider = OpenCloneSpoofProvider()
        assertTrue(provider.onCreate())
        assertNull(provider.query(android.net.Uri.EMPTY, null, null, null, null))
        assertNull(provider.getType(android.net.Uri.EMPTY))
        assertNull(provider.insert(android.net.Uri.EMPTY, null))
        assertEquals(0, provider.delete(android.net.Uri.EMPTY, null, null))
        assertEquals(0, provider.update(android.net.Uri.EMPTY, null, null, null))

        assertNull(SpoofConfig.load(null))
        assertNull(SpoofConfig.load(RuntimeEnvironment.getApplication()))
        assertEquals(0, BuildSpoofer.apply(null))
        assertFalse(SignatureSpoofer.apply(null, arrayOf("not-valid-base64!!!")))
        assertFalse(SignatureSpoofer.apply(RuntimeEnvironment.getApplication(), arrayOf("!!!invalid!!!")))
    }
}
