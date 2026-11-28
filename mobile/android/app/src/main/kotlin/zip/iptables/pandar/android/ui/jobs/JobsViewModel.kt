package zip.iptables.pandar.android.ui.jobs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.data.repository.PandarDataSource
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.PandarState
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.domain.status.statusMeta

enum class JobFilter(val label: String) {
    ALL("全部"),
    ACTIVE("进行中"),
    COMPLETED("已完成"),
    FAILED("失败 / 异常"),
}

data class JobsUiState(
    val loading: Boolean = true,
    val jobs: List<Job> = emptyList(),
    val printersById: Map<String, Printer> = emptyMap(),
    val searchQuery: String = "",
    val filter: JobFilter = JobFilter.ALL,
    val error: String? = null,
    val toast: String? = null,
    val inFlightId: String? = null,
    val clearingHistory: Boolean = false,
) {
    val filteredJobs: List<Job>
        get() = jobs.filter { job ->
            val matchesFilter = when (filter) {
                JobFilter.ALL -> true
                JobFilter.ACTIVE -> job.status.lowercase() in ACTIVE_STATUSES ||
                    job.print.status.lowercase() in ACTIVE_STATUSES
                JobFilter.COMPLETED -> job.status.equals("succeeded", ignoreCase = true) ||
                    job.status.equals("completed", ignoreCase = true) ||
                    job.print.status.equals("completed", ignoreCase = true)
                JobFilter.FAILED -> statusMeta(job.status).severity == Severity.CRITICAL ||
                    statusMeta(job.print.status).severity == Severity.CRITICAL ||
                    job.status.equals("stalled", ignoreCase = true) ||
                    job.status.equals("cancelled", ignoreCase = true)
            }
            if (!matchesFilter) return@filter false
            val q = searchQuery.trim()
            if (q.isEmpty()) return@filter true
            val printerName = printersById[job.printerId]?.name.orEmpty()
            job.artifact.filename.contains(q, ignoreCase = true) ||
                printerName.contains(q, ignoreCase = true) ||
                job.status.contains(q, ignoreCase = true)
        }

    companion object {
        private val ACTIVE_STATUSES = setOf("queued", "sent", "running", "printing", "paused", "preparing", "pending")
    }
}

internal data class JobsRequestState(
    val sessionGeneration: Long = 0,
    val loading: Boolean = true,
    val error: String? = null,
    val toast: String? = null,
    val inFlightId: String? = null,
    val searchQuery: String = "",
    val filter: JobFilter = JobFilter.ALL,
    val clearingHistory: Boolean = false,
)

internal fun jobsUiState(domain: PandarState, request: JobsRequestState): JobsUiState {
    val current = request.takeIf { it.sessionGeneration == domain.sessionGeneration }
        ?: JobsRequestState(sessionGeneration = domain.sessionGeneration)
    return JobsUiState(
        loading = current.loading,
        jobs = domain.jobs,
        printersById = domain.printers.associateBy { it.id },
        searchQuery = current.searchQuery,
        filter = current.filter,
        error = current.error,
        toast = current.toast,
        inFlightId = current.inFlightId,
        clearingHistory = current.clearingHistory,
    )
}

class JobsViewModel(private val pandar: PandarDataSource) : ViewModel() {
    private val request = MutableStateFlow(
        JobsRequestState(sessionGeneration = pandar.state.value.sessionGeneration),
    )
    private var loadJob: CoroutineJob? = null
    private var actionJob: CoroutineJob? = null

    val state: StateFlow<JobsUiState> = combine(
        pandar.state,
        request,
        ::jobsUiState,
    ).stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        jobsUiState(pandar.state.value, request.value),
    )

    init {
        viewModelScope.launch {
            pandar.state
                .map { it.sessionGeneration to it.hasSession }
                .distinctUntilChanged()
                .collect { (generation, hasSession) ->
                    if (request.value.sessionGeneration != generation) {
                        loadJob?.cancel()
                        actionJob?.cancel()
                        request.value = JobsRequestState(sessionGeneration = generation)
                        if (hasSession) load()
                    }
                }
        }
        if (pandar.state.value.hasSession) load()
    }

    fun load() {
        loadJob?.cancel()
        val generation = pandar.state.value.sessionGeneration
        loadJob = viewModelScope.launch { loadNow(generation) }
    }

    fun setSearchQuery(query: String) {
        val generation = pandar.state.value.sessionGeneration
        updateRequest(generation) { it.copy(searchQuery = query) }
    }

    fun setFilter(filter: JobFilter) {
        val generation = pandar.state.value.sessionGeneration
        updateRequest(generation) { it.copy(filter = filter) }
    }

    fun retry(jobId: String) {
        val generation = pandar.state.value.sessionGeneration
        actionJob = viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlightId = jobId, toast = null) }
            try {
                val command = pandar.retry(jobId)
                updateRequest(generation) {
                    it.copy(
                        inFlightId = null,
                        toast = "已重新下发任务（${command.status}）",
                    )
                }
                loadNow(generation)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        inFlightId = null,
                        toast = "重试失败：${error.message}",
                    )
                }
            }
        }
    }

    fun reprint(jobId: String) {
        val generation = pandar.state.value.sessionGeneration
        actionJob = viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlightId = jobId, toast = null) }
            try {
                val command = pandar.reprint(jobId)
                updateRequest(generation) {
                    it.copy(
                        inFlightId = null,
                        toast = "已创建复打任务（${command.status}）",
                    )
                }
                loadNow(generation)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        inFlightId = null,
                        toast = "复打失败：${error.message}",
                    )
                }
            }
        }
    }

    fun deleteJob(jobId: String) {
        val generation = pandar.state.value.sessionGeneration
        actionJob = viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlightId = jobId, toast = null) }
            try {
                pandar.deleteJob(jobId)
                updateRequest(generation) {
                    it.copy(inFlightId = null, toast = "已删除任务记录")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        inFlightId = null,
                        toast = "删除失败：${error.message}",
                    )
                }
            }
        }
    }

    fun clearHistory() {
        val generation = pandar.state.value.sessionGeneration
        actionJob = viewModelScope.launch {
            updateRequest(generation) { it.copy(clearingHistory = true, toast = null) }
            try {
                val outcome = pandar.clearJobs()
                updateRequest(generation) {
                    it.copy(
                        clearingHistory = false,
                        toast = "已清理 ${outcome.deletedCount} 条历史记录（保留 ${outcome.retainedActiveCount} 条进行中任务）",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        clearingHistory = false,
                        toast = "清理失败：${error.message}",
                    )
                }
            }
        }
    }

    private suspend fun loadNow(generation: Long) {
        updateRequest(generation) { it.copy(loading = true, error = null) }
        try {
            pandar.refreshJobs()
            updateRequest(generation) { it.copy(loading = false) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            updateRequest(generation) {
                it.copy(
                    loading = false,
                    error = error.message ?: "加载任务失败",
                )
            }
        }
    }

    private fun updateRequest(
        generation: Long,
        transform: (JobsRequestState) -> JobsRequestState,
    ) {
        request.update { current ->
            if (current.sessionGeneration == generation) transform(current) else current
        }
    }
}
