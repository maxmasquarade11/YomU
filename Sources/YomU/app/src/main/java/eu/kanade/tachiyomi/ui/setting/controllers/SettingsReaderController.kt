package eu.kanade.tachiyomi.ui.setting.controllers

import android.content.ComponentName
import android.content.Intent
import android.text.format.Formatter
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.preference.PreferenceScreen
import com.google.android.material.button.MaterialButton
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.IneligibleReason
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.UpscaleEligibility
import eu.kanade.tachiyomi.util.upscale.UpscaleModelCatalog
import eu.kanade.tachiyomi.util.upscale.UpscaleModelDownloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import eu.kanade.tachiyomi.data.preference.PreferenceValues
import eu.kanade.tachiyomi.data.preference.changesIn
import eu.kanade.tachiyomi.ui.reader.settings.OrientationType
import eu.kanade.tachiyomi.ui.reader.settings.PageLayout
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBackgroundColor
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBottomButton
import eu.kanade.tachiyomi.ui.reader.settings.ReadingModeType
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.bindTo
import eu.kanade.tachiyomi.ui.setting.defaultValue
import eu.kanade.tachiyomi.ui.setting.infoPreference
import eu.kanade.tachiyomi.ui.setting.intListPreference
import eu.kanade.tachiyomi.ui.setting.listPreference
import eu.kanade.tachiyomi.ui.setting.multiSelectListPreferenceMat
import eu.kanade.tachiyomi.ui.setting.onClick
import eu.kanade.tachiyomi.ui.setting.preference
import eu.kanade.tachiyomi.ui.setting.preferenceCategory
import eu.kanade.tachiyomi.ui.setting.switchPreference
import eu.kanade.tachiyomi.util.lang.addBetaTag
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.isTablet
import eu.kanade.tachiyomi.util.view.activityBinding
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.settings.ReaderPreferences
import yokai.domain.ui.settings.ReaderPreferences.CutoutBehaviour
import yokai.domain.ui.settings.ReaderPreferences.ImageEnhancementMode
import yokai.domain.ui.settings.ReaderPreferences.LandscapeCutoutBehaviour
import yokai.i18n.*
import yokai.util.lang.getString
import eu.kanade.tachiyomi.data.preference.PreferenceKeys as Keys
import eu.kanade.tachiyomi.ui.setting.summaryMRes as summaryRes
import eu.kanade.tachiyomi.ui.setting.titleMRes as titleRes

class SettingsReaderController : SettingsLegacyController() {

    private val readerPreferences: ReaderPreferences by injectLazy()

