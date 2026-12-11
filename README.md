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

## 📌 Sobre o Projeto

O **FinPay** é uma plataforma full stack de carteira digital desenvolvida para simular operações financeiras de uma aplicação bancária moderna.

O sistema permite o gerenciamento de carteiras, depósitos, transferências entre usuários e acompanhamento de movimentações financeiras por meio de um ledger transacional.

O projeto foi desenvolvido com atenção especial à **integridade dos dados financeiros**, utilizando mecanismos de controle de concorrência, bloqueios de registros no banco de dados, auditoria e regras de reversão de operações.

### 🎯 Principais diferenciais

- Arquitetura Full Stack com Java, Spring Boot e React.
- Autenticação e autorização utilizando JWT.
- Ledger para registro e rastreabilidade de operações financeiras.
- Controle de concorrência com bloqueios pessimistas e otimistas.
- Reversão de transações com validação de regras de negócio.
- Idempotência (`Idempotency-Key`) em depósitos, saques e transferências.
- Auditoria de operações e rastreamento de falhas.
- Versionamento do banco de dados com Flyway.
- Documentação da API com Swagger/OpenAPI.
- Testes de integração com PostgreSQL real (Testcontainers), incluindo cenários de concorrência, e CI com GitHub Actions.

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
| JWT | Autenticação baseada em tokens |
| Lombok | Redução de código boilerplate |
| Jakarta Validation | Validação de dados |
| OpenAPI / Swagger | Documentação da API |

### Frontend

| Tecnologia | Utilização |
|---|---|
| React 18 | Biblioteca de interface |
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

- Autenticação utilizando JWT (expiração padrão de 2 horas, configurável).
- Logout com revogação do token no servidor (`jti`).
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

O sistema registra depósitos, transferências, reversões e tentativas de operações rejeitadas.

Os registros de operações malsucedidas recebem status `FAILED`, incluindo o motivo da rejeição, sem modificar os saldos das carteiras.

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
| Remetente | Pode reverter suas transferências e saques dentro da janela permitida |
| Destinatário | Não pode reverter transferências recebidas |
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

`POST /auth/login` (10/min por IP) e `POST /auth/register` (5/h por IP) são limitados por uma janela fixa em memória. Acima do limite a requisição nem chega ao controller: `429 Too Many Requests` com o header `Retry-After`. O IP vem de `getRemoteAddr()`; `X-Forwarded-For` só é considerado com `RATE_LIMIT_TRUST_FORWARDED_FOR=true` e, nesse caso, usa-se o **último** salto (o acrescentado pelo seu proxy), porque os anteriores podem ser forjados pelo cliente. A mesma regra vale para o IP gravado nas transações e na auditoria. Limitação: o estado é por instância e zera ao reiniciar; com várias réplicas, mover para Redis.

### 4. Auditoria e integridade

- Registro de operações financeiras.
- Histórico de operações rejeitadas.
- Rastreabilidade das reversões.
- Validação de saldo antes das movimentações.
- Integridade dos registros por meio de transações de banco de dados.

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

---

## 🏗️ Arquitetura do Projeto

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
│   ├── public/
│   ├── src/
│   │   ├── components/
│   │   ├── context/
│   │   ├── hooks/
│   │   ├── services/
│   │   └── utils/
│   └── package.json
│
├── .github/workflows/ci.yml
├── .env.example
└── docker-compose.yml
```

---

## ⚙️ Executando o Projeto

### Pré-requisitos

- Docker e Docker Compose
- Java 21 e Maven 3.9+ (para rodar o backend localmente)
- Node.js 18+ (para rodar o frontend localmente)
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
# edite o .env: defina POSTGRES_PASSWORD e gere o JWT_SECRET com
openssl rand -hex 32
```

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

O Caddy termina o TLS (certificados automáticos para um domínio público), envia `Strict-Transport-Security` e encaminha `/api` ao backend e o resto ao frontend. Esse perfil **não é exercitado pelo CI**: revise antes de usar em produção.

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

O frontend chama sempre `/api` na própria origem; em desenvolvimento o servidor do CRA encaminha essas chamadas para `http://localhost:8080` (campo `proxy` do `package.json`), então não há CORS nem URL do backend embutida no bundle.

---

## ⚙️ Variáveis de Ambiente

