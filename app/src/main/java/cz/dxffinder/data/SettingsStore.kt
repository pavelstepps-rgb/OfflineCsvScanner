package cz.dxffinder.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SettingsStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "smb_settings",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun read() = ConnectionSettings(
        server = prefs.getString("server", "ctibor") ?: "ctibor",
        share = prefs.getString("share", "DATA") ?: "DATA",
        basePath = prefs.getString("basePath", "PLAZMA/AKTUALNI") ?: "PLAZMA/AKTUALNI",
        domain = prefs.getString("domain", "") ?: "",
        username = prefs.getString("username", "") ?: "",
        password = prefs.getString("password", "") ?: ""
    )

    fun save(settings: ConnectionSettings) {
        prefs.edit()
            .putString("server", settings.server)
            .putString("share", settings.share)
            .putString("basePath", settings.basePath)
            .putString("domain", settings.domain)
            .putString("username", settings.username)
            .putString("password", settings.password)
            .apply()
    }
}
