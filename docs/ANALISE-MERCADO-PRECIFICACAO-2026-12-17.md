# Análise de mercado e proposta de monetização — Investize

**Data da pesquisa:** 17/12/2026  
**Mercado de referência:** Brasil, investidores pessoa física  
**Objetivo:** recomendar posicionamento, planos e próximos passos para aumentar a receita recorrente sem prometer recursos que o produto ainda não oferece.

> **Resumo da recomendação:** posicionar o Investize como a ferramenta que transforma metas de alocação em um plano prático para o próximo aporte. Lançar com um nível gratuito útil e um plano pago principal a **R$ 19,90/mês ou R$ 199/ano**. Validar conversão e custos antes de adicionar níveis mais caros.

## 1. Escopo e método

A avaliação combina:

- funcionalidades documentadas no backend e no frontend do Investize;
- páginas públicas de preços e suporte de concorrentes;
- comparação qualitativa de posicionamento, limites e recursos;
- cenários simples de receita bruta para orientar testes, não como previsão financeira.

Os preços de concorrentes foram consultados em páginas públicas em 17/12/2026. Alguns sites exibem cupons, campanhas sazonais, preços parcelados ou páginas de suporte que podem não refletir o checkout atual. Os valores abaixo são referências observadas, não uma coleta de preços garantida ou uma comparação perfeitamente equivalente.

## 2. O que o Investize já oferece

O produto resolve um problema específico: o investidor registra e acompanha posições, define alvos de alocação e usa esses alvos para planejar aportes e rebalanceamentos.

### Capacidades observadas

- Carteiras, posições e movimentações de compra/venda, com cadastro manual e histórico.
- Importação de movimentações por arquivo e fluxo de importação de dados da B3.
- Visão consolidada, cotações com fonte e frescor explícitos, distribuição, concentração e mapa de calor.
- Metas por classe e ativo, regras de elegibilidade e preço teto com histórico.
- Simulação de aporte com unidades inteiras, justificativas, ativos excluídos e saldo residual.
- Rebalanceamento com plano de vendas.
- Conta/mercado exterior (EUA) com registro manual, busca de ativos e acompanhamento de posições.
- Exportação CSV do histórico de movimentações no frontend.
- Compartilhamento de carteira somente leitura na API; a interface para esse fluxo ainda está pendente.

### Limites que afetam a promessa comercial

- **Não há sincronização automática com corretoras/custódia B3.** A importação é baseada em arquivo e as operações também podem ser registradas manualmente.
- **O app não envia ordens** para corretoras. Simulações são apoio à organização da carteira, não execução.
- **Cotações não devem ser anunciadas como garantidamente em tempo real.** A API apresenta origem/frescor e depende dos provedores configurados.
- Não foi identificado produto de apuração de IR/DARF, Open Finance, recomendação de analista, aconselhamento regulado ou feed de notícias.
- A conta exterior tem cobertura funcional parcial em relação ao mercado brasileiro.
- Não foi identificada cobrança, gestão de assinatura ou paywall implementado nos repositórios avaliados.

### Leitura de posicionamento

O Investize não deve competir como mais um painel genérico de cotações ou consolidador com “sincronização automática”. A melhor promessa própria é:

> **“Organize a carteira pelas suas metas e saiba como direcionar o próximo aporte — com critérios transparentes, sem planilhas.”**

O ciclo **metas → simulação → registro → acompanhamento** é a principal fonte de valor recorrente. Recursos como preço teto, importação B3 por arquivo, mercado exterior e rebalanceamento reforçam essa proposta. Evitar linguagem como “melhor ativo”, “forte compra”, “rentabilidade garantida” ou “consultoria”; além de não representar o que o motor faz, cria expectativa e risco regulatório. Preferir “prioridade segundo as metas cadastradas” e explicar limitações de dados.

## 3. Referência competitiva

