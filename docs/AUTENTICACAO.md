# Autenticacao e gestao de conta

## Estado atual

Esta implementacao e parcial e nao deve ser interpretada como pronta para
implantacao publica. O cadastro e o login por senha continuam disponiveis sem
exigir verificacao de email. Nao ha limitacao de tentativas de autenticacao ou
de reautenticacao nesta aplicacao. O access token e o refresh token ainda sao
armazenados no navegador; XSS pode expo-los. A rotacao de refresh nao coordena
abas diferentes, podendo revogar a sessao por uso concorrente. O cadastro
informa se um email ja existe; tempos de resposta da recuperacao tambem podem
permitir enumeracao. Contas antigas podem ter sido criadas com senhas maiores
que o limite de 72 bytes do BCrypt; essas credenciais legadas ainda precisam
de uma estrategia de migracao e substituicao.
E necessario tratar esses riscos antes de disponibilizar o servico publicamente.

A migration V19 classifica os emails existentes como `LEGACY_ASSUMED`, por
decisao de compatibilidade. Isso nao comprova a posse do email. Novas contas
sao `UNVERIFIED`; apenas um desafio valido muda o estado para `VERIFIED`.
Quando a entrega de recuperacao for habilitada, um email legado assumido
permitira redefinicao de senha mesmo sem prova historica de posse: se estiver
incorreto ou tiver mudado de dono, isso pode resultar em tomada de conta. A
politica e esse risco devem ser revisados antes de ativar a recuperacao.
Como ainda nao existe provedor de entrega, novas contas continuam conseguindo
entrar sem confirmacao para preservar o fluxo atual. A mudanca para bloqueio
exige entrega real, reenvio, tratamento de indisponibilidade e atualizacao da
interface de cadastro.

## Funcionalidades pendentes

Status baseado no codigo versionado; integracoes reais e configuracao de
producao nao foram validadas.

- [ ] **Cadastro e verificacao de email - incompletos:** novas contas entram
  com email `UNVERIFIED` e conseguem fazer login sem confirmacao. O cadastro
  nao envia confirmacao automaticamente nem bloqueia o acesso ate a verificacao.
  Definir e implementar o fluxo completo apos existir entrega real.
- [ ] **Envio de email - indisponivel:** os adaptadores padrao de verificacao
  e recuperacao retornam `503`; nenhum email ou codigo e enviado. Implementar
  provedor configuravel, entrega transacional confiavel, reenvio, tratamento de
  falhas e testes com a integracao real. Os mocks sao usados apenas em testes.
- [ ] **Recuperacao de senha - incompleta:** existem endpoints, desafios de
  uso unico e formulario, mas o fluxo nao funciona de ponta a ponta sem envio
  de email. Emails `UNVERIFIED` nao recebem desafio; para `LEGACY_ASSUMED`,
  revisar o risco de tomada de conta antes de ativar a entrega.
- [ ] **Alteracao de email - incompleta:** senha atual e confirmacao do novo
  endereco sao exigidas, mas a entrega do codigo esta indisponivel. Validar o
  fluxo completo, conflitos e notificacoes com um provedor real.
- [ ] **Google, Apple e Microsoft - indisponiveis:** o adaptador padrao nao
  autentica; login e vinculacao retornam `503`. Implementar e validar os
  clientes OIDC, callbacks e verificacoes de seguranca de cada provedor.
- [ ] **Vinculacao e desvinculacao - incompletas:** o dominio e os endpoints
  existem, mas dependem de identidade verificada por um provedor real. Nao ha
  interface para iniciar OAuth ou gerenciar vinculos, nem cadastro automatico
  por provedor. Nunca vincular contas automaticamente apenas pelo email.
- [ ] **Sessoes e armazenamento - incompletos:** listagem, revogacao e logout
  existem, mas os tokens permanecem no `localStorage` e o refresh nao e
  coordenado entre abas. Migrar o refresh para cookie protegido, o access token
  para memoria, adicionar protecao CSRF adequada e testar concorrencia e logout.
  A listagem apresenta datas, sem identificacao de dispositivo ou localizacao.
