package cz.dxffinder

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import cz.dxffinder.data.ConnectionSettings
import cz.dxffinder.data.SMBRepository
import cz.dxffinder.data.SettingsStore
import cz.dxffinder.databinding.ActivitySettingsBinding
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var settingsStore: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        settingsStore = SettingsStore(this)
        val current = settingsStore.read()
        binding.networkPathEdit.setText(current.displayPath())
        binding.domainEdit.setText(current.domain)
        binding.userEdit.setText(current.username)
        binding.passwordEdit.setText(current.password)

        binding.saveButton.setOnClickListener {
            val settings = readForm() ?: return@setOnClickListener
            settingsStore.save(settings)
            Toast.makeText(this, "Nastavení SMB bylo uloženo.", Toast.LENGTH_SHORT).show()
            finish()
        }

        binding.testConnectionButton.setOnClickListener {
            val settings = readForm() ?: return@setOnClickListener
            settingsStore.save(settings)
            setBusy(true)
            binding.connectionStatus.text = "Ověřuji připojení k SMB…"
            lifecycleScope.launch {
                try {
                    binding.connectionStatus.text = SMBRepository(settingsStore).testConnection()
                } catch (e: Exception) {
                    binding.connectionStatus.text = "Připojení se nezdařilo: ${e.message ?: "neznámá chyba"}"
                } finally { setBusy(false) }
            }
        }
    }

    private fun readForm(): ConnectionSettings? = try {
        ConnectionSettings.fromNetworkPath(
            binding.networkPathEdit.text?.toString().orEmpty(),
            binding.domainEdit.text?.toString().orEmpty(),
            binding.userEdit.text?.toString().orEmpty(),
            binding.passwordEdit.text?.toString().orEmpty()
        )
    } catch (e: IllegalArgumentException) {
        binding.connectionStatus.text = e.message
        null
    }

    private fun setBusy(busy: Boolean) {
        binding.testConnectionButton.isEnabled = !busy
        binding.saveButton.isEnabled = !busy
        binding.testConnectionButton.text = if (busy) "Testuji…" else "Otestovat připojení"
    }
}
