# Maestro flows see a device's behaviour: screenshot, hierarchy, app locale, airplane mode, picker, keyboard

- PR: #100, on thuongtin/apksim
- Why: Maestro flows run by `apksim maestro` failed where a device works: takeScreenshot threw off the main thread,
  viewHierarchy could throw a not-sealed error when a window closed mid-walk, setAirplaneMode found no connectivity
  service, the app's per-app locale never reached its configuration, a photo picker waited for input no flow can send,
  and hideKeyboard's Back left the screen with no keyboard to close.
- Behavior to keep:
  - `UiAutomation.takeScreenshot()` in a running instance returns the screen, read on the main thread; a test run keeps
    Robolectric's.
  - The window root nodes are sealed, so getChild on a node whose window closed returns null, not an IllegalStateException.
  - `LocaleManager.setApplicationLocales` for the app's own package changes its configuration and activities on the main
    looper, after the call returns; an empty list returns to the device's locale; the locale in effect does nothing. A
    call made before the controls exist (Application.onCreate) is kept, the latest one, and applied once they do. The
    app's list is kept in the slot's `<slot>.device/app-locales.properties` and comes back at the next launch of that
    slot: getApplicationLocales returns it from the start, and the configuration takes it after the device's locale.
    `--fresh`, `--avd-wipe` and the Maestro clear forget it.
  - `cmd connectivity airplane-mode enable|disable` is `network offline|online`; with no argument it prints `enabled` or
    `disabled`.
  - With `apksim.picker=screen` and headless, a file picker opens a full-screen picker on the requester (`PickerScreen`,
    posted on the main looper): the regular, non-hidden files under Pictures, DCIM or Download whose type matches the
    picker's MIME types, newest first, at most 30. A tap picks that file; Back or a dismissal cancels. Without the
    property it waits for `pick` as before.
  - `scripts/maestro.py` passes `--soft-keyboard` and `-Dapksim.picker=screen`.
  - With the soft keyboard on, a keyboard belongs to one window. When another window takes focus while it has the
    keyboard, the window keeps a remembered flag (`SoftKeyboard.hadKeyboard`, weak keys). A new window with an editor
    keeps the keyboard; one without an editor that did not ask for it hides it, and `keyboard show` still raises it.
    When the window that had the keyboard has gone (its dialog closed), the window it returns to gets the keyboard back
    only if it asked for it or had the flag; a keyboard the user hid before the other window opened is not back.
    A rotation that recreates the owner's activity is the same window: the old instance is flagged as changing
    configurations and the window in front is a new instance of its class, so the keyboard stays
    (`SoftKeyboard.recreatedOwner`; proof: `scripts/agent-controls-check.py`, which rotates with the keyboard up).
    `dismiss()` clears the flag for its window.
  - Back-callback flags as the device's package parser sets them, at parse time (`ShadowSimPackageParser.addBackInvoked`,
    reading the manifest through `ManifestProperties.backInvoked`). ApplicationInfo's
    `PRIVATE_FLAG_EXT_ENABLE_ON_BACK_INVOKED_CALLBACK` comes from the application's `android:enableOnBackInvokedCallback`,
    which defaults to on for targetSdk 36 and up. ActivityInfo's `PRIVATE_FLAG_ENABLE_ON_BACK_INVOKED_CALLBACK` or
    `PRIVATE_FLAG_DISABLE_ON_BACK_INVOKED_CALLBACK` comes from the activity's or activity-alias's own attribute, and beats
    the application's. Set only on API 33 and up; the default only on API 36 and up. Robolectric's legacy parser sets
    neither, so an app opted in by default got no callback and its Back came as KEYCODE_BACK.
  - A Back key (`key BACK`, `adb shell input keyevent 4`, Escape) reaches an app whose back callback is enabled (the
    flags above) as ViewRootImpl sends it: `onBackStarted(BackEvent(0, 0, 0, EDGE_NONE))` on its
    `OnBackAnimationCallback`, then `onBackInvoked`, in the same loop turn (`Host.dispatchPredictiveBack`). The top
    callback is an activity's own default one when the app has none: `onBackInvoked` runs `ActivityClient.onBackPressed`,
    which finishes the activity or moves a launcher's root to the back (`ShadowSimActivityClient`, outside a test run
    as well). The IME's own callback is only invoked. The keyboard still takes the first Back when it is shown
    (`backClosesKeyboard`).
  - A dialog or popup added after its activity stopped is hidden with it, at the next loop turn when the window list
    changed (`Host.hideLateWindows`); a toast, an application-context window and the activity's decor are left out.
  - `apksim maestro` links its temporary home's `cache/classes` to the startup-cache folder's (`work/cache/classes` in a
    checkout), so a flow's translated classes are kept for the next flow of the same APK. The sandbox profile allows
    writes to that one folder (`APKSIM_SHARED_CLASSES`, `SHARED_RULE`), which its rule refuses otherwise. Removing the
    temporary home does not follow the link. Maestro's device connection still goes through adb's port 5037 (its
    `--device` path ignores `ANDROID_ADB_SERVER_PORT`), so `maestro.py` keeps refusing another port.
