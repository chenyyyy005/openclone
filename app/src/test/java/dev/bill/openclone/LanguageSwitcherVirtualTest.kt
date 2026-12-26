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
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import org.junit.Assert.assertEquals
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "en-rUS-w390dp-h800dp-xhdpi")
class LanguageSwitcherVirtualTest {

    private val screenshotDir = File("build/virtual_test_screenshots_20261226")

    private data class SampleApp(
        val pkg: String,
        val label: String,
        val version: String,
        val isSystem: Boolean,
        val bgColor: Int,
        val glyph: String,
    )

    @Before
    fun setUp() {
        screenshotDir.mkdirs()
        val app = RuntimeEnvironment.getApplication()
        val pm = shadowOf(app.packageManager)
        val samples = listOf(
            SampleApp("com.tencent.mm", "微信", "8.0.54", false, Color.parseColor("#07C160"), "微"),
            SampleApp("com.eg.android.AlipayGphone", "支付宝", "10.6.50", false, Color.parseColor("#1677FF"), "支"),
            SampleApp("com.ss.android.ugc.aweme", "抖音", "32.4.0", false, Color.parseColor("#FE2C55"), "抖"),
            SampleApp("com.xingin.xhs", "小红书", "8.60.0", false, Color.parseColor("#FF2442"), "红"),
            SampleApp("tv.danmaku.bili", "哔哩哔哩", "8.22.0", false, Color.parseColor("#FB7299"), "B"),
            SampleApp("com.android.settings", "系统设置", "14", true, Color.parseColor("#5C6BC0"), "设"),
        )
        for (sample in samples) {
            val info = PackageInfo().apply {
                packageName = sample.pkg
                versionName = sample.version
                applicationInfo = ApplicationInfo().apply {
                    packageName = sample.pkg
                    name = sample.label
                    nonLocalizedLabel = sample.label
                    sourceDir = "/data/app/${sample.pkg}/base.apk"
                    splitSourceDirs = if (sample.pkg == "com.tencent.mm") {
                        arrayOf("/data/app/${sample.pkg}/split_config.arm64_v8a.apk", "/data/app/${sample.pkg}/split_config.xxhdpi.apk")
                    } else {
                        null
                    }
                    flags = if (sample.isSystem) ApplicationInfo.FLAG_SYSTEM else 0
                }
            }
            pm.installPackage(info)
            pm.setApplicationIcon(sample.pkg, makeAppIconDrawable(app, sample.bgColor, sample.glyph))
        }
        pm.setApplicationIcon(app.packageName, makeOpenCloneIconDrawable(app))
        AppRepository.invalidate()
        AppLanguage.select(app, AppLanguage.Option.SYSTEM)
    }

