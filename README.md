# Pet Hour

**Uma rotina que a criança consegue acompanhar. · A daily routine kids can follow.**

![Pet Hour — pequenas aventuras do dia com Pingo](docs/marketing/images/mini-rotina-propaganda-referencias.png)

*Conceito visual da evolução do produto. As telas ilustradas incluem recursos em desenvolvimento.*

Da primeira escovação à hora de dormir, o Pet Hour mostra o que vem agora e quanto tempo falta. A criança acompanha pelo círculo na tela. A família escolhe a ordem e a duração das atividades.

Na próxima prévia Android, a criança pode escolher entre seis pets e tocar neles para dar carinho. À noite, uma canção de ninar acompanha a rotina enquanto o responsável confirma a hora de encerrar.

[Conheça a oportunidade](docs/marketing/OPORTUNIDADE.md) · [Veja o código Android](app/src/main/) · [Contribua](CONTRIBUTING.md)

[Baixar o Pet Hour para Android](https://github.com/danielzoa/mini-rotina/releases/tag/v2.1.2-preview) · [Como verificar o APK](docs/VALIDACAO-ANDROID.md)

A prévia guarda o progresso e as rotinas no aparelho. Para manter os dados ao atualizar, instale o novo APK sobre a prévia anterior.

## Acompanhe a evolução

O projeto tem versões nativas para Android e Windows. Na prévia pública para Android, os responsáveis já podem ordenar seis atividades e escolher quanto tempo cada uma dura. A próxima entrega em teste acrescenta a escolha do pet e uma rotina de sono com música.

| Entrega | Situação em 03/12/2026 |
|---|---|
| Atividades, timer, pausa e estrelas locais | Presentes na base Android |
| Redesenho visual | Integrado à prévia 2.1 |
| Pingo evolutivo, XP, níveis e conquistas | Integrados à prévia 2.1 |
| Escolha entre português e inglês | Salva no aparelho |
| Rotinas editáveis e área dos responsáveis | Ordem e duração das seis atividades, salvas localmente |
| Pingo ilustrado e timer circular | Incluídos na prévia 2.1 |
| Seis pets, sentimentos e rotina de sono com música | Em teste no [PR 7](https://github.com/danielzoa/mini-rotina/pull/7) |

<img src="docs/marketing/images/android-home-2-1-pt.png" alt="Captura real da prévia Android com atividade sugerida, estrelas e conquistas" width="300">

*Captura real da prévia 2.1 no emulador Android API 36, em 01/12/2026. O saldo mostrado é um dado de teste.*

<img src="docs/marketing/images/android-timer-2-1-en.png" alt="Timer circular em inglês aguardando confirmação da criança" width="240"> <img src="docs/marketing/images/android-parents-2-1-en.png" alt="Área dos pais em inglês para ordenar atividades e ajustar a duração" width="240">

### A hora de dormir com Pingo

<img src="docs/marketing/images/android-sono-2-2.png" alt="Pingo dorme sobre um travesseiro. A tela pergunta se a criança já dormiu e oferece os botões Sim e Não." width="300">

*Captura real do candidato Android 2.2 no emulador.*

A prévia pública 2.1.2 passou na integração contínua para Android. As próximas verificações cobrem o som em aparelho físico, a leitura com TalkBack e a experiência das famílias. [Resultado da prévia](https://github.com/danielzoa/mini-rotina/actions/runs/46946728358) · [Plano de validação da próxima versão](docs/PLANO-TERRA-SOL.md)

## Uma oportunidade para construir juntos

O Pet Hour parte de uma necessidade cotidiana das famílias, acompanhar pequenas atividades com clareza e incentivo. A visão é combinar uma experiência que a criança reconheça com ferramentas práticas para os responsáveis organizarem o dia.

A hipótese comercial reúne um núcleo gratuito e recursos opcionais para adultos, como múltiplas rotinas, perfis e personalização. A próxima fase busca testar a utilidade com famílias e medir uso recorrente antes de definir preço e cobrança.

**Buscamos conversar com parceiros de produto, design, educação e investidores interessados nessa construção.** O projeto está em fase de protótipo e prévia técnica. Tração, receita e disposição a pagar são hipóteses a validar.

Conheça os marcos e as formas de participação no [documento de oportunidade](docs/marketing/OPORTUNIDADE.md). Para iniciar uma conversa, [abra uma issue](https://github.com/danielzoa/mini-rotina/issues) com sua área de interesse e proposta de contribuição.

## For partners and investors

Pet Hour turns everyday activities into little adventures with visual timers and gentle encouragement. The product roadmap focuses on practical routine tools for parents and a recognizable companion for children.

The Android preview adds Pingo’s progression, XP, levels and achievements. Family testing, reliable routine flows and evidence of ongoing use are the next milestones. We welcome conversations with product, design and education partners, and investors interested in this early stage. Monetization remains a hypothesis to validate.

The campaign image presents the planned visual direction. The screenshot shows a real debug preview. See the [opportunity brief](docs/marketing/OPORTUNIDADE.md) for current evidence and next milestones.

---

**Small daily routines, clear timers, and gentle encouragement for children.**

Created by [Daniel Dornelles Avramidis](https://github.com/danielzoa), an independent developer from Brazil.

[Platforms](#platforms-and-current-features) · [Run locally](#run-locally) · [Contributing](CONTRIBUTING.md) · [Português](#em-português)

<img src="windows/TimerInfantilWindows/Assets/MiniRotinaIconGrande.png" alt="Pet Hour application icon" width="180">

## Why this project exists

Pet Hour helps children move through everyday activities with simple visual cues and positive feedback. Free play receives a friendly completion message without a performance reward.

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

## Em português

Pet Hour ajuda crianças a seguir pequenas rotinas com timers, alarmes e reforço positivo. A proposta é oferecer previsibilidade com uma interface simples, preservando a brincadeira livre sem cobrança de desempenho.

Há versões nativas para Windows e Android, com recursos diferentes. A tabela acima distingue o que existe em cada uma; as instruções mostram como abrir e executar o projeto.
