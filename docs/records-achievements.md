# Records & Achievements: Development and Verification

The local implementation covers team requirements 3.1–3.7. Its initial integration baseline combined course main `f476f5b` (2026-10-15) with team main `2d5ce71`, preserving Campaign mode, multiple waves, items, Infinite Mode, Settings, BGM, and audio caching. The formal acceptance criteria remain defined in [`teams/Chinese_can_fly.md`](../teams/Chinese_can_fly.md).

## Usage

- On the title screen, use Up/Down to select **Records & Achievements**, then press Space to open it. Records uses screen code 9, preserving the Infinite Mode shortcut I and screen code 8.
- Use Left/Right to switch between the **Records**, **Achievements** and **Stats** tabs; the bar at the top names all three and underlines the current one. Press Escape or Space to return to the menu.
- **Records** lists every completed run, not only the top ten, with its score, mode and completion date. Up/Down selects a run and scrolls the list when it does not fit. J switches between highest score first and newest first, and K between all modes, Campaign, Infinite and Story. Switching either selects the first run. Below the list are the selected run's score, enemies, play time, mode and play statistics; Infinite runs show "-" for the stage. Older Infinite runs also show "-" for the wave if none was recorded.
- **Achievements** shows each entry with an icon: the bronze, silver or gold medal of the highest unlocked tier (`RankBadge.forTier`), a trophy for an unlocked single-tier achievement, or a dimmed trophy while locked. A bar under the name fills towards the next tier, with the progress at its right (for example `13/20`); a complete achievement shows when it was finished instead, and a hidden one shows neither until it unlocks. Up/Down scrolls when the list does not fit.
- **Stats** shows the personal bests (highest score, most enemies, longest survival) and totals over every completed run: runs, enemies, play time, stages cleared, endings seen, shots, hits with accuracy, times hit, bosses and items. Abandoned runs leave no record, so they are not counted. Stages cleared counts the stage clears saved with each run, so runs saved before stage clears were kept add none.
- When an achievement unlocks during gameplay, a one-line notice slides in from the right on the status strip, the 28-pixel band between the HUD separator (y 40) and the bonus ship's path (y 70), kept clear of the bonus ship and bosses; Infinite Mode enemies and falling obstacles appear at its top and fall through it. To make room, the bonus ship flies at y 70 instead of 60 and bosses appear at y 86 instead of 78, so a passing bonus ship does not overlap the boss and the boss stays above the enemy formation, which starts at y 100 or lower. Grenades and active buffs are shown as icons at the left of the same strip, with two players' icons separated by `|`, and the notice uses the room right of them. It is a green box with the tier's medal or a trophy, the name and tier, and `+N` while more notices wait, and its border flashes for a moment once it has slid in; there is no room for the condition, and a long name is cut short. Notices come one at a time in the order they unlocked and stay 3 seconds, 2 while one more waits and 1.4 while two or more wait, with the achievement sound as each starts. They are shared by every game screen of the run (`hud.AchievementToast`) and only count time while a game screen is shown: each game screen restarts the clock when it opens, so a stage change does not cut one short, and slow frames still move them on; when the run ends, any notice not yet shown is left to the results screen. The results screen lists the achievements unlocked during that run, including those only checked once the run is over, each with its medal or trophy and a tiered one's name in its tier's color; six fit on a page, and when there are more the pages take turns every 3 seconds, with the heading showing which page, such as `New achievements: 1/2`. A tiered achievement shows its tier in both places, for example `Exterminator (Bronze)`.
- The profile is stored at `.space-invaders/profile.properties` under the user's home directory. Run records and achievement unlock times are saved together; personal bests are recalculated from the complete record history.

## Local Data Protection

The profile uses a versioned UTF-8 Properties file. Writes run on a separate thread: the system writes a temporary file, reads it back for validation, preserves the previous valid backup, and replaces the primary profile. When loading a corrupt profile, it preserves a copy of the corrupt data and attempts to restore a backup. If neither the primary profile nor its backup can be read successfully, the program reports the problem and disables automatic writes so the original data is not overwritten with an empty profile.

