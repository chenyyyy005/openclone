package dev.bill.openclone

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.view.View
import android.widget.EditText
import android.widget.TextView
import com.google.android.material.materialswitch.MaterialSwitch
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.StringReader
import java.util.Base64
import java.util.Properties
import java.util.zip.ZipFile
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "zh-rCN-w390dp-h800dp-xhdpi")
class DeviceSpoofAndInjectorTest {

    private fun loadBuiltStubDex(): ByteArray {
        val candidates = listOf(
            File("build/generated/spoof_stub_assets/spoof_stub.dex"),
            File("app/build/generated/spoof_stub_assets/spoof_stub.dex"),
        )
        val file = candidates.firstOrNull { it.isFile }
        if (file != null) {
            return file.readBytes()
        }
        return RuntimeEnvironment.getApplication().assets.open(SpoofInjector.STUB_DEX_ASSET)
            .use { it.readBytes() }
    }

    private fun buildMinimalApkModule(
        pkg: String,
        dexCount: Int = 1,
        extraAuthorities: List<String> = emptyList(),
    ): ApkModule {
        val module = ApkModule()
        module.setLoadDefaultFramework(false)
        val table = TableBlock.createEmpty()
        table.getOrCreatePackage(0x7f, pkg)
        module.tableBlock = table

        val manifest = AndroidManifestBlock()
        manifest.packageName = pkg
        val appEl = manifest.orCreateApplicationElement
        appEl.getOrCreateAndroidAttribute("label", CloneEngine.ID_LABEL).setValueAsString("Demo")
        extraAuthorities.forEachIndexed { idx, auth ->
            val provider = appEl.newElement("provider")
            provider.getOrCreateAndroidAttribute("name", CloneEngine.ID_NAME)
                .setValueAsString("$pkg.ExistingProvider$idx")
            provider.getOrCreateAndroidAttribute("authorities", CloneEngine.ID_AUTHORITIES)
                .setValueAsString(auth)
        }
        manifest.refresh()
        module.setManifest(manifest)

        val stubSeed = loadBuiltStubDex()
        for (i in 0 until dexCount) {
            val name = if (i == 0) "classes.dex" else "classes${i + 1}.dex"
            module.add(ByteInputSource(stubSeed, name))
        }
        return module
    }

    @Test
    fun `presets and custom profile serialization and batch random assignment work`() {
        assertEquals(8, DeviceSpoofPresets.ALL.size)
        for (preset in DeviceSpoofPresets.ALL) {
            assertTrue(preset.isEffective())
            assertTrue(preset.brand.isNotBlank())
            assertTrue(preset.manufacturer.isNotBlank())
            assertTrue(preset.model.isNotBlank())
            assertTrue(preset.device.isNotBlank())
            assertTrue(preset.fingerprint.contains("/"))

            val roundTrip = DeviceSpoofProfile.fromJson(preset.toJson())
            assertEquals(preset, roundTrip)
        }

        val custom = DeviceSpoofProfile.custom(
            brand = "Nothing",
            manufacturer = "",
            model = "A065",
            device = "Pong",
        )
        assertTrue(custom.isEffective())
        assertEquals("Nothing", custom.manufacturer)
        assertEquals("Nothing A065", custom.summaryLabel())
        assertTrue(custom.toPropertiesMap()["fingerprint"]?.startsWith("Nothing/Pong/Pong:") == true)

        val batch8 = DeviceSpoofPresets.pickBatchProfiles(8, Random(42))
        assertEquals(8, batch8.map { it.presetId }.toSet().size)
        val batch12 = DeviceSpoofPresets.pickBatchProfiles(12, Random(42))
        assertEquals(12, batch12.size)
    }

    @Test
    fun `disabled spoof leaves APK module completely untouched`() {
        val module = buildMinimalApkModule("com.example.demo.clone1", dexCount = 2)
        val stubBytes = loadBuiltStubDex()
        val outcome = SpoofInjector.injectBytes(
            module = module,
            newPackage = "com.example.demo.clone1",
            stubDexBytes = stubBytes,
            deviceProfile = null,
            originalSignaturesBase64 = emptyList(),
        )
        assertFalse(outcome.injected)
        assertNull(module.zipEntryMap.getInputSource("classes3.dex"))
        assertNull(module.zipEntryMap.getInputSource(SpoofInjector.SPOOF_CONFIG_APK_PATH))
        val providers = module.androidManifest.applicationElement.listElements("provider")
        assertTrue(providers.isEmpty())
    }

