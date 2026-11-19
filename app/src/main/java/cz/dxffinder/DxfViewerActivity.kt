package cz.dxffinder

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import cz.dxffinder.data.DxfFile
import cz.dxffinder.data.HistoryStore
import cz.dxffinder.data.SMBRepository
import cz.dxffinder.data.SettingsStore
import cz.dxffinder.databinding.ActivityViewerBinding
import cz.dxffinder.dxf.DxfParser
import kotlinx.coroutines.launch
import java.util.Locale

class DxfViewerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityViewerBinding
    private var measureEnabled = false

    companion object {
        const val EXTRA_NAME = "name"
        const val EXTRA_URL = "url"
        const val EXTRA_PATH = "path"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val file = DxfFile(
            intent.getStringExtra(EXTRA_NAME) ?: "výkres.dxf",
            intent.getStringExtra(EXTRA_URL) ?: "",
            intent.getStringExtra(EXTRA_PATH) ?: ""
        )
        binding.viewerFileName.text = file.name
        binding.fullPath.text = file.path

        binding.fitButton.setOnClickListener { binding.dxfCanvas.fitToScreen() }
        binding.measureButton.setOnClickListener {
            measureEnabled = !measureEnabled
            binding.dxfCanvas.setMeasureMode(measureEnabled)
            binding.measureButton.text = if (measureEnabled) "Ukončit měření" else "Měřit"
            binding.measurementText.text = if (measureEnabled) "Klepněte na první a druhý bod" else "Měření vypnuto"
        }
        binding.dxfCanvas.onMeasurementChanged = { mm ->
            binding.measurementText.text = if (mm == null) "Vyberte dva body pro měření"
            else String.format(Locale("cs", "CZ"), "Vzdálenost: %.2f mm", mm)
        }

        lifecycleScope.launch {
            try {
                binding.measurementText.text = "Načítám DXF ze síťové složky…"
                val bytes = SMBRepository(SettingsStore(this@DxfViewerActivity)).readFile(file)
                val model = DxfParser.parse(bytes)
                binding.dxfCanvas.setModel(model)
                HistoryStore(this@DxfViewerActivity).add(file)
                binding.drawingInfo.text = String.format(
                    Locale("cs", "CZ"),
                    "Rozměry: %.2f × %.2f mm   •   Entit: %d   •   Jednotky: %s",
                    model.widthMm(), model.heightMm(), model.entityCount, model.unitName
                ) + "\n" + model.parserNote
                binding.measurementText.text = "Výkres načten • Měřit lze po zapnutí tlačítka"
            } catch (e: Exception) {
                binding.measurementText.text = "Chyba při načítání: ${e.message}"
                Toast.makeText(this@DxfViewerActivity, e.message ?: "Chyba DXF", Toast.LENGTH_LONG).show()
            }
        }
    }
}