Abandoning a run does not create a completed-run record; achievements already unlocked are queued for saving immediately. Completed runs are saved asynchronously without blocking the results screen. Exiting through the menu, closing the window, or pressing Alt+F4 waits up to ten seconds for the background save queue. Timeouts or failures are reported. Forced process termination or power loss can still lose progress that has not yet been written.

After backup recovery, the page and log report the recovery and warn that recent progress may have been lost. Backup updates also use a validated temporary file before replacement. If the backup cannot be updated, the current write is aborted and the existing valid primary profile is preserved.

## Run Details (Profile Version 2)

Each run record also keeps its game mode and play statistics:

| Field | Source |
| --- | --- |
| `mode` | `CAMPAIGN`, `INFINITE` or `STORY`, set when Core starts the run. Custom levels and Time Attack leave no record. |
| `stage` | Highest stage started. Always 0 in Infinite Mode, which has no stages. |
| `waves` | Waves started over the whole run. In Infinite Mode this is the latest wave reached. |
| `shots` | Sum of the bullet counts of `ShotFiredEvent`. |
| `hits` | Number of `BulletHitEvent`s: player bullets that hit an enemy ship (formation enemy, bonus ship, summoned minion or boss), whether or not the hit defeats it. Grenades are not bullets and send no hit. Accuracy is hits ÷ shots; a run without shots has 0% accuracy. |
| `timesHit` | Number of `PlayerHitEvent`s. |
| `bosses` | Number of `BossDefeatedEvent`s. |
| `items` | Number of `ItemUsedEvent`s. |

`RunSession.listenTo` subscribes the session to each screen's event bus and drops repeated deliveries of the same event ID. The counts can be read during play through `RunSession.getStats()` and `getAccuracy()`, so achievements such as an accuracy goal on a stage clear can use the same counts the record keeps.

Only version 2 is read and written, and every record has a mode. Version 1 profiles and the `UNKNOWN` mode that earlier builds gave their records are no longer supported. The profile moved from `records-achievements.properties` to `profile.properties` at the same time, so the game never reads a profile saved before then and starts a new one; the old file and its `.bak` are left untouched next to it. During development, a branch without this change still uses the old file, so it does not see progress saved by a branch with it, and the other way round. A `profile.properties` with another version or an `UNKNOWN` record is invalid and handled as described under Local Data Protection.

## Achievements

Every achievement is defined in `records.Achievement`, and adding one means adding one constant there; `RecordsService` checks, saves and lists it without other changes. For example:

```java
public static final Achievement SHARPSHOOTER = add(define("sharpshooter",
        "Sharpshooter", "Finish a run with {target}% accuracy (50+ shots).")
        .run(Stat.ACCURACY_PERCENT, 50, 65, 80)
        .atLeast(Stat.SHOTS_FIRED, 50));
```

A definition has:

| Part | Meaning |
| --- | --- |
| ID | Saved in the profile. Never change the ID of an existing achievement. |
| Name and condition | `{target}` in the condition is replaced by the target of the tier shown. |
| Scope | `stage(...)`: one cleared Campaign or Story stage must reach the target, counting only that stage's values. `stageTotal(...)`: the values of every counted stage add up over the whole game. `run(...)`: one completed run must reach the target. `total(...)`: the values of every counted run add up over the whole game. Abandoned runs never count towards either total. |
| Stat | The value compared with the targets (`records.Stat`): enemies, active seconds, score, high scores beaten, stage, waves, shots, bullet hits, accuracy percent, times hit, bosses, items, completed runs, stages cleared, or endings seen. Stage number and accuracy cannot be added up, so they are not for `total` or `stageTotal`; score, completed runs and high scores are not counted per stage; stages cleared is for stage scopes only; endings seen is for `total` without requirements. A new kind of value is added there. |
| Targets | One to three increasing targets. With more than one they are the Bronze, Silver and Gold tiers, each unlocked and timed separately. |
| Requirements | `atLeast(stat, n)` and `atMost(stat, n)` limit which stages or runs count, for conditions such as "without losing a life" (`atMost(Stat.TIMES_HIT, 0)`) or "with at least 50 shots". |
| Hidden | `.hidden()`: the name and condition show as `???`, without progress, until the first tier unlocks. |

