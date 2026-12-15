# Ripple Unlock (LSPosed module)
Water ripple that bends the lock screen from the fingerprint sensor on unlock.

Build: open in Android Studio -> Build > Build APK -> install.
LSPosed: enable module, scope = System UI, then reboot (or restart SystemUI).
Tweak ORIGIN_X / ORIGIN_Y / BEND_STRENGTH / SPEED / DURATION_MS in MainHook.java.
Requires Android 13+ (AGSL shaders). If nothing happens, check LSPosed logs for
"RippleUnlock" - class names can differ on some ROMs.
