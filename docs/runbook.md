# Android release runbook

## Build and check

Use JDK 21, SDK platform 35, build tools 35.0.0, platform-tools, Python 3
and Docker. Export ANDROID_HOME and put its platform-tools on PATH.
Start on clean main with the latest Android workflow green. Increment
versionCode on every upload and set versionName in app/build.gradle.
Update CHANGELOG.md with the tested server modes and limitations.

```sh
tools/check.sh
tools/smoke.sh
```

The checks compare generated clients with the pinned inputs, run Python,
Kotlin, Compose and Room tests, lint and build debug and benchmark artifacts.
The Docker image serves only a private debug build.

The unit tests include `ScreenshotTest`, which renders every screen in the
dark and light schemes and compares each render with a golden PNG in
`docs/screenshots/android`, whose README names each screen, theme and the
commit that recorded it. On drift, the actual, expected and diff images
are written to `app/build/outputs/screenshots/testDebugUnitTest/`, and CI
uploads them as the **screenshot-diffs** artifact. After an intended visual
change, re-record the goldens, review the PNG diff and commit them:

```sh
./gradlew :app:testDebugUnitTest -PrecordScreenshots --tests 'dev.fifthbrain.ScreenshotTest'
```

Once the re-recorded PNGs are committed, regenerate that README with
`python3 tools/goldens.py docs/screenshots/android`; `tools/test_goldens.py`
fails when the folder, the `Screen` list or the README drift apart.

## Signing

Use the original PKCS12 store with alias fifthbrain. Restore RELEASE_STORE
(absolute path) and RELEASE_PASSWORD (shared key and store password) from
private storage into the environment of the release shell. Keep the key
and password backed up separately, outside git and CI artifacts. Disable
shell tracing. A replacement certificate breaks updates.

```sh
set -eu
test -f "${RELEASE_STORE:?}"
test -n "${RELEASE_PASSWORD:?}"
./gradlew :app:assembleRelease :app:bundleRelease
apk=app/build/outputs/apk/release/app-release.apk
aab=app/build/outputs/bundle/release/app-release.aab
bt="$ANDROID_HOME/build-tools/35.0.0"
"$bt/apksigner" verify --print-certs "$apk"
"$bt/aapt" dump badging "$apk" | grep -E '^package:|application-debuggable'
jarsigner -verify -strict -keystore "$RELEASE_STORE" -storepass:env RELEASE_PASSWORD "$aab" fifthbrain
keytool -printcert -jarfile "$aab"
sha256sum "$apk" "$aab"
```

Require matching SHA-256 certificate fingerprints on both artifacts and
the trusted store (v1.0.0 SHA-256
`e3a663c630f97b113dad450799c4c41bc2054830d4b57f294e0d53682a429cc3`),
the correct version and no application-debuggable line.
Check for “jar verified” even with the expected self-signed warning.
Without signing variables Gradle can build unsigned release variants.
Never distribute those, debug builds or the debug-signed benchmark target.

## Live platform journey

Run the **Live Android journey** workflow on main with
`gh workflow run live.yml`. It builds a debug APK, starts eight services
on the runner and installs the app and instrumentation on an API 35 emulator.
The platform supplies its own simulated model provider. The workflow uses
the service revisions in `tools/live-platform.sh` and passes the generated
PDF HMAC variable to the renderer through Compose at runtime.

For a clean emulator with the same stack already healthy on host port 18080,
run the following from the Android checkout. This creates a disposable
account and clears local study data on logout.

```sh
./gradlew -PAPI_BASE_URL=http://10.0.2.2:18080 :app:assembleDebug :app:assembleDebugAndroidTest
tools/release-journey.sh stack debug
```

The journey walks every bottom bar destination signed out (including the
mic FAB), registration, sign-in, Today, Learn, both Practice views, the
Tutor, the Library, card review, saved sessions and Account. On each screen
it captures the dark scheme, flips the app to light in place and captures
again. The script replaces the PNGs at the top of `docs/screenshots/` with those
(`<screen>_<dark|light>.png`) and runs `tools/screenshots.py`, which fails
on a missing or unknown capture and writes a README naming each screen,
theme and the commit the APK was built from. CI publishes the folder as the
`live-journey` artifact. To refresh the committed set, download it into
`docs/screenshots/`, check the images and commit them:

```sh
gh workflow run live.yml --ref main
gh run watch "$(gh run list --workflow live.yml -L 1 --json databaseId -q '.[0].databaseId')"
rm -f docs/screenshots/*.png docs/screenshots/README.md && gh run download <run-id> -n live-journey -D docs/screenshots
python3 -B -m unittest tools.test_screenshots
```

## Signed emulator journey

Use a clean API 35 emulator with the test stack on host port 8080.
The test registers a disposable synthetic adult account, sends one text
question and signs out. It clears the app's local study data. Use a dedicated
test deployment. Supply the signing environment described above.

```sh
./gradlew -PreleaseJourney :app:assembleRelease :app:assembleReleaseAndroidTest
tools/release-journey.sh stack
```

To change the origin, add `-PAPI_BASE_URL=https://study.example.org` to
the Gradle command. Use an origin without a path. For HTTP only the emulator
host alias 10.0.2.2 is allowed. The default CI job installs aiohttp 3.13.3
and runs `tools/release-journey.sh fixture` on a free port 8080. It checks
the actual app against a test double. If the repository variable
`API_BASE_URL` is set, CI only installs and launches that release to avoid
creating accounts on arbitrary deployments.

## Cold launch

Use an unlocked physical Pixel 6 on API 35 with stable temperature. Use a
dedicated test device because the benchmark uses the application ID and a
different signing key. Run from a clean installation.

```sh
./gradlew :benchmark:connectedBenchmarkAndroidTest
python3 tools/startup.py benchmark/build/outputs
```

Record the device, build, ten cold launches with CompilationMode.None,
median time to initial display and nearest-rank p90. The physical median
budget is 1500 ms. Main CI records an API 35 emulator sample in the job
summary and uploads traces for diagnosis. Emulator timings cannot qualify
the physical budget.

## GitHub Releases

After push and green CI, tag the tested commit with an annotated vX.Y.Z
tag, push that tag and publish the APK, AAB, checksums and current changelog
entry using gh release create --verify-tag. Verify downloads with sha256sum
and compare the release commit to the tag. GitHub Releases is the direct
channel. Publishing the bundle here does not deploy to Google Play.

## Rollback

Stop distribution by converting the affected release to a draft and
announce the affected versions. Preserve the tag for audit. Point new
installers to the previous verified release if one exists. For installed
devices, revert the regression on main, preserve Room migrations for all
shipped schemas, bump the version code above the bad build, then test
an in-place upgrade with saved cards and pending jobs. Sign with the
same key and publish a patch through the same checks. For 1.0.0 there
is no earlier public build. Avoid uninstalling or clearing storage because
that destroys local decks. Never force a database downgrade.