    override fun setupPreferenceScreen(screen: PreferenceScreen) = screen.apply {
        titleRes = MR.strings.reader

        preferenceCategory {
            titleRes = MR.strings.general
            intListPreference(activity) {
                key = Keys.defaultReadingMode
                titleRes = MR.strings.default_reading_mode
                entriesRes = ReadingModeType.entries.drop(1)
                    .map { value -> value.stringRes }.toTypedArray()
                entryValues = ReadingModeType.entries.drop(1)
                    .map { value -> value.flagValue }
                defaultValue = 2
            }
            intListPreference(activity) {
                key = Keys.doubleTapAnimationSpeed
                titleRes = MR.strings.double_tap_anim_speed
                entries = listOf(
                    context.getString(MR.strings.no_animation),
                    context.getString(
                        MR.strings.fast,
                    ),
                    context.getString(MR.strings.normal),
                )
                entryValues = listOf(1, 250, 500) // using a value of 0 breaks the image viewer, so
                // min is 1
                defaultValue = 500
            }
            switchPreference {
                key = Keys.enableTransitions
                titleRes = MR.strings.animate_page_transitions
                defaultValue = true
            }
            intListPreference(activity) {
                key = Keys.preloadSize
                titleRes = MR.strings.page_preload_amount
                entryValues = listOf(4, 6, 8, 10, 12, 14, 16, 20)
                entries = entryValues.map { context.getString(MR.plurals.pages_plural, it, it) }
                defaultValue = 6
                summaryRes = MR.strings.amount_of_pages_to_preload
            }
            multiSelectListPreferenceMat(activity) {
                key = Keys.readerBottomButtons
                titleRes = MR.strings.display_buttons_bottom_reader
                val enumConstants = ReaderBottomButton.entries
                entriesRes = ReaderBottomButton.entries.map { it.stringRes }.toTypedArray()
                entryValues = enumConstants.map { it.value }
                allSelectionRes = MR.strings.display_options
                allIsAlwaysSelected = true
                showAllLast = true
                val defaults = ReaderBottomButton.BUTTONS_DEFAULTS.toMutableList()
                if (context.isTablet()) {
                    defaults.add(ReaderBottomButton.ShiftDoublePage.value)
                }
                defaultValue = defaults
            }
            infoPreference(MR.strings.certain_buttons_can_be_found)
        }

        preferenceCategory {
            titleRes = MR.strings.display

            intListPreference(activity) {
                key = Keys.defaultOrientationType
                titleRes = MR.strings.default_orientation
                val enumConstants = OrientationType.entries.drop(1)
                entriesRes = enumConstants.map { it.stringRes }.toTypedArray()
                entryValues = enumConstants.map { value -> value.flagValue }
                defaultValue = OrientationType.FREE.flagValue
            }
            intListPreference(activity) {
                key = Keys.readerTheme
                titleRes = MR.strings.background_color
                val enumConstants = ReaderBackgroundColor.entries
                entriesRes = enumConstants.map { it.longStringRes ?: it.stringRes }.toTypedArray()
                entryValues = enumConstants.map { it.prefValue }
                defaultValue = ReaderBackgroundColor.SMART_PAGE.prefValue
            }
            switchPreference {
                bindTo(preferences.readerDynamicTheme())
                titleRes = MR.strings.reader_dynamic_theme
                summaryRes = MR.strings.reader_dynamic_theme_summary
            }
            switchPreference {
                key = Keys.fullscreen
                titleRes = MR.strings.fullscreen
                defaultValue = true
            }
            switchPreference {
                bindTo(readerPreferences.cutoutShort())
                // FIXME: Transition from reader to homepage is broken when cutout short is disabled
                title = context.getString(MR.strings.pref_cutout_short)

                preferences.fullscreen().changesIn(viewScope) {
                    isVisible = DeviceUtil.hasCutout(activity).ordinal >= DeviceUtil.CutoutSupport.MODERN.ordinal && it
                }
            }
            if (DeviceUtil.isVivo && DeviceUtil.hasCutout(activity) == DeviceUtil.CutoutSupport.LEGACY) {
                preference {
                    title = context.getString(MR.strings.pref_legacy_cutout)
                    summaryRes = MR.strings.pref_legacy_cutout_info

                    onClick {
                        val intent = Intent().apply {
                            setComponent(ComponentName("com.android.settings", "com.vivo.settings.display.FullScreenDisplayActivity"))
                        }
                        startActivity(intent)
                    }
                }
            }
            listPreference(activity) {
                bindTo(readerPreferences.landscapeCutoutBehavior())
                title = "${context.getString(MR.strings.cutout_area_behavior)} (${context.getString(MR.strings.landscape)})"
                val values = LandscapeCutoutBehaviour.entries
                entriesRes = values.map { it.titleResId }.toTypedArray()
                entryValues = values.map { it.name }

                preferences.fullscreen().changesIn(viewScope) {
                    isVisible = DeviceUtil.hasCutout(activity).ordinal >= DeviceUtil.CutoutSupport.MODERN.ordinal && it
                }
            }
            switchPreference {
                key = Keys.keepScreenOn
                titleRes = MR.strings.keep_screen_on
                defaultValue = true
            }
            switchPreference {
                key = Keys.showPageNumber
                titleRes = MR.strings.show_page_number
                defaultValue = true
            }
        }

        preferenceCategory {
            titleRes = MR.strings.reading

            switchPreference {
                key = Keys.skipRead
                titleRes = MR.strings.skip_read_chapters
                defaultValue = false
            }
            switchPreference {
                key = Keys.skipFiltered
                titleRes = MR.strings.skip_filtered_chapters
                defaultValue = true
            }
            switchPreference {
                bindTo(preferences.skipDupe())
                titleRes = MR.strings.skip_dupe_chapters
            }
            switchPreference {
                key = Keys.alwaysShowChapterTransition
                titleRes = MR.strings.always_show_chapter_transition
                summaryRes = MR.strings.if_disabled_transition_will_skip
                defaultValue = true
            }
        }

        preferenceCategory {
            titleRes = MR.strings.paged

            intListPreference(activity) {
                key = Keys.navigationModePager
                titleRes = MR.strings.tap_zones
                entries = context.resources.getStringArray(R.array.reader_nav).also { values ->
                    entryRange = 0..values.size
                }.toList()
                defaultValue = "0"
            }
            listPreference(activity) {
                key = Keys.pagerNavInverted
                titleRes = MR.strings.invert_tapping
                entriesRes = arrayOf(
                    MR.strings.none,
                    MR.strings.horizontally,
                    MR.strings.vertically,
                    MR.strings.both_axes,
                )
                entryValues = listOf(
                    ViewerNavigation.TappingInvertMode.NONE.name,
                    ViewerNavigation.TappingInvertMode.HORIZONTAL.name,
                    ViewerNavigation.TappingInvertMode.VERTICAL.name,
                    ViewerNavigation.TappingInvertMode.BOTH.name,
                )
                defaultValue = ViewerNavigation.TappingInvertMode.NONE.name
            }

            intListPreference(activity) {
                key = Keys.imageScaleType
                titleRes = MR.strings.scale_type
                entriesRes = arrayOf(
                    MR.strings.fit_screen,
                    MR.strings.stretch,
                    MR.strings.fit_width,
                    MR.strings.fit_height,
                    MR.strings.original_size,
                    MR.strings.smart_fit,
                )
                entryRange = 1..6
                defaultValue = 1
            }

            listPreference(activity) {
                bindTo(readerPreferences.pagerCutoutBehavior())
                titleRes = MR.strings.cutout_area_behavior
                val values = CutoutBehaviour.entries
                entriesRes = values.map { it.titleResId }.toTypedArray()
                entryValues = values.map { it.name }

                // Calling this once to show only on cutout
                isVisible = DeviceUtil.hasCutout(activity).ordinal >= DeviceUtil.CutoutSupport.LEGACY.ordinal

                // Calling this a second time in case activity is recreated while on this page
                // Keep the first so it shouldn't animate hiding the preference for phones without
                // cutouts
                activityBinding?.root?.post {
                    isVisible = DeviceUtil.hasCutout(activity).ordinal >= DeviceUtil.CutoutSupport.LEGACY.ordinal
                }
            }

            switchPreference {
                bindTo(preferences.landscapeZoom())
                titleRes = MR.strings.zoom_double_page_spreads
                visibleIf(preferences.imageScaleType()) { it == 1 }
            }
            intListPreference(activity) {
                key = Keys.zoomStart
                titleRes = MR.strings.zoom_start_position
                entriesRes = arrayOf(
                    MR.strings.automatic,
                    MR.strings.left,
                    MR.strings.right,
                    MR.strings.center,
                )
                entryRange = 1..4
                defaultValue = 1
            }
            switchPreference {
                key = Keys.cropBorders
                titleRes = MR.strings.crop_borders
                defaultValue = false
            }
            switchPreference {
                bindTo(preferences.navigateToPan())
                titleRes = MR.strings.navigate_pan
            }
            intListPreference(activity) {
                key = Keys.pageLayout
                titleRes = MR.strings.page_layout
                dialogTitleRes = MR.strings.page_layout
                val enumConstants = PageLayout.entries
                entriesRes = enumConstants.map { it.fullStringRes }.toTypedArray()
                entryValues = enumConstants.map { it.value }
                defaultValue = PageLayout.AUTOMATIC.value
            }
            infoPreference(MR.strings.automatic_can_still_switch).apply {
                preferences.pageLayout().changesIn(viewScope) { isVisible = it == PageLayout.AUTOMATIC.value }
            }
            switchPreference {
                key = Keys.automaticSplitsPage
                titleRes = MR.strings.split_double_pages_portrait
                defaultValue = false
                preferences.pageLayout().changesIn(viewScope) { isVisible = it == PageLayout.AUTOMATIC.value }
            }
            switchPreference {
                key = Keys.invertDoublePages
                titleRes = MR.strings.invert_double_pages
                defaultValue = false
                preferences.pageLayout().changesIn(viewScope) { isVisible = it != PageLayout.SINGLE_PAGE.value }
            }
        }
        preferenceCategory {
            titleRes = MR.strings.long_strip

            intListPreference(activity) {
                key = Keys.navigationModeWebtoon
                titleRes = MR.strings.tap_zones
                entries = context.resources.getStringArray(R.array.reader_nav).also { values ->
                    entryRange = 0..values.size
                }.toList()
                defaultValue = "0"
            }
            listPreference(activity) {
                key = Keys.webtoonNavInverted
                titleRes = MR.strings.invert_tapping
                entriesRes = arrayOf(
                    MR.strings.none,
                    MR.strings.horizontally,
                    MR.strings.vertically,
                    MR.strings.both_axes,
                )
                entryValues = listOf(
                    ViewerNavigation.TappingInvertMode.NONE.name,
                    ViewerNavigation.TappingInvertMode.HORIZONTAL.name,
                    ViewerNavigation.TappingInvertMode.VERTICAL.name,
                    ViewerNavigation.TappingInvertMode.BOTH.name,
                )
                defaultValue = ViewerNavigation.TappingInvertMode.NONE.name
            }
            listPreference(activity) {
                bindTo(preferences.webtoonReaderHideThreshold())
                titleRes = MR.strings.pref_hide_threshold
                val enumValues = PreferenceValues.ReaderHideThreshold.entries
                entriesRes = enumValues.map { it.titleResId }.toTypedArray()
                entryValues = enumValues.map { it.name }
            }
            switchPreference {
                key = Keys.cropBordersWebtoon
                titleRes = MR.strings.crop_borders
                defaultValue = false
            }

            intListPreference(activity) {
                key = Keys.webtoonSidePadding
                titleRes = MR.strings.pref_long_strip_side_padding
                entriesRes = arrayOf(
                    MR.strings.long_strip_side_padding_0,
                    MR.strings.long_strip_side_padding_5,
                    MR.strings.long_strip_side_padding_10,
                    MR.strings.long_strip_side_padding_15,
                    MR.strings.long_strip_side_padding_20,
                    MR.strings.long_strip_side_padding_25,
                )
                entryValues = listOf(0, 5, 10, 15, 20, 25)
                defaultValue = "0"
            }

            intListPreference(activity) {
                key = Keys.webtoonPageLayout
                title = context.getString(MR.strings.page_layout)
                dialogTitleRes = MR.strings.page_layout
                val enumConstants = arrayOf(PageLayout.SINGLE_PAGE, PageLayout.SPLIT_PAGES)
                entriesRes = enumConstants.map { it.fullStringRes }.toTypedArray()
                entryValues = enumConstants.map { it.webtoonValue }
                defaultValue = PageLayout.SINGLE_PAGE.value
            }

            switchPreference {
                bindTo(preferences.webtoonInvertDoublePages())
                titleRes = MR.strings.invert_double_pages
            }

            switchPreference {
                bindTo(preferences.webtoonEnableZoomOut())
                titleRes = MR.strings.enable_zoom_out
            }

            switchPreference {
                bindTo(readerPreferences.webtoonDoubleTapZoomEnabled())
                titleRes = MR.strings.pref_double_tap_zoom
            }
        }
        preferenceCategory {
            titleRes = MR.strings.navigation

            switchPreference {
                key = Keys.readWithVolumeKeys
                titleRes = MR.strings.volume_keys
                defaultValue = false
            }
            switchPreference {
                key = Keys.readWithVolumeKeysInverted
                titleRes = MR.strings.invert_volume_keys
                defaultValue = false

                preferences.readWithVolumeKeys().changesIn(viewScope) { isVisible = it }
            }
        }

        preferenceCategory {
            titleRes = MR.strings.actions

            switchPreference {
                key = Keys.readWithLongTap
                titleRes = MR.strings.show_on_long_press
                defaultValue = true
            }
            switchPreference {
                bindTo(preferences.folderPerManga())
                titleRes = MR.strings.save_pages_separately
                summaryRes = MR.strings.create_folders_by_manga_title
            }
        }

        setupImageEnhancementCategory(screen)
    }

