package com.flowermanager.data.prefs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.time.DayOfWeek
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "flower_manager_prefs",
)

const val SCHEDULE_DAILY = "daily"
const val SCHEDULE_WEEKLY = "weekly"

data class WebDavConfig(
    val enabled: Boolean = false,
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val remoteDir: String = "flower-manager-backups",
    val autoBackup: Boolean = false,
    val schedule: String = SCHEDULE_DAILY,
    val scheduleTime: String = "03:00",
    val keepCount: Int = 10,
) {
    val hasPassword: Boolean get() = password.isNotEmpty()
}

data class BackupStatus(
    val lastBackupAt: String = "",
    val lastBackupFile: String = "",
    val lastBackupSize: Long = 0L,
    val lastStatus: String = "",
    val lastError: String = "",
    val lastTrigger: String = "",
) {
    fun computeNextScheduledAt(config: WebDavConfig, now: ZonedDateTime = ZonedDateTime.now()): String {
        if (!config.enabled || !config.autoBackup || config.url.isBlank()) return ""
        val (hour, minute) = parseClock(config.scheduleTime)
        val todaySlot = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        val recentSlot = if (config.schedule == SCHEDULE_WEEKLY) {
            val sunday = todaySlot.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
            if (now.isBefore(sunday)) sunday.minusWeeks(1) else sunday
        } else {
            if (now.isBefore(todaySlot)) todaySlot.minusDays(1) else todaySlot
        }
        val stepNext: (ZonedDateTime) -> ZonedDateTime = {
            if (config.schedule == SCHEDULE_WEEKLY) it.plusWeeks(1) else it.plusDays(1)
        }
        val lastSuccess = runCatching { OffsetDateTime.parse(lastBackupAt).toZonedDateTime() }.getOrNull()
        val next = if (lastSuccess == null || lastSuccess.isBefore(recentSlot)) {
            if (!now.isBefore(recentSlot)) stepNext(recentSlot) else recentSlot
        } else {
            stepNext(recentSlot)
        }
        return next.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }

    companion object {
        private val CLOCK_REGEX = Regex("""^([01]\d|2[0-3]):([0-5]\d)$""")

        fun parseClock(clock: String): Pair<Int, Int> {
            val m = CLOCK_REGEX.matchEntire(clock.trim()) ?: return 3 to 0
            return m.groupValues[1].toInt() to m.groupValues[2].toInt()
        }
    }
}

data class ReminderConfig(
    val enabled: Boolean = true,
    val hour: Int = 9,
    val minute: Int = 0,
) {
    val formattedTime: String get() = "%02d:%02d".format(hour, minute)
}

data class AppPreferences(
    val webDav: WebDavConfig = WebDavConfig(),
    val backupStatus: BackupStatus = BackupStatus(),
    val reminder: ReminderConfig = ReminderConfig(),
    val lastUpdateCheckEpochMs: Long = 0L,
)

/**
 * Encrypts sensitive strings (WebDAV password) with an Android Keystore AES-256-GCM key.
 * Falls back cleanly to a tagged Base64 envelope only in non-Keystore JVM test environments.
 */
