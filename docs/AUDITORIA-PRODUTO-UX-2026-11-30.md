# Auditoria de Produto, UX, UI e Engenharia — Investize

Data: 2026-11-30 · Escopo: `investment-app` (API Spring Boot), `investment-app-frontend` (SPA React) e `CotaTrack` (biblioteca + API de cotações).

Este documento complementa `docs/AUDITORIA-ENGENHARIA-2026-10-27.md` e é a fonte de verdade para o executor das melhorias. Cada item tem um ID estável (`QW-xx`, `MT-xx`, `ST-xx`), usado nos commits e PRs.

## Evidências coletadas

| Verificação | Resultado |
|---|---|
| `npm run build` (frontend) | OK. Code splitting por rota funciona. O maior chunk inicial tem 349 kB (105 kB gzip). O Recharts (`donutChartVisual`) tem 316 kB (93 kB gzip) e é carregado sob demanda, mas a Visão geral, que é a rota inicial, o importa. |
| `npm run lint` | Sem erros. |
| `npx vitest run` | 13 arquivos, 76 testes, todos passando. |
| `mvnw -B test` (backend) | 118 testes: 0 falhas, 1 ignorado (`ExcelReaderTest`). `BUILD SUCCESS`. |
| TypeScript | v6.0.3. `strict` não aparece no `tsconfig.app.json`, mas o TS 6 já ativa `strict` por padrão, o que foi verificado compilando um arquivo de teste com `any` implícito. **Não é um problema.** |
| `App.css` | 5.066 linhas, 163 cores hexadecimais únicas, só 16 custom properties, **149 declarações de `font-size` entre 7px e 11px**, 7 `outline: none/0`, 6 `:focus-visible` e 18 `!important`. |
| TSX | 62 `style={{…}}` inline, 42 `.toFixed(` (cada um gera decimal com ponto) e 27 `toLocaleString('pt-BR'` espalhados. |
| Linhas de código | Linhas de até 2.457 caracteres: `GoalsPage.tsx` 2.457, `PortfolioPages.tsx` 2.224, `ContributionPages.tsx` 1.935, `investment.tsx` 1.631. A contagem de linhas subestima a complexidade real. |
| Capturas Playwright (`test-results/*.png`) | Analisadas em desktop e mobile: visão geral, aportes, metas e movimentações. |

Achados do relatório exploratório que foram **descartados** após a verificação:
- "TS não é strict": é falso no TS 6, como mostrado acima.
- "`POST /auth/assign-role` permite escalonamento de privilégio": é falso. O endpoint é protegido por `@PreAuthorize("hasRole('ADMIN')")` em `UserService.java:88`. Fica apenas a recomendação de defesa em profundidade (MT-09).

---

## 1. Resumo Executivo

O **Investize** acompanha carteiras de investidores pessoa física brasileiros: ações, FIIs, ETFs, BDRs, renda fixa e Tesouro, além de uma conta no exterior (EUA). O produto vai além de mostrar a carteira e organiza um **ciclo de disciplina de alocação**:

1. Registrar movimentações, manualmente, por XLSX ou pelo arquivo da B3.
2. Ver a posição consolidada com cotações.
3. Definir metas por classe e por ativo.
4. Configurar elegibilidade e preço teto.
5. Simular o próximo aporte em unidades inteiras e rebalancear.

O CotaTrack é o motor de dados de mercado. Ele combina TradingView, Yahoo e brapi para a B3 e Twelve Data para os EUA, com cache, *circuit breaker* e *fallback*.

**Pontos fortes objetivos:**
- O backend tem posse de carteira verificada com `@PreAuthorize` + `@portfolioSecurity.isOwner` em todos os serviços de domínio.
- Valores monetários usam `BigDecimal`, o esquema é versionado com Flyway (V1–V15) e há *correlation-id* com log JSON.
- São 118 testes no backend e 76 no frontend, com code splitting por rota, TanStack Query e lista virtualizada.
- O núcleo de domínio está correto e testado. **O problema principal não é o cálculo. É a confiança, a legibilidade e a consistência da experiência.**

**Os 7 problemas mais graves:**

1. **A apresentação dos números mina a confiança em um produto financeiro.**
   - O mesmo número aparece com dois rótulos diferentes: "Patrimônio investido" e "Patrimônio atual" mostram ambos o valor de mercado.
   - "Valor investido" mostra o custo, e o hero chama o valor de mercado de "investido".
   - O resultado acumulado é rotulado "no período" num lugar e "desde o início" em outro.
   - O separador decimal muda na mesma tela: `+10.82%` no hero e `+10,82%` no card.
   - Quando falta cotação, o preço é inventado sem aviso: `currentPrice = currentValue / quantity`.
   - Aparecem textos de demonstração em produção, como "dados ilustrativos" e "Versão Demonstração 0.1".
2. **A privacidade vaza.** O modo "Ocultar valores" não se aplica ao tooltip do donut, que mostra R$ ao passar o mouse, nem às quantidades.
3. **Legibilidade e acessibilidade abaixo do WCAG 2.2 AA.** Há 149 tamanhos de fonte entre 7 e 11px. O texto *muted* `#747474` sobre superfícies `#121212` tem contraste ≈4,0:1. Cores fazem papel de significado (vermelho para "Baixa prioridade"), o donut tem 17 fatias sem legenda, abas não funcionam pelo teclado e listas financeiras são feitas com `div`.
4. **A "Conta Exterior" é um estado efêmero, não uma rota.** Ela some ao recarregar, não funciona com voltar/avançar, navega por âncoras `#`, e um `<select>` dispara `POST` para abrir a conta.
5. **O shell tem um ponto único de falha.** Toda a aplicação, inclusive Configurações, depende de um `Promise.all` com 4 requisições. Se uma falhar, nada aparece, nem a troca de carteira.
6. **A linguagem soa como recomendação de investimento.** "Forte compra", estrelas e "Motor inteligente", com o aviso legal em fonte de ~10px no rodapé. Isso é risco regulatório (consultoria de valores mobiliários, CVM) e de expectativa.
7. **A manutenção custa caro.** Há código JSX compactado em linhas de 2.000+ caracteres, CSS monolítico sem design tokens, `portfolioApi.ts` com 905 linhas, invalidação de cache por listas de strings soltas, e Spring Boot 3.3.x, cuja linha está fora do suporte OSS, nos dois backends.

**Recomendação.** Executar em ondas:
- **Onda 0:** confiança e segurança, em ~1 semana.
- **Onda 1:** fundação visual, com tokens, tipografia e formatação.
- **Onda 2:** primitivos acessíveis.
- **Onda 3:** arquitetura de dados e rotas.
- **Onda 4:** plataforma.
- **Onda 5:** evolução estratégica, com ativação, fechamento do ciclo de aporte e histórico patrimonial.

---

## 2. Entendimento do Produto

### 2.1 Propósito e problema
- **Propósito:** dar ao investidor PF uma visão consolidada e confiável do patrimônio e transformar metas de alocação em decisões concretas de aporte. A promessa da tela de login é "Invista com intenção. Acompanhe com clareza."
- **Problema resolvido:**
  - A posição fica fragmentada entre corretoras e a B3.
  - É difícil saber em que comprar no próximo aporte para respeitar as metas.
  - Calcular preço médio, custo após vendas parciais e rebalanceamento em planilha é trabalhoso.
- **Usuários:**
  - **P1, investidor de aportes mensais:** ações/FIIs, segue metas por classe e usa preço teto. É o usuário principal.
  - **P2, investidor com conta no exterior:** ações dos EUA, em USD.
  - **P3, iniciante:** tem poucos ativos e precisa de orientação para montar as metas.
  - O alvo operacional é de até 100 usuários registrados e 10–15 simultâneos (auditoria de 27/10).

### 2.2 Jornadas críticas (em ordem de valor)

| ID | Jornada | Passos atuais | Observação |
|---|---|---|---|
| J1 | Primeiro acesso: cadastro → carteira → primeiros ativos | Cadastrar → **voltar ao login e redigitar a senha** → escolher ou criar a carteira → visão geral vazia → descobrir "Nova movimentação" ou "Importar" | Atrito alto e sem orientação |
| J2 | Registrar compra/venda | Topbar "Nova movimentação" → assistente de 3 passos (Ativo → Detalhes → Revisão) → concluído | Bom para iniciantes, mas lento para quem já sabe o que fazer |
| J3 | Importar da B3 | Carteira → "Importar Ativos" → upload | Escondido entre 5 botões |
| J4 | Definir metas | Metas → abas Classes/Classe → slider + input → "Salvar metas" | Sem aviso de alterações não salvas; erro anunciado 3 vezes |
| J5 | Simular aporte (núcleo) | Aportes → "Sugestão de aporte" → valor → calcular → lista ranqueada → "+" por ativo | O valor parte de "0", o mesmo botão aparece duas vezes e a linguagem é de recomendação |
| J6 | Elegibilidade e preço teto | Aportes → "Ativos e preço teto" → expandir a classe → checkbox/teto | Salva sozinho no *blur* sem dizer que salvou |
| J7 | Rebalancear | Aportes → Rebalanceamento → modo → revisar vendas | Fica dentro de "Aportes", mas o modelo mental é de "Carteira" |
| J8 | Conta Exterior | `<select>` na topbar → página única com busca, formulário, histórico e planejamento | Não tem rota, a navegação é por âncoras e o estado se perde |

### 2.3 Proposta de valor e núcleo a preservar
**Preservar, sem descaracterizar:**
- Simulador de aporte em **unidades inteiras** com saldo residual, critérios explicados ("x p.p. abaixo da meta", "y% abaixo do preço teto") e ativos excluídos com motivo.
- **Metas em dois níveis** (classe → ativo), com soma parcial permitida e documentada no README.
- **Preço teto por carteira** com histórico.
- **Ajuste atômico de posição** (V11) e importação B3 idempotente.
- **Modo privacidade** ("Ocultar valores"): é diferencial e precisa ser completo.
- Identidade visual escura com acento verde, com as correções de contraste e escala deste documento.
- Assistente de movimentação com revisão antes de confirmar, para quem está começando.

### 2.4 Classificação

| Categoria | Itens |
|---|---|
| **Preservar** | Ciclo metas → aporte → rebalanceamento; unidades inteiras; preço teto; modo privacidade; assistente de movimentação; importação B3; mapa de calor e concentração como análises secundárias |
| **Refinar** | Terminologia dos KPIs; formatação numérica; linguagem do simulador; feedback de salvamento; legenda e acessibilidade dos gráficos; tipografia e contraste; Conta Exterior como rota |
| **Simplificar** | KPIs duplicados da Visão geral; 5 botões no cabeçalho da Carteira; botão "Atualizar sugestão" duplicado; tripla codificação do score (número + estrelas + rótulo); passo extra de escolha de carteira quando só existe uma; aviso de erro repetido em Metas |
| **Remover atrito** | Redigitar a senha após o cadastro; valor do aporte iniciando em "0"; formulário monetário sem máscara pt-BR; `window.confirm`/`alert`; dois itens ativos na navegação; shell bloqueado por qualquer erro; estado da Conta Exterior perdido |

---

## 3. Problemas Críticos Encontrados

Severidade: **Crítica** compromete confiança, privacidade, segurança ou a operação; **Alta** bloqueia ou degrada fortemente uma jornada; **Média** traz atrito recorrente; **Baixa** é cosmética.

| ID | Problema | Evidência | Severidade | Item do plano |
|---|---|---|---|---|
| C1 | Vazamento no modo privacidade: o tooltip do donut mostra R$ com "Ocultar valores" ativo, e as quantidades nunca são ocultadas (quantidade × cotação pública = valor) | `components/donutChartVisual.tsx:4` ignora `hidden`; `AssetCard` mostra `({holding.quantity})`; `MarketAccountPage.tsx:107` | Crítica | QW-03 |
| C2 | Rótulos de KPI contraditórios e duplicados na tela principal | `OverviewPage.tsx:33-38`: "Patrimônio investido" = `total` (mercado), "Valor investido" = `invested` (custo); cards repetem o patrimônio e o resultado; "no período" e "desde o início" para o mesmo valor | Crítica | QW-02 |
| C3 | Decimal com ponto e com vírgula na mesma tela | `PerformanceBadge` usa `toFixed(2)` (`investment.tsx:40`); `formatPercentage` usa pt-BR; há 42 `toFixed` em TSX | Alta | QW-01 |
| C4 | Cotação ausente vira **preço zero**: o ativo aparece valendo R$ 0,00 com resultado de −100%, e o patrimônio total fica subestimado, sem nenhum indicador na UI | BE `AssetSummaryService.java:114-118` (`if (currentPrice == null) currentPrice = BigDecimal.ZERO`); FE `mapPortfolioDtos` repete o *fallback* `currentValue / quantity` | Crítica | MT-07 |
| C5 | Textos de demonstração em modo API | `PortfolioPages.tsx` (AssetPage): "dados de mercado nesta demonstração são ilustrativos"; `SettingsPage.tsx`: "Versão Demonstração 0.1"; `MetricRow "Origem: Sincronizado da API"` | Alta | QW-03 |
| C6 | Linguagem de recomendação ("Forte compra", estrelas, "Motor inteligente") com aviso legal em fonte pequena no rodapé | `investment.tsx` (`RecommendationBadge`, `RecommendationCard`); `ContributionPages.tsx` | Alta (risco regulatório) | QW-04 |
| C7 | Fonte abaixo de 12px em 149 declarações e contraste *muted* ≈4,0:1 em cards | `App.css`; estilos inline `fontSize: '10px', color: '#777'` em `AssetCard` | Alta | QW-05 / MT-01 |
| C8 | Conta Exterior fora do roteador | `AppShell.tsx:47-56,190-205`: `useState` local, âncoras `#market-*`, `<select>` que chama `openMarketAccount` (POST) | Alta | MT-06 |
| C9 | O shell inteiro depende de 4 requisições em `Promise.all`; um erro bloqueia todas as páginas, inclusive Configurações | `AppShell.tsx` (`isError ? <ApiErrorState/>`); `loadPortfolio` em `portfolioApi.ts:770` | Alta | MT-05 |
| C10 | Dois itens marcados como ativos na navegação ("Carteira" e "Movimentações") | `NavLink` com `className` string e sem `end` recebe `active` automaticamente por prefixo (visível em `desktop-chromium-movement-pagination.png`) | Média | QW-07 |
| C11 | Divisões por zero que geram `NaN%` | `ContributionPages.tsx` (`currentValue / total` com carteira vazia); `GoalsPage.tsx` (participação na classe com soma 0) | Média | QW-13 |
| C12 | Segurança de sessão: access token e refresh token de 7 dias em `localStorage`, sem CSP no nginx; login/registro sem `@Valid` e sem *rate limit* | `portfolioApi.ts:431-443`; `nginx.conf`; `AuthController.java:28,43` | Alta | QW-09, QW-10, MT-09, ST-04 |
| C13 | Chave JWT de fallback fixa no `docker-compose.yml` | `docker-compose.yml:29` | Alta | QW-10 |
| C14 | Catálogo global de tickers gravável por qualquer `USER`, com categoria escolhida pelo usuário | `TickerService.java:58` `hasRole('USER')`; `MovementPage.tsx` chama `registerTicker(symbol, CATEGORY_BY_CLASS[...])` | Média | MT-09 |
| C15 | Plataforma desatualizada: Spring Boot 3.3.1 (API) e 3.3.2 (CotaTrack REST); dependência `dev.jaoow:api:1.0-SNAPSHOT` | `pom.xml` | Média | MT-10 |
| C16 | `spring.flyway.repair-on-migrate=true` não é uma propriedade do Spring Boot e nenhum código a lê: é *no-op* enganoso. Se a intenção era fazer *repair* automático, seria perigoso | `application.properties:18` | Baixa | QW-10 |
| C17 | API do CotaTrack sem autenticação, com `/api/diagnostics` público e sem limite de símbolos na rota B3 | `StockQueryController.java:24-34`, `DiagnosticsController.java` | Média | MT-11 |

---

## 4. Auditoria UX

