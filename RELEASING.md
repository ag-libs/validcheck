# Releasing ValidCheck

1. Make sure CI passed on `main` and your local `main` matches `origin/main`.
2. Run the script. It bumps the version in `README.md`, shows the change, then commits, tags and
   pushes after you confirm:

   ```bash
   ./release.sh            # next patch
   ./release.sh 0.12.0     # explicit version
   ./release.sh --dry-run  # preview only
   ```
3. The pushed tag starts the
   [Release workflow](https://github.com/ag-libs/validcheck/actions/workflows/release.yml), which
   publishes to Maven Central and creates the GitHub release.

Signing and publishing use the secrets of the `ag-libs` organisation, so no credentials are needed
locally. The version in the POMs never changes: the workflow sets it from the tag.

If the workflow fails before publishing, fix the cause and re-run it. If the fix needs a commit,
release the next version.
