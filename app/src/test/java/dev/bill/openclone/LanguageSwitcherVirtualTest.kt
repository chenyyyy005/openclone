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
    fun `virtual runtime verifies all 14 languages, RTL Arabic, slide-down switcher, and core screens`() {
        val app = RuntimeEnvironment.getApplication()

        // 0. Verify all 14 languages resolve accurately via slide-down selection.
        val expectedSettings = linkedMapOf(
            AppLanguage.Option.ENGLISH to Triple("Settings", "Language", "English"),
            AppLanguage.Option.CHINESE_SIMPLIFIED to Triple("设置", "语言", "简体中文"),
            AppLanguage.Option.CHINESE_TRADITIONAL to Triple("設定", "語言", "繁體中文"),
            AppLanguage.Option.INDONESIAN to Triple("Pengaturan", "Bahasa", "Bahasa Indonesia"),
            AppLanguage.Option.SPANISH to Triple("Ajustes", "Idioma", "Español"),
            AppLanguage.Option.PORTUGUESE to Triple("Configurações", "Idioma", "Português"),
            AppLanguage.Option.RUSSIAN to Triple("Настройки", "Язык", "Русский"),
            AppLanguage.Option.JAPANESE to Triple("設定", "言語", "日本語"),
            AppLanguage.Option.KOREAN to Triple("설정", "언어", "한국어"),
            AppLanguage.Option.HINDI to Triple("सेटिंग्स", "भाषा", "हिन्दी"),
            AppLanguage.Option.GERMAN to Triple("Einstellungen", "Sprache", "Deutsch"),
            AppLanguage.Option.FRENCH to Triple("Paramètres", "Langue", "Français"),
            AppLanguage.Option.VIETNAMESE to Triple("Cài đặt", "Ngôn ngữ", "Tiếng Việt"),
            AppLanguage.Option.ARABIC to Triple("الإعدادات", "اللغة", "العربية"),
        )

        var currentSettings = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        drainUi()
        assertEquals(View.GONE, currentSettings.findViewById<View>(R.id.languageOptions).visibility)
        assertEquals(
            AppLanguage.Option.entries.size,
            currentSettings.findViewById<android.widget.LinearLayout>(R.id.languageOptionsList).childCount,
        )

        for ((option, expected) in expectedSettings) {
            currentSettings.findViewById<View>(R.id.languageRow).performClick()
            drainUi()
            val optionRow = currentSettings.findViewById<View>(R.id.languageOptionsList)
                .findViewWithTag<View>(option.tag)
            assertTrue("Missing slide-down row for ${option.name}", optionRow != null)
            optionRow.performClick()
            drainUi()
            assertEquals(option, AppLanguage.current(currentSettings))

            currentSettings = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
            drainUi()
            currentSettings.findViewById<TextView>(R.id.storageValue).text =
                "/data/user/0/dev.bill.openclone/files/clones"
            assertEquals("title_settings mismatch for ${option.name}", expected.first, currentSettings.getString(R.string.title_settings))
            assertEquals("settings_language mismatch for ${option.name}", expected.second, currentSettings.getString(R.string.settings_language))
            assertEquals("languageValue mismatch for ${option.name}", expected.third, currentSettings.findViewById<TextView>(R.id.languageValue).text.toString())

            if (option == AppLanguage.Option.ARABIC) {
                assertEquals(
                    "Arabic must activate RTL layout direction",
                    View.LAYOUT_DIRECTION_RTL,
                    currentSettings.resources.configuration.layoutDirection,
                )
                currentSettings.findViewById<View>(R.id.languageRow).performClick()
                drainUi()
                captureActivity(currentSettings, "05_settings_ar_rtl.png")
                currentSettings.findViewById<View>(R.id.languageRow).performClick()
                drainUi()
            } else if (option == AppLanguage.Option.ENGLISH) {
                currentSettings.findViewById<View>(R.id.languageRow).performClick()
                drainUi()
                captureActivity(currentSettings, "06_settings_en.png")
                currentSettings.findViewById<View>(R.id.languageRow).performClick()
                drainUi()
            }
        }

        // Switch to Simplified Chinese for the 4 core README showcase screens.
        AppLanguage.select(app, AppLanguage.Option.CHINESE_SIMPLIFIED)
        drainUi()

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

        // 4. SettingsActivity in Chinese with the 14-language slide-down open.
        val sZhCtrl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        drainUi()
        val sZh = sZhCtrl.get()
        sZh.findViewById<TextView>(R.id.storageValue).text = "/data/user/0/dev.bill.openclone/files/clones"
        sZh.findViewById<View>(R.id.languageRow).performClick()
        drainUi()
        val zhRow = sZh.findViewById<View>(R.id.languageOptionsList)
            .findViewWithTag<View>(AppLanguage.Option.CHINESE_SIMPLIFIED.tag)
        assertEquals(View.VISIBLE, zhRow.findViewById<ImageView>(R.id.langCheck).visibility)
        captureActivity(sZh, "04_settings_switched_zh.png")

        val files = screenshotDir.listFiles()?.filter { it.extension == "png" }.orEmpty()
        assertTrue("Expected screenshots, got ${files.size}", files.size >= 6)
    }

    @Test
    @Config(sdk = [32], qualifiers = "sv-rSE-w390dp-h800dp-xhdpi")
    fun `unsupported system locale falls back to default English`() {
        val mainCtrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        drainUi()
        val main = mainCtrl.get()
        assertEquals("Manage and clone your apps", main.getString(R.string.brand_tagline))
        assertEquals("Apps", main.findViewById<TextView>(R.id.navAppsLabel).text.toString())
        assertEquals("Settings", main.findViewById<TextView>(R.id.navSettingsLabel).text.toString())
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