| Variável | Obrigatória | Padrão | Descrição |
|---|---|---|---|
| `JWT_SECRET` | **Sim** | — | Chave de assinatura JWT (mínimo 64 caracteres) |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | Não | `localhost` / `finpay_user` / `finpay_password` | Conexão com o PostgreSQL |
| `JWT_EXPIRATION_MS` | Não | `7200000` (2h) | Validade do token |
| `REVERSAL_USER_WINDOW_MINUTES` | Não | `30` | Janela para o remetente reverter uma operação |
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

> ⚠️ Credenciais destinadas exclusivamente a ambientes de desenvolvimento e demonstração.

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
| `POST` | `/api/auth/register` | Registrar usuário |
| `POST` | `/api/auth/login` | Realizar login |
| `POST` | `/api/auth/logout` | Realizar logout (revoga o token) |

### 💳 Wallets

| Método | Endpoint | Descrição |
|---|---|---|
| `GET` | `/api/wallets` | Listar carteiras (ADMIN) |
| `GET` | `/api/wallets/{id}` | Consultar carteira |
| `GET` | `/api/wallets/user/{userId}` | Consultar carteira por usuário |
| `POST` | `/api/wallets/{id}/block` | Bloquear carteira (ADMIN) |
| `POST` | `/api/wallets/{id}/activate` | Ativar carteira (ADMIN) |

### 💸 Transactions

| Método | Endpoint | Descrição |
|---|---|---|
| `POST` | `/api/transactions/deposit` | Realizar depósito (aceita `Idempotency-Key`) |
| `POST` | `/api/transactions/withdraw` | Realizar saque (aceita `Idempotency-Key`) |
| `POST` | `/api/transactions/transfer` | Realizar transferência (aceita `Idempotency-Key`) |
| `GET` | `/api/transactions/wallet/{walletId}` | Listar transações |
| `GET` | `/api/transactions/wallet/{walletId}/balance` | Consultar saldo e indicadores |
| `POST` | `/api/transactions/{id}/reverse` | Reverter transação |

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
| `TransactionConcurrencyTest` | Transferências opostas simultâneas conservam o dinheiro e não geram deadlock; disputa por saldo nunca deixa a carteira negativa e registra as rejeições como `FAILED`; reversões simultâneas da mesma transação: só uma vence; retentativa com a mesma `Idempotency-Key` move o dinheiro uma vez só (inclusive em requisições simultâneas); regras de autorização de reversão, saque e transferência |
| `TransactionApiTest` | Fluxo HTTP completo com a cadeia de segurança real: registro, JWT, logout revogando o token, `Idempotency-Key`, códigos 400/401/403/422 |
| `WalletTest` | Regras de crédito/débito da entidade e ausência de recursão em `equals`/`hashCode` |
| `JwtTokenProviderTest` | Segredo fraco impede a inicialização, `jti` único por token, token adulterado/expirado rejeitado |
| `TokenBlacklistTest` | Revogação gravada no PostgreSQL: vale para uma instância nova (sobrevive a reinício), revogar duas vezes não falha, expirados são removidos |
| `LoginAttemptServiceTest` / `LoginLockoutApiTest` | Bloqueio da conta após N senhas erradas, tempo dobrando até o teto, decaimento das falhas antigas, sucesso zera o contador, uma conta bloqueada não afeta outra (HTTP 429 + `Retry-After`) |
| `TransactionRateLimitFilterTest` | Limite por usuário nos endpoints financeiros (compartilhado entre eles), leituras e requisições anônimas não são afetadas |
| `DepositAuthorizationTest` | Com a configuração padrão, usuário comum não deposita; ADMIN deposita em qualquer carteira |
| `DemoDataSeederTest` | Senhas padrão só no profile `dev`; nos demais, senha aleatória que atende à política de senha; senha configurada sempre vence |
| `IdempotencyServiceTest` | Normalização da chave e hash do corpo da requisição |
| `RateLimiterTest` / `RateLimitFilterTest` | Janela, reset, concorrência (exatamente N permitidas), 429 + `Retry-After`, escolha do IP do cliente e rotas não afetadas (não precisam de Docker) |

### Frontend

```bash
cd frontend
npm test -- --watchAll=false
```

### CI

O workflow `.github/workflows/ci.yml` roda os testes do backend (com Docker/Testcontainers), os testes do frontend e o build do frontend a cada push e pull request.

---

## 🗺️ Melhorias Futuras

