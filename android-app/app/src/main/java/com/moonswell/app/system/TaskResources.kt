package com.moonswell.app.system

import android.content.Context
import android.content.res.Resources
import com.moonswell.app.data.AppLanguage
import com.moonswell.app.data.AppSettingsRepository
import com.moonswell.app.ui.i18n.AppLocaleManager
import java.util.Locale

/** Only text and plurals. Keep the service context for windows, permissions and display geometry. */
internal val Context.taskResources: Resources
    get() = taskResourcesFor(this, AppSettingsRepository.loadedLanguage)

private data class TaskStrings(val locale: Locale, val resources: Resources)
@Volatile private var cached: TaskStrings? = null

internal fun taskResourcesFor(base: Context, language: AppLanguage?): Resources {
    if (language == null) return base.resources
    val desired = if (language == AppLanguage.SYSTEM) {
        AppLocaleManager.systemAppLocale(base)
    } else Locale.forLanguageTag(language.bcp47Tag)
    if (base.resources.configuration.locales[0] == desired) return base.resources
    val app = base.applicationContext
    if (app.resources.configuration.locales[0] == desired) return app.resources
    cached?.takeIf { it.locale == desired && it.resources.configuration.locales[0] == desired }
        ?.let { return it.resources }
    return AppLocaleManager.createLocalizedResources(app, language).also {
        cached = TaskStrings(desired, it)
    }
}