When `GameScreen` receives `LevelCompletedEvent`, `RunSession.stageCleared` creates a `StageClear` with the stage's shots, hits, lives lost, bosses, items, enemies, waves and active seconds, counted from the moment the stage started, and keeps it with the run. A `stage` achievement is checked against it at once (`RecordsService.stageCleared`), so it unlocks even if the run is abandoned later. The stage clears are saved with the run record only when the run is completed, so a `stageTotal` achievement, checked when a run is completed, never counts the stages of an abandoned run. Progress for both comes from the saved stage clears. A `run` achievement whose stat and requirements only use enemies defeated and active seconds is also checked during play, as Ace Pilot is; any other `run` or `total` achievement is checked when a run is completed.

Four examples show the parts: **Exterminator** has tiers for 100, 500 and 1000 enemies over every completed run, **Sharpshooter** has tiers for 50%, 65% and 80% accuracy in a run with at least 50 shots, the hidden **Untouchable** needs a stage cleared without losing a life, and **Clean Sweep** has tiers for 10, 25 and 50 stages cleared without losing a life over every completed run.

### Achievement List

The game defines these achievements, listed in this order on the records page. Each achievement keeps separate progress for 1-player and 2-player runs; "1P only" and "2P only" mark those listed in one track. Names and conditions are translated into Korean in `engine.LanguageManager`; `LanguageManagerTest` fails if an achievement lacks either language.

| ID | Name (English / Korean) | Condition | Scope | Targets | Notes |
| --- | --- | --- | --- | --- | --- |
| `first_run` | First Flight / 첫 비행 | Complete your first run. | total | 1 | 1P only |
| `first_enemy` | First Contact / 첫 교전 | Defeat your first enemy. | run | 1 | 1P only |
| `twenty_enemies` | Ace Pilot / 에이스 파일럿 | Defeat 20 enemies in one run. | run | 20 | |
| `sixty_seconds` | Still Flying / 계속 비행 중 | Survive 60 active seconds in one run. | run | 60 | |
| `beat_high_score` | Top That / 기록을 넘어라 | Beat a previous run's high score. | run | 1 | |
| `all_endings` | Every Ending / 모든 엔딩 | See all four story endings. | total | 4 | 1P only |
| `better_together_campaign` | Better Together / 함께라서 더 좋아 | Clear all Campaign stages in one 2-player run. | run | 7 | 2P only |
| `exterminator` | Exterminator / 섬멸자 | Defeat enemies in total. | total | 100 / 500 / 1000 | |
| `sharpshooter` | Sharpshooter / 명사수 | Finish a run with the accuracy, with at least 50 shots. | run | 50% / 65% / 80% | |
| `untouchable` | Untouchable / 무적 | Clear a stage without losing a life. | stage | 1 | Hidden, 1P only |
| `clean_sweep` | Clean Sweep / 완벽한 클리어 | Clear stages without losing a life. | stageTotal | 10 / 25 / 50 | |
| `boss_hunter` | Boss Hunter / 보스 사냥꾼 | Defeat bosses in total; Bronze is the first boss. | total | 1 / 5 / 15 | |
| `flawless_boss` | Flawless Duel / 완벽한 보스전 | Clear a stage in which a boss was defeated without losing a life. | stage | 1 | Hidden |
| `no_items` | Bare Hands / 맨몸 비행 | Clear a stage without using an item. Items are used when collected. | stage | 1 | |
| `supply_runner` | Supply Runner / 보급 전문가 | Use items in total. | total | 10 / 50 / 100 | |
| `campaign_conqueror` | Campaign Conqueror / 캠페인 정복 | Clear all Campaign stages in one 1-player run. | run | 7 | 1P only |
| `endless_front` | Endless Front / 끝없는 전선 | Reach waves in one run, in any mode. | run | 10 / 20 / 30 | |
| `high_scorer` | High Scorer / 고득점 | Score points in one run. | run | 2000 / 5000 / 10000 | |
| `veteran` | Veteran / 베테랑 | Complete runs. | total | 10 / 25 / 50 | |
| `long_flight` | Long Haul / 장기 비행 | Fly active seconds in total (30 minutes, 1 hour, 3 hours). | total | 1800 / 3600 / 10800 | |