- [ ] **Protecao contra abuso - nao implementada:** faltam limites de
  tentativas para login, reautenticacao, recuperacao e desafios. O cadastro
  revela se o email ja existe e a recuperacao pode permitir enumeracao por
  diferencas de tempo. Definir controles e respostas apropriados para a
  implantacao, inclusive em multiplas instancias.
- [ ] **Credenciais legadas - incompletas:** contas antigas podem ter senhas
  acima de 72 bytes UTF-8, limite do BCrypt. Novas senhas respeitam esse limite,
  mas falta uma estrategia de identificacao e substituicao das antigas.
- [ ] **Exclusao de conta e LGPD - incompletas:** o banco operacional remove
  conta e dados vinculados, mas nao ha retencao seletiva, suspensao juridica ou
  exclusao automatica de backups, logs, provedores e copias externas. Validar
  obrigacoes e procedimentos com o controlador e o juridico antes da producao.
- [ ] **Implantacao e testes externos - pendentes:** validar migrations e
  rollback em PostgreSQL, configuracao TLS e cookies no ambiente implantado,
  alem dos fluxos reais de email e dos tres provedores. Os testes com mocks
  nao comprovam entrega, identidade ou conformidade de producao.

## Contratos implementados

- `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`,
  `POST /auth/logout`: contratos legados de cadastro, sessao e tokens.
- `GET /auth/me` e `PUT /auth/me`: leem o perfil ou alteram apenas o nome.
  A resposta inclui `emailVerification`.
- `DELETE /auth/me`: recebe `{"password":"..."}` e exclui, em transacao,
  a conta, suas carteiras e os dados operacionais dependentes. A senha atual
  e obrigatoria; access e refresh tokens da conta deixam de ser validos.
- `PUT /auth/password`: recebe `currentPassword` e `newPassword`; requer
  sessao e senha atual, altera a senha e revoga todas as sessoes da conta.
  A nova senha deve ter ao menos oito caracteres e no maximo 72 bytes UTF-8.
- `GET /auth/sessions`: lista sessoes ativas da conta, com id, datas e
  `current`, sem hash ou token de refresh.
- `DELETE /auth/sessions/{id}`: recebe `{"password":"..."}` e revoga a
  sessao somente apos validar a senha e a propriedade. Nao retorna segredos.
- `POST /auth/email-verification/request`: requer sessao e solicita entrega
  de um desafio. O adaptador padrao retorna `503 VERIFICATION_UNAVAILABLE`;
  nao fornece o token no HTTP, nem o grava no log.
- `POST /auth/email-verification/confirm`: recebe `{"token":"..."}`;
  confirma email se o desafio nao tiver expirado ou sido usado. O token possui
  32 bytes aleatorios, prazo de uma hora e apenas seu hash e persistido.
  Novo pedido invalida desafios anteriores; a limpeza remove desafios usados
  ou expirados. A entrega real e substituida por mock nos testes.
- `PUT /auth/email`: recebe `password` e `newEmail`, exige a senha atual e
  envia um desafio ao novo endereco. O email anterior permanece ativo ate a
  confirmacao no endpoint acima; a confirmacao invalida sessoes e desafios de
  recuperacao e registra o novo email como `VERIFIED`. O adaptador padrao
  nao envia mensagens e responde `503`.
- `POST /auth/password-reset/request`: recebe `{"email":"..."}` e responde
  genericamente quando a entrega esta configurada; emails nao verificados nao
  recebem token. O adaptador padrao retorna `503` para qualquer email.
- `POST /auth/password-reset/confirm`: recebe `token` e `newPassword`; usa
  desafio de uso unico com prazo de uma hora e hash no banco, altera a senha e
  revoga sessoes. Alteracao autenticada de senha invalida desafios pendentes.
