package com.shrey.reelvault

import com.google.common.truth.Truth.assertThat
import com.shrey.reelvault.core.Categories
import com.shrey.reelvault.core.Hashtags
import com.shrey.reelvault.core.LinkParse
import com.shrey.reelvault.core.ReelLinkParser
import com.shrey.reelvault.core.RuleCategorizer
import org.junit.Test

class ReelLinkParserTest {
    private fun code(text: String) = (ReelLinkParser.parse(text) as LinkParse.Ok).link.shortcode

    @Test fun plainReelUrl() = assertThat(code("https://www.instagram.com/reel/DgN6x6TA1cc/")).isEqualTo("DgN6x6TA1cc")
    @Test fun shareUrlWithTracking() = assertThat(code("https://www.instagram.com/reel/DgN6x6TA1cc/?igsh=MWx0eTZ4bXJ1")).isEqualTo("DgN6x6TA1cc")
    @Test fun userScopedUrl() = assertThat(code("https://www.instagram.com/natgeo/reel/DgN6x6TA1cc/")).isEqualTo("DgN6x6TA1cc")
    @Test fun reelsPlural() = assertThat(code("https://instagram.com/reels/C1a-b_c2D3")).isEqualTo("C1a-b_c2D3")
    @Test fun mobileHost() = assertThat(code("http://m.instagram.com/reel/ABCDE12345")).isEqualTo("ABCDE12345")
    @Test fun postLinkTreatedAsReel() = assertThat(code("https://www.instagram.com/p/Cxyz12345/")).isEqualTo("Cxyz12345")
    @Test fun textAroundUrl() = assertThat(code("Check this out! https://www.instagram.com/reel/DgN6x6TA1cc/?igsh=x, so good")).isEqualTo("DgN6x6TA1cc")

    @Test fun sameReelNormalizesTheSame() {
        val a = (ReelLinkParser.parse("https://instagram.com/natgeo/reel/DgN6x6TA1cc?utm=1") as LinkParse.Ok).link
        val b = (ReelLinkParser.parse("https://www.instagram.com/reel/DgN6x6TA1cc/") as LinkParse.Ok).link
        assertThat(a.normalizedUrl).isEqualTo(b.normalizedUrl)
    }

    @Test fun youtubeShortsUnsupported() {
        assertThat(ReelLinkParser.parse("https://youtube.com/shorts/abc123")).isInstanceOf(LinkParse.Unsupported::class.java)
    }
    @Test fun profileUnsupported() {
        assertThat(ReelLinkParser.parse("https://www.instagram.com/natgeo/")).isInstanceOf(LinkParse.Unsupported::class.java)
    }
    @Test fun otherSiteUnsupported() {
        assertThat(ReelLinkParser.parse("https://example.com/reel/abcdef")).isInstanceOf(LinkParse.Unsupported::class.java)
    }
    @Test fun noLink() {
        assertThat(ReelLinkParser.parse("just text")).isEqualTo(LinkParse.NoLink)
        assertThat(ReelLinkParser.parse(null)).isEqualTo(LinkParse.NoLink)
    }
}

class HashtagsTest {
    @Test fun extractsNormalizedDistinct() {
        assertThat(Hashtags.extract("Love this #Kitchen idea! #kitchen #HomeDecor, #2024 #modular_kitchen"))
            .containsExactly("kitchen", "homedecor", "modular_kitchen").inOrder()
    }
    @Test fun unicodeTags() { assertThat(Hashtags.extract("#खाना #café")).containsExactly("खाना", "café") }
    @Test fun none() = assertThat(Hashtags.extract(null)).isEmpty()
}

class RuleCategorizerTest {
    @Test fun interiorFromCaptionAndTags() {
        val cap = "Amazing modern kitchen designs with smart storage solutions #interiordesign #homedecor"
        assertThat(RuleCategorizer.classify(cap, Hashtags.extract(cap), null)).isEqualTo("Interior Design")
    }
    @Test fun programming() {
        val cap = "3 Kotlin tricks every Android developer should know #coding #kotlin"
        assertThat(RuleCategorizer.classify(cap, Hashtags.extract(cap), null)).isEqualTo("Programming")
    }
    @Test fun travel() {
        val cap = "Puerto Rico's blend of cultures is sparking renewed interest in the Caribbean island. #travel"
        assertThat(RuleCategorizer.classify(cap, Hashtags.extract(cap), null)).isEqualTo("Travel")
    }
    @Test fun lowConfidenceIsOther() {
        assertThat(RuleCategorizer.classify("wow", emptyList(), null)).isEqualTo(Categories.OTHER)
        assertThat(RuleCategorizer.classify(null, emptyList(), null)).isEqualTo(Categories.OTHER)
    }
}

class DesktopSiteUaTest {
    @Test fun keepsChromeVersionDropsMobileAndWebView() {
        val wv = "Mozilla/5.0 (Linux; Android 16; sdk_gphone64_arm64 Build/BP22; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/138.0.7204.63 Mobile Safari/537.36"
        val ua = com.shrey.reelvault.fetch.ReelExtractor.desktopSiteUserAgent(wv)
        assertThat(ua).contains("Chrome/138.0.7204.63")
        assertThat(ua).doesNotContain("Mobile")
        assertThat(ua).doesNotContain("wv")
    }
}

class RealCaptionCategoryTest {
    private fun cat(c: String) = RuleCategorizer.classify(c, Hashtags.extract(c), null)
    @Test fun thanksgivingIsFood() = assertThat(cat("Ever wondered where your Thanksgiving meal comes from? This is where common staples are grown in the U.S., according to data from the USDA, National Agricultural Statistics Service.")).isEqualTo("Food")
    @Test fun langursAreNature() = assertThat(cat("Gee's golden langurs are anything but camera-shy. These canopy dwellers are featured among our 25 Pictures of the Year.")).isEqualTo("Nature")
    @Test fun nationalParkIsNature() = assertThat(cat("Much of the land in Cape Froward, Chile, is untamed and it's set to remain that way when it becomes the 19th national park in Patagonia's Route of Parks.")).isEqualTo("Nature")
}

class MediaBlockTest {
    private fun blocked(url: String) = java.net.URI(url).let { com.shrey.reelvault.fetch.ReelExtractor.isMediaRequest(it.host, it.path) }
    @Test fun blocksCdnVideo() = assertThat(blocked("https://instagram.fbho3-4.fna.fbcdn.net/o1/v/t2/f2/m86/AQOt.mp4?_nc_cat=100&bytestart=0")).isTrue()
    @Test fun blocksCdnAudio() = assertThat(blocked("https://scontent.cdninstagram.com/v/t16/abc.m4a")).isTrue()
    @Test fun keepsPageScripts() = assertThat(blocked("https://static.cdninstagram.com/rsrc.php/v4/yX/r/abc.js")).isFalse()
    @Test fun keepsPageItself() = assertThat(blocked("https://www.instagram.com/reel/DgN6x6TA1cc/")).isFalse()
    @Test fun ignoresOtherHosts() = assertThat(blocked("https://example.com/video.mp4")).isFalse()
}