| Produto | Preço público observado | Sinal de posicionamento |
|---|---:|---|
| **Kinvo Premium** | R$ 179,90/ano na página de suporte (aprox. R$ 15/mês); outra página promocional mostra R$ 19,90/mês no plano anual | Consolidação, rentabilidade, proventos, comparadores e análises. A própria documentação consultada contém valores diferentes; conferir checkout antes de usar em campanha comparativa. |
| **Status Invest — Bull** | Preço de tabela exibido: R$ 262,80/ano (R$ 21,90/mês equivalente); oferta observada: R$ 185,01/ano | Carteira, integração B3 diária, subcarteiras, proventos e comparador. A promoção sazonal reduz bastante o preço efetivo. |
| **Investidor10 Pro** | Checkout observado: R$ 238,80/ano (12 × R$ 19,90), com desconto sobre R$ 598,80 | Integração B3, gerenciador de carteiras, relatórios, análises, cursos e carteiras recomendadas no pacote. |
| **TradeMap Essential** | R$ 24,90/mês ou equivalente a R$ 20,83/mês no anual | Organização financeira e Open Finance; referência adjacente, não equivalente a uma ferramenta focada só em investimentos. |
| **TradeMap Plus** | R$ 49,90/mês ou equivalente a R$ 41,66/mês no anual | Carteira sincronizada com corretora/B3, proventos, ordens, carteiras recomendadas e alertas. Inclui recursos de uma plataforma mais ampla. |

### O que os preços sugerem

1. Há espaço para um plano de carteira individual na faixa de **R$ 15–25 por mês**, especialmente com cobrança anual.
2. Planos mais caros justificam o preço por recursos de maior custo/valor, como sincronização com corretoras, ordens, análises avançadas, recomendações, dados proprietários ou formação. O Investize não deve precificar como se já oferecesse esses itens.
3. Versões gratuitas e preços promocionais pressionam a disposição de pagar. O plano gratuito precisa demonstrar o valor do método, enquanto o pago remove limites de uso e desbloqueia a execução completa desse método.
4. Anual é um formato comum e melhora previsibilidade de caixa; oferecer também mensal reduz a barreira inicial.

## 4. Planos recomendados

### Plano gratuito — descoberta e ativação

**Preço:** R$ 0

- Uma carteira e um mercado.
- Cadastro manual de posições/movimentações e visão geral.
- Metas básicas por classe.
- Até **3 simulações de aporte por mês**.
- Sem importação de arquivo B3, conta exterior ou rebalanceamento de vendas.

**Princípio:** permitir que a pessoa chegue ao “aha moment” — enxergar o desvio das metas e testar um aporte — antes de pedir pagamento. Os limites são uma proposta de produto, não capacidades já implementadas; precisam ser configuráveis e medidos. Evitar limite por quantidade de ativos como principal paywall, pois pode punir carteiras diversificadas.

### Investize Plus — plano pago principal

**Preço de teste:** **R$ 19,90/mês** ou **R$ 199/ano** (equivalente a R$ 16,58/mês; economia aproximada de 17% frente a 12 mensalidades).

- Tudo do gratuito, com carteiras e simulações ilimitadas.
- Importação de movimentações/arquivo B3.
- Metas por classe e ativo, preço teto e histórico.
- Rebalanceamento e análise de concentração/mapa de calor.
- Conta exterior e gestão de posições nos mercados suportados.
- Exportação de dados de movimentações.
- Suporte padrão e histórico completo.

**Por que esse preço:** fica próximo da faixa observada de Kinvo, Investidor10 e Status Invest, mas o preço inicial não presume sincronização automática ou aconselhamento. A anuidade favorece retenção e caixa; a mensalidade permanece acessível para testar intenção de compra.

### Investize Família/Pro — etapa posterior, não lançar ainda

**Faixa para pesquisa futura:** R$ 34,90–39,90/mês ou R$ 349–399/ano.

Potenciais benefícios: múltiplas carteiras familiares, compartilhamento seguro, permissões para outra pessoa visualizar, relatórios/exports avançados e suporte prioritário. A API já tem compartilhamento read-only, mas a interface ainda não; os demais itens também precisam ser validados e implementados. Só lançar quando houver uso comprovado, escopo de privacidade claro e custos de suporte conhecidos.

