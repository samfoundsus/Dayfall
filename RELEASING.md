# Releasing Dayfall

1. Commit and push all changes to your main branch.
2. Run `git tag v0.2.0 && git push origin v0.2.0` (substitute the desired version).
3. Wait for the **Release APK** workflow in the GitHub **Actions** tab to finish.
4. Download `Dayfall-0.2.0.apk` from the new entry in the GitHub **Releases** tab (and check its SHA-256 in the workflow summary).
5. Installed Dayfall apps automatically detect the new release within 24 hours, or immediately via **Settings → Check for updates**.
