# Swypent 1.3.2 release compliance review

## Identity and scope

RoyMatus authorized the GitHub release. The delivery coordinator and an independent store compliance reviewer checked the signed candidate on 16 December 2026. Epic [#111](https://github.com/RoyMatus/Swypent/issues/111) triggers a complete review. Scope includes changes since the [1.3.0 review](release-v1.3.0-compliance.md), including sharing from Contacts.

[RoyMatus/Swypent](https://github.com/RoyMatus/Swypent/tree/f79ae19348ffb92dceae04d888dbffc61f980ba2) at `f79ae19348ffb92dceae04d888dbffc61f980ba2` builds `ru.itoltec.swypent` 1.3.2, code 6, minimum API 24 and target API 36. GitHub Releases is the only destination. No store upload, moderation request or console edits are authorized.

| File | Bytes | SHA-256 | Scope |
| --- | ---: | --- | --- |
| Swypent.apk | 98582672 | `903cd78201c71d11a9dd07472186102c3828f66810dad7e5ffcbbc589f905f1c` | GitHub, app signer |
| Swypent-1.3.2.aab | 99913901 | `8e8fea80011eed5190c5b1e66dc46aeb16d09f42e1282573c812496b2219fb5b` | Local only, upload signer |
| update.json | 134 | `7c64dd91db768daffd5d0940e822b5bf2da82920a4c7d70fdb38798522533c8a` | GitHub |
| SHA256SUMS.txt | 158 | `69df0174e343e22b307067fe9292fa173b73c5fbaacf342cb363f8b5b4ffb6db` | GitHub |
| local-release-provenance.json | 2309 | `fc91ad804052bb1d832329076637c16f1eeb2d11411314063ad7ea3d2da18d40` | GitHub |

Public SHA-256 certificate pins checked against the signed build and public certificates

- APK app certificate `da2bcf70f4b92e67120e677d4109485c800a3ded435b84ca10b5e9de56b0c578`
- AAB upload certificate `d9342efe1be40e87d519509e23abde4e0baa11c65e77d7a6ca8c6a4e5918c595`

The English notes file had SHA-256 `208cbf1f541d83a57ed4f71a635abef3df8b3a4950a413599da93b7a5b404625`. The console status, public URL and release metadata were reviewed on the same date.

## Distribution and sources

The owner authorized one stable GitHub Release. This is a full review for a release epic. There is no RuStore submission in this delivery. The review on 16 December 2026 covered the following current sources and applicable linked policies. No material change to the obligations applied in the 1.3.0 review was identified.

| Source | Scope reviewed and dates shown |
| --- | --- |
| [RuStore requirements](https://www.rustore.ru/help/developers/publishing-and-verifying-apps/requirement-apps) | Complete §§1–12.2. No overall effective date shown. §10.2 gives up to seven days for ordinary moderation and up to two weeks in individual cases. |
| [RuStore SDK](https://www.rustore.ru/help/sdk), [in-app updates 10.5.1](https://www.rustore.ru/help/sdk/updates/kotlin-java/10-5-1), [privacy policy](https://www.rustore.ru/help/legal/privacy-policy-users) | MIT notice for 2023–2026, flexible update flow and privacy revision of 11 November 2026. |
| [GitHub Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service), [Additional Product Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-for-additional-products-and-features), [Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) | Effective 27 April, 27 August and 27 April 2026 respectively. Terms §§B–D and G–I cover accounts, content rights and APIs. Additional terms have no separate Releases clause. Requests disclose service usage and IP addresses. |
| [Acceptable Use Policies](https://docs.github.com/en/site-policy/acceptable-use-policies/github-acceptable-use-policies), [repository licensing](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository) | AUP §§1–11 and linked policies on impersonation, private information, malware, trade controls, branding and community conduct. GitHub allows a repository without a project-wide open-source license. Third-party obligations still apply. |
| [About releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases), [Releases API](https://docs.github.com/en/rest/releases), [API guidance](https://docs.github.com/en/rest/using-the-rest-api/best-practices-for-using-the-rest-api), [rate limits](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api) | Tags, automatic source archives, at most 1,000 uploaded assets per release, each under 2 GiB. Anonymous REST limit of 60 requests per hour per IP. |

## Source and distribution findings

- **RuStore §§1.2, 6–7, 10–12.** Store submission metadata, age selection in the console, listing media, promotion, reviews and moderation actions do not apply to a GitHub-only delivery. The console showed Swypent as unpublished on 16 December, with 1.3.1 (5) awaiting moderation. The listing URL returned HTTP 404 in two anonymous requests. The share action from [#106](https://github.com/RoyMatus/Swypent/pull/106) uses this URL for its QR code and text. Recipients cannot rely on the listing being available. Gameplay works independently of it. This review makes no claim of store approval or availability.
- **RuStore §8.5.** The developer must support the app and maintain the published store version. RuStore may remove a published version that falls behind other app stores. There was no published RuStore version at review. GitHub describes Releases as tagged repository builds for distribution. The reviewed texts do not classify Releases as an app store. No mandatory conflict was identified for this delivery. Reassess the actual store version and availability before a store release.
- **RuStore §§2–4, 8–9 and GitHub Terms §§C–D, AUP §§2–5.** Source review found offline Snake gameplay, local record names and optional local backgrounds. No hosted user-content feed, purchases, ads, accounts, gambling or regulated service was identified. The game has no store-dependent launch restriction. Asset provenance carries forward from [1.3.0](release-v1.3.0-compliance.md), [#92](https://github.com/RoyMatus/Swypent/issues/92), [#99](https://github.com/RoyMatus/Swypent/issues/99) and [#100](https://github.com/RoyMatus/Swypent/issues/100). All nine distinct legal notice references resolved, including the SDK notice. Noto and Open Sans notices were separately present.
- **RuStore §§2.14, 5, 6.3 and GitHub Terms §H, AUP §§5, 7–9.** The source manifest declares vibration and internet access, removes both package installation permissions and restricts postcard sharing to a non-exported provider. Backup covers game preferences. The [public privacy policy](https://raw.githubusercontent.com/RoyMatus/Swypent/main/app/src/main/assets/privacy.txt) returned HTTP 200 and matched the app after newline normalization. All 12 text blocks matched the HTML. The disclosure covers updates and RuStore SDK telemetry. Verification metadata records updates 10.5.1, analytics 10.5.0 and metrics 10.5.1.
- **Official recommendations.** The project adopts serialized API access, hourly automatic checks, a 59-start manual rolling limit, server cooldown handling, descriptive release notes, checksums and tagged binary assets. Anonymous IP limits are shared. Authenticated requests and webhooks are deferred because the game uses no embedded credentials or backend. A security advisory is inapplicable to this release. Russian naming guidance in RuStore §§6.2 and 6.4 concerns store presentation and is outside this delivery.

## Individual findings and coverage

Each row names the relevant section of the linked sources above. R and G rows cover mandatory rules. P rows cover project checks. Recommendation decisions are recorded separately above. The coordinator verified delivery evidence. The owner retains any future console and listing decisions.

| ID | Rule or check | Applicability and actual verification | Status |
| --- | --- | --- | --- |
| R1 | §§1–4, 8, content and operation | Offline gameplay, menu, results, theme selection and saved sessions worked on the signed build. No dependency on an immediate update or listing access. The store link limitation is disclosed. | compliant |
| R2 | §§2–4, 9, age and restricted services | Content review found no restricted subject matter. No payment, betting, advertising, authentication service or hosted user submissions to assess. | compliant for content, conditional services not applicable |
| R3 | §§2.14, 5, permissions and privacy | Both packaged manifests restrict file sharing, omit installer privileges and debug access and lock the activity to portrait. Vibration supports feedback. Internet and network state serve update and SDK functions. The merger attributes boot permission to RuStore metrics 10.5.1. The manifest includes its metrics job service. The app-specific receiver permission is signature protected. No dangerous runtime permission prompt is needed for startup. Offline startup tested. | compliant |
| R4 | §§5, 6.3, disclosure | Public policy and packaged texts compared as described above. No analytics or SDK change in the epic. SDK review covers declarations and dependencies. No claim of an exhaustive traffic capture. | compliant |
| R5 | §§1.2, 6–7, 10–12, console and promotion | No submission. Age selection, screenshots, store descriptions, console declarations, support contact entry, moderation and promotion require a separate store review. | not applicable |
| R6 | §8.5, version parity | No published store build observed. The condition for removing an outdated store release was not established. Recheck before any store delivery. | not applicable to this GitHub delivery |
| G1 | Terms §§B–D and AUP §§1–5, rights and conduct | Repository and packaged content reviewed, including music, backgrounds, fonts and SDK notices. All 19 app assets matched the checkout in both archives. Existing licensing evidence applies. No new game resources in this epic. | compliant |
| G2 | Terms §§G–I and AUP §§5, 7–9, privacy and API use | Reviewed update request limits and privacy text. Both packaged resource tables contain the listing and repository links. The external listing limit does not affect the GitHub update check. | compliant |
| G3 | Terms and AUP, remaining content restrictions and linked products | Ordinary developer tooling and game distribution. No prohibited conduct or new service integration identified. No marketplace, hosted automation or paid service offering in the release. | compliant for reviewed use, unused products not applicable |
| G4 | About releases, tag and file constraints | Four uploaded files, each below 2 GiB. English notes distinguish the unavailable listing and direct APK. GitHub generates source archives from the tagged tree. | compliant |
| G5 | AUP §§2–5, sensitive information and malware | Reviewed 53 commits reachable from the release, 2,082 blobs, 17 archives with 532 members and six delivery inputs including 2,972 APK and AAB entries. Three historical local JDK path examples had been removed in the documentation change. No other selected indicators found. Provenance identifies a synthetic emulator. Pattern screening cannot rule out every secret or vulnerability. | compliant within inspected scope |
| P1 | Signing and packaging | Verified both certificates, badging, merged APK manifest and AAB base manifest, package, versions, archive content, digests and update metadata. | compliant |
| P2 | Exact source and runtime | See local verification below and the [development report](epic-111-development-review.md). | compliant |

## Local verification and limitations

The Windows Full run for [#121](https://github.com/RoyMatus/Swypent/pull/121) passed on the same Git tree. Promotion repeated Sonar on main. The final regression report SHA-256 was `e3c6b18c75eca259e7b912c74c1036a4927bc2ff4395a55d66dd26fcc211d144`. The signed verification run completed at 14:26 UTC. Restricted evidence includes the signed build log, regression report, six smoke files, manifest output, history and archive scans, replacement data and device captures.

- The signed smoke exercised play, pause, Continue and loss. API 35 offline checks covered launch, intro, menu, settings, turning by swipe, pause, process restart, Continue and loss. At 720 × 1280, density 320 and font scale 1.3 the checked menu controls cleared system bars. Both light and dark themes rendered.
- Signed replacement from 1.3.0 (4) kept the first install timestamp, selected theme and saved session. The first capture still showed the menu. A subsequent Continue check showed the board at 400 points and a matching result. The first UI dump after the display reset was incomplete. A cold relaunch succeeded and the crash buffer had no matching process entry. Emulator settings were restored.
- Pixel 7 on API 37 received an in-place update from the exact 1.3.0 APK. The first-install time was unchanged and the installed APK hash matched. There was no pending game on this device. At starting level 8 the snake moved normally, turned upward, accelerated on stationary hold and slowed on release. The paused game resumed to a zero-point result. The initial setting was restored to level 1.

## Publication decision

**READY for the authorized GitHub release only**, 16 December 2026. The coordinator accepted the files, notes and commit identified above under the owner's GitHub-only authorization. The current requirements of both platforms were reviewed. No applicable mandatory conflict or unresolved mandatory item was found for this destination. Recommendation decisions are recorded above.

The public listing still returned HTTP 404 in the last check before publication. The owner must reassess the live listing, metadata, requirements and actual version before a future RuStore submission. No store approval is implied. Renderer-specific regression results and scanner warnings are described in the development report. No candidate, configuration or submission material changed between the signed review and authorization to proceed. No corrective change requiring a new build was identified. Public artifact and channel checks follow publication.
