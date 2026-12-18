---
name: investize-api-feature
description: Implement, extend, or debug an Investize backend feature or API flow. Use for REST endpoints, authentication and authorization, portfolio and movement workflows, imports, summaries, persistence, validation, market-data integration, or business rules.
---

# Desenvolver na API Investize

1. Leia `.github/copilot-instructions.md`, o README relevante e os testes/call sites da funcionalidade. Trace o fluxo de ponta a ponta antes de editar: controller em `infrastructure/web`, DTOs em `application/dto`, caso de uso em `application/service`, modelo/repositorio em `domain` e integracao em `infrastructure`.
2. Mantenha as responsabilidades existentes: controllers fazem a fronteira HTTP e validacao de entrada; servicos orquestram regras e transacoes; repositories encapsulam acesso a dados; adaptadores encapsulam sistemas externos. Use injecao por construtor e siga nomes/pacotes vizinhos.
3. Determine se a operacao e leitura ou escrita e aplique `@Transactional(readOnly = true)` ou `@Transactional` conforme o padrao do servico. Use `@Valid` nos DTOs HTTP e mantenha validacoes dependentes do estado atual no caso de uso.
4. Em qualquer operacao que recebe ID de carteira ou movimento, verifique a autorizacao do recurso no servico (`PortfolioSecurity`/`AssetMovementSecurity` e `@PreAuthorize`). Autenticacao JWT nao implica propriedade; cubra leitura e escrita com usuario dono e nao dono.
5. Preserve o modelo de dominio e fluxos existentes. Antes de recalcular posicoes, consulte `PositionLedger`; mantenha movimentos, ajustes, importacoes e contextos de mercado consistentes. Erros de importacao ou de dependencias externas devem continuar explicitos.
6. Use `BigDecimal` em valores monetarios, precos, quantidades e alocacoes; escolha escala e `RoundingMode` explicitamente. Preserve moeda, mercado, datas e unidades do contrato em toda conversao.
7. Para cotacoes, use as interfaces/roteamento de `MarketDataProviders` e as regras de frescor aplicaveis. Preserve fonte e timestamps, rejeite respostas invalidas e nao converta indisponibilidade/stale em um valor ficticio.
8. Para persistencia, crie migration Flyway versionada nova e mantenha Hibernate em validacao do schema. Nao reescreva migrations aplicadas. Os testes usam H2 compativel com PostgreSQL.
9. Preserve o formato de erro do `GlobalExceptionHandler` (timestamp, status, codigo estavel e details) e lance excecoes especificas para falhas esperadas; nao esconda erros em respostas de sucesso ou defaults silenciosos.
10. Ao mudar um contrato, siga a cadeia de consumidores: endpoints/OpenAPI, frontend adapter/DTO, testes e o adapter CotaTrack quando a resposta de cotacao for afetada. Mantenha compatibilidade ou documente e teste intencionalmente a alteracao.
11. Adicione testes focados na regra ou no comportamento HTTP. Use testes unitarios para calculos deterministas; use `@SpringBootTest`, `MockMvc` e `@WithMockUser` para contratos, validacao e autorizacao. Verifique resultados e invariantes observaveis, nao apenas detalhes internos.
12. Execute primeiro o teste/classe relevante (`.\mvnw.cmd "-Dtest=Classe#metodo" test` ou `.\mvnw.cmd -Dtest=Classe test`) e depois aumente o escopo se necessario. Se faltar `dev.jaoow:api:1.0-SNAPSHOT` e existir clone adjacente de CotaTrack, siga o comando nas instrucoes do repositorio.

Consulte documentacao de dominio quando a tarefa atingir uma regra documentada. Para alteracoes de sugestoes de aporte, `docs/MOTOR-DE-RECOMENDACAO.md` descreve os limites e resultados esperados; nao trate essa regra especifica como pressuposto para outras features. Sugestoes e rebalanceamentos sao simulacoes, nunca ordens.
