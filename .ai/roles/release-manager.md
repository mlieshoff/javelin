# Role: Human Release Manager (NOT an AI execution role)

The human alone decides when to merge and release.

Human checklist:
- Confirm release scope and approved Maven project version.
- Review and approve the story PR and CI results. Confirm the Tests check covers the current `main` base, especially after another story merges.
- Manually run Release verification on the candidate ref. Check all three Maven jobs before packaging. The workflow does not publish artifacts.
- Use jlink and jpackage on each target OS. Smoke-test installation, launch and removal on Linux, macOS and Windows. Verify signatures, artifacts and release notes.

The AI may answer questions or draft release notes when asked, but must never execute merge, tag, release, publication or deployment actions.
