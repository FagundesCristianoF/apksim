# JNI's variadic calls take as many arguments as they are given

- PR: #40, on thuongtin/apksim
- Why: the Mac's shim read at most 64 arguments of a variadic JNI call, and a constructor of a big data class has more. (The
  pull request's scanf part is upstream's now, its 1210.)
- Behavior to keep:
  - On a Mac JNI's `Call*Method(...)` and `NewObject(...)` pass on up to 255 arguments, the most a method takes.
- Touches:
  - Upstream files changed:
    - `testapks/loader-fixture/libcfixture.c`: `check_long_call`, and more scanf cases in `check_variadics`
    - `native/jnibridge.c`: `MAX_ARGS`
    - `testapks/composeapp/app/src/main/kotlin/dev/apksim/composeapp/LoaderFixture.kt`: `many`
    - `testapks/composeapp/app/src/androidTest/kotlin/dev/apksim/composeapp/NativeLoaderTest.kt`: `nativeCodeCallsAMethodOfAHundredArguments`
    - `testapks/composeapp/app/src/main/jniLibs/arm64-v8a/libloaderfixture.so`, `testapks/composeapp/app/src/main/jniLibs/x86_64/libloaderfixture.so`:
      the fixture, built again
    - `docs/internals/native.md`: "Variadic functions on the Mac"
- Proof: `scripts/native-loader-check.sh`, whose `NativeLoaderTest.nativeCodeCallsAMethodOfAHundredArguments` runs the case
- On upstream sync: when upstream's `MAX_ARGS` is 255, drop this change. Build the fixture from the merged
  source again rather than choosing one side's `.so`.
- Depends on: none.