    @Test
    fun `virtual runtime verifies English, Chinese, Indonesian slide-down switching and 4 core screens`() {
        val app = RuntimeEnvironment.getApplication()

        // 0. On an en-US device, Follow system resolves to values-en (English).
        val enMainCtrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        drainUi()
        val enMain = enMainCtrl.get()
        assertEquals("Manage and clone your apps", enMain.getString(R.string.brand_tagline))
        assertEquals("All", enMain.findViewById<TextView>(R.id.chipAll).text.toString())
        assertEquals("Apps", enMain.findViewById<TextView>(R.id.navAppsLabel).text.toString())
        assertEquals("Settings", enMain.findViewById<TextView>(R.id.navSettingsLabel).text.toString())

        // Open Settings in English (Follow system) -> slide down -> pick 简体中文.
        val sEnSysCtrl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        drainUi()
        val sEnSys = sEnSysCtrl.get()
        assertEquals("Settings", sEnSys.getString(R.string.title_settings))
        assertEquals("Language", sEnSys.getString(R.string.settings_language))
        assertEquals("Follow system", sEnSys.findViewById<TextView>(R.id.languageValue).text.toString())
        assertEquals(View.GONE, sEnSys.findViewById<View>(R.id.languageOptions).visibility)

        sEnSys.findViewById<View>(R.id.languageRow).performClick()
        drainUi()
        assertEquals(View.VISIBLE, sEnSys.findViewById<View>(R.id.languageOptions).visibility)
        assertEquals(View.VISIBLE, sEnSys.findViewById<ImageView>(R.id.langCheckSystem).visibility)
        sEnSys.findViewById<View>(R.id.langOptionZh).performClick()
        drainUi()
        assertEquals(AppLanguage.Option.CHINESE, AppLanguage.current(sEnSys))

        // 1. MainActivity in Simplified Chinese.
        val mainCtrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        drainUi()
        val main = mainCtrl.get()
        assertEquals("管理并创建应用分身", main.getString(R.string.brand_tagline))
        assertEquals("全部", main.findViewById<TextView>(R.id.chipAll).text.toString())
        assertEquals("系统", main.findViewById<TextView>(R.id.chipSystem).text.toString())
        assertEquals("用户", main.findViewById<TextView>(R.id.chipUser).text.toString())
        assertEquals("应用", main.findViewById<TextView>(R.id.navAppsLabel).text.toString())
        assertEquals("设置", main.findViewById<TextView>(R.id.navSettingsLabel).text.toString())
        captureActivity(main, "01_main_default_zh.png")

        // 2. CloneConfigActivity for 微信 (with advanced options expanded for realistic proof).
        val cfgIntent = Intent(app, CloneConfigActivity::class.java)
            .putExtra(CloneConfigActivity.EXTRA_ORIGINAL_PACKAGE, "com.tencent.mm")
        val cfgCtrl = Robolectric.buildActivity(CloneConfigActivity::class.java, cfgIntent).setup()
        drainUi()
        val cfg = cfgCtrl.get()
        assertEquals("创建分身", cfg.getString(R.string.title_new_clone))
        assertEquals("微信", cfg.findViewById<TextView>(R.id.sourceName).text.toString())
        cfg.findViewById<View>(R.id.advancedHeader).performClick()
        drainUi()
        captureActivity(cfg, "02_clone_config_zh.png")

        // 3. HistoryActivity seeded with realistic cloned APKs.
        val clonesDir = File(app.filesDir, "clones").apply { mkdirs() }
        val store = CloneStore(app)
        val now = 1798278600000L // 2026-12-26 17:50 UTC+8
        val demoRecords = listOf(
            CloneRecord("com.tencent.mm", "微信", "com.tencent.mm.clone1", "微信 (Clone 1)", "com.tencent.mm.clone1.apk", now) to 28_600_000L,
            CloneRecord("com.ss.android.ugc.aweme", "抖音", "com.ss.android.ugc.aweme.clone1", "抖音 (Clone 1)", "com.ss.android.ugc.aweme.clone1.apk", now - 1800_000L) to 19_400_000L,
            CloneRecord("com.xingin.xhs", "小红书", "com.xingin.xhs.clone1", "小红书 (Clone 1)", "com.xingin.xhs.clone1.apk", now - 7200_000L) to 14_200_000L,
        )
        for ((rec, fakeSize) in demoRecords) {
            java.io.RandomAccessFile(File(clonesDir, rec.fileName), "rw").use { it.setLength(fakeSize) }
            store.add(rec)
        }
        val histCtrl = Robolectric.buildActivity(HistoryActivity::class.java).setup()
        drainUi()
        val hist = histCtrl.get()
        assertEquals("分身历史", hist.getString(R.string.title_history))
        captureActivity(hist, "03_history_zh.png")

        // 4. SettingsActivity in Chinese with all 4 slide-down options visible.
        val sZhCtrl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        drainUi()
        val sZh = sZhCtrl.get()
        sZh.findViewById<TextView>(R.id.storageValue).text = "/data/user/0/dev.bill.openclone/files/clones"
        assertEquals("设置", sZh.getString(R.string.title_settings))
        assertEquals("语言", sZh.getString(R.string.settings_language))
        assertEquals("简体中文", sZh.findViewById<TextView>(R.id.languageValue).text.toString())
        sZh.findViewById<View>(R.id.languageRow).performClick()
        drainUi()
        assertEquals(View.VISIBLE, sZh.findViewById<ImageView>(R.id.langCheckZh).visibility)
        captureActivity(sZh, "04_settings_switched_zh.png")

        // 5. Switch explicitly to English via slide-down.
        sZh.findViewById<View>(R.id.langOptionEn).performClick()
        drainUi()
        assertEquals(AppLanguage.Option.ENGLISH, AppLanguage.current(sZh))

        val sEnCtrl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        drainUi()
        val sEn = sEnCtrl.get()
        sEn.findViewById<TextView>(R.id.storageValue).text = "/data/user/0/dev.bill.openclone/files/clones"
        assertEquals("Settings", sEn.getString(R.string.title_settings))
        assertEquals("Language", sEn.getString(R.string.settings_language))
        assertEquals("English", sEn.findViewById<TextView>(R.id.languageValue).text.toString())
        sEn.findViewById<View>(R.id.languageRow).performClick()
        drainUi()
        assertEquals(View.VISIBLE, sEn.findViewById<ImageView>(R.id.langCheckEn).visibility)
        captureActivity(sEn, "05_settings_en.png")

        // 6. Switch explicitly to Bahasa Indonesia via slide-down.
        sEn.findViewById<View>(R.id.langOptionId).performClick()
        drainUi()
        assertEquals(AppLanguage.Option.INDONESIAN, AppLanguage.current(sEn))

        val sIdCtrl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        drainUi()
        val sId = sIdCtrl.get()
        assertEquals("Pengaturan", sId.getString(R.string.title_settings))
        assertEquals("Bahasa", sId.getString(R.string.settings_language))
        sId.findViewById<View>(R.id.languageRow).performClick()
        drainUi()
        assertEquals(View.VISIBLE, sId.findViewById<ImageView>(R.id.langCheckId).visibility)

        val files = screenshotDir.listFiles()?.filter { it.extension == "png" }.orEmpty()
        assertTrue("Expected screenshots, got ${files.size}", files.size >= 5)
    }