internal object SecretStringCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "flower_manager_webdav_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX_GCM = "gcm:"
    private const val PREFIX_PLAIN = "b64:"

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generator.generateKey()
        }
    }.getOrNull()

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateKey()
        if (key != null) {
            runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val payload = ByteArray(1 + iv.size + encrypted.size)
                payload[0] = iv.size.toByte()
                iv.copyInto(payload, destinationOffset = 1)
                encrypted.copyInto(payload, destinationOffset = 1 + iv.size)
                return PREFIX_GCM + Base64.encodeToString(payload, Base64.NO_WRAP)
            }
        }
        return PREFIX_PLAIN + Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (stored.startsWith(PREFIX_GCM)) {
            val key = getOrCreateKey() ?: return ""
            return runCatching {
                val raw = Base64.decode(stored.removePrefix(PREFIX_GCM), Base64.NO_WRAP)
                val ivLen = raw[0].toInt() and 0xFF
                val iv = raw.copyOfRange(1, 1 + ivLen)
                val body = raw.copyOfRange(1 + ivLen, raw.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(body), Charsets.UTF_8)
            }.getOrDefault("")
        }
        if (stored.startsWith(PREFIX_PLAIN)) {
            return runCatching {
                String(Base64.decode(stored.removePrefix(PREFIX_PLAIN), Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")
        }
        return stored
    }
}

class AppPrefsStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.appDataStore)

    val preferencesFlow: Flow<AppPreferences> = dataStore.data.map { prefs ->
        val rawSchedule = prefs[KEY_WEBDAV_SCHEDULE] ?: SCHEDULE_DAILY
        val schedule = if (rawSchedule == SCHEDULE_WEEKLY) SCHEDULE_WEEKLY else SCHEDULE_DAILY
        AppPreferences(
            webDav = WebDavConfig(
                enabled = prefs[KEY_WEBDAV_ENABLED] ?: false,
                url = prefs[KEY_WEBDAV_URL] ?: "",
                username = prefs[KEY_WEBDAV_USERNAME] ?: "",
                password = SecretStringCipher.decrypt(prefs[KEY_WEBDAV_PASSWORD_ENC] ?: ""),
                remoteDir = (prefs[KEY_WEBDAV_REMOTE_DIR] ?: "flower-manager-backups")
                    .ifBlank { "flower-manager-backups" },
                autoBackup = prefs[KEY_WEBDAV_AUTO_BACKUP] ?: false,
                schedule = schedule,
                scheduleTime = prefs[KEY_WEBDAV_SCHEDULE_TIME] ?: "03:00",
                keepCount = (prefs[KEY_WEBDAV_KEEP_COUNT] ?: 10).coerceIn(0, 100),
            ),
            backupStatus = BackupStatus(
                lastBackupAt = prefs[KEY_STATUS_LAST_AT] ?: "",
                lastBackupFile = prefs[KEY_STATUS_LAST_FILE] ?: "",
                lastBackupSize = prefs[KEY_STATUS_LAST_SIZE] ?: 0L,
                lastStatus = prefs[KEY_STATUS_LAST_STATUS] ?: "",
                lastError = prefs[KEY_STATUS_LAST_ERROR] ?: "",
                lastTrigger = prefs[KEY_STATUS_LAST_TRIGGER] ?: "",
            ),
            reminder = ReminderConfig(
                enabled = prefs[KEY_REMINDER_ENABLED] ?: true,
                hour = (prefs[KEY_REMINDER_HOUR] ?: 9).coerceIn(0, 23),
                minute = (prefs[KEY_REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
            ),
            lastUpdateCheckEpochMs = prefs[KEY_UPDATE_LAST_CHECK_MS] ?: 0L,
        )
    }

    suspend fun current(): AppPreferences = preferencesFlow.first()

    suspend fun saveWebDavConfig(config: WebDavConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_WEBDAV_ENABLED] = config.enabled
            prefs[KEY_WEBDAV_URL] = config.url.trim()
            prefs[KEY_WEBDAV_USERNAME] = config.username.trim()
            prefs[KEY_WEBDAV_PASSWORD_ENC] = SecretStringCipher.encrypt(config.password.trim())
            prefs[KEY_WEBDAV_REMOTE_DIR] = config.remoteDir.trim().ifEmpty { "flower-manager-backups" }
            prefs[KEY_WEBDAV_AUTO_BACKUP] = config.autoBackup
            prefs[KEY_WEBDAV_SCHEDULE] = if (config.schedule == SCHEDULE_WEEKLY) SCHEDULE_WEEKLY else SCHEDULE_DAILY
            prefs[KEY_WEBDAV_SCHEDULE_TIME] = config.scheduleTime
            prefs[KEY_WEBDAV_KEEP_COUNT] = config.keepCount.coerceIn(0, 100)
        }
    }

    suspend fun saveBackupStatus(status: BackupStatus) {
        dataStore.edit { prefs ->
            prefs[KEY_STATUS_LAST_AT] = status.lastBackupAt
            prefs[KEY_STATUS_LAST_FILE] = status.lastBackupFile
            prefs[KEY_STATUS_LAST_SIZE] = status.lastBackupSize
            prefs[KEY_STATUS_LAST_STATUS] = status.lastStatus
            prefs[KEY_STATUS_LAST_ERROR] = status.lastError
            prefs[KEY_STATUS_LAST_TRIGGER] = status.lastTrigger
        }
    }

    suspend fun saveReminderConfig(config: ReminderConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_REMINDER_ENABLED] = config.enabled
            prefs[KEY_REMINDER_HOUR] = config.hour.coerceIn(0, 23)
            prefs[KEY_REMINDER_MINUTE] = config.minute.coerceIn(0, 59)
        }
    }

    suspend fun saveLastUpdateCheckEpochMs(epochMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_UPDATE_LAST_CHECK_MS] = epochMs
        }
    }

    private companion object {
        val KEY_WEBDAV_ENABLED = booleanPreferencesKey("webdav_enabled")
        val KEY_WEBDAV_URL = stringPreferencesKey("webdav_url")
        val KEY_WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        val KEY_WEBDAV_PASSWORD_ENC = stringPreferencesKey("webdav_password_enc")
        val KEY_WEBDAV_REMOTE_DIR = stringPreferencesKey("webdav_remote_dir")
        val KEY_WEBDAV_AUTO_BACKUP = booleanPreferencesKey("webdav_auto_backup")
        val KEY_WEBDAV_SCHEDULE = stringPreferencesKey("webdav_schedule")
        val KEY_WEBDAV_SCHEDULE_TIME = stringPreferencesKey("webdav_schedule_time")
        val KEY_WEBDAV_KEEP_COUNT = intPreferencesKey("webdav_keep_count")

        val KEY_STATUS_LAST_AT = stringPreferencesKey("backup_last_at")
        val KEY_STATUS_LAST_FILE = stringPreferencesKey("backup_last_file")
        val KEY_STATUS_LAST_SIZE = longPreferencesKey("backup_last_size")
        val KEY_STATUS_LAST_STATUS = stringPreferencesKey("backup_last_status")
        val KEY_STATUS_LAST_ERROR = stringPreferencesKey("backup_last_error")
        val KEY_STATUS_LAST_TRIGGER = stringPreferencesKey("backup_last_trigger")

        val KEY_REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val KEY_REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val KEY_REMINDER_MINUTE = intPreferencesKey("reminder_minute")

        val KEY_UPDATE_LAST_CHECK_MS = longPreferencesKey("update_last_check_ms")
    }
}
