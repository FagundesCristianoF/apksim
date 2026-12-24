# A GLES library that does not load gives way to the next one

- PR: #37, on thuongtin/apksim
- Why: the Java bindings tried each folder until a library loaded. Upstream 1132 made them take the first folder that has
  the two files, so one with a broken or wrong library (`APKSIM_GLES_DIR`, the runtime's `gles`) left Java without GLES
  though the emulator's was there.
- Behavior to keep:
  - The Java bindings go on to the next folder when a library does not load, and say which one did not.
  - Native code's EGL gets the folder Java's library came from when Java loaded one first, as they share its display.
- Touches:
  - Upstream files changed:
    - `runtime/src/main/java/dev/apksim/gl/Gl.java`: `libraryDirs` (what `apksim gles install` fetched, upstream 1228, is one of them), `libraryDir`, `load`
- Proof: on a Mac with the Android emulator installed, after building the test app, GlesTest passes with a broken library
  named first:

  ```bash
  mkdir -p /tmp/bad-gles && touch /tmp/bad-gles/libEGL.dylib /tmp/bad-gles/libGLESv2.dylib
  A=testapks/composeapp/app/build/outputs/apk
  APKSIM_GLES_DIR=/tmp/bad-gles python3 scripts/instrument.py $A/debug/app-debug.apk \
    $A/androidTest/debug/app-debug-androidTest.apk -e class dev.apksim.composeapp.GlesTest
  ```
- On upstream sync: drop this change when upstream passes the proof without it. Native code's EGL tries only the folder
  it is given and says so when that one does not load, as upstream.
