package com.shrey.reelvault.core

/** A shared Instagram reel link, reduced to what identifies it. */
data class ReelLink(val shortcode: String) {
    val normalizedUrl: String get() = "https://www.instagram.com/reel/$shortcode/"
}

sealed interface LinkParse {
    data class Ok(val link: ReelLink) : LinkParse
    /** A recognised link we can't save yet (YouTube Shorts, IG posts, profiles). */
    data class Unsupported(val reason: String) : LinkParse
    data object NoLink : LinkParse
}

object ReelLinkParser {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    // instagram.com/reel/CODE, /reels/CODE, /<user>/reel/CODE, /tv/CODE; with or without www./m.
    private val reelRegex = Regex(
        """^https?://(?:www\.|m\.)?instagram\.com/(?:[A-Za-z0-9._]+/)?(?:reels?|tv)/([A-Za-z0-9_-]{5,40})""",
        RegexOption.IGNORE_CASE,
    )
    private val postRegex = Regex(
        """^https?://(?:www\.|m\.)?instagram\.com/(?:[A-Za-z0-9._]+/)?p/([A-Za-z0-9_-]{5,40})""",
        RegexOption.IGNORE_CASE,
    )

    /** Instagram shares arrive as bare URLs or as text with a URL inside it. */
    fun parse(sharedText: String?): LinkParse {
        if (sharedText.isNullOrBlank()) return LinkParse.NoLink
        val urls = urlRegex.findAll(sharedText).map { it.value.trimEnd('.', ',', ')', ']') }.toList()
        if (urls.isEmpty()) return LinkParse.NoLink
        for (url in urls) {
            reelRegex.find(url)?.let { return LinkParse.Ok(ReelLink(it.groupValues[1])) }
        }
        for (url in urls) {
            // Instagram uses /p/ for reels shared from some surfaces, and the page
            // serves the same media either way, so treat it as a reel.
            postRegex.find(url)?.let { return LinkParse.Ok(ReelLink(it.groupValues[1])) }
        }
        val first = urls.first().lowercase()
        return when {
            "youtube.com/shorts" in first || "youtu.be" in first ->
                LinkParse.Unsupported("YouTube Shorts aren't supported yet. Only Instagram reels for now.")
            "instagram.com" in first ->
                LinkParse.Unsupported("That Instagram link isn't a reel.")
            else -> LinkParse.Unsupported("Only Instagram reel links can be saved.")
        }
    }
}