    @Test
    @Config(sdk = [32], qualifiers = "fr-rFR-w390dp-h800dp-xhdpi")
    fun `unsupported system locale falls back to default Simplified Chinese`() {
        val mainCtrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        drainUi()
        val main = mainCtrl.get()
        assertEquals("管理并创建应用分身", main.getString(R.string.brand_tagline))
        assertEquals("应用", main.findViewById<TextView>(R.id.navAppsLabel).text.toString())
        assertEquals("设置", main.findViewById<TextView>(R.id.navSettingsLabel).text.toString())
    }

    private fun drainUi() {
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        Thread.sleep(160)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun makeAppIconDrawable(context: android.content.Context, bgColor: Int, glyph: String): BitmapDrawable {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        c.drawRoundRect(RectF(4f, 4f, size - 4f, size - 4f), 28f, 28f, bgPaint)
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

    private fun makeOpenCloneIconDrawable(context: android.content.Context): BitmapDrawable {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#18181B") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#383842")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val rect = RectF(4f, 4f, size - 4f, size - 4f)
        c.drawRoundRect(rect, 28f, 28f, bgPaint)
        c.drawRoundRect(rect, 28f, 28f, borderPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeCap = Paint.Cap.BUTT
        }
        c.drawCircle(size * 0.38f, size * 0.5f, 23f, ringPaint)
        c.drawArc(
            RectF(size * 0.62f - 23f, size * 0.5f - 23f, size * 0.62f + 23f, size * 0.5f + 23f),
            35f,
            290f,
            false,
            ringPaint,
        )
        return BitmapDrawable(context.resources, bmp)
    }

    private fun captureActivity(activity: Activity, fileName: String) {
        val dm = activity.resources.displayMetrics
        val width = dm.widthPixels
        val height = dm.heightPixels
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, width, height)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        root.draw(canvas)

        val outFile = File(screenshotDir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
    }
}