    private fun setupImageEnhancementCategory(screen: PreferenceScreen) = screen.apply {
        val ctx = activity ?: context
        val eligibility = UpscaleCapabilityChecker.check(ctx)
        val isEligible = eligibility is UpscaleEligibility.Eligible
        val gpuAvailable = (eligibility as? UpscaleEligibility.Eligible)?.gpuAiAvailable == true
        val vulkanStr = UpscaleCapabilityChecker.formatVulkanVersion(eligibility.profile.vulkanVersion)

        preferenceCategory {
            title = ctx.getString(MR.strings.pref_category_image_enhancement).addBetaTag(ctx)

            preference {
                key = "pref_upscale_device_status"
                titleRes = MR.strings.upscale_device_status_title
                isSelectable = false
                summary = when (eligibility) {
                    is UpscaleEligibility.Eligible -> if (eligibility.gpuAiAvailable) {
                        ctx.getString(
                            MR.strings.upscale_device_eligible_summary,
                            eligibility.formattedRamGb,
                            eligibility.detectedSocLabel,
                            vulkanStr,
                        )
                    } else {
                        ctx.getString(
                            MR.strings.upscale_device_eligible_no_gpu_summary,
                            eligibility.formattedRamGb,
                            eligibility.detectedSocLabel,
                            vulkanStr,
                        )
                    }
                    is UpscaleEligibility.Ineligible -> ctx.getString(
                        MR.strings.upscale_device_ineligible_summary,
                        reasonText(ctx, eligibility.reason),
                        eligibility.formattedRamGb,
                        eligibility.detectedSocLabel,
                    )
                }
            }

            val availableModes = if (isEligible) {
                buildList {
                    add(ImageEnhancementMode.OFF)
                    add(ImageEnhancementMode.CPU_LANCZOS3)
                    add(ImageEnhancementMode.CPU_CATMULL_ROM)
                    if (gpuAvailable) add(ImageEnhancementMode.AI_GPU)
                }
            } else {
                listOf(ImageEnhancementMode.OFF)
            }

            val modePref = listPreference(activity) {
                key = "pref_image_enhancement_mode_ui"
                preferenceStore = readerPreferences.imageEnhancementMode()
                isPersistent = false
                title = ctx.getString(MR.strings.pref_image_enhancement_mode).addBetaTag(ctx)
                dialogTitleRes = MR.strings.pref_image_enhancement_mode
                entriesRes = availableModes.map { it.titleResId }.toTypedArray()
                entryValues = availableModes.map { it.name }
                defaultValue = ImageEnhancementMode.OFF.name
                isEnabled = isEligible
                setOnPreferenceChangeListener { pref, newValue ->
                    val selectedName = newValue as? String ?: return@setOnPreferenceChangeListener false
                    val selected = availableModes.firstOrNull { it.name == selectedName }
                        ?: return@setOnPreferenceChangeListener false
                    val current = readerPreferences.imageEnhancementMode().get()
                    if (current == ImageEnhancementMode.OFF && selected != ImageEnhancementMode.OFF) {
                        ctx.materialAlertDialog()
                            .setTitle(ctx.getString(MR.strings.upscale_beta_warning_title))
                            .setMessage(ctx.getString(MR.strings.upscale_beta_warning_message))
                            .setNegativeButton(ctx.getString(MR.strings.cancel), null)
                            .setPositiveButton(ctx.getString(MR.strings.upscale_beta_warning_confirm)) { _, _ ->
                                readerPreferences.imageEnhancementMode().set(selected)
                                (pref as? eu.kanade.tachiyomi.widget.preference.ListMatPreference)
                                    ?.setEntriesAndValues(pref.entries, pref.entryValues)
                            }
                            .show()
                        return@setOnPreferenceChangeListener false
                    }
                    readerPreferences.imageEnhancementMode().set(selected)
                    (pref as? eu.kanade.tachiyomi.widget.preference.ListMatPreference)
                        ?.setEntriesAndValues(pref.entries, pref.entryValues)
                    true
                }
            }
            modePref.setEntriesAndValues(modePref.entries, modePref.entryValues)
            readerPreferences.imageEnhancementMode().changesIn(viewScope) {
                modePref.setEntriesAndValues(modePref.entries, modePref.entryValues)
            }

            val cpuScaleValues = listOf("1.5", "2.0", "2.5", "3.0")
            val cpuScalePref = listPreference(activity) {
                key = "pref_image_enhancement_cpu_scale_ui"
                isPersistent = false
                titleRes = MR.strings.pref_image_enhancement_cpu_scale
                entries = listOf("1.5×", "2×", "2.5×", "3×")
                entryValues = cpuScaleValues
                val current = readerPreferences.imageEnhancementCpuScale().get()
                val initialValue = cpuScaleValues.minByOrNull { kotlin.math.abs(it.toFloat() - current) } ?: "2.0"
                val initialIdx = cpuScaleValues.indexOf(initialValue).coerceAtLeast(0)
                defaultValue = initialValue
                tempValue = initialIdx
                tempEntry = entries[initialIdx]
                isEnabled = isEligible
                setOnPreferenceChangeListener { _, newValue ->
                    val parsed = (newValue as? String)?.toFloatOrNull() ?: return@setOnPreferenceChangeListener false
                    readerPreferences.imageEnhancementCpuScale().set(parsed)
                    true
                }
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && (mode == ImageEnhancementMode.CPU_LANCZOS3 || mode == ImageEnhancementMode.CPU_CATMULL_ROM)
                }
            }
            readerPreferences.imageEnhancementCpuScale().changesIn(viewScope) { value ->
                val matched = cpuScaleValues.minByOrNull { kotlin.math.abs(it.toFloat() - value) } ?: "2.0"
                val idx = cpuScaleValues.indexOf(matched).coerceAtLeast(0)
                cpuScalePref.tempValue = idx
                cpuScalePref.tempEntry = cpuScalePref.entries.getOrNull(idx)
                cpuScalePref.setEntriesAndValues(cpuScalePref.entries, cpuScalePref.entryValues)
            }

            val aiModelPref = listPreference(activity) {
                bindTo(readerPreferences.imageEnhancementAiModel())
                titleRes = MR.strings.pref_image_enhancement_ai_model
                isEnabled = isEligible && gpuAvailable
                val models = UpscaleModelCatalog.models.filter {
                    it.bundled || UpscaleModelDownloader.isInstalled(ctx, it)
                }
                entriesRes = models.map { it.titleRes }.toTypedArray()
                entryValues = models.map { it.id }
                val currentId = readerPreferences.imageEnhancementAiModel().get()
                val activeId = UpscaleModelCatalog.resolveAvailableModelId(currentId) {
                    UpscaleModelDownloader.isInstalled(ctx, it)
                }
                if (activeId != currentId) {
                    readerPreferences.imageEnhancementAiModel().set(activeId)
                }
                setEntriesAndValues(entries, entryValues)
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && gpuAvailable && mode == ImageEnhancementMode.AI_GPU
                }
            }
            readerPreferences.imageEnhancementAiModel().changesIn(viewScope) {
                aiModelPref.setEntriesAndValues(aiModelPref.entries, aiModelPref.entryValues)
            }

