# Stock Ledger

API REST para registrar entradas e saídas de estoque e consultar o histórico. A regra central é que duas retiradas simultâneas não podem consumir o mesmo saldo. Uma repetição de requisição com a mesma chave também só produz um lançamento.

**Java 21 · Spring Boot · Spring JDBC · Flyway · PostgreSQL · JUnit**

## Executar

Com Java 21 e Maven, rode na pasta do projeto:

```sh
mvn verify
java -jar target/stock-ledger-1.0.0.jar
```

A API inicia em `http://127.0.0.1:8080`, com H2 em memória. Use [requests.http](requests.http) em um cliente compatível ou envie as requisições da tabela abaixo.

### Roteiro rápido

1. Cadastre um produto fictício enviando `{"sku":"CABO-01","name":"Cabo USB"}`.
2. Use o UUID retornado para registrar uma entrada de 10 unidades com `{"direction":"IN","quantity":10}` e o cabeçalho `Idempotency-Key: entrada-01`. A resposta é `201` e o saldo vai a 10.
3. Repita a mesma entrada e a mesma chave. A API devolve `200`, o mesmo lançamento e o cabeçalho `Idempotency-Replayed: true`. O saldo continua 10.
4. Tente retirar 11 unidades com uma chave nova. Você recebe `409` com o erro `insufficient-stock`. Consulte o histórico para verificar que só existe a entrada.

| Método e rota | Operação |
| --- | --- |
| `POST /api/products` | Cadastra um produto com saldo inicial zero. |
| `GET /api/products?limit=20&offset=0` | Lista produtos com paginação. |
| `GET /api/products/{id}` | Mostra o saldo atual. |
| `POST /api/products/{id}/movements` | Registra uma entrada ou saída usando `Idempotency-Key`. |
| `GET /api/products/{id}/movements?limit=20&offset=0` | Lista o histórico paginado. |
| `GET /api/products/{id}/movements/{movementId}` | Consulta um lançamento específico. |

## Como o saldo é protegido

O serviço bloqueia a linha do produto com `SELECT … FOR UPDATE`. Com o bloqueio em mãos, verifica se a chave de idempotência já existe, calcula o novo saldo e escreve o saldo e o lançamento na mesma transação. Uma restrição única protege as chaves por produto, e o banco impede saldos negativos. A reutilização da chave com outro conteúdo retorna `409`.

Os testes verificam o contrato HTTP, a repetição de uma chamada, a duplicidade de SKU, os erros de entrada e duas retiradas concorrentes de sete unidades em um estoque de dez. Só uma retirada pode ser aceita.

## PostgreSQL

O perfil `postgres` utiliza PostgreSQL e aplica a mesma migração Flyway. Com Docker Compose, execute no PowerShell:

```powershell
$env:DB_PASSWORD = 'senha-local-de-demonstracao'
docker compose up -d --wait
java -jar target/stock-ledger-1.0.0.jar --spring.profiles.active=postgres
```

A configuração aceita `DB_URL`, `DB_USER` e `DB_PASSWORD`. Com o banco em execução, também é possível rodar a suíte nesse perfil com `mvn test -Dspring.profiles.active=postgres`.
