# Project Library: The Monolith

## Introduction

Project Library is a small library management system you run in your browser. It keeps track of the books in the
collection, the members who borrow them, and the loans and reservations that connect the two.

As a user you can:

- Browse the catalog of books and add new titles.
- Register members.
- Check out a book to a member and return it when they're done.
- Reserve a book and fulfill the reservation once a copy is available.
- See which loans are overdue and what late fees apply.

Everything runs in a single web app backed by a local SQLite database, so there is nothing else to install or configure:
start it and it's ready to use.

## Using the app

The browser UI is a single page with four tabs. Each tab has a small form at the top to create records, and a table
below that lists what already exists.

| Tab              | What you can do                                                                                                                                    |
|------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| **Books**        | Add a book (title, author, ISBN, number of copies) and see total vs. available copies.                                                             |
| **Members**      | Register a member (name, email).                                                                                                                   |
| **Loans**        | Check out a book to a member by their IDs; return a loan with its **Return** button. The table shows due date, return status, and any overdue fee. |
| **Reservations** | Reserve a book by member and book IDs; turn a reservation into a loan with **Fulfill**.                                                            |

The page is plain HTML + Bulma CSS + a single `app.js`. It calls the same REST endpoints documented below and re-renders
the tables after each action, so there is no build step for the frontend.

## Stack

