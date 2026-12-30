package dev.bill.openclone.spoof

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.StringReader
import java.lang.reflect.Proxy
import java.util.Properties

/**
 * Test-only bridge exposing package-private spoof runtime classes to E2E tests
 * outside `dev.bill.openclone.spoof` without enlarging production visibility.
 */
object SpoofRuntimeTestBridge {

    data class BuildSnapshot(
        val brand: String,
        val manufacturer: String,
        val model: String,
        val device: String,
        val product: String,
        val hardware: String,
        val fingerprint: String,
        val sdkInt: Int,
        val httpAgent: String?,
    )

    data class RuntimeProof(
        val before: BuildSnapshot,
        val after: BuildSnapshot,
        val updatedFields: Int,
        val spoofedSelfCertBytes: ByteArray?,
        val untouchedOtherCertBytes: ByteArray?,
    )

    private interface SimIPackageManager {
        fun getPackageInfo(packageName: String, flags: Long, userId: Int): PackageInfo
    }

    fun snapshotBuild(): BuildSnapshot = BuildSnapshot(
        brand = Build.BRAND,
        manufacturer = Build.MANUFACTURER,
        model = Build.MODEL,
        device = Build.DEVICE,
        product = Build.PRODUCT,
        hardware = Build.HARDWARE,
        fingerprint = Build.FINGERPRINT,
        sdkInt = Build.VERSION.SDK_INT,
        httpAgent = System.getProperty("http.agent"),
    )

    fun simulateCloneStartup(
        propertiesText: String,
        clonedPackage: String,
        clonedApkCertBytes: ByteArray,
        otherAppCertBytes: ByteArray,
    ): RuntimeProof {
        val original = snapshotBuild()
        try {
            System.setProperty(
                "http.agent",
                "Dalvik/2.1.0 (Linux; U; Android 12; ${original.model} Build/SQ3A)",
            )
            val before = snapshotBuild()
            val props = Properties().apply { load(StringReader(propertiesText)) }
            val cfg = requireNotNull(SpoofConfig.fromProperties(props)) {
                "Failed to parse openclone_spoof.properties"
            }

            val updated = BuildSpoofer.apply(cfg)
            val after = snapshotBuild()

            var selfCert: ByteArray? = null
            var otherCert: ByteArray? = null
            if (cfg.spoofSignature && cfg.originalSignatures.isNotEmpty()) {
                val spoofSigs = SignatureSpoofer.decodeSignatures(cfg.originalSignatures)
                val realPm = object : SimIPackageManager {
                    @Suppress("DEPRECATION")
                    override fun getPackageInfo(packageName: String, flags: Long, userId: Int): PackageInfo {
                        return PackageInfo().apply {
                            this.packageName = packageName
                            signatures = arrayOf(
                                Signature(
                                    if (packageName == clonedPackage) clonedApkCertBytes else otherAppCertBytes,
                                ),
                            )
                        }
                    }
                }
                val proxy = Proxy.newProxyInstance(
                    SimIPackageManager::class.java.classLoader,
                    arrayOf(SimIPackageManager::class.java),
                    SignatureSpoofer.PackageManagerHandler(realPm, clonedPackage, spoofSigs),
                ) as SimIPackageManager
                @Suppress("DEPRECATION")
                run {
                    selfCert = proxy.getPackageInfo(
                        clonedPackage,
                        PackageManager.GET_SIGNATURES.toLong(),
                        0,
                    ).signatures?.firstOrNull()?.toByteArray()
                    otherCert = proxy.getPackageInfo(
                        "com.other.unrelated",
                        PackageManager.GET_SIGNATURES.toLong(),
                        0,
                    ).signatures?.firstOrNull()?.toByteArray()
                }
            }

            return RuntimeProof(
                before = before,
                after = after,
                updatedFields = updated,
                spoofedSelfCertBytes = selfCert,
                untouchedOtherCertBytes = otherCert,
            )
        } finally {
            val restore = Properties().apply {
                setProperty("brand", original.brand)
                setProperty("manufacturer", original.manufacturer)
                setProperty("model", original.model)
                setProperty("device", original.device)
                setProperty("product", original.product)
                setProperty("hardware", original.hardware)
                setProperty("fingerprint", original.fingerprint)
            }
            BuildSpoofer.apply(SpoofConfig.fromProperties(restore))
            if (original.httpAgent == null) {
                System.clearProperty("http.agent")
            } else {
                System.setProperty("http.agent", original.httpAgent)
            }
        }
    }
}
