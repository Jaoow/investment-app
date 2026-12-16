# Motor de recomendação de aporte

O motor **não recomenda ativos nem tenta prever retorno**. No momento do aporte, ele propõe onde colocar o dinheiro para aproximar a carteira das metas de alocação definidas pelo usuário. O critério principal é o **gap projetado em relação à meta**. O preço teto é um **filtro**: sem teto ou com cotação acima dele, o ativo não é comprado. A variação diária não entra no cálculo. O desconto até o teto só desempata gaps da mesma faixa de tolerância e nunca altera os valores distribuídos.

> A sugestão é uma **simulação**, não uma consultoria financeira nem uma ordem de compra. Custos, taxas e impostos não estão incluídos.

## Dados e metas

O motor usa:

- o valor do aporte;
- as posições consolidadas;
- as cotações;
- as metas por classe e por ativo;
- a habilitação de cada ativo para aportes;
- os preços teto da carteira.

A API também considera ativos com meta positiva que ainda não têm posição. Todas as posições compõem o patrimônio e o valor da sua classe, inclusive as desabilitadas e as sem meta.

```text
meta ajustada da classe = meta original da classe / soma das metas das classes com ativos habilitados
meta ajustada do ativo na classe = meta original do ativo / soma das metas dos ativos habilitados da classe
meta ajustada do ativo no universo = meta ajustada da classe × meta ajustada do ativo na classe
valor atual do ativo = quantidade atual × cotação
valor atual da carteira = soma dos valores atuais de todas as posições
valor projetado (P) = valor atual da carteira + aporte informado
valor alvo do ativo = P × meta ajustada do ativo no universo
gap do ativo (R$) = máximo(0, valor alvo do ativo - valor atual do ativo)
gap do ativo (p.p.) = gap do ativo (R$) / P × 100
limite da classe (R$) = máximo(0, P × meta ajustada da classe - valor atual da classe)
```

As metas originais **não são alteradas**. Uma classe participa quando tem pelo menos um ativo habilitado com meta positiva; dentro dela, as metas são reponderadas entre os ativos habilitados com meta positiva. Ativos sem teto ou acima do teto continuam contando como habilitados nessa reponderação, mas não podem ser comprados (veja o exemplo de borda). A conta estrangeira usa hoje uma única classe de ações com meta de 100%.

O gap é medido **antes da distribuição**, com o aporte inteiro somado à base. Por isso, um ativo acima da sua meta atual pode ter gap positivo quando o aporte aumenta a base.

### Cotações

As cotações precisam estar disponíveis, na moeda do mercado e dentro da idade máxima configurada.

- **Posição existente sem cotação válida.** A simulação retorna `503 MARKET_DATA_UNAVAILABLE`, porque o patrimônio não pode ser calculado. A mensagem e o campo `details.tickers` listam **todos** os tickers afetados. Nenhum preço é estimado.
- **Ativo sem posição e sem cotação válida.** Ele é excluído da compra, com o motivo informado.
- **Moeda diferente da do mercado.** Em `suggestions`, a requisição é rejeitada com `400`.

> **Melhoria futura (não implementada):** permitir valorizar ao custo médio uma posição sem cotação válida, com aviso explícito na resposta, em vez de bloquear a simulação.

## Distribuição em seis etapas

Cada etapa respeita **sempre** quatro limites:

- quantidades inteiras;
- total distribuído menor ou igual ao aporte;
- nenhum ativo acima do seu gap;
- nenhuma classe acima do seu limite.

**Não existe fase que ultrapasse metas.** O que não puder ser alocado dentro desses limites fica em caixa como saldo residual.

### 1. Filtros

Um ativo só é candidato se cumprir todas as condições abaixo:

- meta positiva, na classe e no ativo;
- habilitado para aportes;
- preço teto cadastrado;
- cotação válida e menor ou igual ao teto.

Ativos que não passam recebem um motivo de exclusão. Também é excluído, com o motivo "meta do ativo ou limite da classe já atingido", o candidato cujo gap ou limite de classe não comporta uma unidade inteira.

Se não houver nenhuma meta efetiva positiva, a API sinaliza que a configuração é necessária.

### 2. Ordenação

Os candidatos são ordenados por três critérios, nesta ordem:

1. **Faixa de gap**, da maior para a menor. A faixa é `floor(gap em p.p. / tolerância)`, com tolerância configurada em `investize.recommendations.gap-tie-tolerance-pp` (padrão `0.10` p.p.). Com `0`, a ordem usa o gap exato.
2. **Desconto até o teto**, do maior para o menor, dentro da mesma faixa: `(teto - cotação) / teto`, completo e sem saturação.
3. **Ticker**, em ordem alfabética.

