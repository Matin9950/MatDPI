package me.codeshare.shroudly

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/*
 * MatVpn is Persian-only (fa-IR). Every activity, service and notice uses
 * the same Persian locale and right-to-left layout, regardless of the phone's
 * system language.
 */
object Lang {
    private const val PREFS = "settings"
    private const val KEY = "language"

    /* The only supported app language. */
    fun tags(ctx: Context): Array<String> = ctx.resources.getStringArray(R.array.language_tags)
    fun names(ctx: Context): Array<String> = ctx.resources.getStringArray(R.array.language_names)

    /* MatVpn always uses Persian (Iran). */
    @Suppress("UNUSED_PARAMETER")
    fun chosen(ctx: Context): String = "fa-IR"

    @Suppress("UNUSED_PARAMETER")
    fun set(ctx: Context, tag: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags("fa-IR")
        } else {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, "fa-IR").apply()
        }
        Locale.setDefault(Locale.forLanguageTag("fa-IR"))
    }

    /* Every screen gets Persian text and RTL direction, even on a non-Persian phone. */
    fun wrap(base: Context): Context = try { spoken(base) } catch (_: Exception) { base }

    private fun spoken(base: Context): Context {
        val locale = Locale.forLanguageTag("fa-IR")
        if (Locale.getDefault() != locale) Locale.setDefault(locale)
        val conf = Configuration(base.resources.configuration)
        conf.setLocale(locale)
        conf.setLayoutDirection(locale)
        return base.createConfigurationContext(conf)
    }

}
