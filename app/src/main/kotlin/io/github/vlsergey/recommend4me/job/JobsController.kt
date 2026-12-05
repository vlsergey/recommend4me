package io.github.vlsergey.recommend4me.job

import io.github.vlsergey.recommend4me.api.JobsApi
import io.github.vlsergey.recommend4me.api.model.CatalogueProgress
import io.github.vlsergey.recommend4me.api.model.JobRequest
import io.github.vlsergey.recommend4me.api.model.JobState as ApiJobState
import io.github.vlsergey.recommend4me.api.model.JobStatus
import io.github.vlsergey.recommend4me.api.model.SourceMode as ApiSourceMode
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.Stores
import java.time.ZoneOffset
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class JobsController(private val jobs: Jobs, private val stores: Stores, private val contexts: SourceContexts) :
    JobsApi {

    override fun listJobs(): ResponseEntity<List<JobStatus>> =
        ResponseEntity.ok(stores.sources.filter { s -> s.source.catalogueJobs != null }.map { status(it.id) })

    override fun startJob(source: String, jobRequest: JobRequest): ResponseEntity<JobStatus> {
        withJobs(source)
        val started = jobs.start(source, SourceMode.valueOf(jobRequest.mode.name))
        return ResponseEntity.status(if (started) HttpStatus.ACCEPTED else HttpStatus.CONFLICT).body(status(source))
    }

    override fun cancelJob(source: String): ResponseEntity<JobStatus> {
        withJobs(source)
        jobs.cancel(source)
        return ResponseEntity.ok(status(source))
    }

    /** Refused as not found when no source [source] has jobs of the catalogue (#65: once 409 of an idle job). */
    private fun withJobs(source: String) {
        if (stores.source(source)?.source?.catalogueJobs == null)
            Refusal.NO_SUCH_SOURCE.notFound("No source $source with jobs")
    }

    private fun status(source: String): JobStatus {
        val p = jobs.status(source)
        return JobStatus(
            source = source,
            state = ApiJobState.valueOf(p.state.name),
            processed = p.processed,
            total = p.total,
            newItems = p.newItems,
            errors = p.errors,
            mode = p.mode?.let { ApiSourceMode.valueOf(it.name) },
            resumable = jobs.resumable(source)?.let { ApiSourceMode.valueOf(it.name) },
            phase = p.phase,
            phaseStartedAt = p.phaseStartedAt?.atOffset(ZoneOffset.UTC),
            messageKey = p.messageKey,
            failure = p.failure,
            loggedIn = p.loggedIn,
            startedAt = p.startedAt?.atOffset(ZoneOffset.UTC),
            finishedAt = p.finishedAt?.atOffset(ZoneOffset.UTC),
            catalogue = catalogue(source),
        )
    }

    /** How far the whole catalogue is loaded, as the source tells it. */
    private fun catalogue(source: String): CatalogueProgress? {
        val jobs =
            stores.source(source)?.source?.catalogueJobs?.takeIf { SourceMode.SCRAPE_ALL in it.modes } ?: return null
        return jobs.scrapeProgress(contexts.of(source))?.let {
            CatalogueProgress(it.stage, it.done, it.total, it.complete)
        }
    }
}
