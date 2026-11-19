package cz.dxffinder

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import cz.dxffinder.data.ConnectionSettings
import cz.dxffinder.data.SettingsStore
import cz.dxffinder.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val current = SettingsStore(this).read()
        binding.serverEdit.setText(current.server)
        binding.shareEdit.setText(current.share)
        binding.pathEdit.setText(current.basePath)
        binding.domainEdit.setText(current.domain)
        binding.userEdit.setText(current.username)
        binding.passwordEdit.setText(current.password)

        binding.saveButton.setOnClickListener {
            val server = binding.serverEdit.text?.toString()?.trim().orEmpty()
            val share = binding.shareEdit.text?.toString()?.trim().orEmpty()
            if (server.isBlank() || share.isBlank()) {
                Toast.makeText(this, "Server a SMB share jsou povinné.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            SettingsStore(this).save(
                ConnectionSettings(
                    server, share,
                    binding.pathEdit.text?.toString()?.trim().orEmpty(),
                    binding.domainEdit.text?.toString()?.trim().orEmpty(),
                    binding.userEdit.text?.toString()?.trim().orEmpty(),
                    binding.passwordEdit.text?.toString().orEmpty()
                )
            )
            Toast.makeText(this, "Nastavení uloženo.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
