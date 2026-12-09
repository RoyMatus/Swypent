# Swypent 1.3.0 release compliance review

RoyMatus requested a complete review for the gameplay, graphics and source reorganization in [epic #102](https://github.com/RoyMatus/Swypent/issues/102). The distribution destination is GitHub Releases. Review date 9 December 2026. Package `ru.itoltec.swypent`, version 1.3.0, Android version code 4.

## Sources reviewed on 9 December

| Source | Effective date and sections reviewed |
| --- | --- |
| [RuStore application requirements](https://www.rustore.ru/help/developers/publishing-and-verifying-apps/requirement-apps) | Read §§1–12. No overall effective date shown. §10.2 gives up to seven days for standard moderation and up to two weeks in individual cases. This release has no store submission. |
| [RuStore SDK licensing](https://www.rustore.ru/help/sdk), [in-app updates 10.5.1](https://www.rustore.ru/help/sdk/updates/kotlin-java/10-5-1), [RuStore privacy policy](https://www.rustore.ru/help/legal/privacy-policy-users) | Versioned SDK documentation covers update behavior and notices. The privacy policy shows a revision of 11 November 2026. |
| [GitHub Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service), [Additional Product Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-for-additional-products-and-features) | Effective 27 April and 27 August 2026 respectively. Terms §§C, D.3–D.6, G, H and I cover use, contributions, attribution and API access. Releases has no separate product-terms entry. |
| [GitHub Acceptable Use Policies](https://docs.github.com/en/site-policy/acceptable-use-policies/github-acceptable-use-policies), [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) | AUP effective date not shown. Privacy Statement effective 27 April 2026. AUP §§2–6 and 8–9 cover rights, privacy and service use. |
| [About releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases), [Releases API](https://docs.github.com/en/rest/releases), [API best practices](https://docs.github.com/en/rest/using-the-rest-api/best-practices-for-using-the-rest-api) | No effective dates shown. Reviewed binary distribution, per-file and release limits, request pacing and rate handling. |
| [Licensing a repository](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository) | No effective date shown. GitHub permits hosting without adopting an open-source repository license. The licenses of incorporated works still apply. |

## Source findings

Source review began at `9f7542ae0a95e46f370c820f08fa649df2ae0e76`. Final source and artifact evidence is recorded below.

| ID | Category and provision | Applicability, status and evidence |
| --- | --- | --- |
| RS-1 | Store submission rules, §§1.2, 3.1–3.2, 6–7, 10–12 | Not applicable to this GitHub delivery. RuStore listing metadata, console declarations, rating selection, promotional media, reviews and moderation decisions are specific to store submission. |
| RS-2 | Shared mandatory content and functionality, §§2–4 and 8–9 | Compliant at initial source review. Offline Snake gameplay, local records, themed results, castle artwork and sound effects. No regulated service, account, hosted user-content feed, advertising or payment flow was identified. The record name and user-selected background remain local. |
| RS-3 | Mandatory privacy and permissions, §§2.14, 5.1–5.4 and 6.3 | Compliant at initial source review. The manifest declares internet access and vibration, removes both direct-install permissions, limits postcard sharing to a non-exported provider and confines Android backup to the game preferences file. The epic manifest change is `adjustResize`. |
| RS-4 | Mandatory privacy disclosure, §§5.1–5.3 | Compliant at source. The offline Russian policy in Contacts covers local names and records, deletion, backup, updates, SDK telemetry and contact. All 12 paragraphs matched in the game and HTML. The [public repository policy](https://raw.githubusercontent.com/RoyMatus/Swypent/main/app/src/main/assets/privacy.txt) returned HTTP 200 and matched the app text. |
| IP-1 | Mandatory rights, RuStore §4.1 and SDK MIT license, GitHub Terms §D.3–D.6 and AUP §3 | Compliant at source. [#92](https://github.com/RoyMatus/Swypent/issues/92) links the sound synthesis sources and checksums, [#99](https://github.com/RoyMatus/Swypent/issues/99) supplies the castle, and [#100](https://github.com/RoyMatus/Swypent/issues/100) pins the results artwork. All nine distinct license references resolve, including the RuStore 2023–2026 MIT notice. Both archives also contain the Noto and Open Sans notices. |
| GH-1 | Mandatory service use, GitHub Terms §H, AUP §§5–6 and 8–9, RuStore §§8.1 and 8.5 | Compliant at source. A direct installation opens the GitHub release page in a browser after player confirmation. RuStore installations use the flexible update flow. Checks are serialized and honor server retry/reset deadlines. Automatic checks run at most hourly. Manual starts are limited to 59 per rolling hour. SDK 10.5.1 and transitive analytics and metrics dependencies are disclosed. |
| GH-2 | Mandatory security and privacy, GitHub AUP §§3, 5 and 8 | Initial history scan covered 64 commits, 1,877 distinct blobs and 532 first-level members of 17 ZIP-compatible archives. It found zero matching private-key headers, selected credential/token signatures, credential-bearing URLs or private signing-file names. The two PEM blobs contain public certificates. Both #96 screenshots showed only gameplay and test scores, with zero PNG text chunks. |
| GH-3 | Mandatory GitHub release limits and asset identity | The service allows up to 1,000 assets per release and requires each to be under 2 GiB. See the accepted artifact table and independent public download check below. |
| QA-1 | Project verification | See the technical, signed runtime, update compatibility and physical phone checks below and the epic development review. |

## Official recommendations

The release uses GitHub’s version tag, descriptive notes and downloadable binary. The project publishes an additional checksum file. It adopts request serialization, retry handling and rate limiting from the API guidance. The public release check uses unauthenticated access. A project-wide open-source licensing declaration is inapplicable to this delivery. Store listing copy, video, tags, screenshots and FAQ guidance apply to a RuStore submission.

## Final source, artifacts and decision

The initial source findings were reassessed after the package moves, version bump and test-fixture correction. Exact-main, signed artifacts and the publication decision follow.

The final PR source was `8f116267bcc3ee3c03754c632a6db968e23b4b9f`, tree `c38a51586319302452a5db9ad59098029c74eb06`. Review of the four additional commits and 169 new Git blobs found no matches for the same secret indicators and no new archives. The manifest, resources, assets, HTML policy, dependency metadata and release tools retained their Git object identities. The update, local storage, sound, Contacts and privacy implementations retained their behavior through the package moves. All 25 documentation links checked in the README, architecture map and testing guide resolved. The English release-notes draft SHA-256 is `c5a58a5c7c3c9fd35411ba44fe6d3b52a67b7f274df3649d718255f31b4f0113`.

## Accepted build identity

The release commit is `6d3a6da19380fffd82517a49c992623672cb5af9`. Its Git tree matches the tested PR head. Exact-main evidence includes a separate passing Sonar Quality Gate plus the complete PR test reports. Signed build verification and runtime smoke completed in 258.49 s.

| Destination | File | Bytes | SHA-256 | Public signer SHA-256 |
| --- | --- | ---: | --- | --- |
| GitHub Releases | Swypent.apk | 98582216 | 9017c24f7c2b101abd5dfa344226d75fe99fe3d3c8e637bc2cb775e18efa3f7f | da2bcf70f4b92e67120e677d4109485c800a3ded435b84ca10b5e9de56b0c578 |
| Local archive | Swypent-1.3.0.aab | 99913499 | 1d229f98bc4851045f28f59b24b68811d99b39bbcbe39ee137f48b8d75cf1d37 | d9342efe1be40e87d519509e23abde4e0baa11c65e77d7a6ca8c6a4e5918c595 |
| GitHub Releases | SHA256SUMS.txt | 158 | d84832ad33b3ffc957969285866141e40eb986fec5d188fbe60e100eba7e4866 | N/A |
| GitHub Releases | local-release-provenance.json | 2309 | a03cddd1787116d29d4380788349fee0c48b7778238a29e2454ed2ba9cbe1af0 | N/A |
| GitHub Releases | update.json | 134 | d42c287519af6362de72841e7263ac00680386298c4cf2d7105568a7e7496357 | N/A |

Both signed manifests declare minSdk 24, targetSdk 36 and the portrait MainActivity. The merged permissions are VIBRATE, INTERNET, ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED and the internal DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION. Neither artifact declares direct installation permissions or enables debugging. The release app and upload signing identities both matched the separate public reference certificates.

The physical Pixel 7 update retained its first-install timestamp. The SHA-256 computed over its installed base APK matched the signed release APK. Android reported version 1.3.0/code 4 and a successful cold start in 280 ms.

## Archive and public-file inspection

Both signed archives contain the 24 approved WAVs at the expected Android IDs across all 12 themes. The Dracula WebP is the supplied 74,208-byte file. All 80 Results resources matched their sources. The 12 WebPs and eight fonts matched byte for byte. All node tags, ordering and attribute values of the 60 compiled vectors matched after decoding Android color and dimension encodings. The APK comparison used its compiled resource path mapping and the AAB comparison used its protobuf resources.

All 19 application assets matched between the APK, the AAB and the Windows checkout. Twelve text assets differ from their raw Git blobs only in checkout line endings. Nine distinct notice links and both Noto and Open Sans notices resolved in each archive. The selected credential and private signing-file indicators produced zero hits in the APK's 1,481 entries and the three public metadata files.

The update manifest identifies the version name, Android version code and SHA-256 of the APK. The provenance records its size. Both published checksums, four artifact entries in the provenance, six signed smoke evidence digests and both independent signer pins verified. The exact-main regression evidence digest is `7e90f212666720b493e4c578ac8b5d0ab7a9795c9141a568972658d6c6a795e0`. Public provenance includes the emulator model, synthetic serial and smoke file digests. It contains no physical phone identifier, private name, local machine path or raw diagnostics.

## Runtime acceptance

The API 35 signed smoke covered menu, settings, new game, pause, Continue and ordinary results. Offline testing at 360 × 640 dp and 1.3× font scale covered the opening Red Square scene, logo and controls, a light and a dark theme, snake movement, a turn, pause and restoration. The bounds of both menus were inside the system bar frames. Display, animation and connectivity settings returned to their original values.

On the upgraded Pixel 7 the previous game resumed with its score intact, and the original Marathon history remained present. Dracula, its castle and its moving menu scene appeared through ordinary theme swipes. A new level-2 record of 800 points opened the New Record form. Russian Gboard keycaps entered the test name. Hiding and reopening the keyboard preserved both name and score. Save opened the themed results and the entry appeared in Quick Start history. A separate zero-point run went directly to ordinary results.
Level-8 Pixel video confirmed faster rendered movement during both stationary and continued swipe holds, followed by slower movement after release. Equal 0.20 s video windows showed about 0.7 cells at normal speed, 2.7 during the stationary hold, 0.4 after release, 2.6 during the continued swipe and 0.6 after release. These are rendered displacements. Timing assertions are covered by the focused JVM tests. Original start level and theme were restored afterwards.

## Publication decision

Ready for the authorized stable GitHub Release on 9 December 2026. The complete rules review, final source and archive checks, exact-head and exact-main gates, signed smoke, physical update and supplemental runtime checks above cover the applicable conditions. No mandatory blocker remains for the four listed GitHub files. The locally retained AAB has its separate upload signature. The release owner authorized the GitHub destination for epic #102. RuStore console actions are outside that authorization.

## Public verification

GitHub published [v1.3.0](https://github.com/RoyMatus/Swypent/releases/tag/v1.3.0) at 09:24:39 UTC on 9 December 2026. The published tag resolved to the accepted release commit. The independent public verification took 17.85 s and downloaded all four public files. Their sizes and SHA-256 digests matched GitHub and the verified local copies. The downloaded APK matched the installed Pixel 7 file and its application signing certificate. The upload-signed AAB was retained locally. [Download the APK](https://github.com/RoyMatus/Swypent/releases/download/v1.3.0/Swypent.apk) · [Checksums](https://github.com/RoyMatus/Swypent/releases/download/v1.3.0/SHA256SUMS.txt) · [Public provenance](https://github.com/RoyMatus/Swypent/releases/download/v1.3.0/local-release-provenance.json)

The previous signed 1.2.0 app initially displayed GitHub's rate-limit retry time. After the cooldown its version button offered 1.3.0. Android delivered the app's ACTION_VIEW intent to Chrome. The browser address bar showed the exact v1.3.0 release URL. The public verification tool downloaded the APK. Installing that download over 1.2.0 via ADB retained the first-install timestamp and a playable saved game, and the post-update installed SHA-256 matched the public APK. The browser handoff, file download and Android update were checked as separate steps.
