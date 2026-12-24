package eu.kanade.tachiyomi.ui.reader.model

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow

data class ReaderChapter(val chapter: Chapter) {

    val stateFlow = MutableStateFlow<State>(State.Wait)
    var state: State
        get() = stateFlow.value
        set(value) {
            stateFlow.value = value
        }

    val pages: List<ReaderPage>?
        get() = (state as? State.Loaded)?.pages

    var pageLoader: PageLoader? = null

    var requestedPage: Int = 0

    private val references = AtomicInteger(0)

    fun ref() {
        references.incrementAndGet()
    }

    fun unref() {
        if (references.decrementAndGet() == 0) {
            synchronized(this) {
                if (references.get() == 0) {
                    if (pageLoader != null) {
                        Logger.d { "Recycling chapter ${chapter.name}" }
                    }
                    pageLoader?.recycle()
                    pageLoader = null
                    state = State.Wait
                }
            }
        }
    }

    sealed class State {
        object Wait : State()
        object Loading : State()
        class Error(val error: Throwable) : State()
        class Loaded(val pages: List<ReaderPage>) : State()
    }
}
