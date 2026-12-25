# 💳 FinPay — Digital Wallet & Ledger Platform

<p align="center">
  <strong>Plataforma de carteira digital e gerenciamento de transações financeiras.</strong>
  <br>
  Desenvolvida com Java 21, Spring Boot e React, com foco em segurança, integridade financeira e consistência de dados.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot">
  <img src="https://img.shields.io/badge/React-18-61DAFB?style=flat-square&logo=react&logoColor=black" alt="React 18">
  <img src="https://img.shields.io/badge/PostgreSQL-Database-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL">
  <img src="https://img.shields.io/badge/Docker-Containerized-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker">
  <img src="https://img.shields.io/badge/License-MIT-yellow?style=flat-square" alt="MIT License">
</p>

---

## 📑 Sumário

- [Sobre o Projeto](#-sobre-o-projeto)
- [Telas](#-telas)
- [Tecnologias](#-tecnologias)
- [Funcionalidades](#-funcionalidades)
- [Diferenciais Técnicos](#-diferenciais-técnicos)
- [Arquitetura do Projeto](#-arquitetura-do-projeto)
- [Executando o Projeto](#-executando-o-projeto)
- [Variáveis de Ambiente](#-variáveis-de-ambiente)
- [Credenciais de Demonstração](#-credenciais-de-demonstração)
- [API Endpoints](#-api-endpoints)
- [Testes](#-testes)
- [Notas de endurecimento](#-notas-de-endurecimento)
- [Melhorias Futuras](#-melhorias-futuras)
- [Contribuindo](#-contribuindo)
- [Licença](#-licença)

---

## 📌 Sobre o Projeto

O **FinPay** é uma plataforma full stack de carteira digital desenvolvida para simular operações financeiras de uma aplicação bancária moderna.

O sistema permite o gerenciamento de carteiras, depósitos, transferências entre usuários e acompanhamento de movimentações financeiras por meio de um ledger transacional.

O projeto foi desenvolvido com atenção especial à **integridade dos dados financeiros**, utilizando mecanismos de controle de concorrência, bloqueios de registros no banco de dados, auditoria e regras de reversão de operações.

### 🎯 Principais diferenciais

- Arquitetura Full Stack com Java, Spring Boot e React.
- Autenticação com cookies `HttpOnly`, access token JWT curto e refresh token rotativo com detecção de reuso, além de proteção CSRF e bloqueio de conta contra tentativas de senha.
- Ledger para registro e rastreabilidade de operações financeiras.
- Controle de concorrência com bloqueios pessimistas e otimistas.
- Reversão de transações com validação de regras de negócio.
- Idempotência (`Idempotency-Key`) em depósitos, saques e transferências.
- Auditoria de operações e rastreamento de falhas.
- Versionamento do banco de dados com Flyway.
- Documentação da API com Swagger/OpenAPI.
- Testes de integração com PostgreSQL real (Testcontainers), incluindo cenários de concorrência, e CI com GitHub Actions.

---

## 📸 Telas

> Capturas feitas com dados fictícios de demonstração.

<p align="center">
  <img src="docs/screenshots/dashboard.png" alt="Painel com saldo, indicadores, gráfico e transações recentes" width="900">
  <br>
  <sub><strong>Painel</strong> — saldo, indicadores de movimentação, gráfico e transações recentes</sub>
</p>

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/transacoes.png" alt="Histórico de transações com filtros e botão de reversão"><br>
      <sub><strong>Histórico de transações</strong> — filtros no servidor, situação e reversão</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/transferencia.png" alt="Formulário de transferência entre carteiras"><br>
      <sub><strong>Transferência</strong> — carteira de destino, valor e descrição</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/carteira.png" alt="Visão geral da carteira"><br>
      <sub><strong>Carteira</strong> — número, situação, moeda e resumo da conta</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/login.png" alt="Tela de login"><br>
      <sub><strong>Login</strong> — sessão por cookies <code>HttpOnly</code></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/cadastro.png" alt="Tela de cadastro"><br>
      <sub><strong>Cadastro</strong> — validação de e-mail, senha forte e CPF/CNPJ</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/dashboard-mobile.png" alt="Painel em tela de celular" width="240"><br>
      <sub><strong>Responsivo</strong> — painel no celular</sub>
    </td>
  </tr>
</table>

---

## 🚀 Tecnologias

### Backend

| Tecnologia | Utilização |
|---|---|
| Java 21 | Linguagem principal |
| Spring Boot 3.5.16 | Framework backend |
| Spring Security | Segurança e autenticação |
| Spring Data JPA | Persistência de dados |
| PostgreSQL | Banco de dados relacional |
| Flyway | Versionamento e migrations |
| JWT + cookies `HttpOnly` | Access token curto, refresh token rotativo e proteção CSRF |
| Lombok | Redução de código boilerplate |
| Jakarta Validation | Validação de dados |
| OpenAPI / Swagger | Documentação da API |

### Frontend

| Tecnologia | Utilização |
|---|---|
| React 18 | Biblioteca de interface |
| Vite | Build e servidor de desenvolvimento (substitui o Create React App) |
| TypeScript | Módulos críticos tipados (`services`, `utils`, contexto de autenticação e hooks) |
| react-i18next | Textos da interface centralizados em `src/i18n/pt-BR.ts` |
| Vitest + Testing Library | Testes unitários e de componentes |
| Playwright | Testes e2e (login → transferir → reverter) |
| Material UI | Componentes visuais |
| React Router | Navegação |
| Recharts | Gráficos e indicadores |
| Axios | Comunicação HTTP com a API |
| React Hook Form | Gerenciamento de formulários |
| Yup | Validação de formulários |
| React Toastify | Notificações |

### Infraestrutura e ferramentas

<p>
  <img src="https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker">
  <img src="https://img.shields.io/badge/Docker_Compose-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker Compose">
  <img src="https://img.shields.io/badge/Maven-C71A36?style=flat-square&logo=apachemaven&logoColor=white" alt="Maven">
  <img src="https://img.shields.io/badge/Git-F05032?style=flat-square&logo=git&logoColor=white" alt="Git">
  <img src="https://img.shields.io/badge/Swagger-85EA2D?style=flat-square&logo=swagger&logoColor=black" alt="Swagger">
</p>

---

## ✨ Funcionalidades

### 💰 Gestão financeira

- Cadastro e gerenciamento de usuários.
- Criação e gerenciamento de carteiras digitais.
- Depósitos e saques em carteiras.
- Transferências entre usuários.
- Consulta de saldo.
- Histórico completo de transações.
- Reversão de operações financeiras.
- Registro de operações rejeitadas.

### 📊 Dashboard financeiro

- Visualização do saldo disponível.
- Indicadores de movimentação financeira.
- Gráficos de depósitos e transferências.
- Histórico de movimentações.
- Interface responsiva.

### 🔐 Segurança

- Sessão em **cookies `HttpOnly`** (`Secure`, `SameSite=Strict`): o navegador nunca expõe o token ao JavaScript, então um XSS não consegue roubá-lo (antes ele ficava no `localStorage`).
- **Access token JWT curto (15 min)** + **refresh token rotativo** (opaco, 256 bits, só o hash SHA-256 é gravado; uso único; 7 dias, no máximo 30 dias desde o login). Reutilizar um refresh token já usado revoga a sessão inteira (detecção de roubo).
- **Proteção CSRF** (double submit): o frontend devolve o cookie `XSRF-TOKEN` no header `X-XSRF-TOKEN` em toda escrita autenticada por cookie.
- Logout com revogação no servidor (`jti` do access token + família do refresh token) e limpeza dos cookies.
- A aplicação não inicia sem um `JWT_SECRET` válido (mínimo de 64 caracteres, exigido pelo HS512).
- Criptografia de senhas com BCrypt.
- Controle de acesso por perfil (ADMIN e USER).
- Configuração de CORS.
- Validação de dados com Jakarta Validation (valores monetários com no máximo 2 casas decimais; CPF/CNPJ com dígitos verificadores).
- E-mail case-insensitive (`A@x.com` e `a@x.com` são a mesma conta; índice único em `lower(email)`).
- Token de usuário desativado/bloqueado deixa de funcionar imediatamente, mesmo antes de expirar.
- Tratamento global de exceções.
- Proteção de operações financeiras concorrentes.

---

## 🧠 Diferenciais Técnicos

### 1. Ledger financeiro

Todas as operações financeiras são registradas no ledger, garantindo rastreabilidade das movimentações.

O sistema registra no ledger depósitos, saques, transferências e reversões.

Tentativas **rejeitadas** por regra de negócio (saldo insuficiente, carteira inativa, moedas diferentes) não movimentam nada e **não entram no ledger**: vão para a trilha de auditoria (`DEPOSIT_FAILED`, `WITHDRAWAL_FAILED`, `TRANSFER_FAILED`) com carteira, valor, motivo, usuário, IP e user agent. Assim um script que insiste em estourar o saldo não enche a tabela de transações nem o extrato dos usuários. Linhas `FAILED` gravadas por versões anteriores continuam existindo e visíveis só para o remetente.

### 2. Controle de concorrência

O sistema utiliza mecanismos de controle de concorrência para proteger operações financeiras simultâneas.

- **Pessimistic Lock:** bloqueio de registros utilizando `SELECT FOR UPDATE`.
- **Optimistic Lock:** controle de alterações concorrentes.
- **Ordenação de bloqueios:** carteiras bloqueadas em ordem de ID para reduzir riscos de deadlock.
- **Transações atômicas:** operações financeiras executadas dentro de transações de banco de dados.

### 3. Reversão de transações

O FinPay implementa um mecanismo de reversão financeira com regras específicas de autorização.

| Perfil | Permissão |
|---|---|
| ADMIN | Pode reverter depósitos, transferências e saques concluídos |
| Remetente | Só **pede** o estorno de uma transferência, dentro da janela permitida |
| Destinatário | Aprova ou recusa o pedido (uma única vez por transação) |
| Dono da carteira | Pode reverter o próprio saque dentro da janela |
| Usuário comum | Não pode reverter depósitos |

A reversão:

- Marca a transação original como `REVERSED`.
- Cria uma nova transação do tipo `REVERSAL`.
- Bloqueia as carteiras envolvidas antes de modificar os saldos.
- Verifica se o valor recebido ainda está disponível.
- Impede reversões duplicadas.

Por padrão, usuários comuns possuem uma janela de reversão de 30 minutos, configurável por variável de ambiente.

Rejeições por regras de negócio retornam `409 Conflict`, enquanto operações sem autorização retornam `403 Forbidden`.

### 3.1 Rate limiting

`POST /auth/login` (10/min por IP) e `POST /auth/register` (5/h por IP) são limitados por uma janela fixa. Acima do limite a requisição nem chega ao controller: `429 Too Many Requests` com o header `Retry-After`. O IP vem de `getRemoteAddr()`; `X-Forwarded-For` só é considerado com `RATE_LIMIT_TRUST_FORWARDED_FOR=true` e, nesse caso, usa-se o **último** salto (o acrescentado pelo seu proxy), porque os anteriores podem ser forjados pelo cliente. A mesma regra vale para o IP gravado nas transações e na auditoria. Onde ficam os contadores é configurável em `RATE_LIMIT_STORE`: `memory` (por instância, zera ao reiniciar; suficiente para uma réplica) ou `redis` (compartilhado entre réplicas e sobrevive a reinício; **padrão no Docker Compose**). A atualização no Redis é um único script Lua (`INCR` + `PEXPIRE`), então uma chave nunca fica sem expiração. Se o Redis cair, o limitador cai para os contadores em memória da instância: a proteção degrada, a API não fica fora do ar.

### 4. Auditoria e integridade

- Registro de operações financeiras.
- Trilha de auditoria **append-only**: o banco recusa `UPDATE`, `DELETE` e `TRUNCATE` em `audit_logs` (triggers da migration `V16`), mesmo para o usuário da aplicação.
- Tentativas rejeitadas registradas na auditoria (`*_FAILED`), fora do ledger.
- **Reconciliação ledger × saldo**: um job (por padrão, de hora em hora) confere se o saldo de cada carteira bate com o que o ledger justifica e grava `RECONCILIATION_MISMATCH` na auditoria, com log `ERROR` (marcador `LEDGER RECONCILIATION MISMATCH`, bom para alertas). Veja a seção abaixo.
- Rastreabilidade das reversões.
- Validação de saldo antes das movimentações.
- Integridade dos registros por meio de transações de banco de dados.

#### Reconciliação do ledger

O ledger e `wallets.balance` são gravados na mesma transação, então só divergem por bug, correção manual em SQL ou adulteração. O `ReconciliationService` compara os dois num único `SELECT` (um snapshot consistente): para cada carteira, `depósitos recebidos + transferências recebidas − saques − transferências enviadas`, só com linhas `COMPLETED` (a mesma regra do resumo financeiro). Diferenças são logadas em `ERROR` e auditadas; uma execução limpa loga um `INFO`.

- Com várias réplicas do backend, apenas uma executa por ciclo: o job toma um *advisory lock* do PostgreSQL (`pg_try_advisory_xact_lock`), liberado ao fim da transação mesmo que a instância morra. Não precisa de tabela nem de biblioteca extra (ShedLock).
- O custo é uma varredura das transações `COMPLETED` a cada execução, adequado ao volume deste projeto; em volumes muito maiores, reconcilie de forma incremental.
- Uma divergência persistente é reportada de novo a cada execução, o que serve de alarme contínuo até ser corrigida.

#### Endurecimento da auditoria (opcional)

Os triggers da `V16` impedem alterar ou apagar a auditoria, mas o dono da tabela ou um superusuário ainda pode removê-los. Para uma garantia que vale até contra as credenciais da aplicação, rode as migrations com um papel dono e a aplicação com um papel que só tem `SELECT`/`INSERT` em `audit_logs` (o Flyway aceita credenciais próprias em `spring.flyway.user` / `spring.flyway.password`):

```sql
-- como superusuário, uma vez
CREATE ROLE finpay_owner LOGIN PASSWORD '...';   -- roda as migrations
CREATE ROLE finpay_app   LOGIN PASSWORD '...';   -- usado pela aplicação (DB_USER)
ALTER DATABASE finpay OWNER TO finpay_owner;
-- depois que as migrations rodarem:
GRANT USAGE ON SCHEMA public TO finpay_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO finpay_app;
REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs FROM finpay_app;
```

Esta versão **não** encadeia hashes entre as linhas da auditoria: a auditoria é gravada dentro da transação que move o dinheiro, e uma cadeia exige serializar todas as inserções até o `COMMIT` (um lock global), o que serializaria todas as movimentações. Se for preciso prova de adulteração, o caminho é selar lotes periodicamente (hash do lote anterior + linhas novas) fora do caminho crítico.

### 5. Resumo financeiro

O endpoint de saldo calcula os indicadores diretamente no banco de dados, considerando somente transações com status `COMPLETED`.

Indicadores disponíveis:

- `totalDeposits`
- `totalWithdrawals`
- `totalTransfersOut`
- `totalTransfersIn`
- `totalTransactions`

Os valores de transferências enviadas e recebidas são apresentados separadamente.

### 6. Idempotência

`POST /transactions/deposit`, `/withdraw` e `/transfer` aceitam o header opcional `Idempotency-Key` (até 100 caracteres).

| Situação | Resultado |
|---|---|
| Primeira requisição com a chave | Processada normalmente; o resultado é guardado |
| Repetição com a mesma chave e o mesmo corpo | Devolve o resultado original, **sem movimentar saldo de novo** |
| Mesma chave com corpo diferente | `422 Unprocessable Entity` |
| Requisições simultâneas com a mesma chave | Apenas uma movimenta o saldo; as demais recebem o mesmo resultado |
| Operação rejeitada por regra de negócio | Não é guardada; o cliente pode tentar de novo com a mesma chave |

Como funciona: a chave é gravada **na mesma transação de banco** que move o dinheiro (tabela `idempotency_keys`, única por usuário + chave). Se duas requisições disputam a mesma chave, a restrição de unicidade desfaz a segunda e ela devolve o resultado da primeira. As chaves são mantidas por 24h (`IDEMPOTENCY_RETENTION_HOURS`). O frontend já envia a chave nas transferências.

### 7. Observabilidade

Antes só existia `/api/actuator/health`. Agora o backend expõe métricas (Micrometer → Prometheus), logs estruturados com *correlation ID* e regras de alerta.

**Métricas** (`GET /api/actuator/prometheus`, definidas em `observability/FinpayMetrics.java`):

| Métrica (Prometheus) | O que conta |
|---|---|
| `finpay_transactions_rejected_total{type,reason}` | Movimentações recusadas por regra de negócio (as `*_FAILED` da auditoria). `reason`: `insufficient_balance`, `currency_mismatch`, `wallet_inactive`, `reversal_not_allowed`, `other` |
| `finpay_transactions_completed_total{type}` | Movimentações concluídas (após o commit); base para a taxa de rejeição |
| `finpay_money_movement_duration_seconds_*{type,outcome}` | Latência de depósito/saque/transferência/estorno na camada de serviço (inclui espera pelo lock da carteira), com buckets de histograma para p95/p99. `outcome`: `completed`, `rejected`, `replayed`, `error` |
| `finpay_auth_lockouts_total` | Contas bloqueadas temporariamente por senhas erradas seguidas |
| `finpay_auth_login_attempts_total{outcome}` | `success`, `bad_credentials`, `locked_out`, `rejected` |
| `finpay_auth_refresh_token_reuse_detected_total` | Refresh token já usado apresentado de novo (a sessão inteira é revogada) |
| `finpay_auth_refresh_token_rotations_total{outcome}` | `rotated` / `rejected` |
| `http_server_requests_seconds_*` | Latência HTTP por endpoint (histograma habilitado) |

Todas as séries nascem zeradas na subida: o `increase()` do Prometheus não enxerga o primeiro incremento de uma série que ainda não existia, e o alerta de reuso perderia o primeiro caso.

**Logs estruturados.** A imagem Docker grava um objeto JSON por linha (`LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash`; use `ecs` para Elastic Common Schema), com os campos `correlationId` e, após a autenticação, `userId`. Fora do Docker os logs continuam em texto, com `[cid=...]` em cada linha; para JSON, defina a mesma variável.

**Correlation ID.** Cada requisição recebe um ID (o cabeçalho `X-Correlation-ID` do cliente, se for um identificador simples de até 64 caracteres `[A-Za-z0-9._-]`; senão, um UUID gerado, o que impede injeção de linhas falsas no log). Ele volta no cabeçalho da resposta (exposto ao navegador via CORS), aparece em todos os logs da requisição e é gravado em `audit_logs.correlation_id` (migration `V17`). Para investigar: pegue o ID de um erro e consulte `SELECT * FROM audit_logs WHERE correlation_id = '...'` junto com os logs. Jobs sem requisição (conciliação) usam `job-reconciliation-<uuid>`. Linhas antigas e lançamentos fora de requisição ficam com `NULL`.

**Alertas** (`monitoring/alerts/finpay-alerts.yml`; suba com `docker compose --profile monitoring up -d`):

| Alerta | Condição | Severidade |
|---|---|---|
| `FinpayRefreshTokenReuseDetected` | qualquer reuso de refresh token em 5 min | critical |
| `FinpayAccountLockoutSpike` | 10 ou mais bloqueios de conta em 10 min | warning |
| `FinpayRejectedTransactionsSpike` | 20 ou mais movimentações recusadas em 5 min | warning |
| `FinpayRejectedTransactionsRatioHigh` | mais de 50% recusadas em 10 min (com pelo menos 10), por 5 min | critical |
| `FinpayMoneyMovementSlow` | p95 das movimentações acima de 1 s por 10 min | warning |
| `FinpayBackendDown` | Prometheus sem conseguir coletar o backend por 2 min | critical |

Os limites são pontos de partida: ajuste ao seu tráfego. O Alertmanager sobe sem integração de notificação; `monitoring/alertmanager.yml` mostra como ligar Slack, e-mail ou webhook. Prometheus (`localhost:9090`) e Alertmanager (`localhost:9093`) escutam só em loopback.

**Segurança do endpoint.** `/api/actuator/prometheus` não exige autenticação porque o Prometheus coleta pela rede interna do Compose. nginx e Caddy respondem **404** para tudo em `/api/actuator/*` exceto `health`, então ele não é alcançável de fora. Nunca publique a porta do backend direto no host sem proteger esse caminho. Um teste (`FinpayMetricsTest`) garante que toda métrica citada nas regras de alerta existe de fato na exportação.

---

## 🏗 Arquitetura do Projeto

```text
finpay/
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/finpay/
│   │   │   │   ├── config/
│   │   │   │   ├── controller/
│   │   │   │   ├── dto/
│   │   │   │   ├── entity/
│   │   │   │   ├── repository/
│   │   │   │   ├── service/
│   │   │   │   ├── security/
│   │   │   │   └── exception/
│   │   │   └── resources/
│   │   │       ├── application.yml
│   │   │       └── db/migration/
│   │   └── test/
│   │       ├── java/com/finpay/        # testes unitários e de integração
│   │       └── resources/application-test.yml
│   └── pom.xml
│
├── frontend/
│   ├── e2e/                        # testes Playwright (stack real via Docker Compose)
│   ├── src/
│   │   ├── components/
│   │   ├── context/
│   │   ├── hooks/
│   │   ├── i18n/                   # textos da interface (pt-BR)
│   │   ├── services/
│   │   └── utils/
│   ├── index.html
│   ├── vite.config.ts
│   └── package.json
│
├── docs/screenshots/               # capturas de tela usadas neste README
├── scripts/tls-smoke.sh            # smoke test do perfil `tls` (Caddy)
├── .github/workflows/ci.yml
├── .env.example
└── docker-compose.yml
```

---

## ⚙ Executando o Projeto

### Pré-requisitos

- Docker e Docker Compose
- Java 21 e Maven 3.9+ (para rodar o backend localmente)
- Node.js 22+ (para rodar o frontend localmente)
- PostgreSQL 15+ (para execução local)

### 🐳 Executando com Docker

**1. Clone o repositório**

```bash
git clone https://github.com/adanwilliamdev/finpay.git
```

**2. Acesse o diretório**

```bash
cd finpay
```

**3. Configure as variáveis de ambiente**

O backend **não inicia sem `JWT_SECRET`** e o Compose exige `POSTGRES_PASSWORD`. Nenhum segredo fica versionado:

```bash
cp .env.example .env
# edite o .env: defina POSTGRES_PASSWORD e REDIS_PASSWORD e gere o JWT_SECRET com
openssl rand -hex 32
```

> Os cookies de sessão são `Secure` por padrão. O `.env.example` traz `AUTH_COOKIE_SECURE=false` apenas para a demonstração local em `http://localhost:3000`; em produção use o perfil `tls` (HTTPS) e mantenha `true`.

O `.env.example` já traz `SEED_DEMO_USERS=true`, que cria as contas de demonstração (veja [Credenciais de Demonstração](#-credenciais-de-demonstração)). Para uma implantação real, remova essa linha.

**4. Inicie os containers**

```bash
docker compose up -d --build
```

**5. Acesse a aplicação**

| Serviço | Endereço |
|---|---|
| Frontend | http://localhost:3000 |
| Backend API (via nginx) | http://localhost:3000/api |
| Health check | http://localhost:3000/api/actuator/health |
| Swagger UI | desativado por padrão: defina `SWAGGER_ENABLED=true` no `.env` e acesse http://localhost:3000/api/swagger-ui.html |

> O backend **não publica porta no host**: todo tráfego passa pelo nginx (ou pelo Caddy, no perfil `tls`), que é quem informa o IP real do cliente ao rate limiter. Para depurar o backend diretamente, use `docker compose exec backend sh` ou publique a porta **apenas** em `127.0.0.1` num `docker-compose.override.yml`.

#### HTTPS (opcional)

```bash
# DOMAIN=finpay.example.com no .env (padrão: localhost, com CA interna do Caddy)
docker compose --profile tls up -d --build
```

O Caddy termina o TLS (certificados automáticos para um domínio público), envia `Strict-Transport-Security` e encaminha `/api` ao backend e o resto ao frontend. O CI sobe esse perfil e roda `scripts/tls-smoke.sh` (HTTPS responde, HTTP redireciona, `Strict-Transport-Security` e CSP chegam ao navegador, SPA e API são roteados, `/api/actuator/prometheus` retorna 404). O teste usa a CA interna do Caddy (`localhost`); a emissão de certificados para um domínio público continua sendo responsabilidade de quem faz o deploy.

### 💻 Executando localmente

#### Backend

Configure o banco de dados PostgreSQL:

```sql
CREATE DATABASE finpay;

CREATE USER finpay_user
WITH PASSWORD 'finpay_password';

GRANT ALL PRIVILEGES
ON DATABASE finpay
TO finpay_user;
```

Execute o backend com o profile `dev` (já traz um `JWT_SECRET` de desenvolvimento, usuários demo, depósito liberado para qualquer usuário, Swagger ligado e logs detalhados):

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Sem o profile `dev`, defina as variáveis antes de subir:

```bash
export JWT_SECRET=$(openssl rand -hex 32)
mvn spring-boot:run
```

> Para adicionar o Maven Wrapper ao projeto, rode `mvn wrapper:wrapper` dentro de `backend/` e versione os arquivos gerados.

#### Frontend

Em outro terminal:

```bash
cd frontend
npm install
npm start
```

O frontend chama sempre `/api` na própria origem; em desenvolvimento o servidor do Vite (`http://localhost:3000`) encaminha essas chamadas para `http://localhost:8080` (`server.proxy` em `vite.config.ts`; use `VITE_DEV_API_TARGET` para apontar para outro backend), então não há CORS nem URL do backend embutida no bundle. A variável de build é `VITE_API_URL` (padrão `/api`).

---

## ⚙ Variáveis de Ambiente

| Variável | Obrigatória | Padrão | Descrição |
|---|---|---|---|
| `JWT_SECRET` | **Sim** | — | Chave de assinatura JWT (mínimo 64 caracteres) |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | Não | `localhost` / `finpay_user` / `finpay_password` | Conexão com o PostgreSQL |
| `JWT_EXPIRATION_MS` | Não | `900000` (15 min) | Validade do access token (o refresh token o renova sem novo login) |
| `REFRESH_TOKEN_TTL_DAYS` / `REFRESH_TOKEN_ABSOLUTE_DAYS` | Não | `7` / `30` | Validade de cada refresh token e limite total de uma sessão, por mais que seja renovada |
| `REFRESH_TOKEN_REUSE_GRACE_SECONDS` | Não | `10` | Janela em que reenviar um refresh token recém-usado (resposta perdida, duplo clique) é só recusado; depois dela, o reuso revoga a sessão |
| `AUTH_COOKIE_SECURE` | Não | `true` | Marca os cookies de sessão como `Secure` (só HTTPS). `false` **apenas** para HTTP local |
| `RATE_LIMIT_STORE` | Não | `memory` (`redis` no Compose) | Onde ficam os contadores do rate limit |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | Não | `localhost` / `6379` / — | Conexão com o Redis (usado com `RATE_LIMIT_STORE=redis`) |
| `REVERSAL_USER_WINDOW_MINUTES` | Não | `30` | Janela para pedir o estorno de uma transferência ou reverter um saque |
| `IDEMPOTENCY_RETENTION_HOURS` | Não | `24` | Por quanto tempo uma `Idempotency-Key` é lembrada |
| `CORS_ALLOWED_ORIGINS` | Não | `http://localhost:3000,http://localhost:3001` | Origens permitidas, separadas por vírgula |
| `SEED_DEMO_USERS` | Não | `false` | Cria as contas de demonstração |
| `SEED_ADMIN_PASSWORD` / `SEED_USER_PASSWORD` | Não | vazio | Senhas das contas demo. Vazio: profile `dev` usa as padrão; qualquer outro gera uma senha aleatória, mostrada **uma única vez** no log |
| `DEPOSIT_SELF_SERVICE_ENABLED` | Não | `false` | `true` deixa qualquer usuário depositar na própria carteira (só demonstração). `false`: depósito apenas por ADMIN |
| `SWAGGER_ENABLED` | Não | `false` | Publica `/api/swagger-ui.html` e `/api/v3/api-docs` (o profile `dev` liga) |
| `LOGIN_LOCKOUT_MAX_FAILURES` | Não | `5` | Senhas erradas seguidas até bloquear **a conta** temporariamente |
| `LOGIN_LOCKOUT_BASE_SECONDS` / `LOGIN_LOCKOUT_MAX_SECONDS` | Não | `30` / `1800` | Bloqueio inicial (dobra a cada nova falha) e teto |
| `LOGIN_LOCKOUT_WINDOW_HOURS` | Não | `24` | Falhas mais antigas que isso deixam de contar |
| `RATE_LIMIT_TRANSACTIONS_MAX` / `RATE_LIMIT_TRANSACTIONS_WINDOW_SECONDS` | Não | `30` / `60` | Depósitos, saques, transferências e reversões por **usuário** na janela |
| `DOMAIN` | Não | `localhost` | Domínio do perfil `tls` do Compose (Caddy) |
| `RATE_LIMIT_ENABLED` | Não | `true` | Liga/desliga o rate limiting de login e registro |
| `RECONCILIATION_CRON` | Não | `0 15 * * * *` | Quando roda a reconciliação ledger × saldo (cron do Spring: segundo minuto hora dia mês dia-da-semana). `-` desliga o job |
| `RECONCILIATION_MAX_REPORTED` | Não | `100` | Máximo de carteiras divergentes logadas/auditadas por execução |
| `RATE_LIMIT_LOGIN_MAX` / `RATE_LIMIT_LOGIN_WINDOW_SECONDS` | Não | `10` / `60` | Tentativas de login por IP na janela |
| `RATE_LIMIT_REGISTER_MAX` / `RATE_LIMIT_REGISTER_WINDOW_SECONDS` | Não | `5` / `3600` | Cadastros por IP na janela |
| `RATE_LIMIT_TRUST_FORWARDED_FOR` | Não | `false` | Usa o último salto de `X-Forwarded-For` como IP do cliente, no rate limit e na auditoria. **Só ative se o backend for inacessível sem passar pelo proxy** (o Compose já cumpre isso: não publica a porta 8080) |

---

## 🔑 Credenciais de Demonstração

O projeto disponibiliza dois perfis para testes:

| Perfil | E-mail | Senha |
|---|---|---|
| ADMIN | `admin@finpay.com` | `Admin@123` *(somente no profile `dev`)* |
| USER | `user@finpay.com` | `User@123` *(somente no profile `dev`)* |

As senhas acima valem **apenas** com `-Dspring-boot.run.profiles=dev`. No Docker Compose (e em qualquer outro ambiente) a senha vem de `SEED_ADMIN_PASSWORD` / `SEED_USER_PASSWORD` ou, se estiverem vazias, é **gerada aleatoriamente** e impressa uma única vez:

```bash
docker compose logs backend | grep -A4 "DEMO CREDENTIALS"
```

> ⚠ Credenciais destinadas exclusivamente a ambientes de desenvolvimento e demonstração.

### Configuração do Seeder

As contas de demonstração são criadas pelo `DemoDataSeeder`, e não por migrations.

A inicialização depende da configuração `SEED_DEMO_USERS=true` (`finpay.seed.demo-users`).

| Ambiente | Comportamento |
|---|---|
| Docker Compose | Ativado se `SEED_DEMO_USERS=true` no `.env` (o `.env.example` já traz); senhas aleatórias ou definidas por você |
| Profile `dev` | Ativado, com as senhas padrão acima |
| Outros ambientes | Desativado por padrão |

O seeder é idempotente: usuários existentes não têm suas informações alteradas.

**Saldos iniciais:**
- USER: R$ 1.000,00, registrados como depósito no ledger.
- ADMIN: R$ 0,00.

Nunca habilite o seeder de demonstração em produção.

---

## 📡 API Endpoints

### 🔐 Authentication

| Método | Endpoint | Descrição |
|---|---|---|
| `POST` | `/api/auth/register` | Registrar usuário (define os cookies de sessão) |
| `POST` | `/api/auth/login` | Realizar login (define os cookies de sessão) |
| `POST` | `/api/auth/refresh` | Troca o refresh cookie por um novo access token e rotaciona o refresh token |
| `GET` | `/api/auth/me` | Usuário da sessão atual (`401` se não houver sessão) |
| `POST` | `/api/auth/logout` | Encerra a sessão (revoga os tokens e limpa os cookies) |

Os tokens **não vêm no corpo** das respostas: só nos cookies `finpay_at` (access, `Path=/api`) e `finpay_rt` (refresh, `Path=/api/auth`). Clientes que não são navegador ainda podem enviar `Authorization: Bearer <access token>` (requisições assim não precisam do token CSRF).

### 💳 Wallets

| Método | Endpoint | Descrição |
|---|---|---|
| `GET` | `/api/wallets` | Listar carteiras, paginado (ADMIN): `?page=0&size=20`, `size` máximo 100, mais novas primeiro. A resposta é uma página (`content`, `totalElements`, ...), não um array |
| `GET` | `/api/wallets/{id}` | Consultar carteira |
| `GET` | `/api/wallets/user/{userId}` | Consultar carteira por usuário |
| `POST` | `/api/wallets/{id}/block` | Bloquear carteira, `ACTIVE` → `BLOCKED` (ADMIN); `409` em qualquer outro status |
| `POST` | `/api/wallets/{id}/activate` | Reativar carteira, `BLOCKED` → `ACTIVE` (ADMIN); `409` em qualquer outro status |

### 💸 Transactions

| Método | Endpoint | Descrição |
|---|---|---|
| `POST` | `/api/transactions/deposit` | Realizar depósito (aceita `Idempotency-Key`) |
| `POST` | `/api/transactions/withdraw` | Realizar saque (aceita `Idempotency-Key`) |
| `POST` | `/api/transactions/transfer` | Realizar transferência (aceita `Idempotency-Key`) |
| `GET` | `/api/transactions/wallet/{walletId}` | Listar transações (mais recentes primeiro). Filtros opcionais: `type`, `status`, `from` (inclusivo) e `to` (exclusivo) em ISO-8601, `search` (contém, no ID e na descrição); mais `page` e `size` (máx. 100) |
| `GET` | `/api/transactions/wallet/{walletId}/balance` | Consultar saldo e indicadores |
| `POST` | `/api/transactions/{id}/reverse` | Reverter transação (ADMIN, ou o próprio saque) |
| `POST` | `/api/transactions/{id}/reversal-request` | Pedir o estorno de uma transferência (remetente) |
| `POST` | `/api/transactions/{id}/reversal-request/approve` ou `/reject` | Responder ao pedido (destinatário ou ADMIN) |
| `GET` | `/api/transactions/deposit-permission` | Se o usuário pode depositar |
| `GET` | `/api/wallets/lookup?number=` | Nome parcial do dono da carteira (limite de 20/min) |

---

## 🔧 Conta, limites, chaves e e-mail

- **Senha:** recuperação por link de uso único (30 min) e troca em *Perfil*; ambas encerram as sessões.
- **E-mail:** verificação por link (24 h). Contas anteriores à migration `V19` contam como verificadas. Para enviar de verdade, `MAIL_ENABLED=true` e as variáveis `SMTP_*`; em desenvolvimento, `MAIL_LOG_CONTENT=true` mostra os links no log.
- **Limites de transferência** (`LIMIT_*`): R$ 5.000 por operação e R$ 10.000 por dia; das 20h às 6h, R$ 1.000 por operação e no total.
- **Chaves:** e-mail (verificado), CPF/CNPJ do cadastro ou aleatória. O CPF é o declarado no cadastro, sem validação de titularidade.
- **Notificações** no sino, **extrato** CSV/PDF no histórico e **painel** `/admin` para administradores.

---

## 🧪 Testes

### Backend

```bash
cd backend
mvn test      # ou: mvn verify
```

Os **testes de integração usam PostgreSQL real via Testcontainers**, então precisam de Docker em execução. Sem Docker eles são ignorados (os unitários continuam rodando). Um mesmo container é reaproveitado por todas as classes de teste.

| Teste | O que garante |
|---|---|
| `TransactionConcurrencyTest` | Transferências opostas simultâneas conservam o dinheiro e não geram deadlock; disputa por saldo nunca deixa a carteira negativa e registra as rejeições só na auditoria (`TRANSFER_FAILED`), sem linha no ledger; reversões simultâneas da mesma transação: só uma vence; retentativa com a mesma `Idempotency-Key` move o dinheiro uma vez só (inclusive em requisições simultâneas); regras de autorização de reversão, saque e transferência |
| `TransactionApiTest` | Fluxo HTTP completo com a cadeia de segurança real: registro, JWT, logout revogando o token, `Idempotency-Key`, códigos 400/401/403/422 |
| `AuthSessionApiTest` | Sessão por cookie de ponta a ponta: cookies `HttpOnly`/`SameSite=Strict` e token fora do corpo, `/auth/me`, CSRF obrigatório em escritas por cookie, rotação do refresh token, reuso de token roubado revogando a sessão, logout |
| `RefreshTokenServiceTest` | No PostgreSQL real: uso único, reuso revoga a família, expirado/desconhecido recusados, só o hash é gravado, logout e revogação por usuário |
| `AuthCookiesTest` | Atributos dos cookies, `Secure` configurável, limpeza, prioridade do header `Bearer` sobre o cookie |
| `RedisRateLimiterTest` | Limite compartilhado, `Retry-After` pelo TTL, chaves isoladas, `reset`, queda do Redis cai para o limitador em memória (não precisam de Docker) |
| `WalletTest` | Regras de crédito/débito da entidade, ciclo de vida (`ACTIVE` ↔ `BLOCKED`, `CLOSED` terminal) e ausência de recursão em `equals`/`hashCode` |
| `ReconciliationServiceTest` | No PostgreSQL real: saldos montados por depósito, transferência, saque, reversões e tentativa rejeitada batem com o ledger; saldo alterado fora do ledger é detectado; a execução agendada grava `RECONCILIATION_MISMATCH`; instância sem o lock do cluster não faz nada; saldos continuam batendo após transferências concorrentes com estouro de saldo |
| `AuditLogImmutabilityTest` | `audit_logs` aceita inserção e recusa `UPDATE`, `DELETE` e `TRUNCATE` |
| `WalletAdminTest` | No PostgreSQL real: bloquear/reativar, carteira `CLOSED` imutável, listagem paginada de carteiras e `CHECK` de moeda recusando códigos não suportados |
| `JwtTokenProviderTest` | Segredo fraco impede a inicialização, `jti` único por token, token adulterado/expirado rejeitado |
| `TokenBlacklistTest` | Revogação gravada no PostgreSQL: vale para uma instância nova (sobrevive a reinício), revogar duas vezes não falha, expirados são removidos |
| `LoginAttemptServiceTest` / `LoginLockoutApiTest` | Bloqueio da conta após N senhas erradas, tempo dobrando até o teto, decaimento das falhas antigas, sucesso zera o contador, uma conta bloqueada não afeta outra (HTTP 429 + `Retry-After`) |
| `TransactionRateLimitFilterTest` | Limite por usuário nos endpoints financeiros (compartilhado entre eles), leituras e requisições anônimas não são afetadas |
| `TransactionHistoryFilterTest` | Filtros do histórico no PostgreSQL real: tipo, status, período (`from` inclusivo, `to` exclusivo), busca textual com `%`/`_` literais, ordem fixa e o destinatário nunca vendo tentativas `FAILED` |
| `DepositAuthorizationTest` | Com a configuração padrão, usuário comum não deposita; ADMIN deposita em qualquer carteira |
| `DemoDataSeederTest` | Senhas padrão só no profile `dev`; nos demais, senha aleatória que atende à política de senha; senha configurada sempre vence |
| `IdempotencyServiceTest` | Normalização da chave e hash do corpo da requisição |
| `RateLimiterTest` / `RateLimitFilterTest` | Janela, reset, concorrência (exatamente N permitidas), 429 + `Retry-After`, escolha do IP do cliente e rotas não afetadas (não precisam de Docker) |

### Frontend

```bash
cd frontend
npm run lint            # ESLint, zero warnings (o CI falha com qualquer aviso)
npm run typecheck       # tsc --noEmit
npm test                # Vitest
npm run test:coverage   # com piso de cobertura (vite.config.ts)
```

Testes e2e (Playwright) rodam contra a stack real, então exercitam cookies `HttpOnly`, CSRF e o refresh de sessão de verdade:

```bash
# na raiz: SEED_DEMO_USERS=true e SEED_USER_PASSWORD definidos no .env
docker compose up -d --build --wait
cd frontend
npx playwright install chromium
E2E_USER_PASSWORD=<SEED_USER_PASSWORD> npm run e2e
```

### Qualidade no backend

`mvn verify` executa, além dos testes:

- **JaCoCo**: falha se qualquer pacote `com.finpay.service` ou `com.finpay.security*` ficar abaixo de 70% de cobertura de linhas ou 55% de ramos (`jacoco.line.minimum` / `jacoco.branch.minimum` no `pom.xml`). O relatório fica em `backend/target/site/jacoco`.
- **SpotBugs** (limiar `High`, `spotbugs-exclude.xml` com as exclusões justificadas).

### CI

O workflow `.github/workflows/ci.yml` roda, a cada push e pull request:

- **backend**: build, testes (Docker/Testcontainers), gate de cobertura (JaCoCo) e SpotBugs;
- **frontend**: ESLint com `--max-warnings 0`, `tsc`, testes com cobertura e build;
- **e2e**: Playwright contra o `docker compose` real;
- **tls-smoke**: perfil `tls` (Caddy) com `scripts/tls-smoke.sh`;
- **docker** e **security** (Trivy, SBOM) como antes.

---

## 🛡 Notas de endurecimento

- **Erros HTTP corretos:** JSON malformado, parâmetro com tipo errado, verbo HTTP inválido e conflito de unicidade agora respondem 400/405/409 (antes, 500). Login em conta desativada/bloqueada responde 403.
- **Paginação limitada:** `size` máximo de 100 por página (`spring.data.web.pageable.max-page-size`).
- **Health check:** `GET /api/actuator/health`, usado pelos healthchecks do Docker e pelo `depends_on` do Compose. Também exposto: `prometheus`, que o nginx/Caddy bloqueiam (veja *Observabilidade*).
- **Contêineres:** backend e frontend rodam como usuário não-root (o frontend usa `nginxinc/nginx-unprivileged`, que escuta na porta 8080 do contêiner; no host continua em `localhost:3000`), ambos com `cap_drop: ALL` e `no-new-privileges`, e as imagens executam `apk upgrade` no build para incorporar correções do Alpine publicadas depois da imagem base; heap dimensionado pelo limite do contêiner, *graceful shutdown*; PostgreSQL publicado apenas em `127.0.0.1`; nginx com cabeçalhos de segurança (`Content-Security-Policy`, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`). Antes, esses cabeçalhos **não chegavam** ao navegador: o nginx só herda `add_header` do `server` em `location` que não declara nenhum, e todas declaravam `Cache-Control`. Agora cada `location` inclui `frontend/nginx/security-headers.conf`.
- **IP do cliente confiável:** o backend não publica porta no host, o frontend usa `/api` na mesma origem e o nginx **sobrescreve** `X-Forwarded-For` com o endereço do par que conectou. Antes, o navegador falava direto com a porta 8080 e podia forjar o cabeçalho para escapar do rate limit e falsificar o IP da auditoria.
- **Depósito:** só ADMIN credita carteiras, a menos que `DEPOSIT_SELF_SERVICE_ENABLED=true` (demonstração). Não há gateway de pagamento por trás do endpoint.
- **Seeder:** as senhas públicas (`Admin@123`/`User@123`) só existem no profile `dev`; nos demais, senha configurada ou aleatória (impressa uma vez).
- **Força bruta:** além do limite por IP, cada conta tem bloqueio temporário progressivo (HTTP 429), e os endpoints financeiros têm limite por usuário. O bloqueio é temporário e **não** usa `accountNonLocked`, então quem só conhece o e-mail da vítima atrasa o próximo login dela, mas não a desconecta nem desativa a conta.
- **Tokens revogados:** tabela `revoked_tokens` (migration `V12`); o logout continua valendo após reiniciar o backend.
- **Ciclo de vida da carteira:** `ACTIVE` ↔ `BLOCKED`; `CLOSED` é terminal (não pode ser bloqueada nem reativada). As regras ficam na entidade `Wallet`.
- **Moeda:** enum `Currency` (hoje só `BRL`) gravado por nome, mais `CHECK` no banco (migration `V15`). Para suportar outra moeda, acrescente-a ao enum **e** amplie o `CHECK` numa nova migration.
- **Flyway:** `baseline-on-migrate` só no profile `dev`. Em produção, apontar a aplicação para um banco não vazio que o Flyway nunca gerenciou falha na subida, em vez de "baselinar" e pular as migrations existentes. Bancos já gerenciados pelo Flyway não são afetados.
- **Swagger:** desligado por padrão (`SWAGGER_ENABLED=true` ou profile `dev` para ligar).
- **HTTPS:** perfil opcional `tls` do Compose (Caddy) com `Strict-Transport-Security`.
- **Valores monetários:** `@Digits(integer = 17, fraction = 2)` nos DTOs de depósito, saque e transferência; antes, `10.999` era aceito e o banco arredondava, divergindo do saldo em memória.
- **E-mail e documento:** cadastro normaliza o e-mail para minúsculas e a migration `V10` cria índice único em `lower(email)` (falha se já existirem contas que diferem só pela caixa: unifique-as antes). `documentNumber` passa por validação real de CPF/CNPJ (`ValidationUtil`), também no frontend.
- **Sessão x conta desativada:** o filtro JWT recusa tokens de contas desativadas, bloqueadas ou expiradas.
- **Versões alinhadas:** imagens Docker usam Java 21 e Node 22 (o Node 20 chegou ao fim da vida em abril de 2026), as mesmas versões do CI.
- **Imagens reproduzíveis:** todas as imagens base (Maven, Temurin, Node, nginx, PostgreSQL, Redis, Caddy) são fixadas por `tag@sha256`. O Dependabot (`docker` e `docker-compose`) propõe a atualização de tag e digest juntos; o `apk upgrade` no build continua trazendo correções do Alpine.
- **Contêineres sem root:** backend e frontend (nginx oficial, fixado por digest, rodando como usuário `nginx` na porta 8080) e Redis rodam sem privilégios, com `cap_drop: ALL` e `no-new-privileges`.
- **Frontend:** cliente HTTP único (`services/api.js`) sem nenhum token no JavaScript: envia os cookies, devolve o token CSRF e, ao receber `401`, faz **um** refresh compartilhado entre requisições simultâneas (e serializado entre abas com Web Locks, porque o refresh token é de uso único) e repete a requisição; o logout limpa a sessão local mesmo se a API estiver fora do ar; o campo de destino da transferência é o *número* da carteira.
- **Frontend (valores e idioma):** o valor da transferência sai do formulário como **string decimal** (`"1250.50"`, normalizada em `utils/money.ts`) e nunca passa por `parseFloat`; o Jackson converte direto para `BigDecimal`, e o backend continua validando duas casas. A interface usa um único idioma (pt-BR), com todos os textos em `frontend/src/i18n/pt-BR.ts`. As mensagens de erro vindas da API (`message` das respostas 4xx) continuam no idioma do backend.
- **Frontend (senha):** senha errada no login não é mais tratada como "sessão expirada" (sem recarregar a página).
- **Dependabot** semanal (Maven/npm) e mensal (Docker/Compose/Actions), e job de build das imagens Docker no CI.
- **Análise no CI:** Trivy (dependências, segredos e imagens), **CodeQL** (Java e JavaScript, workflow `codeql.yml`; desative o "default setup" do CodeQL nas configurações do repositório, senão o GitHub recusa os resultados), `npm audit` das dependências de produção e **SBOM CycloneDX** do código e das duas imagens, publicado como artefato do build.

---

## 🗺 Melhorias Futuras

- [x] Idempotência de requisições financeiras.
- [x] Testes de concorrência.
- [x] Pipeline de CI (GitHub Actions).
- [x] Rate limiting em `/auth/login` e `/auth/register` (em memória ou Redis, por `RATE_LIMIT_STORE`).
- [x] Versionar o `package-lock.json` do frontend (Dockerfile e CI usam `npm ci`).
- [x] Refresh token rotativo com detecção de reuso (access token de 15 min).
- [x] Lista de tokens revogados persistida no PostgreSQL (sobrevive a reinício e é compartilhada entre instâncias).
- [x] Bloqueio temporário por conta após senhas erradas seguidas (persistido no banco).
- [x] Rate limiters por IP/usuário em Redis (compartilhados entre réplicas).
- [x] Token de acesso em cookie `HttpOnly` + CSRF (o JWT não fica mais no `localStorage`).
- [x] Imagens Docker fixadas por digest (Dependabot atualiza tag e digest), CodeQL, SBOM (CycloneDX) e `npm audit` no CI.
- [x] Observabilidade: métricas Micrometer/Prometheus, logs JSON com correlation ID (propagado para `audit_logs`) e alertas.
- [x] Migrar o frontend do Create React App (descontinuado) para Vite, com TypeScript nos módulos críticos e textos centralizados em pt-BR (react-i18next).
- [x] Gate de cobertura (JaCoCo), SpotBugs, ESLint sem avisos, testes e2e (Playwright) e smoke test do perfil `tls` no CI.
- [x] Histórico de transações com filtros no servidor (tipo, status, período, busca), sinal +/- conforme o lado da carteira e botão de reversão na interface.
- [ ] Deploy automatizado (CD).
- [ ] Integração com serviços externos de pagamento.
- [ ] Notificações de movimentações financeiras.
- [ ] Testes de carga.

---

## 🤝 Contribuindo

Contribuições são bem-vindas!

1. Faça um fork do projeto.
2. Crie uma branch para sua funcionalidade:

```bash
git checkout -b feature/AmazingFeature
```

3. Faça suas alterações e commit:

```bash
git commit -m "Add AmazingFeature"
```

4. Envie para o repositório:

```bash
git push origin feature/AmazingFeature
```

5. Abra um Pull Request.

---

## 📄 Licença

Este projeto está licenciado sob a **MIT License**.

---

<p align="center">
  Desenvolvido por <strong>Adan William</strong>
  <br>
  <a href="https://github.com/adanwilliamdev">GitHub</a>
  &nbsp;•&nbsp;
  <a href="https://adanwilliamdev.github.io/">Portfólio</a>
</p>
