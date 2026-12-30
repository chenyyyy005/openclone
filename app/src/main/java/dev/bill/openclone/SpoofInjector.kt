package dev.bill.openclone

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkVerifier
import com.reandroid.apk.ApkModule
import com.reandroid.apk.DexFileInputSource
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.value.ValueType
import java.io.File
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Properties

/**
 * Injects the pure-Java L2 spoof stub (`spoof_stub.dex`), its runtime config
 * (`assets/openclone_spoof.properties`), and a high-priority private
 * `ContentProvider` into a cloned APK.
 *
 * When neither device spoofing nor signature spoofing is enabled, this class
 * does nothing so standard clones remain 100% untouched.
 */
object SpoofInjector {

    internal const val STUB_DEX_ASSET = "spoof_stub.dex"
    internal const val SPOOF_CONFIG_APK_PATH = "assets/openclone_spoof.properties"
    internal const val PROVIDER_CLASS_NAME = "dev.bill.openclone.spoof.OpenCloneSpoofProvider"
    private const val AUTHORITY_SUFFIX = ".openclone.spoof"

    data class InjectionOutcome(
        val injected: Boolean,
        val dexEntryName: String? = null,
        val providerAuthority: String? = null,
        val deviceProfile: DeviceSpoofProfile? = null,
        val signatureSpoofed: Boolean = false,
        val signatureMissing: Boolean = false,
    )

    internal fun inject(
        context: Context,
        module: ApkModule,
        oldPackage: String,
        newPackage: String,
        sourceApkFile: File?,
        config: CloneConfig,
    ): InjectionOutcome {
        val activeProfile = config.deviceSpoof?.takeIf { it.isEffective() }
        if (activeProfile == null && !config.spoofSignature) {
            return InjectionOutcome(injected = false)
        }

        val signaturesBase64 = if (config.spoofSignature) {
            extractOriginalSignaturesBase64(context, oldPackage, sourceApkFile)
        } else {
            emptyList()
        }
        val signatureMissing = config.spoofSignature && signaturesBase64.isEmpty()

        if (activeProfile == null && signaturesBase64.isEmpty()) {
            return InjectionOutcome(
                injected = false,
                signatureMissing = signatureMissing,
            )
        }

        val stubDexBytes = context.assets.open(STUB_DEX_ASSET).use { it.readBytes() }
        return injectBytes(
            module = module,
            newPackage = newPackage,
            stubDexBytes = stubDexBytes,
            deviceProfile = activeProfile,
            originalSignaturesBase64 = signaturesBase64,
            signatureMissing = signatureMissing,
        )
    }

    internal fun injectBytes(
        module: ApkModule,
        newPackage: String,
        stubDexBytes: ByteArray,
        deviceProfile: DeviceSpoofProfile?,
        originalSignaturesBase64: List<String> = emptyList(),
        signatureMissing: Boolean = false,
    ): InjectionOutcome {
        val activeProfile = deviceProfile?.takeIf { it.isEffective() }
        val cleanSigs = originalSignaturesBase64.map { it.trim() }.filter { it.isNotEmpty() }
        if (activeProfile == null && cleanSigs.isEmpty()) {
            return InjectionOutcome(injected = false, signatureMissing = signatureMissing)
        }
        require(stubDexBytes.size >= 32 && isValidDexMagic(stubDexBytes)) {
            "Invalid spoof_stub.dex payload (${stubDexBytes.size} bytes)"
        }

        val propsBytes = encodeConfigProperties(activeProfile, cleanSigs)
        val propsSource = ByteInputSource(propsBytes, SPOOF_CONFIG_APK_PATH).apply {
            setAlias(SPOOF_CONFIG_APK_PATH)
        }
        module.removeInputSource(SPOOF_CONFIG_APK_PATH)
        module.add(propsSource)

        val dexName = appendStubDex(module, stubDexBytes)
        val authority = injectManifestProvider(module, newPackage)

        return InjectionOutcome(
            injected = true,
            dexEntryName = dexName,
            providerAuthority = authority,
            deviceProfile = activeProfile,
            signatureSpoofed = cleanSigs.isNotEmpty(),
            signatureMissing = signatureMissing,
        )
    }

    internal fun encodeConfigProperties(
        profile: DeviceSpoofProfile?,
        originalSignaturesBase64: List<String>,
    ): ByteArray {
        val props = Properties()
        profile?.toPropertiesMap()?.forEach { (k, v) ->
            props.setProperty(k, v)
        }
        if (originalSignaturesBase64.isNotEmpty()) {
            props.setProperty("spoof_signature", "true")
            props.setProperty("original_signatures", originalSignaturesBase64.joinToString(","))
        } else {
            props.setProperty("spoof_signature", "false")
        }
        val writer = StringWriter()
        props.store(writer, null)
        return writer.toString().toByteArray(StandardCharsets.UTF_8)
    }