As faixas são fixas, e não uma comparação por diferença, para manter o comparador transitivo.

**Efeito de borda:** gaps muito próximos podem cair em faixas diferentes. Por exemplo, com tolerância de 0,10 p.p., 0,19 p.p. fica na faixa 1 e 0,21 p.p. na faixa 2, mesmo estando a 0,02 p.p. de distância. Nesse caso vence o gap maior, qualquer que seja o desconto.

A ordem define apenas a sequência de exibição e o desempate. **Os valores dependem do gap exato, não da faixa.**

### 3. Divisão por classe e por ativo

O aporte é dividido entre as classes proporcionalmente à soma dos gaps dos seus candidatos:

```text
parcela da classe = aporte disponível × gaps da classe / gaps das classes ativas
```

Se a parcela de uma classe passar do menor valor entre o seu limite e a soma dos gaps dos seus candidatos, ela é fixada nesse valor. O excedente volta a ser repartido entre as demais classes, e isso se repete até nenhuma classe exceder o seu teto.

Dentro da classe, a parcela é repartida proporcionalmente ao gap exato de cada candidato:

```text
parcela do ativo = parcela da classe × gap do ativo / gaps da classe
```

Limites desta etapa: o gap do ativo, o limite da classe e o aporte.

### 4. Arredondamento

Cada parcela vira um número **inteiro de unidades**, arredondado para baixo: `floor(min(parcela, gap restante, limite restante da classe, caixa) / cotação)`.

O valor comprado nesta etapa aparece em `rebalancingValue` (`suggestions`) ou `rebalancingAmount` (`recommendations/calculate`).

### 5. Redistribuição

O saldo que sobrou do arredondamento é oferecido **uma unidade por vez**. Cada unidade vai ao candidato com o **maior gap restante exato** que ainda comporte uma unidade inteira dentro do seu gap, do limite restante da classe e do caixa. Em empate exato, vale a ordem da etapa 2.

Assim, o excedente de classes que atingiram o limite pode ir para candidatos de outras classes que ainda têm espaço. Entre ativos da mesma classe e com o mesmo preço, um gap maior nunca recebe menos que um gap menor.

O valor desta etapa aparece em `redistributedValue` ou `redistributedAmount`, e a justificativa do ativo informa "Redistribuição do saldo: X, sem ultrapassar o gap".

### 6. Saldo residual

`saldo residual = aporte - total distribuído`, sempre maior ou igual a zero. A resposta informa o motivo em `remainingReasonCode` e `remainingReason`:

| Código | Quando ocorre |
| --- | --- |
| `ABOVE_CEILING` | Nenhum candidato restou porque os ativos com meta estão acima do teto ou sem cotação válida. |
| `NO_ELIGIBLE_ASSETS` | Nenhum candidato restou por outros motivos: desabilitado ou sem teto. |
| `NO_GAP_AVAILABLE` | Há candidatos, mas os gaps ou os limites de classe se esgotaram ou não comportam uma unidade. |
| `INSUFFICIENT_FOR_UNIT` | Algum candidato ainda tem gap e limite de classe para uma unidade, mas o caixa restante é menor que a cotação. |

Trata-se de uma regra simples e determinística, **não de um otimizador global**: outras combinações de cotas poderiam usar mais dinheiro ou produzir um desvio menor. As compras da etapa 4 não são revistas.

## Exemplos

### Três ativos

Considere:

- uma classe Ações com meta de 100%;
- uma posição antiga sem meta, `OLD`, de R$ 1.000, na mesma classe;
- um aporte de R$ 1.010, o que dá P = R$ 2.010 e um limite da classe de R$ 1.010.

| Ativo | Meta na classe | Cotação | Teto | Gap (R$) | Gap (p.p.) |
| --- | --- | --- | --- | --- | --- |
| AAA | 50% | 30 | 40 | 1.005 | 50 |
| BBB | 30% | 70 | 80 | 603 | 30 |
| CCC | 20% | 45 | 60 | 402 | 20 |

As etapas ficam assim:

1. **Filtros:** os três passam. `OLD` não tem meta, mas conta no patrimônio e na classe.
2. **Ordenação:** AAA, BBB, CCC, pelas faixas de gap.
3. **Divisão:** a soma dos gaps (2.010) passa do limite da classe (1.010), então a classe recebe R$ 1.010. As parcelas são AAA 505, BBB 303 e CCC 202.
4. **Arredondamento:**
   - AAA: 16 unidades (R$ 480);
   - BBB: 4 unidades (R$ 280);
   - CCC: 4 unidades (R$ 180).

   Restam R$ 70.
