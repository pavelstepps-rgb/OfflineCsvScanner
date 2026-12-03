package cz.dxffinder.data

import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties

class SMBRepository(private val settingsStore: SettingsStore) {
    private fun context(): CIFSContext {
        val props = Properties().apply {
            setProperty("jcifs.smb.client.minVersion", "SMB2")
            setProperty("jcifs.smb.client.maxVersion", "SMB311")
            setProperty("jcifs.smb.client.soTimeout", "30000")
            setProperty("jcifs.netbios.cachePolicy", "0")
            setProperty("jcifs.smb.client.dfs.disabled", "false")
        }
        val base = BaseContext(PropertyConfiguration(props))
        val s = settingsStore.read()
        return if (s.username.isBlank()) base
        else base.withCredentials(NtlmPasswordAuthenticator(s.domain, s.username, s.password))
    }

    suspend fun testConnection(): String = withContext(Dispatchers.IO) {
        val settings = settingsStore.read()
        val root = SmbFile(settings.rootUrl(), context())
        if (!root.exists()) throw IllegalStateException("Složka neexistuje nebo není dostupná: ${settings.displayPath()}")
        if (!root.isDirectory) throw IllegalStateException("Zadaná cesta není složka: ${settings.displayPath()}")
        root.listFiles() // Ověří také oprávnění k výpisu složky.
        "Připojení SMB je funkční. Složka: ${settings.displayPath()}"
    }

    suspend fun searchDxf(query: String): List<DxfFile> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "Zadejte část názvu souboru." }
        val root = SmbFile(settingsStore.read().rootUrl(), context())
        if (!root.exists()) throw IllegalStateException("Síťová složka není dostupná: ${root.url}")
        val found = mutableListOf<DxfFile>()
        val visited = HashSet<String>()
        fun walk(folder: SmbFile, depth: Int) {
            if (depth > 30 || !visited.add(folder.canonicalPath)) return
            val children = folder.listFiles()
            for (child in children) {
                try {
                    if (child.isDirectory) walk(child, depth + 1)
                    else if (child.name.endsWith(".dxf", true) &&
                        child.name.contains(query.trim(), ignoreCase = true)) {
                        found += DxfFile(child.name.removeSuffix("/"), child.url.toString(), child.path)
                    }
                } catch (_: Exception) {
                    // A protected/unavailable subfolder must not stop the rest of the search.
                }
            }
        }
        walk(root, 0)
        found.distinctBy { it.url }.sortedBy { it.name.lowercase() }
    }

    suspend fun readFile(file: DxfFile): ByteArray = withContext(Dispatchers.IO) {
        val smb = SmbFile(file.url, context())
        smb.inputStream.use { it.readBytes() }
    }
}
