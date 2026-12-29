# Publishing a release

1. Set `mod_version` in `gradle.properties`, for example `1.1.0`.
2. Add `release-notes/1.1.0.md` describing what is new.
3. Push both to `main`.

GitHub then builds the mod and publishes release `v1.1.0` with the jar, your notes and the install steps.
