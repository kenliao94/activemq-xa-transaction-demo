# ActiveMQ 6 XA Transaction Demo

A four-container cluster that demonstrates **XA (distributed) transactions** spanning
Apache ActiveMQ Classic 6 and PostgreSQL, coordinated by Narayana JTA.

## Architecture

```
┌─────────────────────────────────────────────────────────────────────┐
│  Docker Compose cluster                                              │
│                                                                      │
│  ┌──────────────┐     OpenWire/XA     ┌──────────────────────────┐  │
│  │     app      │◄───────────────────►│  broker                  │  │
│  │ Spring Boot  │                     │  ActiveMQ Classic 6.1.2  │  │
│  │ Narayana JTA │                     └──────────────────────────┘  │
│  │ (port 8080)  │     JDBC/XA         ┌──────────────────────────┐  │
│  │              │◄───────────────────►│  db                      │  │
│  └──────┬───────┘                     │  PostgreSQL 16            │  │
│         │                             └──────────────────────────┘  │
│         │  shared txlogs volume                                      │
│         ▼                                                            │
│  ┌──────────────┐                                                    │
│  │  txmanager   │  Narayana Recovery Manager                        │
│  │  (port 4712) │  Drives orphaned XA branches to completion        │
│  └──────────────┘  after an app crash between prepare and commit    │
└─────────────────────────────────────────────────────────────────────┘
```

| Container    | Image / Build           | Purpose                                      |
|--------------|-------------------------|----------------------------------------------|
| `app`        | `./app` (Spring Boot)   | Business logic, REST API, XA transaction coordinator |
| `broker`     | `./broker` (ActiveMQ 6) | JMS message broker, XA resource 1            |
| `db`         | `postgres:16-alpine`    | Relational store, XA resource 2              |
| `txmanager`  | `./txmanager` (Narayana)| Standalone recovery daemon                   |

## How XA Transactions Work

### Two-Phase Commit (2PC)

XA transactions guarantee **all-or-nothing** atomicity across multiple independent
resources (here: a message broker and a relational database).

```
Phase 1 – Prepare
  Narayana asks ActiveMQ:   "Can you commit?"  → "Yes, prepared"
  Narayana asks PostgreSQL: "Can you commit?"  → "Yes, prepared"

Phase 2 – Commit (only if both said yes)
  Narayana tells ActiveMQ:   "Commit"
  Narayana tells PostgreSQL: "Commit"

If either resource says "No" in Phase 1, or if the app crashes before
Phase 2, Narayana rolls back both resources.
```

### Happy-path flow (`POST /orders`)

```
1. Spring opens a JTA transaction (Narayana)
2. INSERT INTO orders  ──────────────────► PostgreSQL XA session enlisted
3. send to order.queue ──────────────────► ActiveMQ  XA session enlisted
4. Method returns → 2PC: prepare both, then commit both atomically
```

### Consumer flow (`@JmsListener` on `order.queue`)

```
1. Spring opens a JTA transaction
2. Receive message from order.queue ─────► ActiveMQ  XA session enlisted
3. INSERT INTO order_audit ──────────────► PostgreSQL XA session enlisted
4. 2PC commit: message acknowledged + audit row persisted atomically
   (if DB insert fails → message is redelivered by the broker)
```

### Rollback demo (`POST /orders?fail=true`)

An exception is thrown after the DB insert but before the JMS send.
Narayana rolls back the XA transaction. **Neither** the database row nor
the JMS message survives — atomicity is preserved across both resources.

### Recovery after a crash (`txmanager`)

If the `app` container dies between Phase 1 (prepare) and Phase 2 (commit),
prepared-but-unresolved XA branches remain open on PostgreSQL and ActiveMQ.
The `txmanager` container:

1. Shares the same `txlogs` Docker volume (Narayana ObjectStore).
2. Periodically scans it for incomplete transactions.
3. Re-opens XA connections to PostgreSQL and ActiveMQ.
4. Drives each prepared branch to its correct outcome (commit or rollback).

## Prerequisites

- Docker 24+ and Docker Compose v2

## Quick Start

```bash
# Build all four images and start the cluster
docker compose up --build

# Wait for the health checks to pass, then:

# Happy path — DB row + JMS message, both committed atomically
curl -s -XPOST "http://localhost:8080/orders?item=Widget&quantity=3" | jq

# Failure path — proves atomic rollback (no DB row, no JMS message)
curl -s -XPOST "http://localhost:8080/orders?item=Widget&fail=true&quantity=1" | jq

# List orders persisted in PostgreSQL (only successful ones appear)
curl -s http://localhost:8080/orders | jq

# List audit records written by the JMS consumer
curl -s http://localhost:8080/orders/audit | jq
```

## REST API

| Method | Path                         | Description                                                  |
|--------|------------------------------|--------------------------------------------------------------|
| `POST` | `/orders`                    | Place an order (XA commit across DB + JMS)                   |
| `POST` | `/orders?fail=true`          | Place an order but simulate a mid-transaction crash          |
| `GET`  | `/orders`                    | List all orders in PostgreSQL                                |
| `GET`  | `/orders/audit`              | List audit records written by the JMS consumer               |

Query parameters for `POST /orders`:

| Parameter  | Default   | Description          |
|------------|-----------|----------------------|
| `item`     | `Widget`  | Name of the item     |
| `quantity` | `1`       | Quantity ordered     |
| `fail`     | `false`   | Simulate TX failure  |

## Ports

| Port   | Service              |
|--------|----------------------|
| `8080` | App REST API         |
| `8161` | ActiveMQ admin UI (`admin` / `admin`) |
| `61616`| ActiveMQ OpenWire    |
| `5432` | PostgreSQL           |
| `4712` | Narayana recovery    |

## Key Dependencies

| Component               | Version   |
|-------------------------|-----------|
| Spring Boot             | 3.3.4     |
| Narayana (`me.snowdrop`)| 3.3.2     |
| ActiveMQ Classic client | 6.1.2     |
| ActiveMQ Classic broker | 6.1.2     |
| PostgreSQL driver       | managed   |
| PostgreSQL server       | 16        |

## Project Structure

```
.
├── docker-compose.yml
├── db/
│   └── init.sql                          # Creates orders + order_audit tables
├── broker/
│   ├── Dockerfile                        # FROM apache/activemq-classic:6.1.2
│   └── conf/activemq.xml                 # Broker config with DLQ policy
├── txmanager/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/example/txmanager/
│       ├── RecoveryManagerService.java   # Main: starts Narayana recovery loop
│       ├── PostgresXAResourceRecoveryHelper.java
│       └── ActiveMQXAResourceRecoveryHelper.java
└── app/
    ├── Dockerfile
    ├── pom.xml
    └── src/main/java/com/example/txdemo/
        ├── TxDemoApplication.java
        ├── config/
        │   ├── DataSourceConfig.java     # PGXADataSource bean
        │   └── JmsConfig.java            # ActiveMQXAConnectionFactory bean
        ├── model/
        │   ├── Order.java
        │   └── OrderAudit.java
        ├── repository/
        │   ├── OrderRepository.java
        │   └── OrderAuditRepository.java
        ├── service/OrderService.java     # @Transactional XA business logic
        └── controller/OrderController.java
```
