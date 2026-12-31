package common.util.platform

import android.content.Context
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformUtilsTest {

    private val context = mockk<Context>()
    private lateinit var defaultLocale: Locale

    @BeforeTest
    fun setUp() {
        defaultLocale = Locale.getDefault()
        mockkStatic(LocaleManagerCompat::class)
        every { context.applicationContext } returns context
        initPlatformUtils(context)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        unmockkStatic(LocaleManagerCompat::class)
    }

    @Test
    fun `country comes from the phone's locales, not the app's language`() {
        Locale.setDefault(Locale.forLanguageTag("fr-FR"))
        givenPhoneLocales("en-GB")

        assertEquals("GB", PlatformUtils.getUserCountry())
    }

    @Test
    fun `country is taken from the first phone locale that has one`() {
        givenPhoneLocales("eo", "pt-BR", "en-US")

        assertEquals("BR", PlatformUtils.getUserCountry())
    }

    @Test
    fun `country is empty when no phone locale has one`() {
        Locale.setDefault(Locale.forLanguageTag("fr-FR"))
        givenPhoneLocales("eo")

        assertEquals("", PlatformUtils.getUserCountry())
    }

    @Test
    fun `locale still follows the app's language`() {
        Locale.setDefault(Locale.forLanguageTag("fr-FR"))
        givenPhoneLocales("en-GB")

        assertEquals("fr-FR", PlatformUtils.getLocale())
    }

    private fun givenPhoneLocales(vararg tags: String) {
        val locales = mockk<LocaleListCompat> {
            every { size() } returns tags.size
            tags.forEachIndexed { index, tag -> every { this@mockk[index] } returns Locale.forLanguageTag(tag) }
        }
        every { LocaleManagerCompat.getSystemLocales(context) } returns locales
    }
}
