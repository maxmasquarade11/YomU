package eu.kanade.tachiyomi.ui.setting.controllers

import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.preference.DEVICE_BATTERY_NOT_LOW
import eu.kanade.tachiyomi.data.preference.DEVICE_CHARGING
import eu.kanade.tachiyomi.data.preference.DEVICE_ONLY_ON_WIFI
import eu.kanade.tachiyomi.data.preference.DelayedLibrarySuggestionsJob
import eu.kanade.tachiyomi.data.preference.MANGA_HAS_UNREAD
import eu.kanade.tachiyomi.data.preference.MANGA_NON_COMPLETED
import eu.kanade.tachiyomi.data.preference.MANGA_NON_READ
import eu.kanade.tachiyomi.data.preference.changesIn
import eu.kanade.tachiyomi.data.updater.clampCustomLibraryUpdateHours
import eu.kanade.tachiyomi.ui.category.CategoryController
import eu.kanade.tachiyomi.ui.library.LibraryPresenter
import eu.kanade.tachiyomi.ui.library.display.TabbedLibraryDisplaySheet
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.bindTo
import eu.kanade.tachiyomi.ui.setting.defaultValue
import eu.kanade.tachiyomi.ui.setting.intListPreference
import eu.kanade.tachiyomi.ui.setting.multiSelectListPreferenceMat
import eu.kanade.tachiyomi.ui.setting.onChange
import eu.kanade.tachiyomi.ui.setting.onClick
import eu.kanade.tachiyomi.ui.setting.preference
import eu.kanade.tachiyomi.ui.setting.preferenceCategory
import eu.kanade.tachiyomi.ui.setting.switchPreference
import eu.kanade.tachiyomi.ui.setting.triStateListPreference
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.withUIContext
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import android.R as AR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.GetCategories
import yokai.domain.manga.interactor.GetLibraryManga
import yokai.domain.ui.UiPreferences
import yokai.i18n.*
import yokai.util.lang.getString
import eu.kanade.tachiyomi.data.preference.PreferenceKeys as Keys
import eu.kanade.tachiyomi.ui.setting.summaryMRes as summaryRes
import eu.kanade.tachiyomi.ui.setting.titleMRes as titleRes

class SettingsLibraryController : SettingsLegacyController() {

    private val getLibraryManga: GetLibraryManga by injectLazy()
    private val getCategories: GetCategories by injectLazy()

    private val uiPreferences: UiPreferences by injectLazy()

