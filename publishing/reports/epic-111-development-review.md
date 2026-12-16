# Epic #111 development review

[Implementation PR #121](https://github.com/RoyMatus/Swypent/pull/121) combines the nine [epic children](https://github.com/RoyMatus/Swypent/issues/111) in one delivery. The changes affect the local tools, tests, instructions and Android version. The Contacts change since v1.3.0 came from [PR #106](https://github.com/RoyMatus/Swypent/pull/106). The game code and dependencies were unchanged during #111.

## Child verification

Each worker verified a separate commit. The coordinator checked each integration on GitHub before closing the issue. Each issue link below leads to its evidence comment. Rows can cover the same tests. The inventory and documentation counts describe files, links or commands. Active work and waiting times are unknown.

| Child | Tested source | Integration | Focused results |
| --- | --- | --- | --- |
| [#112](https://github.com/RoyMatus/Swypent/issues/112#issuecomment-7767960246) | [dc64e50](https://github.com/RoyMatus/Swypent/commit/dc64e502e4a4b5d3095a0d35bb318aa831208f40) | [9955cfd](https://github.com/RoyMatus/Swypent/commit/9955cfd5c2bcee0e2d29624af07d6c9dba38c455) | Pester 6.2.0 EpicIssue, Development-Workflow and GitHub-Api (88 in 24.024 s) |
| [#113](https://github.com/RoyMatus/Swypent/issues/113#issuecomment-7767984179) | [fb9881d](https://github.com/RoyMatus/Swypent/commit/fb9881d512c05496d4823a85cdf8d8e2da1fcfd3) | [5cc4a06](https://github.com/RoyMatus/Swypent/commit/5cc4a06c88fc66ea04c03535daa1f3e8b6534b97) | Python selection, verification, quality, historical proof and checkpoint suites (105 in 56.881 s), Production selection audit (1527 in 0.206 s) |
| [#114](https://github.com/RoyMatus/Swypent/issues/114#issuecomment-7768336478) | [0f65514](https://github.com/RoyMatus/Swypent/commit/0f655145621c2ea38cdf79b617e90c5d2a7c8cb7) | [692b530](https://github.com/RoyMatus/Swypent/commit/692b5302ac230b9b03cb69b6e673965cba9b4a29) | Python (86 in 44.381 s), Pester (11 in 3.4 s) |
| [#115](https://github.com/RoyMatus/Swypent/issues/115#issuecomment-7768033839) | [542030f](https://github.com/RoyMatus/Swypent/commit/542030f86abbbbd9f9222d4bf1523b745e2b4faa) | [f2cd608](https://github.com/RoyMatus/Swypent/commit/f2cd60849a7b09b912f10080fd1e45b6da179ab8) | Pester 6.2.0 EpicPullRequest and GitHub-Api (47 in 9.967 s), Combined issue and pull request contracts (109 in 25.04 s) |
| [#116](https://github.com/RoyMatus/Swypent/issues/116#issuecomment-7768064406) | [62170a8](https://github.com/RoyMatus/Swypent/commit/62170a8251b5fe7680c17e264db5cdbfd5872275) | [758a7e1](https://github.com/RoyMatus/Swypent/commit/758a7e1bfcd7e7f70bdc9ed9a49021656ea770b7) | Pester (28 in 2.853 s) |
| [#117](https://github.com/RoyMatus/Swypent/issues/117#issuecomment-7768310557) | [d0e8d41](https://github.com/RoyMatus/Swypent/commit/d0e8d4108591e03474daf151aa0d9013cd9cc228) | [56729ae](https://github.com/RoyMatus/Swypent/commit/56729aea01597af0b427807a56910b2aaf81c9de) | Pester (45 in 8.36 s), RealEpicHandoffFixture (1 in 2.452 s) |
| [#118](https://github.com/RoyMatus/Swypent/issues/118#issuecomment-7768905474) | [d235bc6](https://github.com/RoyMatus/Swypent/commit/d235bc62eada20f1c3a1681c4062e8b733aa9d84) | [3238dcb](https://github.com/RoyMatus/Swypent/commit/3238dcbb8fc6e3205d660344633676675598ec45) | Pester (17 in 21.011 s) |
| [#119](https://github.com/RoyMatus/Swypent/issues/119#issuecomment-7769212250) | [2ff75a8](https://github.com/RoyMatus/Swypent/commit/2ff75a852ed6d2d9b7b1f7d47b228a76100312b2) | [f74837e](https://github.com/RoyMatus/Swypent/commit/f74837e8086b0371791e67dc8d49758d5b2a00e1) | Docs audit (88 in 1.266 s), Commands (16 in 3.508 s), Pester reused (112 in 164.217 s) |
| [#120](https://github.com/RoyMatus/Swypent/issues/120#issuecomment-7769233113) | [fd76dfc](https://github.com/RoyMatus/Swypent/commit/fd76dfc9a87fe809f996287f0b0706387c3e0b8a) | [49676d2](https://github.com/RoyMatus/Swypent/commit/49676d2ab22002a19b78e110bd5ad5279ae4fd94) | Python (4 in 5.53 s), Pester (5 in 18.779 s) |

For #119 the Pester results came from the preceding documentation revision `617e517`. The tooling and tests were identical. The final docs revision passed the link, example, test-reference and offline transfer checks. No child result authorized the final merge.

## What the real epic exposed

- After seven integrations, Git, GitHub and all seven original reports agreed. The tool identified #119 and #120 as eligible with no blocked children. It returned the same recommendations from the original checkout and another worktree using both a private folder and a manually copied file (45.907, 42.479 and 40.364 s). The single file correctly reported its missing predecessor. The GitHub issue, Project, branch and PR snapshots and the clean checkout identities were unchanged. Offline inspection retained local facts and asked for live verification. This simulated transfer on one host leaves receipt by another computer unconfirmed.
- The initial draft PR exposed a live relationship missing from the fixtures. Before opening #121 GitHub returned the epic branch. Afterwards it returned zero linked branches and exactly one open closing PR. The initial gate refused to merge. Two added tests reproduced the missing Full scope and missed guidance. The fix checks both directions of the native PR relationship, repository, numbered branch, base, PR identity and head SHA. A conflicting link, stale head or missing confirmation still blocks the merge.
- Running five suites together exposed nine failures when more than one GitHub API module remained loaded. The two harness fixtures now release their own temporary modules. All 108 cases passed together in 127.116 s on `551932a`. The independent #120 tests had already detected deliberately wrong results, including the missing comment and an ordinary PR report offered to a Full gate.

## Combined verification


The first Full attempt on `551932a` stopped after Python passed. Five preflight cases could not select the real module after the runner fixture had loaded its temporary preflight. The fixture now unloads its own two modules even after an assertion failure. The affected runner and verification suites then passed 39 cases with one platform skip in 12.283 s.

The final PR head was `1d462ab31b4914678671b453933977816e820956` against main `388b1f437209ee59f6f7c2e5303c5c90bd5c510f`. Local Windows verification used JDK 21, API 35 and two Gradle workers. GitHub Actions was not used. The result on this exact head was as follows.

| Stage | Result | Stage seconds |
| --- | --- | ---: |
| Python | 156 passed | 95.61 |
| Pester | 315 passed and two allowed platform skips | 228.77 |
| Gradle quality | Debug app and test APKs, 108 JVM cases, JaCoCo, lint and detekt. 81 tasks executed and six from cache | 394.40 |
| Report validation | Passed | 0.46 |
| [PR Sonar Quality Gate](https://sonarcloud.io/dashboard?id=RoyMatus_Swypent&pullRequest=121) | Passed | 59.22 |
| Debug installation and launch | Passed | 1.91 and 2.33 |
| Android | 113 passed, zero skips or errors. XML time 803.327 s | 834.57 |

An old version-code 3 package record on the emulator caused a signature conflict despite an empty ordinary package listing. Removing only Swypent on the isolated emulator resolved installation. The first instrumentation run then failed one lighting check with 10 pixels beyond the existing RGB tolerance on SwiftShader. This matches the [earlier observation](epic-86-development-review.md). With NVIDIA host rendering on the same API 35 profile, the unchanged focused comparison passed in 83.442 s and all 113 cases passed together. That result applies to the host GPU. The SwiftShader discrepancy remains. No graphics or assertions changed.

The runner verified checkpoints from the same head for Python, Pester, quality and quality reports. The table gives their original costs. Sonar, installation, launch and instrumentation ran again. The final gate validated all ten required stages. The read-only guidance command found the open PR by epic number, required Full, verified nine integrations and reported no stale children. No recommendation triggered a delivery action. After publication the tool read the updated snapshot and nine original reports and returned Complete with verified epic scope and no unknown items.

## Release verification

The squash merge [f79ae19](https://github.com/RoyMatus/Swypent/commit/f79ae19348ffb92dceae04d888dbffc61f980ba2) preserved the tested Git tree. The first exact-main Sonar gate passed in 211.14 s but logged a missing local Android lint XML in the detached release worktree.

The detached release worktree regenerated Android lint locally in 27 s. The second exact-main promotion and Sonar gate passed in 159.614 s with the report available. Lint recorded 428 warnings and zero errors. The scanner excluded 12 warnings on the app build script outside its analysis scope (eight GradleDependency, three NewerVersionAvailable and one OldTargetApi). The local report retains those findings.

[1.3.2, code 6](https://github.com/RoyMatus/Swypent/releases/tag/v1.3.2) follows 1.3.0 (4) on GitHub and accounts for 1.3.1 (5) already used in the repository. Signed APK and AAB verification took 541.79 s. The [compliance report](release-v1.3.2-compliance.md) records the artifact identities, source review, signed smoke, offline and small-screen checks and in-place updates on API 35 and Pixel 7. A RuStore listing shared through Contacts returned HTTP 404 before publication. The release notes disclose the limitation. No RuStore changes were made.

At level 8 on Pixel 7, a 270 × 600 sample of the screen recording showed normal movement, a turn, acceleration during a stationary hold and slowing after release. Over 0.20 s intervals the upper edge of the selected green pixels moved up 22, 93 and 20 pixels respectively (1.50–1.70, 1.75–1.95 and 2.00–2.20 s). These are approximate rendered displacements. The game resumed, finished and returned to the menu. The original start level was restored.

The first upload connection closed after tag and draft creation. Readback found the correct commit and one empty draft. A temporary recovery version of the publisher was restricted to that draft and the reviewed inputs. It repeated the preview, full evidence and signature checks, accepted only matching assets and verified the complete set again before publishing. The protected tag and draft were reused. The original postpublication verifier downloaded all four assets anonymously and checked the package, version, certificate, provenance and digests. Verification took 37.11 s. GitHub returned the same release as latest.

The first live check on the previous signed APK reported an anonymous GitHub request limit. Dismissing it returned to a playable menu. The owner requested that the retry after the cooldown be skipped. The in-game newer-version prompt, browser handoff and current-version response remain unverified. The public file verification passed independently.

## Archive verification

Three non-release tags retain the original commits. The GitHub Contents API returned the same seven blobs by branch and tag. Local recomputation verified the Git object IDs and SHA-256 digests. No original archive entered main.

| File at archive tag | Original commit | SHA-256 |
| --- | --- | --- |
| [menu_start_scene_dracula.webp](https://github.com/RoyMatus/Swypent/blob/archive/dracula-start-castle-art-v1/publishing/design/dracula-start-castle-v1/menu_start_scene_dracula.webp) | `f544d51ef3e5ea445ea4b18b481da788037c2935` | `4240252e08a35a2f04f17cf5c86d17e95097029413f743740a8daa67e0c0ce10` |
| [INTEGRATION.md](https://github.com/RoyMatus/Swypent/blob/archive/game-over-results-art-v1/publishing/design/game-over-results-v1/INTEGRATION.md) | `13b03b1f845abf1f3c04433795b2dde2b7ae8b5e` | `3e8f9f2b259d5ba5342c5973a00b62dd2191280b449c240a868ff3fca862ab5f` |
| [manifest.json](https://github.com/RoyMatus/Swypent/blob/archive/game-over-results-art-v1/publishing/design/game-over-results-v1/manifest.json) | `13b03b1f845abf1f3c04433795b2dde2b7ae8b5e` | `bf08980cfbe5ed0c3b47a0037f5ba37accedbd2c1a63013a2706189255ed62c8` |
| [preview-1.jpg](https://github.com/RoyMatus/Swypent/blob/archive/game-over-results-art-v1/publishing/design/game-over-results-v1/preview-1.jpg) | `13b03b1f845abf1f3c04433795b2dde2b7ae8b5e` | `affbd3668b4f7c115504a32500456d0b7868dd19ce44524f7e688281ee3c9d14` |
| [preview-2.jpg](https://github.com/RoyMatus/Swypent/blob/archive/game-over-results-art-v1/publishing/design/game-over-results-v1/preview-2.jpg) | `13b03b1f845abf1f3c04433795b2dde2b7ae8b5e` | `d2d52c14bb4e9d6a74ad6f7b4abc9ab7bb39ff35aecec31724232d5205a0e02d` |
| [preview-3.jpg](https://github.com/RoyMatus/Swypent/blob/archive/game-over-results-art-v1/publishing/design/game-over-results-v1/preview-3.jpg) | `13b03b1f845abf1f3c04433795b2dde2b7ae8b5e` | `67267ab6fcd35bb0b354171404e9e5acaed0cf4624db77c9ce2b87c6e4ee3780` |
| [Swypent-SFX-24.zip](https://github.com/RoyMatus/Swypent/blob/archive/themed-sfx-24-v1/publishing/design/themed-sfx-24-v1/Swypent-SFX-24.zip) | `c2f37a71aecb045348ef95d0f8fc5f67d414d423` | `38437208c624b159c642c07eb0941787714e9c7fd32d9a4273505a1e0e90ec65` |

## Follow-up

The longest measured final step was Android instrumentation. The renderer difference warrants separate investigation before changing a tolerance. Keep the existing comparison and capture the GPU, image and per-channel differences when it recurs. Keep the native closing-PR fixture alongside the linked-branch fixture. For future release tooling, exercise recovery from a connection failure after draft creation and test both partial and conflicting uploads. The interrupted upload did not require a replacement tag or a second release.

These are follow-up suggestions. No new tickets were created. Overall delivery duration and the ratio of active work to waiting are unknown. Reused checkpoints were verified against unchanged inputs. The measured times do not establish a speedup.
