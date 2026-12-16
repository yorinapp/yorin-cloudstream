package android.os

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Extension libraries read the system's locales for every request (their Accept-Language). */
class LocaleListTest {
    @Test
    fun theDefaultIsTheJvmsLocale() {
        val list = LocaleList.getDefault()
        assertEquals(1, list.size())
        assertEquals(Locale.getDefault(), list.get(0))
    }

    @Test
    fun languageTags() {
        val list = LocaleList.forLanguageTags("en-US,fr")
        assertEquals(2, list.size())
        assertEquals(Locale.forLanguageTag("fr"), list.get(1))
        assertEquals("en-US,fr", list.toLanguageTags())
        assertEquals(0, LocaleList.getEmptyLocaleList().size())
    }
}