## 5. Alternativas de cobrança

| Modelo | Estrutura | Vantagens | Riscos | Quando escolher |
|---|---|---|---|---|
| **A. Freemium + Plus anual/mensal** (**recomendado**) | Gratuito útil; Plus a R$ 19,90/mês ou R$ 199/ano | Aquisição orgânica, valor demonstrável antes da compra, fácil de comunicar | Requer limites bem desenhados e paywall sem frustrar o usuário | Lançamento inicial e validação de conversão |
| **B. Um plano único com teste grátis** | 7 dias grátis; R$ 19,90/mês ou R$ 199/ano após o teste | Produto e cobrança simples; todos testam a experiência completa | Pode reduzir distribuição e levar a cancelamento antes de perceber valor; requer experiência de onboarding muito clara | Se não for viável manter uma camada grátis |
| **C. Dois níveis pagos** | Plus R$ 19,90; Pro R$ 34,90–39,90, com compartilhamento/família e recursos avançados | Segmenta usuários intensivos e aumenta ARPU potencial | Complexidade de suporte, produto e comunicação antes de validar demanda | Depois de evidência de retenção e uso de múltiplas carteiras |

Não recomendo anúncios como fonte central de receita: diminuem confiança num produto financeiro, dependem de escala e podem criar conflito com a experiência de planejamento. Parcerias ou afiliados podem ser testados futuramente com divulgação explícita e sem influenciar os cálculos ou recomendações.

## 6. Rentabilidade: cenários e fórmula

Sem dados reais de usuários ativos, conversão, churn, custos de provedores, tributos e taxas de pagamento, não é possível afirmar que um preço específico garante rentabilidade. A tabela abaixo mostra **faturamento bruto equivalente mensal**, antes de descontos, impostos, taxas de pagamento, reembolsos, infraestrutura, dados, suporte, marketing e desenvolvimento.

| Assinantes Plus | Se todos pagassem R$ 19,90/mês | Se todos pagassem o anual de R$ 199 (equivalente mensal) |
|---:|---:|---:|
| 100 | R$ 1.990/mês | R$ 1.658/mês reconhecidos; R$ 19.900 de caixa na cobrança anual |
| 500 | R$ 9.950/mês | R$ 8.292/mês reconhecidos; R$ 99.500 de caixa na cobrança anual |
| 1.000 | R$ 19.900/mês | R$ 16.583/mês reconhecidos; R$ 199.000 de caixa na cobrança anual |

**Fórmula de contribuição mensal:**

`contribuição = assinantes pagantes × (receita média líquida por assinante − custo variável por assinante) − custos fixos`

Incluir no custo variável, quando aplicável: taxa do meio de pagamento, impostos sobre a receita, dados de mercado por usuário/consulta, e-mail/observabilidade e suporte. A anuidade antecipa caixa, mas não deve ser contabilizada como receita de um único mês; reconhecer ao longo do período de serviço e provisionar reembolsos/chargebacks.

**Métricas para decidir preço e sustentabilidade:**

- Conversão de cadastro para primeira carteira, primeira movimentação e primeira simulação.
- Conversão do gratuito para pago por coorte e por canal.
- MRR/ARR, ARPPU, participação de cobrança anual e inadimplência.
- Churn mensal, retenção em 30/90 dias e motivo de cancelamento.
- CAC por canal e prazo de retorno do CAC.
- Margem de contribuição por usuário e custo de dados/infra por usuário ativo.
- Uso do recurso pago que provoca upgrade (B3 import, simulações, rebalanceamento, exterior).

Usar como regra gerencial inicial que o **prazo de retorno do CAC seja inferior a 3–6 meses de margem de contribuição**, e calcular `LTV` com margem líquida e churn observado, não com faturamento bruto. Rever essa meta conforme caixa disponível, canal e estabilidade do churn.

## 7. Plano de validação antes de escalar

