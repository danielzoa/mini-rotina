# Pet Hour Parents

App web dos responsáveis, em https://pet-hour-parents.danielzoa3.workers.dev. O responsável cria alarmes; o Pet Hour Android (2.3 em diante) recebe, agenda no aparelho e avisa a criança. As tarefas confirmadas voltam para a tela dos pais.

- `worker.js`: API e entrega da página (Cloudflare Worker). `app.html`: a tela. `schema.sql`: banco D1.
- `login.js`: o responsável entra com Google ou com email e senha (Firebase Auth, projeto `pet-hour`). A criança não tem login. Cada celular guarda um token; o servidor guarda só o hash. Códigos valem 30 minutos e uma vez.
- A confirmação do agendamento vem do próprio Android. Com uma versão antiga, o painel mantém o status pendente e separa as confirmações sem versão no histórico. Um aviso publicado no sistema não comprova que a criança leu ou realizou a tarefa.
- Os responsáveis podem enviar frases prontas. A criança pode pedir ajuda ou ligação, responder e enviar carinho na tela inicial e no timer. O número opcional fica no Android até a desconexão. Ligar abre o discador.
- O painel consulta o servidor a cada 20 segundos enquanto visível. O Android sincroniza ao abrir, em ações da família e periodicamente. Durante o contato, tenta buscar a resposta a cada 20 segundos por até dois minutos com a tela aberta. O sistema pode adiar tarefas. Os avisos do Firebase complementam essa sincronização. No painel, o responsável pode ativar avisos em cada navegador compatível. A entrega depende do sistema, da rede e das permissões.
- O servidor mantém os dados de vínculo e os alarmes enquanto a família existir. Atividades ficam disponíveis por 30 dias, recados por uma hora. A limpeza agendada é horária. Trocar o celular elimina os recados do aparelho anterior. Apagar a família inclui as novas tabelas.

## Testes locais

Use Node com Miniflare 4, Playwright e Chromium. Execute na raiz do repositório. Para não instalar dependências no projeto, defina `DEPS` como o caminho absoluto de uma pasta de testes com os dois pacotes instalados. A suíte usa logins simulados e dados fictícios.

```powershell
node parents/test.mjs
```

Para testar o Android com o Worker local, inicie `node parents/test.mjs --serve` em outro terminal. Use um emulador dedicado. A suíte apaga as preferências do aparelho de testes.

1. Crie uma cópia de teste da pasta Android. Somente nela, aponte `PARENTS_URL` em `app/build.gradle` para `http://127.0.0.1:8799`. Permita HTTP local nessa cópia com `android:usesCleartextTraffic="true"` na tag `application` do manifesto.
2. Execute `adb reverse tcp:8799 tcp:8799`, compile essa cópia com `.\gradlew.bat :app:assemblePreview :app:assembleDebugAndroidTest` e confira a URL em `BuildConfig.java` gerado para preview.
3. Instale os dois APKs dessa cópia no emulador. Rode `python tests/run_android_smoke.py --parents`. Sem a substituição acima essa opção usa o serviço publicado. A parte que envia recados de teste só é executada no endereço local.
4. Encerre o servidor com Ctrl+C e desfaça o redirecionamento com `adb reverse --remove tcp:8799`. Nunca distribua a cópia que permite HTTP.

## Publicação e manutenção

O painel usa o Worker pet-hour-parents. Para futuras atualizações, aplique primeiro o esquema adicional ao D1. A agenda de limpeza é horária. A configuração do Firebase requer os registros públicos de cliente e uma conta de serviço dedicada ao envio, mantida em `FCM_CREDENTIALS` no Cloudflare. Opcionalmente, configure a chave pública web em `FCM_WEB_VAPID`. A API de mensagens continua disponível sem essa configuração.

O Android vinculado pede um código da tela **Família > Abrir a Área dos pais no Android**. O código vale cinco minutos, funciona uma vez e só no aparelho atual. O app desvinculado conserva a barreira simples para iniciar o pareamento. Só quem criou a família remove outro responsável ou apaga a família, em **Família > Responsáveis**. A remoção derruba os acessos da pessoa e os convites pendentes.

O teste opcional `python tests/run_android_smoke.py --production-push` usa família fictícia no Worker publicado e um emulador dedicado com Google Play Serviços. Ele valida o código e o recebimento com a tela apagada.
