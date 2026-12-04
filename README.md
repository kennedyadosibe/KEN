# Ken

Ken is a lightweight, CLI-built Android voice assistant.

## Why I started KEN

The idea for KEN came from an ordinary but uncomfortable moment. I was walking
beside a busy road and needed to call someone I had not contacted for a long
time. Finding the contact meant looking down at my phone, searching through
names, and repeatedly shifting my attention away from the road. The safest
choice is to stop somewhere away from traffic before using a phone, but the
experience raised a design question: why should finding and calling a saved
contact require so much visual attention?

As an Android user, I started imagining a small personal assistant that could
listen to a clear instruction and carry out a limited set of useful phone
actions. I wanted a focused assistant for tasks I regularly need, not a
replacement for every Android feature.

Voice-assisted calling was the first goal. Contact matching needs to account
for similar names, speech recognition mistakes, and incomplete commands. When
a match is uncertain, KEN should ask for confirmation instead of immediately
placing a call. Convenience is useful only when it does not create a new
mistake.

The idea grew to include opening apps, controlling the flashlight, setting
alarms and reminders, and drafting messages for review. These actions can help
when someone is occupied, has wet hands, or wants to avoid navigating several
screens. KEN is meant to reduce unnecessary interaction while keeping the user
in control; it is not a reason to use a phone carelessly or stop paying
attention to the surroundings.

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
