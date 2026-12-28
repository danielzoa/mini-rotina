# Pet Hour

![Pet Hour storybook cover. Pingo waves from a window with an open book as the moon rises.](docs/marketing/images/pet-hour-storybook.webp)

**A daily routine kids can follow.**

[Guia da versão 2.2 e galeria das 24 poses](docs/marketing/PET-HOUR-22.md) · [Interactive demo source](showcase/)

Open `showcase/index.html` locally. The demo runs offline with three 10-second tasks and no audio. The Android candidate includes four illustrated states per companion and a dark bedtime palette.

From brushing teeth to bedtime, Pet Hour shows kids what comes next and how much time is left. Caregivers can adjust the order and length of activities, and kids get gentle encouragement along the way.

[Android previews](https://github.com/danielzoa/pet-hour/releases) · [Pet Hour Parents](https://pet-hour-parents.danielzoa3.workers.dev) · [Guia em português](docs/marketing/OPORTUNIDADE.md) · [Build locally](#run-locally) · [Contribute](CONTRIBUTING.md)

## What families can do today

- Arrange six activities and set the time for each one.
- Follow a visual countdown, with pause and resume, and collect stars for completing routine activities.
- Watch Pingo grow as progress builds. Free play ends with a friendly message.
- Switch between English and Portuguese. Routines and progress are stored on the device.

## Meet the six companions

In the Android 2.2 candidate, children can choose a pet and tap it for affection. These are the portraits used by the app.

| Pingo | Lilac dragon | Tiger cub |
|:---:|:---:|:---:|
| <img src="app/src/main/res/drawable-nodpi/pingo.png" width="148" alt="Pingo, a smiling turquoise dragon"> | <img src="app/src/main/res/drawable-nodpi/pet_lilac.webp" width="148" alt="Lilac dragon"> | <img src="app/src/main/res/drawable-nodpi/pet_tiger.webp" width="148" alt="Tiger cub"> |
| **Lion cub** | **Blue wolf pup** | **Caramel wolf pup** |
| <img src="app/src/main/res/drawable-nodpi/pet_lion.webp" width="148" alt="Lion cub"> | <img src="app/src/main/res/drawable-nodpi/pet_blue_wolf.webp" width="148" alt="Blue wolf pup"> | <img src="app/src/main/res/drawable-nodpi/pet_caramel_wolf.webp" width="148" alt="Caramel wolf pup"> |

## From setup to bedtime

| Caregiver setup · public Android 2.1 preview | Bedtime · earlier 2.2 layout, before the dark palette |
|:---:|:---:|
| <img src="docs/marketing/images/android-parents-2-1-en.png" alt="Caregiver settings showing the order and duration of activities" width="220"> | <img src="docs/marketing/images/android-sono-2-2.png" alt="Sleeping Pingo above the silent bedtime question in Portuguese" width="220"> |
| Set reading time and move it earlier in the routine. | A lullaby plays. When the timer ends, the caregiver can finish or start another interval. |

If the bedtime question goes unanswered for five minutes, the candidate stops the music and closes the timer. [Bedtime implementation and checks](docs/VALIDACAO-ANDROID.md)

## For families, partners, and investors

We're looking to pilot Pet Hour with families and learn whether kids can follow the routine with less prompting and whether caregivers find it easy to set up. We're exploring optional paid features for caregivers, including additional routines and profiles. [Read the six-month pilot proposal](docs/marketing/INVESTOR-BRIEF.md) · [Get in touch](https://github.com/danielzoa/pet-hour/issues/new)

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
git clone https://github.com/danielzoa/pet-hour.git pet-hour
cd pet-hour
```

### Windows

Use Windows with a .NET SDK that supports `net10.0-windows`. The publish command produces `PetHour.exe`.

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