- Touches:
  - Upstream files changed:
    - `runtime/src/main/java/dev/apksim/ShadowSimUiAutomation.java`: `rootNode` (setSealed), `takeScreenshot` (added)
    - `runtime/src/main/java/dev/apksim/DeviceControls.java`: the constructor, `applyLaunchOptions`, the `locale` case,
      `changeLocale`, `setAppLocale`, `deviceLocale`, `ready`
    - `runtime/src/main/java/dev/apksim/SlotDevice.java`: `take` (`restoreAppLocales`), `setAppLocales`, `appLocales`,
      `write` (takes the file's comment)
    - `runtime/src/main/java/dev/apksim/SimRunner.java`: the framework class table (`android.app.LocaleManager`)
    - `runtime/src/main/java/dev/apksim/AdbShell.java`: `cmd` (`connectivity` case)
    - `runtime/src/main/java/dev/apksim/SoftKeyboard.java`: `tick`, `editorFocused` (added), `recreatedOwner` (added),
      `dismiss`, the fields `imeRoot` and `hadKeyboard` (added)
    - `runtime/src/main/java/dev/apksim/Host.java`: `dispatchPredictiveBack`, `imeBackCallback` (added), `setWindowVisible` (its secondary-window part moved to
      `setSecondaryWindowVisible`, added), `hideLateWindows` (added), the loop's turn that calls it
    - `runtime/src/main/java/dev/apksim/ActivityResults.java`: `outside`, `matchingFiles`, `showScreen`, `closePicker` (closes the screen too), `hidden`, `typeMatches`
    - `runtime/src/main/java/dev/apksim/ShadowSimPackageParser.java`: `parsePackage`, `addBackInvoked` (added)
    - `runtime/src/main/java/dev/apksim/ManifestProperties.java`: `backInvoked`, `BackInvoked` (added)
    - `runtime/src/main/java/dev/apksim/TestActivities.java`: `ShadowSimActivityClient.onBackPressed` (outside a test run too)
    - `scripts/maestro.py`: the `Device._start` launch arguments (`--soft-keyboard`, `apksim.picker=screen`), `Device.clear`
      (unlinks `app-locales.properties`), `run` (the shared `cache/classes` link), `Device._start` (`APKSIM_SHARED_CLASSES`)
    - `apksim`: the sandbox profile of a sandboxed launch (`SHARED_RULE`, after the rule that allows the state folder)
  - New files of the fork:
    - `runtime/src/main/java/dev/apksim/ShadowSimLocaleManager.java`
    - `runtime/src/main/java/dev/apksim/PickerScreen.java`
    - `scripts/maestro-device.yaml`
- Proof:
  - `apksim maestro APP.apk scripts/maestro-device.yaml` against the test app (`testapks/composeapp`): launch, type in
    Trip note, hideKeyboard, assert the text is still visible, takeScreenshot.
  - The same flow relaunches with `launchApp` and `stopApp: false` after the text is checked: the typed text must still be
    visible, the same activity is in front: upstream's `AppTasks.bringsToFront` does this alone (a copy would show Home
    without the text, and the assertion would fail).
  - Keyboard return: `scripts/maestro-device.yaml`'s last block (openLink `apksim://dialogs?ime=1`; tap the activity's
    EditText, Back hides the keyboard and "Open editor" stays; tap "Open editor"; tap the dialog's EditText, Back hides
    its keyboard and "Close editor" stays; Back closes the dialog; Back closes the screen).
  - Back key: `javap` on `android/view/ViewRootImpl$NativePreImeInputStage.doOnBackKeyEvent` and
    `android/window/WindowOnBackInvokedDispatcher` in the runtime's android-all jar (the framework that runs the app);
    androidx activity-compose 1.13.0 `ComposePredictiveBackHandler`: `onBackStarted` sets `isPredictiveBack`, launches the
    collector on a BUFFERED channel; `onBackCompleted` closes that channel without cancelling it, so the same-turn
    invoke completes the gesture. material3 1.5.0 `BottomSheetKt` calls `BackHandler_androidKt.PredictiveBackHandler`,
    which is that path.
  - Back-callback flags, from the android-all jar's bytecode: `ParsingPackageUtils.parseBaseAppBasicFlags` reads the
    application's attribute (index 73) with the default `targetSdkVersion > 35` and calls
    `setOnBackInvokedCallbackEnabled`; `ParsedActivityUtils.parseActivityOrAlias` reads the activity's (index 62) and
    sets PRIVATE_FLAG 4 for true, 8 for false, nothing when absent; `ActivityInfo.hasOnBackInvokedCallbackEnabled` is
    `privateFlags & 12`, `isOnBackInvokedCallbackEnabled` is `privateFlags & 4` once that holds;
    `PackageInfoUtils.appInfoPrivateFlagsExt` sets bit 8 from the application's flag. The legacy
    `android.content.pm.PackageParser` never touches `privateFlagsExt`. Robolectric's `ShadowActivity.onBackPressed` is
    `finish()`.
  - Back on the test app's screens, read from the checks (all four pass, with the opt-out of `KeysActivity`):
    `scripts/key-focus-check.py` (KeysActivity, opted out: its `back`, `key BACK` and TV lines still read KEYCODE_BACK),
    `scripts/adb-check.py` `key_flags` (KeysActivity, same), `scripts/overlay-input-check.py` (`target=app` on the Compose
    BackHandler of the detail screen), `scripts/multiapp-check.sh` (`target=home` on MainActivity's first screen). Opted in by default:
    `DialogsActivity`, `FaultsViewsActivity`, `BluetoothActivity`, `TimerActivity`, `MainActivity`'s home.
  - `scripts/maestro-lifecycle.yaml` and `scripts/maestro-text.yaml` still pass.
  - The test app has no sheet with a field: `apksim://bottomsheet` has none, so the Back check (A) has no flow here.
  - Not covered by a script: setAirplaneMode, the per-app locale and the picker answer. Check them by hand: a flow with
    `setAirplaneMode`, `adb shell cmd connectivity airplane-mode`, and an app that calls setApplicationLocales.
- On upstream sync: the sealed root is in `rootNode`; keep it after `setQueryFromAppProcessEnabled`. The shadow for
  LocaleManager is a new class; register it in the same table as the others. Drop an item only when upstream's Robolectric
  or framework does the same and the proof still passes.
- Depends on: none