Campaign Conqueror and Better Together both count the distinct Campaign stages cleared in one completed run (`Stat.CAMPAIGN_STAGES_CLEARED`), which counts Campaign runs of either player mode; the track keeps 1-player and 2-player runs apart. Sharpshooter's first tier is its original 50% target under the same ID, so an earlier unlock loads as Bronze.

The records page shows a `run` achievement's progress from the best counted run, and a `total` one's from every counted run added up. Both are rebuilt from the saved runs, so progress is not stored separately. When a run is completed, `run` achievements are checked against the best counted run, so a newly added achievement that an earlier run already reached unlocks then.

The existing six achievements (First Flight, First Contact, Ace Pilot, Still Flying, Top That and Every Ending) are single-tier definitions with their original IDs and conditions, so their unlock states and times load unchanged. Each saved achievement entry is one tier: an entry without a `tier` field is the first tier, so profiles saved before tiers existed load as they are, and single-tier achievements are still saved without one. Achievement IDs the build does not define are kept and saved again instead of rejecting the profile, so a profile written by a branch with more achievements still loads. A branch without this achievement system cannot do the same: it rejects achievement IDs it does not define, repeated IDs (as the tiers of one achievement are saved) and more achievement entries than it defines. Once the profile holds an unlock of a newer achievement or of a second tier, such a branch treats it as corrupt, as described for version 2 above: it restores the `.bak` if that is still readable, otherwise it shows an empty profile and blocks writes. No file is overwritten, and the profile reads normally again on a branch with this achievement system. A version 2 record can also store its stage clears as `record.N.stages` and `record.N.stage.M` (the nine `StageClear` values separated by commas); builds without them ignore these keys, and records without them have no saved stages, so the profile stays version 2.

## Gameplay Integration and Shared Interfaces

Campaign mode covers normal and special enemies defeated by bullets, Orbital Annihilator beams, or Chameleon Hull contact. Infinite Mode covers Zigzag enemies defeated by bullets. All of these paths connect to requirement 3.5 through `EnemyDefeatedEvent` and the shared `GameplayEventPublisher`. Each enemy retains a stable event ID, and the service ignores duplicate events. Shield absorption, escaped enemies, and player collisions in Infinite Mode do not count as enemy defeats. A defeated boss sends `EnemyDefeatedEvent` as well as `BossDefeatedEvent`, so it counts as an enemy defeat and as a boss; minions a boss summons do not count as enemy defeats. Future valid defeat paths must also use this interface.

