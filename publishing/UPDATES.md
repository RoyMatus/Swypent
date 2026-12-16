# In-app update checks

Swypent checks for updates on eligible launches at most once an hour; the version button starts a manual check. Settings has no update controls. Installations from `ru.vk.store` use RuStore SDK 10.5.1 and never fall back to GitHub. Direct APK installations check public GitHub Releases anonymously. Gameplay remains available offline, after errors and when an update is declined.

## Installation and consent

Swypent does not download or install APKs. It declares neither REQUEST_INSTALL_PACKAGES nor UPDATE_PACKAGES_WITHOUT_USER_ACTION, has no PackageInstaller receiver and never opens unknown-source settings. Manifest removal markers also prevent dependencies from reintroducing these permissions.

For a GitHub update, explicit confirmation opens the validated version's HTTPS release page in an external browser. The user can download and install it through their browser and Android. For a RuStore update, the existing FLEXIBLE SDK flow delegates download and installation to the store after explicit player actions. The game pauses and persists its session/settings before requesting store completion. It never demands an update to play.

Legacy private update files and download/installation preferences are discarded on launch. Gameplay settings, records and saves are retained. Earlier automatic-install preferences cannot grant new consent.

## Check policy

The existing durable hourly automatic-check interval, rolling 59 manual starts per hour, joined requests and server cooldown/backoff behavior are preserved. GitHub's anonymous API budget is shared by external IP; local limits cannot guarantee availability. RuStore failures never switch distribution channels.

## Verification

[UpdateCheckPolicyTest](../app/src/test/java/ru/itoltec/swypent/updates/UpdateCheckPolicyTest.kt) covers throttling and backoff. [UpdatePersistenceTest](../app/src/androidTest/java/ru/itoltec/swypent/UpdatePersistenceTest.kt) exercises durable request reservations, joined checks and failures around persistence. [UpdateFailureTest](../app/src/test/java/ru/itoltec/swypent/updates/UpdateFailureTest.kt) covers failure classification and stream cleanup.

These suites leave installed-package permission inspection, confirmation-to-browser routing, legacy migration with saved game data, and the live RuStore FLEXIBLE flow unverified. Cover the applicable distribution and signed replacement paths under [required release scenarios](../TESTING.md#required-release-scenarios).

With no published release, GitHub's latest-release 404 produces an up-to-date result. The app and its share links work before the first release. For a later signed release, validate the package, same application certificate, upgrade behavior and retained data separately in each supported distribution channel.
