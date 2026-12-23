# Changelog

## Unreleased

### Changed
- Build moved from ScaffoldIt to `com.azuredoom.hytale-tools` 1.0.51, Gradle 9.8.1, Java 25.
- Targets Hytale server 0.8.3 (`>=0.8.0 <0.9.0`); `manifest.json` is generated from `gradle.properties`.
- Code reorganised into `api` / `domain` / `application` / `infrastructure`. Hytale is only used in
  `infrastructure/platforms/hytale`, and other mods only in their own platform folder.
- `IModCommand` / `IModEvent` replaced by Hytale-free `ModCommand`, `ModEventHandler`,
  `FeatureModule` and `ModTask`. They are discovered at compile time with `@AutoService` and wired by
  constructor injection, instead of being scanned from the jar at runtime.
- Entry point is now `net.ofatech.hytaletemplate.Main`.
- Timed tasks go through the plugin's `TaskRegistry` and run one at a time, since Hytale 0.8 runs them
  in parallel.
- Only the jars are published, without the dev-only dependency the Hytale tooling adds.

### Added
- `Result` / `Error` for expected failures.
- Public API (`TemplateApi`, `GreetingApi`, `TemplateEvents`) for other mods, with `maven-publish`
  set up for GitHub Packages and a release workflow that runs on `vX.Y.Z` tags.
- Optional PlaceholderAPI integration (placeholders in, `%hytaletemplate_*%` out).
- Codec-based `Settings.json`, JSON player data, greeting example feature.
- ArchUnit architecture tests, runtime/feature tests with fakes, Spotless (palantir) formatting.
- Build workflow for pushes and pull requests.
- A broken `players.json` is moved aside, and one that cannot be opened is never written over.

### Removed
- Unused `*Extensions` helpers, `ResourceAccess`, `StreamAccess`, `LocalFileSystemAccess`, the
  reflective `ModComponentScanner`, and the unused `config/TemplatePlugin/config.json`.
