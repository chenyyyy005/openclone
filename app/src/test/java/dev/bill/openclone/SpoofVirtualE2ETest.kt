package dev.bill.openclone

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.google.android.material.materialswitch.MaterialSwitch
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.dex.ins.Opcode
import com.reandroid.dex.key.MethodKey
import com.reandroid.dex.key.TypeKey
import com.reandroid.dex.model.DexFile
import dev.bill.openclone.spoof.SpoofRuntimeTestBridge
import kotlinx.coroutines.runBlocking
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import java.util.Properties
import java.util.zip.ZipFile
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "zh-rCN-w390dp-h800dp-xhdpi")
class SpoofVirtualE2ETest {

    private val outputDir = File("build/virtual_test_spoof_20261230")

    @Before
    fun setUp() {
        outputDir.mkdirs()
        val app = RuntimeEnvironment.getApplication()
        AppLanguage.select(app, AppLanguage.Option.CHINESE_SIMPLIFIED)
        AppRepository.invalidate()
    }

    @Test
    fun `end-to-end virtual clone, spoof runtime verification, batch random, and UI screenshots`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val pm = shadowOf(app.packageManager)

        // 1. Build a real signed source APK ("com.demo.social") with its own vendor key.
        val sourcePkg = "com.demo.social"
        val (sourceApkFile, originalVendorCert) = buildRealSignedSourceApk(
            pkg = sourcePkg,
            label = "示例社交",
            outDir = outputDir,
        )
        val originalCertSha = sha256Short(originalVendorCert.encoded)

        val pkgInfo = PackageInfo().apply {
            packageName = sourcePkg
            versionName = "6.8.2"
            applicationInfo = ApplicationInfo().apply {
                packageName = sourcePkg
                name = "示例社交"
                nonLocalizedLabel = "示例社交"
                sourceDir = sourceApkFile.absolutePath
            }
        }
        pm.installPackage(pkgInfo)
        pm.setApplicationIcon(sourcePkg, makeIcon(app, Color.parseColor("#2563EB"), "社"))
        AppRepository.invalidate()

        val installedApp = InstalledApp(
            packageName = sourcePkg,
            label = "示例社交",
            versionName = "6.8.2",
            versionCode = 60802L,
            isSystemApp = false,
            sourceDir = sourceApkFile.absolutePath,
            splitSourceDirs = emptyList(),
        )

        // 2. Run REAL CloneEngine.clone() with Device Spoof (Xiaomi 15 Ultra) + Signature Spoof + Strip AD_ID.
        val engine = CloneEngine(app)
        val xiaomi = DeviceSpoofPresets.byId("xiaomi_15_ultra")!!
        val progressLog = mutableListOf<String>()
        val singleResult = engine.clone(
            app = installedApp,
            config = CloneConfig(
                originalPackage = sourcePkg,
                originalLabel = "示例社交",
                newPackage = "$sourcePkg.clone1",
                newLabel = "示例社交 (Clone 1)",
                iconBytes = null,
                stripAdId = true,
                compatMode = true,
                deviceSpoof = xiaomi,
                spoofSignature = true,
            ),
        ) { step -> progressLog += step }

        val clonedApkFile = File(File(app.filesDir, "clones"), singleResult.outputFileName)
        assertTrue("Cloned APK must exist", clonedApkFile.isFile && clonedApkFile.length() > 0)

        // Verify cloned APK signature is valid V2+V3 and differs from original vendor cert.
        val verifyResult = ApkVerifier.Builder(clonedApkFile).build().verify()
        assertTrue("Cloned APK signature must pass ApkVerifier", verifyResult.isVerified)
        val cloneCert = verifyResult.signerCertificates.first()
        val cloneCertSha = sha256Short(cloneCert.encoded)
        assertFalse("Clone cert must differ from original vendor cert", originalCertSha == cloneCertSha)

        // Verify classes2.dex + openclone_spoof.properties + OpenCloneSpoofProvider in final APK.
        val expectedStubBytes = app.assets.open(SpoofInjector.STUB_DEX_ASSET).use { it.readBytes() }
        val propsText: String
        ZipFile(clonedApkFile).use { zip ->
            val dex2 = zip.getEntry("classes2.dex")
            assertNotNull("Expected classes2.dex in cloned APK", dex2)
            assertArrayEquals(expectedStubBytes, zip.getInputStream(dex2).use { it.readBytes() })

            val propsEntry = zip.getEntry(SpoofInjector.SPOOF_CONFIG_APK_PATH)
            assertNotNull("Expected assets/openclone_spoof.properties in cloned APK", propsEntry)
            propsText = zip.getInputStream(propsEntry).bufferedReader().use { it.readText() }
        }

