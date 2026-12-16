# Motor de recomendação de aporte

O motor sugere como distribuir um aporte entre ativos com metas configuradas. Ele prioriza o desvio em relação à meta projetada, não o desconto em relação ao preço teto nem a variação diária. A sugestão é uma simulação, não uma consultoria financeira ou ordem de compra; custos e impostos não são incluídos.

## Dados e metas

São usados o valor do aporte, as posições consolidadas, as cotações, as metas por classe e ativo, a elegibilidade e os preços teto da carteira. A API também considera ativos com meta positiva que ainda não tenham posição.

```text
meta efetiva (%) = meta da classe (%) × meta do ativo na classe (%) / 100
valor atual do ativo = quantidade atual × cotação
valor atual da carteira = soma dos valores atuais de todas as posições
valor projetado da carteira = valor atual da carteira + aporte informado
valor alvo do ativo = valor projetado da carteira × meta efetiva / 100
gap projetado em dinheiro = máximo(0, valor alvo do ativo - valor atual do ativo)
gap projetado em p.p. = gap projetado em dinheiro / valor projetado da carteira × 100
limite da classe = máximo(0, valor projetado da carteira × meta da classe / 100 - valor atual da classe)
```

Uma classe com meta de 40% e um ativo com meta de 25% dentro dela geram meta efetiva de 10% da carteira. A conta estrangeira usa atualmente uma única classe de ações com meta de 100%.

O gap é medido **antes de distribuir o aporte**, supondo o aporte inteiro no valor projetado da carteira. Portanto, um ativo acima de sua meta na carteira atual ainda pode ter gap projetado positivo quando o aporte aumenta o patrimônio. O gap exibido não é o desvio final após as compras. Como a base inclui o aporte integral, o limite das classes pressupõe que o saldo residual permaneça em caixa; a comparação projetada da tela também inclui esse saldo na base.

As cotações necessárias devem estar disponíveis, na moeda do mercado e dentro da idade máxima configurada, que na configuração padrão é de 24 horas. Caso contrário, a API retorna erro. A resposta informa provedor e horário da cotação de cada sugestão.

## Filtros e ordenação

O motor considera ativos com meta efetiva positiva que estejam habilitados, tenham preço teto cadastrado e cotação menor ou igual ao teto, e cujo gap individual e limite da classe permitam comprar pelo menos uma unidade inteira. O limite é compartilhado por todos os ativos da classe e considera todas as suas posições, inclusive as sem meta individual ou inelegíveis. Uma classe que já esteja acima da meta projetada não recebe aportes. A API informa os motivos de exclusão quando aplicáveis. Se não houver nenhuma meta efetiva positiva, sinaliza que a configuração de metas é necessária. Se a categoria de uma posição não puder ser identificada, a API retorna erro em vez de ignorá-la.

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

Considere carteira de R$ 1.000, aporte de R$ 500 e dois candidatos elegíveis em classes distintas, cada um com 100% da meta da respectiva classe e cotação de R$ 10:

| Ativo | Meta efetiva | Valor atual | Alvo projetado | Gap |
| --- | ---: | ---: | ---: | ---: |
| A | 40% | R$ 350 | R$ 600 | R$ 250 |
| B | 20% | R$ 175 | R$ 300 | R$ 125 |

O valor projetado é R$ 1.500. A soma dos gaps dos dois candidatos é R$ 375: A receberia inicialmente 2/3 do aporte, mas fica limitado ao gap de R$ 250; B receberia 1/3, limitado ao gap de R$ 125. São sugeridas 25 unidades de A e 12 de B, totalizando R$ 370, com residual de R$ 130. Outros ativos e filtros podem alterar o resultado. O desconto de B não supera o maior gap de A, mesmo que seja maior.

## API e compatibilidade

A tela usa `POST /v1/portfolio/{portfolioId}/recommendations/calculate`, com corpo `{"investmentAmount": 500}` e mínimo `0,01`. O endpoint exige autenticação e propriedade da carteira. Também existe `POST /v1/portfolio/{portfolioId}/suggestions`, que recebe `amount` e `currency`; a moeda deve corresponder à do mercado.

Ambas as respostas incluem `projectedGapPercentage`, em pontos percentuais. Por compatibilidade com clientes existentes, os campos `score` e `recommendationLevel` ainda são retornados. Eles **não usam mais preço teto nem queda diária**: `score` é a razão entre o gap do candidato e o maior gap elegível, na escala de 0 a 1 em `suggestions` e de 0 a 100 em `recommendations/calculate`; `recommendationLevel` continua sendo derivado dessa escala. Esses campos legados não são usados para ordenar nem distribuir e não devem ser interpretados como avaliação financeira. A tela usa apenas a ordem e o gap.

O frontend separado possui um motor local para o modo de demonstração em desenvolvimento. Ele segue o mesmo critério de gap, desempate e distribuição, mas usa apenas os ativos disponíveis nas posições da carteira de exemplo e aritmética numérica do navegador; não consulta a API.

## Referências da implementação

- [Serviço de sugestão](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/SuggestionService.java)
- [Distribuição e arredondamento](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocator.java)
- [Endpoints e compatibilidade](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/SuggestionController.java)
- [Configuração padrão](../src/main/resources/application.properties)
- [Testes de integração](../src/test/java/dev/jaoow/investmentapp/SuggestionIntegrationTests.java) e [testes do distribuidor](../src/test/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocatorTests.java)
- No repositório separado do frontend: `src/features/contributions/recommendationEngine.ts`.
