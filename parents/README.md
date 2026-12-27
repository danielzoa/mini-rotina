# Pet Hour Parents

App web dos responsáveis, em https://pet-hour-parents.danielzoa3.workers.dev. O responsável cria alarmes; o Pet Hour Android (2.3 em diante) recebe, agenda no aparelho e avisa a criança. As tarefas confirmadas voltam para a tela dos pais.

- `worker.js`: API e entrega da página (Cloudflare Worker). `app.html`: a tela. `schema.sql`: banco D1.
- `login.js`: o responsável entra com Google ou com email e senha (Firebase Auth, projeto `pet-hour`). A criança não tem login. Cada celular guarda um token; o servidor guarda só o hash. Códigos valem 30 minutos e uma vez.
- O servidor guarda email dos responsáveis, apelido, alarmes e eventos de tarefa por 30 dias. "Apagar a família" remove tudo.
- Alarme novo chega ao abrir o Pet Hour ou na busca periódica do Android (a cada 15 minutos ou mais, conforme a economia de bateria). Depois de recebido, toca na hora mesmo sem internet.

Testar: `npm i miniflare@4 && node parents/test.mjs`. Publicar, dentro de `parents/`: primeiro as tabelas, `npx wrangler d1 execute pet-hour-parents --remote --file schema.sql`, depois `npx wrangler deploy`.