    override fun setupPreferenceScreen(screen: PreferenceScreen) = screen.apply {
        titleRes = MR.strings.library
        preferenceCategory {
            titleRes = MR.strings.general
            switchPreference {
                key = Keys.removeArticles
                titleRes = MR.strings.sort_by_ignoring_articles
                summaryRes = MR.strings.when_sorting_ignore_articles
                defaultValue = false
            }

            switchPreference {
                key = Keys.showLibrarySearchSuggestions
                titleRes = MR.strings.search_suggestions
                summaryRes = MR.strings.search_tips_show_periodically

                onChange {
                    it as Boolean
                    if (it) {
                        launchIO {
                            LibraryPresenter.setSearchSuggestion(preferences, getLibraryManga, Injekt.get())
                        }
                    } else {
                        DelayedLibrarySuggestionsJob.setupTask(context, false)
                        preferences.librarySearchSuggestion().set("")
                    }
                    true
                }
            }

            preference {
                key = "library_display_options"
                isPersistent = false
                titleRes = MR.strings.display_options
                summaryRes = MR.strings.can_be_found_in_library_filters

                onClick {
                    TabbedLibraryDisplaySheet(this@SettingsLibraryController).show()
                }
            }
        }

        var editCategoriesPref: androidx.preference.Preference? = null
        var hiddenCategoriesPref: eu.kanade.tachiyomi.widget.preference.MultiListMatPreference? = null
        var defaultCategoryPref: eu.kanade.tachiyomi.widget.preference.IntListMatPreference? = null
        var updateCategoriesPref: eu.kanade.tachiyomi.widget.preference.TriStateListPreference? = null

        val defaultCategories = listOf(Category.createDefault(context))
        var loadedCategories: List<Category> = defaultCategories
        val categoryName: (Int) -> String = { catId ->
            when (catId) {
                -2 -> context.getString(MR.strings.last_used)
                -1 -> context.getString(MR.strings.always_ask)
                else -> loadedCategories.find { it.id == catId }?.name
                    ?: context.getString(MR.strings.last_used)
            }
        }

        preferenceCategory {
            titleRes = MR.strings.categories
            editCategoriesPref = preference {
                key = "edit_categories"
                isPersistent = false
                titleRes = MR.strings.add_categories
                onClick { router.pushController(CategoryController().withFadeTransaction()) }
            }
            hiddenCategoriesPref = multiSelectListPreferenceMat(activity) {
                key = "hidden_categories"
                titleRes = MR.strings.hidden_categories
                summaryRes = MR.strings.hidden_categories_summary
                entries = emptyList()
                entryValues = emptyList()
                allSelectionRes = MR.strings.none
                isVisible = false
            }
            defaultCategoryPref = intListPreference(activity) {
                key = Keys.defaultCategory
                titleRes = MR.strings.default_category

                entries =
                    listOf(context.getString(MR.strings.last_used), context.getString(MR.strings.always_ask)) +
                        defaultCategories.map { it.name }
                entryValues = listOf(-2, -1) + defaultCategories.mapNotNull { it.id }
                defaultValue = "-2"

                summary = categoryName(preferences.defaultCategory().get())
                onChange { newValue ->
                    summary = categoryName(newValue as Int)
                    true
                }
            }
        }

        preferenceCategory {
            titleRes = MR.strings.global_updates
            preference {
                key = Keys.libraryUpdateInterval
                isPersistent = false
                titleRes = MR.strings.library_update_frequency

                val presets = listOf(0, 1, 3, 6, 12, 24, 48, 72, 168)

                fun formatInterval(hours: Int): String = when (hours) {
                    0 -> context.getString(MR.strings.manual)
                    1 -> context.getString(MR.strings.every_hour)
                    3 -> context.getString(MR.strings.every_3_hours)
                    6 -> context.getString(MR.strings.every_6_hours)
                    12 -> context.getString(MR.strings.every_12_hours)
                    24 -> context.getString(MR.strings.daily)
                    48 -> context.getString(MR.strings.every_2_days)
                    72 -> context.getString(MR.strings.every_3_days)
                    168 -> context.getString(MR.strings.weekly)
                    else -> context.getString(MR.strings.every_n_hours, hours)
                }

                fun applyInterval(interval: Int) {
                    preferences.libraryUpdateInterval().set(interval)
                    summary = formatInterval(interval)
                    // Always cancel the previous task, it seems that sometimes they are not updated.
                    LibraryUpdateJob.setupTask(context, 0)
                    if (interval > 0) {
                        (activity as? MainActivity)?.showNotificationPermissionPrompt(true)
                        LibraryUpdateJob.setupTask(context, interval)
                    }
                }

                summary = formatInterval(preferences.libraryUpdateInterval().get())

                onClick {
                    val currentInterval = preferences.libraryUpdateInterval().get()
                    val labels = presets.map { formatInterval(it) } +
                        context.getString(MR.strings.custom_update_interval)
                    val checkedIndex = presets.indexOf(currentInterval).takeIf { it >= 0 }
                        ?: if (currentInterval > 0) presets.size else 0

                    context.materialAlertDialog()
                        .setTitle(context.getString(MR.strings.library_update_frequency))
                        .setSingleChoiceItems(labels.toTypedArray(), checkedIndex) { dialog, which ->
                            dialog.dismiss()
                            if (which < presets.size) {
                                applyInterval(presets[which])
                            } else {
                                val input = EditText(context).apply {
                                    inputType = InputType.TYPE_CLASS_NUMBER
                                    hint = context.getString(MR.strings.custom_update_interval_hint)
                                    if (currentInterval > 0 && currentInterval !in presets) {
                                        setText(currentInterval.toString())
                                        setSelection(text.length)
                                    }
                                }
                                val container = FrameLayout(context).apply {
                                    val horizontal = 24.dpToPx
                                    val top = 8.dpToPx
                                    setPadding(horizontal, top, horizontal, 0)
                                    addView(input)
                                }
                                val customDialog = context.materialAlertDialog()
                                    .setTitle(context.getString(MR.strings.custom_update_interval))
                                    .setView(container)
                                    .setPositiveButton(AR.string.ok, null)
                                    .setNegativeButton(AR.string.cancel, null)
                                    .create()
                                customDialog.setOnShowListener {
                                    customDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                                        val hours = clampCustomLibraryUpdateHours(
                                            input.text?.toString().orEmpty(),
                                        )
                                        if (hours == null) {
                                            input.error = context.getString(
                                                MR.strings.custom_update_interval_error,
                                            )
                                        } else {
                                            applyInterval(hours)
                                            customDialog.dismiss()
                                        }
                                    }
                                }
                                customDialog.show()
                            }
                        }
                        .setNegativeButton(AR.string.cancel, null)
                        .show()
                }
            }
            multiSelectListPreferenceMat(activity) {
                bindTo(preferences.libraryUpdateDeviceRestriction())
                titleRes = MR.strings.library_update_restriction
                entriesRes = arrayOf(MR.strings.wifi, MR.strings.charging, MR.strings.battery_not_low)
                entryValues = listOf(DEVICE_ONLY_ON_WIFI, DEVICE_CHARGING, DEVICE_BATTERY_NOT_LOW)
                preSummaryRes = MR.strings.restrictions_
                noSelectionRes = MR.strings.none

                preferences.libraryUpdateInterval().changesIn(viewScope) {
                    isVisible = it > 0
                }

                onChange {
                    // Post to event looper to allow the preference to be updated.
                    viewScope.launchUI { LibraryUpdateJob.setupTask(context) }
                    true
                }
            }

            multiSelectListPreferenceMat(activity) {
                bindTo(preferences.libraryUpdateMangaRestriction())
                titleRes = MR.strings.pref_library_update_manga_restriction
                entriesRes = arrayOf(
                    MR.strings.pref_update_only_completely_read,
                    MR.strings.pref_update_only_started,
                    MR.strings.pref_update_only_non_completed,
                )
                entryValues = listOf(MANGA_HAS_UNREAD, MANGA_NON_READ, MANGA_NON_COMPLETED)
                noSelectionRes = MR.strings.none
            }

            updateCategoriesPref = triStateListPreference(activity) {
                preferences.apply {
                    bindTo(libraryUpdateCategories(), libraryUpdateCategoriesExclude())
                }
                titleRes = MR.strings.categories

                entries = defaultCategories.map { it.name }
                entryValues = defaultCategories.map { it.id.toString() }

                allSelectionRes = MR.strings.all
            }

            switchPreference {
                key = Keys.refreshCoversToo
                titleRes = MR.strings.auto_refresh_covers
                summaryRes = MR.strings.auto_refresh_covers_summary
                defaultValue = true
            }
        }

