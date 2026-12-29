# Instruções do Copilot

## Contexto e arquitetura

Este repositório contém a API REST do Investize (Java 21, Spring Boot 3.3 e Maven). O frontend React é mantido em outro repositório; não presuma que telas ou lógica de interface pertençam a este projeto.

O fluxo principal segue estas camadas:

- `infrastructure/web`: endpoints REST finos, que validam DTOs de entrada e delegam casos de uso.
- `application`: serviços de aplicação, DTOs, modelos de cálculo, exceções e regras de negócio.
- `domain`: entidades JPA, repositórios e tipos do domínio.
- `infrastructure`: integrações externas, configuração, segurança e adaptadores web.

As carteiras guardam movimentos; serviços como `PositionLedger` consolidam posições para resumos e simulações. O mercado da carteira determina moeda, catálogo e provedor de dados. A seleção de provedores passa por `MarketDataProviders` e interfaces da aplicação; mantenha regras de cotação e frescor fora dos controllers. O adaptador CotaTrack integra o motor de cotações como dependência externa.

Sugestões de aporte e rebalanceamentos são simulações: não criam movimentos nem enviam ordens. A lógica de aporte está em `application/service/recommendation`; preserve seus limites de gap, classe e caixa, unidades inteiras e saldo residual. Consulte [docs/MOTOR-DE-RECOMENDACAO.md](../docs/MOTOR-DE-RECOMENDACAO.md) antes de alterar esse comportamento.

## Build e testes

Use o Maven Wrapper na raiz. Se a dependência `dev.jaoow:api:1.0-SNAPSHOT` do CotaTrack ainda não estiver instalada no Maven local e houver um clone adjacente em `..\CotaTrack`, instale-a antes:

```powershell
.\mvnw.cmd -f ..\CotaTrack\pom.xml -pl api -am install -DskipTests
```

O workflow [maven.yml](workflows/maven.yml) fixa a revisão do CotaTrack usada na CI.

```powershell
# Suite completa
.\mvnw.cmd test

# Um teste/classe
.\mvnw.cmd -Dtest=SuggestionIntegrationTests test

# Um método de teste
.\mvnw.cmd "-Dtest=RecommendationAllocatorTests#ranksAndDistributesByProjectedGapRatherThanCeilingDiscount" test

# Empacotar
.\mvnw.cmd package
```

Os testes usam H2 em modo compatível com PostgreSQL; não precisam de um PostgreSQL local. Para executar a API localmente, siga o setup do [README.md](../README.md): ele configura PostgreSQL e `.env.local` antes de iniciar a aplicação.

## Convenções do repositório

- Nunca inclua a linha `Co-authored-by` nas mensagens dos commits que você criar neste repositório.
- Mantenha cada responsabilidade na camada existente: controllers tratam HTTP, serviços orquestram casos de uso e regras, repositórios acessam dados e adaptadores encapsulam provedores externos. Use injeção por construtor nos componentes Spring.
- Endpoints que recebem IDs de carteira devem aplicar autorização de proprietário no serviço, normalmente com `@PreAuthorize` e `PortfolioSecurity`. Ao adicionar um fluxo desse tipo, teste tanto o proprietário quanto outro usuário; autenticação por si só não autoriza acesso à carteira.
- Use `@Transactional` nos limites de escrita e `@Transactional(readOnly = true)` nas consultas, seguindo os serviços existentes. Controllers aplicam `@Valid` aos DTOs de requisição; regras que dependem do estado do domínio permanecem no serviço.
- Valores financeiros, preços, quantidades e cálculos de alocação usam `BigDecimal`; defina escala e `RoundingMode` explicitamente quando dividir ou arredondar. Não use `double` em novos cálculos financeiros.
- Propague falhas de domínio como exceções específicas. `GlobalExceptionHandler` converte-as em respostas HTTP com timestamp, status e código estável; preserve esse formato e não esconda falhas de provedores ou importações.
- A autenticação é JWT stateless. Rotas públicas são exceções explícitas na configuração de segurança; mantenha o padrão autenticado e cubra alterações de acesso com testes.
- Flyway é a fonte de verdade do schema (`src/main/resources/db/migration`); Hibernate está configurado para validar o schema. Para mudanças de banco, adicione uma migration versionada nova em vez de alterar uma migration já existente.
- Os testes usam JUnit 5. Regras determinísticas têm testes unitários focados; fluxos HTTP e autorização usam `@SpringBootTest`, `MockMvc` e, quando necessário, `@WithMockUser`. Verifique invariantes observáveis, como limites financeiros, erros HTTP e isolamento entre usuários.
- Siga a formatação Java já usada: quatro espaços de indentação, classes e métodos agrupados por pacote/camada e nomes de teste que expressem o comportamento esperado.

## Documentação de referência

- [README.md](../README.md): setup local, configuração, dependências e limites funcionais.
- [docs/MOTOR-DE-RECOMENDACAO.md](../docs/MOTOR-DE-RECOMENDACAO.md): regras e contratos da simulação de aporte.
- [docs/PLANO-INVESTIZE.md](../docs/PLANO-INVESTIZE.md): contexto e decisões de produto; valide detalhes de implementação no código e no README, pois partes do plano registram estados históricos.
