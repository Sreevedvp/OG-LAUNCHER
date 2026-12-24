# Test cases

The rules of OG Launcher are checked against the files in this folder. To add a case, add a line. No code is needed.

| File | Checks | Used by |
|---|---|---|
| `lock_timer.csv` | time left in a lock after clock changes, restarts and bad data | `LockTimerTest` |
| `limits.csv` | when a limit warns, is reached, or is put off | `LimitEngineTest` |
| `guard.csv` | which app may stay on screen during a lock, limit or call | `GuardTest` |
| `streaks.csv` | focus streaks and totals | `LockHistoryTest` |
| `weekly.csv` | which weekly alerts a week of use produces | `WeekReviewTest` |
| `weekly_due.csv` | when the weekly review is sent | `WeekReviewTest` |
| `crashes.csv` | the probable cause and grouping of crashes | `CrashReportTest` |
| `app_names.csv` | the letter and search behaviour for real app names | `AppNamesTest` |
| `usage/*.csv` | raw phone events, and the visits they must produce | `UsageScenariosTest` |

Lines starting with `#` are comments. Fields are separated by `|`. Every line has a name first, which is shown when it fails.
`usage` files list events first, then a line `=>`, then the expected visits as `app|start|end`.
