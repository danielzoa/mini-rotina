# Pet Hour

**A daily routine kids can follow.**

From brushing teeth to bedtime, Pet Hour shows kids what comes next and how much time is left. Caregivers can adjust the order and length of activities, and kids get gentle encouragement along the way.

[Download the Android preview](https://github.com/danielzoa/mini-rotina/releases/tag/v2.1.2-preview) · [Build locally](#run-locally) · [Contribute](CONTRIBUTING.md)

<img src="docs/marketing/images/android-timer-2-1-en.png" alt="Pet Hour's circular timer awaiting confirmation" width="240"> <img src="docs/marketing/images/android-parents-2-1-en.png" alt="Caregiver screen for arranging activities and adjusting their duration" width="240">

*Screenshots from the Android 2.1 preview.*

## What families can do today

- Arrange six activities and set the time for each one.
- Follow a visual countdown, with pause and resume, and collect stars for completing routine activities.
- Watch Pingo grow as progress builds. Free play ends with a friendly message.
- Switch between English and Portuguese. Routines and progress are stored on the device.

The next Android preview adds six selectable pets, a reaction when children tap their pet, and a bedtime routine with a lullaby and caregiver confirmation. [Follow development](https://github.com/danielzoa/mini-rotina/pull/7)

## For families, partners, and investors

We're looking to pilot Pet Hour with families and learn whether kids can follow the routine with less prompting and whether caregivers find it easy to set up. We're exploring optional paid features for caregivers, including additional routines and profiles. [Read the six-month pilot proposal](docs/marketing/INVESTOR-BRIEF.md) · [Get in touch](https://github.com/danielzoa/mini-rotina/issues/new)

Created by [Daniel Dornelles Avramidis](https://github.com/danielzoa), an independent developer based in Brazil.

## Platforms and current features

| Area | Windows | Android |
|---|---|---|
| Technology | C#, WPF, .NET 10 | Java, XML layouts |
| Activity countdown | Start and pause controls | Countdown with pause and resume |
| Positive feedback | Local star rewards | Local star rewards for routine completion |
| Free play | Dedicated activity | Dedicated activity without a star reward |
| Scheduling and themes | Documented in the Windows implementation | Not part of the current Android activity flow |
| Persistence | Local application data | SharedPreferences |
| Main entry point | `windows/TimerInfantilWindows/MainWindow.xaml.cs` | `app/src/main/java/br/com/timerinfantil/activities/MainActivity.java` |

The app is designed without a backend or account system. The Android timer restores saved state when its Activity is recreated. It uses an elapsed-time deadline while running. Timer expiration asks the child to confirm completion before awarding progress. Closing the task or rebooting has no persistent alarm service.

## Activities

The Android home screen includes brushing teeth, school, tidying the room, homework, reading, bedtime, and free play. The Windows version also documents an online-games activity.

## Run locally

```bash
git clone https://github.com/danielzoa/mini-rotina.git
cd mini-rotina
```

### Windows

Use Windows with a .NET SDK that supports `net10.0-windows`.

```powershell
dotnet run --project windows/TimerInfantilWindows/TimerInfantilWindows.csproj
```

Create a single-file, framework-dependent build:

```powershell
dotnet publish windows/TimerInfantilWindows/TimerInfantilWindows.csproj -c Release -r win-x64 --self-contained false -p:PublishSingleFile=true -p:DebugType=None -p:DebugSymbols=false -o Executavel
```

This build still requires the matching .NET Desktop Runtime on the target computer.

### Android

Open the repository root in Android Studio, sync Gradle, and run the `app` module. The Gradle wrapper pins version 8.14.8 with a distribution checksum. Use JDK 17 or newer and Android SDK 35. On Windows, run `./gradlew.bat :app:assembleDebug :app:lintDebug`. See [Android validation](docs/VALIDACAO-ANDROID.md) for device checks.

## Repository map

| Path | Purpose |
|---|---|
| `app/src/main/java/br/com/timerinfantil/activities/` | Android home screen and countdown |
| `app/src/main/res/` | Android layouts, strings, and visual resources |
| `windows/TimerInfantilWindows/` | WPF application |
| `AGENTS.md` | Existing product and development guidance |
| `CONTRIBUTING.md` | Contribution process and manual checks |

## Development priorities

- Capture and validate the Windows interface alongside the Android preview.
- Document tested devices and Windows builds.
- Check Android timer behavior during rotation and backgrounding.
- Improve screen-reader labels, contrast, and touch targets through testing.
- Choose a project license with the author's approval.

## License

No project license file is currently included. Public availability of the repository does not itself grant an open-source license.