- [x] Idempotência de requisições financeiras.
- [x] Testes de concorrência.
- [x] Pipeline de CI (GitHub Actions).
- [x] Rate limiting em `/auth/login` e `/auth/register` (em memória, por instância).
- [x] Versionar o `package-lock.json` do frontend (Dockerfile e CI usam `npm ci`).
- [ ] Refresh token (hoje o token dura 2h e é revogado apenas no logout).
- [x] Lista de tokens revogados persistida no PostgreSQL (sobrevive a reinício e é compartilhada entre instâncias).
- [x] Bloqueio temporário por conta após senhas erradas seguidas (persistido no banco).
- [ ] Rate limiters por IP/usuário em Redis (hoje em memória, por instância: ok para uma réplica).
- [ ] Token de acesso em cookie `httpOnly` + refresh token rotativo (hoje o JWT fica no `localStorage`; a CSP restritiva reduz o risco de XSS, mas não o elimina).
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

---

## 🛡️ Notas de endurecimento

- **Erros HTTP corretos:** JSON malformado, parâmetro com tipo errado, verbo HTTP inválido e conflito de unicidade agora respondem 400/405/409 (antes, 500). Login em conta desativada/bloqueada responde 403.
- **Paginação limitada:** `size` máximo de 100 por página (`spring.data.web.pageable.max-page-size`).
- **Health check:** `GET /api/actuator/health` (somente `health` exposto); usado pelos healthchecks do Docker e pelo `depends_on` do Compose.
- **Contêineres:** backend e frontend rodam como usuário não-root (o frontend usa `nginxinc/nginx-unprivileged`, que escuta na porta 8080 do contêiner; no host continua em `localhost:3000`), ambos com `cap_drop: ALL` e `no-new-privileges`, e as imagens executam `apk upgrade` no build para incorporar correções do Alpine publicadas depois da imagem base; heap dimensionado pelo limite do contêiner, heap dimensionado pelo limite do contêiner, *graceful shutdown*; PostgreSQL publicado apenas em `127.0.0.1`; nginx com cabeçalhos de segurança (`Content-Security-Policy`, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`). Antes, esses cabeçalhos **não chegavam** ao navegador: o nginx só herda `add_header` do `server` em `location` que não declara nenhum, e todas declaravam `Cache-Control`. Agora cada `location` inclui `frontend/nginx/security-headers.conf`.
- **IP do cliente confiável:** o backend não publica porta no host, o frontend usa `/api` na mesma origem e o nginx **sobrescreve** `X-Forwarded-For` com o endereço do par que conectou. Antes, o navegador falava direto com a porta 8080 e podia forjar o cabeçalho para escapar do rate limit e falsificar o IP da auditoria.
- **Depósito:** só ADMIN credita carteiras, a menos que `DEPOSIT_SELF_SERVICE_ENABLED=true` (demonstração). Não há gateway de pagamento por trás do endpoint.
- **Seeder:** as senhas públicas (`Admin@123`/`User@123`) só existem no profile `dev`; nos demais, senha configurada ou aleatória (impressa uma vez).
- **Força bruta:** além do limite por IP, cada conta tem bloqueio temporário progressivo (HTTP 429), e os endpoints financeiros têm limite por usuário. O bloqueio é temporário e **não** usa `accountNonLocked`, então quem só conhece o e-mail da vítima atrasa o próximo login dela, mas não a desconecta nem desativa a conta.
- **Tokens revogados:** tabela `revoked_tokens` (migration `V12`); o logout continua valendo após reiniciar o backend.
- **Swagger:** desligado por padrão (`SWAGGER_ENABLED=true` ou profile `dev` para ligar).
- **HTTPS:** perfil opcional `tls` do Compose (Caddy) com `Strict-Transport-Security`.
- **Valores monetários:** `@Digits(integer = 17, fraction = 2)` nos DTOs de depósito, saque e transferência; antes, `10.999` era aceito e o banco arredondava, divergindo do saldo em memória.
- **E-mail e documento:** cadastro normaliza o e-mail para minúsculas e a migration `V10` cria índice único em `lower(email)` (falha se já existirem contas que diferem só pela caixa: unifique-as antes). `documentNumber` passa por validação real de CPF/CNPJ (`ValidationUtil`), também no frontend.
- **Sessão x conta desativada:** o filtro JWT recusa tokens de contas desativadas, bloqueadas ou expiradas.
- **Versões alinhadas:** imagens Docker usam Java 21 e Node 20, as mesmas versões do CI.
- **Frontend:** cliente HTTP único (`services/api.js`); logout limpa o token local mesmo se a API estiver fora do ar; o campo de destino da transferência é o *número* da carteira.
- **Frontend (senha):** senha errada no login não é mais tratada como "sessão expirada" (sem recarregar a página).
- **Dependabot** semanal (Maven/npm) e job de build das imagens Docker no CI.
