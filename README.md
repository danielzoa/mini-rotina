# Mini Rotina

**Pequenas aventuras do dia. · Little everyday adventures.**

![Mini Rotina — pequenas aventuras do dia com Pingo](docs/marketing/images/mini-rotina-propaganda-referencias.png)

*Conceito visual da evolução do produto. As telas ilustradas incluem recursos em desenvolvimento.*

Uma escova de dentes, um livro, um quarto para organizar. O Mini Rotina transforma pequenas atividades em uma experiência visual, com tempo claro, incentivo gentil e espaço para brincar.

A criança encontra um próximo passo. A família acompanha uma proposta de rotina mais clara e acolhedora. Pingo, o companheiro de aventuras, dá personalidade à evolução do projeto.

[Conheça a oportunidade](docs/marketing/OPORTUNIDADE.md) · [Veja o código Android](app/src/main/) · [Contribua](CONTRIBUTING.md)

## Acompanhe a evolução

O projeto tem versões nativas para Android e Windows. A próxima fase concentra o desenvolvimento da experiência Android, com rotinas personalizáveis e uma área dedicada aos responsáveis.

| Entrega | Situação em 01/12/2026 |
|---|---|
| Atividades, timer, pausa e estrelas locais | Presentes na base Android |
| Redesenho visual | [PR #1 em revisão](https://github.com/danielzoa/mini-rotina/pull/1) |
| Pingo evolutivo, XP, níveis e conquistas | [Prévia 2.0 no PR #2](https://github.com/danielzoa/mini-rotina/pull/2) |
| Escolha entre português e inglês | Implementação local em validação |
| Rotinas editáveis e área dos responsáveis | Próximo marco de produto |
| Pingo ilustrado e timer circular | Direção visual planejada |

<img src="docs/marketing/images/android-home-pt.png" alt="Captura real da prévia Android com atividade sugerida, estrelas e conquistas" width="300">

*Captura real do APK debug em emulador Android API 36, em 01/12/2026. Inclui alterações locais de idioma que aguardam integração.*

A prévia Android compilou localmente e passou nas 15 verificações das regras de progressão. O APK foi instalado e abriu no emulador. A próxima validação cobre o fluxo completo, acessibilidade, preservação dos dados e uso com famílias.

## Uma oportunidade para construir juntos

O Mini Rotina parte de uma necessidade cotidiana das famílias, acompanhar pequenas atividades com clareza e incentivo. A visão é combinar uma experiência que a criança reconheça com ferramentas práticas para os responsáveis organizarem o dia.

A hipótese comercial reúne um núcleo gratuito e recursos opcionais para adultos, como múltiplas rotinas, perfis e personalização. A próxima fase busca testar a utilidade com famílias e medir uso recorrente antes de definir preço e cobrança.

**Buscamos conversar com parceiros de produto, design, educação e investidores interessados nessa construção.** O projeto está em fase de protótipo e prévia técnica. Tração, receita e disposição a pagar são hipóteses a validar.

Conheça os marcos e as formas de participação no [documento de oportunidade](docs/marketing/OPORTUNIDADE.md). Para iniciar uma conversa, [abra uma issue](https://github.com/danielzoa/mini-rotina/issues) com sua área de interesse e proposta de contribuição.

## For partners and investors

Mini Rotina turns everyday activities into little adventures with visual timers and gentle encouragement. The product roadmap focuses on practical routine tools for parents and a recognizable companion for children.

The Android preview adds Pingo’s progression, XP, levels and achievements. Family testing, reliable routine flows and evidence of ongoing use are the next milestones. We welcome conversations with product, design and education partners, and investors interested in this early stage. Monetization remains a hypothesis to validate.

The campaign image presents the planned visual direction. The screenshot shows a real debug preview. See the [opportunity brief](docs/marketing/OPORTUNIDADE.md) for current evidence and next milestones.

---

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
