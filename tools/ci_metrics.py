"""Collect a rolling CI success and fast-job duration baseline from GitHub Actions."""

import json
import os
from datetime import datetime
from pathlib import Path
from urllib.request import Request, urlopen


FAST_JOBS = ("Validate Docker Compose", "Backend & Kafka Transform Unit Tests",
             "Web App Lint", "Simulator Syntax")


def get_json(path, token):
    request = Request("https://api.github.com" + path, headers={
        "Accept": "application/vnd.github+json",
        "Authorization": "Bearer " + token,
        "X-GitHub-Api-Version": "2022-11-28",
    })
    with urlopen(request, timeout=15) as response:
        return json.load(response)


def duration_seconds(job):
    if not job.get("started_at") or not job.get("completed_at"):
        return None
    start = datetime.fromisoformat(job["started_at"].replace("Z", "+00:00"))
    end = datetime.fromisoformat(job["completed_at"].replace("Z", "+00:00"))
    return max(0, (end - start).total_seconds())


def summarize(runs, jobs_by_run):
    completed = [run for run in runs if run.get("status") == "completed"]
    fast_durations = []
    for run in completed:
        durations = [duration_seconds(job) for job in jobs_by_run.get(run["id"], [])
                     if job.get("name", "").startswith(FAST_JOBS)]
        durations = [value for value in durations if value is not None]
        if durations:
            fast_durations.append(max(durations))
    return {
        "completed_runs": len(completed),
        "successful_runs": sum(run.get("conclusion") == "success" for run in completed),
        "success_rate": (sum(run.get("conclusion") == "success" for run in completed) / len(completed)
                         if completed else None),
        "fast_job_duration_seconds": fast_durations,
        "fast_job_max_seconds": max(fast_durations) if fast_durations else None,
        "fast_job_under_5m_rate": (sum(d < 300 for d in fast_durations) / len(fast_durations)
                                   if fast_durations else None),
    }


def main():
    repo = os.environ["GITHUB_REPOSITORY"]
    token = os.environ["GITHUB_TOKEN"]
    runs = get_json(f"/repos/{repo}/actions/workflows/ci.yml/runs?status=completed&per_page=30", token)["workflow_runs"]
    jobs = {run["id"]: get_json(f"/repos/{repo}/actions/runs/{run['id']}/jobs?per_page=100", token)["jobs"]
            for run in runs}
    report = summarize(runs, jobs)
    output = Path("target/kiq47-ci-metrics.json")
    output.parent.mkdir(exist_ok=True)
    output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))
    if report["success_rate"] is not None and report["success_rate"] < 0.95:
        print("::warning::CI success rate is below 95%")
    if report["fast_job_max_seconds"] is not None and report["fast_job_max_seconds"] >= 300:
        print("::warning::A fast CI job took at least 5 minutes")
    if os.getenv("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write("## KIQ-47 CI baseline\n\n```json\n" + json.dumps(report, indent=2) + "\n```\n")


if __name__ == "__main__":
    main()
