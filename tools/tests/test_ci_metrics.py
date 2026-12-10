import unittest

from tools.ci_metrics import summarize


class CiMetricsTest(unittest.TestCase):
    def test_summarizes_completed_runs_and_parallel_fast_jobs(self):
        runs = [{"id": 1, "status": "completed", "conclusion": "success"},
                {"id": 2, "status": "completed", "conclusion": "failure"},
                {"id": 3, "status": "in_progress", "conclusion": None}]
        jobs = {1: [{"name": "Web App Lint & Build", "started_at": "2026-01-01T00:00:00Z",
                     "completed_at": "2026-01-01T00:04:00Z"}],
                2: [{"name": "Simulator Syntax & Unit Checks", "started_at": "2026-01-01T00:00:00Z",
                     "completed_at": "2026-01-01T00:06:00Z"}]}
        report = summarize(runs, jobs)
        self.assertEqual(report["completed_runs"], 2)
        self.assertEqual(report["success_rate"], 0.5)
        self.assertEqual(report["fast_job_max_seconds"], 360)
        self.assertEqual(report["fast_job_under_5m_rate"], 0.5)


if __name__ == "__main__":
    unittest.main()
