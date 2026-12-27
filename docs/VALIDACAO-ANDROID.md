# Pet Hour — execução e validação

## Prévia pública e versão em teste

O candidato Android **2.2-preview** usa o código de versão **6**. Em um emulador Android API 36, a instalação por cima da 2.1.2 pública foi aceita com a mesma assinatura e o candidato passou nas 67 verificações da suíte. A conferência anterior com progresso fictício usou dois APKs de código 5. A escuta em aparelho físico e o uso manual com TalkBack seguem pendentes.

A [prévia pública 2.1.2](https://github.com/danielzoa/mini-rotina/releases/tag/v2.1.2-preview) é a referência para atualização. O SHA-256 do APK publicado é `61602e8566a1ff5acf5bf06f65587cce23012a739e6abdb96bd0fab55763dd3f`. O [PR 7](https://github.com/danielzoa/mini-rotina/pull/7) acrescenta pets, sentimentos e sono. Os critérios para distribuir essa próxima prévia estão no [plano de entrega](PLANO-TERRA-SOL.md).

## Histórico da prévia 2.1.1

A prévia 2.1.1 usa o código de versão 4. No Android, se o aparelho falhar ao gravar a sessão, o app avisa a família e volta à tela inicial. A atividade pode ser iniciada de novo quando o armazenamento estiver disponível.

O APK de prévia tem depuração desativada. Ele usa a mesma chave de teste da prévia pública 2.1 para permitir a atualização com os dados existentes. A assinatura de produção é uma etapa separada, sob controle do responsável pela distribuição. O SHA-256 do APK histórico 2.1.1 é `7569400d186fc37b674c071ce5b1b150b5eeec8a6eb8849057c9136ab6c0a7ad`.

As preferências de idioma, rotina e progresso ficam no aparelho. O aplicativo desativa o backup do Android e exclui as preferências da transferência entre aparelhos no Android 12 ou posterior. Desinstalar o app pode apagar esse progresso.

- Português e inglês com preferência local, recursos de texto traduzidos e identificação das atividades preservada entre idiomas.
- Correção dos encaixes nas barras do sistema em Android com edge-to-edge.
- Timer circular, pausa, retomada na recriação da tela e confirmação “Terminei” após o tempo acabar.
- Uma sessão ativa por vez. Começar uma nova sessão invalida a anterior para premiação. Tentativas repetidas da sessão já premiada não alteram o saldo. A operação mantém saldo, atividades do dia e sessão premiada na mesma gravação de SharedPreferences.
- Brincadeira livre recebe mensagem leve ao finalizar e não concede estrelas ou XP.
- Área dos pais com uma pergunta aritmética de entrada. Este acesso serve para orientar o fluxo familiar. O editor permite reordenar as seis atividades e configurar de 1 a 120 minutos. Alterações são persistidas ao tocar em Salvar.
- Tela inicial sugere a próxima atividade pendente na ordem configurada e mostra até duas seguintes. As conclusões continuam identificadas pelas chaves históricas em português, separadas dos rótulos traduzidos.
- Pingo ilustrado após a fase do ovo e na tela do timer. Os estágios de dragão compartilham a mesma ilustração nesta entrega.

## Compilar

JDK 17 ou superior, SDK Android 35, AGP 8.7.3 e Gradle wrapper 8.14.8. O checksum da distribuição está no arquivo do wrapper.

```powershell
./gradlew.bat :app:assemblePreview :app:assembleDebugAndroidTest :app:lintDebug
adb install -r app/build/outputs/apk/preview/app-preview.apk
```

Para atualizar uma instalação pública, use o APK da página de versões do GitHub. Cada ambiente de desenvolvimento ou CI pode gerar sua própria chave de teste.

## Regressões no emulador

A suíte usa Instrumentation nativa do Android, sem bibliotecas de teste adicionais. Executar somente em uma instalação dedicada a testes, pois a suíte limpa suas preferências locais.

```powershell
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
python tests/run_android_smoke.py
```

O verificador exige a confirmação final de sucesso da instrumentação. Uma asserção, interrupção ou saída incompleta encerra a verificação com erro, inclusive quando o adb devolve código zero. O GitHub Actions executa esse verificador contra o APK de prévia antes de disponibilizar o artefato. A suíte cobre saldo anterior, A/B/A em recompensas, repetição da mesma sessão, rotina salva, duração inválida, idioma, confirmação de conclusão, recriação após pausa ou conclusão e brincadeira livre.

## Limites e próximos testes

Na versão em desenvolvimento, Dormir tem música suave que continua com a tela apagada e para ao sair do timer. Ao zerar, o Pet Hour pergunta “A criança já dormiu?” sem bip. Sim encerra a rotina, silencia a música e registra uma estrela e 10 XP. Não mantém a música e reinicia o intervalo. Sem resposta, a música para após cinco minutos e a tela fecha sem pontuação. O resultado informa a soma dos intervalos concluídos.

Validar em aparelhos físicos, com fonte ampliada e TalkBack, e obter feedback de famílias. A pergunta da área dos pais é uma escolha simples de interação. Perfis, relatórios semanais, loja, sincronização e cobrança seguem como marcos futuros.

O timer usa CountDownTimer e Bundle, com deadline baseado em elapsedRealtime. Com a tela apagada ou em outro app, um alarme do sistema avisa o fim na hora. Um novo timer não cancela os que já estão abertos. Retomar a tela recriada é suportado. Continuidade após fechar a tarefa ou reiniciar o aparelho requer persistência e agendamento adicionais.

## Arte

`app/src/main/res/drawable-nodpi/pingo.png` foi criado com ImageGen integrada em 01/12/2026, com fundo transparente, seguindo a direção de Pingo verde-turquesa, barriga clara, chifres amarelos e asas laranja. A ilustração foi inspecionada antes da inclusão.

Descrição da arte — “Create a production app illustration asset, transparent background. A single friendly baby dragon named Pingo, turquoise-green body, pale mint belly, small dark teal spikes, two yellow horns, orange wing membranes. Full body seated, waving, smiling with eyes gently curved, rounded welcoming proportions. Soft paper-cut clay children's book style, premium clean silhouette, warm light, consistent with the reference illustration of Pingo. No text, no logo, no ground scene, no shadows outside the character, generous transparent margin. Centered square canvas. Use as the companion illustration in a gentle children's daily routine Android app.”
