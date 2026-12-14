package app.yorin.cloudstream.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryParserTest {
    @Test
    fun parsesRepoJson() {
        val repo = RepositoryParser.parseRepo(
            """{"name":"Demo","description":"d","manifestVersion":1,"pluginLists":["https://demo.test/plugins.json","plugins2.json"],"iconUrl":"https://demo.test/i.png"}"""
        )!!
        assertEquals("Demo", repo.name)
        assertEquals("d", repo.description)
        assertEquals(1, repo.manifestVersion)
        assertEquals(listOf("https://demo.test/plugins.json", "plugins2.json"), repo.pluginLists)
        assertEquals("https://demo.test/i.png", repo.iconUrl)
    }

    @Test
    fun repoJsonWithoutPluginListsIsNotACloudStreamRepo() {
        assertNull(RepositoryParser.parseRepo("""{"name":"x"}"""))
        assertNull(RepositoryParser.parseRepo("[]"))
        assertNull(RepositoryParser.parseRepo("not json"))
        assertNull(RepositoryParser.parseRepo(""))
    }

    @Test
    fun parsesPluginEntries() {
        val plugins = RepositoryParser.parsePlugins(
            """[
              {"name":"One","internalName":"OneProvider","url":"https://demo.test/One.cs3","version":4,"apiVersion":1,"status":1,
               "authors":["a","b"],"description":"desc","tvTypes":["Movie","TvSeries"],"language":"en","iconUrl":"https://demo.test/1.png",
               "fileSize":1234,"fileHash":"sha256-abcDEF","repositoryUrl":"https://demo.test/src"},
              {"internalName":"Minimal","url":"Minimal.cs3"},
              {"name":"No url","internalName":"Broken"},
              {"name":"No internal name","url":"x.cs3"},
              "garbage"
            ]"""
        )
        assertEquals(listOf("OneProvider", "Minimal"), plugins.map { it.internalName })
        val one = plugins[0]
        assertEquals("One", one.name)
        assertEquals(4, one.version)
        assertEquals(listOf("Movie", "TvSeries"), one.tvTypes)
        assertEquals(listOf("a", "b"), one.authors)
        assertEquals(1234L, one.fileSize)
        assertEquals("sha256-abcDEF", one.fileHash)
        val minimal = plugins[1]
        assertEquals("Minimal", minimal.name)
        assertEquals(1, minimal.status)
        assertEquals(emptyList<String>(), minimal.tvTypes)
        assertNull(minimal.fileHash)
    }

    @Test
    fun cs3DetectionIgnoresQueryAndCase() {
        fun p(url: String) = SitePlugin(url, 1, 1, 1, "n", "n", emptyList(), null, null, emptyList(), null, null, null, null)
        assertTrue(RepositoryParser.isCs3(p("https://x.test/A.cs3")))
        assertTrue(RepositoryParser.isCs3(p("https://x.test/A.CS3?raw=1")))
        assertFalse(RepositoryParser.isCs3(p("https://x.test/A.zip")))
        assertFalse(RepositoryParser.isCs3(p("https://x.test/A.js")))
    }

    @Test
    fun normalizesRepositoryLinks() {
        assertEquals("https://a.test/repo.json", RepositoryParser.normalizeUrl(" https://a.test/repo.json "))
        assertEquals("https://a.test/repo.json", RepositoryParser.normalizeUrl("cloudstreamrepo://a.test/repo.json"))
        assertNull(RepositoryParser.normalizeUrl("ftp://a.test/repo.json"))
        assertNull(RepositoryParser.normalizeUrl("abc"))
    }

    @Test
    fun resolvesRelativeUrls() {
        assertEquals("https://a.test/dir/plugins.json", RepositoryParser.resolve("https://a.test/dir/repo.json", "plugins.json"))
        assertEquals("https://b.test/p.json", RepositoryParser.resolve("https://a.test/dir/repo.json", "https://b.test/p.json"))
        assertEquals("https://a.test/p.json", RepositoryParser.resolve("https://a.test/dir/repo.json", "/p.json"))
    }

    @Test
    fun comparesHashesInEitherNotation() {
        assertTrue(RepositoryParser.sameHash("sha256-ABCdef", "abcdef"))
        assertTrue(RepositoryParser.sameHash("abcdef", "ABCDEF"))
        assertFalse(RepositoryParser.sameHash("sha256-abcdef", "abcdee"))
    }
}
