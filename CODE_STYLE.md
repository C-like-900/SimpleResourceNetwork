# Code style

Java sources use UTF-8, LF line endings, four-space indentation and a 120-column
formatting target. The pinned formatter is google-java-format 1.37.0 in AOSP mode.
Use explicit imports when adding or changing imports; avoid wildcard imports.

From the repository root with Java 25 available:

```powershell
.\gradlew.bat formatJava
.\gradlew.bat checkJavaFormat
.\gradlew.bat check
```

`formatJava` rewrites handwritten Java sources. `checkJavaFormat` reports files
that would change and exits with an error without modifying them. `check` includes
this formatting check as well as the existing regression suites. The first formatter
run downloads its pinned dependency from Maven Central; later runs can use Gradle's
normal dependency cache.

Both tasks include `src/main/java`, `src/test/java`, `src/testIntegration/java`
and `src/testClient/java`, whether or not the optional smoke-test mods are enabled.
Generated files under `src/generated` are excluded. The formatter has a dedicated
Gradle configuration and is never included in the mod's runtime or released JAR.

Prefer names that explain a value's role, early returns for invalid inputs and braces
around every conditional or loop body. Split a method when the extracted operation
has a clear responsibility. Comments should explain invariants, ownership, threading
or compatibility decisions rather than repeat the code. Keep numerical examples
in tests visible when they make the expected result easier to understand.

Real-world smoke tests deliberately wait between screen changes, server work and
screenshots. Preserve their step order, waiting intervals, fixture positions and
screenshot names when making readability changes. Run the optional server/client
suites when behavior changes; a successful compile alone does not verify gameplay.
