# Pet Hour · passagem para Terra e Sol

Revisão de 3 de dezembro de 2026. A referência para quem já instalou o app é a [prévia pública 2.1.2](https://github.com/danielzoa/mini-rotina/releases/tag/v2.1.2-preview). Começar o próximo trabalho pelo [PR 7](https://github.com/danielzoa/mini-rotina/pull/7), branch `codex/pet-hour-sono`. A nova música, os seis pets e o modo de sono estão nessa branch.

## Como a próxima prévia deve funcionar

- A escolha do pet fica no aparelho. Pingo tem poses de carinho, tristeza e soninho. Os demais têm retrato próprio e o sentimento indicado por texto. Ao tocar no pet, aparece carinho por dois segundos e depois retorna o sentimento escolhido. Selecionar tristeza preserva estrelas e XP. O sentimento escolhido sobrevive à recriação da tela inicial.
- Ao abrir Dormir, Pingo já aparece com sono. A música local acompanha a contagem em primeiro plano. Ao zerar, aparece “A criança já dormiu?”. **Sim** encerra em silêncio e soma uma estrela e 10 XP uma única vez. **Não** inicia outro intervalo da duração configurada e mantém a música. Após cinco minutos sem resposta desde o fim do intervalo, a tela fecha e a música para, sem pontos. O tempo exibido no resultado soma os intervalos concluídos.
- A prévia pública já permite ajustar duração e ordem das seis atividades, escolher o idioma e guardar o progresso local. O resumo semanal da arte promocional é conceitual.

## Três entregas, em ordem de integração

| Responsável | Entrega | Critério para fechar |
|---|---|---|
| **Terra 6.1 medium** | Validar a interface do PR em português e inglês, em tela pequena com fonte grande. Percorrer o seletor dos seis pets, cada sentimento, Dormir e os botões Sim/Não com TalkBack. Corrigir rótulos ou cortes em layouts e traduções. Anexar uma captura real da escolha e outra do Pingo com sono. | O nome e a seleção atual são anunciados, os botões ficam alcançáveis e a pergunta é anunciada uma vez. Registrar idioma, escala, aparelho e resultado. Fazer também uma abertura manual do Windows e uma rotina curta para complementar o build. |
| **Sol 6.1 medium** | Em paralelo, revisar `TimerActivity.java`, `ProgressStore.java` e a instrumentação. Ouvir a canção em aparelho físico, pausar, retomar, bloquear a tela, voltar após o prazo e testar interrupção por outro áudio. Simular falha de gravação na recompensa e repetir a confirmação. | Sem música ou bip após finalizar. “Não” mantém a reprodução. Depois do bloqueio, o prazo original continua valendo. “Sim” grava uma única recompensa, inclusive após nova tentativa e reabertura. Se a gravação falhar, a interface só confirma sucesso quando o saldo foi persistido. Subir para Sol high se reproduzir divergência de saldo ou de ciclo de vida. |
| **Terra 6.1 medium, após as duas verificações** | Preparar o APK candidato com código de versão acima de 5. Comparar o certificado com o da 2.1.2 pública. Num Android reserva, criar progresso fictício na 2.1.2, instalar o candidato por cima e repetir uma sessão de sono. Atualizar as notas com commit, SHA-256, resultado e imagens reais. | Pacote `br.com.timerinfantil`, assinatura compatível, build sem depuração, rotina, idioma, estrelas e XP preservados. Rodar CI sobre o commit final. Só apresentar a nova versão como distribuída depois de verificar o APK publicado. |

Terra pode trabalhar nas telas enquanto Sol verifica áudio e persistência. Se ambos precisarem mudar a mesma tela de timer, Sol entrega primeiro a lógica em Java e Terra confere a experiência no resultado integrado. Reservar a execução da suíte automática para uma instância de teste: ela limpa preferências. Fazer a atualização com dados existentes em instalação separada.

## Reproduzir a verificação técnica

Em 03/12, o emulador padrão da máquina (Android API 36, instância dedicada) passou nas 65 verificações. As 15 verificações Java de progressão passaram. O lint terminou com 0 erros e 22 avisos. O Windows compilou em Release com 0 erros e 0 avisos. O APK Android local não solicita permissões e não é depurável.

O `apksigner verify --print-certs` confirmou a mesma impressão SHA-256 do certificado no APK público 2.1.2 e no APK local testado: `4bdbf78567701a1e4aaa33855ab1df0ae7ac5ee72442312796fce99d80345f99`. Repetir a comparação no binário final, que terá outro código de versão.

No emulador, instalamos a 2.1.2 pública sobre dados fictícios e depois o APK local com `adb install -r`. Antes e depois, a tela mostrou 11 estrelas, 110 XP, nível 3 e a mesma sequência de leitura, escovação e escola. O nível ficou abaixo da dobra na nova tela e foi conferido após rolar. Essa verificação usou o código de versão 5 em ambos os APKs.

Na raiz do projeto, com o SDK e um emulador dedicado já iniciado, selecionar o serial listado por `adb devices` antes da instalação.

```powershell
$env:ANDROID_SERIAL = 'emulator-5580' # substituir pelo serial da instância de teste
.\gradlew.bat :app:assemblePreview :app:assembleDebugAndroidTest :app:lintDebug
adb install -r app/build/outputs/apk/preview/app-preview.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
python tests/run_android_smoke.py
dotnet build windows/TimerInfantilWindows/TimerInfantilWindows.csproj -c Release
```

O lint desta revisão encontrou avisos de orientação fixa, recursos sem uso e busca de recurso por nome, entre outros. A inspeção do manifesto encontrou backup desativado e a área dos pais interna. O desafio aritmético serve para orientar a navegação familiar. Uma revisão de segurança completa e a avaliação de qualquer futura coleta de dados têm escopo próprio.

## Depois da prévia

Para a apresentação a investidores, Terra pode montar a demonstração e os slides com capturas validadas, informar qual APK foi demonstrado e testar os links do site quando houver publicação. O próximo marco de produto é observar famílias configurando a rotina e registrar dificuldades e retorno ao uso. Métricas comerciais dependem desse piloto.

O roteiro de evolução inclui poses adicionais para os outros pets, estágios visuais, rotinas personalizadas além das seis atuais e perfis locais. Relatórios semanais exigem histórico por dia. Conta Google, sincronização e cobrança dependem de decisões de produto posteriores. Ao concluir a entrega, enviar ao Dot o link da versão e o resultado dos testes físicos.