5. **Redistribuição:** AAA tem o maior gap restante (525) e recebe uma unidade; sobram R$ 40. AAA recebe mais uma; sobram R$ 10. BBB e CCC não cabem mais no caixa.
6. **Residual:** R$ 10, com `INSUFFICIENT_FOR_UNIT`.

**Resultado:** AAA 18 unidades (R$ 480 de rebalanceamento e R$ 60 de redistribuição), BBB 4 e CCC 4.

### Borda: classe desabilitada e ativo acima do teto

Considere duas classes com meta original de 50%, R$ 500 em cada uma e um aporte de R$ 1.000.

- **Primeira classe desabilitada.** Ela sai da reponderação, e a segunda passa a ter meta ajustada de 100%. Com P = R$ 2.000, o gap do único ativo habilitado da segunda classe, cotado a R$ 10, é R$ 1.500. Ele recebe 100 unidades (R$ 1.000) e o residual é zero. Na carteira global, a segunda classe passa de 50% para 75%, embora a meta salva continue em 50%.
- **Primeira classe habilitada, mas com o seu único ativo acima do teto.** A classe continua na reponderação, então a segunda classe mantém a meta de 50%: o seu limite é R$ 2.000 × 50% − R$ 500 = R$ 500. O ativo da segunda classe recebe R$ 500, e os outros R$ 500 ficam em caixa (`NO_GAP_AVAILABLE`), em vez de ultrapassarem a meta da segunda classe.

## Desvio antes e depois na tela

O frontend mostra "Desvio das metas: X → Y p.p." com a mesma definição do gráfico de comparação: metade da soma das diferenças absolutas entre a participação de cada classe e a sua meta **original**. O saldo residual entra no total projetado.

- Se Y for maior que X, a tela mostra um aviso.
- Com metas parciais (soma diferente de 100%) ou ausentes, a tela mostra esse estado em vez de um número.

## API e compatibilidade

### Endpoints

- `POST /v1/portfolio/{portfolioId}/recommendations/calculate`: usado pela tela. O corpo é `{"investmentAmount": 500}`, com mínimo `0,01`.
- `POST /v1/portfolio/{portfolioId}/suggestions`: recebe `amount` e `currency`. A moeda deve ser a do mercado; caso contrário, retorna `400`.

Ambos exigem autenticação e que a carteira pertença ao usuário.

### Campos da resposta

- `projectedGapPercentage`: gap projetado em p.p. do patrimônio projetado.
- Valor por etapa: `rebalancingValue` e `redistributedValue` em `suggestions`; `rebalancingAmount` e `redistributedAmount` em `recommendations/calculate`.
- `remainingReasonCode` e `remainingReason`: motivo do saldo residual.

### Campos legados

`score` e `recommendationLevel` estão **depreciados** e são sempre `null`. As chaves continuam no JSON para não quebrar clientes antigos.

Esses campos davam nota máxima ao primeiro colocado mesmo com gap irrisório, o que induzia leitura de avaliação financeira. A tela usa apenas a ordem e o gap em p.p.

### Motor local do frontend

O frontend separado tem um motor local usado apenas no modo de demonstração em desenvolvimento (`src/features/contributions/recommendationEngine.ts`). Ele segue as mesmas seis etapas, a mesma tolerância padrão (0,10 p.p.), os mesmos motivos de exclusão e os mesmos códigos de residual. Usa aritmética de ponto fixo com BigInt (18 casas) e só converte para número no resultado.

Diferenças remanescentes:

- Não verifica a idade nem a moeda da cotação. Os dados vêm da carteira de exemplo.
- A posição com cotação inválida gera um erro local ("Cotação inválida para ..."), não `503`.
- Não sinaliza `configurationRequired`.
- A tolerância é um parâmetro da função, não lido da configuração da API.
- As divisões intermediárias da API usam escalas fixas do `BigDecimal` (8 a 16 casas), e o motor local usa 18 casas. Diferenças só aparecem em casos-limite de arredondamento abaixo de 10⁻⁸.

## Referências da implementação

- [Serviço de sugestão](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/SuggestionService.java)
- [Distribuição e arredondamento](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocator.java)
- [Ordenação com faixas de tolerância](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationOrder.java)
- [Endpoints](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/SuggestionController.java)
- [Configuração padrão](../src/main/resources/application.properties)
- [Testes de integração](../src/test/java/dev/jaoow/investmentapp/SuggestionIntegrationTests.java) e [testes do distribuidor](../src/test/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocatorTests.java)
