package eu.kanade.tachiyomi.ui.base.presenter

import androidx.annotation.CallSuper
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

open class BaseCoroutinePresenter<T> {
    var presenterScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val viewCollectorJobs = mutableListOf<Job>()
    private var weakView: WeakReference<T>? = null
    protected val view: T?
        get() = weakView?.get()

    /**
     * Attaches a view to the presenter.
     *
     * @param view a view to attach.
     */
    open fun attachView(view: T?) {
        weakView = view?.let(::WeakReference)
    }

    protected fun registerViewJob(job: Job) {
        synchronized(viewCollectorJobs) {
            viewCollectorJobs.add(job)
        }
        job.invokeOnCompletion {
            synchronized(viewCollectorJobs) {
                viewCollectorJobs.remove(job)
            }
        }
    }

    open fun onCreate() {
    }

    @CallSuper
    open fun onDestroyView() {
        val jobsToCancel = synchronized(viewCollectorJobs) {
            val copy = viewCollectorJobs.toList()
            viewCollectorJobs.clear()
            copy
        }
        jobsToCancel.forEach { it.cancel() }
        weakView = null
    }

    @CallSuper
    open fun onDestroy() {
        onDestroyView()
        presenterScope.cancel()
    }
}
