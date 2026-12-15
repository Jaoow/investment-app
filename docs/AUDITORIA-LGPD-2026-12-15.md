# Auditoria de privacidade e LGPD — Investize

**Data:** 15/12/2026
**Escopo:** API Spring Boot em `investment-app` e SPA React em `investment-app-frontend`.
**Tipo:** revisão estática do código e dos documentos versionados; não é parecer jurídico, pentest ou certificação de conformidade.

## 1. Resumo executivo

O Investize processa dados de cadastro e dados financeiros vinculados a uma pessoa: posições, movimentações, metas, cotações e histórico de importação. Embora dados financeiros não sejam, por si só, uma categoria de dado pessoal sensível listada no art. 5º, II, da LGPD, sua exposição pode causar impacto significativo ao titular e exige controles proporcionais.

**Conclusão:** há controles técnicos positivos, mas foram identificadas lacunas relevantes de transparência e atendimento aos direitos do titular, além de dois riscos concretos de exposição ligados ao compartilhamento público. Os pontos mais urgentes são:

1. impedir que tokens de compartilhamento sejam capturados por logs do proxy;
2. tornar explícito quais dados financeiros um link público compartilha;
3. estabelecer revogação efetiva de sessões no servidor;
4. criar aviso de privacidade e fluxo de atendimento/exclusão de conta.

Não foi encontrada evidência de persistência do arquivo XLSX original. O sistema processa o arquivo e armazena movimentações e metadados do import. Também não foi encontrado uso de analytics de terceiros no código-fonte do frontend inspecionado.

## Checklist de execução

Status atualizado em 15/12/2026 após a primeira rodada de correções:

- [x] **LGPD-01 — token em logs locais do proxy:** adicionados `access_log off` na rota proxied de compartilhamento e `Cache-Control: no-store`/`Referrer-Policy: no-referrer` na resposta. **Pendente:** confirmar comportamento nos proxies, CDN e coletores de logs do ambiente implantado.
- [x] **LGPD-02 — quantidade no modo sem valores:** `includeValues=false` agora retorna apenas os tickers; quantidade segue disponível somente quando o usuário inclui valores. README e teste de integração atualizados.
- [x] **LGPD-03 — revogação no servidor:** criada sessão persistida com hash do refresh token, rotação, revogação no logout, invalidação de sessão ao reutilizar refresh token antigo e verificação de sessão ativa em cada requisição autenticada. Sessões revogadas/expiradas são removidas por rotina horária; testes backend/frontend adicionados.
- [ ] **LGPD-03 — tokens no navegador:** avaliação técnica concluída; recomendada migração para refresh cookie `HttpOnly` e access token apenas em memória. Implementação ainda pendente e requer validação de segurança/UX.
- [x] **LGPD-05 — nome do arquivo nos logs:** removido o nome original da planilha do log do parser.
- [ ] **LGPD-04 — aviso e direitos do titular:** bloqueado. Controlador/contato ainda “a definir”; retenção/exclusão aguarda jurídico; não há aviso aprovado. Não publicar texto legal presumido.
- [ ] **LGPD-05 — retenção dos metadados B3 e logs:** definir prazo e validar se nome do arquivo, hash e erro bruto são necessários no histórico persistido.
- [ ] **LGPD-06 — provedores:** inventariar fluxos e revisar contratos/termos, países e suboperadores, incluindo a cadeia CotaTrack.
- [ ] **LGPD-07 — aviso financeiro e CVM:** obter validação jurídica/regulatória das sugestões personalizadas e do texto de risco.

## 2. Critérios e limitações

A avaliação considera, entre outros pontos, os princípios de finalidade, adequação, necessidade, transparência, segurança e prevenção (art. 6º); o dever de informação sobre o tratamento (art. 9º); os direitos do titular (art. 18); e os deveres de segurança e resposta a incidentes (arts. 46 e 48). A base legal deve ser definida para cada finalidade: **consentimento não é a única base legal possível nem deve ser presumido como obrigatório para todo tratamento**.

Não foram auditados: ambiente de produção, configuração final do proxy/TLS, banco e backups reais, políticas de retenção operacional, contratos e termos dos provedores, controles da infraestrutura ou o código interno do CotaTrack. O `.env.local` não foi aberto e nenhum valor dele foi copiado para este documento. A verificação de logging do Nginx considera o comportamento padrão da imagem `nginx:1.27-alpine`; confirme a configuração efetiva do ambiente implantado.