    @Test
    fun `injects stub dex, config properties, and high-priority provider into multidex APK cleanly`() {
        val newPkg = "com.example.demo.clone1"
        val module = buildMinimalApkModule(
            pkg = newPkg,
            dexCount = 2,
            extraAuthorities = listOf("$newPkg.openclone.spoof"),
        )
        val stubBytes = loadBuiltStubDex()
        val preset = DeviceSpoofPresets.byId("xiaomi_15_ultra")!!
        val certBase64 = Base64.getEncoder().encodeToString(byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x22))

        val outcome = SpoofInjector.injectBytes(
            module = module,
            newPackage = newPkg,
            stubDexBytes = stubBytes,
            deviceProfile = preset,
            originalSignaturesBase64 = listOf(certBase64),
        )
        assertTrue(outcome.injected)
        assertEquals("classes3.dex", outcome.dexEntryName)
        assertEquals("$newPkg.openclone.spoof2", outcome.providerAuthority)
        assertTrue(outcome.signatureSpoofed)

        // Calling injectManifestProvider again must update in place without duplicating <provider>.
        SpoofInjector.injectManifestProvider(module, newPkg)

        val outFile = File.createTempFile("openclone_spoof_test_", ".apk")
        try {
            CloneEngine.writeUnsignedApk(module, outFile)

            ZipFile(outFile).use { zip ->
                val dex3 = zip.getEntry("classes3.dex")
                assertNotNull("Expected classes3.dex in output APK", dex3)
                val writtenDex = zip.getInputStream(dex3).use { it.readBytes() }
                assertArrayEquals(stubBytes, writtenDex)

                val propsEntry = zip.getEntry(SpoofInjector.SPOOF_CONFIG_APK_PATH)
                assertNotNull("Expected openclone_spoof.properties asset", propsEntry)
                val propsText = zip.getInputStream(propsEntry).bufferedReader().use { it.readText() }
                val props = Properties().apply { load(StringReader(propsText)) }
                assertEquals("Xiaomi", props.getProperty("brand"))
                assertEquals("25010PN30C", props.getProperty("model"))
                assertEquals("xuanyuan", props.getProperty("device"))
                assertEquals("true", props.getProperty("spoof_signature"))
                assertEquals(certBase64, props.getProperty("original_signatures"))
            }

            val reloaded = ApkModule.loadApkFile(outFile)
            try {
                reloaded.setLoadDefaultFramework(false)
                val appEl = reloaded.androidManifest.applicationElement
                val spoofProviders = appEl.listElements("provider").filter { el ->
                    val attr = CloneEngine.findAttr(el, CloneEngine.ID_NAME, "name")
                    attr != null && CloneEngine.readAttrString(reloaded, attr) == SpoofInjector.PROVIDER_CLASS_NAME
                }
                assertEquals(1, spoofProviders.size)

                val p = spoofProviders.first()
                val auth = CloneEngine.findAttr(p, CloneEngine.ID_AUTHORITIES, "authorities")
                val exported = CloneEngine.findAttr(p, CloneEngine.ID_EXPORTED, "exported")
                val enabled = CloneEngine.findAttr(p, CloneEngine.ID_ENABLED, "enabled")
                val initOrder = CloneEngine.findAttr(p, CloneEngine.ID_INIT_ORDER, "initOrder")
                assertEquals("$newPkg.openclone.spoof2", auth?.valueAsString)
                assertEquals(false, exported?.valueAsBoolean)
                assertEquals(true, enabled?.valueAsBoolean)
                assertEquals(Int.MAX_VALUE, initOrder?.data)
            } finally {
                reloaded.destroy()
            }
        } finally {
            outFile.delete()
        }
    }

    @Test
    fun `clone store preserves spoofLabel and stays backwards-compatible with legacy JSON`() {
        val ctx = RuntimeEnvironment.getApplication()
        val storeFile = File(ctx.filesDir, "clones.json")
        storeFile.writeText(
            """[{"originalPackage":"com.a","originalLabel":"A","newPackage":"com.a.clone1","newLabel":"A 1","fileName":"com.a.clone1.apk","createdAt":1000}]""",
        )
        val store = CloneStore(ctx)
        val legacy = store.list()
        assertEquals(1, legacy.size)
        assertNull(legacy.first().spoofLabel)

        store.add(
            CloneRecord(
                originalPackage = "com.b",
                originalLabel = "B",
                newPackage = "com.b.clone1",
                newLabel = "B 1",
                fileName = "com.b.clone1.apk",
                createdAt = 2000L,
                spoofLabel = "Xiaomi 15 Ultra",
            ),
        )
        val reloaded = store.list()
        assertEquals(2, reloaded.size)
        assertEquals("Xiaomi 15 Ultra", reloaded.first().spoofLabel)
    }

    @Test
    fun `CloneConfigActivity spoof panel toggles presets, custom input, batch random, and signature switch`() {
        val app = RuntimeEnvironment.getApplication()
        val pm = shadowOf(app.packageManager)
        val pkg = "com.example.target"
        pm.installPackage(
            PackageInfo().apply {
                packageName = pkg
                versionName = "1.0.0"
                applicationInfo = ApplicationInfo().apply {
                    packageName = pkg
                    name = "TargetApp"
                    nonLocalizedLabel = "TargetApp"
                    sourceDir = "/data/app/$pkg/base.apk"
                }
            },
        )

        val intent = Intent(app, CloneConfigActivity::class.java)
            .putExtra(CloneConfigActivity.EXTRA_ORIGINAL_PACKAGE, pkg)
        val controller = Robolectric.buildActivity(CloneConfigActivity::class.java, intent).setup()
        val activity = controller.get()

        val advancedHeader = activity.findViewById<View>(R.id.advancedHeader)
        val deviceSpoofSwitch = activity.findViewById<MaterialSwitch>(R.id.deviceSpoofSwitch)
        val deviceSpoofPanel = activity.findViewById<View>(R.id.deviceSpoofPanel)
        val spoofBatchRandomRow = activity.findViewById<View>(R.id.spoofBatchRandomRow)
        val spoofBatchRandomSwitch = activity.findViewById<MaterialSwitch>(R.id.spoofBatchRandomSwitch)
        val spoofFieldsContainer = activity.findViewById<View>(R.id.spoofFieldsContainer)
        val spoofModelInput = activity.findViewById<EditText>(R.id.spoofModelInput)
        val spoofSignatureSwitch = activity.findViewById<MaterialSwitch>(R.id.spoofSignatureSwitch)
        val increaseCountButton = activity.findViewById<View>(R.id.increaseCountButton)
        val deviceSpoofDesc = activity.findViewById<TextView>(R.id.deviceSpoofDesc)

        // Default off & collapsed.
        assertEquals(View.GONE, deviceSpoofPanel.visibility)
        assertFalse(deviceSpoofSwitch.isChecked)
        assertFalse(spoofSignatureSwitch.isChecked)

        // Expand advanced options and turn on device spoofing.
        advancedHeader.performClick()
        deviceSpoofSwitch.isChecked = true
        assertEquals(View.VISIBLE, deviceSpoofPanel.visibility)
        assertEquals(View.GONE, spoofBatchRandomRow.visibility)
        assertEquals("25010PN30C", spoofModelInput.text.toString())
        assertTrue(deviceSpoofDesc.text.toString().contains("Xiaomi 15 Ultra"))

        // Increase clone count to 2 -> batch random row becomes visible.
        increaseCountButton.performClick()
        assertEquals(View.VISIBLE, spoofBatchRandomRow.visibility)
        spoofBatchRandomSwitch.isChecked = true
        assertEquals(View.GONE, spoofFieldsContainer.visibility)

        // Toggle signature spoofing safely.
        spoofSignatureSwitch.isChecked = true
        assertTrue(spoofSignatureSwitch.isChecked)
    }
}
