# Swypent 1.1.0 release compliance review

Review date 2026-12-08. Release owner RoyMatus. This complete review covers the cumulative Marathon and artwork changes in [epic #71](https://github.com/RoyMatus/Swypent/issues/71). Distribution is GitHub Releases. The Android package is `ru.itoltec.swypent`, versionName `1.1.0`, versionCode `2`. The candidate is [9d47a0bce00ca06bac92c7d9f71f57a57c202cb2](https://github.com/RoyMatus/Swypent/commit/9d47a0bce00ca06bac92c7d9f71f57a57c202cb2).

## Signed artifacts and metadata

| File | Distribution | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| `Swypent.apk` | GitHub | 91,794,768 | `6506106aa989c0c067c2c460053a65558575dd6bad4e3daf158a3c28034aa604` |
| `Swypent-1.1.0.aab` | Local archive | 93,236,181 | `b1ce9bcdbc7d1e3878adacc4a51d22f3f0f0187bf2a5a73bc5e3d684746b630b` |
| `update.json` | GitHub | 134 | `b0d31b961edf18b163d06f055ec4f34c70febddb4ef0a201caa7d2e6b23f8684` |
| `SHA256SUMS.txt` | GitHub | 158 | `ea502a6f2535d164e393485458237805048385e7bb068ca4ad2c51a1552bb0fb` |
| Public `local-release-provenance.json` | GitHub | 2,308 | `d803b04436529b0c2e6fc1f633e8217881c4e570342827f4fb790e7db24bfbb5` |

APK application certificate SHA-256 `da2bcf70f4b92e67120e677d4109485c800a3ded435b84ca10b5e9de56b0c578`. AAB upload certificate SHA-256 `d9342efe1be40e87d519509e23abde4e0baa11c65e77d7a6ca8c6a4e5918c595`. Both archives passed signature verification against the pinned certificates. The update metadata binds version 1.1.0/code 2 and the APK checksum.

Both signed manifests declare minSdk 24, targetSdk 36 and portrait MainActivity. The exact permission sets are vibration, Internet, network state, boot completed and the internal AndroidX receiver permission. Neither has a direct package installation permission or debug flag. The two archives contain the exact in-app privacy text and offline legal notices, including the complete RuStore SDK MIT notice and the notices for Tokyo Night, Noto and Open Sans. Every license linked in the app resolves in both archives.

## Current sources

| Source | Published date and scope |
| --- | --- |
| [RuStore application requirements](https://www.rustore.ru/help/developers/publishing-and-verifying-apps/requirement-apps) | No effective date shown. Read in full on 2026-12-08, including app behavior, privacy, safety, distribution and submission conditions. |
| [RuStore SDK documentation](https://www.rustore.ru/help/sdk) | No effective date shown. SDK redistribution and MIT terms, including the 2023–2026 RuStore notice. |
| [GitHub Terms of Service](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service) | Effective 2026-04-27. Reviewed repository, content rights, access, API usage and incorporated policies. |
| [GitHub Acceptable Use Policies](https://docs.github.com/en/site-policy/acceptable-use-policies/github-acceptable-use-policies) | No effective date shown. Reviewed content, conduct, rights, privacy and service use. |
| [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) | Effective 2026-04-27. Reviewed for GitHub's handling of requests to Releases. |
| [GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases), [Releases API](https://docs.github.com/en/rest/releases) | No effective date shown. Reviewed metadata, public downloads, uploaded assets and their limits. |
| [Licensing a repository](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository) | No effective date shown. Reviewed repository licensing and third-party rights. |

## Findings

| ID | Source and provision | Category | Status | Finding and evidence |
| --- | --- | --- | --- | --- |
| RS-1 | Requirements §§ 1.2, 2–4, 6–12 | Mandatory when submitting to RuStore | Not applicable | RuStore listing, declarations, age rating, moderation, store-only metadata and delivery are outside this GitHub Release. An existing listing for the exact package was not confirmed. |
| RS-2 | Requirements §§ 2.14, 5.3, 6.3, 8.1 and 8.4–8.5 | Shared behavior and permission checks | Compliant | The app stays playable when an update is skipped or the network is unavailable. The APK upgrade uses a browser and Android's existing installer. Signed artifacts contain no direct-install permission. In-place replacement preserved saved state. |
| RS-3 | Requirements §§ 5.1–5.4 and GitHub Privacy Statement | Shared data disclosure | Compliant | The app discloses local records and optional player name, save retention, network requests and SDK modules. Release preparation corrected obsolete postcard and first-launch deletion text and regenerated the offline HTML from the in-app text. Twelve paragraphs were compared after HTML decoding. Accounts, online user content, ad display and payments are inapplicable. |
| RS-4 | SDK MIT terms, GitHub ToS §§ C and D.3–D.6 | Mandatory redistribution terms | Compliant | The RuStore Update SDK 10.5.1 AARs lacked a packaged license in the inspected build. Release preparation added the official copyright and full MIT license to the app's offline notices. Both signed archives include the notice. |
| GH-1 | ToS §§ C and D.3–D.6, AUP §§ 2–6 and 8 | Mandatory content and rights | Compliant | The title and record art use approved source packs. The game ships attribution and relevant texts for bundled fonts and used themes, and source credits for music. |
| GH-2 | ToS § H, AUP §§ 5–6 and 8 | Mandatory access and sensitive information | Compliant | The source history scan found no matches for private-key headers, GitHub or AWS token patterns, or private signing-file types. Two tracked signing files are the public PEM certificates. Public release provenance excludes physical-device identifiers and machine paths. |
| GH-3 | About Releases and Releases API | Platform limits and project checks | Compliant | Stable tag and versioned link. Four public assets include the APK, update metadata, checksums and public provenance. GitHub creates the source archives. AAB stays in the local archive. GitHub allows up to 1,000 assets, with each under 2 GiB. |
| GH-4 | About Releases and the project delivery workflow | Project publication choice | Adopted | Reviewed English notes and an APK checksum accompany the release. Exact regression, signed verification and physical phone acceptance passed before publication. |
| QA-1 | Repository CI, release and test requirements | Project checks | Passed | Exact-main full run, signed offline launch and scenarios, certificate verification, Pixel 7 in-place update and public distribution check. |

## Required technical evidence and publication decision

The exact-main Full evidence SHA-256 is `7c02df3e1798b5c494e14676cbca2b12ae5e1d99822738be93da06ac566782f0`. It binds 136 Python, 183 passing Pester and 2 skipped, 99 JVM, 96 API 35 cases and the passing Sonar Quality Gate. The local signed verifier separately checked release lint, APK and AAB signatures, and actual signed emulated runtime. The signed runtime exercised intro, menu, settings, new game, pause, Continue and wall collision with a numeric game-over score.

The verified APK also started offline at 360 dp portrait width with 130% font scaling and system insets. The Classic and Solarized Light menu and board were viewed. A saved game restored after a cold launch. On Pixel 7, API 37, the same APK replaced the previous 1.0.0 installation. Its first-install timestamp and application identity were preserved. The control save persisted through cold launch on 1.0.0, continued after the update with the same score, snake length, theme and fruit location, and completed a normal game-over flow.

The exact signed review and supplemental prepublication checks passed. The release owner authorized publication to GitHub. RuStore was outside the publication scope.

The postpublication verifier downloaded all four public assets, checked their sizes and hashes against GitHub metadata and the public provenance, and verified the downloaded APK certificate. The 1.0.0 app detected the 1.1.0 release and dispatched an Android browser intent to GitHub from its update offer. The emulator installed the downloaded APK over 1.0.0, continued the same saved game, and then reported that 1.1.0 was current. Android redacts the browser intent path in system logs. The separate public verifier confirmed the exact release URL, tag commit and artifact URLs. [GitHub Release v1.1.0](https://github.com/RoyMatus/Swypent/releases/tag/v1.1.0).