- **Backend**: [Javalin](https://javalin.io) 7 (Jetty 12)
- **Database**: SQLite (via `org.xerial:sqlite-jdbc`)
- **ORM**: [ORMLite](https://ormlite.com) 6.1
- **JSON**: [Jackson](https://github.com/FasterXML/jackson-databind)
- **Frontend**: [Bulma](https://bulma.io) CSS (CDN) + vanilla JavaScript
- **Build**: Gradle (`application` plugin)

## Architecture

A classic **monolith** with a layered structure. Requests flow one-way down the stack:

```
controller ──▶ service ──▶ dao ──▶ model (persisted via ORMLite)
```

| Layer      | Package         | Responsibility                                         |
|------------|-----------------|--------------------------------------------------------|
| Controller | `...controller` | HTTP routes, JSON (de)serialization, status codes      |
| Service    | `...service`    | Business rules (checkout, returns, fees, reservations) |
| DAO        | `...dao`        | ORMLite CRUD wrappers                                  |
| Model      | `...model`      | Domain entities mapped to SQLite tables                |
| Database   | `...db`         | Connection source, table creation, seed data           |

Wiring is done manually in `App.main`: DAOs → services → controllers, then each controller registers its own routes on a
shared `Javalin` instance. Static files in `src/main/resources/public` are served at `/`. A class diagram lives in
`docs/class-diagram.puml`.

## Project structure

```
src/main/java/cl/ucn/disc/arqsist/library/
├── App.java                      # entry point & manual DI wiring
├── controller/                   # Javalin route handlers
├── service/                      # business logic
├── dao/                          # ORMLite DAO wrappers
├── db/Database.java              # connection, tables, seeding
└── model/                        # Book, Member, Loan, Reservation
src/main/resources/public/        # static frontend (index.html, app.js)
src/test/java/...                 # JUnit 5 tests
docs/class-diagram.puml           # PlantUML class diagram
```

## Domain

- **Book** — `title`, `author`, `isbn`, `totalCopies`, `availableCopies`.
- **Member** — `name`, `email`.
- **Loan** — links a member to a book with `loanDate`, `dueDate`, `returnDate`, `returned`, `overdueFee`.
- **Reservation** — links a member to a book with `reservedAt`, `fulfilled`.

### Business rules:

- Checkout decrements `availableCopies` and sets a due date.
- Returning a loan increments `availableCopies`; overdue returns accrue a fee of 1.0 per day past due.
- A reservation can later be *fulfilled*, turning it into a loan.

## Run

```bash
./gradlew run
```

Then open http://localhost:7070

The SQLite database file `database.db` is created in the project directory on first run and seeded with a few books
and members.

## REST API

| Method | Path                         | Description                                     |
|--------|------------------------------|-------------------------------------------------|
| GET    | `/books?page=1&size=20`      | List books by page, ordered by `id`. Defaults: `page=1`, `size=20` (max 100). Returns `{items, page, size, total}`; HTTP 400 on bad input |
| POST   | `/books`                     | Add a book `{title, author, isbn, totalCopies}` |
| GET    | `/books/{id}`                | Get one book                                    |
| GET    | `/members`                   | List all members                                |
| POST   | `/members`                   | Register a member `{name, email}`               |
| GET    | `/loans`                     | List all loans                                  |
| POST   | `/loans`                     | Checkout `?memberId=&bookId=`                   |
| POST   | `/loans/{id}/return`         | Return a loan                                   |
| GET    | `/loans/overdue`             | List overdue loans                              |
| GET    | `/reservations`              | List all reservations                           |
| POST   | `/reservations`              | Reserve `?memberId=&bookId=`                    |
| POST   | `/reservations/{id}/fulfill` | Fulfill a reservation                           |

### Notes & examples

All responses are JSON. `POST` bodies are JSON; loan/reservation creation passes the IDs as query parameters instead of
a body.

Add a book:

```bash
curl -X POST http://localhost:7070/books \
  -H "Content-Type: application/json" \
  -d '{"title":"Clean Architecture","author":"Robert C. Martin","isbn":"9780134494166","totalCopies":2}'
```

Check out book `1` to member `1`:

```bash
curl -X POST "http://localhost:7070/loans?memberId=1&bookId=1"
```

Return loan `1`:

```bash
curl -X POST http://localhost:7070/loans/1/return
```

List overdue loans:

```bash
curl http://localhost:7070/loans/overdue
```

Reserve and then fulfill a reservation:

```bash
curl -X POST "http://localhost:7070/reservations?memberId=1&bookId=1"
curl -X POST http://localhost:7070/reservations/1/fulfill
```

## Performance

`GET /books` is paginated (see the REST API table). Measured with 10,000 books at concurrency 50, median of three JMeter runs:

| Metric | Before | After |
|---|---|---|
| p95 latency | 4424 ms | 88 ms |
| Bytes per response | 83,057 | 463 |

The browser shows the first 100 books and the total. Method, full results and limitations: [`docs/benchmark-stage-4.md`](docs/benchmark-stage-4.md).

Closed: performance baseline (#19) and unbounded result set (#20). Open: response compression (#21, not present because Javalin already compresses) and read cache (#22).

## gRPC API

The member module is also a gRPC service. The contract is `src/main/proto/member.proto`. The server binds to
`127.0.0.1:50051` at startup. The browser keeps using REST. `MemberClientApp` is an example gRPC client.

| RPC              | Request                 | Reply              |
|------------------|-------------------------|--------------------|
| `RegisterMember` | `RegisterMemberRequest` | `MemberMessage`    |
| `ListMembers`    | `ListMembersRequest`    | `ListMembersReply` |
| `GetMember`      | `GetMemberRequest`      | `MemberMessage`    |

A missing member gives the gRPC status `NOT_FOUND`. There is no TLS and no authentication: the server accepts
connections from the local host only.

Start the app with `./gradlew run`. Then run the client in a second terminal:

```bash
./gradlew runClient
./gradlew runClient --args="1 2"
```

## Docker

Docker Compose runs the application in a container. The file `docker-compose.yaml` describes the services. The `Dockerfile` makes the image `library:stage5`.
Stop `./gradlew run` first. It uses the same ports: 7070 and 50051.

### Commands

Build the image and start the application:

```bash
docker compose up -d --build
```

Wait until `docker compose ps` shows `library` as `healthy`. Then open `http://localhost:7070`.

Show the logs:

```bash
docker compose logs -f library
```

Stop the application:

```bash
docker compose down
```

This command removes the container. It keeps the data.

### gRPC client

The client is in the Compose profile `tools`. The command `docker compose up` does not start it. Run the client in a container:

```bash
docker compose run --rm member-client
docker compose run --rm member-client 1 2
```

The client lists all members. Then it reads each member ID that you give. It exits with code 1 if a member is not found.

### Data

The database file is `/data/database.db`. It is in the Docker volume `library-data`. The data stays after `docker compose down`.
Compose adds the project name to the volume name. For the folder `library`, the full name is `library_library-data`.

To delete the data, run:

```bash
docker compose down -v
```

This command deletes all books, members, loans, and reservations. The next start creates a new database with the seed data.

### Environment variables

| Variable           | Used by               | Default in the code | Value in Docker                   |
|--------------------|-----------------------|---------------------|-----------------------------------|
| `DB_PATH`          | Application           | `database.db`       | `/data/database.db` (image)       |
| `GRPC_BIND_HOST`   | Application           | `127.0.0.1`         | `0.0.0.0` (image)                 |
| `GRPC_TARGET_HOST` | `MemberClientApp`     | `127.0.0.1`         | `library` (`docker-compose.yaml`) |

The gRPC port is always 50051. The application logs `DB_PATH` and `GRPC_BIND_HOST` at start. The client logs `GRPC_TARGET_HOST`.

### Image size

The image `library:stage5` has a disk usage of 489 MB. Its content size is 142 MB.
Get these values with `docker image ls library:stage5`.

### Security limits

- The gRPC server has no TLS. It has no authentication.
- Compose publishes port 50051 on the host loopback (`127.0.0.1`) only. Other computers cannot connect to it.
- The client and the server use plain gRPC in the Compose network.
- The REST API has no authentication. Compose publishes port 7070 on all interfaces.

### Acceptance cases

The cases ran in Windows PowerShell on 16 December 2026. The cases start from a clean state: `docker compose down -v`.
Long output is cut. Each cut is marked with `...`.

**Case 1.** Build and start. All build layers came from the cache.

```text
docker compose --progress=plain up -d --build
...
 Image library:stage5 Built
 Volume library_library-data Created
 Network library_default Created
 Container library-library-1 Started

docker compose ps
NAME                IMAGE            COMMAND                  SERVICE   CREATED          STATUS                    PORTS
library-library-1   library:stage5   "/__cacert_entrypoin…"   library   24 seconds ago   Up 23 seconds (healthy)   0.0.0.0:7070->7070/tcp, [::]:7070->7070/tcp, 127.0.0.1:50051->50051/tcp
```

**Case 2.** Open `http://localhost:7070` in the browser. The page shows these counts: 3 books, 3 members, 2 active loans, and 1 overdue loan.
The book table has "Clean Code", "The Pragmatic Programmer", and "Design Patterns".

**Case 3.** In Windows PowerShell, `curl` is an alias of `Invoke-WebRequest`. Use `curl.exe` to see only the JSON.

```text
curl http://localhost:7070/members
StatusCode        : 200
StatusDescription : OK
Content           : [{"id":1,"name":"Ada Lovelace","email":"ada@example.com"},{"id":2,"name":"Grace Hopper","email":"grace@example.com"},{"id":3,"name":"Alan Turing","email":"alan@example.com"}]
```

**Case 4.** The client logs one line for each member. The exit code is 0.

```text
docker compose run --rm member-client
2026-12-17 00:28:28.434 INFO  c.u.d.a.library.MemberClientApp - configuration: GRPC_TARGET_HOST=library
2026-12-17 00:28:29.095 INFO  c.u.d.a.library.MemberClientApp - member 1: Ada Lovelace <ada@example.com>
2026-12-17 00:28:29.095 INFO  c.u.d.a.library.MemberClientApp - member 2: Grace Hopper <grace@example.com>
2026-12-17 00:28:29.095 INFO  c.u.d.a.library.MemberClientApp - member 3: Alan Turing <alan@example.com>
```

**Case 5.** The client lists the members first. Then it logs the error. The exit code is 1.

```text
docker compose run --rm member-client 9999
2026-12-17 00:28:43.070 INFO  c.u.d.a.library.MemberClientApp - configuration: GRPC_TARGET_HOST=library
2026-12-17 00:28:43.514 INFO  c.u.d.a.library.MemberClientApp - member 1: Ada Lovelace <ada@example.com>
2026-12-17 00:28:43.515 INFO  c.u.d.a.library.MemberClientApp - member 2: Grace Hopper <grace@example.com>
2026-12-17 00:28:43.515 INFO  c.u.d.a.library.MemberClientApp - member 3: Alan Turing <alan@example.com>
2026-12-17 00:28:43.581 ERROR c.u.d.a.library.MemberClientApp - member not found: Member not found: 9999
```

**Case 6.** The member "Test" was registered in the UI. The option `--wait` makes `up` wait until `library` is healthy.

```text
curl.exe -s http://localhost:7070/members
[{"id":1,"name":"Ada Lovelace","email":"ada@example.com"},{"id":2,"name":"Grace Hopper","email":"grace@example.com"},{"id":3,"name":"Alan Turing","email":"alan@example.com"},{"id":4,"name":"Test","email":"Test@example.com"}]

docker compose down
 ✔ Container library-library-1 Removed
 ✔ Network library_default     Removed

docker compose up -d --wait
 ✔ Network library_default     Created
 ✔ Container library-library-1 Healthy

curl.exe -s http://localhost:7070/members
[{"id":1,"name":"Ada Lovelace","email":"ada@example.com"},{"id":2,"name":"Grace Hopper","email":"grace@example.com"},{"id":3,"name":"Alan Turing","email":"alan@example.com"},{"id":4,"name":"Test","email":"Test@example.com"}]
```

**Case 7.** The volume is new after `down -v`. The log of this start shows that the application seeded the database.
The log was read later with `docker compose logs library`.

```text
docker compose down -v
 ✔ Container library-library-1 Removed
 ✔ Volume library_library-data Removed
 ✔ Network library_default     Removed

docker compose up -d
 ✔ Volume library_library-data Created
 ✔ Network library_default     Created
 ✔ Container library-library-1 Started

library-1  | 2026-12-17 00:31:15.904 INFO  cl.ucn.disc.arqsist.library.App - seeding the database if empty
library-1  | 2026-12-17 00:31:15.908 DEBUG c.u.disc.arqsist.library.db.Database - Seeding books
library-1  | 2026-12-17 00:31:15.928 DEBUG c.u.disc.arqsist.library.db.Database - Seeding members
library-1  | 2026-12-17 00:31:15.940 DEBUG c.u.disc.arqsist.library.db.Database - Seeding loans
...
library-1  | 2026-12-17 00:31:15.965 DEBUG c.u.disc.arqsist.library.db.Database - Seeding reservations
```

**Case 8.** The user is not root.

```text
docker compose exec library id
uid=999(app) gid=999(app) groups=999(app)
```

**Case 9.** The stop takes 0.7 seconds. The log shows both stop lines.

```text
docker compose stop library
 ✔ Container library-library-1 Stopped                                                                                                          0.7s

docker compose logs library
...
library-1  | 2026-12-17 00:32:13.424 INFO  cl.ucn.disc.arqsist.library.App - stopping the web server
library-1  | 2026-12-17 00:32:13.424 INFO  cl.ucn.disc.arqsist.library.App - stopping the gRPC server
...
library-1  | 2026-12-17 00:32:13.431 INFO  io.javalin.Javalin - Javalin has stopped
```

**Case 10.** One comment changed in a Java file. Layer 9 of 12 is the dependency layer. It stays in the cache.

```text
docker compose build
 => CACHED [build  8/12] RUN echo 'syntax = "proto3"; message Stub {}' > src/main/proto/stub.proto
 => CACHED [build  9/12] RUN ./gradlew installDist -x test --no-daemon
 => CACHED [build 10/12] RUN rm -rf src build .gradle
 => [build 11/12] COPY src ./src
 => [build 12/12] RUN ./gradlew installDist -x test --no-daemon                                                                               11.6s
...
 ✔ Image library:stage5 Built                                                                                                                  13.5s
```

**Case 11.** The command starts only `library`. The service `member-client` is not in the list.

```text
docker compose up -d
 ✔ Container library-library-1 Started

docker compose ps -a
NAME                IMAGE        COMMAND                  SERVICE   CREATED         STATUS                    PORTS
library-library-1   sha256:...   "/__cacert_entrypoin…"   library   8 minutes ago   Up 16 seconds (healthy)   0.0.0.0:7070->7070/tcp, [::]:7070->7070/tcp, 127.0.0.1:50051->50051/tcp
```

**Case 12.** The image has a disk usage of 489 MB and a content size of 142 MB.

```text
docker image ls library:stage5
IMAGE            ID             DISK USAGE   CONTENT SIZE   EXTRA
library:stage5   f83588f49044        489MB          142MB    U

docker image inspect library:stage5 --format "{{.Size}}"
489109880
```

## Build & tests

```bash
./gradlew build
```

---
&copy; 2026 Diego Urrutia-Astorga, Arquitectura de Software, Universidad Católica del Norte.