        val reloaded = ApkModule.loadApkFile(clonedApkFile)
        try {
            reloaded.setLoadDefaultFramework(false)
            val spoofProviders = reloaded.androidManifest.applicationElement
                .listElements("provider")
                .filter { el ->
                    val attr = CloneEngine.findAttr(el, CloneEngine.ID_NAME, "name")
                    attr != null && CloneEngine.readAttrString(reloaded, attr) == SpoofInjector.PROVIDER_CLASS_NAME
                }
            assertEquals(1, spoofProviders.size)
            val p = spoofProviders.first()
            assertEquals(
                "$sourcePkg.clone1.openclone.spoof",
                CloneEngine.findAttr(p, CloneEngine.ID_AUTHORITIES, "authorities")?.valueAsString,
            )
            assertEquals(false, CloneEngine.findAttr(p, CloneEngine.ID_EXPORTED, "exported")?.valueAsBoolean)
            assertEquals(Int.MAX_VALUE, CloneEngine.findAttr(p, CloneEngine.ID_INIT_ORDER, "initOrder")?.data)
        } finally {
            reloaded.destroy()
        }

        // 3. Simulate cloned app startup using the ACTUAL extracted openclone_spoof.properties.
        val otherCertBytes = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x09, 0x55, 0x66)
        val proof = SpoofRuntimeTestBridge.simulateCloneStartup(
            propertiesText = propsText,
            clonedPackage = "$sourcePkg.clone1",
            clonedApkCertBytes = cloneCert.encoded,
            otherAppCertBytes = otherCertBytes,
        )
        assertEquals("Xiaomi", proof.after.brand)
        assertEquals("Xiaomi", proof.after.manufacturer)
        assertEquals("25010PN30C", proof.after.model)
        assertEquals("xuanyuan", proof.after.device)
        assertEquals(proof.before.sdkInt, proof.after.sdkInt)
        assertTrue(proof.after.httpAgent?.contains("25010PN30C") == true)
        assertArrayEquals(originalVendorCert.encoded, proof.spoofedSelfCertBytes)
        assertArrayEquals(otherCertBytes, proof.untouchedOtherCertBytes)

        // 4. Run REAL batch clone of 3 copies with distinct random flagship profiles.
        val batchProfiles = DeviceSpoofPresets.pickBatchProfiles(3, Random(2026))
        assertEquals(3, batchProfiles.map { it.presetId }.toSet().size)
        val batchModels = mutableListOf<String>()
        val store = CloneStore(app)
        val baseTime = 1798610400000L
        batchProfiles.forEachIndexed { idx, profile ->
            val n = idx + 2
            val res = engine.clone(
                app = installedApp,
                config = CloneConfig(
                    originalPackage = sourcePkg,
                    originalLabel = "示例社交",
                    newPackage = "$sourcePkg.clone$n",
                    newLabel = "示例社交 (Clone $n)",
                    iconBytes = null,
                    stripAdId = false,
                    compatMode = true,
                    deviceSpoof = profile,
                    spoofSignature = false,
                ),
            ) {}
            val apk = File(File(app.filesDir, "clones"), res.outputFileName)
            assertTrue(ApkVerifier.Builder(apk).build().verify().isVerified)
            ZipFile(apk).use { zip ->
                val raw = zip.getInputStream(zip.getEntry(SpoofInjector.SPOOF_CONFIG_APK_PATH))
                    .bufferedReader().use { it.readText() }
                val parsed = Properties().apply { load(StringReader(raw)) }
                assertEquals(profile.model, parsed.getProperty("model"))
                assertEquals("false", parsed.getProperty("spoof_signature"))
                batchModels += "${res.newPackage} -> ${profile.displayName} (${profile.model})"
            }
            store.add(
                CloneRecord(
                    originalPackage = res.originalPackage,
                    originalLabel = "示例社交",
                    newPackage = res.newPackage,
                    newLabel = res.newLabel,
                    fileName = res.outputFileName,
                    createdAt = baseTime + idx * 60_000L,
                    spoofLabel = res.spoofLabel,
                ),
            )
        }
        // Also add 1 unspoofed clone to verify contrast in History UI.
        val plainRes = engine.clone(
            app = installedApp,
            config = CloneConfig(
                originalPackage = sourcePkg,
                originalLabel = "示例社交",
                newPackage = "$sourcePkg.clone5",
                newLabel = "示例社交 (原机对照)",
                iconBytes = null,
                stripAdId = false,
                compatMode = true,
                deviceSpoof = null,
                spoofSignature = false,
            ),
        ) {}
        ZipFile(File(File(app.filesDir, "clones"), plainRes.outputFileName)).use { zip ->
            assertEquals(null, zip.getEntry("classes2.dex"))
            assertEquals(null, zip.getEntry(SpoofInjector.SPOOF_CONFIG_APK_PATH))
        }
        store.add(
            CloneRecord(
                originalPackage = plainRes.originalPackage,
                originalLabel = "示例社交",
                newPackage = plainRes.newPackage,
                newLabel = plainRes.newLabel,
                fileName = plainRes.outputFileName,
                createdAt = baseTime - 120_000L,
                spoofLabel = null,
            ),
        )
        // Put the Xiaomi single clone at the top of history too.
        store.add(
            CloneRecord(
                originalPackage = singleResult.originalPackage,
                originalLabel = "示例社交",
                newPackage = singleResult.newPackage,
                newLabel = singleResult.newLabel,
                fileName = singleResult.outputFileName,
                createdAt = baseTime + 300_000L,
                spoofLabel = singleResult.spoofLabel,
            ),
        )

        // 5. Render & capture 4 realistic Chinese UI screenshots.
        // Shot 1: CloneConfigActivity with Advanced Options expanded, Device Spoof ON (Xiaomi 15 Ultra), Signature Spoof ON.
        val cfgIntent = Intent(app, CloneConfigActivity::class.java)
            .putExtra(CloneConfigActivity.EXTRA_ORIGINAL_PACKAGE, sourcePkg)
        val cfg = Robolectric.buildActivity(CloneConfigActivity::class.java, cfgIntent).setup().get()
        drainUi()
        cfg.findViewById<View>(R.id.advancedHeader).performClick()
        cfg.findViewById<MaterialSwitch>(R.id.stripAdIdSwitch).isChecked = true
        cfg.findViewById<MaterialSwitch>(R.id.deviceSpoofSwitch).isChecked = true
        cfg.findViewById<MaterialSwitch>(R.id.spoofSignatureSwitch).isChecked = true
        drainUi()
        captureActivity(cfg, "01_spoof_config_expanded_zh.png", scrollToBottom = true)

        // Shot 2: Same screen switched to batch count = 3 + "Different random device per clone" ON.
        cfg.findViewById<View>(R.id.increaseCountButton).performClick()
        cfg.findViewById<View>(R.id.increaseCountButton).performClick()
        cfg.findViewById<MaterialSwitch>(R.id.spoofBatchRandomSwitch).isChecked = true
        drainUi()
        captureActivity(cfg, "02_spoof_batch_random_zh.png", scrollToBottom = true)

        // Shot 3: CloneProgressActivity Result Screen showing real identityNotes from CloneEngine!
        val savedState = Bundle().apply {
            putBoolean("state_done", true)
            putString("state_original_package", singleResult.originalPackage)
            putStringArrayList("state_packages", arrayListOf(singleResult.newPackage))
            putStringArrayList("state_labels", arrayListOf(singleResult.newLabel))
            putStringArrayList("state_files", arrayListOf(singleResult.outputFileName))
            putLongArray("state_sizes", longArrayOf(singleResult.outputFileSize))
            putBoolean("state_had_splits", singleResult.hadSplits)
            putStringArrayList("state_compat_notes", ArrayList(singleResult.compatNotes))
            putStringArrayList("state_identity_notes", ArrayList(singleResult.identityNotes))
            putStringArrayList("state_spoof_labels", arrayListOf(singleResult.spoofLabel.orEmpty()))
        }
        val resultAct = Robolectric.buildActivity(CloneProgressActivity::class.java)
            .create(savedState)
            .start()
            .resume()
            .visible()
            .get()
        drainUi()
        captureActivity(resultAct, "03_spoof_result_identity_zh.png", scrollToBottom = false)

        // Shot 4: HistoryActivity showing distinct spoof badges vs unspoofed control row.
        val histAct = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        drainUi()
        captureActivity(histAct, "04_spoof_history_badges_zh.png", scrollToBottom = false)

        // Write structured E2E simulation report for auditability.
        val report = buildString {
            appendLine("=== OpenClone 0.4.5-build3 Virtual E2E Simulation Report ===")
            appendLine("Source APK: ${sourceApkFile.name} (${sourceApkFile.length()} bytes)")
            appendLine("Original Vendor Cert SHA-256: $originalCertSha")
            appendLine("Cloned APK: ${clonedApkFile.name} (${clonedApkFile.length()} bytes)")
            appendLine("Cloned OpenClone Cert SHA-256: $cloneCertSha (ApkVerifier: PASS)")
            appendLine("Progress steps: ${progressLog.joinToString(" -> ")}")
            appendLine("Build BEFORE: brand=${proof.before.brand}, model=${proof.before.model}, device=${proof.before.device}, sdk=${proof.before.sdkInt}")
            appendLine("Build AFTER : brand=${proof.after.brand}, model=${proof.after.model}, device=${proof.after.device}, sdk=${proof.after.sdkInt} (updated=${proof.updatedFields} fields)")
            appendLine("http.agent BEFORE: ${proof.before.httpAgent}")
            appendLine("http.agent AFTER : ${proof.after.httpAgent}")
            appendLine("SignatureSpoofer self cert SHA-256: ${sha256Short(proof.spoofedSelfCertBytes!!)} (matches original=${originalCertSha == sha256Short(proof.spoofedSelfCertBytes!!)})")
            appendLine("SignatureSpoofer other pkg untouched: ${proof.untouchedOtherCertBytes.contentEquals(otherCertBytes)}")
            appendLine("Unspoofed clone zero-injection check: PASS (no classes2.dex, no openclone_spoof.properties)")
            appendLine("Batch 3-clone random profiles:")
            batchModels.forEach { appendLine("  - $it") }
            appendLine("Identity Notes rendered on Result screen:")
            singleResult.identityNotes.forEach { appendLine("  * $it") }
        }
        File(outputDir, "simulation_report.txt").writeText(report)
        println(report)
    }

    private fun buildRealSignedSourceApk(
        pkg: String,
        label: String,
        outDir: File,
    ): Pair<File, X509Certificate> {
        val module = ApkModule()
        module.setLoadDefaultFramework(false)
        val table = TableBlock.createEmpty()
        table.getOrCreatePackage(0x7f, pkg)
        module.tableBlock = table

        val manifest = AndroidManifestBlock()
        manifest.packageName = pkg
        val appEl = manifest.orCreateApplicationElement
        appEl.getOrCreateAndroidAttribute("label", CloneEngine.ID_LABEL).setValueAsString(label)
        val act = appEl.newElement("activity")
        act.getOrCreateAndroidAttribute("name", CloneEngine.ID_NAME).setValueAsString(".MainActivity")
        val filter = act.newElement("intent-filter")
        filter.newElement("action").getOrCreateAndroidAttribute("name", CloneEngine.ID_NAME)
            .setValueAsString("android.intent.action.MAIN")
        filter.newElement("category").getOrCreateAndroidAttribute("name", CloneEngine.ID_NAME)
            .setValueAsString("android.intent.category.LAUNCHER")
        manifest.refresh()
        module.setManifest(manifest)

        val dex = DexFile.createDefault()
        val dexClass = dex.orCreateFirst.getOrCreateClass(TypeKey("L${pkg.replace('.', '/')}/MainActivity;"))
        dexClass.setSuperClass(TypeKey("Landroid/app/Activity;"))
        val m = dexClass.getOrCreateDirectMethod(MethodKey.parse("L${pkg.replace('.', '/')}/MainActivity;->ping()V"))
        m.addAccessFlag(com.reandroid.dex.common.AccessFlag.STATIC)
        m.localRegistersCount = 1
        m.definition.orCreateInstructionList.createNext(Opcode.RETURN_VOID)
        dex.refreshFull()
        module.add(ByteInputSource(dex.bytes, "classes.dex"))
        dex.close()

        val unsigned = File(outDir, "source_unsigned.apk")
        val signed = File(outDir, "source_signed.apk")
        CloneEngine.writeUnsignedApk(module, unsigned)
        module.destroy()

        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
        val now = System.currentTimeMillis()
        val cert = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(
                X500Name("CN=OriginalDemoVendor"),
                BigInteger.valueOf(now),
                Date(now - 86_400_000L),
                Date(now + 365L * 86_400_000L),
                X500Name("CN=OriginalDemoVendor"),
                kp.public,
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)),
        )
        val signerConfig = ApkSigner.SignerConfig.Builder("vendor", kp.private, listOf(cert)).build()
        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(unsigned)
            .setOutputApk(signed)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()
        unsigned.delete()
        return signed to cert
    }

    private fun sha256Short(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .take(8)
            .joinToString(":") { "%02X".format(it) }

    private fun drainUi() {
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        Thread.sleep(150)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun makeIcon(context: android.content.Context, bgColor: Int, glyph: String): BitmapDrawable {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRoundRect(
            RectF(4f, 4f, size - 4f, size - 4f),
            28f,
            28f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor },
        )
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 58f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cy = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        c.drawText(glyph, size / 2f, cy, textPaint)
        return BitmapDrawable(context.resources, bmp)
    }

    private fun captureActivity(activity: Activity, fileName: String, scrollToBottom: Boolean) {
        val dm = activity.resources.displayMetrics
        val width = dm.widthPixels
        val height = dm.heightPixels
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, width, height)
        if (scrollToBottom) {
            findFirstScrollView(root)?.let { sv ->
                val child = sv.getChildAt(0)
                if (child != null) {
                    val maxScroll = (child.height - sv.height).coerceAtLeast(0)
                    sv.scrollTo(0, maxScroll)
                }
            }
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        root.draw(canvas)

        FileOutputStream(File(outputDir, fileName)).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
    }

    private fun findFirstScrollView(view: View): ScrollView? {
        if (view is ScrollView) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                findFirstScrollView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
