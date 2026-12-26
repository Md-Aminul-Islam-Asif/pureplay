# Distribution setup

## Preserve the signing identity

Keep the signing keystore and its password backed up securely, separately from shared artifacts. A copy of the DPAPI file alone is not a portable backup. On the same Windows account, use PowerShell 7 to retrieve the password locally when storing it in a password manager. Do not paste it into chat, source files, screenshots or logs. The helper never prints it.

```powershell
$protected = Get-Content .signing/password.dpapi | ConvertTo-SecureString
$credential = [Net.NetworkCredential]::new('', $protected)
# Use the password manager's secure import workflow with $credential.Password.
# The matching private key is .signing/family.p12.
```

A new key will not install over a previously signed APK. Always retain the original key. Do not distribute the entire working directory. Share the APK files or the curated source archive.

## Google setup

1. In a Google Cloud project, enable [YouTube Data API v3](https://developers.google.com/youtube/v3/getting-started). Configure the consent screen and add the intended test users when testing.
2. Register an **Android OAuth client** for `com.pureplay.app` and the SHA-1 fingerprint of the signing certificate. The local release command prints the public certificate fingerprints. Register the debug certificate separately if needed. There is no OAuth client secret in the app.
3. For global guest search and charts, create an Android-restricted key for this package and certificate, restricted to YouTube Data API v3. Set `YOUTUBE_API_KEY` in ignored local.properties or the build environment. Android API keys are extractable from APKs. Use restrictions and quota controls. No key is required for public guest feeds or pasting a YouTube link.
4. Build with the updated configuration. Confirm the requested permission is read-only in the Google dialog. A signed-in session can use the Data API without a guest key.

## GitHub and Vercel

The local project has no hard-coded account, destination or token. The site can read signed packages from its own `public/dist` directory. For an automatic release channel, use the following configuration.

1. Place the project root in a dedicated GitHub repository. The included workflow uses **publicly readable** GitHub release assets. An unlisted URL is not access control. For private distribution, keep the repository private and serve the signed files and metadata on a trusted HTTPS host reachable over your family's private network. Do not place GitHub access tokens on family devices.
2. For GitHub builds, configure repository Actions secrets `SIGNING_BASE64` (the keystore bytes in Base64), `SIGNING_PASSWORD` and optionally `YOUTUBE_API_KEY`. The alias is `pureplay` and the PKCS12 key uses the store password. Only trusted maintainers should be able to push release tags. The following optional commands set secrets through an authenticated GitHub CLI from the intended repository. Check the repository destination before using them.

```powershell
gh repo view --json nameWithOwner
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .signing/family.p12))) | gh secret set SIGNING_BASE64
$protected = Get-Content .signing/password.dpapi | ConvertTo-SecureString
[Net.NetworkCredential]::new('', $protected).Password | gh secret set SIGNING_PASSWORD
```

3. Edit RELEASE.md for each release. Push a tag in the format `vMAJOR.MINOR.PATCH`. Increment the version each time. For example, after local v1.0.0 use v1.0.1. The numeric code uses major × 10000 + minor × 100 + patch, with minor and patch from 0 to 99. The optional repository variable `FORCE_UPDATE=true` blocks dismissal of that release. Keep it off unless you have tested the new APK.
4. The workflow runs Android and web checks, builds ARM64 and universal APKs, verifies them, and publishes the APKs and version.json together. GitHub-built apps check the latest release manifest directly. The first local build has automatic checks disabled until a trusted HTTPS feed is entered in Settings or compiled into the APK with `PUREPLAY_UPDATE_URL`.
5. Import **web** as the root directory of a Vercel Next.js project. Set `PUREPLAY_REPO=owner/repository`. Deploy. The page obtains the latest package metadata and recent GitHub release notes. `/version.json` serves the manifest with absolute HTTPS URLs for the universal build and a nested arm64 variant. GitHub responses are cached for two minutes. The page and the API both handle missing releases. This project uses a Next.js server, so plain static hosting alone will not run the endpoint.
6. On an existing local installation, enter `https://your-site.example/version.json` in Settings and tap **Save & check for updates**. Future launches use that address. The app verifies SHA-256, package ID, newer version and signing identity before handing the file to Android. Installation always needs Android confirmation.

## Local website

Build the release first, then start Next.js. With no PUREPLAY_REPO, the site reads the real local manifest. Restart the production server after adding new files. A localhost QR code cannot be scanned from a phone. For a trusted local network, start the server bound to your PC's private network address and open that address, instead of localhost, in the PC browser. The generated QR uses the same origin unless `PUREPLAY_SITE_URL` is configured. Use HTTPS for the app's update feed. Do not expose the project's root or signing directory to a web server.

## Device checks

- Install universal on Android 8+ and ARM64 on a compatible phone. Launch as guest, switch modes, inspect feeds, open a link, return from a video, and swipe Shorts.
- Test the configured account flow, consent cancellation, reconnect, sign-out and clearing history. Check Google account access separately from embedded playback.
- Play an authorized personal video. Try double taps, swiping up and down, the notification, PiP, headphones and screen-off audio. Check adaptive track selection with your own HLS or DASH stream.
- Import a track with album art and a matching LRC file. Test lyric highlighting, seek, next, shuffle, repeat and related tracks. Download two progressive files and open them offline.
- On a high-refresh device compare the system refresh overlay with battery saver on and off. Measure dropped frames on the target phone.
- Install a newer build signed with the same key through the HTTPS feed. Check Later, installer permission, cancel and retry, and settings retention. An invalid checksum or different certificate must prevent installation.
