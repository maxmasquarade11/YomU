package yokai.domain.ui

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import yokai.i18n.*

enum class UiStyle(
    val prefValue: String,
    val overlayRes: Int,
    val titleRes: StringResource,
    val summaryRes: StringResource,
) {
    STOCK(
        prefValue = "stock",
        overlayRes = 0,
        titleRes = MR.strings.ui_style_stock,
        summaryRes = MR.strings.ui_style_stock_summary,
    ),
    MINIMAL(
        prefValue = "minimal",
        overlayRes = R.style.ThemeOverlay_YomU_Style_Minimal,
        titleRes = MR.strings.ui_style_minimal,
        summaryRes = MR.strings.ui_style_minimal_summary,
    ),
    BORDERLESS(
        prefValue = "borderless",
        overlayRes = R.style.ThemeOverlay_YomU_Style_Borderless,
        titleRes = MR.strings.ui_style_borderless,
        summaryRes = MR.strings.ui_style_borderless_summary,
    ),
    ;

    companion object {
        fun fromPreference(value: String?): UiStyle =
            entries.firstOrNull { it.prefValue == value } ?: STOCK
    }
}
