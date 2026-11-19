package cz.dxffinder

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import cz.dxffinder.data.DxfFile
import cz.dxffinder.data.HistoryStore
import cz.dxffinder.data.SettingsStore
import cz.dxffinder.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val viewModel: SearchViewModel by viewModels()
    private lateinit var adapter: FileAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        adapter = FileAdapter(::openFile)
        binding.resultsList.layoutManager = LinearLayoutManager(this)
        binding.resultsList.adapter = adapter
        binding.pathText.text = SettingsStore(this).read().displayPath()

        binding.searchButton.setOnClickListener {
            viewModel.search(binding.queryEdit.text?.toString().orEmpty())
        }
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.historyButton.setOnClickListener { showHistory() }

        lifecycleScope.launch {
            viewModel.results.collect { adapter.submit(it) }
        }
        lifecycleScope.launch {
            viewModel.status.collect { binding.statusText.text = it }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) binding.pathText.text = SettingsStore(this).read().displayPath()
    }

    private fun showHistory() {
        val history = HistoryStore(this).read()
        if (history.isEmpty()) {
            binding.statusText.text = "Historie je prázdná."
            return
        }
        adapter.submit(history)
        binding.statusText.text = "Historie – posledních ${history.size} otevřených výkresů"
    }

    private fun openFile(file: DxfFile) {
        startActivity(Intent(this, DxfViewerActivity::class.java).apply {
            putExtra(DxfViewerActivity.EXTRA_NAME, file.name)
            putExtra(DxfViewerActivity.EXTRA_URL, file.url)
            putExtra(DxfViewerActivity.EXTRA_PATH, file.path)
        })
    }
}