1. **Instrumentar o funil** sem registrar dados financeiros sensíveis: cadastro → carteira criada → posição importada/cadastrada → meta definida → simulação feita → paywall → checkout → renovação.
2. **Entrevistar 10–15 usuários** ativos e inativos: frequência de aportes, método atual, tarefa mais trabalhosa, gatilho de pagamento e objeções.
3. **Testar disposição a pagar** com páginas/entrevistas ou teste de preço por coorte, deixando preço e condições transparentes; não cobrar preços diferentes sem comunicação adequada.
4. **Validar os limites do gratuito**: comparar 1 vs. 3 simulações mensais e entender se a pessoa atinge valor antes do bloqueio. Não usar bloqueio em dado histórico essencial nem impedir exportação dos próprios dados ao cancelar.
5. **Só então implementar cobrança recorrente**, período de teste, upgrade/downgrade, cancelamento e gestão de acesso. Definir fornecedor e custos antes da projeção de margem.
6. **Revisar conformidade e comunicação**: política de cancelamento/reembolso e assinatura conforme regras aplicáveis; privacidade/LGPD para eventos analíticos; disclaimers claros de que não há execução nem recomendação individualizada.

### Critérios para manter ou alterar o preço

- Manter o preço inicial se houver uso recorrente do simulador, boa conversão e margem positiva após custos variáveis.
- Testar aumento de 10–15% somente com retenção comprovada e sem queda material de conversão; comparar coortes, não apenas receita de uma semana.
- Se a conversão for baixa, primeiro investigar ativação, confiança, onboarding e preço percebido; desconto permanente pode mascarar falta de valor.
- Se o custo de dados variar muito por uso, impor limites transparentes de atualização/consultas ou rever fornecedor antes de prometer cotação em tempo real.

## 8. Prioridades de produto para sustentar o plano pago

1. Fechar e polir o ciclo de aporte (simulação → registro da compra) e mostrar o resultado em relação às metas.
2. Criar onboarding guiado para importar/cadastrar a primeira carteira e explicar claramente a importação manual da B3.
3. Exibir timestamp e origem da cotação de forma consistente, com estado explícito quando estiver desatualizada.
4. Entregar paywall, billing e gestão de assinatura com cancelamento simples, exportação e política de acesso pós-cancelamento.
5. Completar interface de compartilhamento antes de vender um nível Família/Pro.
6. Priorizar aquisição por conteúdo educativo sobre disciplina de aportes e alocação; medir ativação e CAC por canal.

## 9. Fontes consultadas

Páginas consultadas em **17/12/2026**. Preços e campanhas podem mudar; consultar novamente antes de publicar material comercial.