        preferenceCategory {
            titleRes = MR.strings.chapters

            switchPreference {
                bindTo(uiPreferences.enableChapterSwipeAction())
                titleRes = MR.strings.enable_chapter_swipe_action
            }
        }

        viewScope.launchIO {
            val dbCategories = getCategories.await()
            val categories = listOf(Category.createDefault(context)) + dbCategories
            val validCategories = dbCategories.mapNotNull { category ->
                category.id?.let { category.name to it.toString() }
            }
            withUIContext {
                loadedCategories = categories
                val catCount = dbCategories.size
                editCategoriesPref?.title = context.getString(
                    if (catCount > 0) MR.strings.edit_categories else MR.strings.add_categories,
                )
                editCategoriesPref?.summary = if (catCount > 0) {
                    context.getString(MR.plurals.category_plural, catCount, catCount)
                } else {
                    null
                }
                hiddenCategoriesPref?.let { pref ->
                    pref.setEntriesAndValues(
                        validCategories.map { it.first },
                        validCategories.map { it.second },
                    )
                    pref.isVisible = validCategories.isNotEmpty()
                }
                defaultCategoryPref?.let { pref ->
                    pref.entries = listOf(
                        context.getString(MR.strings.last_used),
                        context.getString(MR.strings.always_ask),
                    ) + categories.map { it.name }
                    pref.entryValues = listOf(-2, -1) + categories.mapNotNull { it.id }
                    pref.summary = categoryName(preferences.defaultCategory().get())
                }
                updateCategoriesPref?.let { pref ->
                    pref.setEntriesAndValues(
                        categories.map { it.name },
                        categories.map { it.id.toString() },
                    )
                }
            }
        }
    }
}
