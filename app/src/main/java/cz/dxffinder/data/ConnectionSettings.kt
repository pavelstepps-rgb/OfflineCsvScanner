package cz.dxffinder.data

data class ConnectionSettings(
    val server: String = "ctibor",
    val share: String = "DATA",
    val basePath: String = "PLAZMA/AKTUALNI",
    val domain: String = "",
    val username: String = "",
    val password: String = ""
) {
    fun rootUrl(): String {
        val cleanServer = server.trim().trim('\\', '/')
        val cleanShare = share.trim().trim('\\', '/')
        val cleanPath = basePath.trim().replace("\\", "/").trim('/')
        require(cleanServer.isNotBlank()) { "V cestě chybí název serveru." }
        require(cleanShare.isNotBlank()) { "V cestě chybí SMB sdílení." }
        val suffix = if (cleanPath.isBlank()) "" else "$cleanPath/"
        return "smb://$cleanServer/$cleanShare/$suffix"
    }

    fun displayPath(): String = "\\\\${server.trim('\\', '/')}\\${share.trim('\\', '/')}" +
        if (basePath.isBlank()) "" else "\\${basePath.replace("/", "\\").trim('\\')}"

    companion object {
        fun fromNetworkPath(rawPath: String, domain: String = "", username: String = "", password: String = ""): ConnectionSettings {
            var value = rawPath.trim()
            require(value.isNotBlank()) { "Zadejte síťovou cestu." }
            value = value.replace(Regex("(?i)^smb://"), "").replace('\\', '/').trim('/')
            val parts = value.split('/').filter { it.isNotBlank() }
            require(parts.size >= 2) { "Cesta musí obsahovat server a sdílení, např. \\\\ctibor\\DATA\\PLAZMA\\AKTUALNI" }
            return ConnectionSettings(parts[0], parts[1], parts.drop(2).joinToString("/"), domain.trim(), username.trim(), password)
        }
    }
}