- `GET /auth/providers`: lista Google, Apple e Microsoft como indisponiveis.
  O dominio oferece `GET /auth/external`, `POST /auth/external/{provider}/link`,
  `POST /auth/external/{provider}/login` e `DELETE /auth/external/{provider}`.
  O vinculo recebe `code`, `state` e `password`; login recebe `code` e `state`;
  desvinculo recebe `password`. Vincular exige sessao, senha e identidade
  validada pelo adaptador; desvincular exige senha e revoga sessoes. O login somente encontra vinculos existentes
  pelo provedor, issuer e subject: nao associa contas por email nem cria conta
  automaticamente. Sem adaptador real, login e vinculo retornam `503`.
  A interface de iniciacao OAuth e gestao de vinculos ainda nao existe.

As interfaces de verificacao, alteracao de email e recuperacao aceitam codigo
no formulario, sem inseri-lo na URL. O envio permanece indisponivel ate que um
provedor real seja implementado. A exclusao de uma
carteira existente nao deve ser apresentada como exclusao de conta.

## Integracoes futuras

`VerificationEmailSender` e `PasswordResetEmailSender` sao fronteiras para a entrega. O adaptador atual
falha explicitamente; o mock existe apenas nos testes. Antes de ativar um
provedor real, configurar remetente, credenciais e endereco publico fora do
repositorio, criar entrega transacional confiavel (por exemplo, outbox apos
commit), evitar tokens em logs, URLs de acesso e analytics e testar falhas,
concorrencia, reenvio e limites de tentativas. O metodo atual de envio ocorre
durante a transacao e nao e adequado como integracao de producao sem essa
melhoria. Nao existem variaveis de SMTP ativas nesta versao.

`ExternalIdentityGateway` e o tipo `ExternalIdentity` representam a fronteira
futura; o adaptador padrao nao autentica ninguem. O gateway e responsavel por
validar e consumir o estado da autorizacao vinculado ao navegador, verificando
tambem PKCE e nonce; receber `code` e `state` nao comprova nada por si so.
A integracao real
deve usar OIDC authorization code com PKCE, state e nonce, validar issuer,
audience, assinatura e expiracao, e armazenar identidade por issuer e subject.
Associacao a uma conta existente deve exigir sessao e reautenticacao, alem de
confirmacao do provedor; email igual, inclusive verificado, nao autoriza
associacao automatica. A desvinculacao nao deve eliminar o ultimo metodo de
acesso. Cada provedor precisara de client ID, segredo/chave quando aplicavel,
issuer e callback definidos no ambiente, sem credenciais versionadas. Nao ha
variaveis OAuth operacionais ou callbacks implementados nesta versao.

## Exclusao e LGPD

Os dados de perfil, carteiras, posicoes, movimentos, metas, historicos de
importacao, compartilhamentos e sessoes sao ligados a uma pessoa e devem ser
considerados no pedido de exclusao. A [LGPD, arts. 6, 15, 16 e 18](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm)
preve necessidade, eliminacao ao termino do tratamento e excecoes especificas
para conservacao. Ela nao determina um prazo universal de guarda para todos os
dados financeiros deste produto. Nao se deve reter todo o historico nem apaga-lo
ignorando eventual obrigacao legal ou regulatoria concreta.

A exclusao implementada remove dados operacionais da conta, incluindo carteiras
e seus dependentes, sessoes e desafios; dados globais de mercado nao vinculados
a conta permanecem. Nao ha mecanismo implementado para retencao seletiva ou
suspensao juridica. O controlador deve validar previamente se a implantacao tem
obrigacoes legais que exijam conservacao e nao disponibilizar a exclusao sem
tratar essas obrigacoes. Backups, logs, provedores e copias externas exigem
inventario e procedimento proprio; o codigo nao os apaga. Esta nota nao e
parecer juridico nem certificacao de conformidade.

## Implantacao e migracao

As migrations V19 a V23 sao aditivas e gerenciadas pelo Flyway. Fazer backup,
validar em copia do PostgreSQL e conferir o estado `LEGACY_ASSUMED` antes do
rollout; nao editar migrations ja aplicadas. Nao houve validacao de rollback em
producao. `JWT_SECRET_KEY` e obrigatoria e deve ser fornecida pelo ambiente;
nenhuma credencial deve ser colocada no frontend ou no repositorio. Migrar o
refresh para cookie `HttpOnly`, `Secure`, `SameSite` e protecao CSRF, com
coordenacao entre abas, permanece trabalho futuro.