            preference {
                key = "pref_image_enhancement_manage_models"
                titleRes = MR.strings.pref_image_enhancement_manage_models
                summaryRes = MR.strings.pref_image_enhancement_manage_models_summary
                isEnabled = isEligible && gpuAvailable
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && gpuAvailable && mode == ImageEnhancementMode.AI_GPU
                }
                onClick {
                    showManageModelsDialog(ctx) {
                        val models = UpscaleModelCatalog.models.filter {
                            it.bundled || UpscaleModelDownloader.isInstalled(ctx, it)
                        }
                        val currentId = readerPreferences.imageEnhancementAiModel().get()
                        val activeId = UpscaleModelCatalog.resolveAvailableModelId(currentId) {
                            UpscaleModelDownloader.isInstalled(ctx, it)
                        }
                        if (activeId != currentId) {
                            readerPreferences.imageEnhancementAiModel().set(activeId)
                        }
                        aiModelPref.setEntriesAndValues(
                            models.map { ctx.getString(it.titleRes) },
                            models.map { it.id },
                        )
                    }
                }
            }

            intListPreference(activity) {
                bindTo(readerPreferences.imageEnhancementTileSize())
                titleRes = MR.strings.pref_image_enhancement_tile_size
                entries = listOf(
                    ctx.getString(MR.strings.upscale_tile_size_auto),
                    "128 px",
                    "192 px",
                    "256 px",
                    "384 px",
                )
                entryValues = listOf(0, 128, 192, 256, 384)
                isEnabled = isEligible && gpuAvailable
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && gpuAvailable && mode == ImageEnhancementMode.AI_GPU
                }
            }

            switchPreference {
                bindTo(readerPreferences.imageEnhancementGrayscaleMask())
                titleRes = MR.strings.pref_image_enhancement_grayscale_mask
                summaryRes = MR.strings.pref_image_enhancement_grayscale_mask_summary
                isEnabled = isEligible && gpuAvailable
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && gpuAvailable && mode == ImageEnhancementMode.AI_GPU
                }
            }

            intListPreference(activity) {
                bindTo(readerPreferences.imageEnhancementDenoiseLevel())
                titleRes = MR.strings.pref_image_enhancement_denoise_level
                entriesRes = arrayOf(
                    MR.strings.upscale_denoise_off,
                    MR.strings.upscale_denoise_light,
                    MR.strings.upscale_denoise_medium,
                )
                entryValues = listOf(0, 1, 2)
                isEnabled = isEligible
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && mode != ImageEnhancementMode.OFF
                }
            }

            switchPreference {
                bindTo(readerPreferences.imageEnhancementShowBadge())
                titleRes = MR.strings.pref_image_enhancement_show_badge
                summaryRes = MR.strings.pref_image_enhancement_show_badge_summary
                isEnabled = isEligible
                readerPreferences.imageEnhancementMode().changesIn(viewScope) { mode ->
                    isVisible = isEligible && mode != ImageEnhancementMode.OFF
                }
            }

            infoPreference(MR.strings.upscale_settings_help).apply {
                isVisible = isEligible
            }
        }
    }

    private fun reasonText(ctx: android.content.Context, reason: IneligibleReason): String = when (reason) {
        IneligibleReason.UNSUPPORTED_ABI -> ctx.getString(MR.strings.upscale_reason_abi)
        IneligibleReason.LOW_RAM_DEVICE -> ctx.getString(MR.strings.upscale_reason_low_ram)
        IneligibleReason.INSUFFICIENT_RAM -> ctx.getString(MR.strings.upscale_reason_ram)
        IneligibleReason.NO_VULKAN_SUPPORT -> ctx.getString(MR.strings.upscale_reason_vulkan)
        IneligibleReason.LOW_PERFORMANCE_SOC -> ctx.getString(MR.strings.upscale_reason_soc)
        IneligibleReason.NO_VULKAN_FP16 -> ctx.getString(MR.strings.upscale_reason_vulkan_fp16)
    }

    private fun showManageModelsDialog(ctx: android.content.Context, onChanged: () -> Unit) {
        val activeJobs = mutableMapOf<String, Job>()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = 16.dpToPx
            setPadding(pad, 8.dpToPx, pad, 8.dpToPx)
        }

        UpscaleModelCatalog.downloadableModels.forEach { spec ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 8.dpToPx, 0, 8.dpToPx)
            }
            val title = TextView(ctx).apply {
                text = ctx.getString(spec.titleRes)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
            }
            val summary = TextView(ctx).apply {
                text = ctx.getString(spec.summaryRes)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            }
            val status = TextView(ctx).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelSmall)
            }
            val progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                isVisible = false
            }
            val actionButton = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)

            fun bindState() {
                val installed = UpscaleModelDownloader.isInstalled(ctx, spec)
                val sizeStr = Formatter.formatShortFileSize(
                    ctx,
                    if (installed) UpscaleModelDownloader.installedSizeBytes(ctx, spec) else spec.approxSizeBytes,
                )
                status.text = if (installed) {
                    ctx.getString(MR.strings.upscale_model_installed, sizeStr)
                } else {
                    ctx.getString(MR.strings.upscale_model_not_downloaded, sizeStr)
                }
                actionButton.isEnabled = true
                actionButton.text = ctx.getString(
                    if (installed) MR.strings.upscale_model_delete else MR.strings.upscale_model_download,
                )
                progress.isVisible = false
            }

            actionButton.setOnClickListener {
                if (UpscaleModelDownloader.isInstalled(ctx, spec)) {
                    UpscaleModelDownloader.deleteModel(ctx, spec)
                    if (readerPreferences.imageEnhancementAiModel().get() == spec.id) {
                        readerPreferences.imageEnhancementAiModel().set(UpscaleModelCatalog.DEFAULT_MODEL_ID)
                    }
                    bindState()
                    onChanged()
                    return@setOnClickListener
                }
                if (activeJobs[spec.id]?.isActive == true) {
                    activeJobs.remove(spec.id)?.cancel()
                    bindState()
                    return@setOnClickListener
                }
                progress.progress = 0
                progress.isVisible = true
                actionButton.text = ctx.getString(MR.strings.cancel)
                val job = viewScope.launch {
                    try {
                        val result = UpscaleModelDownloader.downloadModel(
                            context = ctx,
                            spec = spec,
                            onProgress = { done, total ->
                                val pct = if (total > 0L) ((done * 100L) / total).toInt().coerceIn(0, 100) else 0
                                actionButton.post {
                                    progress.progress = pct
                                    status.text = ctx.getString(MR.strings.upscale_model_downloading, pct)
                                }
                            },
                        )
                        result.onSuccess {
                            onChanged()
                        }.onFailure { err ->
                            ctx.toast(ctx.getString(MR.strings.upscale_model_download_failed, err.message ?: "error"))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } finally {
                        activeJobs.remove(spec.id)
                        bindState()
                    }
                }
                activeJobs[spec.id] = job
            }

            bindState()
            row.addView(title)
            row.addView(summary)
            row.addView(status)
            row.addView(progress)
            row.addView(actionButton)
            container.addView(row)
        }

        val scroll = android.widget.ScrollView(ctx).apply { addView(container) }
        val dialog = ctx.materialAlertDialog()
            .setTitle(ctx.getString(MR.strings.pref_image_enhancement_manage_models))
            .setView(scroll)
            .setPositiveButton(ctx.getString(MR.strings.close), null)
            .create()
        dialog.setOnDismissListener {
            activeJobs.values.forEach { it.cancel() }
            activeJobs.clear()
        }
        dialog.show()
    }
}