### 4.1 Arquitetura da informação e navegação
- **Navegação primária:** Visão geral, Carteira, Movimentações, Metas, Aportes e Configurações (`app/navigation.ts`).
  - **Problemas:**
    - "Movimentações" é item de topo, mas o breadcrumb diz "Carteira › Movimentações". O `NavLink` de `/portfolio` acende junto (C10), e o usuário não sabe onde está (Nielsen #1).
    - Rebalanceamento fica em "Aportes", embora a ação seja de venda. A intenção é "ajustar a carteira às metas", e os dois caminhos são simétricos. Pode continuar em Aportes, mas renomeie a seção para **"Aportes e rebalanceamento"** no hub e deixe o atalho na Carteira.
    - O mobile tem 6 itens na barra inferior. O Material 3 recomenda de 3 a 5 destinos. Os rótulos são trocados no próprio componente ("Movimentos", "Ajustes") e divergem do desktop.
- **Visão geral e Carteira se sobrepõem.**
  - As duas mostram o patrimônio e a distribuição. A Visão geral ainda repete a lista completa de ativos com busca, filtro e ordenação, que reaparece na Carteira › Classe.
  - Os filtros `search`/`classFilter`/`sortBy` ficam num store global persistido em `localStorage`. O usuário volta dias depois e encontra a lista filtrada ("Nenhum ativo encontrado"), quebrando o modelo mental de que filtro é temporário.
- **Carteira:** 5 botões no cabeçalho (Copiar em Markdown, Concentração, Mapa de calor, Importar Ativos, + Nova movimentação). Pela lei de Hick, o tempo de decisão cresce. "Nova movimentação" já está na topbar, e a capitalização é inconsistente ("Importar Ativos").
- **Conta Exterior** (C8): troca a navegação inteira por âncoras. Não há URL compartilhável, o botão voltar não funciona e é impossível chegar a ela por link. O modelo mental de "conta" pede um contexto persistente, como o seletor de conta dos bancos digitais (lei de Jakob).

### 4.2 Fluxos principais

| Jornada | Problema | Impacto | Sev. | Solução |
|---|---|---|---|---|
| J1 Cadastro | Após "Criar conta", o usuário volta à aba Entrar e redigita a senha (`AuthPage.tsx` → `setMode('login')`) | Abandono no primeiro contato | Alta | Fazer login automático após o cadastro (QW-12) |
| J1 Carteira | Passo "Escolha onde continuar" aparece mesmo com 1 carteira | Clique inútil a cada login | Média | Entrar direto quando há exatamente 1 carteira; criar "Minha carteira" quando há 0 (QW-12) |
| J1 Ativação | Visão geral vazia, sem orientação dos próximos passos | O usuário não descobre metas, preço teto e simulador (o núcleo) | Alta | Checklist de ativação (ST-01) |
| J2 Movimentação | O assistente de 3 passos também vale para quem chega de "Comprar/Vender" com o ativo definido (já pula para Detalhes, o que é bom), mas o fim não oferece "Registrar outra" | Registrar várias notas é lento | Média | Ações finais "Registrar outra", "Ver ativo" e "Ver histórico" (MT-08) |
| J4 Metas | O erro aparece em `inline-notice role=alert` + `sum-status` + chip vermelho. O `role=alert` é renderizado a cada movimento do slider | Leitor de tela anuncia o erro a cada passo; carga cognitiva | Média | Uma única mensagem `aria-live=polite` com *debounce* (QW-14) |
| J4 Metas | Navegar para fora descarta as edições sem aviso | Perda de trabalho | Média | Indicador "Alterações não salvas" + bloqueio de navegação (QW-11, MT-05) |
| J5 Aporte | Campo inicia em `0`, sem máscara (`6000` em vez de `R$ 6.000,00`) e sem `<form>` (Enter não envia) | Erro de digitação de ordem de grandeza; fricção | Alta | `MoneyInput` pt-BR, placeholder, atalhos (+500, +1.000) e `<form>` (QW-12) |
| J5 Aporte | "Atualizar sugestão" (cabeçalho) e "Calcular sugestão" fazem a mesma coisa | Ambiguidade (Hick) | Baixa | Manter só o botão primário no painel (QW-12) |
| J5 Aporte | Antes/depois: os dois donuts mostram "100% alocado" | Gráfico sem informação | Média | Centro mostra "Desvio das metas: 12,4 → 6,1 p.p." (QW-08) |
| J6 Preço teto | Salva no *blur*/toggle sem feedback de sucesso; cada tecla regrava o portfólio inteiro no cache e no `localStorage` | Incerteza ("salvou?") e custo de render | Média | Status de salvamento por linha + *debounce* (QW-11) |
| J8 Exterior | Formulário "Ativo" é texto livre com placeholder "Selecione um ativo"; sucesso de edição diz "Movimentação registrada." | Erros e mensagem enganosa | Média | MT-06 |
| Config. | Excluir a carteira usa `window.confirm`; ao excluir a última, o usuário vai para `/login` mesmo logado | Ação destrutiva fraca; navegação estranha | Média | `ConfirmDialog` que exige digitar o nome; após excluir a última, ir para criação de carteira (QW-06) |

### 4.3 Estados vazios, erro e feedback
- **Vazio:** `EmptyState` existe, mas não traz ação. Exemplo: "Nenhum ativo encontrado" sem botão "Limpar filtros", e "Calcule uma sugestão" sem foco no campo. Todo estado vazio precisa ter **título, explicação e CTA**.
- **Erro:**
  - Mensagens do backend vão cruas para a UI (`ApiError.message`).
  - Não há padrão de erro por seção. Um erro de concentração é silenciado na Visão geral (`const { data: concentration }`).
  - Um erro no shell bloqueia tudo (C9).
- **Feedback:**
  - Não há sistema de toast, então cada página inventa seu próprio texto de status.
  - O botão "Salvar metas" vira "Salvo" e fica assim até a próxima edição, um padrão bom que deve ser generalizado.
  - Ações destrutivas usam diálogos nativos (`window.confirm` em 2 lugares) e há `alert()` em 1 lugar.
- **Carregamento:** `LoadingState` genérico, sem *skeleton*. A troca de página mostra o spinner do shell inteiro, sem preservar o layout.

### 4.4 Heurísticas de Nielsen

| # | Heurística | Avaliação | Evidências principais |
|---|---|---|---|
| 1 | Visibilidade do status | **Fraca** | Não se sabe quando as cotações foram atualizadas (só ícone de refresh); autosave sem confirmação; navegação com dois itens ativos |
| 2 | Correspondência com o mundo real | **Média** | "Patrimônio investido" usado para valor de mercado; "Score" sem escala; "Motor inteligente" é jargão; ponto como decimal contraria o padrão pt-BR |
| 3 | Controle e liberdade | **Fraca** | Conta Exterior sem voltar; metas descartadas sem aviso; sem desfazer após excluir movimentação |
| 4 | Consistência e padrões | **Fraca** | Rótulos diferentes entre desktop e mobile; capitalização mista ("Zona de Perigo", "Importar Ativos"); 3 formatos de percentual; 5 implementações de avatar de ativo |
| 5 | Prevenção de erros | **Média** | Assistente com revisão (bom); campos numéricos sem máscara; valor do aporte inicia em 0; exclusão de carteira sem confirmação forte |
| 6 | Reconhecer em vez de lembrar | **Média** | Peso (%) na lista sem rótulo; quantidade entre parênteses sem unidade; legenda ausente nos donuts |
| 7 | Flexibilidade e eficiência | **Fraca** | Sem atalhos de teclado nem "registrar outra"; filtros fora da URL |
| 8 | Estética e minimalismo | **Média** | KPIs duplicados; score com tripla codificação; 5 ações no cabeçalho |
| 9 | Ajudar a reconhecer e corrigir erros | **Média** | Mensagens do backend sem tradução; erro de Metas repetido 3 vezes |
| 10 | Ajuda e documentação | **Fraca** | Sem glossário/tooltip para "preço teto", "p.p.", "score" ou "concentração efetiva" |

### 4.5 Leis de UX
- **Lei de Hick:** reduzir as escolhas no cabeçalho da Carteira (5 → 2, mais o menu "Mais") e no simulador (1 CTA). Na barra inferior mobile, 6 → 5.
- **Lei de Fitts:** ícones de 9px de estrela e "link-button" de texto pequeno para Editar/Excluir na Conta Exterior. Garantir **alvo mínimo de 24×24 CSS px** (WCAG 2.2 SC 2.5.8) e 44×44 no mobile (HIG).
- **Lei de Jakob:** usuários de apps de banco/corretora esperam um seletor de conta persistente, tabela com cabeçalho para histórico, valores em `R$ 1.234,56` e variações com sinal e cor **acompanhadas** de seta.
- **Divulgação progressiva:** o simulador já esconde os ativos excluídos em `<details>` (bom). Aplicar o mesmo a "Como calculamos" e aos detalhes de cotação (provedor/horário).
- **Modelos mentais:**
  - "Investido" significa custo para o investidor brasileiro.
  - "Rentabilidade no período" pressupõe um período escolhido.
  - Filtro é temporário.
  - Conta é um contexto que persiste.

### 4.6 WCAG 2.2 AA — não conformidades

| Critério | Violação | Evidência | Correção |
|---|---|---|---|
| 1.1.1 Conteúdo não textual | Donuts sem alternativa textual; legenda ausente na Visão geral | `AllocationDonutChart` | `role="img"` + `aria-label` resumido + tabela `sr-only` (QW-08) |
| 1.3.1 Info e relações | Listas financeiras feitas com `div`/`span` (posições, histórico, alocação) | `MarketAccountPage.tsx:105-158`, `class-allocation-table` | `<table>` semântica com `<th scope>` (MT-08) |
| 1.4.1 Uso de cor | "Baixa prioridade" em vermelho; positivo/negativo só por cor no `AssetCard`; `status-dot` sem texto em alguns pontos | `RecommendationBadge`, `.asset-mark` | Texto + ícone/seta; paleta neutra para prioridade (QW-04) |
| 1.4.3 Contraste | `#747474` sobre `#121212` ≈ 4,0:1; `#777` inline 10px | `App.css:78`, `AssetCard` | Tokens com contraste ≥ 4,5:1 (QW-05) |
| 1.4.4 Redimensionar texto | Fontes em `px` fixos de 7–11px | `App.css` | Escala em `rem` com piso de 12px (QW-05) |
| 2.1.1 Teclado / 4.1.2 | `role="tab"` sem setas, sem `aria-controls` e sem `tabpanel` | `GoalsPage.tsx`, `AuthPage.tsx` | Padrão WAI-ARIA Tabs (QW-14) |
| 2.4.3 Ordem do foco / 2.4.11 Foco não obscurecido | Sem gestão de foco ao trocar de rota; barra inferior fixa pode cobrir o foco | `AppShell` | Focar o `<h1>` ao navegar; `scroll-padding-bottom` (MT-08) |
| 2.4.7 Foco visível | 7 `outline: none` e apenas 6 regras `:focus-visible` | `App.css` | Anel de foco global com token (MT-01) |
| 2.5.8 Tamanho do alvo (mín.) | `link-button` Editar/Excluir, ícone de info | `MarketAccountPage` | Mínimo de 24×24 (QW-05) |
| 3.3.1 / 3.3.3 Identificação e sugestão de erro | Erro de Metas em `role=alert` re-renderizado; mensagens cruas da API | `GoalsPage`, `portfolioApi.request` | Mapear códigos para mensagens (MT-04) |
| 4.1.3 Mensagens de status | Status de autosave inexistente; sem toasts | `ContributionSettingsPage` | Região `aria-live` global (MT-02) |

### 4.7 Lista consolidada (UX)

| ID | Problema | Impacto | Sev. | Solução (item) |
|---|---|---|---|---|
| UX-01 | KPIs com rótulos contraditórios | Decisão errada / desconfiança | Crítica | QW-02 |
| UX-02 | Vazamento no modo privacidade | Exposição de patrimônio em público | Crítica | QW-03 |
| UX-03 | Linguagem de recomendação | Expectativa e risco regulatório | Alta | QW-04 |
| UX-04 | Conta Exterior sem rota | Perda de contexto | Alta | MT-06 |
| UX-05 | Shell bloqueante | Sem caminho de recuperação | Alta | MT-05 |
| UX-06 | Atrito no cadastro e no login | Abandono | Alta | QW-12 |
| UX-07 | Sem ativação guiada | Núcleo não descoberto | Alta | ST-01 |
| UX-08 | Autosave sem feedback | Incerteza | Média | QW-11 |
| UX-09 | Navegação duplicada/inconsistente | Desorientação | Média | QW-07, MT-12 |
| UX-10 | Filtros persistidos globalmente | Lista "vazia" inesperada | Média | MT-12 |
| UX-11 | Diálogos nativos | Inacessível, fora da identidade | Média | QW-06 |
| UX-12 | Estados vazios sem CTA | Becos sem saída | Média | MT-02 |
| UX-13 | Sem informação de atualização das cotações | Confiança | Alta | MT-07 |
| UX-14 | Ciclo do aporte não fecha (plano → registro) | Retrabalho | Alta | ST-02 |
| UX-15 | Promessa "acompanhe a evolução" sem histórico | Promessa não cumprida | Alta | ST-03 |

---

## 5. Auditoria UI

### 5.1 Hierarquia visual
- O hero da Visão geral está bem resolvido: valor grande, variação logo abaixo e donut central. A hierarquia, porém, é diluída por dois cards que repetem o hero.
- Na lista de ativos, o **peso (%)** fica solto no centro do card, em 10px `#777` e sem rótulo, competindo com nada e sem significado claro.
- No simulador:
  - O score aparece em 3 codificações: número verde grande, estrelas de 9px e rótulo colorido.
  - O valor sugerido em R$ fica à direita com o mesmo peso do score, e a hierarquia correta seria **ativo → valor/quantidade → motivo**.
  - O índice "01, 02…" ocupa uma coluna inteira sem utilidade.

### 5.2 Tipografia
- **Família:** DM Sans/Segoe UI, adequada.
- **Escala de fato:** 19 tamanhos distintos (7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 25, 26 e 30 px), sem escala modular.
- **Problema:**
  - 149 declarações abaixo de 12px, com 7px em 3 ocorrências e 9px em 33.
  - Números financeiros não usam `font-variant-numeric: tabular-nums`, então colunas de valores "dançam" e ficam desalinhadas.
- **Recomendação:** escala de 7 passos em `rem` (12/13/14/16/20/26/32) e `tabular-nums` em todo valor numérico (QW-05).

### 5.3 Cor e contraste
- Há 163 hex únicos para 16 custom properties. Não existe camada semântica: `--color-positive` e `--color-text-muted`, por exemplo, não existem como tokens consumidos.
- O verde `#24d05a` é usado ao mesmo tempo para **acento de marca, item ativo, ganho, "Forte compra" e botão primário**. Quando tudo é verde, o verde deixa de significar "ganho". Separe `accent` de `positive` (mesmo matiz é aceitável, mas com papéis explícitos) e nunca use vermelho/verde para algo que não seja ganho/perda.
- A paleta de gráfico cicla 6 cores por índice (`portfolioApi.ts` `chartColor`). Com 17 ativos, cores se repetem lado a lado e não se ligam a nada.
- Contrastes calculados:
  - `#747474`/`#000` = 4,5:1 (no limite).
  - `#747474`/`#121212` ≈ 4,0:1 (**falha**).
  - Proposta `#8f8f8f`/`#121212` ≈ 5,8:1.
  - `#ff5c5c`/`#121212` ≈ 6,2:1.

### 5.4 Espaçamento e grid
- Os tokens de espaçamento existem (`4…40px`), mas convivem com cerca de 1.198 literais `px` e 62 estilos inline (`width: 34, borderRadius: 6…`).
- Cards da lista usam 14px de altura de linha secundária e preenchimento vertical generoso. A densidade é baixa para 17+ ativos: cabem cerca de 8 por tela no desktop.

### 5.5 Componentes e estados
- **Primitivos existentes:** apenas `Button` e `Input`, de 12 e 7 linhas.
- **Ausentes:** Dialog, ConfirmDialog, Tabs, Toast, Tooltip, Table, MoneyInput, Badge, Skeleton, ErrorState, AssetAvatar.
- **Duplicações:**
  - O logo/avatar do ativo está implementado inline 5 vezes (`AssetCard`, `AssetDetailCard`, `RecommendationCard`, `SaleSuggestionCard`, `EligibleClassSection`, `GoalsPage`).
  - O mascaramento `'••••••'` aparece com comprimentos diferentes (4, 6 e 8 pontos).
- **Estados de componente:** `disabled` é visualmente fraco (botão "Próxima" desabilitado é quase igual ao normal no screenshot de movimentações). Não há estado `loading` padronizado nos botões.

### 5.6 Responsivo
- Breakpoints: 1050, 760, 640 e 385 px. No mobile:
  - O topo mostra o título da página e 3 ações.
  - A barra inferior tem 6 itens.
  - O simulador empilha o "Antes e depois" **depois** da lista, o que é correto.
- Ponto de atenção: a barra inferior fixa precisa de `padding-bottom` + `env(safe-area-inset-bottom)` no conteúdo e `scroll-padding-bottom` para não cobrir o foco (WCAG 2.4.11).

### 5.7 Densidade de informação
- **Desktop:** baixa na lista de ativos e alta no card de recomendação (3 motivos, score, estrelas, rótulo, valor e quantidade). Equilibre com uma **visão em tabela** opcional na Carteira para P1 (MT-12).

### 5.8 Comparação com sistemas de referência

| Referência | Prática aplicável | Situação atual |
|---|---|---|
| Material 3 | Barra de navegação com 3–5 destinos; tokens de cor por papel (primary/on-primary/surface-container) | 6 destinos; sem papéis |
| Apple HIG | Alvos de 44pt; Dynamic Type (escala relativa) | Alvos pequenos; px fixos |
| Atlassian DS | Tokens semânticos (`color.text.subtle`, `color.background.success`); mensagens de seção (Section Message) | Hex soltos; avisos ad hoc |
| Ant Design | `Statistic` com prefixo/sufixo e `precision` única; `Table` com ordenação e paginação padrão | Formatação ad hoc; listas `div` |
| Fluent 2 | Estados de foco consistentes; densidade *compact/comfortable* | Foco inconsistente; densidade fixa |

### 5.9 Lista consolidada (UI)

| ID | Problema | Sev. | Item |
|---|---|---|---|
| UI-01 | Fontes de 7–11px | Alta | QW-05 |
| UI-02 | Contraste *muted* insuficiente | Alta | QW-05 |
| UI-03 | Decimal com ponto | Alta | QW-01 |
| UI-04 | Sem tokens semânticos | Alta | MT-01 |
| UI-05 | Verde com múltiplos significados | Média | QW-04, MT-01 |
| UI-06 | Donut sem legenda e com cores cíclicas | Média | QW-08 |
| UI-07 | Estilos inline e avatar duplicado | Média | MT-02 |
| UI-08 | Ausência de `tabular-nums` | Média | QW-05 |
| UI-09 | Estado `disabled` pouco distinto | Média | MT-01 |
| UI-10 | Cabeçalho da Carteira sobrecarregado | Média | QW-07 |
| UI-11 | Antes/depois sem informação | Média | QW-08 |
| UI-12 | Mascaramento inconsistente | Baixa | QW-03 |

---

## 6. Auditoria Técnica

### 6.1 Frontend (React 19, Vite 8, TanStack Query 5, Zustand 5, React Router 7, Tailwind 4, Recharts 3)

| Tema | Diagnóstico | Sev. |
|---|---|---|
| Arquitetura e pastas | A separação `app/features/domain/services/state/shared` é boa. Porém `components/investment.tsx` (167 linhas, 17 kB) mistura 14 componentes de domínio; `components/` e `shared/components/` coexistem sem critério; `services/portfolioApi.ts` (905 linhas) junta HTTP, auth, DTOs, mapeadores e endpoints de 6 domínios | Alta |
| Formatação do código | JSX compactado em linhas de até 2.457 caracteres. Revisões, *diffs* e *blame* ficam inviáveis; não há Prettier | Alta |
| Componentização | Páginas com 6+ responsabilidades (`MarketAccountPage`: 13 `useState`, 3 queries, 2 mutations, 3 paginações; `MovementPage`: 359 linhas); componentes declarados dentro de arquivos de página | Alta |
| Estado do servidor | Há TanStack Query, mas não há fábrica de *query keys*. As invalidações são listas de strings (`for (const key of ['portfolio', 'portfolio-class-detail', ...])` em `PortfolioPages.tsx`); `SettingsPage` e `ContributionSimulatorPage` usam `useEffect`/`useState` em vez de Query/Mutation; `updatePortfolio` faz *optimistic update* manual sem *rollback* | Alta |
| Estado do cliente | O Zustand persiste preferências **e** filtros efêmeros (`search`, `classFilter`) **e** rascunhos de metas. `portfolioId` padrão `'1'` vem fixo. `migrate/partialize` contém lógica de negócio dependente de `import.meta.env.DEV` | Média |
| Fonte de dados | `usePortfolioData` muda a *query key* conforme a rota (`includeQuotes = !isAssetRoute`), o que fragmenta o cache e refaz 4 requisições ao entrar e sair da página de ativo | Média |
| Renderizações | `ContributionSettingsPage.updateCeiling` regrava o portfólio inteiro no cache **e** no store persistido a cada tecla; `setAssetPreference` dentro de `.map` (efeito colateral durante o *mapping*); cálculos de agregação refeitos a cada render sem `useMemo` em páginas com N ativos | Média |
| Listas | `VirtualAssetList` (TanStack Virtual) está correto para o número de ativos. Histórico paginado no servidor está correto | OK |
| Carregamento inicial | `OverviewPage` é importada de forma *eager* e puxa o chunk Recharts de 316 kB (93 kB gzip), dentro de `Suspense`, logo na primeira rota. O chunk `PageHeading` (72 kB) indica *vendor* compartilhado mal particionado | Média |
| Code splitting | Por rota, OK. `ContributionPages` e `PortfolioPages` agrupam 3 páginas cada | Baixa |
| Cache HTTP | O nginx não define `Cache-Control`: os *assets* com *hash* não são `immutable` e o `index.html` não é `no-cache` | Média |
| Erros | `request<T>` sem *timeout* e sem `AbortSignal`; `JSON.parse(...) as T` sem validação em tempo de execução; mensagens do backend sem mapeamento; sem *error boundary* por seção (há um por rota em `RouteContent`) | Média |
| Segurança | Tokens em `localStorage` (exfiltráveis via XSS); sem CSP, `X-Content-Type-Options`, `Referrer-Policy` ou `frame-ancestors`; refresh token de 7 dias | Alta |
| Testes | 76 unitários/componentes; 9 E2E num único arquivo; sem testes de acessibilidade (axe) e sem regressão visual (`toHaveScreenshot`) | Média |

### 6.2 Backend (Spring Boot 3.3.1, Java 21, JPA, Flyway, JWT/JJWT 0.12.6, Caffeine)

| Tema | Diagnóstico | Sev. |
|---|---|---|
| Arquitetura | Em camadas (`application/domain/infrastructure`), coerente. 4 serviços com mais de 300 linhas (`RebalanceService` 395, `PortfolioAnalyticsService` 364, `AssetSummaryService` 352, `MarketPortfolioService` 319) concentram regra de negócio e montagem de DTO | Média |
| Autorização | `@PreAuthorize` com verificação de posse em todos os serviços de carteira. `assign-role` protegido por ADMIN no serviço, mas não na camada web | OK / Baixa |
| Validação | `/auth/login`, `/auth/register` e `/auth/refresh` sem `@Valid`; `refresh` recebe `Map<String,String>` | Média |
| Abuso | Sem *rate limit* em login/registro; `resilience4j-ratelimiter` está no `pom.xml` e não é usado | Alta |
| Catálogo de tickers | `POST /v1/ticker/register` aceita qualquer `USER`, com categoria informada pelo cliente: um usuário pode classificar errado um ticker para todos | Média |
| Segredos | `docker-compose.yml:29` com fallback de `JWT_SECRET_KEY` fixo | Alta |
| Configuração | `spring.flyway.repair-on-migrate` inexistente (no-op) | Baixa |
| Dados de mercado | Dois caminhos: CotaTrack como biblioteca em processo (B3) e `BrapiClient` + CotaTrack REST para os EUA. `RestTemplate` com *timeouts* 3s/5s (bom). Sem *circuit breaker* no adaptador HTTP dos EUA | Média |
| Transparência de cotação | Sem cotação, `currentPrice = ZERO` (`AssetSummaryService.java:114`): o ativo vale R$ 0 e o patrimônio é subestimado; o DTO não informa o status da cotação | Crítica |
| Transações e I/O | `PortfolioSummaryService.getPortfolioSummary` é `@Transactional` (escrita) e, dentro da transação, faz chamadas HTTP **sequenciais por ativo** de fallback (brapi), além de `autoDiscoverTicker`, que pode **gravar** no catálogo durante um GET. Uma conexão do pool fica presa durante a latência externa (até 3s + 5s por chamada). Há `catch (Exception)` que engolem erros (linhas 95, 109, 210, 315, 347) | Alta |
| Observabilidade | Log JSON de acesso com correlação (bom). `/v1/health` exige autenticação; sem Actuator, sem *readiness* de banco/provedor, sem métricas | Média |
| Testes | Bons testes de integração em H2. Sem Testcontainers PostgreSQL (o README admite o limite) | Média |
| Plataforma | Spring Boot 3.3.x fora do suporte OSS; dependência `SNAPSHOT` do CotaTrack torna o build não reprodutível | Média |

### 6.3 CotaTrack
- **Pontos fortes:** orquestrador com *single-flight*, *batch*, *circuit breaker*, *rate limiter*, *stale cache*, Twelve Data com quota local e chave enviada no header.
- **Problemas:**
  - `ProviderOrchestrator` (638 linhas) e `TwelveDataQuoteProvider` (520) concentram responsabilidades.
  - *Holders* estáticos (`ProviderOrchestratorHolder`, `FxOrchestratorHolder`) convivem com beans Spring, o que dificulta testes e cria dois caminhos de acesso.
  - O modelo `Quote` mistura B3/EUA/histórico/dividendos num DTO cheio de *nullables*.
  - A API REST não tem autenticação nem CORS explícito.
  - `/api/diagnostics` público expõe estado de provedores e caches.
  - A rota B3 `GET /api/quote/{symbols}` não limita a quantidade de símbolos.
  - O módulo `rest` só entra no build com `-P with-rest`.
  - Spring Boot 3.3.2.
  - Os caches são por processo, o que é aceitável para a escala-alvo.
- **Risco de produto:** os termos de uso de TradingView/Yahoo (*scraping*) não estão validados (o próprio README alerta). É risco de continuidade. Documentar o plano de contingência (brapi pago/Twelve Data) antes de abrir para usuários externos.

### 6.4 DevOps e observabilidade
- No compose, o backend não tem `healthcheck` e o frontend depende apenas da ordem de subida.
- Não há telemetria de erros do frontend (exceções JS somem).
- Não há *web-vitals* nem *tracing* distribuído (o README admite).

---

## 7. Quick Wins

Têm alto impacto e baixo esforço, não mudam contratos de API e cada um cabe num PR pequeno.

| ID | Título | Problema → solução (resumo) | Prioridade | Complexidade |
|---|---|---|---|---|
| QW-01 | Formatação numérica única pt-BR | 42 `toFixed` + 27 `toLocaleString` → `shared/lib/format.ts` + regra ESLint | P0 | S |
| QW-02 | KPIs coerentes na Visão geral | Rótulos contraditórios/duplicados → glossário único + card "Alinhamento com metas" | P0 | S |
| QW-03 | Privacidade completa e sem textos de demo | Tooltip e quantidades vazam; "demonstração" em produção → `useMask()` e textos condicionais | P0 | S |
| QW-04 | Linguagem neutra no simulador | "Forte compra"/estrelas → "Prioridade alta/média/baixa", sem estrelas, aviso legal visível | P0 | S |
| QW-05 | Piso tipográfico e contraste | 7–11px, `#747474` → escala `rem` ≥12px, *muted* `#8f8f8f`, `tabular-nums`, alvos ≥24px | P0 | M |
| QW-06 | Diálogos acessíveis | `window.confirm`/`alert` → `ConfirmDialog` com `<dialog>` | P1 | S |
| QW-07 | Navegação consistente | Duplo ativo, 6 itens no mobile, rótulos divergentes, 5 botões na Carteira | P0 | S |
| QW-08 | Gráficos legíveis | Donut sem legenda, cores cíclicas, "100% alocado" → legenda, cor por classe, texto alternativo | P1 | S |
| QW-09 | Cabeçalhos HTTP do nginx | Sem CSP/cache → cabeçalhos de segurança + política de cache | P0 | S |
| QW-10 | Higiene de segurança do backend | `@Valid` em auth, remoção do JWT de fallback e da propriedade inválida | P0 | S |
| QW-11 | Feedback de salvamento | Autosave silencioso, mensagem de edição errada, metas perdidas → status + aviso de não salvo | P1 | S |
| QW-12 | Atrito de entrada | Redigitar senha, seletor com 1 carteira, valor de aporte "0" → login automático, pular seleção, `MoneyInput` | P0 | S |
| QW-13 | Guardas de divisão | `NaN%` em carteira vazia → funções `safeRatio` | P1 | S |
| QW-14 | Abas acessíveis e erro único em Metas | `role=tab` sem teclado; `role=alert` repetido | P1 | S |

---

## 8. Roadmap Priorizado

### 8.1 Melhorias de médio prazo

| ID | Problema | Solução | Benefício | Prior. | Compl. | Dependências | Riscos |
|---|---|---|---|---|---|---|---|
| MT-01 | CSS monolítico sem tokens | Tokens semânticos em `styles/tokens.css` via `@theme` do Tailwind 4; dividir `App.css` por feature; guarda com Stylelint | Consistência, tema futuro, contraste garantido | P1 | L | QW-05 | Regressões visuais (mitigar com screenshots) |
| MT-02 | Faltam primitivos de UI | `Dialog`, `ConfirmDialog`, `Tabs`, `Toast`, `DataTable`, `MoneyInput`, `AssetAvatar`, `StatusBadge`, `Skeleton`, `ErrorState`, `EmptyState` com CTA | Menos duplicação, a11y embutida | P1 | M | MT-01 (tokens) | API de componente instável no início |
| MT-03 | Código ilegível e componentes gigantes | Prettier, um componente por arquivo, decomposição de `investment.tsx`, `MarketAccountPage`, `MovementPage` | Revisão e manutenção | P0 (antes de tudo) | M | — | Conflitos de *merge* com trabalho paralelo |
| MT-04 | Camada de dados frágil | `queryKeys`, hooks por recurso, mutações padronizadas, `AbortSignal`, *timeout*, divisão de `portfolioApi.ts`, mapa de erros | Cache correto, menos bugs | P1 | L | MT-03 | Invalidações faltantes |
| MT-05 | Shell bloqueante, sem *data router* | `createBrowserRouter`, `errorElement` por rota, shell não bloqueante, validação de `portfolioId`, `useBlocker` | Resiliência, aviso de saída | P1 | M | MT-04 | Mudança de *bootstrap* do roteador |
| MT-06 | Conta Exterior fora do roteador | Rotas `/international/*`, seletor de conta como navegação, abertura explícita, reuso do assistente | Contexto persistente, *deep link* | P1 | L | MT-04, MT-05 | Paridade de funcionalidades |
| MT-07 | Cotação ausente ou antiga invisível | Backend expõe `quoteStatus` e `quoteObservedAt` por ativo e no agregado; UI mostra *badge* e "cotações de HH:MM" | Confiança | P0 | M | — | Contrato de API (aditivo) |
| MT-08 | A11y estrutural | Tabelas semânticas, foco ao navegar, *skip link*, `aria-live`, alvos, axe nos E2E | Conformidade AA | P1 | M | MT-02 | Mudança visual em listas |
| MT-09 | Segurança do backend | *Rate limit* em auth, governança do catálogo de tickers, Actuator, rotação de refresh token, ADMIN na web | Redução de abuso | P1 | M | — | Bloqueio indevido de usuários |
| MT-10 | Plataforma | Spring Boot 3.5.x nos dois backends, versão *release* do CotaTrack, Testcontainers | Suporte e reprodutibilidade | P2 | M | — | *Breaking changes* menores |
| MT-11 | CotaTrack exposto | Limite e validação de símbolos, *diagnostics* protegido, refatoração do orquestrador, fim dos *holders* estáticos | Segurança e manutenção | P2 | L | MT-10 | Regressão em *fallback* |
| MT-12 | IA duplicada e filtros persistidos | Carteira com sub-navegação (Distribuição/Concentração/Mapa de calor) e visão "Classes/Ativos"; Visão geral com Top 5; filtros na URL | Menos carga cognitiva | P2 | M | MT-05 | Hábito dos usuários atuais |

### 8.2 Melhorias estratégicas

| ID | Problema | Solução | Benefício | Prior. | Compl. | Dependências | Riscos |
|---|---|---|---|---|---|---|---|
| ST-01 | Novos usuários não descobrem o núcleo | Checklist de ativação (4 passos) + estados vazios com CTA | Ativação/retenção | P1 | M | MT-02 | Poluir a tela de quem já usa (dispensável) |
| ST-02 | O plano de aporte não vira registro | "Registrar compras do plano" em lote com preço executado editável | Fecha o ciclo central | P1 | L | MT-04, MT-07 | Duplicar movimentações (idempotência) |
| ST-03 | Sem histórico patrimonial | *Snapshot* diário (job) + gráfico de evolução + rentabilidade por período | Cumpre a promessa "acompanhe a evolução" | P2 | XL | MT-07, MT-10 | Custo de cotações históricas; consistência |
| ST-04 | Sessão vulnerável a XSS | Refresh token em cookie `HttpOnly; Secure; SameSite=Strict`, access token em memória, CSP estrita | Segurança | P1 | L | QW-09, MT-09 | CORS/cookies em dev |
| ST-05 | Sem observabilidade ponta a ponta | OpenTelemetry (back), relatório de erros e *web-vitals* (front), painéis | Operação | P2 | L | MT-09 | Volume de dados/privacidade |
| ST-06 | Carteira não aparece na URL | Rotas `/p/:portfolioId/...` + seletor de carteira na topbar | Multi-carteira real, *links* | P3 | L | MT-05 | Migração de URLs (redirects) |
| ST-07 | Proventos | **Decisão de produto pendente.** O CotaTrack já obtém dividendos; registrar proventos recebidos e o *yield on cost* é natural para investidores de FIIs | Retenção de P1 | P3 | XL | ST-03 | Escopo; não executar sem aprovação |

### 8.3 Sequenciamento (ondas)

| Onda | Itens | Saída verificável |
|---|---|---|
| 0 — Base e confiança | MT-03 (só o passo de formatação), QW-03, QW-04, QW-09, QW-10, QW-13, QW-07 | Diff de formatação sem mudança de comportamento; privacidade completa; cabeçalhos ativos |
| 1 — Fundação visual | QW-01, QW-05, QW-02, QW-08, MT-01 | Nenhum `toFixed` em TSX; nenhum `font-size` < 12px; tokens em uso |
| 2 — Primitivos e feedback | MT-02, QW-06, QW-11, QW-12, QW-14, MT-08 | axe sem violações sérias nas rotas principais |
| 3 — Dados e rotas | MT-04, MT-05, MT-07, MT-06, MT-12, restante de MT-03 | Conta Exterior com URL; shell resiliente; status de cotação visível |
| 4 — Plataforma | MT-09, MT-10, MT-11 | Boot 3.5; *rate limit*; CotaTrack protegido |
| 5 — Estratégico | ST-01, ST-02, ST-04, depois ST-03, ST-05, ST-06; ST-07 só com aprovação | — |

---

## 9. Especificação Completa para Implementação

### 9.0 Convenções obrigatórias para o executor
- **Repositórios:**
  - `FE` = `investment-app-frontend`
  - `BE` = `investment-app`
  - `CT` = `CotaTrack`
  - Caminhos relativos à raiz de cada repositório.
- **Um item por PR/commit.** Use Conventional Commits com o ID: `fix(ui): QW-01 formatação numérica pt-BR`.
- **Validação por repositório:**
  - **FE:** `npm run lint`, `npm run typecheck`, `npm test`, `npm run build` e, quando houver mudança de fluxo, `npm run test:e2e`.
  - **BE:** `.\mvnw.cmd -B test`.
  - **CT:** `mvn -B -P with-rest test`, excluindo os testes *live* conforme `docs/STOCKS.md` › *Validation*.
- **Não alterar contratos de API** exceto onde o item diz **"contrato aditivo"**. Campos novos são opcionais e retrocompatíveis.
- **Texto de UI** em pt-BR, com capitalização de frase ("Importar ativos", não "Importar Ativos").
- **Dependências novas permitidas:** `prettier` (MT-03), `@axe-core/playwright` (MT-08) e `stylelint` + `stylelint-config-standard` (MT-01). Qualquer outra exige justificativa no PR.
- **Ao concluir cada item:** marque o checklist deste documento e atualize `docs/FRONTEND-UX-WIREFRAMES.md` e `docs/FRONTEND-ARCHITECTURE.md` (FE) quando o item mudar um comportamento documentado.

---

### QW-01 — Formatação numérica única pt-BR

**Objetivo.** Todo número exibido segue `pt-BR`: vírgula decimal, ponto de milhar, sinal consistente e precisão por tipo. A formatação passa a ser responsabilidade de um único módulo.

**Arquivos impactados (FE).**
- `src/shared/lib/format.ts` (reescrever) e `src/shared/lib/format.test.ts`.
- `src/components/investment.tsx` (`PerformanceBadge`, `AllocationProgressBar`, `ClassCard`, `AssetCard`, `AssetDetailCard`, `RecommendationCard`, `SaleSuggestionCard`, `PortfolioComparison`).
- `src/components/donutChartVisual.tsx`.
- `src/features/**/pages/*.tsx`: `GoalsPage`, `PortfolioPages`, `ContributionPages`, `RebalancePage`, `MarketAccountPage`, `MarketPlanning`, `MovementPage`, `MovementsPage`, `HeatmapPage`, `ConcentrationPage`, `B3ImportPage`.
- `src/features/portfolio/portfolioMarkdown.ts`.
- `eslint.config.js`.

**Mudanças de UI.**
- `+10.82%` → `+10,82%`; `18.2 p.p.` → `18,2 p.p.`; `100.0% definido` → `100,0% definido`.
- Sinal negativo sempre como o hífen-menos produzido pelo `Intl` (`-6,79%`), nunca misturado com `−` (U+2212).

**Mudanças de UX.** Nenhuma mudança de comportamento. Os números ficam reconhecíveis pelo padrão brasileiro (Jakob).

**Mudanças técnicas.** Novo `format.ts`:

```ts
const LOCALE = 'pt-BR'
const cache = new Map<string, Intl.NumberFormat>()
const nf = (key: string, options: Intl.NumberFormatOptions) => {
  let formatter = cache.get(key)
  if (!formatter) { formatter = new Intl.NumberFormat(LOCALE, options); cache.set(key, formatter) }
  return formatter
}
export const MASK = '••••••'
type Opts = { hidden?: boolean; signed?: boolean }

export function formatCurrency(value: number | null | undefined, currency = 'BRL', { hidden, signed }: Opts = {}) {
  if (hidden) return MASK
  if (value == null || !Number.isFinite(value)) return '—'
  return nf(`c-${currency}-${signed}`, { style: 'currency', currency, signDisplay: signed ? 'exceptZero' : 'auto' }).format(value)
}
/** `value` em pontos percentuais (10.82 => "10,82%"). */
export function formatPercent(value: number | null | undefined, { digits = 2, signed = false }: { digits?: number; signed?: boolean } = {}) {
  if (value == null || !Number.isFinite(value)) return '—'
  return nf(`p-${digits}-${signed}`, { style: 'percent', minimumFractionDigits: digits, maximumFractionDigits: digits, signDisplay: signed ? 'exceptZero' : 'auto' }).format(value / 100)
}
export function formatPoints(value: number, digits = 1) {
  return `${nf(`pp-${digits}`, { minimumFractionDigits: digits, maximumFractionDigits: digits, signDisplay: 'exceptZero' }).format(value)} p.p.`
}
export function formatQuantity(value: number, { hidden }: Opts = {}) {
  return hidden ? '•••' : nf('q', { maximumFractionDigits: 8 }).format(value)
}
export const formatDate = (iso: string) => new Intl.DateTimeFormat(LOCALE, { dateStyle: 'short' }).format(new Date(iso))
export const formatDateTime = (iso: string) => new Intl.DateTimeFormat(LOCALE, { dateStyle: 'short', timeStyle: 'short' }).format(new Date(iso))
export { formatLocalIsoDate } from './date'
```

- Mova `formatLocalIsoDate` para `src/shared/lib/date.ts` sem alterar a implementação.
- Mantenha `formatPercentage` como *alias* `@deprecated` de `formatPercent` até o fim do item e depois remova-o.
- `formatDate` com data ISO sem hora (`2026-10-27`) precisa usar `new Date(\`${iso}T00:00:00\`)` para evitar deslocamento de fuso. Inclua teste.
- Regra ESLint em `eslint.config.js`, válida para `src/**/*.{ts,tsx}` exceto `src/shared/lib/**`:

```js
'no-restricted-syntax': ['error',
  { selector: "CallExpression[callee.property.name='toFixed']", message: 'Use formatPercent/formatPoints/formatQuantity de shared/lib/format.' },
  { selector: "CallExpression[callee.property.name='toLocaleString']", message: 'Use shared/lib/format.' },
],
```

**Critérios de aceitação.**
1. `grep -R "toFixed(\|toLocaleString(" src --include=*.tsx` não retorna nada fora de `shared/lib`.
2. `format.test.ts` cobre: `formatPercent(10.8234, {signed:true})` → `+10,82%`; `formatPercent(-6.79,{signed:true})` → `-6,79%`; `formatPoints(-1.46)` → `-1,5 p.p.`; `formatCurrency(1234.5)` → `R$ 1.234,50` (o espaço do `Intl` é U+00A0, normalize no teste); `formatCurrency(null)` → `—`; `formatCurrency(5, 'BRL', {hidden:true})` → `MASK`; `formatDate('2026-10-27')` → `27/10/2026`.
3. As capturas E2E da Visão geral e do Simulador não mostram nenhum número com ponto decimal.

**Checklist.**
1. Criar `date.ts` e o novo `format.ts`, com testes.
2. Substituir os usos componente a componente (começar por `investment.tsx`).
3. Substituir nas páginas.
4. Ativar a regra ESLint e corrigir o restante.
5. Atualizar os testes que comparam strings (`portfolioMarkdown.test.ts`, `MarketAccountPage.test.tsx`, `MovementsPage.test.tsx`, E2E).
6. Rodar lint, testes e build.

**Riscos de regressão.**
- Testes e E2E que comparam texto literal, e o espaço não separável do `Intl`.
- O Markdown exportado muda de formato. Isso é aceitável, mas registre no changelog do PR.

---

### QW-02 — KPIs coerentes na Visão geral

**Objetivo.** Cada métrica tem **um** nome, **uma** definição e aparece **uma** vez na Visão geral. A tela ganha um indicador do núcleo do produto: o alinhamento com as metas.

**Arquivos impactados (FE).**
- `src/features/overview/pages/OverviewPage.tsx`.
- Novo `src/shared/lib/glossary.ts`.
- `src/components/investment.tsx` (`SummaryCard` aceita `hint`).
- `src/App.css` (`.overview-hero`, `.summary-grid`).
- `src/features/portfolio/pages/PortfolioPages.tsx` e `MarketAccountPage.tsx` (rótulos).

**Glossário** (`glossary.ts`, usado em todos os rótulos e *tooltips*):

| Chave | Rótulo | Definição (tooltip) |
|---|---|---|
| `currentValue` | Patrimônio atual | Valor das posições pela última cotação disponível. |
| `invested` | Valor aplicado | Custo de aquisição das posições em aberto (preço médio × quantidade, com custos operacionais). |
| `result` | Resultado | Patrimônio atual menos valor aplicado. Considera apenas posições em aberto. |
| `weight` | Peso na carteira | Participação do ativo no patrimônio atual. |
| `targetGap` | Desvio das metas | Percentual do patrimônio que precisaria mudar de classe para atingir as metas. |

Antes de publicar a definição de "Resultado", **confirme em `BE` `application/service/summary/AssetSummaryService.java`** se vendas realizadas entram no cálculo e ajuste o texto ao comportamento real.

**Mudanças de UI.**
- **Hero:**
  - Rótulo "Patrimônio atual" + valor.
  - Linha secundária: `Resultado +R$ 3.621,63 (+10,82%) desde o início`, com seta ↑/↓ além da cor.
  - Coluna de metadados: "Valor aplicado" e "Classes".
  - Remova "Ativos na carteira", porque o centro do donut já mostra "17 ativos".
- **Linha de cards:** remova "Patrimônio atual" e "Resultado acumulado" (duplicados). Ficam:
  1. **Alinhamento com metas**: valor `Desvio de 12,4%`, detalhe "Maior desvio: Ações −8,1 p.p.", link para `/contributions/simulate`, CTA "Simular aporte".
  2. **Concentração**: card já existente.
  3. **Cotações**: "Atualizadas às 15:32", disponível depois de MT-07. Antes disso, omita o card.
- Cada rótulo de KPI ganha um ícone `CircleHelp` 14px com tooltip acessível. O tooltip deve abrir com foco e com *hover* e ter `aria-describedby`. Antes de MT-02, use `<abbr title>` como solução provisória.

**Mudanças de UX.**
- O cálculo do desvio fica em uma nova função pura `src/features/goals/alignment.ts`:

```ts
export function allocationGap(classes: Array<{ id: string; name: string; current: number; target: number }>) {
  const targetSum = classes.reduce((s, c) => s + c.target, 0)
  if (targetSum <= 0) return { status: 'no-targets' as const }
  if (Math.abs(targetSum - 100) > 0.01) return { status: 'partial' as const, targetSum }
  const gap = classes.reduce((s, c) => s + Math.abs(c.current - c.target), 0) / 2
  const worst = [...classes].sort((a, b) => Math.abs(b.current - b.target) - Math.abs(a.current - a.target))[0]
  return { status: 'ok' as const, gap, worst }
}
```

- O card responde a cada status:
  - `no-targets`: "Defina suas metas" → `/goals`.
  - `partial`: "Metas parciais (60,0% definido)" → `/goals`.
  - `ok`: desvio e CTA para o simulador.

**Critérios de aceitação.**
1. Nenhuma string "Patrimônio investido" ou "no período" no FE.
2. A Visão geral mostra o patrimônio atual exatamente uma vez.
3. Teste unitário de `allocationGap` cobre os 3 status, incluindo `current` 60/40 e `target` 50/50 → `gap = 10`.
4. Com `hidden`, os valores monetários são mascarados; o desvio (%) continua visível.

**Checklist.**
1. Criar `glossary.ts` e `alignment.ts`, com teste.
2. Refatorar o hero.
3. Substituir os cards.
4. Aplicar os rótulos do glossário em Carteira, ativo e Conta Exterior ("Investido" → "Valor aplicado").
5. Atualizar o E2E `overview filters and hides portfolio values`.

**Riscos de regressão.** Seletores E2E por texto; o layout do `summary-grid` com 2 ou 3 cards (use `grid-template-columns: repeat(auto-fit, minmax(240px, 1fr))`).

---

### QW-03 — Privacidade completa e remoção de textos de demonstração

**Objetivo.** Com "Ocultar valores" ativo, **nenhum** valor monetário ou quantidade aparece em nenhuma superfície (tooltips, Markdown, títulos, `aria-label`). Textos de demonstração aparecem apenas no modo mock.

**Arquivos impactados (FE).**
- Novo `src/shared/hooks/usePrivacy.ts`.
- `src/components/donutChartVisual.tsx` e `src/components/investment.tsx`.
- `MarketAccountPage.tsx`, `MarketPlanning.tsx`, `HeatmapPage.tsx`, `ConcentrationPage.tsx`, `RebalancePage.tsx`, `ContributionPages.tsx`, `MovementsPage.tsx`, `PortfolioPages.tsx`, `SettingsPage.tsx`.
- `src/features/portfolio/portfolioMarkdown.ts`.
- `vite.config.ts` e `src/vite-env.d.ts` (crie se não existir).

**Mudanças técnicas.**

```ts
// usePrivacy.ts
export function usePrivacy() {
  const hidden = useInvestmentStore((s) => s.hideValues)
  return {
    hidden,
    money: (v: number | null | undefined, currency = 'BRL', signed = false) => formatCurrency(v, currency, { hidden, signed }),
    qty: (v: number) => formatQuantity(v, { hidden }),
  }
}
```

- **Donut:** passe `hidden` para `DonutChartVisual`. Com `hidden && valueFormat === 'currency'`, o *formatter* do tooltip retorna a **participação percentual** (`formatPercent(value / total * 100, {digits:1})`), nunca R$.
- **Quantidades:** mascare em `AssetCard` (`(150)` → `(•••)`), `AssetDetailCard` (`Quantidade`), `RecommendationCard`/`SaleSuggestionCard` (`83 × R$ 32,73` → `••• × ••••••`), no histórico de movimentações e na Conta Exterior.
- **Markdown:** "Copiar em Markdown" com `hidden` ativo abre `ConfirmDialog` (QW-06): "Os valores estão ocultos. Copiar sem valores?" Opções: "Copiar sem valores" e "Cancelar". `buildPortfolioMarkdown(portfolio, { hidden })` deve omitir R$ e quantidades.
- **Textos de demonstração:**
  - `AssetPage`: renderize a nota "dados ilustrativos" só quando `dataMode === 'mock'`.
  - `AssetDetailCard`: remova `MetricRow "Origem"`.
  - `SettingsPage` › Sobre: "Versão" = `__APP_VERSION__`, definido em `vite.config.ts` com `define: { __APP_VERSION__: JSON.stringify(process.env.npm_package_version) }` e declarado em `vite-env.d.ts`. Troque "Atualização dos dados: Manual" por "Cotações: atualizadas ao abrir o app e ao tocar em Atualizar".
- **Máscara única:** use `MASK` em todos os pontos; remova as strings com 4 e 8 pontos.

**Critérios de aceitação.**
1. Novo teste de componente: com `hideValues=true`, renderize a Visão geral, a página de ativo e o Simulador mock; nenhum texto deve casar com `/R\$\s?\d/` nem com quantidades.
2. Teste do *formatter* do donut com `hidden`.
3. Em modo API, a página de ativo não contém "ilustrativos".

**Checklist.** Hook → donut → componentes compartilhados → páginas → Markdown → textos de demonstração → testes.

**Riscos de regressão.** O tooltip deixa de mostrar R$ quando oculto (é intencional). Testes de snapshot de texto.

---

### QW-04 — Linguagem neutra e transparente no simulador

**Objetivo.** O simulador comunica **prioridade segundo as metas do próprio usuário**, não recomendação de compra. O aviso legal fica visível antes da decisão.

**Arquivos impactados.**
- FE: `src/components/investment.tsx` (`RecommendationBadge`, `RecommendationCard`), `src/features/contributions/pages/ContributionPages.tsx`, `src/App.css` (`.recommendation-badge.*`, `.score-stars`).
- BE: procure textos voltados ao usuário com `rg -n "compra|Compra|STRONG_BUY|consultoria" src/main` (em especial `application/service/recommendation/*` e o *disclaimer* de `SuggestionService`). Altere apenas **strings**, nunca o enum `recommendationLevel` (é contrato).

**Mudanças de UI.**
- **Mapeamento:** `STRONG_BUY` → "Prioridade alta"; `MODERATE_BUY` → "Prioridade média"; `NEUTRAL` → "Prioridade baixa"; `LOW_PRIORITY` → "Prioridade mínima".
- **Cores:** paleta neutra (informativa), **sem verde nem vermelho**. Alta = `--color-info` sólido; média = `--color-info` 60%; baixa e mínima = `--color-text-muted` com borda. Cada nível tem um ícone de barras (`SignalHigh`/`SignalMedium`/`SignalLow` do lucide), para não depender de cor.
- **Score:** remova as estrelas. Exiba `84` com legenda `de 100` e uma barra horizontal fina (`<meter min=0 max=100 value=84>` estilizado).
- **Textos:**
  - Eyebrow "MOTOR INTELIGENTE" → "CRITÉRIOS: SUAS METAS E PREÇOS TETO"; título "Prioridades sugeridas" → "Prioridades para este aporte".
  - Remova a coluna do índice "01/02". A ordem já transmite o ranking; use `<ol>` (MT-08).
- **Aviso legal:** mova-o para logo abaixo do painel do valor, com `font-size` ≥ 13px e ícone `ShieldCheck`, mais um `<details>` "Como a sugestão é calculada". O `<details>` explica, em linguagem simples, os 3 critérios (distância da meta, distância do preço teto e queda diária) e informa que os pesos são definidos globalmente. Leia os pesos em `BE application.properties` (`investize.recommendation.*`) só para escrever o texto; não os exponha via API neste item.

**Mudanças de UX.** Menos codificações redundantes (Hick); o significado não depende de cor (WCAG 1.4.1); a expectativa fica corretamente definida.

**Critérios de aceitação.**
1. Nenhuma ocorrência de "Forte compra", "Compra moderada" ou "estrelas" no FE.
2. O badge tem texto + ícone, e o contraste do texto é ≥ 4,5:1.
3. O aviso legal fica visível sem rolagem após calcular, no desktop 1280×720.
4. Os testes `recommendationEngine.test.ts` e o E2E do simulador estão atualizados.

**Checklist.** Badge → card → página → CSS → textos do BE → testes.

**Riscos de regressão.** E2E com seletor "Forte compra"; textos de `explanation` vindos do BE.

---

### QW-05 — Piso tipográfico, contraste, números tabulares e alvos

**Objetivo.** Nenhum texto abaixo de 12px, contraste AA em todas as superfícies, números alinhados e alvos interativos ≥ 24×24px (44×44 no mobile).

**Arquivos impactados (FE).** `src/index.css`, `src/App.css`, `src/components/investment.tsx` (estilos inline) e novo `src/styles/tokens.css`, importado em `index.css` antes de `App.css`.

**Mudanças técnicas.** Use o Tailwind 4 `@theme`: as variáveis viram utilitários e continuam disponíveis como CSS vars.

```css
/* src/styles/tokens.css */
@theme {
  --font-size-xs: 0.75rem;   /* 12 — mínimo absoluto */
  --font-size-sm: 0.8125rem; /* 13 */
  --font-size-md: 0.875rem;  /* 14 — corpo */
  --font-size-lg: 1rem;      /* 16 */
  --font-size-xl: 1.25rem;   /* 20 */
  --font-size-2xl: 1.625rem; /* 26 */
  --font-size-3xl: 2rem;     /* 32 */
  --color-bg: #000000;
  --color-surface-1: #0b0b0b;
  --color-surface-2: #121212;
  --color-surface-3: #1a1a1a;
  --color-border: #2a2a2a;
  --color-text: #ffffff;
  --color-text-secondary: #b3b3b3; /* 9,2:1 em #121212 */
  --color-text-muted: #8f8f8f;     /* 5,8:1 em #121212 */
  --color-accent: #24d05a;
  --color-on-accent: #000000;
  --color-positive: #24d05a;
  --color-negative: #ff5c5c;       /* 6,2:1 em #121212 */
  --color-warning: #ff9f1c;
  --color-info: #4ea1ff;
  --color-focus: #8ab4ff;
  --radius-sm: 6px; --radius-md: 10px; --radius-lg: 14px;
}
```

- **Fontes:** em `App.css`, substitua todo `font-size: (7|8|9|10|11)px` por `var(--font-size-xs)` e `12px` por `var(--font-size-xs)`. Nos *eyebrows* (texto em caixa alta), use `--font-size-xs` com `letter-spacing: .08em` e `font-weight: 600`.
- **Cores:** substitua `#747474`, `#777`, `#888` e similares por `var(--color-text-muted)`, e `#a0a0a0`/`#b3b3b3` por `var(--color-text-secondary)`.
- **Números tabulares:** adicione `.tabular, .summary-value, .asset-numbers, .recommendation-value, .metric-row strong, td.num { font-variant-numeric: tabular-nums; }`.
- **Alvos:** `.link-button, .icon-button, .btn-icon { min-width: 24px; min-height: 24px; }` e, em `@media (max-width: 760px)`, `min-height: 44px` para `.mobile-nav a, button`.
- **Estilos inline:** em `investment.tsx`, remova `style={{ color: '#777', fontSize: '10px' }}` e `style={{ ... color: '#888' }}` e troque-os por classes (`.asset-weight`, `.asset-name`).
- **Peso do ativo:** passa a ter rótulo visível ("13,80% da carteira").

**Critérios de aceitação.**
1. `rg "font-size:\s*([0-9]|1[01])px" src` retorna vazio.
2. `rg "#747474|#777\b|#888\b" src` retorna vazio.
3. axe (MT-08) sem violações `color-contrast` nas rotas Visão geral, Carteira, Metas e Simulador. Até MT-08, valide manualmente com o DevTools.
4. Capturas a 385px e a 1280px sem *overflow* horizontal (`document.documentElement.scrollWidth <= innerWidth`).

**Checklist.**
1. Criar e importar `tokens.css`.
2. Fazer as substituições mecânicas de tamanho e de cor.
3. Remover os estilos inline do `AssetCard`.
4. Aplicar `tabular-nums` e os alvos mínimos.
5. Revisar visualmente as 4 rotas em 3 larguras (385, 760, 1280).
6. Atualizar as capturas de referência.

**Riscos de regressão.** Quebras de linha e truncamentos em cards densos (recomendação, comparação). Use `text-overflow: ellipsis` com `title` só em nomes, nunca em valores.

---

### QW-06 — Diálogos de confirmação acessíveis

**Objetivo.** Substituir `window.confirm` e `alert()` por um `ConfirmDialog` acessível e com a identidade do app. Ações irreversíveis passam a ter confirmação forte.

**Arquivos impactados (FE).**
- Novo `src/shared/components/ConfirmDialog.tsx` e o teste correspondente.
- `MarketAccountPage.tsx:162` (excluir movimentação).
- `SettingsPage.tsx:63` (excluir carteira).
- `PortfolioPages.tsx:35` (`alert` ao copiar).
- `App.css` (`.dialog`).

**Mudanças técnicas.** Use `<dialog>` nativo com `showModal()`. Ele já traz *focus trap*, fundo inerte e fechamento com Esc.

```tsx
export function ConfirmDialog({ open, title, description, confirmLabel, tone = 'default', requireText, pending, onConfirm, onCancel }: {
  open: boolean; title: string; description: ReactNode; confirmLabel: string; tone?: 'default' | 'danger'
  requireText?: string; pending?: boolean; onConfirm: () => void; onCancel: () => void
}) {
  const ref = useRef<HTMLDialogElement>(null)
  const [typed, setTyped] = useState('')
  useEffect(() => { const d = ref.current; if (!d) return; if (open && !d.open) d.showModal(); if (!open && d.open) d.close() }, [open])
  const id = useId()
  return <dialog ref={ref} className="dialog" aria-labelledby={`${id}-t`} aria-describedby={`${id}-d`} onCancel={(e) => { e.preventDefault(); if (!pending) onCancel() }}>
    <h2 id={`${id}-t`}>{title}</h2><div id={`${id}-d`}>{description}</div>
    {requireText && <label>Digite <strong>{requireText}</strong> para confirmar<Input autoFocus value={typed} onChange={(e) => setTyped(e.target.value)} /></label>}
    <div className="dialog-actions">
      <Button variant="ghost" onClick={onCancel} disabled={pending} autoFocus={!requireText}>Cancelar</Button>
      <Button className={tone === 'danger' ? 'danger' : undefined} disabled={pending || (requireText !== undefined && typed.trim() !== requireText)} onClick={onConfirm}>{pending ? 'Aguarde…' : confirmLabel}</Button>
    </div>
  </dialog>
}
```

**Mudanças de UX.**
- **Excluir movimentação:** título "Excluir movimentação?"; descrição "Compra de 10 AAPL em 27/10/2026. A posição e o preço médio serão recalculados."; botão "Excluir" em tom *danger*. O foco inicial fica em "Cancelar".
- **Excluir carteira:** `requireText = nome da carteira`. Ao excluir a última carteira, navegue para `/login` no passo "Criar carteira", sem mostrar "Continuar para as carteiras", e com o aviso "Carteira excluída".
- **Copiar Markdown:** sucesso mostra "Copiado" no próprio botão (já existe). Falha vira mensagem inline `role="status"` "Não foi possível copiar. Seu navegador bloqueou o acesso à área de transferência."
- **Botão *danger*:** crie a variante `danger` no `Button` (`--color-negative` no texto e na borda) e remova o `style={{ color: '#ef4444' ... }}` de `SettingsPage`.

**Critérios de aceitação.**
1. `rg "window\.confirm|[^.]alert\(" src` retorna vazio.
2. Teste: Esc fecha e chama `onCancel`; o botão de confirmar fica desabilitado até o texto ser digitado exatamente.
3. O foco volta ao gatilho ao fechar. Guarde `document.activeElement` antes de abrir e restaure-o no `close`.

**Checklist.** Componente com testes → variante *danger* → substituir os 3 usos → E2E de exclusão de movimentação (`MarketAccountPage.test.tsx` usa `window.confirm` mockado; atualize).

**Riscos de regressão.** jsdom não implementa `showModal`. Adicione um *polyfill* em `src/test/setup.ts`: `HTMLDialogElement.prototype.showModal ??= function () { this.open = true }` e equivalente para `close`.

---

### QW-07 — Navegação consistente e cabeçalho da Carteira enxuto

**Objetivo.** Exatamente um item ativo, rótulos definidos em um só lugar, no máximo 5 destinos no mobile e um cabeçalho da Carteira com no máximo 2 ações visíveis.

**Arquivos impactados (FE).**
- `src/app/navigation.ts`.
- `src/app/layout/AppShell.tsx`.
- `src/features/portfolio/pages/PortfolioPages.tsx`.
- `src/features/portfolio/pages/MovementsPage.tsx` (breadcrumb).
- Novo `src/shared/components/OverflowMenu.tsx`.
- `App.css`.

**Mudanças técnicas.**
- `NavigationItem` ganha `shortLabel` e `mobile: boolean`:

```ts
{ to: '/overview', label: 'Visão geral', shortLabel: 'Início', mobile: true, ... },
{ to: '/portfolio', label: 'Carteira', shortLabel: 'Carteira', mobile: true, ... },
{ to: '/portfolio/movements', label: 'Movimentações', shortLabel: 'Movimentações', mobile: true, ... },
{ to: '/goals', label: 'Metas', shortLabel: 'Metas', mobile: true, ... },
{ to: '/contributions', label: 'Aportes', shortLabel: 'Aportes', mobile: true, ... },
{ to: '/settings', label: 'Configurações', shortLabel: 'Configurações', mobile: false, ... },
```

- No `AppShell`, remova o mapeamento de rótulos inline. Use `className={() => cn('nav-link', item.isActive(location.pathname) && 'active')}` (forma função, que impede o `active` automático) e passe `aria-current={item.isActive(pathname) ? 'page' : undefined}`. Remova o `<span className="sr-only">, seção atual</span>`, porque `aria-current` já anuncia.
- **Mobile:** o avatar da topbar vira botão de menu com "Configurações", "Ocultar valores" e "Sair". Use `OverflowMenu`: botão com `aria-haspopup="menu"`, `aria-expanded` e lista `role="menu"` com setas, Esc e fechamento ao clicar fora.
- **Breadcrumb de Movimentações:** como é um item de topo, remova o breadcrumb "Carteira ›" de `MovementsPage`.
- **Cabeçalho da Carteira:**
  - Ações visíveis: "Importar ativos" (secundária) e `OverflowMenu` "Mais" com "Copiar em Markdown".
  - "Concentração" e "Mapa de calor" passam a ser abas de sub-navegação logo abaixo do `PageHeading`: `<nav aria-label="Análises da carteira">` com `NavLink`s para Distribuição (`/portfolio`), Concentração e Mapa de calor. Concentração e Mapa de calor recebem o mesmo componente de sub-navegação.
  - Remova "+ Nova movimentação", que já existe na topbar.

**Critérios de aceitação.**
1. Em `/portfolio/movements`, só "Movimentações" tem `aria-current="page"`. Inclua um teste de `navigation.ts` + `AppShell` cobrindo `/portfolio`, `/portfolio/movements`, `/portfolio/PETR4`, `/assets/PETR4` e `/portfolio/heatmap`.
2. A barra mobile tem 5 itens; Configurações fica acessível pelo menu do avatar.
3. Rótulos idênticos entre desktop e mobile, exceto "Início" (`shortLabel`).

**Checklist.** `navigation.ts` → `AppShell` (desktop) → `AppShell` (mobile + menu) → sub-navegação da Carteira → breadcrumbs → testes → capturas.

**Riscos de regressão.** Seletores E2E com "Ajustes" e "Movimentos"; usuários habituados a Configurações na barra mobile.

---

### QW-08 — Gráficos legíveis e acessíveis

**Objetivo.** Todo donut tem legenda, cores estáveis com significado, alternativa textual e centro informativo.

**Arquivos impactados (FE).** `src/components/investment.tsx` (`AllocationDonutChart`, `PortfolioDonutChart`, `PortfolioComparison`), `src/components/donutChartVisual.tsx`, `src/services/portfolioApi.ts` (`chartColor`), `OverviewPage.tsx`, `PortfolioPages.tsx` (`ClassDetailPage`) e `App.css`.

**Mudanças de UI.**
- **Visão geral:** o donut passa a mostrar **classes** (no máximo 7, com a cor da classe vinda de `CLASS_META`), em vez de 17 ativos. O centro mostra "17 ativos · 7 classes". Uma legenda abaixo (ou ao lado, no desktop) lista nome, `formatPercent` e um quadrado de cor.
- **Detalhe da classe:** usa os ativos da classe, no máximo 8 fatias; o restante vira "Outros". A paleta categórica segue a ordem decrescente de valor, com 8 cores distinguíveis com segurança para daltônicos (por exemplo, Okabe-Ito adaptado ao fundo escuro): `#4ea1ff #ff9f1c #24d05a #c154e8 #40c4d8 #ffd23f #ff7aa2 #9aa0a6`. Remova o `chartColor` por índice de `mapPortfolioDtos`.
- **"Antes e depois":**
  - O centro dos dois donuts mostra o **desvio das metas**, com `allocationGap` (QW-02): "Desvio 12,4%" → "Desvio 6,1%".
  - As barras de comparação ganham um marcador da meta (reuse `AllocationProgressBar`).
  - Com metas parciais, o centro mostra "—" e uma nota "Defina 100% das metas para medir o desvio".

**Mudanças técnicas.**
- `AllocationDonutChart` recebe `ariaLabel` obrigatório e renderiza `<figure role="img" aria-label={ariaLabel}>`, por exemplo "Distribuição por classe: Ações 46,1%, FIIs 18,0%…".
- Renderize também uma `<table className="sr-only">` com os dados, de modo que leitores de tela tenham os valores tabulados.
- `DonutChartVisual` aceita `hidden` (QW-03) e `total`.

**Critérios de aceitação.**
1. Na Visão geral, o donut tem ≤ 7 fatias e uma legenda visível.
2. axe sem violação de `role-img-alt`.
3. "Antes e depois" mostra valores diferentes no centro quando o aporte muda a distribuição.

**Checklist.** Paleta e `CLASS_META` → componente com legenda e alternativa → Visão geral → Classe → Comparação → testes.

**Riscos de regressão.** Perda da visão "por ativo" no donut da Visão geral. A lista de ativos permanece logo abaixo; a decisão é intencional.

---

### QW-09 — Cabeçalhos de segurança e cache no nginx

**Objetivo.** Proteger contra XSS, *clickjacking* e *MIME sniffing*, e servir os *assets* com cache correto.

**Arquivos impactados (FE).** `nginx.conf` e `Dockerfile` (se for preciso copiar outro arquivo).

**Mudanças técnicas.**

```nginx
server {
    listen 80;
    server_name _;
    server_tokens off;
    gzip on; gzip_types text/css application/javascript application/json image/svg+xml;

    add_header Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; connect-src 'self'; font-src 'self' data:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'" always;
    add_header X-Content-Type-Options "nosniff" always;
    add_header Referrer-Policy "strict-origin-when-cross-origin" always;
    add_header Permissions-Policy "camera=(), microphone=(), geolocation=()" always;
    add_header Cross-Origin-Opener-Policy "same-origin" always;

    location /api/ { ...como hoje... }

    location /assets/ {
        root /usr/share/nginx/html;
        add_header Cache-Control "public, max-age=31536000, immutable" always;
        try_files $uri =404;
    }
    location / {
        root /usr/share/nginx/html;
        add_header Cache-Control "no-cache" always;
        try_files $uri $uri/ /index.html;
    }
}
```

- **Atenção:** `add_header` dentro de um `location` **anula** os herdados do `server`. Repita os cabeçalhos de segurança nos blocos `location` ou use um `include /etc/nginx/snippets/security-headers.conf;` em cada bloco (recomendado).
- `img-src https:` é necessário porque os logos vêm de domínios externos (`logourl`). Liste os domínios reais quando forem conhecidos.
- `style-src 'unsafe-inline'` é exigido pelos `style={{}}` do React e pelo Recharts. Revise após MT-01/MT-02.
- **HSTS** só se o TLS terminar neste nginx. Caso contrário, configure no *proxy* de borda e documente no README.

**Critérios de aceitação.**
1. `docker compose up` seguido de `curl -sI http://localhost:<porta>/` mostra CSP, `nosniff` e `Cache-Control: no-cache`.
2. `curl -sI .../assets/<arquivo>.js` mostra `immutable`.
3. A aplicação carrega sem erros de CSP no console (Visão geral, Simulador, Mapa de calor).

**Riscos de regressão.** Logos bloqueados (ajuste `img-src`); Recharts com estilos inline.

---

### QW-10 — Higiene de segurança do backend

**Objetivo.** Validar a entrada de autenticação, remover o segredo padrão e remover a configuração enganosa.

**Arquivos impactados (BE).**
- `infrastructure/web/AuthController.java`.
- `application/dto/request/UserLoginRequest.java` e `UserRegisterRequest.java`.
- Novo `application/dto/request/RefreshTokenRequest.java`.
- `docker-compose.yml` e `src/main/resources/application.properties`.
- `README.md` e testes em `AuthIntegrationTests`.

**Mudanças técnicas.**
- **DTOs:**
  - `UserRegisterRequest`: `@NotBlank @Size(min=3,max=100) name`, `@NotBlank @Email @Size(max=254) email`, `@NotBlank @Size(min=8,max=128) password`. Alinhe o FE: `minLength={8}` e a dica "Mínimo de 8 caracteres".
  - `UserLoginRequest`: `@NotBlank @Email email`, `@NotBlank @Size(max=128) password`.
  - `RefreshTokenRequest(@NotBlank String refreshToken)` substitui o `Map<String,String>`. O JSON `{ "refreshToken": "..." }` é o mesmo, então o contrato não muda.
- **Controller:** `@Valid @RequestBody` nos 3 endpoints.
- **`docker-compose.yml`:**
  - `JWT_SECRET_KEY: ${JWT_SECRET_KEY:?Defina JWT_SECRET_KEY (ex.: openssl rand -base64 48)}`.
  - `POSTGRES_PASSWORD`/`JDBC_DATABASE_PASSWORD`: `${POSTGRES_PASSWORD:?...}`.
  - Atualize `scripts/Setup-Local.ps1` para gerar esses valores no `.env.local`, se ainda não fizer isso.
- **`application.properties`:** remova `spring.flyway.repair-on-migrate=true`.
- **Defesa em profundidade:** em `SecurityConfig`, `requestMatchers(HttpMethod.POST, "/auth/assign-role").hasRole("ADMIN")`.

**Critérios de aceitação.**
1. `POST /auth/register` com senha de 7 caracteres retorna 400 `VALIDATION_FAILED`.
2. `docker compose config` falha sem `JWT_SECRET_KEY`.
3. Os testes existentes passam. Novo teste: registro inválido retorna 400; `assign-role` com `USER` retorna 403.

**Riscos de regressão.**
- Usuários existentes com senha de 6–7 caracteres não são afetados no login: o `@Size` de login vale apenas para o máximo.
- O ambiente local exige a variável (documente no README).

---

### QW-11 — Feedback de salvamento e alterações não salvas

**Objetivo.** O usuário sempre sabe se a alteração foi salva, está salvando ou falhou.

**Arquivos impactados (FE).**
- `ContributionPages.tsx` (`ContributionSettingsPage`, `EligibleClassSection`).
- `GoalsPage.tsx`.
- `MarketAccountPage.tsx`.
- Novo `src/shared/components/SaveStatus.tsx`.
- Novo `src/shared/hooks/useUnsavedChangesWarning.ts`.

**Mudanças de UI/UX.**
- **`SaveStatus`:** componente `role="status" aria-live="polite"` com os estados `idle` (nada), `saving` ("Salvando…" + spinner), `saved` ("Salvo às 14:32") e `error` ("Não foi possível salvar" + botão "Tentar novamente").
- **Preço teto:**
  - O `onChange` atualiza **apenas o estado local da linha**: não mexe no cache nem no store.
  - Salva no `onBlur` ou ao pressionar Enter, se o valor mudou.
  - `SaveStatus` por linha.
  - Remova o `setAssetPreference` no modo API, que hoje grava no `localStorage` a cada tecla.
- **Elegibilidade:** o toggle mostra `SaveStatus` no cabeçalho da classe e, se falhar, faz *rollback* do estado local. O "Concluir" do cabeçalho vira "Voltar para Aportes".
- **Metas:**
  - Se há rascunho diferente do servidor, mostre o chip "Alterações não salvas" ao lado do botão. O botão "Salvar metas" fica primário só quando há alterações.
  - `useUnsavedChangesWarning(dirty)` registra `beforeunload`. O bloqueio de navegação interna (`useBlocker`) fica para MT-05, porque exige *data router*.
- **Conta Exterior:** a mensagem de sucesso diz "Movimentação registrada" ao criar e "Movimentação atualizada" ao editar. Guarde `lastAction` no `onSuccess`.

**Critérios de aceitação.** Testes de componente: editar o teto e sair do campo mostra "Salvando…" e depois "Salvo"; um erro mostra "Tentar novamente" e o valor volta ao anterior. Metas sujas exibem o chip.

**Riscos de regressão.** Perda do *optimistic update* imediato na lista. Aceitável, porque a lista é a mesma linha editada.

---

### QW-12 — Atrito de entrada (cadastro, carteira, valor do aporte)

**Objetivo.** Reduzir passos na J1 e na J5 e evitar erros de digitação monetária.

**Arquivos impactados (FE).**
- `src/features/auth/pages/AuthPage.tsx`.
- `src/app/context/AuthProvider.tsx` (se `signUp` não fizer login).
- `src/components/investment.tsx` (`ContributionSimulator`).
- `ContributionPages.tsx` (`ContributionSimulatorPage`).
- Novo `src/shared/components/MoneyInput.tsx`.
- Novo `src/shared/lib/parseMoney.ts`.

**Mudanças de UX.**
- **Cadastro:** depois de `signUp` com sucesso, chame `signIn(email, password)` automaticamente e siga para `loadAvailablePortfolios()`.
- **Escolha de carteira:**
  - Exatamente 1 carteira: chame `enterPortfolio` direto.
  - 0 carteiras: mostre só o formulário "Criar carteira", com o título "Vamos criar sua primeira carteira".
  - 2 ou mais: mostre o seletor atual.
- **Simulador:**
  - O valor inicial é `''`, com placeholder "0,00", em vez de `0`.
  - O painel vira `<form onSubmit>`, então Enter calcula.
  - Atalhos "+ R$ 500", "+ R$ 1.000" e "+ R$ 5.000" somam ao valor, como *chips* `type="button"`.
  - Remova "Atualizar sugestão" do `PageHeading`. Depois de calcular, o botão do painel passa a "Recalcular".
- **`MoneyInput`:**
  - `inputMode="decimal"`, `type="text"`, prefixo do símbolo da moeda.
  - Aceita `6000`, `6.000`, `6.000,50` e `6000,5`.
  - Formata no *blur* (`6.000,50`) e emite `number | null` via `parseMoney`.

```ts
export function parseMoney(raw: string): number | null {
  const cleaned = raw.replace(/[^\d,.-]/g, '').trim()
  if (!cleaned) return null
  const normalized = cleaned.includes(',') ? cleaned.replace(/\./g, '').replace(',', '.') : cleaned.replace(/\.(?=\d{3}(\D|$))/g, '')
  const value = Number(normalized)
  return Number.isFinite(value) ? value : null
}
```

- Teste `parseMoney` com `'6000'`→6000, `'6.000'`→6000, `'6.000,50'`→6000.5, `'6000,5'`→6000.5, `'1.5'`→1.5, `''`→null e `'abc'`→null.
- Reuse `MoneyInput` em `MarketAccountPage` (preço e custos), `MovementPage` (preço e custos), preço teto e `RebalancePage` (valor de saque).

**Critérios de aceitação.**
1. E2E: cadastro leva à Visão geral com no máximo 1 ação adicional (criar a primeira carteira).
2. E2E: login com 1 carteira leva direto à Visão geral.
3. No simulador, digitar "6.000" e pressionar Enter calcula.

**Riscos de regressão.** Os testes E2E de login dependem do passo de seleção; ajuste-os. O `type="text"` perde as setinhas nativas (é intencional).

---

### QW-13 — Guardas de divisão e números inválidos

**Objetivo.** Nunca exibir `NaN`, `Infinity` ou `-0`.

**Arquivos impactados (FE).** Novo `src/shared/lib/math.ts`, `ContributionPages.tsx` (`afterValues`), `GoalsPage.tsx` (participação atual na classe), `PortfolioPages.tsx`, `MarketAccountPage.tsx` e `investment.tsx` (`AssetCard`).

**Mudanças técnicas.** `export const safeRatio = (n: number, d: number) => (d > 0 && Number.isFinite(n) ? n / d : 0)` e `export const pct = (n: number, d: number) => safeRatio(n, d) * 100`. Substitua todas as divisões por total/valor investido.

**Critérios de aceitação.** Teste: carteira com 0 ativos no Simulador mock renderiza sem `NaN`. Busque `NaN` no DOM em um teste de componente das páginas Simulador e Metas com carteira vazia.

**Riscos de regressão.** Nenhum relevante.

---

### QW-14 — Abas acessíveis e mensagem de erro única em Metas

**Objetivo.** Abas seguem o padrão WAI-ARIA (setas, Home/End, `tabpanel`), e o erro de validação é anunciado uma vez, sem *spam*.

**Arquivos impactados (FE).** Novo `src/shared/components/Tabs.tsx`, `GoalsPage.tsx` e `AuthPage.tsx`.

**Mudanças técnicas.**
- `Tabs` controlado:
  - `role="tablist"`.
  - `role="tab"` com `id`, `aria-controls`, `aria-selected` e `tabIndex={selected ? 0 : -1}`.
  - Setas ←/→ movem o foco e ativam a aba (ativação automática).
  - `role="tabpanel"` com `aria-labelledby` e `tabIndex=0`.
- Em Metas:
  - Remova o `inline-notice role="alert"` de `allocationError`. Mantenha **uma** mensagem no `sum-status` com `aria-live="polite"` e o texto atualizado com *debounce* de 400ms.
  - Mostre `saveError` só para falhas de API.
  - O botão "Salvar metas" desabilitado ganha `aria-describedby` apontando para a mensagem.
- No `AuthPage`, as abas Entrar/Criar conta usam `Tabs`.

**Critérios de aceitação.** Teste de componente: seta → move a aba e o foco; erro de soma > 100 produz uma única região `aria-live` com o texto.

**Riscos de regressão.** Seletores E2E por `role=tab` (preservados).

---

### MT-01 — Design tokens semânticos e arquitetura de CSS

**Objetivo.** Toda cor, tamanho, raio, sombra e foco vem de tokens semânticos. `App.css` deixa de ser um monolito de 5.066 linhas e passa a ter uma guarda automática contra regressão.

**Arquivos impactados (FE).**
- `src/styles/tokens.css` (criado no QW-05).
- Novos `src/styles/base.css`, `src/styles/layout.css` e `src/styles/components/*.css`.
- `src/features/<feature>/<feature>.css`.
- `src/App.css` (removido ao final) e `src/index.css`.
- Novo `.stylelintrc.json`.
- `package.json` (script `lint:css`).

**Mudanças técnicas.**
1. Completar os tokens:
   - Espaçamento `--space-1..8` (4, 8, 12, 16, 24, 32, 40, 56).
   - Elevação `--shadow-1..3`.
   - Foco `--focus-ring: 0 0 0 2px var(--color-bg), 0 0 0 4px var(--color-focus)`.
   - Estados `--color-surface-hover` e `--color-disabled-fg: #6b6b6b`, este último **somente em controles desabilitados**, isentos pelo SC 1.4.3.
   - Para cada classe de ativo, `--color-class-equities` etc., consumidos por `CLASS_META`.
2. Dividir `App.css` **sem mudar seletores**, por prefixo de classe:
   - `layout.css`: `.app-frame`, `.sidebar`, `.topbar`, `.mobile-nav`.
   - `components/*.css`: `.summary-card`, `.asset-card`, `.recommendation-*`, `.dialog`, `.panel`.
   - CSS de feature: `.heatmap-*`, `.goals-*`, `.market-account*`, `.auth-*`.
   - Importar tudo em `index.css` na ordem tokens → base → layout → components → features.
3. Substituir os literais hex/px restantes por tokens. O script `node scripts/css-literals.mjs` lista o que sobrou (crie um script simples de contagem e não o comite se não for útil depois).
4. Foco global: `:where(a, button, input, select, textarea, [tabindex]):focus-visible { outline: none; box-shadow: var(--focus-ring); }`. Remova os 7 `outline: none` sem substituto.
5. Stylelint com `stylelint-config-standard` mais:

```json
{ "extends": ["stylelint-config-standard"],
  "rules": {
    "color-no-hex": [true, { "severity": "error" }],
    "declaration-property-value-disallowed-list": { "font-size": ["/^([0-9]|1[01])px$/"] },
    "declaration-no-important": true,
    "selector-class-pattern": null
  },
  "overrides": [{ "files": ["src/styles/tokens.css"], "rules": { "color-no-hex": null } }] }
```

**Mudanças de UI.**
- Estado *disabled* visível: opacidade 1, `color: var(--color-disabled-fg)`, borda tracejada e `cursor: not-allowed`.
- Estado *hover* consistente com `--color-surface-hover`.

**Critérios de aceitação.**
1. `npm run lint:css` passa.
2. `App.css` não existe.
3. Diferença visual ≤ 1% em `toHaveScreenshot` (MT-08) nas rotas principais, exceto onde QW-05 mudou intencionalmente.

**Checklist.**
1. Tokens.
2. Divisão mecânica, em um commit sem alteração de regra.
3. Substituição de literais, em commits por arquivo.
4. Foco global.
5. Stylelint.
6. Capturas de referência.

**Riscos de regressão.** A ordem da cascata muda ao dividir. Mantenha a ordem original das regras dentro de cada arquivo e importe na ordem em que apareciam.

---

### MT-02 — Biblioteca de primitivos de UI

**Objetivo.** Componentes reutilizáveis e acessíveis por padrão, eliminando duplicações e estilos inline.

**Arquivos impactados (FE).**
- Novos em `src/shared/ui/`: `Dialog.tsx`, `ConfirmDialog.tsx` (movido de QW-06), `Tabs.tsx` (de QW-14), `Toast.tsx` + `ToastProvider`, `DataTable.tsx`, `MoneyInput.tsx` (de QW-12), `AssetAvatar.tsx`, `StatusBadge.tsx`, `Skeleton.tsx`, `ErrorState.tsx`, `EmptyState.tsx` (com `action`), `Tooltip.tsx`, `OverflowMenu.tsx` (de QW-07) e `SaveStatus.tsx` (de QW-11).
- Mover `components/ui/button.tsx` e `input.tsx` para `src/shared/ui/`.
- `src/shared/ui/index.ts`.

**Especificação por componente.**

| Componente | API | Regras de a11y |
|---|---|---|
| `Dialog` | `open, title, description?, onClose, children, footer` | `<dialog>` + `showModal`; título em `aria-labelledby`; foco devolvido ao gatilho. Migrar `ConfirmSalesDialog`, `AddSuggestedAssetDialog` e `EditPositionDialog`, que hoje são `div role=dialog` sem *focus trap* |
| `Toast` | `toast.success(msg)`, `toast.error(msg, {action})` via contexto | Região `aria-live="polite"` única no `AppShell`; some em 5s (erros só ao fechar); pausa no *hover* e no foco |
| `DataTable<T>` | `columns: {key, header, align?, render?, sortable?}[]`, `rows`, `caption`, `emptyState`, `getRowKey` | `<table>` + `<caption class="sr-only">` + `<th scope="col">`; no mobile (< 640px), vira lista de cards com `display: grid` e rótulos via `data-label` |
| `AssetAvatar` | `ticker, logoUrl?, color, size: 'sm'|'md'` | `alt=""` (decorativo, porque o ticker vem ao lado); *fallback* com as iniciais quando a imagem falha |
| `StatusBadge` | `tone: 'positive'|'negative'|'warning'|'info'|'neutral', icon, children` | Sempre texto + ícone |
| `EmptyState` | `title, description, action?: {label, onClick|to}` | `<h2>` no nível correto (`headingLevel` prop) |
| `ErrorState` | `title, error, onRetry` | `role="alert"`; mensagem via `toUserMessage(error)` (MT-04) |
| `Skeleton` | `variant: 'text'|'card'|'row', count` | `aria-hidden`; o contêiner pai usa `aria-busy="true"` |
| `Tooltip` | `content, children` | Abre com *hover* e foco; Esc fecha; `aria-describedby` |

**Mudanças de UX.**
- Substituir os 6 avatares inline por `AssetAvatar`.
- Todo `EmptyState` tem ação:
  - "Nenhum ativo encontrado" → "Limpar filtros".
  - "Calcule uma sugestão" → foca o campo de valor.
  - Carteira sem ativos → "Importar da B3" e "Registrar compra".
- Mutações de sucesso usam `toast.success`. Erros de seção usam `ErrorState`.

**Critérios de aceitação.**
1. Cada componente tem teste com Testing Library (teclado e ARIA).
2. `rg "style=\{\{" src` mostra ≤ 10 ocorrências, todas de valores dinâmicos (largura de barra, cor da classe).
3. Nenhum `role="dialog"` manual.

**Checklist.** Criar os componentes em ordem de dependência (Button/Input → Dialog → ConfirmDialog → Toast → os demais) → migrar os usos por feature → remover os componentes antigos.

**Riscos de regressão.** Comportamento dos diálogos atuais (`EditPositionDialog` tem testes extensos; mantenha-os verdes).

---

### MT-03 — Legibilidade do código e decomposição de componentes

**Objetivo.** Código formatado de forma determinística e um componente por arquivo. Nenhum arquivo de página passa de 250 linhas.

**Arquivos impactados (FE).**
- `package.json` (`prettier`, scripts `format` e `format:check`), `.prettierrc.json` e `.prettierignore`.
- Todos os `src/**/*.{ts,tsx}`.
- `src/components/investment.tsx`, dividido em `src/features/portfolio/components/{AssetCard,AssetDetailCard,ClassCard,PortfolioDonutChart}.tsx`, `src/features/contributions/components/{RecommendationCard,SaleSuggestionCard,PortfolioComparison,ContributionSimulator,RecommendationBadge}.tsx`, `src/features/goals/components/AllocationSlider.tsx` e `src/shared/ui/{SummaryCard,MetricRow,AllocationProgressBar,AllocationDonutChart,PerformanceBadge,PriceCeilingBadge}.tsx`.
- `MarketAccountPage.tsx`, `MovementPage.tsx`, `ContributionPages.tsx` e `PortfolioPages.tsx` (um arquivo por página exportada).

**Mudanças técnicas.**
1. **Passo isolado da Onda 0:**
   - `.prettierrc.json`: `{ "printWidth": 120, "singleQuote": true, "semi": false, "trailingComma": "all" }`.
   - Rode `npx prettier --write src e2e` em um commit único `style: MT-03 formatação Prettier`, **sem nenhuma outra mudança**.
   - Adicione o hash desse commit a `.git-blame-ignore-revs`.
   - Adicione `format:check` ao CI.
2. Decompor `investment.tsx` sem mudar a API dos componentes. Mantenha um `components/investment.ts` de *re-export* temporário, marcado `@deprecated`, até migrar os *imports*.
3. Dividir `ContributionPages.tsx` em `ContributionsHubPage.tsx`, `ContributionSettingsPage.tsx` e `ContributionSimulatorPage.tsx`, e `PortfolioPages.tsx` em `PortfolioPage.tsx`, `ClassDetailPage.tsx` e `AssetPage.tsx`. Atualizar os `lazy()` do `AppRouter`.
4. **`MarketAccountPage`:**
   - Extrair `useMarketMovementForm()` com `useReducer` (estado: `symbol, type, quantity, price, cost, date, editingId`; ações: `startBuy`, `startSell`, `edit`, `reset`, `change`).
   - Extrair os componentes `MarketPositionsTable`, `MarketSearchPanel`, `MarketMovementForm` e `MarketMovementHistory`.
5. **`MovementPage`:** extrair `AssetStep`, `DetailsStep`, `ReviewStep` e `DoneStep`, mais o hook `useMovementDraft`.

**Critérios de aceitação.**
1. `npm run format:check` passa.
2. Nenhum arquivo em `src/features/**/pages` com mais de 250 linhas.
3. Todos os testes passam sem alterar asserções de comportamento.

**Riscos de regressão.** Conflitos de *merge*. Faça o passo 1 primeiro e comunique.

---

### MT-04 — Camada de dados: query keys, hooks, mutações, cancelamento e erros

**Objetivo.** Cache previsível, invalidação correta, requisições canceláveis com *timeout* e mensagens de erro amigáveis.

**Arquivos impactados (FE).**
- `src/services/portfolioApi.ts`, dividido em:
  - `src/services/http.ts` (`request`, `ApiError`, *timeout*, *refresh*).
  - `src/services/auth.ts`.
  - `src/services/portfolio.ts`, `movements.ts`, `allocations.ts`, `contributions.ts`, `market.ts`, `b3.ts` e `tickers.ts`.
  - `src/services/mappers/portfolio.ts`.
  - `src/services/dto.ts`.
- Novo `src/services/queryKeys.ts`.
- Novos hooks em `src/features/*/hooks/` (`usePortfolioQuery`, `useAllocationsMutation`, `useMarketAccount`, `usePortfolios` etc.).
- `src/app/AppProviders.tsx`.
- `SettingsPage.tsx` e `ContributionPages.tsx` (de `useEffect`/`useState` para Query/Mutation).

**Mudanças técnicas.**

```ts
// queryKeys.ts
export const qk = {
  portfolios: () => ['portfolios'] as const,
  portfolio: (id: string) => ['portfolio', id] as const,
  overview: (id: string) => [...qk.portfolio(id), 'overview'] as const,
  classDetail: (id: string, classId: string) => [...qk.portfolio(id), 'class', classId] as const,
  asset: (id: string, ticker: string) => [...qk.portfolio(id), 'asset', ticker] as const,
  movements: (id: string, page: number) => [...qk.portfolio(id), 'movements', page] as const,
  concentration: (id: string) => [...qk.portfolio(id), 'concentration'] as const,
  rebalance: (id: string, mode: string, limit?: number) => [...qk.portfolio(id), 'rebalance', mode, limit ?? null] as const,
  market: (id: string) => ['market', id] as const,
  marketMovements: (id: string, page: number) => [...qk.market(id), 'movements', page] as const,
  tickerSearch: (term: string) => ['ticker-search', term] as const,
}
// Qualquer mutação na carteira: invalidateQueries({ queryKey: qk.portfolio(id) }) invalida tudo abaixo dela.
```

- **`http.ts`:**
  - `request<T>(path, { signal, timeoutMs = 15000, ...init })` combina os sinais com `AbortSignal.any([signal, AbortSignal.timeout(timeoutMs)])`, com *fallback* para navegadores sem `any`.
  - Todo `queryFn` recebe `({ signal })` e o repassa.
  - `ApiError` ganha `code` (do `ErrorResponse.code` do BE) e `details`.
- **`toUserMessage(error)`:** mapeia `code` → texto pt-BR, por exemplo `VALIDATION_FAILED` → "Revise os campos destacados.", `MARKET_DATA_UNAVAILABLE` → "Cotações indisponíveis no momento. Os valores podem estar desatualizados.", `PORTFOLIO_NOT_FOUND` → "Carteira não encontrada.", 403 → "Você não tem acesso a esta carteira." e *timeout* → "O servidor demorou para responder. Tente novamente." Use a mensagem do backend como *fallback*.
- **`usePortfolioData`:**
  - **Remova** a variação de `includeQuotes` por rota: a *query key* fica estável (`qk.overview(id)`).
  - A página de ativo usa o próprio `qk.asset` e **não** refaz a carteira.
  - Se a página de ativo precisar evitar o custo das cotações, use `placeholderData` do cache existente.
- **Mutações:** padronize `useMutation({ mutationFn, onSuccess: () => qc.invalidateQueries({ queryKey: qk.portfolio(id) }), onError: (e) => toast.error(toUserMessage(e)) })`. Remova o loop de strings em `AssetPage`.
- **Zustand:**
  - Fica com `hideValues`, `dataMode` (dev) e `portfolioId`.
  - Mova `search`/`classFilter`/`sortBy` para a URL (`useSearchParams`) em MT-12.
  - Os rascunhos de metas saem do store persistido e vão para o estado local da página com `useReducer`.
  - Suba `version` para 3 com uma `migrate` que descarta os campos antigos.

**Critérios de aceitação.**
1. `rg "invalidateQueries\(\{ queryKey: \['" src` retorna vazio (somente `qk.*`).
2. Teste: um `queryFn` abortado não atualiza o estado.
3. Teste de `http.ts`: *timeout* gera um `ApiError` com `code = 'TIMEOUT'`.
4. Navegar Visão geral → Ativo → Visão geral não dispara um novo `GET /overview` dentro de `staleTime` (verifique no teste com MSW ou `fetch` mockado contando chamadas).

**Checklist.** `http.ts` + testes → `queryKeys` → dividir os serviços (re-exportando de `portfolioApi.ts` temporariamente) → hooks por recurso → migrar as páginas → remover o *re-export*.

**Riscos de regressão.** Invalidações esquecidas. A hierarquia de `qk.portfolio` mitiga. `portfolioApi.test.ts` precisa seguir os novos módulos.

---

### MT-05 — Shell resiliente e data router

**Objetivo.** Falhas são isoladas por rota ou seção. Configurações e a troca de carteira ficam sempre acessíveis. A navegação pode ser bloqueada quando há alterações não salvas.

**Arquivos impactados (FE).**
- `src/app/AppRouter.tsx` (migrar para `createBrowserRouter` + `RouterProvider`).
- `src/app/AppProviders.tsx` (remover `BrowserRouter`).
- `src/main.tsx` e `src/App.tsx`.
- `src/app/layout/AppShell.tsx`.
- `src/app/RouteContent.tsx` (vira `RouteErrorBoundary` como `errorElement`).
- Novo `src/app/PortfolioGate.tsx`.
- `GoalsPage.tsx` (`useBlocker`).

**Mudanças técnicas.**
- Use `createBrowserRouter` com a mesma árvore de rotas e `errorElement={<RouteErrorBoundary/>}` em cada rota-filha. As rotas continuam com `lazy` (use `lazy: () => import(...)` do roteador).
- **`AppShell`** deixa de depender de `usePortfolioData` para renderizar: sidebar, topbar e `<Outlet/>` sempre aparecem.
- **Novo `PortfolioGate`** é um *layout route* que envolve só as rotas que exigem carteira (todas, exceto `/settings`):
  - Carregando: *skeleton* da página.
  - Erro 403/404: `ErrorState` "Esta carteira não está disponível" com as ações "Escolher outra carteira" (abre o seletor) e "Ir para Configurações".
  - Outros erros: `ErrorState` com "Tentar novamente".
- **Na inicialização autenticada:** chame `usePortfolios()`. Se o `portfolioId` persistido não estiver na lista, selecione o primeiro e mostre `toast.info("Abrimos a carteira {nome}.")`. Se a lista vier vazia, redirecione para o passo de criação. Remova o padrão `'1'` do store e use `''`.
- **`GoalsPage`:** `useBlocker(dirty)` abre `ConfirmDialog` com "Descartar alterações?", "Continuar editando" e "Descartar".
- **Foco ao navegar:** no `useEffect` do `RouteErrorBoundary`/layout, ao mudar `location.pathname`, foque o `<h1>` da página (`tabIndex={-1}`) e anuncie o título em `document.title = \`${title} · Investize\``.

**Critérios de aceitação.**
1. Com `/overview` retornando 500, `/settings` abre normalmente pelo menu.
2. Com o `portfolioId` persistido inválido, o app abre a primeira carteira válida sem erro.
3. Metas sujas + clique em "Aportes" abre o diálogo.
4. `document.title` muda a cada rota.

**Checklist.** Migrar o roteador (sem mudar as rotas) → `RouteErrorBoundary` → `PortfolioGate` → validação do `portfolioId` → `useBlocker` → foco e título → E2E.

**Riscos de regressão.** Testes que montam `<BrowserRouter>`. Use `createMemoryRouter` nos testes.

---

### MT-06 — Conta Exterior como contexto roteado

**Objetivo.** A Conta Exterior tem URL própria, sobrevive a recarregamento, funciona com voltar/avançar, abre por ação explícita e reaproveita os padrões da conta Brasil.

**Arquivos impactados (FE).**
- `src/app/AppRouter.tsx`, `src/app/navigation.ts` e `src/app/layout/AppShell.tsx`.
- `src/features/portfolio/pages/MarketAccountPage.tsx`, dividido em `src/features/international/pages/{InternationalOverviewPage,InternationalMovementsPage,InternationalPlanningPage}.tsx`.
- `MarketPlanning.tsx`, movido para `features/international`.
- Novo `src/features/international/hooks/useInternationalAccount.ts`.

**Mudanças de UX e de UI.**
- **Rotas:**
  - `/international` (visão geral: posições + KPIs).
  - `/international/movements` (busca, registro e histórico).
  - `/international/planning` (metas, aporte e rebalanceamento, hoje dentro de `MarketPlanning`).
- **Seletor de conta:** na topbar, vira um *segmented control* de navegação, "Brasil | Exterior", com dois `NavLink`s (`/overview` e `/international`) e `aria-label="Conta"`. **Ele não cria nada.**
- **Abertura de conta:** se `listPortfolioMarkets(rootId)` não tiver US, `/international` mostra um `EmptyState`:
  - Título "Abra sua conta exterior".
  - Descrição "Acompanhe ações dos EUA em dólar, sem conversão para reais."
  - CTA "Abrir conta exterior", que executa a mutação `openMarketAccount` e então invalida `qk.portfolio(rootId)`.
- **Navegação contextual:** dentro de `/international/*`, a sidebar mostra itens próprios (Visão geral, Movimentações, Planejamento) como `NavLink`s, não âncoras, com o cabeçalho de grupo "CONTA EXTERIOR". O mobile segue o mesmo padrão, com 3 itens.
- **Formulário de movimentação:**
  - "Ativo" deixa de ser texto livre: vira um *combobox* com busca (`role="combobox"`, `aria-expanded`, lista `role="listbox"`) que reusa `searchMarketAccount`.
  - Preço e custos usam `MoneyInput` com `currency="USD"`.
  - A mensagem de sucesso distingue registro e edição (QW-11).
- **Histórico:** `DataTable` com colunas Data, Ativo, Operação, Quantidade, Preço, Total e Ações (Editar/Excluir com `ConfirmDialog`).

**Mudanças técnicas.**
- `useInternationalAccount(rootId)` resolve o id da subcarteira US via `listPortfolioMarkets`, com a *query key* `['portfolio', rootId, 'markets']`.
- Remova `foreignAccount`/`foreignNavigation` do `AppShell`.

**Critérios de aceitação.**
1. Recarregar `/international/movements` mantém a página.
2. Voltar do histórico para a visão geral funciona.
3. Trocar Brasil/Exterior não dispara `POST`, o que deve ser coberto por teste com `fetch` mockado.
4. O E2E cobre: abrir a conta, buscar AAPL, registrar uma compra, editar e excluir.

**Checklist.** Hook de resolução → rotas e páginas (mover sem alterar a lógica) → seletor de navegação → `EmptyState` de abertura → *combobox* → `DataTable` → remover o código antigo → testes (portar `MarketAccountPage.test.tsx` e `MarketPlanning.test.tsx`).

**Riscos de regressão.** Paridade funcional com a página atual. Use a lista de funcionalidades de `MarketAccountPage.tsx` como checklist de paridade no PR.

---

### MT-07 — Transparência e correção da valorização quando falta cotação

**Objetivo.**
- Nunca valorizar um ativo a R$ 0 por falta de cotação.
- Sempre informar a origem e a idade do preço usado.
- Tirar as chamadas externas de dentro de transações de banco.

**Arquivos impactados.**
- **BE:**
  - `application/dto/response/summary/AssetSummaryResponse.java` e `application/dto/response/PortfolioOverviewResponse.java` (**contrato aditivo**).
  - `application/service/summary/AssetSummaryService.java` e `PortfolioSummaryService.java`.
  - `application/service/PortfolioAnalyticsService.java`.
  - Novo `domain/model/QuoteStatus.java`.
  - Testes `AssetSummaryServiceTests` e `PortfolioSummaryServiceTests`.
- **FE:**
  - `src/services/dto.ts` e `mappers/portfolio.ts`.
  - `src/domain/models.ts` (`Holding.quoteStatus`, `quoteObservedAt`).
  - `AssetCard`, `AssetDetailCard`, `OverviewPage` e `AppShell` (topbar).

**Mudanças técnicas (BE).**

```java
public enum QuoteStatus { FRESH, STALE, UNAVAILABLE }
// AssetSummaryResponse (novos campos; os existentes não mudam de significado)
private QuoteStatus quoteStatus;      // FRESH: dentro de investize.quotes.fresh-max-age (padrão 30min); STALE: mais antiga; UNAVAILABLE: sem preço
private Instant quoteObservedAt;      // regularMarketTime da cotação; null se UNAVAILABLE
private String quoteSource;           // "CotaTrack:TradingView", "brapi"...
private ValuationBasis valuationBasis; // MARKET | COST
// PortfolioOverviewResponse (novos campos)
Instant oldestQuoteObservedAt, int assetsWithoutQuote
```

- **Regra nova:** sem preço, `currentPrice := averagePrice` e `valuationBasis = COST`, `quoteStatus = UNAVAILABLE`, `profitOrLoss = 0`. A justificativa é que o custo é a estimativa conservadora: não infla e não destrói o patrimônio. Documente a regra no README, na seção de regras financeiras.
- **Transações:**
  - `PortfolioSummaryService.getPortfolioSummary` passa a `@Transactional(readOnly = true)` **apenas** na leitura das movimentações e consolidações (extraia para um método/serviço `loadConsolidations(portfolioId)`).
  - A busca de cotações ocorre **fora** da transação, em um orquestrador sem `@Transactional`, mantendo o `@PreAuthorize` no método público.
- **Fallback em lote:**
  - Junte os símbolos sem preço após o lote principal e faça **uma** chamada em lote ao brapi (ou ao `MarketQuoteLoader`), em vez de chamadas sequenciais por ativo.
  - Registre `fallbackLookups` como métrica de log (o log já existe).
- **`autoDiscoverTicker`:** não grava durante o GET. Retorne os dados do ticker da cotação e publique um `ApplicationEvent` (`TickerDiscoveredEvent`) consumido por um `@TransactionalEventListener`/`@Async` que persiste em uma transação curta e própria.
- **Erros:** substitua os `catch (Exception ex)` genéricos por exceções específicas (`RestClientException`, `MarketDataUnavailableException`) e mantenha o log com `tickerSymbol` e `correlationId` (o MDC já existe).

**Mudanças de UI/UX (FE).**
- **Lista de ativos:** com `STALE`, mostre `StatusBadge tone="warning"` "Cotação de 27/10 15:32". Com `UNAVAILABLE`, mostre `StatusBadge tone="neutral"` "Sem cotação · avaliado pelo custo".
- **Topbar:** ao lado do botão atualizar, mostre o texto `Cotações de HH:MM`, baseado em `oldestQuoteObservedAt`, e `· 2 sem cotação` quando `assetsWithoutQuote > 0`, com link para filtrar esses ativos.
- **Mapper:** remova o *fallback* `currentValue / quantity` de `mapPortfolioDtos` e use os campos do BE.

**Critérios de aceitação.**
1. Teste BE: ativo sem cotação gera `currentValue = quantity × averagePrice`, `quoteStatus = UNAVAILABLE` e `profitOrLoss = 0`.
2. Teste BE: a leitura do *overview* não abre transação de escrita. Verifique com `TransactionSynchronizationManager.isCurrentTransactionReadOnly()` no *repository mock*, ou com um teste que confirma `readOnly`.
3. Teste BE: o *fallback* faz no máximo 1 chamada brapi para N símbolos ausentes (*mock* verificando `times(1)`).
4. FE: o *badge* aparece para `STALE`/`UNAVAILABLE`.
5. Os contratos antigos continuam válidos (`portfolioApi.test.ts` passa sem alterar os campos antigos).

**Checklist (BE).** Enum e campos → regra de custo → separar a leitura transacional → *fallback* em lote → evento de *auto-discovery* → testes → README.

**Checklist (FE).** DTO e *mapper* → modelo → *badges* → topbar → testes.

**Riscos de regressão.**
- O patrimônio muda para portfólios com ativos sem cotação: passa a ser maior e correto. Comunique no *changelog*.
- O *auto-discovery* assíncrono pode atrasar a classificação de um ticker novo. É aceitável, porque a próxima leitura já mostra os dados.

---

### MT-08 — Acessibilidade estrutural e testes automatizados de a11y e visuais

**Objetivo.** Conformidade WCAG 2.2 AA nas jornadas J1–J8, verificada automaticamente.

**Arquivos impactados (FE).**
- `AppShell.tsx` (*skip link*, região de toasts).
- `MovementsPage.tsx`, histórico internacional, `PortfolioPages` (tabela "Patrimônio distribuído") e `ContributionSimulatorPage` (`<ol>` de prioridades), usando `DataTable`.
- `App.css`/estilos de layout (`scroll-padding`).
- `package.json` (`@axe-core/playwright`).
- Novos `e2e/a11y.spec.ts` e `e2e/visual.spec.ts`.
- `playwright.config.ts`.

**Mudanças técnicas.**
- **Skip link:** primeiro elemento do `AppShell`: `<a href="#main" className="skip-link">Pular para o conteúdo</a>`, com `<main id="main" tabIndex={-1}>`.
- **`scroll-padding`:** `html { scroll-padding-top: 72px; scroll-padding-bottom: calc(72px + env(safe-area-inset-bottom)); }` (WCAG 2.4.11).
- **Listas financeiras:**
  - O histórico de movimentações e a tabela de alocação viram `DataTable`.
  - As prioridades do simulador viram `<ol aria-label="Prioridades para este aporte">`.
  - A lista virtualizada de ativos recebe `role="list"`/`role="listitem"` e `aria-setsize`/`aria-posinset`, porque a virtualização remove nós.
- **Variações:** `PerformanceBadge` com seta (`ArrowUpRight`/`ArrowDownRight`) e `aria-label="Alta de 10,82%"`/`"Queda de 6,79%"`.
- **`e2e/a11y.spec.ts`:**

```ts
import AxeBuilder from '@axe-core/playwright'
for (const path of ['/overview', '/portfolio', '/portfolio/equities', '/goals', '/contributions/simulate', '/contributions/settings', '/portfolio/movements', '/settings', '/login']) {
  test(`a11y ${path}`, async ({ page }) => {
    await page.goto(path); await page.waitForLoadState('networkidle')
    const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa']).analyze()
    expect(results.violations.filter((v) => ['serious', 'critical'].includes(v.impact ?? ''))).toEqual([])
  })
}
```

- **`e2e/visual.spec.ts`:** `await expect(page).toHaveScreenshot(\`${name}.png\`, { fullPage: true, maxDiffPixelRatio: 0.01 })` nas mesmas rotas, em desktop e mobile, com dados mock determinísticos. Congele a data com `page.clock.setFixedTime(new Date('2026-10-27T12:00:00'))`.

**Critérios de aceitação.**
1. `npm run test:e2e` passa, incluindo a11y e visual.
2. A navegação somente por teclado completa J2, J4 e J5. Registre o roteiro manual no PR.

**Riscos de regressão.** *Flakiness* das capturas: use as fontes locais já empacotadas, `animations: 'disabled'` e a data congelada.

---

### MT-09 — Endurecimento de segurança e operação do backend

**Objetivo.** Mitigar força bruta, proteger o catálogo compartilhado e expor saúde e métricas de forma segura.

**Arquivos impactados (BE).**
- `pom.xml` (`spring-boot-starter-actuator`).
- `infrastructure/config/SecurityConfig.java`.
- Novo `infrastructure/web/AuthRateLimitFilter.java`.
- `application/service/TickerService.java` e `infrastructure/web/TickerController.java`.
- Migração `V16__ticker_classification_source.sql`.
- `application.properties`, `docker-compose.yml` e testes.

**Mudanças técnicas.**
- **Rate limit:**
  - `AuthRateLimitFilter` (`OncePerRequestFilter`) aplica-se apenas a `POST /auth/login|register|refresh`.
  - Usa o `RateLimiterRegistry` do resilience4j, que já é dependência, com a chave `ip + ":" + path` e, no login, também `email` (lido do corpo via `ContentCachingRequestWrapper`).
  - Limites:
    - Login: 5 tentativas/min por IP+e-mail e 20/min por IP.
    - Registro: 3/h por IP.
    - Refresh: 30/min por IP.
  - Excedido, responde 429 com `Retry-After` e corpo `ErrorResponse(code="RATE_LIMITED")`.
  - Use Caffeine para expirar as entradas do *registry*: máximo de 10.000 chaves, TTL de 1h.
  - O IP vem de `X-Forwarded-For` **somente** se `server.forward-headers-strategy=framework` estiver configurado (o nginx já envia o cabeçalho).
- **Catálogo de tickers:**
  - `V16`: `ALTER TABLE ticker ADD COLUMN classification_source VARCHAR(16) NOT NULL DEFAULT 'SYSTEM', ADD COLUMN verified BOOLEAN NOT NULL DEFAULT TRUE;`.
  - Em `TickerService.registerTicker` (USER), classifique pelo CotaTrack (`AssetClassifier`, via a cotação). Use a categoria do cliente **apenas** se o classificador não retornar nada e, nesse caso, grave `classification_source='USER', verified=false`.
  - Um ticker existente **nunca** é alterado por USER.
  - `PUT /v1/ticker/{symbol}` com ADMIN marca `verified=true`.
- **Actuator:**
  - `management.endpoints.web.exposure.include=health,info`, `management.endpoint.health.probes.enabled=true` e `management.endpoint.health.show-details=never`.
  - Libere `/actuator/health/**` no `SecurityConfig`.
  - Adicione o `healthcheck` do backend no `docker-compose.yml` com `wget -qO- http://localhost:8080/actuator/health/readiness` (confirme que a imagem tem `wget`; se não tiver, use um *healthcheck* Java leve ou instale o `wget`).
  - O `frontend` passa a `depends_on: backend: condition: service_healthy`.
  - Mantenha `/v1/health` por compatibilidade.

**Critérios de aceitação.**
1. Teste de integração: a 6ª tentativa de login em 1 min retorna 429.
2. Um USER não altera a categoria de um ticker existente (403 ou ignorado, com teste).
3. `/actuator/health/readiness` responde 200 sem token e mostra `DOWN` quando o banco cai (teste com *mock* de `DataSource` ou documentação manual).

**Riscos de regressão.** Testes E2E e de integração que fazem muitos logins: configure os limites por propriedade e os relaxe no perfil de teste.

---

### MT-10 — Atualização de plataforma e builds reprodutíveis

**Objetivo.** Voltar a uma linha suportada do Spring Boot, eliminar a dependência SNAPSHOT e testar contra PostgreSQL real.

**Arquivos impactados.**
- **BE:** `pom.xml`, `infrastructure/config/AppConfig.java` (`RestTemplateBuilder` mudou na 3.4: `setConnectTimeout` → `connectTimeout`), `src/test/**` (Testcontainers) e `README.md`.
- **CT:** `pom.xml` (raiz, `api` e `rest`) e `README.md`.

**Mudanças técnicas.**
- Atualize ambos para o **último patch da linha 3.5.x**: confirme a versão vigente em https://spring.io/projects/spring-boot#support no momento da execução. Ajuste o `springdoc-openapi` para a versão compatível (2.8.x). Rode `mvn -B test` e corrija as depreciações.
- **CotaTrack:**
  - Versione `api` como `1.0.0` (sem SNAPSHOT), com tag `v1.0.0`.
  - Publique no GitHub Packages (`distributionManagement`) **ou**, no mínimo, documente `mvn -B -P with-rest install` com a versão fixa.
  - Em `investment-app/pom.xml`, `dev.jaoow:api:1.0.0`.
- **Testcontainers:**
  - `org.testcontainers:postgresql` + `spring-boot-testcontainers` com escopo `test`.
  - Nova classe base `PostgresIntegrationTest` com `@ServiceConnection PostgreSQLContainer<?>("postgres:16-alpine")`.
  - Migre pelo menos `MarketMigrationTests`, `PositionAdjustmentIntegrationTests` e `MovementPaginationIntegrationTests` para PostgreSQL. Os demais podem continuar em H2.
  - Marque essas classes com `@Tag("postgres")` e documente que exigem Docker.

**Critérios de aceitação.** `mvnw -B test` verde (com Docker); `mvn dependency:tree` sem `SNAPSHOT`; README atualizado.

**Riscos de regressão.** Mudanças de comportamento do Hibernate 6.6 e diferenças H2/PostgreSQL. É justamente o que os testes novos revelam.

---

### MT-11 — Endurecimento e manutenção do CotaTrack

**Objetivo.** A API REST do CotaTrack não deve servir de *proxy* aberto nem vazar diagnóstico. As classes centrais devem ser testáveis.

**Arquivos impactados (CT).**
- `rest/src/main/java/.../controller/StockQueryController.java`, `UsStocksController.java` e `DiagnosticsController.java`.
- `rest/.../service/StockQueryService.java`.
- Novo `rest/.../config/ApiKeyFilter.java`.
- `rest/src/main/resources/application.properties`.
- `api/.../provider/orchestrator/ProviderOrchestrator.java` e os *holders* estáticos.
- Testes REST.
- **BE:** `infrastructure/client/CotaTrackStocksProvider.java` (enviar a chave).

**Mudanças técnicas.**
- **Validação de símbolos:** no `StockQueryService`, depois do `split(',')`, rejeite com 400 se houver mais de 50 símbolos ou se algum não casar com `^[A-Za-z0-9.^=\-]{1,20}$`. Mensagem: `{"error":"bad_request","message":"Símbolo inválido: ..."}`.
- **`ApiKeyFilter`:** se `cotatrack.api-key` (env `COTATRACK_API_KEY`) estiver definido, exige o cabeçalho `X-Api-Key` em `/api/**`, exceto `/api/health`. `/api/diagnostics` exige `cotatrack.admin-key`. Sem chave configurada, registre um WARN na inicialização: "API sem autenticação".
- **Investment-app:** `CotaTrackStocksProvider` envia `X-Api-Key` a partir de `investize.market-data.cotatrack-stocks.api-key` (env).
- **Refatoração** (sem mudar o comportamento, guiada pelos testes existentes): extraia de `ProviderOrchestrator` as classes `ProviderChain` (ordem e *fallback*), `QuoteCacheFacade` (Caffeine e *stale*) e `ResilienceDecorators` (*breaker* e *limiter*). O alvo é ≤ 250 linhas por classe.
- **Holders estáticos:** marque-os como `@Deprecated` e ofereça construtores e *factories* de instância. O investment-app passa a usar beans (verifique `CotaTrackMarketQuoteProvider`/`CotaTrackMarketTickerProvider` e injete a instância).

**Critérios de aceitação.** Testes REST para 51 símbolos → 400 e símbolo com `/` → 400; sem `X-Api-Key` → 401 quando configurada; `/api/diagnostics` → 401 sem a chave de admin; todos os testes do `api` continuam verdes após a refatoração.

**Riscos de regressão.** Clientes atuais da API (Bruno): atualize a coleção `bruno/cotatrack` com o cabeçalho e uma variável de ambiente.

---

### MT-12 — Arquitetura de informação: Carteira como lugar dos detalhes, Visão geral como resumo

**Objetivo.** Eliminar a duplicação Visão geral/Carteira e tornar os filtros temporários e compartilháveis.

**Arquivos impactados (FE).** `OverviewPage.tsx`, `PortfolioPage.tsx`, novo `src/features/portfolio/components/AssetsTable.tsx`, `state/useInvestmentStore.ts`, `AssetSortControl.tsx` e o E2E `overview filters...`.

**Mudanças de UX e de UI.**
- **Visão geral:**
  - Hero (QW-02) e cards.
  - "Maiores posições" com os **5** maiores ativos (`AssetCard`) e o link "Ver todos os 17 ativos" → `/portfolio?view=assets`.
  - Remova a busca, o filtro e a ordenação da Visão geral.
- **Carteira:**
  - Abaixo da sub-navegação (QW-07), um *toggle* de visualização "Classes | Ativos" (`?view=classes|assets`, padrão `classes`).
  - A visão "Ativos" é uma `DataTable` virtualizada com as colunas Ativo, Classe, Quantidade, Preço médio, Cotação, Valor, Peso, Resultado (R$ e %) e Status da cotação.
  - Ordenação por cabeçalho (`aria-sort`) e filtros `?q=&class=&sort=&dir=`.
  - No mobile, cada linha vira um card (o `DataTable` já faz isso).
- **Store:** remova `search`/`classFilter`/`sortBy`, que agora vivem na URL. A `migrate` da versão 3 os descarta.

**Critérios de aceitação.**
1. `/portfolio?view=assets&class=realEstate&sort=value&dir=desc` abre filtrado; voltar e avançar preservam o filtro.
2. Recarregar não mantém filtros antigos fora da URL.
3. E2E atualizado.

**Riscos de regressão.** Usuários habituados à busca na Visão geral: o link "Ver todos" fica em posição de destaque.

---

### ST-01 — Jornada de ativação

**Objetivo.** Levar um usuário novo de "carteira vazia" até "primeiro aporte simulado" (o núcleo do produto), com orientação clara.

**Arquivos impactados (FE).** Novos `src/features/onboarding/ActivationChecklist.tsx` e `src/features/onboarding/activation.ts`; `OverviewPage.tsx`; `PortfolioPage.tsx` (estado vazio); `useInvestmentStore.ts` (`activationDismissed: Record<portfolioId, boolean>`).

**Mudanças de UX e de UI.**
- Um card "Primeiros passos" aparece no topo da Visão geral enquanto algum passo estiver pendente. Ele tem 4 passos, derivados **dos dados**, sem *flag* manual:
  1. "Adicione seus ativos" (`holdings.length > 0`), com os CTAs "Importar da B3" (`/portfolio/import`) e "Registrar compra" (`/portfolio/movement`).
  2. "Defina suas metas" (soma das metas de classe > 0) → `/goals`.
  3. "Configure preços teto" (≥ 1 ativo elegível com teto > 0) → `/contributions/settings`.
  4. "Simule seu próximo aporte" (marcado ao concluir um cálculo, salvo no store por carteira) → `/contributions/simulate`.
- Progresso visível ("2 de 4"), `<ol>` acessível, botão "Dispensar" e "Mostrar primeiros passos" em Configurações.
- Carteira vazia: em vez da Visão geral com zeros, mostre `EmptyState` com os 2 CTAs do passo 1 e uma explicação de uma frase sobre o ciclo (metas → aporte).

**Critérios de aceitação.** Testes unitários de `activation.ts` para cada passo; E2E de usuário novo passando pelos 4 passos; o card desaparece ao completar ou ao dispensar.

**Riscos de regressão.** Poluição visual para quem já usa o app: o card só aparece quando há passo pendente e pode ser dispensado.

---

### ST-02 — Fechar o ciclo do aporte (plano → movimentações em lote)

**Objetivo.** Depois de executar as compras na corretora, o usuário registra todas de uma vez a partir do plano, ajustando preço e quantidade reais. Isso espelha o que o rebalanceamento já faz com as vendas (`ConfirmSalesDialog`).

**Arquivos impactados.**
- **BE:** novo endpoint `POST /v1/portfolio/{portfolioId}/movement/batch` em `AssetMovementController`; novo `AssetMovementBatchRequest(List<@Valid AssetMovementRequest> movements)`; `AssetMovementService.createBatch` (`@Transactional`, tudo ou nada); migração `V17__movement_batch_idempotency.sql` (`CREATE TABLE movement_batch (idempotency_key UUID PRIMARY KEY, portfolio_id BIGINT NOT NULL REFERENCES portfolio(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now())`); cabeçalho `Idempotency-Key` obrigatório; testes de integração.
- **FE:** novo `src/features/contributions/components/RegisterPlanDialog.tsx`; `ContributionSimulatorPage.tsx`; `services/movements.ts` (`createMovementsBatch`).

**Mudanças de UX.**
- Depois de calcular, aparece o botão secundário "Registrar compras realizadas".
- O diálogo mostra uma `DataTable` editável com, para cada item: incluir (checkbox, marcado por padrão), quantidade (padrão: sugerida), preço executado (`MoneyInput`, padrão: cotação), custos (padrão 0) e data (padrão hoje).
- Rodapé: total e saldo residual recalculados.
- Ao confirmar, os itens são enviados com um `Idempotency-Key` (`crypto.randomUUID()` gerado ao abrir o diálogo). Em seguida vem `toast.success("5 compras registradas")`, invalidação de `qk.portfolio(id)` e a opção "Ver movimentações".
- O botão "+" por item, que hoje existe, continua para registrar um item isolado.

**Critérios de aceitação.**
1. BE: um lote com um item inválido retorna 400 e não grava nada.
2. BE: repetir a mesma chave retorna 200 com o resultado original, sem duplicar.
3. FE: E2E simula → registra 3 → o histórico mostra 3 compras.

**Riscos de regressão.** Duplicidade em caso de clique duplo (a chave de idempotência mitiga); validação de venda descoberta não se aplica, porque só há compras.

---

### ST-03 — Evolução patrimonial

**Objetivo.** Cumprir a promessa "acompanhe a evolução" com um gráfico de patrimônio × valor aplicado ao longo do tempo.

**Arquivos impactados.**
- **BE:** migração `V18__portfolio_snapshot.sql` (`portfolio_snapshot(portfolio_id, snapshot_date DATE, patrimony NUMERIC(19,4), invested NUMERIC(19,4), assets_without_quote INT, PRIMARY KEY(portfolio_id, snapshot_date))`); novo `application/service/snapshot/PortfolioSnapshotService.java` + `@Scheduled(cron = "0 30 18 * * MON-FRI", zone = "America/Sao_Paulo")`; *backfill* usando movimentações e históricos do CotaTrack (`HistoricalQuotesRequest`, intervalo diário) por comando administrativo `POST /v1/admin/snapshots/backfill?portfolioId=` (ADMIN); endpoint `GET /v1/portfolio/{id}/history?range=1M|6M|1Y|ALL`.
- **FE:** `src/features/overview/components/PatrimonyHistoryChart.tsx` (Recharts `AreaChart`, carregado sob demanda); `OverviewPage`.

**Mudanças de UX.**
- Gráfico de duas séries (Patrimônio e Valor aplicado), com abas de período (1M, 6M, 1A, Tudo).
- Tooltip com data e valores, respeitando `hidden`: no modo oculto, mostre só o eixo relativo (%) ou nenhum valor.
- Tabela `sr-only` com os pontos (amostrados semanalmente para "Tudo").
- **Não** exiba rentabilidade percentual por período nesta versão: sem fluxos de caixa ponderados no tempo (TWR), o número engana. Registre TWR como evolução futura.

**Critérios de aceitação.** *Snapshot* idempotente por dia; *backfill* reproduzível; gráfico com estados vazio ("O histórico começa a ser registrado hoje") e de erro.

**Riscos de regressão.** Custo e quota de históricos externos: faça o *backfill* em lote, com *rate limit* e só sob comando. Cotação ausente no dia: use o último *close* conhecido e marque `assets_without_quote`.

---

### ST-04 — Sessão segura

**Objetivo.** Remover tokens do armazenamento acessível por JavaScript.

**Arquivos impactados.**
- **BE:** `AuthController`, `JwtService`, nova tabela `refresh_token(jti UUID PK, user_id, family_id, expires_at, revoked_at, replaced_by)` (`V19`) e `SecurityConfig` (CORS com `allowCredentials` apenas para as origens configuradas).
- **FE:** `services/http.ts`, `services/auth.ts` e `AuthProvider.tsx`.

**Mudanças técnicas.**
- **Login:** retorna o access token no corpo e define `Set-Cookie: investize_rt=<opaque>; HttpOnly; Secure; SameSite=Strict; Path=/api/auth; Max-Age=604800`.
- **`/auth/refresh`:** lê o cookie, rotaciona o token (marca o anterior `replaced_by`) e, se detectar reuso de um token já rotacionado, revoga a família inteira. Exige o cabeçalho `X-Requested-With: investize` como mitigação adicional de CSRF.
- **FE:** o access token fica só em memória (módulo `http.ts`). Na inicialização, chame `/auth/refresh` para obter o access token.
- **Logout:** `POST /auth/logout` revoga o token e limpa o cookie.
- **CSP (QW-09):** depois de MT-01/MT-02, troque `style-src 'self' 'unsafe-inline'` por `style-src-elem 'self'` + `style-src-attr 'unsafe-inline'`. Os atributos `style` dinâmicos do React (largura de barras, cor de classe) são regidos por `style-src-attr`, e as folhas de estilo ficam restritas à origem.

**Critérios de aceitação.** Nenhum token em `localStorage`/`sessionStorage`; teste de reuso de refresh token revoga a família; o E2E de login/logout passa.

**Riscos de regressão.** Desenvolvimento local sem HTTPS: use `Secure` condicional por perfil (`dev` sem `Secure`, sempre `SameSite=Strict`).

---

### ST-05 — Observabilidade ponta a ponta

**Objetivo.** Detectar erros e lentidão antes do usuário.

**Arquivos impactados.** **BE:** `pom.xml` (`micrometer-tracing-bridge-otel`, `micrometer-registry-prometheus`) e `application.properties` (exportação OTLP por env). **FE:** `src/app/telemetry.ts`, `RouteErrorBoundary` e `main.tsx`; dependência `web-vitals`.

**Mudanças técnicas.**
- **BE:** *traces* com o *correlation-id* atual propagado como `traceparent` e métricas Prometheus em `/actuator/prometheus` (porta de gerenciamento separada ou protegida).
- **FE:**
  - `reportError(error, context)` envia `POST /api/v1/client-errors` com mensagem, *stack*, rota e versão (`__APP_VERSION__`), **sem** valores financeiros e sem *query strings*.
  - Endpoint BE com *rate limit* (MT-09) e log JSON.
  - Envio de `onLCP`/`onINP`/`onCLS` amostrado a 10%.
- **Painéis mínimos:** p95 por rota, taxa de 5xx, `fallbackLookups` de cotação e erros de cliente por versão.

**Riscos de regressão.** Privacidade (filtre os dados) e volume (amostragem).

---

### ST-06 — Carteira na URL

**Objetivo.** Links diretos e multi-carteira real: `/p/:portfolioId/overview` etc.

**Mudanças.**
- Prefixe as rotas autenticadas com `p/:portfolioId`.
- O `PortfolioGate` (MT-05) lê `portfolioId` de `useParams` em vez do store, que passa a guardar só a "última carteira aberta" para o redirecionamento de `/`.
- Mantenha *redirects* das rotas antigas (`/overview` → `/p/{última}/overview`).
- Seletor de carteira na topbar (desktop) e no menu do avatar (mobile).

**Critérios de aceitação.** Abrir um link de outra carteira do mesmo usuário funciona; uma carteira de outro usuário mostra o `ErrorState` 403 do MT-05.

**Riscos de regressão.** Todos os `navigate('/...')` precisam do prefixo: crie um helper `useAppPath()`.

---

### ST-07 — Proventos (decisão de produto pendente — não executar sem aprovação)

**Problema.** Investidores de FIIs avaliam a carteira por renda. O app ignora proventos, e o "Resultado" fica subestimado para esse perfil.

**Proposta para validar.** Registro de proventos (manual e por importação B3), *yield on cost* por ativo e "Resultado com proventos". O CotaTrack já obtém dividendos (`DividendsFetcher`, `includeDividends`).

**Executor:** apenas abrir uma *issue* com esta proposta; não implementar.

---

## 10. Prompt Final para o Modelo Executor (Claude Sonnet)

> Copie o bloco abaixo como instrução inicial do executor.

```text
Você é um engenheiro sênior full-stack responsável por implementar o plano de evolução do Investize.
A especificação completa e normativa está em:
  C:\Users\joarocha\IdeaProjects\investment-app\docs\AUDITORIA-PRODUTO-UX-2026-11-30.md
Leia o documento inteiro antes de começar. As seções 9.0 (convenções) e 9 (especificações) são obrigatórias.

REPOSITÓRIOS
- FE: C:\Users\joarocha\IdeaProjects\investment-app-frontend (React 19, Vite, TS 6, TanStack Query, Zustand, React Router 7, Tailwind 4, Recharts, Vitest, Playwright)
- BE: C:\Users\joarocha\IdeaProjects\investment-app (Spring Boot, Java 21, JPA, Flyway, JWT)
- CT: C:\Users\joarocha\IdeaProjects\CotaTrack (biblioteca `api` + Spring Boot `rest`)
Ambiente Windows/PowerShell: use caminhos com "\" e `.\mvnw.cmd`.

ORDEM DE EXECUÇÃO (seção 8.3)
Onda 0: MT-03 (somente o passo 1, a formatação Prettier, em commit isolado), QW-03, QW-04, QW-09, QW-10, QW-13, QW-07
Onda 1: QW-01, QW-05, QW-02, QW-08, MT-01
Onda 2: MT-02, QW-06, QW-11, QW-12, QW-14, MT-08
Onda 3: MT-04, MT-05, MT-07, MT-06, MT-12, restante de MT-03
Onda 4: MT-09, MT-10, MT-11
Onda 5: ST-01, ST-02, ST-04, depois ST-03, ST-05, ST-06. ST-07: apenas abrir uma issue.
Não avance de onda com testes falhando.

REGRAS
1. Um item por branch/PR/commit, com Conventional Commits contendo o ID (ex.: "fix(ui): QW-01 formatação pt-BR").
2. Antes de editar, leia os arquivos listados em "Arquivos impactados" e confirme o comportamento atual. Se o código divergir da especificação (arquivo movido, nome diferente), adapte mantendo o OBJETIVO e os CRITÉRIOS DE ACEITAÇÃO e registre a divergência no PR.
3. Siga o "Checklist de Implementação" na ordem. Cumpra TODOS os "Critérios de Aceitação" e adicione os testes pedidos.
4. Validação obrigatória ao final de cada item:
   FE: npm run lint; npm run typecheck; npm test; npm run build; npm run test:e2e (quando o item tocar fluxo ou UI)
   BE: .\mvnw.cmd -B test
   CT: mvn -B -P with-rest test (excluindo testes live conforme docs/STOCKS.md)
5. Não altere contratos de API, exceto onde o item diz "contrato aditivo" (campos novos opcionais) ou cria um endpoint novo.
6. Dependências novas permitidas: prettier, stylelint, stylelint-config-standard, @axe-core/playwright, web-vitals (ST-05), Testcontainers (MT-10), spring-boot-starter-actuator (MT-09), micrometer (ST-05). Qualquer outra: pare e peça aprovação.
7. Textos de UI em pt-BR com capitalização de frase. Use sempre shared/lib/format.ts (a partir de QW-01) e os tokens de design (a partir de QW-05/MT-01).
8. Nunca exponha valores financeiros ou quantidades quando hideValues=true (QW-03). Isso vale para todo componente novo.
9. Não comite segredos. Não remova testes existentes; atualize as asserções somente quando a mudança de texto for intencional e especificada.
10. Ao concluir cada item: marque no documento "[x] <ID>" na tabela de controle abaixo e atualize docs/FRONTEND-UX-WIREFRAMES.md e docs/FRONTEND-ARCHITECTURE.md (FE) ou o README (BE/CT) quando o comportamento documentado mudar.
11. Ao final de cada onda, produza um resumo curto: itens concluídos, desvios da especificação, riscos observados e próximos passos.

DEFINIÇÃO DE PRONTO DE UM ITEM
- Critérios de aceitação verificados (cite comandos e resultados no PR).
- Testes novos falham sem a mudança e passam com ela.
- Nenhuma regressão nos testes existentes.
- Capturas atualizadas quando houver mudança visual intencional.
```

### Controle de execução

| Onda | Itens |
|---|---|
| 0 | [x] MT-03 (passo 1) · [x] QW-03 · [x] QW-04 · [x] QW-09 · [x] QW-10 · [x] QW-13 · [x] QW-07 |
| 1 | [x] QW-01 · [x] QW-05 · [x] QW-02 · [x] QW-08 · [x] MT-01 |
| 2 | [x] MT-02 · [x] QW-06 · [ ] QW-11 · [ ] QW-12 · [ ] QW-14 · [ ] MT-08 |
| 3 | [ ] MT-04 · [ ] MT-05 · [ ] MT-07 · [ ] MT-06 · [ ] MT-12 · [ ] MT-03 (restante) |
| 4 | [ ] MT-09 · [ ] MT-10 · [ ] MT-11 |
| 5 | [ ] ST-01 · [ ] ST-02 · [ ] ST-04 · [ ] ST-03 · [ ] ST-05 · [ ] ST-06 · [ ] ST-07 (issue) |

### Registro de execução

#### Onda 0 — concluída (branch `feat/evolucao-investize` nos 3 repositórios)
- **Itens:** MT-03 passo 1 (Prettier; commit de estilo isolado em `.git-blame-ignore-revs`), QW-03, QW-04, QW-09, QW-10, QW-13, QW-07.
- **Validação:** FE com lint, typecheck, 108 testes unitários, build e 18 E2E verdes; BE com 121 testes verdes.
- **Desvios da especificação:**
  - Não existe CI no FE, então `format:check` ficou apenas como script.
  - Havia 2 E2E quebrados antes da onda: o simulador iniciava com valor 0. Foram corrigidos em um commit `test(e2e)` separado.
  - QW-03:
    - Valores digitados pelo usuário em formulários continuam visíveis; só a posição existente é mascarada.
    - O Markdown com `hidden` vira "Copiar sem valores", sem diálogo.
  - QW-04: os textos do backend já eram neutros, então a mudança ficou só no FE.
  - QW-09:
    - A CSP libera Google Fonts.
    - Sem Docker na máquina; a CSP foi validada servindo o `dist` com os mesmos cabeçalhos no Chromium, com 0 violações.
  - QW-07: Concentração e Mapa de calor trocaram o breadcrumb pela sub-navegação, e o "Sair" no mobile foi para o menu do avatar.
- **Riscos observados:**
  - O `docker-compose.yml` agora exige `POSTGRES_PASSWORD` e `JWT_SECRET_KEY`.
  - O cadastro exige 8 caracteres; o login continua aceitando senhas antigas.

#### Onda 1 — em pausa (2 de 5 itens)
- **Concluídos:**
  - **QW-01:** `shared/lib/format.ts` com `Intl` pt-BR; regra ESLint contra `toFixed`/`toLocale*String`.
  - **QW-05:** tokens em `src/styles/tokens.css`; nenhuma fonte abaixo de 12px; cinzas abaixo de 4,5:1 trocados por `--color-text-muted`; `tabular-nums`; alvos mínimos.
- **Validação:** FE com lint, typecheck, 114 testes, build e 18 E2E verdes; sem overflow horizontal em 385, 760 e 1280px nas rotas Visão geral, Carteira, Metas e Simulador.
- **Desvios:** na barra mobile, o rótulo curto de Movimentações virou "Movimentos", porque "Movimentações" truncava em 385px; o nome acessível continua completo.
- **Próximo item:** QW-02, ainda não iniciado. Depois QW-08 e MT-01.

#### Onda 1 — concluída
- **Itens:** QW-01, QW-05, QW-02, QW-08 e MT-01.
- **Validação:** FE com lint, `lint:css` (Stylelint), typecheck, 126 testes unitários, build e 44 E2E verdes (18 funcionais + 26 de regressão visual).
- **Desvios da especificação:**
  - QW-02:
    - As definições do glossário usam `<abbr title>` como solução provisória até o Tooltip do MT-02.
    - O card de Concentração só existe no modo API, então no mock o card de Alinhamento ocupa a linha.
  - QW-08: o `<figure role="img">` deixa o conteúdo interno apresentacional, por isso não há tabela `sr-only`; o `aria-label` lista todas as participações, sem valores absolutos.
  - MT-01:
    - O `App.css` foi dividido em **blocos contíguos**, não por prefixo, para preservar a cascata exatamente.
    - As cores usam duas camadas: paleta primitiva de 58 tokens e tokens semânticos. 95 literais foram aproximados ao primitivo mais próximo, dentro da tolerância visual de 1%.
    - `no-descending-specificity` ficou desligada, porque o CSS legado depende da ordem.
    - As duas únicas exceções a `!important` estão documentadas: *reduced motion* e os utilitários `.positive`/`.negative`.
    - A regressão visual (prevista no MT-08) foi antecipada para proteger a refatoração.
    - As cores das classes continuam em `CLASS_META` (TS), porque os atributos SVG do Recharts não resolvem `var()`.
- **Riscos:**
  - As capturas de referência são específicas da plataforma (`*-win32.png`); em CI Linux será preciso gerar outras.
  - Novas regras de CSS precisam respeitar a posição na cascata.

#### Onda 2 — MT-02 concluído
- **Implementação:** `src/shared/ui/` agora reúne os primitivos compartilhados e o barrel `index.ts`; `ToastProvider` foi montado em `AppProviders`, com feedback de sucesso nas mutações de carteira/conta internacional e metas internacionais.
- **UX e acessibilidade:** os três diálogos solicitados usam `<dialog>`/`showModal`; os avatares migrados usam fallback por ticker; estados vazios têm ação contextual; falhas de seção migradas usam `ErrorState` com retry; há cobertura de foco devolvido, Escape, ARIA, teclado, retry e anúncios de toast.
- **Critérios:** `rg "style=\{\{" src` encontra 10 ocorrências, todas valores de apresentação dinâmicos; não há `role="dialog"` manual.
- **Documentação:** arquitetura e wireframes atualizados em `docs/FRONTEND-ARCHITECTURE.md` e `docs/FRONTEND-UX-WIREFRAMES.md`.
- **Validação FE:** `npm run lint`, `npm run lint:css`, `npm run typecheck`, `npm test` (25 arquivos/137 testes), `npm run build` e `npm run test:e2e` (44 testes) passaram.
- **Capturas:** atualizadas as baselines desktop/mobile de Ativo e a baseline mobile de Rebalanceamento após a migração visual dos avatares.
- **Desvios:** `EmptyState` mantém a prop `detail` (em vez de `description`) para preservar os usos existentes; `npm run format:check` ainda aponta 14 arquivos e a formatação global fica para o restante de MT-03, evitando misturar a etapa de formatação neste commit.
- **Próximo:** QW-11, depois QW-12, QW-14 e MT-08.

#### QW-06 — concluído
- **Implementação:** exclusão de carteira e movimentação agora exige confirmação por diálogo; carteira requer digitação exata do nome persistido, exclusão da última carteira abre diretamente a criação com aviso; falha ao copiar Markdown aparece inline com `role="status"`.
- **Acessibilidade e privacidade:** confirmação usa `<dialog>` nativo, foco inicial explícito e devolução de foco; quantidade na descrição da movimentação respeita `hideValues`.
- **Documentação FE:** arquitetura e wireframes atualizados.
- **Validação FE:** `npm run lint`, `npm run lint:css`, `npm run typecheck`, `npm test` (27 arquivos/139 testes), `npm run build` e `npm run test:e2e` (44 testes) passaram; `rg "window\.confirm|[^.]alert\(" src` não encontrou ocorrências.
- **Desvios:** `ConfirmDialog` foi reutilizado de `src/shared/ui/` (criado em MT-02), não recriado no caminho antigo `src/shared/components/`; o foco inicial é aplicado via `data-dialog-autofocus` porque o polyfill do jsdom não reproduz o foco nativo.
- **Próximo:** QW-11, respeitando a ordem da Onda 2.

#### Estado atual — 2026-12-01
- **Onda 2:** em andamento; MT-02 e QW-06 concluídos (2 de 6 itens). QW-11 é o próximo; QW-12, QW-14 e MT-08 permanecem pendentes. Não avançar para a Onda 3 até concluir e validar todos os itens da Onda 2.
- **Branch publicada:** `feat/evolucao-investize` foi enviada para `origin` nos repositórios `investment-app`, `investment-app-frontend` e `CotaTrack`. No CotaTrack, o head publicado inclui o commit preexistente `1464717` (`feat: conta exterior (WIP existente)`); esse trabalho permanece fora do escopo de MT-02/QW-06 e deve ser considerado ao preparar PRs.