    internal fun appendStubDex(module: ApkModule, stubDexBytes: ByteArray): String {
        val existingDex = runCatching { module.listDexFiles() }.getOrNull().orEmpty()
        val keepUncompressed = existingDex.isNotEmpty() && existingDex.all { dex ->
            dex.isUncompressed ||
                dex.inputSource.isUncompressed ||
                module.uncompressedFiles.isUncompressed(dex.alias)
        }

        var nextIdx = if (existingDex.isEmpty()) {
            0
        } else {
            val maxNum = existingDex.maxOf { it.dexNumber }
            if (maxNum == 0) 2 else maxNum + 1
        }
        var targetName = dexEntryName(nextIdx)
        while (module.zipEntryMap.getInputSource(targetName) != null) {
            nextIdx = if (nextIdx == 0) 2 else nextIdx + 1
            targetName = dexEntryName(nextIdx)
        }

        val backing = ByteInputSource(stubDexBytes, targetName).apply {
            setAlias(targetName)
            isUncompressed = keepUncompressed
        }
        val dexSource = DexFileInputSource(targetName, backing).apply {
            isUncompressed = keepUncompressed
        }
        module.zipEntryMap.add(dexSource)
        if (keepUncompressed) {
            module.uncompressedFiles.addPath(targetName)
        }
        return targetName
    }

    internal fun injectManifestProvider(module: ApkModule, newPackage: String): String {
        val manifest = module.androidManifest
            ?: throw IllegalStateException("AndroidManifest.xml missing in ApkModule")
        val appElement = manifest.orCreateApplicationElement

        val existingAuthorities = collectExistingAuthorities(module, appElement)
        val authority = chooseUniqueAuthority(newPackage, existingAuthorities)

        val providerElement = appElement.listElements("provider").firstOrNull { el ->
            val nameAttr = CloneEngine.findAttr(el, CloneEngine.ID_NAME, "name")
            val name = nameAttr?.let { CloneEngine.readAttrString(module, it) }
            name == PROVIDER_CLASS_NAME
        } ?: appElement.newElement("provider")

        providerElement.getOrCreateAndroidAttribute("name", CloneEngine.ID_NAME)
            .setValueAsString(PROVIDER_CLASS_NAME)
        providerElement.getOrCreateAndroidAttribute("authorities", CloneEngine.ID_AUTHORITIES)
            .setValueAsString(authority)
        providerElement.getOrCreateAndroidAttribute("exported", CloneEngine.ID_EXPORTED)
            .setValueAsBoolean(false)
        providerElement.getOrCreateAndroidAttribute("enabled", CloneEngine.ID_ENABLED)
            .setValueAsBoolean(true)
        providerElement.getOrCreateAndroidAttribute("initOrder", CloneEngine.ID_INIT_ORDER).apply {
            valueType = ValueType.DEC
            data = Int.MAX_VALUE
        }
        manifest.refresh()
        return authority
    }

    internal fun extractOriginalSignaturesBase64(
        context: Context,
        originalPackage: String,
        sourceApkFile: File?,
    ): List<String> {
        val fromPm = extractFromPackageManager(context, originalPackage)
        if (fromPm.isNotEmpty()) return fromPm
        if (sourceApkFile != null && sourceApkFile.isFile) {
            val fromApk = extractFromApkFile(sourceApkFile)
            if (fromApk.isNotEmpty()) return fromApk
        }
        return emptyList()
    }

    @Suppress("DEPRECATION")
    private fun extractFromPackageManager(context: Context, packageName: String): List<String> {
        return runCatching {
            val pm = context.packageManager ?: return@runCatching emptyList()
            val rawBytes: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(
                            PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
                        ),
                    )
                } else {
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                val signingInfo = info.signingInfo
                val signers = when {
                    signingInfo == null -> emptyList()
                    signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners?.toList().orEmpty()
                    else -> signingInfo.signingCertificateHistory?.toList().orEmpty()
                        .ifEmpty { signingInfo.apkContentsSigners?.toList().orEmpty() }
                }
                signers.map { it.toByteArray() }
            } else {
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.map { it.toByteArray() }.orEmpty()
            }
            rawBytes
                .filter { it.isNotEmpty() }
                .map { Base64.getEncoder().encodeToString(it) }
        }.getOrDefault(emptyList())
    }

    internal fun extractFromApkFile(apkFile: File): List<String> {
        return runCatching {
            val result = ApkVerifier.Builder(apkFile).build().verify()
            val certs = result.signerCertificates.orEmpty()
            certs.mapNotNull { cert ->
                runCatching { Base64.getEncoder().encodeToString(cert.encoded) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun collectExistingAuthorities(
        module: ApkModule,
        appElement: com.reandroid.arsc.chunk.xml.ResXmlElement,
    ): Set<String> {
        val result = HashSet<String>()
        for (el in appElement.listElements("provider")) {
            val nameAttr = CloneEngine.findAttr(el, CloneEngine.ID_NAME, "name")
            if (nameAttr != null && CloneEngine.readAttrString(module, nameAttr) == PROVIDER_CLASS_NAME) {
                continue
            }
            val authAttr = CloneEngine.findAttr(el, CloneEngine.ID_AUTHORITIES, "authorities") ?: continue
            val raw = CloneEngine.readAttrString(module, authAttr) ?: continue
            raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach(result::add)
        }
        return result
    }

    private fun chooseUniqueAuthority(newPackage: String, existing: Set<String>): String {
        val base = "$newPackage$AUTHORITY_SUFFIX"
        if (base !in existing) return base
        var idx = 2
        while ("$base$idx" in existing) {
            idx++
        }
        return "$base$idx"
    }

    private fun dexEntryName(index: Int): String =
        if (index == 0) "classes.dex" else "classes$index.dex"

    private fun isValidDexMagic(bytes: ByteArray): Boolean =
        bytes.size >= 8 &&
            bytes[0] == 'd'.code.toByte() &&
            bytes[1] == 'e'.code.toByte() &&
            bytes[2] == 'x'.code.toByte() &&
            bytes[3] == '\n'.code.toByte() &&
            bytes[7] == 0.toByte()
}
