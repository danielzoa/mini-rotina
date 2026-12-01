# Mini Rotina 2.1 — execução e validação

Verificado em 01/12/2026 com emulador Android API 36. Build e lint passaram pelo wrapper. As 15 verificações Java de progressão e as 39 verificações de regressão no emulador passaram. Os testes usaram dados locais de demonstração.

SHA-256 do APK debug gerado localmente — `9F43517F5BD4061FC702928421511B2E4F453E3577E5D2BBF0D03512D79B25DB`. A verificação da assinatura passou, com o aviso da ferramenta sobre a entrada de metadados em META-INF.

## O que mudou

- Português e inglês com preferência local, recursos de texto traduzidos e identificação das atividades preservada entre idiomas.
- Correção dos encaixes nas barras do sistema em Android com edge-to-edge.
- Timer circular, pausa, retomada na recriação da tela e confirmação “Terminei” após o tempo acabar.
- Uma sessão ativa por vez. Começar uma nova sessão invalida a anterior para premiação. Tentativas repetidas da sessão já premiada não alteram o saldo. A operação mantém saldo, atividades do dia e sessão premiada na mesma gravação de SharedPreferences.
- Brincadeira livre recebe mensagem leve ao finalizar e não concede estrelas ou XP.
- Área dos pais com uma pergunta aritmética de entrada. Este acesso serve para orientar o fluxo familiar. O editor permite reordenar as seis atividades e configurar de 1 a 120 minutos. Alterações são persistidas ao tocar em Salvar.
- Tela inicial sugere a próxima atividade pendente na ordem configurada e mostra até duas seguintes. As conclusões continuam identificadas pelas chaves históricas em português, separadas dos rótulos traduzidos.
- Pingo ilustrado após a fase do ovo e na tela do timer. Os estágios de dragão compartilham a mesma ilustração nesta entrega.

## Compilar

JDK 17 ou superior, SDK Android 35, AGP 8.7.3 e Gradle wrapper 8.10.2. O checksum da distribuição está no arquivo do wrapper.

```powershell
./gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O APK é debug. Atualizar uma instalação anterior preservando seus dados exige assinatura compatível. O fluxo de publicação de loja e a assinatura de produção ficam para um marco posterior.

## Regressões no emulador

A suíte usa Instrumentation nativa do Android, sem bibliotecas de teste adicionais. Executar somente em uma instalação dedicada a testes, pois a suíte limpa suas preferências locais.

```powershell
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w br.com.timerinfantil.test/br.com.timerinfantil.tests.SmokeInstrumentation
```

O resultado deve conter `device checks passed`. A suíte cobre saldo anterior, A/B/A em recompensas, repetição da mesma sessão, rotina salva, duração inválida, idioma, confirmação de conclusão, recriação após pausa ou conclusão e brincadeira livre.

## Limites e próximos testes

Validar em aparelhos físicos, com fonte ampliada e TalkBack, e obter feedback de famílias. A pergunta da área dos pais é uma escolha simples de interação. Perfis, relatórios semanais, loja, sincronização e cobrança seguem como marcos futuros.

O timer usa CountDownTimer e Bundle, com deadline baseado em elapsedRealtime. Um novo timer substitui a sessão anterior. Retomar a tela recriada é suportado. Continuidade após fechar a tarefa ou reiniciar o aparelho requer persistência e agendamento adicionais.

## Arte

`app/src/main/res/drawable-nodpi/pingo.png` foi criado com ImageGen integrada em 01/12/2026, com fundo transparente, seguindo a direção de Pingo verde-turquesa, barriga clara, chifres amarelos e asas laranja. A ilustração foi inspecionada antes da inclusão.

Prompt usado — “Create a production app illustration asset, transparent background. A single friendly baby dragon named Pingo, turquoise-green body, pale mint belly, small dark teal spikes, two yellow horns, orange wing membranes. Full body seated, waving, smiling with eyes gently curved, rounded welcoming proportions. Soft paper-cut clay children's book style, premium clean silhouette, warm light, consistent with the Mini Rotina reference mascot. No text, no logo, no ground scene, no shadows outside the character, generous transparent margin. Centered square canvas. Use as the companion illustration in a gentle children's daily routine Android app.”
