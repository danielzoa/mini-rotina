# Pet Hour | Acompanhamento e contato com a criança

Implementação local de 27/12/2026, base `39d2458`. Os dez cenários identificados na revisão receberam correções. O painel e a API foram publicados no Cloudflare. A versão Android desta rodada é 2.4-preview, código 8. [Prévia no GitHub](https://github.com/danielzoa/pet-hour/releases/tag/v2.4-preview) · [Alterações no PR 14](https://github.com/danielzoa/pet-hour/pull/14)

[Ver tela da criança](validacao-pais/recado-crianca.png) · [Ver painel dos pais](validacao-pais/recados-pais.png) · [Testar localmente](../parents/README.md)

## O que já funciona na cópia de teste

- **Pais** — Abrir **Falar com a criança** e escolher uma frase. O painel indica quando o celular recebe o recado. O pedido de ligação ou ajuda ganha destaque com o botão **Já vi, vou te ligar**. O segundo responsável vê que a resposta partiu de outro acesso. O painel distingue este navegador de outro, sem identificar nominalmente o autor.
- **Criança** — Abrir **Falar com a família** na tela inicial ou durante o timer. Escolher **Estou bem**, **Me liga**, **Preciso de ajuda** ou **Te amo**. O botão de contato aparece quando o Android consegue sincronizar com a nova API. A resposta pode partir da criança sem alarme anterior.
- **Ligações** — Na Área dos pais do Android vinculado, abrir **Telefone da família**. O cadastro é opcional, local e apagado ao desconectar. O atalho **Ligar** abre o discador. A pessoa confirma a ligação e pode haver custo de telefonia.
- **Acompanhamento** — O painel mostra contato do aparelho, bloqueio de avisos, agenda recebida, registro do aviso, início pelo lembrete e conclusão. Permite consultar o histórico dos últimos 30 dias e usa o fuso informado pelo celular. Atividades avulsas ficam separadas. A confirmação direta pela notificação atualiza a missão diária, sem conceder a estrela ou XP do timer.
- **Sem internet** — As conclusões entram na fila existente de até 100 eventos. Um recado sem confirmação de envio exige nova tentativa. A desconexão local é imediata e a revogação no servidor é tentada quando houver rede. O aparelho anterior pode continuar exibindo conteúdo já recebido até sincronizar.
- **Limites** — Os recados são frases prontas disponíveis por uma hora. A limpeza periódica é horária no servidor. Sem monitoramento de localização, câmera ou microfone. A tela de rotina funciona sem vínculo.

## Entrega e pendências para decisão

| Frente | Situação |
|---|---|
| Correções P1–P7 e A1–A3 | Implementadas e testadas localmente. A associação usa ID, revisão e dia da ocorrência. Antes da atualização do Android, confirmações antigas sem revisão aparecem separadas. |
| Recados nos dois sentidos | Testados no emulador e em navegador. Ao abrir, o painel atualiza os dados e consulta novamente a cada 20 segundos enquanto visível. O Android também tenta buscar respostas durante o contato por até dois minutos com tela aberta. A busca periódica fora dessa janela pode demorar 15 minutos ou mais. |
| Alertas com navegador fechado | Implementação com Firebase Cloud Messaging e opção de ativar avisos no painel. A entrega depende de rede, permissões e suporte do aparelho ou navegador. Manter a sincronização como recuperação. |
| Acesso dos responsáveis | Código de cinco minutos, uso único e vinculado ao aparelho Android atual. A tela de pareamento inicial conserva a barreira simples. Ainda falta revogar individualmente responsáveis. |
| Publicação | Banco atualizado e Worker publicado com limpeza horária. O Android conserva o pacote e a assinatura da prévia anterior. |

## Verificação local

- APK de prévia compilado e assinatura de teste verificada. O APK da pasta de entrega aponta para o HTTPS configurado no projeto. O painel publicado disponibiliza o pareamento e a comunicação familiar.
- 15 testes de progresso, 10 de horário, lint com 0 erros e 27 avisos. A suíte de 173 verificações em Android API 36 inclui as 151 originais. A integração foi executada com Worker local e dados fictícios.
- Miniflare, D1 local e Chromium validaram o painel, o login simulado, dois responsáveis, recados, vencimento, desconexão, troca de aparelho, fuso e reenvio de 100 registros. O agrupamento de escritas da fila foi validado pela suíte web.
- Na versão 2.4, foram aprovadas 165 verificações Android com uma família fictícia no serviço publicado. O teste confirmou a instalação sobre a 2.3, o código de acesso, o registro no Firebase e o recado com a tela apagada. No Edge, um recado disparou um aviso com a aba do painel fechada. No Chrome de teste, o cadastro e o aceite pelo Firebase funcionaram. A exibição ainda precisa ser confirmada nesse navegador.
- Pendentes a discagem em celular físico, TalkBack manual, economia de bateria real e recebimento em navegadores móveis. Nenhuma ligação real foi feita.

## Como continuar com Sol 6.2 médio

1. Validar avisos em dois celulares físicos e em navegadores compatíveis, com tela apagada, painel fechado, bloqueio de avisos e economia de bateria. Medir a latência. Recados não servem como canal de emergência.
2. Definir quem pode remover outro responsável e como recuperar acesso. Em uma etapa separada, implementar revogação individual e testar com contas antigas.
3. Verificar discagem, TalkBack e fonte ampliada nos dois aplicativos.

Referências técnicas consultadas na revisão inicial. [Agendamento do Android](https://developer.android.com/reference/android/app/job/JobInfo.Builder#setPeriodic(long)), [discador](https://developer.android.com/guide/components/intents-common#Phone), [agendamento do Worker](https://developers.cloudflare.com/workers/configuration/cron-triggers/), [mensagens no Android](https://firebase.google.com/docs/cloud-messaging/android-message-priority) e [mensagens na web](https://firebase.google.com/docs/cloud-messaging/web/receive-messages).

## Evidências e testes de regressão

Os cenários e linhas abaixo se referem à base anterior às correções. Os horários de exemplo foram controlados nos testes. Os arquivos Android ficam em `app/src/main/java/br/com/timerinfantil/`.

| ID | Como reproduzir e o que aconteceu | Resultado esperado e fonte |
|---|---|---|
| P1 | Criar alarme antes de parear. Fazer apenas `/join`, sem `/sync`. A tela diz “Vai avisar às 20:00”. | Aguardar confirmação do agendamento. `parents/worker.js:38–41,54–60,133–145` e `parents/app.html:137–138`. |
| P2 | Derrubar a rede do painel, avançar o relógio do navegador 45 min e repetir a atualização automática. Continua “Celular conectado agora”. | Identificar tela desatualizada, inclusive ao voltar do segundo plano. `parents/app.html:122,129–130,195`. |
| P3 | Concluir Leitura por iniciativa própria às 9h. O lembrete das 20h fica “Feito”. | Mostrar a conclusão avulsa em linha própria. `parents/app.html:133–139`. |
| P4 | Confirmar Leitura ao meio-dia. Mudar o mesmo alarme para Dormir às 21h30. A tela mostra “Dormir · Feito às 12:00”. | Preservar Leitura no histórico e manter Dormir pendente. `parents/app.html:135–139` e `parents/worker.js:159–162`. |
| P5 | Dois responsáveis abrem o alarme das 20h. Um muda para 21h. O outro pausa na tela antiga. O horário volta para 20h. | Pausar muda só o estado. Detectar edição concorrente. `parents/app.html:145,157` e `parents/worker.js:159–162`. |
| P6 | Editar e salvar um alarme pausado. Ele é reativado. Um alarme único de data passada também continua com o interruptor ligado. | Conservar a pausa e exibir “Encerrado” no alarme vencido, com ação explícita para reagendar. `parents/app.html:144–157`, `link/AlarmRules.java:14–23`. |
| P7 | Simular dois eventos de 35 dias no banco local. Sem nova sincronização da criança, ambos são devolvidos por `/state` na data antiga. Só somem após `/sync`. | Limitar a consulta e apagar automaticamente dados vencidos mesmo em famílias inativas. `parents/worker.js:141,152`, `parents/wrangler.toml` e texto em `parents/app.html:102`. |
| A1 | No emulador, exibir a notificação de Leitura, mudar para Dormir e sincronizar. O aviso antigo permanece. Tocar em “Terminei” nele registra Dormir no servidor. | Uma ação antiga nunca confirma a tarefa nova. `link/AlarmReceiver.java:42–48,65–71,128` e `link/SyncJob.java:104–109`. |
| A2 | Sem editar o alarme, tocar em “Terminei” na notificação de Leitura. A confirmação chega aos pais, mas Leitura continua ausente de `completedToday()` no Android. | Alinhar o progresso diário e o painel. A solução adotada foi registrar a conclusão sem conceder automaticamente os pontos do timer. `link/AlarmReceiver.java:42–48`, `rewards/ProgressStore.java:44–59`. |
| A3 | Desconectar no Android com aviso na tela. O aviso continua e o servidor ainda devolve um aparelho vinculado. No painel, gerar outro código exige a ação de trocar celular. | Remover avisos do vínculo antigo e propagar a desconexão. `link/SyncJob.java:70–75`, `link/AlarmReceiver.java:65–71`, `parents/app.html:132`. |

**Como interpretar os testes do Android** — A1 a A3 usaram uma instrumentação temporária que acionou o receptor do app e a ação real da notificação, com dados fictícios no Worker local. O erro A1 ocorre no celular antes do envio. P4 ocorre quando o painel interpreta uma confirmação que já estava no histórico. São duas correções diferentes.
