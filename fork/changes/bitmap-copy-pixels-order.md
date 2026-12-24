# An app sees a bitmap's memory as R, G, B, A

- PR: #81, on thuongtin/apksim
- Why: Skia on macOS keeps an ARGB_8888 bitmap as B, G, R, A, Android as R, G, B, A. An app that writes decoded pixels with
  `Bitmap.copyPixelsFromBuffer` got red and blue swapped (a chat app's country flags), and one that reads them with
  `copyPixelsToBuffer` or from an `ImageReader` plane read them swapped.
- Behavior to keep: an app's own calls see R, G, B, A; the buffer it passes in stays as it was, its position moves as the
  platform moves it, and the platform's exceptions stay. apksim's own code and Robolectric's keep the Mac's order.
- Not done:
  - The two `Bitmap` calls made by reflection or from native code (JNI).
  - `copyPixelsToBuffer` into a read-only direct buffer goes to the platform's call, so its pixels should come out in the
    Mac's order (read in the code, not run).
- Touches:
  - Upstream files changed:
    - `runtime/src/main/java/dev/apksim/dex/MethodTranslator.java`: `PIXEL_CALLS`
    - `runtime/src/main/java/dev/apksim/camera/ShadowSimImageReader.java`: an RGB image's plane is always
      `GraphicFrame.rgba`; upstream gives a drawn one the Mac's order, for its own `copyPixelsFromBuffer`
    - `runtime/src/main/java/dev/apksim/video/GraphicFrame.java`: without upstream's `bitmapOrder`, which that used
    - `testapks/composeapp/app/src/androidTest/kotlin/dev/apksim/composeapp/SurfaceProducerTest.kt`: the comments on the order
    - `docs/internals/media.md`, `docs/internals/translator-and-caches.md`: how
  - New files of the fork:
    - `runtime/src/main/java/dev/apksim/BitmapPixels.java`: the calls
    - `testapks/composeapp/app/src/androidTest/kotlin/dev/apksim/composeapp/BitmapPixelsTest.kt`: the tests
- Proof: `BitmapPixelsTest` in the test app:

  ```bash
  python3 scripts/instrument.py testapks/composeapp/app/build/outputs/apk/debug/app-debug.apk \
    testapks/composeapp/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk \
    -e class dev.apksim.composeapp.BitmapPixelsTest
  ```
- On upstream sync: when upstream redirects these calls too, keep upstream's if the proof still passes.
  Until upstream 1234 the app's `Image.Plane.getBuffer` was redirected as well and got a copy; the readers upstream then
  gave apps can hand out their frame's memory in Android's order, so that redirect is gone.
