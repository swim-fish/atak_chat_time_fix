# TAK Third Party Pipeline release runbook

How to build a release of Chat Time Fix through the TAK Third Party Pipeline
(TPP). TPP builds the source archive with `assembleCivRelease`, scans it
(Fortify, plus a CycloneDX SBOM), and signs the APK with the
`TAK Product Center ATAK Untrusted Plugin Release` certificate.

Uploading to TPP, pushing tags and publishing a release are outward actions:
the maintainer does them, or gives explicit approval for each one.

## 1. Freeze the candidate

1. Set the version in `ext.PLUGIN_VERSION` (`app/build.gradle`) and add the
   release to `CHANGELOG.md`.
2. Commit. The source archive is `git archive HEAD`, so uncommitted edits do
   not ship.
3. Check and build:

   ```powershell
   python scripts/check-tpp-exclusions.py
   ./gradlew :app:clean :app:testCivDebugUnitTest :app:assembleCivRelease
   python scripts/build-tpp-source-zip.py
   ```

   `build-tpp-source-zip.py` must report `0 FAIL`. It writes
   `build/atak_chat_time_fix-source-tpp-v<VERSION>.zip`. The
   `gradle version vs TPP FAQ` warning is expected: TPP runs a newer Gradle than
   its FAQ states.

   With artifacts.tak.gov credentials in `local.properties` (`takrepo.url`,
   `takrepo.user`, `takrepo.password`), add `--verify-build` to run the same
   build TPP runs. Without them, the first real check against the ATAK
   `ATAK_VERSION` SDK is the TPP build itself.

The release build compiles against the ATAK SDK that `ATAK_VERSION` names
(5.6.0). Local builds use the SDK in `sdk.path`, so an API that is newer than
5.6 shows up only in `--verify-build` or in TPP's `build.log`.

## 2. Submit to TPP

Open https://tak.gov/user_builds and upload the zip from step 1. TPP emails
when the result bundle is ready; download it into `build/`. The bundle name
contains the account email: do not commit it or copy it into notes.

If the build fails, read `build.log` in the bundle.

## 3. Stage the returned artifacts

```powershell
python scripts/stage-tpp-release.py build/<TPP_BUNDLE>.zip `
  --source-zip build/atak_chat_time_fix-source-tpp-v<VERSION>.zip
```

The script writes `dist/release-v<VERSION>/`:

| TPP output | Staged as |
| --- | --- |
| `...-civ-release-unsigned.apk` (signed by TPP despite the name) | `ATAK-Plugin-ChatTimeFix-v<VERSION>-ATAK-5.6+.apk` |
| `civRelease-app-mapping.txt` | `mapping-v<VERSION>.txt` |
| `fortify_scan_results.pdf` | `security-scan-v<VERSION>.pdf` |
| `bom.json` (CycloneDX SBOM) | `sbom-v<VERSION>.cdx.json` |
| `dependency-check-report.html` (older bundles only) | `dependency-check-v<VERSION>.html` |
| source zip from step 1 | `source-archive-v<VERSION>.zip` |

It also writes `provenance-v<VERSION>.json` (source commit, archive and APK
SHA-256, signer fingerprint). It refuses an unexpected signer: a new signer
forces every user to uninstall before updating.

## 4. Release gate

Before publishing, install the staged APK on a device with a release ATAK
(5.6 or later) and check:

- The plugin loads, and its tool menu icon is white with no future messages.
- A future-dated message turns the wrench yellow at start, the pane lists it,
  and removal turns the icon white and the button to **Rescan**.

Record the device, ATAK version and result in the release notes.

## 5. Tag and publish

```powershell
git tag -a v<VERSION> -m "Release v<VERSION>"
git push origin master v<VERSION>
gh release create v<VERSION> --verify-tag --notes-file <RELEASE_NOTES> <ASSETS>
```

The staging script prints the asset list. Put the APK SHA-256 in the release
notes. A published tag is not moved; a correction gets a new version.

## 6. Verify the publication

Download the published APK and compare its SHA-256 with the staged value.
