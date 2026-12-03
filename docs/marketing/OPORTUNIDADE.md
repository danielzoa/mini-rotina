# Pet Hour — oportunidade e próximos marcos

**Da escovação ao soninho, um pequeno passo de cada vez.**

O Pet Hour ajuda a criança a acompanhar o dia com atividades ilustradas, tempo visível e um companheiro que reage ao toque. A família pode ajustar a ordem e a duração das atividades para encaixá-las na própria rotina.

Criado por Daniel Dornelles Avramidis, desenvolvedor independente brasileiro. Atualizado em 03/12/2026.

## A proposta

Escovar os dentes, preparar-se para a escola, ler e brincar fazem parte do dia. O Pet Hour propõe transformar essas atividades em passos visuais claros, com temporizadores e incentivo gentil. A evolução do Pingo dá uma identidade própria à experiência.

De manhã, a criança vê o que vem agora e acompanha o tempo pelo círculo na tela. O responsável já pode colocar a escovação antes da mochila e ajustar os minutos de cada atividade. Na brincadeira livre, a criança recebe uma mensagem carinhosa ao terminar.

Na prévia 2.2 em validação, o dia também pode terminar com o Pingo em pose de soninho. Uma canção acompanha o tempo na tela, e o responsável confirma se a criança já dormiu. Na tela inicial, a criança pode escolher um de seis companheiros e tocar nele para dar carinho.

[Experimentar a prévia pública para Android](https://github.com/danielzoa/mini-rotina/releases/tag/v2.1.2-preview) · [Conversar sobre um piloto com famílias](https://github.com/danielzoa/mini-rotina/issues/new)

## Evidência disponível

- Código de versões nativas para Android e Windows publicado no repositório.
- Prévia Android 2.1.2 com idiomas, rotinas locais editáveis, Pingo ilustrado, timer circular e ajustes de acessibilidade.
- Compilação, lint e testes da prévia pública registrados na [execução da integração contínua](https://github.com/danielzoa/mini-rotina/actions/runs/46946728358).
- A próxima experiência em teste permite escolher um companheiro e ouvir uma canção de ninar enquanto o responsável acompanha a hora de dormir. [Desenvolvimento da próxima prévia](https://github.com/danielzoa/mini-rotina/pull/7)

Esses resultados documentam o estágio técnico. Os próximos testes precisam medir utilidade, recorrência e disposição a pagar. Ainda não há métricas verificadas de clientes, receita ou retenção apresentadas neste projeto.

## Marcos para a próxima fase

1. **Confiabilidade da prévia.** Validar idiomas, timer, pausa, retomada, recompensas e preservação de dados. Entregar um APK vinculado a um commit testado.
2. **Valor para a família.** Observar se um responsável consegue ajustar a ordem e a duração das atividades e se a criança encontra a próxima tarefa sem ajuda.
3. **Identidade e acessibilidade.** Avaliar se os cartões, o Pingo e o timer circular continuam fáceis de entender com fonte ampliada, navegação por toque e leitor de tela.
4. **Validação com famílias.** Definir um piloto consentido e medir conclusão da configuração, retorno ao uso, dificuldades e feedback dos responsáveis. Estabelecer metas depois de obter uma linha de base.
5. **Modelo comercial.** Testar o interesse por recursos opcionais para adultos. Comparar compra única e assinatura conforme o valor contínuo que o produto conseguir entregar.

## Hipótese de negócio

A proposta inicial é manter uma experiência básica útil e avaliar recursos pagos para responsáveis, como múltiplas rotinas, perfis e personalização. Preços, sincronização e assinatura dependem de validação de produto e custo de operação.

O foco inicial é a rotina familiar no Android. Escolas e profissionais da educação são potenciais parceiros de descoberta e testes, sujeitos a conversas futuras. Estimativas de mercado e projeções financeiras serão construídas com premissas documentadas quando houver dados suficientes.

## Como participar

Buscamos parceiros que contribuam com testes de produto, design infantil, acessibilidade e desenvolvimento Android. Conversas com investidores podem ajudar a definir o escopo e os recursos da próxima fase. Valor de captação, valuation e condições permanecem para discussão com o criador.

Para conversar, [abra uma issue no repositório](https://github.com/danielzoa/mini-rotina/issues) informando sua área de interesse e contribuição proposta. O projeto é liderado por [Daniel Dornelles Avramidis](https://github.com/danielzoa).

## Identidade e materiais

![Propaganda conceitual do Pet Hour](images/mini-rotina-propaganda-referencias.png)

A propaganda foi criada com ImageGen a partir de referências fornecidas pelo criador. Mostra conceitos para a próxima evolução visual. A [direção visual](DIRECAO-VISUAL.md) descreve como conectá-los à implementação.
