import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api, failure, unwrap, type JobStatus, type SourceMode } from "@/api/client";
import { type Reading, useRefreshable } from "@/components/Refreshable";

export const ACTIVE = new Set<JobStatus["state"]>(["RUNNING", "CANCELLING"]);

export function isActive(job: JobStatus | undefined): boolean {
  return job !== undefined && ACTIVE.has(job.state);
}

/**
 * The load of the whole catalogue was started and has not come to the end: it can be continued,
 * across runs of the job and restarts of the application.
 */
export function catalogueUnfinished(job: JobStatus | undefined): boolean {
  const c = job?.catalogue;
  return c ? !c.complete && c.stage !== "none" : job?.resumable === "SCRAPE_ALL";
}

/** The reading of the jobs of every scraping source. */
export const JOBS_READING: Reading<JobStatus[]> = {
  queryKey: ["jobs"],
  queryFn: async () => unwrap(await api.GET("/api/jobs")),
};

/** Whether a job runs: read again soon then, whatever the choice. */
export const jobRuns = (jobs: JobStatus[] | undefined) => !!jobs?.some(isActive);

/** The jobs of every scraping source, read as often as chosen in a job's dialog, and while one runs. */
export function useJobs() {
  return useRefreshable("jobs", JOBS_READING, jobRuns);
}

function putJob(jobs: JobStatus[] | undefined, job: JobStatus): JobStatus[] {
  return [...(jobs ?? []).filter((j) => j.source !== job.source), job];
}

export function useStartJob() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ source, mode }: { source: string; mode: SourceMode }) => {
      const result = await api.POST("/api/sources/{source}/job", { params: { path: { source } }, body: { mode } });
      // 409: one runs already, or the source has no such mode — the answer is the job as it is
      if (result.data) return result.data;
      const job = result.error as Partial<JobStatus> | undefined;
      if (result.response.status === 409 && job?.state) return job as JobStatus;
      throw failure(result);
    },
    onSuccess: (job) => queryClient.setQueryData<JobStatus[]>(["jobs"], (jobs) => putJob(jobs, job)),
  });
}

export function useCancelJob() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (source: string) => unwrap(await api.DELETE("/api/sources/{source}/job", { params: { path: { source } } })),
    onSuccess: (job) => queryClient.setQueryData<JobStatus[]>(["jobs"], (jobs) => putJob(jobs, job)),
  });
}
