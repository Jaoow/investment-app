# Motor de recomendação de aporte

O motor sugere como distribuir um aporte entre ativos com metas configuradas. Ele prioriza o desvio em relação à meta projetada, não o desconto em relação ao preço teto nem a variação diária. A sugestão é uma simulação, não uma consultoria financeira ou ordem de compra; custos e impostos não são incluídos.

## Dados e metas

São usados o valor do aporte, as posições consolidadas, as cotações, as metas por classe e ativo, a elegibilidade e os preços teto da carteira. A API também considera ativos com meta positiva que ainda não tenham posição. Todas as posições, inclusive as desabilitadas e sem meta, compõem o patrimônio e o valor da sua classe.

```text
meta ajustada da classe = meta original da classe / soma das metas das classes com ativos habilitados
meta ajustada do ativo na classe = meta original do ativo / soma das metas dos ativos habilitados da classe
meta ajustada do ativo no universo = meta ajustada da classe × meta ajustada do ativo na classe
valor atual do ativo = quantidade atual × cotação
valor atual da carteira = soma dos valores atuais de todas as posições
valor projetado = valor atual da carteira + aporte informado
valor alvo do ativo = valor projetado × meta ajustada do ativo no universo
gap projetado em dinheiro = máximo(0, valor alvo do ativo - valor atual do ativo)
gap projetado em p.p. = gap projetado em dinheiro / valor projetado × 100
limite da classe = máximo(0, valor projetado × meta ajustada da classe - valor atual da classe)
```

As metas originais **não são alteradas**. Cada classe com pelo menos um ativo habilitado com meta positiva participa proporcionalmente à sua meta original; dentro dela, as metas são ajustadas entre ativos habilitados com meta positiva. Ativos sem teto ou acima do teto continuam considerados habilitados para esse ajuste, mas não podem ser comprados. A conta estrangeira usa atualmente uma única classe de ações com meta de 100%.

O gap é medido **antes de distribuir o aporte**, supondo o aporte inteiro no valor projetado. Um ativo acima de sua meta ajustada atual ainda pode ter gap positivo quando o aporte aumenta a base. O gráfico da tela compara a carteira inteira com as metas originais, incluindo o saldo residual em caixa. Aplicar a sugestão pode aumentar o desvio em relação às metas globais.

As cotações devem estar disponíveis, na moeda do mercado e dentro da idade máxima configurada. Se faltar uma cotação válida para uma posição existente, a simulação retorna erro `503 MARKET_DATA_UNAVAILABLE` porque o patrimônio não pode ser calculado; a mensagem e `details.tickers` listam todos os tickers afetados, e nenhum preço é estimado. Um ativo sem posição e com cotação indisponível é excluído da compra, com motivo informado. A resposta informa provedor e horário da cotação de cada sugestão.

> Melhoria futura (não implementada): permitir valorizar ao custo médio uma posição sem cotação válida, com aviso explícito na resposta, em vez de bloquear a simulação.

## Filtros e ordenação

O motor só compra ativos com meta positiva, habilitados, com preço teto e cotação válida menor ou igual ao teto. Na primeira fase, também verifica se o gap individual e o limite compartilhado da classe permitem comprar pelo menos uma unidade. Na segunda fase, esses limites de meta podem ser ultrapassados, mas os demais filtros permanecem obrigatórios. Se não houver nenhuma meta efetiva positiva, a API sinaliza que a configuração é necessária; se nenhum ativo passar pelos filtros de compra, todo o aporte permanece em caixa.

Os candidatos são ordenados:

1. Pelo **maior gap projetado em dinheiro**. Como o denominador é o mesmo para toda a carteira, a ordem equivale à do gap projetado em pontos percentuais.
2. Em caso de gap exatamente igual, pelo maior desconto percentual em relação ao preço teto: `(teto - cotação) / teto`. O desempate usa o desconto completo, sem saturação em 30%.
3. Persistindo o empate, pelo ticker em ordem alfabética.

