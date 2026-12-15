# C4 diagrams: Stage 5

## A1. Level 1: System Context

Scope: the library app as one box, its people, and the external systems it uses.

```plantuml
@startuml
!include <C4/C4_Context>

LAYOUT_TOP_DOWN()
title Level 1 (System Context): Project Library

Person(user, "Library user", "Manages books, members, loans and reservations in the browser.")
Person(dev, "Developer", "Runs the example member client to read members.")

System(library, "Project Library", "Keeps the book collection, the members, the loans and the reservations. Calculates due dates and overdue fees.")

System_Ext(cdn, "Public CDNs", "jsDelivr and cdnjs. Host the Bulma and Font Awesome style and icon files.")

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
