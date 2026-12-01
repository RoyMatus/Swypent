# Current local release process

All release builds and checks run locally. Verification and publication are separate commands; neither a version edit nor a merge automatically publishes anything. Complete the applicable [release compliance review](RELEASE-COMPLIANCE.md) before publication.

Before delivery, run `tools/release/Test-DeliveryEnvironment.ps1 -JavaHome '<JDK 21>' -Python '<python executable>' -CheckSigning`. This read-only preflight reports checkout/head, stale tracking-main, executable readiness and repository permissions without printing credentials. Read access does not prove fine-grained token permission for a write endpoint. Use the existing HTTPS/GCM credential for automated Git transfers on this Windows host; preserve SSH configuration. `Invoke-CheckedGit` in `tools/Verification.psm1` checks exit codes and bounds process/output waiting. After an ambiguous push, inspect the remote SHA before retrying. Compare fetched main with the GitHub API before creating a branch.

`Build-Release.ps1` accepts explicit `-JavaHome` (defaults to process JAVA_HOME). Signature verification always passes that JDK to apksigner and restores the previous process environment, including on failure. No machine/user environment change is needed.

1. Check out the clean exact current remote `main` commit. Finish `tools/Invoke-LocalChecks.ps1 -Mode Full` with all required local platform evidence and Sonar Quality Gate, or use the validated identical-tree Full PR evidence promotion in [CI.md](CI.md), which reruns main Sonar. Both paths produce exact-main Full evidence. A selected PR gate cannot be promoted.
2. Verify the signed candidate on an explicitly selected isolated emulator:

```powershell
./tools/release/Verify-LocalRelease.ps1 -EvidencePath '<full-local-evidence.json>' `
  -Serial emulator-5560 -Python '<python executable>' -JavaHome '<JDK 21>' -MaxWorkers 4
```

The verifier checks full evidence, APK/AAB signatures and public certificate fingerprints, then resets only Swypent on the selected emulator for signed runtime smoke. This can erase that emulator's Swypent data. It produces an immutable snapshot and `local-release-provenance.json` under ignored verification output, binding the exact commit/version, artifact/report hashes, certificates and diagnostics. It does not publish or replace physical-device/store acceptance.

3. Only when publication is explicitly authorized, review English notes and preview the separate publisher:

```powershell
./tools/release/Publish-LocalRelease.ps1 -ProvenancePath '<local-release-provenance.json>' `
  -NotesFile '<reviewed English release notes>' -JavaHome '<JDK 21>' -Python '<python executable>' -WhatIf
# Remove -WhatIf only for the authorized publication.
```

The publisher refuses an existing release/tag, stages assets as a draft and publishes only after validation. Never overwrite protected tags or a release after a partial failure; inspect and preserve diagnostics before recovery. After publication, use `Verify-PublishedRelease.ps1 -Tag v<version> -LocalProvenance -JavaHome <JDK>` to validate public files. The historical `-ReleaseRunId` path remains available for releases published by the former cloud process.

Signing material remains outside the repository in `$env:USERPROFILE/.swypent-signing` by default (`-SigningDirectory` can select an authorized alternative). Preserve the separate app/upload keys and DPAPI credentials. Never print/upload keys or credentials. `Build-Release.ps1` alone builds and verifies artifact signatures but does not provide full regression/runtime evidence or authorize publication. Back up both private keys and their credentials before the first release.

---


## First signing identity

Initialize separate local Swypent keys with Initialize-Signing.ps1 before the first authorized release verification. Export public app and upload certificates to publishing/certificates/swypent-app.pem and swypent-upload.pem for independent verification. Store the private keystores and DPAPI credentials outside the repository. Keep the application signing identity and increase versionCode for subsequent APK releases.