O teto continua sendo um filtro; seu desconto é apenas critério de desempate. A variação diária não interfere no ranking nem na distribuição. A tela enumera os ativos efetivamente sugeridos por ordem de prioridade e mostra o gap projetado em p.p.

## Distribuição e residual

Primeiro, o orçamento é dividido proporcionalmente à soma dos gaps de cada classe:

```text
parcela da classe = orçamento disponível × soma dos gaps da classe / soma dos gaps das classes ativas
parcela do candidato = orçamento atribuído à classe × gap do candidato / soma dos gaps da classe
```

Se a parcela de uma classe atingir seu limite compartilhado ou a soma dos gaps de seus ativos, ela é limitada e o excedente é redistribuído entre as demais classes. Dentro de cada classe, o orçamento é repartido proporcionalmente aos gaps individuais. O motor arredonda as quantidades para baixo, em unidades inteiras, e oferece o saldo restante aos candidatos, ainda respeitando os limites de rebalanceamento.

Em seguida, o saldo que sobrar é distribuído proporcionalmente às metas ajustadas dos candidatos que podem ser comprados. O valor que não couber nessas parcelas é oferecido aos candidatos por ordem de prioridade, sem ultrapassar o aporte. Nessa segunda fase, compras podem ultrapassar o gap do ativo e o limite da classe. A justificativa informa o valor destinado à redistribuição.

O saldo residual é o aporte menos o valor distribuído. Pode sobrar quando não há candidatos elegíveis ou quando não é possível comprar outra unidade inteira. Trata-se de uma regra simples, **não de um otimizador global**: outras combinações de cotas poderiam usar mais dinheiro ou produzir menor desvio. As compras da primeira fase não são revistas.

### Exemplo

Considere duas classes com meta original de 50% e R$ 500 em cada uma, um aporte de R$ 1.000 e a primeira classe desabilitada. A segunda classe tem um ativo habilitado cotado a R$ 10. Sua meta ajustada passa a 100%, e o patrimônio projetado, incluindo a classe desabilitada, é R$ 2.000. O gap projetado é R$ 1.500, permitindo sugerir 100 unidades. Na carteira global, a segunda classe passa de 50% para 75%, embora sua meta salva continue em 50%.

## API e compatibilidade

A tela usa `POST /v1/portfolio/{portfolioId}/recommendations/calculate`, com corpo `{"investmentAmount": 500}` e mínimo `0,01`. O endpoint exige autenticação e propriedade da carteira. Também existe `POST /v1/portfolio/{portfolioId}/suggestions`, que recebe `amount` e `currency`; a moeda deve corresponder à do mercado.

Ambas as respostas incluem `projectedGapPercentage`, em pontos percentuais do patrimônio projetado. O percentual atual usa o patrimônio total, enquanto o alvo usa a meta ajustada. Por compatibilidade com clientes existentes, os campos `score` e `recommendationLevel` ainda são retornados. Eles **não usam mais preço teto nem queda diária**: `score` é a razão entre o gap do candidato e o maior gap elegível, na escala de 0 a 1 em `suggestions` e de 0 a 100 em `recommendations/calculate`; `recommendationLevel` continua sendo derivado dessa escala. Esses campos legados não são usados para ordenar nem distribuir e não devem ser interpretados como avaliação financeira. A tela usa apenas a ordem e o gap.

O frontend separado possui um motor local para o modo de demonstração em desenvolvimento. Ele segue o mesmo critério de gap, desempate e distribuição, mas usa apenas os ativos disponíveis nas posições da carteira de exemplo e aritmética numérica do navegador; não consulta a API.

## Referências da implementação

- [Serviço de sugestão](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/SuggestionService.java)
- [Distribuição e arredondamento](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocator.java)
- [Endpoints e compatibilidade](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/SuggestionController.java)
- [Configuração padrão](../src/main/resources/application.properties)
- [Testes de integração](../src/test/java/dev/jaoow/investmentapp/SuggestionIntegrationTests.java) e [testes do distribuidor](../src/test/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocatorTests.java)
- No repositório separado do frontend: `src/features/contributions/recommendationEngine.ts`.
