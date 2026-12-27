package app.brickcraft.companion.bundle

/** A row of BrickCraft's list of bundles (BUNDLES.md). */
data class ListedBundle(val id: String, val name: String, val about: String, val url: String)

private val WORD = Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]*")

/** Whether it is a `.brick` of a GitHub release: nothing else is downloaded. */
fun isBrickUrl(url: String): Boolean {
    if (!url.startsWith("https://github.com/")) return false
    val p = url.removePrefix("https://github.com/").split('/')
    return p.size == 6 && p.all { WORD.matches(it) } && p[2] == "releases" && (p[3] == "download" || p[3] == "latest" && p[4] == "download") && p[5].endsWith(".brick")
}

/** "owner/name" of a pasted link to a GitHub repository, or to any page of it. */
fun githubRepo(link: String): String? {
    val l = link.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.")
    if (!l.startsWith("github.com/")) return null
    val p = l.removePrefix("github.com/").substringBefore('?').substringBefore('#').split('/').filter { it.isNotEmpty() }
    if (p.size < 2) return null
    val name = p[1].removeSuffix(".git")
    return if (WORD.matches(p[0]) && WORD.matches(name)) "${p[0]}/$name" else null
}

private val LINK = Regex("\\[([^\\]]*)]\\(([^)]*)\\)")

/** The rows of a Markdown table that link to a `.brick`: name, what it is, link. */
fun readBundleList(md: String): List<ListedBundle> = md.lineSequence().map { it.trim() }.filter { it.startsWith("|") }.mapNotNull { row ->
    val url = LINK.findAll(row).map { it.groupValues[2].trim() }.firstOrNull(::isBrickUrl) ?: return@mapNotNull null
    val cells = row.removePrefix("|").split('|').map { c -> LINK.replace(c) { it.groupValues[1] }.replace("**", "").trim() }
    ListedBundle(url.substringAfterLast('/').removeSuffix(".brick"), cells[0], cells.getOrElse(1) { "" }, url)
}.toList()
