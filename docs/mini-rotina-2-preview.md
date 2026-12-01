# Mini Rotina 2.0 — prévia de aventuras

Base: redesenho Android anterior. Windows inalterado.
- XP: 10 por estrela; nível a cada 5 estrelas. Mantém saldo anterior.
- Pingo (mascote provisório em emoji), três estágios e cinco conquistas cumulativas.
- Exploração diária opcional de três atividades distintas. Sem punição ou perda de progresso.
- Término do timer não comprova a execução física da tarefa. Brincadeira livre não ganha XP.
- Sem login, compras, servidor ou dependências novas.
- Timer guarda estado na recriação da Activity; não é serviço de alarme em segundo plano.

## Teste das regras (JDK)
```sh
mkdir -p /tmp/mini-rotina-tests
javac -d /tmp/mini-rotina-tests app/src/main/java/br/com/timerinfantil/rewards/ProgressRules.java tests/ProgressRulesTest.java
java -cp /tmp/mini-rotina-tests ProgressRulesTest
```
## Checklist de aparelho (pendente)
- Instalar com mesma assinatura e verificar saldo antigo.
- Completar rotina: +1 estrela, +10 XP; repetir mesma rotina não duplica missão.
- Pausar, sair antes do fim, brincar livremente: sem prêmio antecipado.
- Recriar Activity durante timer pausado, ativo e concluído; checar tempo e recompensa.
- Virar dia: missão reinicia; XP e medalhas permanecem.
- Validar acessibilidade, tamanho de fonte, TalkBack e alarmes suaves.

## Próximos passos
Painel dos responsáveis, rotinas editáveis, mascote ilustrado, acessórios, modo sensorial, sincronização e plano pago exclusivo dos adultos.
