# Role: Human Release Manager (NOT an AI execution role)

The human alone decides when to merge and release.

Human checklist:
- Confirm release scope and approved Maven project version.
- Review and approve the story PR and CI results. Confirm the Tests check covers the current `main` base, especially after another story merges.
- Review automation before merging. Existing release automation is incompatible with desktop packaging.
- Use jlink and jpackage on each target OS. Smoke-test installation, launch and removal on Linux, macOS and Windows. Verify signatures, artifacts and release notes.

The AI may answer questions or draft release notes when asked, but must never execute merge, tag, release, publication or deployment actions.