The Records page can be opened from the title menu and returns to it, preserving Settings navigation and the Infinite Mode shortcut. Both modes display HUD unlock notifications and a summary of achievements unlocked during the run. Campaign victory titles, Infinite Mode replay navigation, existing item rendering, and BGM transitions are preserved. The achievement proposed by Octopus for completing a Campaign stage for the first time is not in the current achievement set; with stage achievements it can be added as one `stage` definition (see [Achievements](#achievements)).

## Verification

Run the following commands from the game repository root:

```powershell
powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\build.ps1
powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\test-records.ps1
.\gradlew.bat test --tests "records.*"
```

`test-records.ps1` runs the standalone records, gameplay integration and course wave-list checks. They cover field validation, run modes and statistics collected from the gameplay events, version 2 persistence across restarts, rejection of version 1 profiles and `UNKNOWN` records, active-time accounting, duplicate completion handling, boundary conditions for the existing achievements, scrolling the achievement list, ranking order and the ten-entry limit, recovery after restart, backup-recovery warnings, preservation of original files when recovery is unavailable, protection of the valid primary profile when backup writes fail, and event handling after a run has closed. The achievement definitions are tested by JUnit, which `test-records.ps1` does not run: `AchievementDefinitionTest` covers achievement progress, tiers, hidden entries, requirements, stage achievements, the example achievements and kept unlock times, and `AllEndingsAchievementTest` and `EndingSaveTest` cover Every Ending and saved endings.

Verification on 2026-11-23: `testRecords`, `smokeTest` and `test` passed with 159 Java source files, with 431 records checks, 55 gameplay integration checks, the course wave-list checks and 656 JUnit tests, 42 of them in `AchievementDefinitionTest`. `ItemStatusTest` covers the status strip icons and `AchievementToastTest` the notices: three unlocks at once shown in order with shorter times while others wait, a stage change not cutting one short, notices moving on at 8 to 10 frames a second, and pixel checks that a notice never draws outside the strip or over the item icons; `ScoreScreenAchievementsTest` covers the results screen's icons, tier colors and pages and the room left above its prompt with a failed stage, a new record and a full page; `TopLaneLayoutTest` checks that the strip, the bonus ship, the boss and the formation do not overlap. `RunBrowsingTest` covers the sorted and filtered run lists and the cumulative stats, and the records checks press every records page key through the screen and draw every tab, order and filter with 0, 1 and 12 runs.

The initial verification on 2026-10-15 ran with 60 Java source files, 104 records checks and 35 gameplay integration checks. Its checks call the actual collision handlers and cover normal and special enemies across the three defeat paths, repeated calls, shield absorption, Infinite Mode defeats/escapes/collisions, exclusion of countdowns and ending animations, abandonment, the 60-second achievement trigger, natural-death records, the I shortcut, and replay in both modes.

The tests also cover recovery of 80 queued records after a separate process exits, achievement-threshold rechecks on the final frame, and profile protection. Offscreen renders produced by the actual drawing code were inspected for rankings, achievements, failure results, Infinite Mode results, and a Campaign victory summary with the five achievements of that time. Outputs are stored in the ignored `out/` directory. These checks do not establish that every stage has been manually played through, and the gameplay difficulty of the achievement targets, from the 20-defeat and 60-second thresholds to the tiers of Exterminator, Clean Sweep, Sharpshooter and the achievements added for KAN-43, has not been evaluated.

The KAN-43 achievements (Boss Hunter, Flawless Duel, Bare Hands, Supply Runner, Campaign Conqueror, Endless Front, High Scorer, Veteran and Long Haul) and Sharpshooter's tiers are tested in `AchievementDefinitionTest.GameExamples` at each boundary, one below and at every target (for example 9 and 10 waves, 1999 and 2000 points), and each test checks that a later qualifying run or stage does not unlock the same tier again.

## Compatibility Boundaries and Team Workflow

The implementation preserves Campaign victory/failure detection, the multi-wave constructor, difficulty settings, configured controls, audio caching, BGM, items, player assets, and Settings. A complete Campaign run and an Infinite Mode run ending in natural death share the same record history and rankings. Infinite Mode only ends when every life is lost, so pressing Escape after playing ends the run like a game over: the results screen shows and the run is recorded, counting towards cumulative achievements and the records page like any completed run. Escape before any active play leaves no record. Campaign and Story runs left before they end are still abandoned and leave no record. Both modes exclude startup waiting and ending animations from active play duration. The current course main branch has no gameplay pause; future pause support must call `RunSession.stopActiveSegment` and `RunSession.startActiveSegment`.

Main-branch synchronization was handled in a separate internal team PR. The seven requirement PRs were developed as a dependency chain from 3.1 through 3.7; later PRs included prerequisite commits until the earlier PRs were merged. All internal PRs targeted `clover0409/Invaders-SDP-24592:main`, using the course repository as a read-only upstream source for synchronization.
