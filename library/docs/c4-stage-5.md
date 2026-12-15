# C4 diagrams: Stage 5

## A1. Level 1: System Context

Scope: the library app as one box, its people, and the external systems it uses.

**PlantUML source**

```plantuml
@startuml
!include <C4/C4_Context>

LAYOUT_TOP_DOWN()
title Level 1 (System Context): Project Library

Person(user, "Library user", "Manages books, members, loans and reservations in the browser.", $type="Person")
Person(dev, "Developer", "Runs the example member client to read members.", $type="Person")

System(library, "Project Library", "Keeps the book collection, the members, the loans and the reservations. Calculates due dates and overdue fees.", $type="Software system")

System_Ext(cdn, "Public CDNs", "jsDelivr and cdnjs. Host the Bulma and Font Awesome style and icon files.", $type="External software system")

Rel(user, library, "Manages library records in")
Rel(dev, library, "Reads members from")
Rel(library, cdn, "Loads page styles from")

SHOW_LEGEND()
@enduml
```

**Text**

The library user manages books, members, loans and reservations in the browser. The developer reads members with the example gRPC client. The app loads two style files from public CDNs. It uses no other external system.

- **`MemberClientApp`:** it is a part of the library system. It is in the same Gradle project, and it uses the same member contract. The developer is the person.
- **SQLite:** it is a part of the library system. It is an embedded file that the app opens itself. No separate server runs.

## A2. Level 2: Container

Scope: the inside of the library system. Each box is a unit that runs or holds data.

**PlantUML source**

```plantuml
@startuml
!include <C4/C4_Container>

LAYOUT_TOP_DOWN()
title Level 2 (Container): Project Library

Person(user, "Library user", "Manages books, members, loans and reservations in the browser.", $type="Person")
Person(dev, "Developer", "Runs the example member client to read members.", $type="Person")

System_Ext(cdn, "Public CDNs", "jsDelivr and cdnjs. Host the Bulma and Font Awesome style and icon files.", $type="External software system")

System_Boundary(library, "Project Library") {
    Container(ui, "Browser UI", "HTML, CSS, JavaScript, Bulma", "Shows the forms and tables for books, members, loans and reservations.")
    Container(client, "Member client", "Java 21+, gRPC, class MemberClientApp", "Command line program. Lists the members and reads members by ID.")

    Container_Boundary(jvm, "One JVM process (class App)") {
        Container(web, "Javalin server", "Java 21+, Javalin 7.2.3", "Serves the REST API for books, members, loans and reservations. Serves the static files.")
        Container(grpc, "gRPC server", "Java 21+, grpc-java 1.85.1", "Serves the member service: register, list, get and search.")
        Container(static, "Static files", "index.html and app.js, classpath folder /public", "The files of the browser UI. They are packed in the application jar.")
    }

    ContainerDb(db, "SQLite database", "SQLite, file database.db", "Stores the books, members, loans and reservations.")
}

Rel(user, ui, "Uses", "Web browser")
Rel(dev, client, "Runs", "Command line")
Rel(ui, cdn, "Loads styles from", "HTTPS")
Rel(ui, web, "Calls the REST API", "HTTP and JSON, port 7070")
Rel(web, ui, "Serves the page files to", "HTTP, port 7070")
Rel(web, static, "Reads the files from", "Classpath")
Rel(client, grpc, "Lists and reads members", "gRPC and protobuf, port 50051")
Rel(web, db, "Reads and writes data", "JDBC, SQLite file")
Rel(grpc, db, "Reads and writes members", "JDBC, SQLite file")

SHOW_LEGEND()
@enduml
```

**Text**

The browser loads the files and calls REST on port 7070. The member client calls gRPC on port 50051. Both servers share one JVM and one SQLite file.

- **Benefit:** one process and one file are simple to run. No data sync is needed.
- **Cost:** both servers fail together. Heavy REST load can slow gRPC.

| C4 container | Compose service |
|---|---|
| Browser UI | None |
| Static files | `library` |
| Javalin server | `library` |
| gRPC server | `library` |
| SQLite database | Volume `library-data` |
| Member client | `member-client` |

