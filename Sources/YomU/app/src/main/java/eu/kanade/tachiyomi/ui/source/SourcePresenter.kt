package eu.kanade.tachiyomi.ui.source

import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.util.system.withUIContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.TreeMap

/**
 * Presenter of [BrowseController]
 * Function calls should be done from here. UI calls should be done from the controller.
 *
 * @param sourceManager manages the different sources.
 * @param preferences application preferences.
 */
class SourcePresenter(
    val controller: BrowseController,
    val sourceManager: SourceManager = Injekt.get(),
    val extensionManager: ExtensionManager = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
) {

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    var sources: List<CatalogueSource> = emptyList()

    var sourceItems = emptyList<SourceItem>()
    var lastUsedItem: SourceItem? = null

    var lastUsedJob: Job? = null
    private var lastDispatchedKey: Pair<List<Triple<Long, String, Boolean>>, Long?>? = null

    private fun itemsKeyOf(items: List<SourceItem>, lastUsed: SourceItem?): Pair<List<Triple<Long, String, Boolean>>, Long?> =
        items.map { Triple(it.source.id, it.header?.code.orEmpty(), it.isPinned == true) } to lastUsed?.source?.id

    fun onCreate() {
        if (!scope.isActive) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        }
        if (lastSources != null) {
            if (sourceItems.isEmpty()) {
                sourceItems = lastSources ?: emptyList()
            }
            lastUsedItem = lastUsedItemRem
            lastSources = null
            lastUsedItemRem = null
        }

        // Load enabled and last used sources
        loadSources()
    }

    /**
     * Unsubscribe and create a new subscription to fetch enabled sources.
     */
    private fun loadSources() {
        scope.launch {
            sources = getEnabledSources()
            val pinnedCataloguesList = mutableListOf<CatalogueSource>()
            val pinnedCatalogues = preferences.pinnedCatalogues().get()

            val map = TreeMap<String, MutableList<CatalogueSource>> { d1, d2 ->
                // Catalogues without a lang defined will be placed at the end
                when {
                    d1 == "" && d2 != "" -> 1
                    d2 == "" && d1 != "" -> -1
                    else -> d1.compareTo(d2)
                }
            }
            val byLang = sources.groupByTo(map) { it.lang }
            var newSourceItems = byLang.flatMap { (lang, list) ->
                val langItem = LangItem(lang, list.size)
                list.map { source ->
                    val isPinned = source.id.toString() in pinnedCatalogues
                    if (isPinned) {
                        pinnedCataloguesList.add(source)
                    }

                    SourceItem(source, langItem, isPinned)
                }
            }

            if (pinnedCataloguesList.isNotEmpty()) {
                val pinnedHeader = LangItem(PINNED_KEY, pinnedCataloguesList.size)
                val pinnedSources = pinnedCataloguesList.map { source ->
                    SourceItem(source, pinnedHeader, isPinned = true)
                }
                newSourceItems = pinnedSources + newSourceItems
            }

            val newLastUsed = getLastUsedSource(preferences.lastUsedCatalogueSource().get())
            sourceItems = newSourceItems
            lastUsedItem = newLastUsed
            val newKey = itemsKeyOf(newSourceItems, newLastUsed)
            val changed = newKey != lastDispatchedKey
            withUIContext {
                if (changed) {
                    lastDispatchedKey = newKey
                    controller.setSources(newSourceItems, newLastUsed)
                }
                loadLastUsedSource()
            }
        }
    }

    private fun loadLastUsedSource() {
        lastUsedJob?.cancel()
        lastUsedJob = preferences.lastUsedCatalogueSource().changes()
            .drop(1)
            .onEach {
                lastUsedItem = getLastUsedSource(it)
                withUIContext {
                    controller.setLastUsedSource(lastUsedItem)
                }
            }.launchIn(scope)
    }

    private fun getLastUsedSource(value: Long): SourceItem? {
        return (sourceManager.get(value) as? CatalogueSource)?.let { source ->
            val sourceId = source.id.toString()
            val isPinned = sourceId in preferences.pinnedCatalogues().get()
            val isHidden = sourceId in preferences.hiddenSources().get()
            if (isPinned || isHidden) {
                null
            } else {
                SourceItem(source, LangItem(LAST_USED_KEY), isPinned)
            }
        }
    }

    fun updateSources() {
        loadSources()
    }

    fun markItemsDisplayed(items: List<SourceItem>, lastUsed: SourceItem?) {
        lastDispatchedKey = itemsKeyOf(items, lastUsed)
    }

    fun onDestroy() {
        lastUsedJob?.cancel()
        lastUsedJob = null
        scope.cancel()
        lastSources = sourceItems
        lastUsedItemRem = lastUsedItem
    }

    /**
     * Returns a list of enabled sources ordered by language and name.
     *
     * @return list containing enabled sources.
     */
    private fun getEnabledSources(): List<CatalogueSource> {
        val languages = preferences.enabledLanguages().get()
        val hiddenCatalogues = preferences.hiddenSources().get()

        return sourceManager.getCatalogueSources()
            .filter { it.lang in languages || it.id == LocalSource.ID }
            .filterNot { it.id.toString() in hiddenCatalogues }
            .sortedBy { "(${it.lang}) ${it.name}" }
    }

    companion object {
        const val PINNED_KEY = "pinned"
        const val LAST_USED_KEY = "last_used"

        private var lastSources: List<SourceItem>? = null
        private var lastUsedItemRem: SourceItem? = null

        fun onLowMemory() {
            lastSources = null
            lastUsedItemRem = null
        }
    }
}
