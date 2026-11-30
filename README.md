# Mini Rotina

**Small daily routines, clear timers, and gentle encouragement for children.**

Created by [Daniel Dornelles Avramidis](https://github.com/danielzoa), an independent developer from Brazil.

[Platforms](#platforms-and-current-features) · [Run locally](#run-locally) · [Contributing](CONTRIBUTING.md) · [Português](#em-português)

<img src="windows/TimerInfantilWindows/Assets/MiniRotinaIconGrande.png" alt="Mini Rotina application icon" width="180">

## Why this project exists

Mini Rotina helps children move through everyday activities with simple visual cues and positive feedback. Free play receives a friendly completion message without a performance reward.

The repository contains two native implementations. Features differ by platform; the Windows and Android versions should be evaluated separately.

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

The app is designed without a backend or account system. The Android timer currently stops when its activity is destroyed; background continuity should not be assumed.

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

Open the repository root in Android Studio, sync Gradle, and run the `app` module on an emulator or device. This repository does not currently include a Gradle wrapper.

## Repository map

| Path | Purpose |
|---|---|
| `app/src/main/java/br/com/timerinfantil/activities/` | Android home screen and countdown |
| `app/src/main/res/` | Android layouts, strings, and visual resources |
| `windows/TimerInfantilWindows/` | WPF application |
| `AGENTS.md` | Existing product and development guidance |
| `CONTRIBUTING.md` | Contribution process and manual checks |

## Development priorities

- Capture real screenshots for both platforms; the image above is an icon.
- Document tested devices and Windows builds.
- Check Android timer behavior during rotation and backgrounding.
- Improve screen-reader labels, contrast, and touch targets through testing.
- Choose a project license with the author's approval.

## License

No project license file is currently included. Public availability of the repository does not itself grant an open-source license.

## Em português

Mini Rotina ajuda crianças a seguir pequenas rotinas com timers, alarmes e reforço positivo. A proposta é oferecer previsibilidade com uma interface simples, preservando a brincadeira livre sem cobrança de desempenho.

Há versões nativas para Windows e Android, com recursos diferentes. A tabela acima distingue o que existe em cada uma; as instruções mostram como abrir e executar o projeto.
