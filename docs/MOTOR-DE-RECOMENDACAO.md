# Motor de recomendação de aporte

O motor sugere como distribuir um aporte entre ativos com metas configuradas. Ele prioriza o desvio em relação à meta projetada, não o desconto em relação ao preço teto nem a variação diária. A sugestão é uma simulação, não uma consultoria financeira ou ordem de compra; custos e impostos não são incluídos.

## Dados e metas

São usados o valor do aporte, as posições consolidadas, as cotações, as metas por classe e ativo, a elegibilidade e os preços teto da carteira. A API também considera ativos com meta positiva que ainda não tenham posição. Primeiro são selecionados os ativos com metas positivas, habilitados, com teto cadastrado e cotação menor ou igual ao teto. Apenas esses ativos e suas posições compõem o universo de cálculo.

```text
meta ajustada da classe = meta original da classe / soma das metas das classes com ativos elegíveis
meta ajustada do ativo na classe = meta original do ativo / soma das metas dos ativos elegíveis da classe
meta ajustada do ativo no universo = meta ajustada da classe × meta ajustada do ativo na classe
valor atual do ativo = quantidade atual × cotação
valor atual elegível = soma dos valores atuais dos ativos elegíveis
valor projetado elegível = valor atual elegível + aporte informado
valor alvo do ativo = valor projetado elegível × meta ajustada do ativo no universo
gap projetado em dinheiro = máximo(0, valor alvo do ativo - valor atual do ativo)
gap projetado em p.p. = gap projetado em dinheiro / valor projetado elegível × 100
limite da classe = máximo(0, valor projetado elegível × meta ajustada da classe - valor atual elegível da classe)
```

As metas originais **não são alteradas**. Cada classe com pelo menos um ativo elegível participa proporcionalmente à sua meta original; dentro dela, os ativos elegíveis participam proporcionalmente às suas metas originais. Uma classe sem ativos elegíveis e posições de ativos inelegíveis ou sem meta positiva ficam fora da base. A conta estrangeira usa atualmente uma única classe de ações com meta de 100%.

O gap é medido **antes de distribuir o aporte**, supondo o aporte inteiro no valor projetado elegível. Um ativo acima de sua meta ajustada atual ainda pode ter gap positivo quando o aporte aumenta a base. O gap exibido não é o desvio final após as compras. O gráfico da tela compara a carteira inteira com as metas originais, incluindo o saldo residual em caixa: suas porcentagens são diferentes das usadas na sugestão. Assim, aplicar a sugestão pode aumentar o desvio em relação às metas globais.

As cotações dos ativos com meta positiva, habilitados e com teto cadastrado devem estar disponíveis, na moeda do mercado e dentro da idade máxima configurada, que na configuração padrão é de 24 horas. Caso contrário, a API retorna erro. A resposta informa provedor e horário da cotação de cada sugestão.

## Filtros e ordenação

Depois de normalizar as metas, o motor verifica se o gap individual e o limite da classe permitem comprar pelo menos uma unidade inteira. O limite é compartilhado pelos ativos elegíveis da classe e considera apenas suas posições. Uma classe que já esteja acima da meta ajustada projetada não recebe aportes. A API informa os motivos de exclusão quando aplicáveis. Se não houver nenhuma meta efetiva positiva, sinaliza que a configuração de metas é necessária; se nenhum ativo passar pelos filtros de elegibilidade, nenhuma compra é sugerida e todo o aporte permanece em caixa.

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

Se a parcela de uma classe atingir seu limite compartilhado ou a soma dos gaps de seus ativos, ela é limitada e o orçamento excedente é redistribuído proporcionalmente entre as demais classes. Dentro de cada classe, o orçamento é repartido proporcionalmente aos gaps individuais. O motor arredonda as quantidades para baixo, em unidades inteiras. Depois, percorre os candidatos na ordem de prioridade e oferece o saldo restante, sem ultrapassar o gap individual ou o limite compartilhado da classe. O arredondamento pode fazer a distribuição final diferir das parcelas iniciais.

O saldo residual é o aporte menos o valor efetivamente distribuído. Ele pode existir por unidades inteiras, preço teto, elegibilidade, limites de meta ou pela distribuição. O algoritmo não garante gastar todo o aporte nem minimizar globalmente o desvio das metas. Um candidato sem unidades pode ser listado entre os excluídos quando o saldo final não compra uma unidade.

### Exemplo

Considere duas classes com meta original de 50% e R$ 500 em cada uma, um aporte de R$ 1.000 e apenas um ativo elegível na segunda classe, cotado a R$ 10. A classe inelegível sai da base; a meta ajustada da classe elegível passa a 100% e o valor projetado elegível é R$ 1.500. Seu gap é R$ 1.000, permitindo sugerir 100 unidades. Na carteira global, a segunda classe passa de 50% para 75%, embora sua meta salva continue em 50%.

## API e compatibilidade

A tela usa `POST /v1/portfolio/{portfolioId}/recommendations/calculate`, com corpo `{"investmentAmount": 500}` e mínimo `0,01`. O endpoint exige autenticação e propriedade da carteira. Também existe `POST /v1/portfolio/{portfolioId}/suggestions`, que recebe `amount` e `currency`; a moeda deve corresponder à do mercado.

Ambas as respostas incluem `projectedGapPercentage`, em pontos percentuais do universo elegível. Os percentuais atuais e alvo retornados por ativo também se referem a esse universo e às metas ajustadas. Por compatibilidade com clientes existentes, os campos `score` e `recommendationLevel` ainda são retornados. Eles **não usam mais preço teto nem queda diária**: `score` é a razão entre o gap do candidato e o maior gap elegível, na escala de 0 a 1 em `suggestions` e de 0 a 100 em `recommendations/calculate`; `recommendationLevel` continua sendo derivado dessa escala. Esses campos legados não são usados para ordenar nem distribuir e não devem ser interpretados como avaliação financeira. A tela usa apenas a ordem e o gap.

O frontend separado possui um motor local para o modo de demonstração em desenvolvimento. Ele segue o mesmo critério de gap, desempate e distribuição, mas usa apenas os ativos disponíveis nas posições da carteira de exemplo e aritmética numérica do navegador; não consulta a API.

## Referências da implementação

- [Serviço de sugestão](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/SuggestionService.java)
- [Distribuição e arredondamento](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocator.java)
- [Endpoints e compatibilidade](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/SuggestionController.java)
- [Configuração padrão](../src/main/resources/application.properties)
- [Testes de integração](../src/test/java/dev/jaoow/investmentapp/SuggestionIntegrationTests.java) e [testes do distribuidor](../src/test/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocatorTests.java)
- No repositório separado do frontend: `src/features/contributions/recommendationEngine.ts`.
