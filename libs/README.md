# libs/

Third-party jars needed at **compile time only**. Nothing in this folder is repackaged into
`create_vault_logistics.jar`.

## Registrate-MC1.21-1.3.0+67.jar

- Why: Create's supported way to register a contraption "mounted storage type" is
  `CreateRegistrate.mountedItemStorage(...)`. That API exposes Registrate types, so javac needs
  Registrate on the classpath. Registrate is not published on any maven we can reach (§10.3 of
  PLAN.md), but Create ships it as a jar-in-jar.
- Where it came from: extracted verbatim from
  `create-1.21.1-6.0.10-280.jar!/META-INF/jarjar/Registrate-MC1.21-1.3.0+67.jar`.
- Runtime: Create's own jar-in-jar provides exactly these classes, so we only need `compileOnly`.
  Do not add this file to the `jar` task or to `runtimeOnly`.
- Upgrade rule: when Create's version changes, re-extract this file from the new Create jar and keep
  the name in `build.gradle` in sync.

## sable-companion-common-1.21.1-1.6.0.jar

- Why: Sable's public sub-level API (`SubLevel`, `LevelPlot`, `SubLevelContainer`) references
  `dev.ryanhcode.sable.companion.math.*` types from this nested jar. We only need it at compile time
  to add Sable's optional sub-level compatibility (`VaultSubLevelCompat` / `SableSubLevelProbe`).
- Where it came from: extracted verbatim from
  `sable-neoforge-1.21.1-2.0.6.jar!/META-INF/jarjar/sable-companion-common-1.21.1-1.6.0.jar`.
  Sable itself is a normal `compileOnly` maven dependency:
  `maven.modrinth:sable:2.0.6+mc1.21.1` (Modrinth maven).
- Runtime: the user-installed Sable provides both jars; nothing here is repackaged into our jar.
  If Sable is not installed, the compat classes are never loaded (`ModList.isLoaded("sable")`).
- Upgrade rule: when Sable changes, update the Modrinth version in `build.gradle` and re-extract the
  nested companion jar with the matching version.
