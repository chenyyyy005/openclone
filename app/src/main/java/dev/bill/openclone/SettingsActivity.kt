package dev.bill.openclone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.bill.openclone.databinding.ActivitySettingsBinding
import dev.bill.openclone.databinding.DialogKeystorePasswordBinding
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Layar 7 "Pengaturan" (DESAIN.md section 4): grouped preference rows for
 * general and cloning options, the signing-key backup group, and the only
 * route to Layar 8 "Tentang".
 *
 * Two rows are informational rather than free choices: OpenClone ships a
 * dark-only theme, and a clone is useless unless it is signed, so both
 * switches snap back with an explanation instead of silently doing nothing.
 *
 * The keystore group is the safety net for the single key that signs every
 * clone: without a backup, losing the key means every installed clone can
 * only be reinstalled from scratch.
 */
class SettingsActivity : AppLanguage.Activity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var keystoreManager: KeystoreManager

    /** Guards switch listeners while the UI is being seeded. */
    private var seedingSwitches = false

    /** Password chosen before the SAF export picker returns. */
    private var pendingExportPassword: CharArray? = null

    private var languageExpanded = false

    private val dateFormat by lazy {
        SimpleDateFormat(getString(R.string.keystore_date_pattern), AppLanguage.activeLocale(this))
    }

    private val createDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument(MIME_PKCS12)) { uri ->
            val password = pendingExportPassword
            pendingExportPassword = null
            if (uri == null || password == null) return@registerForActivityResult
            exportKeystore(uri, password)
        }

    private val openDocument =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            confirmReplaceKey(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        keystoreManager = KeystoreManager(this)

        binding.backButton.setOnClickListener { finish() }
        binding.bottomNav.select(BottomNavView.Tab.SETTINGS)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val clonesDir = File(filesDir, CLONES_DIR)

        languageExpanded = savedInstanceState?.getBoolean(STATE_LANGUAGE_EXPANDED) ?: false
        setupLanguageSelector()

        binding.storageValue.text = clonesDir.absolutePath
        binding.storageRow.setOnClickListener { showStorageInfo(clonesDir) }
        binding.aboutDesc.text = getString(R.string.settings_about_desc, versionName())
        binding.aboutRow.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        binding.keystoreStatusRow.setOnClickListener { showKeyDetails() }
        binding.exportKeystoreRow.setOnClickListener { startExport() }
        binding.importKeystoreRow.setOnClickListener { startImport() }

        seedSwitch(binding.darkModeSwitch, prefs.getBoolean(KEY_DARK_MODE, true))
        seedSwitch(binding.compatSwitch, prefs.getBoolean(KEY_COMPAT, true))
        seedSwitch(binding.autoSignSwitch, prefs.getBoolean(KEY_AUTO_SIGN, true))

        binding.darkModeSwitch.setOnCheckedChangeListener { _, checked ->
            if (seedingSwitches) return@setOnCheckedChangeListener
            prefs.edit().putBoolean(KEY_DARK_MODE, checked).apply()
            if (!checked) {
                // Dark is the only theme, so revert instead of pretending.
                seedSwitch(binding.darkModeSwitch, true)
                toast(getString(R.string.settings_dark_only))
            }
        }

        binding.compatSwitch.setOnCheckedChangeListener { _, checked ->
            if (seedingSwitches) return@setOnCheckedChangeListener
            prefs.edit().putBoolean(KEY_COMPAT, checked).apply()
        }

        binding.autoSignSwitch.setOnCheckedChangeListener { _, checked ->
            if (seedingSwitches) return@setOnCheckedChangeListener
            prefs.edit().putBoolean(KEY_AUTO_SIGN, checked).apply()
            if (!checked) {
                seedSwitch(binding.autoSignSwitch, true)
                toast(getString(R.string.settings_sign_required))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshKeystoreStatus()
        renderLanguageSelection()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LANGUAGE_EXPANDED, languageExpanded)
    }

    private fun setupLanguageSelector() {
        binding.languageRow.setOnClickListener {
            TransitionManager.beginDelayedTransition(
                binding.settingsList,
                AutoTransition().apply { duration = 180L },
            )
            languageExpanded = !languageExpanded
            renderLanguageDropdown(animateChevron = true)
        }
        binding.langOptionZh.setOnClickListener { chooseLanguage(AppLanguage.Option.CHINESE) }
        binding.langOptionEn.setOnClickListener { chooseLanguage(AppLanguage.Option.ENGLISH) }
        binding.langOptionId.setOnClickListener { chooseLanguage(AppLanguage.Option.INDONESIAN) }
        binding.langOptionSystem.setOnClickListener { chooseLanguage(AppLanguage.Option.SYSTEM) }

        renderLanguageSelection()
        renderLanguageDropdown(animateChevron = false)
    }

    private fun chooseLanguage(option: AppLanguage.Option) {
        val previous = AppLanguage.current(this)
        TransitionManager.beginDelayedTransition(
            binding.settingsList,
            AutoTransition().apply { duration = 160L },
        )
        languageExpanded = false
        renderLanguageDropdown(animateChevron = true)
        if (option != previous) {
            AppLanguage.select(this, option)
            renderLanguageSelection()
        }
    }

    private fun renderLanguageDropdown(animateChevron: Boolean) {
        binding.languageOptions.visibility = if (languageExpanded) View.VISIBLE else View.GONE
        val targetRotation = if (languageExpanded) 180f else 0f
        if (animateChevron) {
            binding.languageChevron.animate()
                .rotation(targetRotation)
                .setDuration(180L)
                .start()
        } else {
            binding.languageChevron.rotation = targetRotation
        }
    }

    private fun renderLanguageSelection() {
        val current = AppLanguage.current(this)
        binding.languageValue.text = when (current) {
            AppLanguage.Option.CHINESE -> getString(R.string.language_zh_cn)
            AppLanguage.Option.ENGLISH -> getString(R.string.language_en)
            AppLanguage.Option.INDONESIAN -> getString(R.string.language_id)
            AppLanguage.Option.SYSTEM -> getString(R.string.language_system)
        }
        val activeColor = ContextCompat.getColor(this, R.color.accent_white)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_secondary)

        binding.langLabelZh.setTextColor(if (current == AppLanguage.Option.CHINESE) activeColor else inactiveColor)
        binding.langLabelEn.setTextColor(if (current == AppLanguage.Option.ENGLISH) activeColor else inactiveColor)
        binding.langLabelId.setTextColor(if (current == AppLanguage.Option.INDONESIAN) activeColor else inactiveColor)
        binding.langLabelSystem.setTextColor(if (current == AppLanguage.Option.SYSTEM) activeColor else inactiveColor)

        binding.langCheckZh.visibility = if (current == AppLanguage.Option.CHINESE) View.VISIBLE else View.INVISIBLE
        binding.langCheckEn.visibility = if (current == AppLanguage.Option.ENGLISH) View.VISIBLE else View.INVISIBLE
        binding.langCheckId.visibility = if (current == AppLanguage.Option.INDONESIAN) View.VISIBLE else View.INVISIBLE
        binding.langCheckSystem.visibility = if (current == AppLanguage.Option.SYSTEM) View.VISIBLE else View.INVISIBLE
    }

    /**
     * Sets a switch without firing its listener. The listener is installed
     * after seeding, but the revert paths reuse this helper at runtime.
     */
    private fun seedSwitch(switch: android.widget.CompoundButton, checked: Boolean) {
        seedingSwitches = true
        switch.isChecked = checked
        seedingSwitches = false
    }

    private fun showStorageInfo(clonesDir: File) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_storage)
            .setMessage(getString(R.string.settings_storage_body, clonesDir.absolutePath))
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    // ---------------------------------------------------------------- keystore

    private fun refreshKeystoreStatus() {
        lifecycleScope.launch {
            val info = withContext(Dispatchers.IO) { keystoreManager.describeKey() }
            if (isFinishing || isDestroyed) return@launch
            binding.keystoreStatus.text = when {
                info != null -> getString(
                    R.string.settings_keystore_value_format,
                    dateFormat.format(Date(info.validFrom)),
                    dateFormat.format(Date(info.validUntil)),
                )
                keystoreManager.keystoreExists() ->
                    getString(R.string.settings_keystore_status_unreadable)
                else -> getString(R.string.settings_keystore_status_none)
            }
        }
    }

    private fun showKeyDetails() {
        lifecycleScope.launch {
            val info = withContext(Dispatchers.IO) { keystoreManager.describeKey() }
            if (isFinishing || isDestroyed) return@launch
            if (info == null) {
                toast(
                    getString(
                        if (keystoreManager.keystoreExists()) {
                            R.string.keystore_error_unreadable
                        } else {
                            R.string.keystore_no_key_yet
                        },
                    ),
                )
                return@launch
            }
            val body = getString(
                R.string.keystore_detail_body,
                getString(R.string.keystore_detail_subject), info.subject,
                getString(R.string.keystore_detail_algorithm),
                getString(R.string.keystore_detail_algorithm_value, info.algorithm, info.keySize),
                getString(R.string.keystore_detail_valid), dateFormat.format(Date(info.validUntil)),
                getString(R.string.keystore_detail_fingerprint), info.sha256Fingerprint,
            )
            MaterialAlertDialogBuilder(this@SettingsActivity)
                .setTitle(R.string.keystore_details_title)
                .setMessage(body)
                .setPositiveButton(R.string.action_close, null)
                .show()
        }
    }

    private fun startExport() {
        promptPassword(R.string.keystore_password_title_export) { password ->
            pendingExportPassword = password
            createDocument.launch(keystoreManager.suggestedExportName())
        }
    }

    private fun exportKeystore(uri: Uri, password: CharArray) {
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    val out = contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("OUTPUT_STREAM_UNAVAILABLE")
                    out.use { keystoreManager.exportTo(it, password) }
                }.exceptionOrNull()
            }
            if (isFinishing || isDestroyed) return@launch
            if (error == null) {
                toast(getString(R.string.keystore_export_success))
            } else {
                toast(getString(R.string.keystore_export_failed, keystoreError(error)))
            }
        }
    }

    private fun startImport() {
        openDocument.launch(arrayOf(MIME_PKCS12, "application/octet-stream", "*/*"))
    }

    private fun confirmReplaceKey(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.keystore_import_confirm_title)
            .setMessage(R.string.keystore_import_confirm_body)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_continue) { _, _ ->
                promptPassword(R.string.keystore_password_title_import) { password ->
                    importKeystore(uri, password)
                }
            }
            .show()
    }

    private fun importKeystore(uri: Uri, password: CharArray) {
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    val input = contentResolver.openInputStream(uri)
                        ?: throw IOException("INPUT_STREAM_UNAVAILABLE")
                    input.use { keystoreManager.importFrom(it, password) }
                }.exceptionOrNull()
            }
            if (isFinishing || isDestroyed) return@launch
            if (error == null) {
                toast(getString(R.string.keystore_import_success))
                refreshKeystoreStatus()
            } else {
                toast(getString(R.string.keystore_import_failed, keystoreError(error)))
            }
        }
    }

    /**
     * Shared password prompt for both directions. The positive button is
     * re-bound so a short password keeps the dialog open with an inline
     * error instead of closing and losing the typed text.
     */
    private fun promptPassword(titleRes: Int, onConfirm: (CharArray) -> Unit) {
        val dialogBinding = DialogKeystorePasswordBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(titleRes)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_continue, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val typed = dialogBinding.passwordInput.text?.toString().orEmpty()
                if (typed.length < KeystoreManager.MIN_PASSWORD_LENGTH) {
                    dialogBinding.passwordLayout.error = getString(R.string.keystore_error_short)
                    return@setOnClickListener
                }
                dialogBinding.passwordLayout.error = null
                dialog.dismiss()
                onConfirm(typed.toCharArray())
            }
        }
        dialog.show()
    }

    /** Maps the manager's error tokens to user-facing copy. */
    private fun keystoreError(error: Throwable): String = when (error.message) {
        "PASSWORD_TOO_SHORT" -> getString(R.string.keystore_error_short)
        "INVALID_PASSWORD_OR_FILE" -> getString(R.string.keystore_error_wrong)
        "NO_PRIVATE_KEY", "NO_CERTIFICATE" -> getString(R.string.keystore_error_nokey)
        KeystoreManager.ERROR_KEY_UNREADABLE -> getString(R.string.keystore_error_unreadable)
        else -> getString(R.string.keystore_error_unknown)
    }

    private fun versionName(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }

    private fun toast(message: String) {
        if (isFinishing || isDestroyed) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val PREFS_NAME = "openclone_settings"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_COMPAT = "compat_mode"
        private const val KEY_AUTO_SIGN = "auto_sign"
        private const val STATE_LANGUAGE_EXPANDED = "language_expanded"

        /** Mirrors the folder created by [CloneEngine]. */
        private const val CLONES_DIR = "clones"

        private const val MIME_PKCS12 = "application/x-pkcs12"

        fun isCompatModeEnabled(context: android.content.Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(KEY_COMPAT, true)
    }
}