## A3. Level 3: Component

Scope: the inside of the Java process that holds the controllers, the gRPC adapter and the services.

**PlantUML source**

```plantuml
@startuml
!include <C4/C4_Component>

LAYOUT_TOP_DOWN()
title Level 3 (Component): One JVM process of Project Library

Container(ui, "Browser UI", "HTML, CSS, JavaScript", "Shows the forms and tables of the library.")
Container(client, "Member client", "Java 21+, gRPC", "Command line program. Lists and reads members.")

Container_Boundary(jvm, "One JVM process (class App)") {
    Component(rest, "REST controllers", "Javalin routes", "Book, loan, member and reservation controllers. Map HTTP routes to service calls.")
    Component(grpcAdapter, "Member gRPC adapter", "grpc-java, MemberGrpcService", "Maps the member gRPC operations to service calls.")

    Component(bookSvc, "Book service", "Java class", "Lists, creates, borrows and returns book copies.")
    Component(memberSvc, "Member service", "Java class", "Registers, lists, reads and searches members.")
    Component(loanSvc, "Loan service", "Java class", "Creates and returns loans. Calculates overdue fees.")
    Component(resSvc, "Reservation service", "Java class", "Creates reservations. Turns a reservation into a loan.")
    Component(policy, "Loan policy", "Java utility class", "Holds the loan period of 21 days and the fee of 1.0 per day.")

    Component(bookDao, "Book DAO", "ORMLite DAO", "Reads and writes books.")
    Component(memberDao, "Member DAO", "ORMLite DAO", "Reads and writes members.")
    Component(loanDao, "Loan DAO", "ORMLite DAO", "Reads and writes loans.")
    Component(resDao, "Reservation DAO", "ORMLite DAO", "Reads and writes reservations.")

    Component(database, "Database", "ORMLite, sqlite-jdbc", "Opens the connection source, creates the tables and seeds the data.")
}

ContainerDb(sqlite, "SQLite database", "SQLite, file database.db", "Stores the books, members, loans and reservations.")

Rel(ui, rest, "Calls the REST API", "HTTP and JSON, port 7070")
Rel(client, grpcAdapter, "Calls the member service", "gRPC and protobuf, port 50051")

Rel(rest, bookSvc, "Calls", "Java call")
Rel(rest, memberSvc, "Calls", "Java call")
Rel(rest, loanSvc, "Calls", "Java call")
Rel(rest, resSvc, "Calls", "Java call")
Rel(grpcAdapter, memberSvc, "Calls", "Java call")

Rel(loanSvc, bookSvc, "Borrows and returns copies with", "Java call")
Rel(resSvc, bookSvc, "Borrows copies with", "Java call")
Rel(loanSvc, policy, "Gets the due date and fee from", "Java call")
Rel(resSvc, policy, "Gets the due date from", "Java call")

Rel(bookSvc, bookDao, "Uses", "Java call")
Rel(memberSvc, memberDao, "Uses", "Java call")
Rel(loanSvc, loanDao, "Uses", "Java call")
Rel(loanSvc, memberDao, "Reads members with", "Java call")
Rel(resSvc, resDao, "Uses", "Java call")
Rel(resSvc, memberDao, "Reads members with", "Java call")
Rel(resSvc, loanDao, "Creates loans with", "Java call")

Rel(bookDao, database, "Gets the connection from", "ORMLite")
Rel(memberDao, database, "Gets the connection from", "ORMLite")
Rel(loanDao, database, "Gets the connection from", "ORMLite")
Rel(resDao, database, "Gets the connection from", "ORMLite")
Rel(database, sqlite, "Reads and writes", "JDBC, SQLite file")

SHOW_LEGEND()
@enduml
```

**Text**

The controllers and the gRPC adapter call the services. The services call the DAOs. The DAOs get the connection from the database component.

- **Most coupled:** the Reservation service, with six arrows: one in, five out.
- **Cross-module reads:** the Loan service and the Reservation service. Both read members with the Member DAO.