- [Kinvo — página oficial de Kinvo Premium e funcionalidades/preço](https://suporte.kinvo.com.br/articles/a600c0d8-be33-4eb3-993e-501b791ab731)
- [Kinvo — página promocional Premium](https://consolidador.kinvo.com.br/lp/invista-no-seu-futuro/)
- [Status Invest — planos e preços](https://lp.statusinvest.com.br/ao/planos/)
- [Investidor10 — checkout Investidor10 Pro](https://investidor10.com.br/assine/checkout-v3/)
- [TradeMap — loja e comparação de planos](https://trademap.com.br/loja)
- Evidência interna de capacidades e limites: `README.md`, `docs/PLANO-INVESTIZE.md` e `docs/AUDITORIA-PRODUTO-UX-2026-11-30.md` no repositório do backend; `README.md` e telas de carteira, aportes, metas e importação B3 no repositório do frontend.

---

**Conclusão:** a oportunidade mais defensável é cobrar pelo ganho de tempo e consistência no processo de aporte, não por uma promessa de “bater o mercado”. Começar com um plano gratuito de ativação e um Plus em torno de R$ 19,90/mês (R$ 199/ano), medir conversão, retenção e custo variável por coorte e só depois ampliar o catálogo de planos.

## 10. Recursos recorrentes em apps de carteira: lacunas e implementação

“Padrão” aqui significa recurso recorrente nos produtos comparados, não que esteja presente em todo app ou que seja obrigatório para lançar. A tabela separa o que já existe, o que existe parcialmente e o que deve ser tratado como nova capacidade.

| Recurso recorrente | Situação observada no Investize | Como implementar neste contexto | Prioridade |
|---|---|---|---|
| **Visão consolidada, posição e alocação** | Já existe: carteiras, posições, movimentações, classes, concentração, mapa de calor e metas percentuais. | Preservar como base gratuita. Continuar deixando clara a diferença entre valor aplicado, valor atual e resultado; estados sem cotação e privacidade devem ser coerentes em todas as telas. | Base atual |
| **Rentabilidade em períodos e evolução patrimonial** | Parcial: o resumo compara valor atual com valor investido e apresenta resultado acumulado. Não é uma série histórica da carteira nem separa efeito do mercado de aportes/saques. | Criar snapshots diários (ou fechamento de pregão) por carteira com valor, moeda-base, origem/frescor das cotações e posição. Backfill só quando houver preços históricos confiáveis; sinalizar períodos incompletos em vez de inventar histórico. Calcular TWR para comparar o desempenho do portfólio sem o efeito dos aportes; calcular retorno ponderado pelo dinheiro (XIRR/IRR) para responder “como meu dinheiro evoluiu” considerando datas e valores dos fluxos. Tratar taxas, ajustes, vendas e, numa fase seguinte, proventos. Documentar o método e cobrir datas sem cotação, movimentos no mesmo dia e carteiras recém-criadas com testes. | **P0 — confiança** |
| **Comparação com benchmarks** | Não foi encontrada série comparativa de carteira contra CDI, Ibovespa, IFIX ou índice externo. | Depois de validar o cálculo de retorno, oferecer benchmarks selecionáveis e normalizados na mesma data inicial (base 100). Comparar somente períodos e moedas compatíveis; informar fonte, data e se o índice considera proventos. Validar licenciamento e disponibilidade da série antes de exibir ou monetizar. | **P0/P1** |
| **Proventos realizados, agenda e previsão** | Não há fluxo de proventos visível no Investize. O README do CotaTrack descreve dados de proventos da B3, com datas COM, EX e pagamento; essa capacidade ainda precisa ser integrada ao domínio e à interface do Investize. | Criar eventos persistidos por ativo, tipo e datas, com identificador de origem, valor por unidade, moeda, estado (anunciado/confirmado/recebido/cancelado) e quantidade elegível na data-com. Separar **previsão** de **valor efetivamente recebido**, permitir correção manual e idempotência na importação. Exibir calendário, histórico e fluxo mensal projetado; nunca apresentar evento anunciado como dinheiro garantido. | **P1 — forte candidato Plus** |
| **Importação de carteira e sincronização** | Importação de negociações por arquivo B3/XLSX já existe, com histórico de importação e proteção contra reimportação do arquivo; sincronização automática de custódia/corretora não foi identificada. | Melhorar primeiro a experiência existente: prévia das operações, erros por linha, resolução de ticker, totais antes/depois e confirmação explícita, preservando importação idempotente. Só avaliar sincronização automática via B3/agregador depois de validar autorização, contrato, cobertura, custo por usuário, segurança e tratamento de divergências. Não anunciar sync automático antes de ter SLA e reconciliação. | Prévia **P1**; sync **P2** |
| **Carteira multimoeda e efeito cambial** | Parcial: há conta exterior em moeda nativa e o frontend declara que não faz conversão cambial. O CotaTrack expõe cotações de FX com PTAX/BCB e fallback, mas esse dado não está demonstrado como consolidação patrimonial. | Adicionar moeda-base configurável (BRL inicialmente), taxa histórica por data e moeda de cada movimento, mantendo valores originais. Exibir separadamente retorno do ativo, efeito cambial e total convertido. Guardar fonte/data da taxa e não converter todo o histórico pela cotação atual. Validar pares e fallback do CotaTrack e deixar claro quando a PTAX de fechamento não representa taxa de execução. | **P1 — valor transversal** |
| **Metas de investimento com prazo** | “Metas” atualmente são alvos percentuais por classe/ativo; não encontrei metas financeiras como “acumular R$ X até data Y”. | Introduzir entidade separada de objetivo financeiro: valor-alvo, data, saldo vinculado opcional e contribuição recorrente planejada. Mostrar cenários com premissas explícitas (sem prometer retorno), progresso e contribuição necessária. Não misturar esse cálculo com as metas de alocação já existentes. | **P1 — ativação/retenção** |
| **Alertas úteis e personalizáveis** | Não foi encontrada infraestrutura de alertas ao usuário. Existe preço teto configurável, elegibilidade e estado de frescor de cotação, que podem alimentar alertas. | Permitir regras por carteira/ativo: preço atingiu teto, desvio de meta ultrapassou limiar, provento próximo e cotação desatualizada. Começar com digest por e-mail/in-app; configurar preferências, quiet hours, deduplicação, rate limit e opt-out. Só disparar usando cotação com timestamp conhecido e mostrar a fonte. | **P1 — Premium** |
| **Relatórios e compartilhamento** | Histórico de movimentações pode ser exportado em CSV no frontend. A API já oferece compartilhamento somente leitura expirável/revogável; falta a interface correspondente. | Manter exportação dos dados do usuário disponível mesmo no plano gratuito. Criar relatório mensal/ano com patrimônio, fluxos, alocação, evolução, proventos e premissas; gerar versão PDF depois de estabilizar cálculos. Entregar UI de compartilhamento com escopo de campos, validade, revogação, privacidade e aviso de que o snapshot não é cotação ao vivo. | Relatórios **P1/P2**; compartilhamento **P2/Pro** |
| **Eventos corporativos e renda fixa** | Posições e ajustes manuais existem; o CotaTrack documenta eventos como dividendos, JCP, bonificações e desdobramentos. Não foi identificada integração completa desses eventos ao ledger. Categorias de renda fixa/Tesouro existem, mas sem uma visão comprovada de vencimentos ou cobertura FGC por emissor. | Modelar evento corporativo como movimento auditável e idempotente, sem sobrescrever o histórico original. Para renda fixa, adicionar emissor, vencimento, indexador e parâmetros do título apenas quando disponíveis e verificáveis; distinguir saldo informado de projeção. Cobertura FGC exige regras vigentes, agrupamento por instituição/conglomerado e limites atualizados, com aviso de que a ferramenta não garante cobertura. | **P2 — escopo elevado** |
| **Organização familiar/compartilhamento** | API read-only já tem token com expiração/revogação; UI não está implementada. Permissões para edição conjunta não foram identificadas. | Começar por visualização read-only e dados mínimos, mantendo proprietário e carteira como limites de autorização. Separar compartilhamento familiar de compartilhamento público, adicionar auditoria/revogação e não habilitar edição por terceiros até existir modelo de papéis e consentimento. | **P2 — Pro/Família** |

### Observação sobre performance: não chamar resultado simples de “rentabilidade”

O resumo atual do backend calcula `valor atual − valor investido` e a variação percentual sobre o investido. É uma medida útil de ganho/perda simples, mas aportes feitos em datas diferentes distorcem a comparação com índices e entre períodos. Antes de vender “rentabilidade histórica”, “superou o CDI” ou gráficos de evolução, implementar e explicar a metodologia, registrar histórico de valorização e tratar fluxos de caixa. TWR e XIRR respondem perguntas diferentes; exibir os dois com nomes e explicações distintas reduz interpretações erradas.

## 11. Recursos premium com maior potencial de valor

Recursos premium devem vender **conveniência, profundidade e acompanhamento**, e não esconder os dados básicos ou a portabilidade da carteira.

| Recurso premium sugerido | Valor para o usuário | Dependências/risco | Recomendação comercial |
|---|---|---|---|
| **Painel de rentabilidade por período + benchmarks** | Mostra evolução em 1/3/12 meses e desde o início, separando fluxos e comparação com índices. | Cálculo auditável, snapshots, fonte/licença do benchmark e tratamento de proventos/moedas. | **Primeiro candidato a justificar Plus**, após P0 estar correto. Resumo simples permanece gratuito; comparação avançada e histórico longo podem compor Plus. |
| **Calendário, histórico e previsão de proventos** | Ajuda a planejar fluxo de caixa e aportes a partir de datas e valores anunciados. | Qualidade dos eventos, posição na data-com, mudanças/cancelamentos e distinção entre previsão e pagamento real. O CotaTrack oferece base técnica para começar. | Incluir no Plus quando a integração e reconciliação estiverem testadas; mostrar uma prévia limitada no gratuito para comunicar valor. |
| **Alertas por regras pessoais** | Evita conferir a carteira diariamente e dá utilidade contínua ao app. | Serviço de entrega, custos, prevenção de spam e cotações desatualizadas. | Plus: alertas de preço teto e desvio de meta; níveis/limites razoáveis por plano, sem alertar sobre sinal de compra. |
| **Metas financeiras e cenários de aporte** | Conecta a alocação atual a objetivos concretos e ao valor mensal planejado. | Premissas de retorno/inflação e risco de parecer recomendação ou promessa. | Recurso pago após validação com usuários; simulações devem ser rotuladas como cenários, com taxa nominal/real e premissas editáveis. |
| **Consolidação exterior com análise cambial** | Permite entender patrimônio global e separar variação do ativo de variação do câmbio. | PTAX/FX histórica, moeda de negociação, divergências com taxa efetiva e cobertura incompleta no frontend. | Diferencial potencial de Plus/Pro, somente depois da consolidação correta; não vender conversão atual como desempenho histórico. |
| **Relatórios avançados e PDF para revisão** | Economiza tempo em revisões mensais, conversas familiares e organização de documentos. | Depende de rentabilidade/proventos corretos; PDF é caro de manter se os dados mudam. | Plus inclui relatórios por período; Pro pode adicionar compartilhamento e relatórios multi-carteira. Exportar dados brutos continua disponível para todos. |
| **Imposto de renda / apuração auxiliar** | Dor alta para investidores que operam ações, FIIs, ETFs e ativos internacionais. | Complexidade de regras brasileiras, operações corporativas, prejuízos, taxas, mudanças legais e necessidade de revisão profissional. | Oportunidade de **produto add-on** ou plano avançado futuro, não do primeiro paywall. Iniciar como relatório conferível e exportação, sem prometer declaração correta ou substituir contador. |
| **Consolidação automática de corretoras/B3** | Reduz lançamento manual e aumenta frequência de uso. | Integração autorizada, contratos, cobertura variável, reconciliação, suporte e custo recorrente por conta. Concorrentes locais já a usam como diferencial pago. | Investigar viabilidade como add-on/nível superior; até lá, monetizar a importação por arquivo melhorada, sem chamar de sincronização. |
| **Visão FGC e vencimentos de renda fixa** | Ajuda a organizar concentração por emissor e vencimento. | Cadastro confiável de emissor, atualização de regras/limites, indexadores e cálculo do saldo elegível. | Considerar Pro depois de dados de renda fixa confiáveis; apresentar como estimativa informativa, não garantia do FGC. |
| **Plano Família com carteiras compartilhadas** | Aumenta valor por conta e atende casais/famílias que planejam em conjunto. | UI, autorização, consentimento, privacidade, suporte e faturamento por membros. | Pro/Família após concluir o compartilhamento read-only e medir demanda; não incluir na primeira versão paga. |

### Empacotamento sugerido

- **Gratuito:** visão atual, registro manual, metas de alocação básicas e pequena amostra do simulador; acesso aos dados próprios e exportação essencial.
- **Plus (R$ 19,90/mês ou R$ 199/ano como hipótese inicial):** fluxo completo de aporte, importação B3 por arquivo, histórico de preço teto, análises por período/benchmark quando confiáveis, alertas e calendário de proventos depois de entregues.
- **Pro/Família (pesquisa posterior):** múltiplas carteiras familiares, compartilhamento, relatórios avançados, consolidação multimoeda completa e, possivelmente, integrações automáticas ou recursos fiscais. Não anunciar funcionalidades em desenvolvimento como benefício disponível.

O levantamento de features reforça o valor do Plus, mas **não justifica aumentar o preço agora**: os recursos mais fortes ainda dependem de implementação, dados e validação. Primeiro entregar e medir uso/retenção; depois testar preço por coorte e custo de servir.

## 12. Sequenciamento recomendado de implementação

1. **P0 — confiança contábil:** definir semântica de ganho simples, TWR e XIRR; registrar snapshots; cobrir custos, vendas, ajustes, dados ausentes e movimento em moeda diferente.
2. **P1 — fechar o ciclo de gestão:** integrar eventos de proventos do CotaTrack ao histórico, melhorar a prévia do arquivo B3 e criar alertas iniciais; não assumir pagamentos futuros como realizados.
3. **P1 — diferenciação e retenção:** metas financeiras separadas das metas de alocação; benchmark e relatório por período depois de obter os dados necessários.
4. **P2 — abrir novos segmentos:** conversão multimoeda com FX histórico, compartilhamento na interface e estudo de integração de custódia.
5. **P2 — premium de maior complexidade:** tax reports, FGC/renda fixa e plano Família apenas com fonte de dados, revisão legal/contábil e suporte adequados.

Implementação técnica recomendada: manter regras no backend Spring com entidades versionadas por Flyway, serviços e DTOs separados para eventos, retorno e permissões; proteger todos os recursos por proprietário e entitlement no servidor. Usar frontend React Query para leitura/cache e telas por feature. Reaproveitar CotaTrack como provedor de cotação, FX e eventos quando houver contrato de dados compatível; não acoplar o domínio do Investize ao formato bruto do provedor. Cobrir cálculos financeiros com testes determinísticos de ledger e fixtures históricas antes de liberar relatórios.

## 13. Pesquisa complementar e evidências

Páginas consultadas em **17/12/2026**. Os sites são referências de posicionamento e disponibilidade de funcionalidades, não garantias de que o usuário de cada concorrente recebe todas as funções em todo plano ou mercado.

- [Kinvo Premium — funcionalidades, incluindo agenda/extrato de proventos, comparador de benchmarks, rentabilidade, cobertura FGC e risco/retorno](https://suporte.kinvo.com.br/articles/a600c0d8-be33-4eb3-993e-501b791ab731)
- [Status Invest Bull — carteira, metas, proventos futuros, comparação, correlação e subcarteiras](https://lp.statusinvest.com.br/ao/bull-20/)
- [Status Invest — Bull + Forecast e sincronização com a B3](https://lp.statusinvest.com.br/ao/combo-profissional-bull-forecast-1-ano/)
- [Sharesight — funcionalidades de carteira, ações corporativas, dividendos, relatórios e moedas](https://www.sharesight.com/eu/features/)
- [Sharesight — cálculo e decomposição de performance, incluindo dividendos e variação cambial](https://www.sharesight.com/eu/investment-portfolio-performance/)
- [Portfolio Performance — método de retorno ponderado pelo tempo (TWROR)](https://help.portfolio-performance.info/en/concepts/performance/time-weighted/)
- [Portfolio Performance — métricas de performance e retorno ponderado pelo dinheiro](https://help.portfolio-performance.info/en/reference/view/reports/performance/)
- Evidência interna adicional: `PortfolioSummaryService`/`PortfolioSummaryResponse` no backend mostram o resumo atual de valor investido e valor de mercado; `AssetMovement` contém movimentações, custos e ajustes; `OverviewPage.tsx` exibe o resultado acumulado; `CotaTrack/README.md` documenta eventos corporativos/dividendos e FX; o `README.md` do frontend descreve conta exterior sem conversão cambial e importação de movimentos.
