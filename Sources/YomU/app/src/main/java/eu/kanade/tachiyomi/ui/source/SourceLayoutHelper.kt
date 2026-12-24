package eu.kanade.tachiyomi.ui.source

enum class SourceMenuAction {
    PIN,
    UNPIN,
    LATEST,
    HIDE,
}

fun computeSourceGridSpanCount(screenWidthDp: Int): Int {
    return if (screenWidthDp >= 600) 3 else 2
}

fun resolveSourceSpanSize(
    isHeader: Boolean,
    headerCode: String?,
    sectionItemCount: Int,
    totalSpanCount: Int,
): Int {
    return if (isHeader || headerCode == SourcePresenter.LAST_USED_KEY || sectionItemCount == 1) {
        totalSpanCount
    } else {
        1
    }
}

fun shouldShowSourceLanguageSubtitle(isLocalSource: Boolean, headerCode: String?): Boolean {
    return !isLocalSource &&
        (headerCode == SourcePresenter.PINNED_KEY || headerCode == SourcePresenter.LAST_USED_KEY)
}

fun buildSourceMenuActions(
    isPinned: Boolean,
    supportsLatest: Boolean,
    isLocalSource: Boolean,
): List<SourceMenuAction> = buildList {
    add(if (isPinned) SourceMenuAction.UNPIN else SourceMenuAction.PIN)
    if (supportsLatest) {
        add(SourceMenuAction.LATEST)
    }
    if (!isLocalSource) {
        add(SourceMenuAction.HIDE)
    }
}
