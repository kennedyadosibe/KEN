# Ken

Ken is a lightweight, CLI-built Android voice assistant.

Contact lookup checks exact spelling first, then spacing and punctuation,
pronunciation, and finally small transcription mistakes. Ambiguous matches are
never called automatically.

Version 0.4 adds Android's Assistant role. After selecting Ken in the app, the
phone's assistant gesture or power-button shortcut launches Ken directly into
offline listening mode.

The experimental software "Hey Ken" listener is paused because Samsung's
recognizer repeatedly cycles the microphone and causes vibration. Use the
configured assistant gesture until Ken has a dedicated local wake-word engine.

Version 0.6 adds app launching, flashlight control, alarms, local reminders,
SMS drafts, and WhatsApp drafts. Message commands always open a draft for
review instead of silently sending it.

## Current commands

- “Call Blinks”
- “Phone Blinks”
- “Ring my girlfriend”
- “Get Blinks on the phone”
- “Call my girlfriend” (after saving an alias in the app)
- “What’s the time?”
- “What’s today’s date?”

## Build

```powershell
.\scripts\build.ps1
```

The debug APK is written to:

```text
app\build\outputs\apk\debug\app-debug.apk
```

## Install on a connected phone

Enable USB debugging, authorize the computer, then run:

```powershell
.\scripts\install.ps1
```

The first version uses tap-to-speak. Background “Hey Ken” wake-word support is
planned after the core commands are verified on the phone.