## 3. Achados

### LGPD-01 — Token de compartilhamento pode ser registrado pelo proxy

**Severidade: Alta — confirmar nos logs do ambiente.**

O token público é incluído no caminho retornado ao criador do compartilhamento e dá acesso ao snapshot da carteira. A API registra o padrão da rota, mas o proxy Nginx não define access log redigido nem desativado. A imagem padrão do Nginx registra a linha da requisição, que normalmente inclui o caminho completo. Assim, o token pode acabar em logs do container, agregadores ou backups de logs e permanecer utilizável até expirar ou ser revogado.

**Evidências:** [PortfolioShareService.java](../src/main/java/dev/jaoow/investmentapp/application/service/PortfolioShareService.java#L75), [PublicPortfolioShareController.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/PublicPortfolioShareController.java#L17), [nginx.conf](../../investment-app-frontend/nginx.conf#L12), [Dockerfile do frontend](../../investment-app-frontend/Dockerfile#L9). O logger do backend usa o padrão da rota, conforme [RequestObservabilityFilter.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/RequestObservabilityFilter.java#L47) e a seção de [observabilidade do README](../README.md#L189).

**Correções sugeridas:**

- Redigir o token do caminho nos access logs do proxy ou desativar esses logs para essa rota; validar também logs de CDN, balanceador, APM e SIEM.
- Definir `Cache-Control: no-store` para respostas de compartilhamento e evitar registrar tokens em logs de aplicação, suporte e analytics.
- Documentar quem pode acessar o link e por quanto tempo; manter expiração curta e revogação simples.

**Status:** controles de `no-store`, `no-referrer` e desativação do access log na rota de compartilhamento foram aplicados no código. A validação de infraestrutura externa ainda está pendente.

### LGPD-02 — `includeValues=false` ainda revela ativos e quantidades

**Severidade: Alta — exposição de dado financeiro por compartilhamento público.**

Quando `includeValues` é falso, o serviço deixa de buscar cotações, mas continua retornando ticker e quantidade. O teste de integração existente confirma que `quantity` é retornado nesse modo. Esses campos permitem inferir composição e dimensão da carteira, especialmente quando combinados com cotações públicas.

**Evidências:** [PortfolioShareService.java](../src/main/java/dev/jaoow/investmentapp/application/service/PortfolioShareService.java#L68), [PortfolioShareService.java](../src/main/java/dev/jaoow/investmentapp/application/service/PortfolioShareService.java#L134), [PortfolioShareIntegrationTests.java](../src/test/java/dev/jaoow/investmentapp/PortfolioShareIntegrationTests.java#L104).

**Correções sugeridas:**

- Separar a seleção de campos compartilhados: ativos, quantidades, cotações e valores; não usar apenas um booleano ambíguo.
- Exibir prévia da resposta pública antes da criação e explicar que quantidades/ativos também revelam dados patrimoniais.
- Criar testes para cada combinação de campos e garantir que os campos não selecionados não apareçam na resposta.

**Status:** corrigido parcialmente: com `includeValues=false`, a resposta agora contém apenas símbolos de ativos, e o teste de integração verifica a ausência de quantidade/preço/valor. Ainda não existe interface de criação/prévia de compartilhamento na SPA.

### LGPD-03 — Logout apenas local e refresh token sem revogação no servidor

**Severidade: Alta — risco de acesso residual em caso de token copiado ou roubado.**

O frontend guarda access token e refresh token em `localStorage`. O logout remove os valores do navegador e limpa o cache em memória, mas não há revogação do refresh token no servidor. Os tokens são JWTs stateless; o refresh token tem validade configurada de sete dias. Um token copiado antes do logout continua válido até expirar, salvo rotação da chave ou outra intervenção operacional.

**Evidências:** [portfolioApi.ts](../../investment-app-frontend/src/services/portfolioApi.ts#L449), [AuthProvider.tsx](../../investment-app-frontend/src/app/context/AuthProvider.tsx#L55), [AuthService.java](../src/main/java/dev/jaoow/investmentapp/application/service/user/AuthService.java#L42), [JwtService.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/security/JwtService.java#L51), [application.properties](../src/main/resources/application.properties#L6).

**Correções sugeridas:**

- Implementar sessão de refresh persistida no servidor, guardar hash do token, rotacioná-lo a cada uso e invalidar a família em logout, troca de senha e exclusão da conta.
- Avaliar BFF ou cookie `HttpOnly`, `Secure` e `SameSite` com proteção CSRF apropriada. Se mantiver tokens no browser, reduzir exposição e revisar a estratégia contra XSS.
- Testar que um refresh token antigo ou revogado não pode gerar novos tokens e que logout invalida a sessão no servidor.

**Status:** revogação, rotação, detecção de reutilização e invalidação do access token foram implementadas por sessão e cobertas por testes. Persistência dos tokens no `localStorage` permanece como risco em caso de XSS. A avaliação técnica da migração está registrada na seção 7; a mudança de código ainda não foi autorizada.

### LGPD-04 — Aviso de privacidade e atendimento aos direitos não encontrados no fluxo

**Severidade: Alta — lacuna de transparência e governança a validar juridicamente.**

O cadastro solicita nome, e-mail e senha, mas o formulário inspecionado não apresenta link para aviso de privacidade nem informa finalidades, categorias de dados, compartilhamentos, retenção ou canal de contato. Na API de autenticação há cadastro e consulta do perfil, mas não foi encontrado endpoint ou fluxo de exclusão da conta. Excluir uma carteira não exclui a conta nem necessariamente encerra todos os tratamentos ligados a ela.

**Evidências:** formulário de [AuthPage.tsx](../../investment-app-frontend/src/features/auth/pages/AuthPage.tsx#L238), rotas em [AuthController.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/AuthController.java#L27), operações de perfil/cadastro em [UserService.java](../src/main/java/dev/jaoow/investmentapp/application/service/user/UserService.java#L65), exclusão de carteira em [PortfolioController.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/PortfolioController.java#L56).

**Correções sugeridas:**

- Publicar aviso de privacidade acessível no cadastro e nas configurações, com controlador, finalidades, bases legais, dados tratados, destinatários, retenção, direitos e canal de contato.
- Implementar fluxo de exclusão da conta que também trate carteiras, compartilhamentos, importações e demais dados associados, explicitando retenções que tenham fundamento legal aplicável.
- Definir processo para confirmação de tratamento, acesso, correção, eliminação, portabilidade e demais solicitações; manter registro da versão do aviso apresentada e das escolhas do usuário quando relevante.
- Submeter bases legais, prazos e texto do aviso ao encarregado/jurídico. Não condicionar o uso a consentimento genérico se outra base legal for aplicável.

### LGPD-05 — Metadados de importação e erros persistidos sem prazo identificado

**Severidade: Média — minimização e retenção.**

O histórico guarda o nome original e o hash do arquivo e pode guardar mensagem de erro. O nome original também aparece no log do parser. Nomes de arquivo podem conter identificadores pessoais; mensagens técnicas podem armazenar detalhes desnecessários. O hash é usado para idempotência e pode ser dado pseudonimizado quando vinculado à conta. Não foi identificada gravação do arquivo original no armazenamento persistente.

**Evidências:** [B3ImportHistory.java](../src/main/java/dev/jaoow/investmentapp/domain/entity/B3ImportHistory.java#L27), [B3NegotiationImportService.java](../src/main/java/dev/jaoow/investmentapp/application/service/b3/B3NegotiationImportService.java#L88), [B3NegotiationImportService.java](../src/main/java/dev/jaoow/investmentapp/application/service/b3/B3NegotiationImportService.java#L138), [B3ExcelNegotiationParser.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/b3/B3ExcelNegotiationParser.java#L115).

**Correções sugeridas:**

- Remover o nome do arquivo de logs; se necessário no histórico, limitar o tamanho, sanitizar e informar sua finalidade.
- Não persistir exceção bruta sem necessidade; guardar código de erro e mensagem segura, sem conteúdo de planilha ou detalhes internos.
- Definir prazo para histórico, hashes e logs, incluindo backups; automatizar expurgo e documentar exceções de retenção.
- Manter os dados de negociação necessários ao serviço, mas inventariar campos e justificar cada retenção.

**Status:** nome original removido do log do parser. Nome/hash/mensagem de erro ainda persistem no histórico; prazo e necessidade permanecem para decisão.

### LGPD-06 — Símbolos de ativos enviados a provedores de mercado

**Severidade: Média — transparência e gestão de operadores.**

O fluxo de importação pode enviar símbolos de ativos à brapi para resolução; consultas de mercado também dependem de provedores. Não encontrei envio explícito de nome, e-mail ou identificador da carteira nessa chamada, mas a lista de ativos pode revelar estratégia quando associada ao contexto do investidor. O tratamento feito por CotaTrack e provedores subsequentes não foi auditado neste trabalho.

**Evidências:** chamada de resolução em [B3NegotiationImportService.java](../src/main/java/dev/jaoow/investmentapp/application/service/b3/B3NegotiationImportService.java#L172), integração HTTP em [BrapiClient.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/client/BrapiClient.java).

**Correções sugeridas:**

- Registrar no inventário de tratamento quais símbolos/campos são enviados a cada provedor, finalidade, país, retenção e suboperadores.
- Revisar termos, contratos, bases legais e mecanismos aplicáveis a transferências internacionais; descrever os destinatários no aviso de privacidade.
- Evitar enviar outros identificadores do titular ou da carteira que não sejam necessários para obter as cotações.

### LGPD-07 — Avisos de investimento são úteis, mas merecem revisão de escopo

**Severidade: Média — risco de entendimento do usuário e enquadramento regulatório.**

O produto informa que sugestões são simulações, não constituem consultoria nem ordem de compra, e que custos e impostos não estão incluídos. Isso é positivo. Porém, as sugestões são calculadas com base em metas e dados da carteira; a redação do aviso, por si só, não define o enquadramento da atividade. Não identifiquei no aviso destacado informação clara sobre possibilidade de perda, ausência de garantia de resultado ou limites/defasagem das cotações.

**Evidências:** texto do simulador em [ContributionPages.tsx](../../investment-app-frontend/src/features/contributions/pages/ContributionPages.tsx#L46) e aviso exibido em [ContributionPages.tsx](../../investment-app-frontend/src/features/contributions/pages/ContributionPages.tsx#L403).

**Correções sugeridas:**

- Manter o aviso junto à sugestão, em linguagem legível, com fonte/data da cotação, riscos de mercado, possibilidade de perda e ausência de garantia.
- Distinguir claramente simulação, recomendação e execução; informar que o sistema não envia ordens, quando aplicável.
- Solicitar avaliação jurídica/regulatória específica da personalização das sugestões e do enquadramento perante a CVM. A frase “não é consultoria” não substitui essa análise.

## 4. Controles positivos observados

- Senhas são codificadas com BCrypt em [SecurityConfig.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/config/SecurityConfig.java#L63).
- A resposta de perfil não inclui o hash da senha em [UserResponse.java](../src/main/java/dev/jaoow/investmentapp/application/dto/response/UserResponse.java).
- Tokens de compartilhamento usam valor aleatório, hash no banco, expiração e revogação em [PortfolioShareService.java](../src/main/java/dev/jaoow/investmentapp/application/service/PortfolioShareService.java#L67).
- O filtro de acesso da API registra o padrão da rota, evitando incluir o caminho dinâmico no evento próprio da aplicação em [RequestObservabilityFilter.java](../src/main/java/dev/jaoow/investmentapp/infrastructure/web/RequestObservabilityFilter.java#L47).
- O modo “Ocultar valores” é claramente descrito como ocultação na interface em [SettingsPage.tsx](../../investment-app-frontend/src/features/settings/pages/SettingsPage.tsx#L184); há testes de apresentação em [privacy.test.tsx](../../investment-app-frontend/src/shared/privacy.test.tsx).
- A política CSP restringe scripts à própria origem em [security-headers.conf](../../investment-app-frontend/nginx/security-headers.conf#L1).

## 5. Plano recomendado de correção

| Prioridade | Ação |
|---|---|
| P0 | **Parcialmente concluído:** proteger o token nos logs da rota no Nginx do repositório e limitar campos públicos; confirmar proxies externos e produção. |
| P1 | **Concluído no código:** revogar sessões e testar logout, rotação e reutilização de refresh token. Avaliar ainda o armazenamento em `localStorage`. |
| P1 | **Pendente de decisões:** aviso de privacidade, exclusão de conta e atendimento aos direitos do titular. |
| P2 | **Parcialmente concluído:** removido nome do arquivo de logs; falta definir retenção de históricos, erros, logs e backups. |
| P2 | **Pendente:** inventário de provedores, fluxos de dados e contratos, incluindo CotaTrack e fornecedores de cotações. |
| P2 | **Pendente:** revisão jurídica dos avisos financeiros e do recurso de sugestões personalizadas. |

**Validação de encerramento sugerida:** testes automatizados para campos compartilhados, token revogado e logout efetivo; inspeção dos logs do proxy com chamadas de compartilhamento; comprovação do fluxo de exclusão e expurgo; revisão do aviso e inventário de provedores pelo encarregado/jurídico.

## 6. Validação da rodada de correções

- Backend: `.\mvnw.cmd '-Dtest=PortfolioShareIntegrationTests,AuthIntegrationTests' test` — **6 testes aprovados**.
- Frontend: `npm test -- src/services/portfolioApi.test.ts src/app/layout/AppShell.test.tsx src/features/settings/pages/SettingsPage.test.tsx` — **39 testes aprovados**.
- Frontend: `npm run typecheck` e ESLint nos arquivos alterados — **aprovados**.
- `git diff --check` — sem erros de whitespace.
- **Pendente:** não há Nginx nem Docker disponível neste ambiente; a sintaxe do proxy e os logs efetivos da imagem/deploy precisam ser verificados em CI ou no ambiente implantado. A suíte completa e o banco PostgreSQL de produção não foram executados.

## 7. Avaliação técnica: tokens no navegador

**Decisão de produto recebida:** avaliar migração para cookie `HttpOnly`/BFF. Nenhuma alteração de autenticação foi feita nesta avaliação.

O deploy já encaminha `/api/*` pelo Nginx do frontend ao backend, e o proxy Vite faz o mesmo no desenvolvimento. Assim, o navegador pode chamar a API na mesma origem; não é necessário criar um BFF separado nem habilitar CORS com credenciais para esse fluxo. O backend hoje devolve access e refresh tokens no JSON, enquanto o frontend guarda ambos em `localStorage` e os envia em corpos de requisição.

**Caminho recomendado:** manter o access token como bearer em memória apenas e mover o refresh token para cookie `HttpOnly`, `Secure` em produção/TLS, `SameSite=Strict`, com escopo de caminho restrito à API de autenticação. O endpoint de refresh deve ler o cookie, rotacioná-lo e devolver somente o access token; login deve definir o cookie e logout revogar a sessão e expirar o cookie. O bootstrap do frontend deve tentar restaurar a sessão por refresh após recarregar a página. O proxy remove o prefixo `/api` antes de chegar ao backend, então o caminho do cookie precisa ser reescrito/configurado para corresponder ao caminho visível pelo navegador, tanto no Nginx quanto no proxy de desenvolvimento.

**Controles e testes necessários antes de concluir:**

- Rejeitar chamadas cross-origin a refresh/logout (validar `Origin`/Fetch Metadata e conteúdo esperado); não tratar `SameSite` isoladamente como proteção CSRF.
- Não habilitar `Secure=false` em produção. Cobrir desenvolvimento HTTP local com configuração explícita separada, sem relaxar o padrão de produção.
- Coordenar refresh simultâneo entre abas: a reutilização do refresh anterior hoje revoga a sessão; duas abas concorrentes poderiam causar logout inesperado.
- Atualizar testes de login, bootstrap após reload, rotação, replay, logout e sessão expirada; validar em navegador que o refresh não é acessível por JavaScript (`document.cookie`/Web Storage), nem aparece em URLs ou logs.
- Confirmar no deploy os atributos/path de `Set-Cookie`, TLS, reverse proxy e origens reais antes de remover o suporte legado a tokens no body.

**Conclusão:** viável sem BFF dedicado no deploy documentado; é uma mudança moderada no contrato de autenticação e no bootstrap do frontend. A recomendação é implementar refresh cookie + access token em memória, preservando bearer auth nas demais APIs. A implementação permanece pendente de autorização explícita e validação em ambiente HTTPS.
