# Jugglr

I have been playing around with various LLMs and wanted an Android application that can help manage my to-do lists and schedules... Basically a voice activated google calendar.  I use it daily for keeping track of things big and small.

Jugglr is a personal, fully offline task juggler for Android 17 (GrapheneOS). Tasks live in five lists and move between them freely:

- **Inbox**: where new tasks land until you sort them.
- **Now**: things you can do in under an hour.
- **Waiting On**: waiting for someone else to act. It shows how long you've been waiting. Waiting tasks don't take alarms; dated events go in Calendar.
- **Calendar**: dated events with alarms. It shows the next 3 upcoming events as text, a month calendar with a dot on each day that has events, and a quick-add card (title, notes, time, alarm switch) for the selected day.
- **Someday**: longer-term projects and ideas.
- **Done**: checked-off tasks with the time you spent on them. Clear them by hand.

Tasks can have a time limit with a Start/Pause countdown timer, a due date with an optional reminder, an alarm, notes, and a manual order (drag the handle). Swipe a task left or right to move it to the neighbouring list. The envelope button emails all the lists through your mail app.

Speech recognition runs on the phone with [Vosk](https://alphacephei.com/vosk/) and its small English model, which is bundled in the APK. The app has **no INTERNET permission**, and nothing leaves the phone except an email you choose to send.

## Voice commands

Tap the mic (in the app or on the home-screen widget) and speak. Jugglr listens until you pause, shows what it understood, and runs it after two seconds. Tap **Edit** to fix a misheard word, or **Cancel**. Every change can be undone from the snackbar.

| Say | Does |
|---|---|
| “Now make breakfast for twenty minutes” | Add to Now, with a 20 min limit |
| “Waiting on the plumber's quote” · “Someday learn piano” | Add to Waiting On / Someday |
| “Calendar dentist at three pm tomorrow” · “Schedule haircut Friday at nine” | Add a Calendar event with an alarm at that time |
| “Add call bob” · “Inbox call the dentist” | Add to Inbox |
| “Add fix the fence to someday” | Add to a named list |
| “Move breakfast to waiting” · “Move dentist to calendar” | Move between lists |
| “Move laundry to the top” | Reorder |
| “Start breakfast” · “Pause” · “Stop timer” | Timer |
| “Done breakfast” · “Mark laundry as done” | Complete |
| “Set laundry to forty minutes” · “Taxes takes two hours” | Set the time limit |
| “Remind me about the dentist at three pm tomorrow” | Due date + reminder |
| “Rent due Monday” | Due date |
| “Set an alarm for laundry at seven am tomorrow” · “Wake me up for gym at six am” | Alarm |
| “Cancel the alarm for laundry” | Turn an alarm off |
| “Delete laundry” · “Export” | Delete, email the lists |

Task names are fuzzy-matched, so “breakfast” finds “Make breakfast”. If two tasks match equally, Jugglr asks which one you meant. Anything it doesn't recognise can be added to a list with one tap. You can also type a command instead of speaking.

## Timer

**Start** counts down from the task's time limit. It counts up if the task has no limit. The running timer shows as a notification with a live countdown and Pause/Done buttons. An exact alarm fires a “Time's up” alert when the limit runs out, even with the app closed. After that the timer keeps counting overtime. Only one timer runs at a time. Time spent is added up on the task and included in the email export.

## Calendar

A Calendar event's time is its date (the editor calls it **When**). The alarm is separate and defaults to the same time, so the event stays on the calendar after the alarm is dismissed. Tap a day to see its events and add one; tap the month name to jump back to today. Events without a date are listed under **No date**.

<img src="docs/calendar.png" alt="Calendar tab: Next up card listing the next three events, a December month grid with dots on days that have events, and the quick-add card for the selected day" width="300">

## Alarms

Any task in Inbox, Now, Someday or Calendar can have an alarm. Waiting On tasks can't: moving a task there clears its alarm (Undo puts it back), and setting an alarm on a waiting task by voice moves it to Calendar. When this version was first installed, waiting tasks with a future alarm were moved to Calendar. Set it with **Alarm → Set** in the task editor, or by voice. It is separate from the due date. A reminder is a single notification; an alarm keeps ringing until you stop it. It plays your phone's alarm sound on the alarm volume, vibrates, and shows a full-screen Snooze / Dismiss page over the lock screen. If the phone is in use, it shows a heads-up notification with the same buttons instead. Snooze rings again in 10 minutes, and Dismiss clears the alarm. An alarm that nobody answers stops after 10 minutes. Completing or deleting the task cancels its alarm. Alarms appear in the status bar like clock alarms and survive a restart.

## Requirements

- JDK 17 (the build uses `~/.local/share/mise/installs/java/17` when `JAVA_HOME` is unset).
- Android SDK at `~/android-sdk` with platform `android-37.2`. Android Gradle Plugin 9.4.1, Gradle 9.8.2 (wrapper included), Kotlin 2.4.21.

## Build, run, deploy

```bash
scripts/fetch-model.sh                 # once: downloads the Vosk model into app/src/main/assets (gitignored)
./gradlew :app:testDebugUnitTest       # parser, matcher and export tests
scripts/emulator.sh                    # boot Pixel8_API_37 with the host microphone
scripts/deploy.sh                      # build debug, install and launch on the only connected device
scripts/deploy.sh <serial>             # ...or a specific one (see ~/android-sdk/platform-tools/adb devices -l)
```

On the emulator the microphone is your computer's (`-allow-host-audio`).

### Release APK for the phone

1. Create a signing key once and keep it backed up outside the repo:
   `keytool -genkeypair -v -keystore ~/keys/jugglr.jks -keyalg RSA -keysize 4096 -validity 10000 -alias jugglr`
2. Create `keystore.properties` in the project root (gitignored):
   ```
   storeFile=/home/you/keys/jugglr.jks
   storePassword=…
   keyAlias=jugglr
   keyPassword=…
   ```
   Debug builds use this key too when the file exists, so Jugglr can hold llmr's signature permission during development (see **Email suggestions**).
3. `./gradlew :app:assembleRelease` builds `app/build/outputs/apk/release/app-release.apk`: R8-shrunk, arm64 only, about 66 MB, most of which is the voice model. Without `keystore.properties` the release APK is signed with the debug key.
4. Install it with `~/android-sdk/platform-tools/adb -s <serial> install -r app/build/outputs/apk/release/app-release.apk`, or copy it to the phone and open it from Files. Keep using the same key so updates install in place.

To try a release build on the x86_64 emulator, add `-Pjugglr.releaseAbis=arm64-v8a,x86_64`.

## Permissions

Jugglr asks for each permission when you first use the feature that needs it:

- **Microphone**: on the first mic tap. If you deny it, you can still type commands.
- **Notifications**: on the first timer start or reminder.
- **Exact alarms** (`USE_EXACT_ALARM`): granted at install. Used for time's-up, reminder and task alarms.
- **Foreground service (media playback)** and **full-screen intent**: granted at install. Used to ring a task alarm and show it over the lock screen.
- **Boot**: puts reminders and the running timer back after a restart or app update.
- **llmr summaries** (`com.llmr.permission.READ_SUMMARIES`): granted at install, but only if llmr is installed and signed with the same key.

## Email suggestions (llmr)

[llmr](../llmr) is a separate app that reads Gmail on the phone and summarises the important emails with an on-device model. When it's installed, Jugglr shows a **From mail (N)** strip at the top of the Inbox:

- **Add** creates an Inbox task: the suggested action (or the subject) as the title, the summary, sender and a Gmail link in the notes, and the due date at 9:00 if the email gives one. Undo removes the task.
- **Dismiss** hides the suggestion for good. **Open in Gmail** hands the link to the Gmail app or browser.
- A task added from mail remembers its thread (`sourceRef`), so the same thread isn't added twice.
- When llmr finishes a batch it sends Jugglr a broadcast, and Jugglr posts one quiet notification ("2 important emails to review").

Jugglr still has no INTERNET permission: it reads llmr's ContentProvider on the phone. Both apps must be signed with the same key (`keystore.properties`), because llmr's permission is signature level. If llmr isn't installed, or is signed with another key, the strip simply doesn't appear.

## Layout

```
app/src/main/java/com/jugglr/app/
  data/      Task entity, Room DB, TaskRepository (all mutations, undo, side effects)
  voice/     VoskEngine, CommandParser + Spoken (numbers/durations/times), TaskMatcher,
             CommandExecutor, VoiceSession (listen → confirm → run), VoiceCaptureActivity (widget)
  timer/     TimerController (notification + alarm), TimerReceiver (Pause/Done/time-up)
  reminder/  ReminderScheduler, ReminderReceiver, BootReceiver
  alarm/     AlarmScheduler, AlarmService (rings), AlarmActivity (full-screen Snooze/Dismiss)
  export/    EmailExporter (plain-text summary + mail intent)
  mail/      MailContract (copy of llmr's), Suggestion (→ task draft), MailSuggestions (provider client),
             NewSummariesReceiver (llmr's broadcast → notification)
  widget/    Glance home-screen widget
  ui/        Compose screens
```
