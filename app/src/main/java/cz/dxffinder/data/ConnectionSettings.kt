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
        val cleanPath = basePath.trim('/').replace("\\", "/")
        return "smb://$server/${share.trim('/')}/" +
            (if (cleanPath.isBlank()) "" else "$cleanPath/")
    }

    fun displayPath(): String =
        "\\\\$server\\${share}\\${basePath.replace("/", "\\").trim('\\')}"
}
