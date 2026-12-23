# Rename guide

Turning the template into your own mod:

1. **`gradle.properties`**
   - `group`: your reverse domain, for example `com.example`
   - `manifest_group`: shown in the manifest; other mods depend on `<manifest_group>:<mod_id>`
   - `mod_id`, `mod_name`: no spaces
   - `main_class`: `<your package>.Main`
   - `mod_author` (`Name|Email|Url`, comma separated), `mod_description`, `mod_url`, `mod_license`
   - `github_repository`: `owner/repo` for GitHub Packages
   - `manifest_opt_dependencies`: remove `HelpChat:PlaceholderAPI` if you drop that platform
2. **Java package.** Move `src/main/java/net/ofatech/hytaletemplate` and
   `src/test/java/net/ofatech/hytaletemplate` to your package, and replace
   `net.ofatech.hytaletemplate` everywhere, including `ArchitectureTest.ROOT`.
3. **Class names.** Rename `TemplateApi`, `TemplateApiProvider`, `TemplateApiService`,
   `TemplateEvents` and `TemplateConfig` to match your mod. Reset `TemplateApi.VERSION` to `1.0.0`.
4. **Manifest.** Run `./gradlew updatePluginManifest` to regenerate
   `src/main/resources/manifest.json`. Do not edit it by hand.
5. **Icon.** Replace `src/main/resources/Common/UI/Custom/net_hytaletemplate.png`.
6. **PlaceholderAPI expansion.** Change `getIdentifier()` and `getAuthor()` in `GreetingExpansion`, or
   delete `platforms/placeholderapi/` together with its `compileOnly` dependency, its
   `manifest_opt_dependencies` entry and its architecture rule.
7. **Examples.** Delete the greeting feature (`application/greeting/`, `GreetingApi`, the greeting
   events and `GreetingServiceTest`) once you have your own; the tests show what still depends on it.
8. **Project files.** Update `LICENSE`, `SECURITY.md`, `README.md`, `CHANGELOG.md`, and the
   repository URL and coordinates in `docs/api.md`. Delete `docs/IMPROVEMENT-PLAN.md`; it is about the
   template itself.
9. Run `./gradlew build` and `./gradlew runServer`.
