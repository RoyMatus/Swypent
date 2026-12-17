# Swypent 1.4.0 release compliance review

## Identity and scope

The owner authorized one stable GitHub release for [epic #124](https://github.com/RoyMatus/Swypent/issues/124). This feature release requires a complete review. On 17 December 2026 the delivery coordinator and the independent store compliance reviewer checked the changes since [1.3.2](release-v1.3.2-compliance.md), both platforms and the signed candidate. No RuStore upload, console change or moderation request is in scope.

[Source e468d77dc1ed97a5fae15b2fe239c409e38f5608](https://github.com/RoyMatus/Swypent/tree/e468d77dc1ed97a5fae15b2fe239c409e38f5608) builds ru.itoltec.swypent 1.4.0, code 7, minimum API 24 and target API 36.

| File | Bytes | SHA-256 | Destination |
| --- | ---: | --- | --- |
| Swypent.apk | 98658507 | `cd3c9a08aef4b34abdf4c33f77ba90671d21ae94131e74322f07289e7f606201` | GitHub |
| Swypent-1.4.0.aab | 99935832 | `62552ffbd3130c33e73db73e88685c8014740c505a4a3ce156c13702867f33f2` | Local only |
| SHA256SUMS.txt | 158 | `e96b2a70ad7422fee18b9d8f8ac3916023057aff37ef5e50856c5007685b83cc` | GitHub |
| local-release-provenance.json | 2309 | `c5be025ca76f4ad546038531f1e2c0db31575e6bfbc14e70f2e7a398c447eb48` | GitHub |
| update.json | 134 | `e84b2ad8df977b2be59de9e410efa342b3fc0173f4141f37bcc36f63368e1596` | GitHub |

Public SHA-256 fingerprints verified against the project certificates

- APK app certificate `da2bcf70f4b92e67120e677d4109485c800a3ded435b84ca10b5e9de56b0c578`
- Local AAB upload certificate `d9342efe1be40e87d519509e23abde4e0baa11c65e77d7a6ca8c6a4e5918c595`

The English release notes file had SHA-256 `6b299957c6ae4fbba23960d6c62637f2f32808fd848d0a635499ca81ed7da245`. The release scripts, signers and update mechanism did not change.

## Sources reviewed on 17 December 2026

The reviewer read the current full requirements and policies linked below, including product-specific terms for services in use. No material change to applicable obligations since the prior review was identified.

| Source | Scope reviewed and dates shown |
| --- | --- |
| [RuStore requirements](https://www.rustore.ru/help/developers/publishing-and-verifying-apps/requirement-apps) | Complete §§1–12.2. No overall effective date shown. §10.2 gives up to seven days for ordinary moderation and up to two weeks in individual cases. |
| [RuStore SDK](https://www.rustore.ru/help/sdk), [in-app updates 10.5.1](https://www.rustore.ru/help/sdk/updates/kotlin-java/10-5-1), [privacy policy](https://www.rustore.ru/help/legal/privacy-policy-users) | MIT notice for 2023–2026, flexible update flow and privacy revision of 11 November 2026. |
| [GitHub Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service), [Additional Product Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-for-additional-products-and-features), [Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) | Effective 27 April, 27 August and 27 April 2026 respectively. Terms §§B–D and G–I cover accounts, content rights and APIs. Additional terms have no separate Releases clause. Requests disclose service usage and IP addresses. |
| [Acceptable Use Policies](https://docs.github.com/en/site-policy/acceptable-use-policies/github-acceptable-use-policies), [repository licensing](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository) | AUP §§1–11 and linked policies on impersonation, private information, malware, trade controls, branding and community conduct. GitHub allows a repository without a project-wide open-source license. Third-party obligations still apply. |
| [About releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases), [Releases API](https://docs.github.com/en/rest/releases), [API guidance](https://docs.github.com/en/rest/using-the-rest-api/best-practices-for-using-the-rest-api), [rate limits](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api) | Tags, automatic source archives, at most 1,000 uploaded assets per release, each under 2 GiB. Anonymous REST limit of 60 requests per hour per IP. |

## Application and distribution

The owner chose GitHub as the sole destination. The share action from Contacts still uses the [RuStore listing](https://www.rustore.ru/catalog/app/ru.itoltec.swypent). An anonymous request returned HTTP 404 again after the merge. The English notes warn that the store link was unavailable. There was no live console evidence in this review. A failed public lookup alone cannot establish publication or moderation status. No store availability or approval is claimed.

The repository has no new dependency, permission, service, media asset or licensing change. The new offline English policy matches the twelve Russian blocks in substance, including update services, stored game data and voluntary sharing. The language preference stays on the device. It is included with game settings. Existing names remain private to the game. Both language resource sets are bundled. All nine license references resolved, including the RuStore SDK notice. Noto and Open Sans notices remain present. Resource provenance draws on the [1.3.0 audit](release-v1.3.0-compliance.md), [#92](https://github.com/RoyMatus/Swypent/issues/92), [#99](https://github.com/RoyMatus/Swypent/issues/99) and [#100](https://github.com/RoyMatus/Swypent/issues/100).

## Findings

R and G rows cover mandatory rules. P rows describe project checks. Recommendations are assessed separately.

| ID | Sections | Evidence and scope | Status |
| --- | --- | --- | --- |
| R1 | RuStore §§1–4, 8 | Offline play, menus, pause, saved state and loss checked. No update or store access required at startup. | compliant |
| R2 | §§2–4, 9 | Offline Snake game with local names and optional local backgrounds. No restricted subject matter, betting, advertising, purchases, accounts or hosted submissions identified. | compliant for content, conditional services not applicable |
| R3 | §§2.14, 5 | Both packaged manifests lock the activity to portrait, protect the app-specific receiver permission by signature, keep postcard sharing private to the provider and omit installer and debug access. The SDK includes a metrics job service. Vibration supports feedback. Network and boot access serve updates and deferred metrics. No dangerous permission required at launch. | compliant |
| R4 | §§5, 6.3 | The [public privacy policy](https://raw.githubusercontent.com/RoyMatus/Swypent/main/app/src/main/assets/privacy.txt) returned 200 and matched the Russian policy after newline normalization. The policy describes RuStore updates 10.5.1 and SDK telemetry. Analytics 10.5.0 and metrics 10.5.1 are unchanged. This review covers declarations and code, without an exhaustive traffic capture. | compliant |
| R5 | §§1.2, 6–7, 10–12 | Age selection, listing media, descriptions, console declarations, contacts, reviews, moderation and promotion require a separate store submission review. | not applicable to GitHub |
| R6 | §8.5 | The developer must support the store version. The reviewed texts do not classify Releases as another app store. No evidence established an outdated published store version. Recheck parity before any store release. | not applicable to this destination |
| G1 | GitHub Terms §§B–D, AUP §§1–5 | Asset origins and notices reviewed above. All 20 main assets matched byte for byte in both archives. Eight emulator comparison images show app screens with public contact details and test data. | compliant |
| G2 | Terms §§G–I, AUP §§5, 7–9 | No change to anonymous GitHub update requests, cooldown handling, voluntary browser navigation or metadata. No APK installation by the app. External listing status is disclosed. | compliant |
| G3 | Terms and remaining AUP provisions | Ordinary development and game distribution. No prohibited conduct identified. No marketplace, hosted automation or paid service offering involved. | compliant within reviewed scope, unused products not applicable |
| G4 | About releases | Four public assets, each below 2 GiB. GitHub generates the tagged source archives. The notes describe the changes, update and listing limitation. | compliant |
| G5 | AUP §§2–5 | Checked 56 commits, 2,165 blobs, 17 archives with 532 entries and six delivery inputs including 2,974 APK and AAB entries. Path indicators matched synthetic test data and three historical documentation examples. No other selected indicators were found in this scan. Public provenance references a synthetic emulator. Pattern searches cannot rule out every secret or vulnerability. | compliant within reviewed scope |
| P1 | Signing and packaging | Verified the APK, local bundle, manifests, versions, checksums, signer pins, provenance and update metadata. | compliant |
| P2 | Release proof | Exact commit, signed smoke, emulator scenarios, signed update and Pixel 7 acceptance detailed below. | compliant |

**Recommendations.** Adopted serialized API use, hourly automatic checks, rolling maximum of 59 manual starts per hour, server cooldowns, tagged assets, descriptive notes and checksums. Anonymous IP limits are shared. Authenticated requests and webhooks are deferred because the game has no embedded credentials or backend. Security advisories are inapplicable to this feature release. RuStore §§6.2 and 6.4 naming guidance applies to a future store listing.

## Acceptance on the signed build

The [development review](epic-124-development-review.md) records the successful Windows Full run and renderer limitation. The signed verifier accepted the promoted main report with SHA-256 `ab6b621c3cea922d1ceb6df5b0d825accd54e236d8eaa2179f2e113c8b8698a8`. The app and upload fingerprints matched their project certificates. Independent review recalculated six delivery inputs and the six smoke evidence files. Release lint reported 387 warnings and no errors. The verifier completed its menu, settings, new game, pause, Continue and loss journey on the signed APK.

- With no default network on the API 35 emulator, the launcher opened the intro and menu. Settings, a swipe, pause, forced process restart and Continue worked. The resumed game and the result both showed 400 points.
- Installed the verified 1.3.2 APK (6), changed the theme to Monokai, paused a game and restarted the process. In-place replacement with 1.4.0 preserved the first installation timestamp, theme and Continue action. English persisted on cold launch. One accessibility export was incomplete. A screenshot showed the English menu with Continue and the crash buffer had no matching game entry. The follow-up read on the same session passed. Continue led to the score-first English result. Russian persisted on another restart.
- At 720 × 1280, density 320 and font scale 1.3, both languages, the menu footer, settings and light and dark themes cleared the system controls. The first attempt timed out in ADB before launch during a display change. We waited for the launcher after reconfiguration and completed this scenario. An incomplete hierarchy export succeeded on a subsequent read.
- On Pixel 7, API 37, verified the old and new installed APK hashes and unchanged first-install time. The ordinary launcher cold start passed. Settings, How to Play, Contacts and Game Over filled the window with gestures and three buttons. Existing record entries remained visible. Level 1 and level 8 both showed the score first. At level 8 the snake moved normally, turned up and accelerated during a hold. The first attempt reached the wall before pause. An earlier Back action paused the next run and Continue resumed it to the result. Restored gesture navigation and starting level 1. The updated game remains installed. Private device captures stay local.

## Publication decision

**READY for GitHub only** on 17 December 2026. The coordinator accepted the signed files, notes and commit above under the owner's explicit authorization following independent review and supplemental acceptance. No applicable mandatory conflict or unresolved mandatory item was identified for this destination. No candidate file changed after review. The disclosed store link limitation remains. Recheck the live listing, metadata, actual store version and requirements before any store submission. No store action is authorized by this decision.

## Public verification

[GitHub v1.4.0](https://github.com/RoyMatus/Swypent/releases/tag/v1.4.0) was published at 09:45:15 UTC. The tag resolved to `e468d77dc1ed97a5fae15b2fe239c409e38f5608`. The release was stable and marked latest. Verify-PublishedRelease.ps1 downloaded all four assets without authentication and verified the tag, provenance, sizes, hashes, checksums, update metadata and APK certificate in 98.767 s. A separate API comparison matched all four digests. The public APK updated 1.3.2 in place on the emulator, retained the first-install timestamp and launched with 1.4.0 and the EN button. The first in-game check in 1.3.2 reported a temporary GitHub limit until 13:24 MSK. After that time a clean 1.3.2 launch automatically offered 1.4.0 with options to postpone or open the release page.
