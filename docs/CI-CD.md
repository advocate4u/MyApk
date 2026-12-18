# MyAssist CI/CD

MyAssist follows the signed-APK release pattern used by MyAdv, with a separate debug validation build and a persistent release signing identity.

## Pipeline

- Pull requests: offline-manifest check, installer-script syntax checks, Android lint, unit tests, debug APK build, APK pre-install verification, and a 30-day debug artifact. When the persistent signing secrets are configured, the debug artifact uses the same stable signing identity; otherwise it uses a temporary runner key and is not suitable as an in-place update.
- Pushes to `feature/local-command-router`: the same CI validation.
- Pushes to `main`: CI validation followed by a signed release APK, package/signature/alignment verification, SHA-256 checksum, signing-certificate report, and a 90-day release artifact.
- Version tags such as `v1.0.0`: the same signed release build plus a GitHub Release containing the APK and verification files.
- Manual workflow dispatch: CI plus signed release build.

The application ID is guarded as `com.myapk.assistant`. CI/CD generates a monotonically increasing Android versionCode from the workflow run number and a matching `1.7.<run number>` versionName. The release must be signed by the same permanent keystore for Android to accept it as an update to an existing installation.

## One-time signing setup

Never reuse the MyAdv keystore or its passwords as a substitute for a separate MyAssist signing identity. Keep the MyAssist keystore and passwords backed up securely. Losing the keystore can prevent future in-place updates.

1. In the MyApk repository, open **Settings → Secrets and variables → Actions**.
2. Add repository secrets:
   - `MYASSIST_STORE_PASSWORD`: a strong, unique keystore password.
   - `MYASSIST_KEY_PASSWORD`: a strong, unique private-key password.
3. Open **Actions → Create MyAssist Release Keystore → Run workflow**.
4. Download the short-lived `myassist-keystore-package` artifact from that run. It contains the password-protected JKS file, `MYASSIST_KEYSTORE_BASE64.txt` (the exact one-line value for the repository secret), and its SHA-256 checksum; it is retained for one day.
5. Copy the full contents of `MYASSIST_KEYSTORE_BASE64.txt` into the repository secret `MYASSIST_KEYSTORE_BASE64`. The file is already generated as one uninterrupted Base64 line. If you prefer to convert the JKS locally instead, use Linux/macOS:
   `base64 -w 0 myassist-release.jks`
   On PowerShell:
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("myassist-release.jks"))`
6. Confirm the Base64 value is complete and has no surrounding quotes, spaces, or line breaks before saving it as `MYASSIST_KEYSTORE_BASE64`.
7. Add repository secret `MYASSIST_KEY_ALIAS` with value `myassist`.

Saving or editing repository secrets does not itself start a workflow run. After all four secrets are saved, a push to `main` or a manual **Build MyAssist APK** workflow dispatch starts the signed-release job. The job verifies the signing configuration before building; if a secret is missing or invalid, the release build must be treated as incomplete.

Do not commit the keystore, Base64 text, or passwords to Git. Do not share the keystore artifact or signing credentials. The keystore artifact is password-protected and has one-day retention; delete it after configuring the repository secret.

## Getting builds

- Debug builds are available under the workflow run's **Artifacts** section as `MyAssist-debug-<run number>`.
- Signed release builds are available as `MyAssist-signed-release-<run number>`.
- Version tags publish a GitHub Release with `MyAssist.apk`, `SHA256SUMS.txt`, and `SIGNING-CERTIFICATE.txt`.

A successful GitHub build verifies compilation, tests, APK signature, package identity, and alignment. It does not replace installation and runtime testing on a physical Samsung device.
