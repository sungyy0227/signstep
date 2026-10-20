package com.koreansignswipe.architecture

internal object ArchitectureRules {
    private val qualifiedName = Regex("[A-Za-z_][A-Za-z_0-9]*(?:\\.[A-Za-z_][A-Za-z_0-9]*)+")
    private val forbiddenDomain = listOf("android.", "androidx.", "dagger.", "javax.inject.",
        "org.json.", "com.google.gson.", "kotlinx.serialization.", "com.koreansignswipe.data.",
        "com.koreansignswipe.ui.", "com.koreansignswipe.bootstrap.")

    fun domainViolations(source: String): List<String> = names(source).filter { name ->
        forbiddenDomain.any(name::startsWith) || name == "com.koreansignswipe.R" ||
            name.startsWith("com.koreansignswipe.R.")
    }

    fun uiViolations(source: String): List<String> {
        val code = codeOnly(source)
        val forbidden = listOf("com.koreansignswipe.data.", "androidx.room.", "androidx.media3.",
            "android.media.", "ExoPlayer.", "System.currentTimeMillis", "System.nanoTime",
            "Instant.now", "java.time.Instant.now", "Calendar.getInstance")
        val violations = qualifiedName.findAll(code).map { it.value }.filter { name ->
            forbidden.any(name::startsWith)
        }.toMutableList()
        if (Regex("\\bGlobalScope\\b").containsMatchIn(code)) violations += "GlobalScope"
        if (Regex("\\bDate\\s*\\(\\s*\\)").containsMatchIn(code)) violations += "Date()"
        return violations
    }

    private fun names(source: String): List<String> = qualifiedName.findAll(codeOnly(source)).map { it.value }.toList()

    // Preserve code while ignoring comments/strings, including nested Kotlin comments.
    private fun codeOnly(source: String): String {
        val result = StringBuilder()
        var i = 0
        while (i < source.length) {
            when {
                source.startsWith("//", i) -> {
                    while (i < source.length && source[i] != '\n') i++
                    result.append('\n')
                }
                source.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < source.length && depth > 0) {
                        when {
                            source.startsWith("/*", i) -> { depth++; i += 2 }
                            source.startsWith("*/", i) -> { depth--; i += 2 }
                            else -> i++
                        }
                    }
                    result.append(' ')
                }
                source.startsWith("\"\"\"", i) -> {
                    val end = source.indexOf("\"\"\"", i + 3)
                    i = if (end < 0) source.length else end + 3
                    result.append(' ')
                }
                source[i] == '"' || source[i] == '\'' -> {
                    val quote = source[i++]
                    while (i < source.length) {
                        if (source[i] == '\\') i += 2
                        else if (source[i++] == quote) break
                    }
                    result.append(' ')
                }
                else -> result.append(source[i++])
            }
        }
        return result.toString()
    }
}
