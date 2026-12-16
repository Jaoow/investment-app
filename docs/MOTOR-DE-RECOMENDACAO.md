# Motor de recomendação de aporte

Este documento descreve o cálculo implementado na API para sugerir a distribuição de um novo aporte. A sugestão é uma simulação baseada em regras, metas e cotações: não é consultoria financeira nem uma ordem de compra. Custos e impostos não são considerados.

## Dados utilizados

- Valor do aporte e mercado da carteira, com sua moeda.
- Posições consolidadas a partir das movimentações e cotações dos ativos.
- Metas das classes e dos ativos, preços teto e configuração de elegibilidade para aportes.
- Variação diária da cotação, quando fornecida, para a pontuação.

A API considera para a sugestão ativos com **meta efetiva positiva**, mesmo que ainda não haja uma posição no ativo. A meta efetiva é a meta do ativo dentro da classe multiplicada pela meta da classe:

```text
meta efetiva (%) = meta da classe (%) × meta do ativo na classe (%) / 100
```

Por exemplo, uma classe com meta de 40% e um ativo com meta de 25% dentro dela produzem uma meta efetiva de 10% da carteira. Em carteiras vinculadas a mercados estrangeiros, a implementação atual trata os ativos como uma única classe de ações com meta de 100%.

O valor atual da carteira é a soma da quantidade de cada posição multiplicada pela respectiva cotação. Isso inclui posições que não são candidatas ao aporte. Para calcular a capacidade de compra, o motor usa o valor projetado **antes de distribuir o aporte**:

```text
valor projetado = valor atual da carteira + aporte informado
```

As cotações necessárias devem estar disponíveis, na moeda correta e dentro da idade máxima configurada; a configuração padrão da aplicação é de 24 horas. Se faltar uma cotação necessária, ela estiver desatualizada ou houver erro no provedor, a API retorna erro em vez de calcular com valores inventados. A resposta inclui o provedor e o horário da cotação de cada sugestão.

## 1. Seleção de candidatos

Para cada ativo com meta efetiva positiva, o motor verifica se:

1. Está habilitado para receber aportes.
2. Possui preço teto cadastrado e sua cotação não ultrapassa esse teto. Cotação igual ao teto é aceita.
3. Há espaço até a meta projetada para comprar pelo menos uma unidade inteira.
4. Sua pontuação é maior que zero.

O espaço até a meta é calculado em valor monetário:

```text
valor atual do ativo = quantidade atual × cotação
valor alvo do ativo = valor projetado × meta efetiva / 100
espaço até a meta = máximo(0, valor alvo do ativo - valor atual do ativo)
```

Os motivos de exclusão são retornados quando aplicáveis. Ativos sem meta efetiva positiva não entram na lista de candidatos. Se não existir nenhuma meta efetiva positiva, a resposta sinaliza que a configuração de metas é necessária.

## 2. Pontuação

Cada sinal abaixo é limitado ao intervalo de 0 a 1. Os pesos são configuráveis no servidor; a tabela apresenta os valores padrão.

| Sinal | Cálculo | Peso padrão |
| --- | --- | ---: |
| Distância do preço teto | `(preço teto - cotação) / preço teto × 100 / 30` | 50% |
| Distância da alocação | `máximo(0, meta efetiva - alocação atual) / 20` | 30% |
| Queda diária | `máximo(0, -variação diária) / 10` | 20% |

Na distância de alocação, a meta e a alocação atual são percentuais da carteira; a diferença é medida em pontos percentuais. Assim, um desvio de 20 p.p. ou mais satura esse sinal. O desconto em relação ao teto satura em 30%, e a queda diária em 10%. Alta ou variação diária igual a zero não contribui para o sinal de queda.

```text
alocação atual (%) = valor atual do ativo / valor atual da carteira × 100
```

Quando o valor atual da carteira é zero, a alocação atual é considerada zero. A pontuação é a média ponderada dos sinais disponíveis:

```text
pontuação = soma(sinal × peso) / soma(pesos disponíveis)
```

Se a variação diária não estiver disponível, seu sinal e seu peso são retirados do cálculo; os outros pesos são normalizados pela soma restante. Os pesos devem ser não negativos e pelo menos um deve ser positivo. Se a soma dos pesos dos sinais disponíveis for zero, a pontuação será zero.

Internamente a pontuação vai de 0 a 1. Na resposta usada pela tela, ela é multiplicada por 100 e arredondada para duas casas decimais. O nível é definido a partir desse valor:

| Pontuação | Nível da API | Badge na tela |
| --- | --- | --- |
| 80 a 100 | `STRONG_BUY` | Prioridade alta |
| 60 até menos de 80 | `MODERATE_BUY` | Prioridade média |
| 40 até menos de 60 | `NEUTRAL` | Prioridade baixa |
| Abaixo de 40 | `LOW_PRIORITY` | Prioridade mínima |

Os nomes dos níveis são identificadores da API; o badge indica prioridade relativa das regras, não uma recomendação profissional de compra.

## 3. Distribuição do aporte

Os candidatos são ordenados por pontuação interna decrescente. Em caso de empate, vêm primeiro os de maior meta efetiva e, persistindo o empate, os tickers em ordem alfabética.

1. O motor calcula uma parcela proporcional à pontuação de cada candidato ativo.
2. Candidatos cuja capacidade até a meta seja menor ou igual à parcela calculada são processados até o limite permitido e retirados das próximas rodadas; o orçamento restante é redistribuído entre os demais.
3. Quando nenhum candidato ativo atinge esse limite pela parcela proporcional, o motor distribui as parcelas restantes, respeitando o saldo e o espaço de cada ativo.
4. Nessa última rodada, o saldo remanescente é oferecido aos candidatos ativos na ordem de prioridade.

Em todas as etapas, as quantidades são arredondadas **para baixo para unidades inteiras**; a compra não pode exceder o saldo disponível nem o espaço calculado até a meta. Essa é uma distribuição por regras, não uma otimização que garante gastar todo o aporte ou minimizar globalmente o desvio das metas.

O resultado informa os valores solicitado e distribuído, o saldo residual, os ativos que receberam unidades, quantidade, cotação, valor estimado, pontuação e justificativas. O residual é o aporte menos o valor efetivamente distribuído; pode sobrar por unidades inteiras, preço teto, elegibilidade, limites de meta ou pela própria distribuição. Um candidato sem unidades pode ser listado entre os excluídos quando o saldo final é insuficiente para comprar uma unidade.

### Exemplo

Considere carteira de R$ 1.000, aporte de R$ 500 e apenas um candidato elegível:

- Meta efetiva do ativo: 20%; posição atual: R$ 100; cotação: R$ 50.
- Preço teto: R$ 100; variação diária: -5%.
- Alocação atual: 10%; distância da meta: 10 p.p.
- Sinais: teto `1` (desconto de 50% limitado a 30%), alocação `0,5` e queda `0,5`.
- Pontuação: `(1 × 0,50 + 0,5 × 0,30 + 0,5 × 0,20) × 100 = 75`.
- Valor projetado: R$ 1.500; alvo: R$ 300; espaço até a meta: R$ 200.
- Compra simulada: 4 unidades × R$ 50 = R$ 200. Como não há outro candidato, sobram R$ 300.

## 4. API e modo de demonstração

A tela usa `POST /v1/portfolio/{portfolioId}/recommendations/calculate`, com corpo `{"investmentAmount": 500}`. O valor mínimo aceito é `0,01`. O endpoint exige autenticação e propriedade da carteira. Também existe `POST /v1/portfolio/{portfolioId}/suggestions`, que usa o mesmo serviço, recebe `amount` e `currency` e retorna a pontuação interna de 0 a 1; a moeda solicitada deve corresponder à do mercado.

O frontend separado também possui um motor local para o **modo de demonstração em desenvolvimento**. Ele usa a carteira de exemplo e os mesmos sinais e pesos padrão, mas não consulta a API e não é equivalente em todos os detalhes: considera os ativos existentes nas posições, arredonda a nota para inteiro antes de distribuir e faz uma distribuição proporcional seguida de uma passagem de residual, sem as rodadas de redistribuição por limite da API. Seus resultados não devem ser usados para validar a resposta de produção.

## Referências da implementação

- [Serviço de sugestão](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/SuggestionService.java)
- [Pesos e normalização](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationWeights.java)
- [Distribuição e arredondamento](../src/main/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocator.java)
- [Endpoints e níveis](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/SuggestionController.java)
- [Configuração padrão](../src/main/resources/application.properties)
- [Testes de integração](../src/test/java/dev/jaoow/investmentapp/SuggestionIntegrationTests.java) e [testes do distribuidor](../src/test/java/dev/jaoow/investmentapp/application/service/recommendation/RecommendationAllocatorTests.java)
- No repositório separado do frontend: `src/features/contributions/recommendationEngine.ts`.
