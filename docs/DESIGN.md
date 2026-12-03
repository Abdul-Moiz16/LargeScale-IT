# Food Delivery: Process and Domain Design

Lab 1 deliverable: business process (≥ 3 roles), swim-lane flowchart, DDD business entities.
It also fixes the API surface for Lab 2 and the S3 storage layout (Live Coding 3), so the implementation can follow directly from it.

## 1. Process in one paragraph

A **Customer** browses open restaurants and their menus and places an order.
The **Restaurant** accepts or rejects it, prepares the food and marks it ready.
A **Courier** claims an accepted order, picks it up when it is ready and delivers it.
The customer can cancel only while the restaurant has not yet accepted.

## 2. Roles

No all-powerful admin: every role performs only its own steps, enforced with `@PreAuthorize`.
Roles come from GitLab subgroups (SSO), never from a table in our database.

| Role | GitLab subgroup | Spring authority | Responsibilities |
|---|---|---|---|
| Customer | `food-delivery-g13/customer` | `ROLE_food-delivery-g13/customer` | Browse, place order, cancel (before acceptance), track own orders |
| Restaurant | `food-delivery-g13/restaurant` | `ROLE_food-delivery-g13/restaurant` | Register restaurant, manage menu, open/close, accept/reject, mark ready |
| Courier | `food-delivery-g13/courier` | `ROLE_food-delivery-g13/courier` | See claimable orders, claim one, pick up, deliver |

`food-delivery-g13` is a **separate top-level GitLab group** that only holds the three role subgroups and the OAuth "Application" (Lab 3 handout). It contains no code; the code lives in `largescaleit-2026/projects/group-13-cs`. We are Owners of it, which is required because the role claim only lists groups a user owns (see below), and students can't be Owners inside the course's own group.

**Login chain (identity federation, Week 2):** our app → GitLab (OpenID Connect) → Maastricht University login (with MFA) → back to GitLab → back to our app. Our app never sees a password; it only receives GitLab's answer: the user's `sub` and the groups they own.

**Ownership, not membership:** the role mapping reads GitLab's `https://gitlab.org/claims/groups/owner` claim, which lists only the groups a user **owns**. Someone gets a role only if they are an *Owner* of that subgroup; Developer or Maintainer membership is not enough. When testing, make each teammate Owner of the role subgroup they are testing.

**Ownership** (on top of roles): users are identified by `issuer#sub`.
- A customer only sees and acts on orders where `customerId` = their id.
- A restaurant user only acts on restaurants where `ownerId` = their id, and on orders for those restaurants.
- A courier only picks up / delivers orders where `courierId` = their id.

## 3. Swim-lane flowchart

```mermaid
flowchart LR
    subgraph C[Customer]
        direction TB
        C1([Start]) --> C2[Browse open restaurants & menu]
        C2 --> C3[Place order<br/><i>Order: PLACED</i>]
        C3 --> C4{Still PLACED and<br/>wants to cancel?}
        C4 -- yes --> C5[Cancel order<br/><i>Order: CANCELLED</i>]
        C5 --> CEnd1([End])
        C9[Receive food] --> CEnd2([End])
        C8[Sees status REJECTED<br/>when tracking order] --> CEnd3([End])
    end

    subgraph R[Restaurant]
        direction TB
        R0[Register restaurant, manage menu, open/close<br/><i>Restaurant, MenuItem</i>]
        R1{Accept order?}
        R1 -- no --> R2[Reject with reason<br/><i>Order: REJECTED</i>]
        R1 -- yes --> R3[Accept order<br/><i>Order: ACCEPTED</i>]
        R3 --> R4[Prepare food]
        R4 --> R5[Mark ready<br/><i>Order: READY_FOR_PICKUP</i>]
    end

    subgraph K[Courier]
        direction TB
        K1[View claimable orders]
        K1 --> K2[Claim order<br/><i>Order.courierId := me</i>]
        K2 --> K3{Order ready?}
        K3 -- no, wait --> K3
        K3 -- yes --> K4[Pick up<br/><i>Order: PICKED_UP</i>]
        K4 --> K5[Deliver<br/><i>Order: DELIVERED</i>]
    end

    R0 -. menu visible .-> C2
    C4 -- no --> R1
    R2 --> C8
    R3 --> K1
    R5 --> K3
    K5 --> C9
```

Decision points: restaurant accepts/rejects; customer cancels or not; courier waits until the order is ready.
Claiming and preparing run in parallel, so the courier can travel to the restaurant while the food is being made.
There are no push notifications: every participant learns about a status change by reading the order (step 8 for the customer, steps 10 and 14 for restaurant and courier).

## 4. Order status lifecycle

```mermaid
stateDiagram-v2
    [*] --> PLACED: Customer places order
    PLACED --> CANCELLED: Customer cancels
    PLACED --> REJECTED: Restaurant rejects
    PLACED --> ACCEPTED: Restaurant accepts
    ACCEPTED --> READY_FOR_PICKUP: Restaurant marks ready
    READY_FOR_PICKUP --> PICKED_UP: Assigned courier picks up
    PICKED_UP --> DELIVERED: Assigned courier delivers
    CANCELLED --> [*]
    REJECTED --> [*]
    DELIVERED --> [*]
```

Courier assignment (`courierId`) is orthogonal to status: it may be set once, while the status is `ACCEPTED` or `READY_FOR_PICKUP`.
`PICKED_UP` requires a courier to be assigned and to be the caller.

Any transition not drawn above is rejected with **409 Conflict**.

## 5. Business entities (DDD)

Two aggregates own the writes; `MenuItem` is its own aggregate so menus can change without locking restaurants.
Aggregates reference each other **by id only**, never by object reference, which keeps them independently storable later.

### Order: aggregate root (entity)
| Field | Type | Notes |
|---|---|---|
| `id` | `UUID` | Generated by the repository |
| `customerId` | `String` | `issuer#sub` of the creator, set server-side, never from the request body |
| `restaurantId` | `UUID` | Reference to `Restaurant` |
| `lines` | `List<OrderLine>` | ≥ 1 line; immutable after placing |
| `deliveryAddress` | `Address` | Value object |
| `totalCents` | `long` | Computed server-side from the lines |
| `status` | `OrderStatus` | See lifecycle |
| `courierId` | `String` | `issuer#sub` of the courier, null until claimed |
| `rejectionReason` | `String` | Only when `REJECTED` |
| `placedAt`, `acceptedAt`, `readyAt`, `pickedUpAt`, `deliveredAt` | `Instant` | Set by the transition that reaches that state |

Behaviour lives in the model: `Order.place(customerId, restaurantId, lines, deliveryAddress)` builds a new order (status `PLACED`, total computed from the lines, `placedAt` set), and each transition is one method: `accept()`, `reject(reason)`, `cancel()`, `markReady()`, `claim(courierId)`, `pickUp()`, `deliver()`. Each checks the current status first and throws `ConflictException` if the move is not allowed. `claimable()` says whether a courier may still claim the order.

Invariants (enforced in the model/repository, not in controllers):
- Status changes only along the lifecycle.
- `customerId`, `restaurantId`, `lines`, `totalCents` never change after creation.
- Every ordered `MenuItem` belongs to `restaurantId` and is available at the time of ordering; the restaurant is open.
- `courierId` is set exactly once.

### OrderLine: value object
`menuItemId: UUID`, `name: String`, `unitPriceCents: long`, `quantity: int (≥ 1)`.
Name and price are **copied** from the `MenuItem` at order time, so later menu changes don't alter past orders.

### Address: value object
`street`, `houseNumber`, `postalCode`, `city`. No id; two equal addresses are the same address.

### Restaurant: aggregate root (entity)
| Field | Type | Notes |
|---|---|---|
| `id` | `UUID` | Generated |
| `ownerId` | `String` | `issuer#sub` of the restaurant user who registered it |
| `name` | `String` | |
| `address` | `Address` | Pick-up location for couriers |
| `open` | `boolean` | Orders only accepted while open |

### MenuItem: aggregate root (entity)
| Field | Type | Notes |
|---|---|---|
| `id` | `UUID` | Generated |
| `restaurantId` | `UUID` | Owning restaurant |
| `name`, `description` | `String` | |
| `priceCents` | `long` | > 0. Integer cents avoid floating-point money errors |
| `available` | `boolean` | Sold out → false |

### Enum
`OrderStatus { PLACED, ACCEPTED, REJECTED, CANCELLED, READY_FOR_PICKUP, PICKED_UP, DELIVERED }`

### Domain events (named now, implemented later if useful)
`OrderPlaced`, `OrderAccepted`, `OrderRejected`, `OrderCancelled`, `OrderReady`, `OrderClaimed`, `OrderPickedUp`, `OrderDelivered`.
Each corresponds to one transition and one endpoint below.

### Not modelled (deliberately out of scope)
Payment, ratings, delivery fees, courier location tracking, user profiles (names/emails come from GitLab).

```mermaid
classDiagram
    class Order {
        UUID id
        String customerId
        UUID restaurantId
        List~OrderLine~ lines
        Address deliveryAddress
        long totalCents
        OrderStatus status
        String courierId
        String rejectionReason
    }
    class OrderLine {
        <<value object>>
        UUID menuItemId
        String name
        long unitPriceCents
        int quantity
    }
    class Address {
        <<value object>>
        String street
        String houseNumber
        String postalCode
        String city
    }
    class Restaurant {
        UUID id
        String ownerId
        String name
        Address address
        boolean open
    }
    class MenuItem {
        UUID id
        UUID restaurantId
        String name
        String description
        long priceCents
        boolean available
    }
    Order "1" *-- "1..*" OrderLine
    Order *-- Address : deliveryAddress
    Restaurant *-- Address
    Order ..> Restaurant : restaurantId
    OrderLine ..> MenuItem : menuItemId
    MenuItem ..> Restaurant : restaurantId
```

## 6. Process steps → API endpoints

One endpoint per process step, not generic CRUD. Ownership checks happen in addition to the role check.

| # | Process step | Endpoint | Role | Ownership / precondition | Result status |
|---|---|---|---|---|---|
| 1 | Register restaurant | `POST /restaurants` | restaurant | caller becomes `ownerId` | — |
| 2 | Open / close restaurant | `POST /restaurants/{id}/open` · `/close` | restaurant | owner | — |
| 3 | Add menu item | `POST /restaurants/{id}/menu` | restaurant | owner | — |
| 4 | Change price / availability | `PUT /restaurants/{id}/menu/{itemId}` | restaurant | owner | — |
| 5 | Browse open restaurants | `GET /restaurants?open=true` | customer | — | — |
| 6 | View menu | `GET /restaurants/{id}/menu` | customer | only available items | — |
| 7 | Place order | `POST /orders` | customer | restaurant open, items available & belong to it | PLACED |
| 8 | Track own orders | `GET /orders/mine`, `GET /orders/{id}` | customer | `customerId` = caller | — |
| 9 | Cancel order | `POST /orders/{id}/cancel` | customer | own order, status PLACED | CANCELLED |
| 10 | See incoming orders | `GET /restaurants/{id}/orders` (active only: PLACED, ACCEPTED, READY_FOR_PICKUP) | restaurant | owner | — |
| 11 | Accept order | `POST /orders/{id}/accept` | restaurant | owner, status PLACED | ACCEPTED |
| 12 | Reject order | `POST /orders/{id}/reject` (body: reason) | restaurant | owner, status PLACED | REJECTED |
| 13 | Mark ready | `POST /orders/{id}/ready` | restaurant | owner, status ACCEPTED | READY_FOR_PICKUP |
| 14 | See claimable orders | `GET /orders/claimable` | courier | ACCEPTED/READY and no courier | — |
| 15 | Claim order | `POST /orders/{id}/claim` | courier | no courier yet | (courierId set) |
| 16 | Pick up | `POST /orders/{id}/pickup` | courier | assigned courier, status READY_FOR_PICKUP | PICKED_UP |
| 17 | Deliver | `POST /orders/{id}/deliver` | courier | assigned courier, status PICKED_UP | DELIVERED |

Error mapping:

| Situation | Response |
|---|---|
| Not logged in | Redirect to GitLab login |
| Logged in, wrong role | 403 Forbidden |
| Right role, but not the owner / assigned courier | **404 Not Found**: the same answer as "does not exist", so ids of other people's orders and restaurants can't be probed |
| Entity does not exist | 404 Not Found (never a generic 500) |
| Illegal status transition, order already claimed, concurrent change, ordering from a closed restaurant | 409 Conflict |
| Invalid input (missing fields, quantity < 1, price ≤ 0, missing reject reason, unknown or unavailable menu item) | 400 Bad Request |

All errors our code raises come back as `{"error": "..."}` (`ApiExceptionHandler`). **Known gap:** a body that isn't valid JSON, or a value of the wrong type (e.g. a malformed UUID), is rejected by Spring *before* our code runs, so it gets Spring's default 400 body (`timestamp`, `status`, `error`, `path`). One extra handler for `HttpMessageNotReadableException` would make it consistent.

**How the checks are enforced (Lab 3):**

| Layer | Where | Question | Failure |
|---|---|---|---|
| URL rule | `Config.java`: `/restaurants/**` and `/orders/**` need login; `/` and Swagger UI stay open | logged in at all? | redirect to GitLab login |
| Role | `@Roles.Customer` / `@Roles.Restaurant` / `@Roles.Courier` on each endpoint (`Roles.java`, each wraps a `@PreAuthorize("hasRole('food-delivery-g13/...')")`) | right role for this step? | 403 |
| Ownership | helpers in the controllers: `ownRestaurant`, `ownOrder`, `restaurantOrder`, `courierOrder`, comparing with `CurrentUser.id()` | is it *yours*? | 404 |

`GET /restaurants/{id}` has no role annotation: any logged-in user may read a restaurant's name and address (couriers need the pickup address).
The user id is `issuer#sub` (e.g. `https://gitlab.maastrichtuniversity.nl#12345`), built in `Config.gitlabUserService`. `ownerId` is set from it when a restaurant is registered, `customerId` when an order is placed, `courierId` when an order is claimed; never from the request body.

Menu items live under their restaurant in the URL (`/restaurants/{id}/menu/{itemId}`), which mirrors their storage prefix (§9) and makes the owner check a single lookup of `{id}`.

## 7. Data minimisation (`@JsonView`)

Each role sees only what its steps need.

| Field of `Order` | Customer view | Restaurant view | Courier view |
|---|:-:|:-:|:-:|
| `id`, `status`, `restaurantId` | ✓ | ✓ | ✓ |
| `lines`, `totalCents` | ✓ | ✓ | — |
| `deliveryAddress` | ✓ | — | ✓ |
| `customerId` | — | — | — |
| `courierId` | — | — | — (implicit: it's the caller) |
| `rejectionReason` | ✓ | ✓ | — |
| timestamps | ✓ | ✓ | `readyAt` only |

For couriers, the claimable list also needs the restaurant's pickup address. **Current implementation:** the list returns the orders only, and the courier looks up the pickup address with `GET /restaurants/{restaurantId}` (name + address, never `ownerId`). That costs one extra request per order; returning name + address alongside each order is a possible improvement.
Internal user ids (`customerId`, `ownerId`, `courierId`) are never exposed: they are only used for ownership checks.

**One endpoint per role.** `@JsonView` is fixed per controller method, so a view cannot vary with the caller's role. That is why every role reads orders through its own endpoint (step 8 customer, step 10 restaurant, step 14 courier). Don't merge them into one shared `GET /orders/{id}` later, or the per-role views stop working.

Views apply to the REST API only. The stored JSON (§9) is written with a plain `ObjectMapper` and keeps every field, including the internal ids.

**Implementation** (`Models/Views.java`): four marker interfaces, `Everyone`, and `Customer`, `RestaurantOwner`, `Courier`, which each extend `Everyone`. A field marked `Everyone` is visible in every role's view; a field with no `@JsonView` at all (the internal ids) is never sent. Every controller method that returns a model must carry a `@JsonView`, because a method without one sends **all** fields.

## 8. Scalability notes (for the report and exam)

- **Stateless controllers**: no session data in the app beyond the login session; any copy can serve any request.
  (Login sessions themselves are app state: with N copies we need sticky sessions or a shared session store. To decide in the deployment phase.)
- **Writes that need synchronisation**: the only contended write is two couriers claiming the same order.
  Every change to an order goes through one repository method, `update(id, change)`: the controller passes the change (e.g. `o -> o.claim(courierId)`) instead of modifying the order itself, and the repository applies it atomically.
  In memory this is `ConcurrentHashMap.computeIfPresent`, which runs the change while holding that one order. In S3 the repository reads the order with its ETag, applies the change and writes it back with `If-Match: <etag>` (§9). Either way the second courier's `claim()` sees a courier is already set, throws `ConflictException`, and gets 409.
  Every status transition uses the same mechanism, so double clicks and concurrent accept + cancel are safe. Because the contract is the same for both stores, the controller does not change when we move to S3.
- **Per-object consistency, eventual consistency across objects** (Week 4, ACID vs. BASE): one order is always updated atomically, but an order and its index markers (§9) are separate objects and can briefly disagree. We accept that and design readers to tolerate it.
- **Reads dominate**: browsing restaurants and menus is read-heavy and easy to cache; the store itself replicates objects. Orders are write-heavy but partition naturally by restaurant (`index/restaurant-active/<rid>/`).
- **Snapshotting prices** into `OrderLine` means orders never need to join back to the current menu.

## 9. Persistence: S3 object storage

Following Live Coding 3: each repository interface gets an in-memory and an S3 implementation, selected with `@ConditionalOnProperty`. The S3 repositories share one bucket and write each other's index keys, so they are **coupled**. Following LC3's design note, they read one common switch, `repositories.type: s3 | inmemory` (default `s3` since Lab 4, set with `REPOSITORIES_TYPE`), not one switch each. Bucket, credentials and endpoint come from environment variables (`${S3_BUCKET}`, `${S3_ACCESS_KEY}`, `${S3_SECRET_KEY}`, `${S3_ENDPOINT}`) and are never committed.

### Serialization
- One JSON object per aggregate instance (Jackson `ObjectMapper`). Value objects (`OrderLine`, `Address`) are embedded, never stored separately.
- Money as `long` cents, timestamps as ISO-8601 strings, enums by name.
- The stored JSON keeps every field. `@JsonView` only filters the REST output (§7).

### Key layout
Everything is under a configurable root prefix (e.g. `food/`), so the bucket can be shared.

| Key | Content | Written by | Serves |
|---|---|---|---|
| `restaurants/<rid>` | Restaurant JSON | step 1, 2 | owner checks, pickup address |
| `menu-items/<rid>/<itemId>` | MenuItem JSON | step 3, 4 | step 6: list prefix `menu-items/<rid>/` |
| `orders/<oid>` | Order JSON (**source of truth**) | steps 7, 9, 11–13, 15–17 | everything about one order |
| `index/open-restaurants/<rid>` | empty marker | open/close (step 2) | step 5 |
| `index/customer-orders/<h>/<oid>` | empty marker | place order (step 7) | step 8 "mine" |
| `index/restaurant-active/<rid>/<oid>` | empty marker | added on place, removed on cancel / reject / pickup | step 10 |
| `index/claimable/<oid>` | empty marker | added on accept, removed on claim | step 14 |

`<h>` = SHA-256 hex of the user's `issuer#sub`. The raw id contains `https://…#`, which is unsafe in a key and would expose the identity in the key name.

**Why index markers?** S3 can't search by field: it can only list keys under a prefix. Without indexes, "my orders" or "claimable orders" means listing every order and GETting each one, which grows with the whole system's history. With a marker per query, each listing touches only the orders that are relevant. Lists then GET the orders they show (list + N GETs). Active-order and claimable sets stay small, because markers are removed as soon as an order leaves that state.

### Write rules (tolerating eventual consistency)
1. **The order object is the truth; markers are hints.** A reader always GETs the order and re-checks status and ownership before showing or acting on it.
2. **Add markers *before* writing the order, remove them *after*.** The index is then always a superset of the truth: a crash can leave a stale marker, which readers skip (and may delete), but never an order missing from its list.
3. **Conditional writes** on every order update, inside `update(id, change)`: `GetObject` (order + ETag), apply `change`, `PutObject` with `ifMatch(etag)`. Create uses `ifNoneMatch("*")`. If the write is rejected (HTTP 412 Precondition Failed, or 409), someone else changed the order in between: re-read it and apply `change` again. If the change is no longer allowed (e.g. already claimed), the `Order` method throws `ConflictException` → **409 Conflict** for the client. Retry a small, fixed number of times before giving up with 409.
4. **No swallowed exceptions.** Unlike the LC3 demo, a missing key returns 404 (`NoSuchKey` → not found), every other S3 error is logged, and only "bucket already exists" is ignored at startup.

**Verified on 2026-12-02:** conditional writes work on MinIO play. Through our own `S3Store`: a second `If-None-Match: *` write on an existing key is refused, `If-Match` with the current ETag is accepted, and `If-Match` with an old ETag is refused. The claim step can rely on them. To check again on the course's cloud once we deploy there.

### Known trade-offs (report material)
- Lists cost 1 + N requests. That's fine for menus and active orders (tens of items) but would not scale to "all orders ever"; we never expose such a list.
- `index/customer-orders/<h>/` grows forever per customer. At scale it would be partitioned by time (Week 4), e.g. `index/customer-orders/<h>/<yyyy-mm>/<oid>`.
- Stale markers cost an extra GET until they are cleaned up. A periodic cleanup job is possible but out of scope.

## 10. Code layout (onion architecture)

```
src/main/java/lsit/
├── Main.java
├── Config.java                      // Lab 3: security filter chain + GitLab group → ROLE_ mapping
├── Roles.java                       // Lab 3: @Roles.Customer / Restaurant / Courier (wrap @PreAuthorize)
├── S3Config.java                    // Lab 4: one shared S3 client
├── Models/                          // core: depends on nothing (except Exceptions)
│   ├── Order.java, OrderLine.java, OrderStatus.java
│   ├── Restaurant.java, MenuItem.java, Address.java
│   └── Views.java                   // @JsonView: Everyone, Customer, RestaurantOwner, Courier
├── Exceptions/                      // core: NotFoundException (404), ConflictException (409)
├── Repositories/
│   ├── IRestaurantRepo.java, IMenuItemRepo.java, IOrderRepo.java   // core interfaces
│   ├── InMemory*Repo.java           // infrastructure; default (repositories.type missing or inmemory)
│   ├── S3Store.java                 // Lab 4: shared S3 helper (JSON + ETag, prefixes, markers)
│   └── S3*Repo.java                 // infrastructure; repositories.type = s3 (§9)
└── Controllers/
    ├── RestaurantController.java    // steps 1–6 (restaurants + menu)
    ├── OrderController.java         // steps 7–17 (incl. step 10, which needs the order repo)
    ├── ApiExceptionHandler.java     // exceptions → 400 / 404 / 409 with {"error": "..."}
    ├── CurrentUser.java             // Lab 3: interface: the logged-in user's issuer#sub
    └── GitLabCurrentUser.java       // Lab 3: reads it from Spring Security (tests pass a lambda instead)

src/test/java/lsit/                  // mirrors main: Controllers/, Models/, Repositories/
```

See [ROADMAP.md](ROADMAP.md) for every file, its purpose and its status.

## 11. Decision log

| Date | Decision | Why |
|---|---|---|
| 2026-11-22 | Three roles: Customer, Restaurant, Courier; no admin | Course requirement; each role maps to one GitLab subgroup |
| 2026-11-22 | Courier assignment is a field on `Order`, not a separate `Delivery` entity | One aggregate guards all transitions consistently; simpler repository; can be split later |
| 2026-11-22 | `MenuItem` is its own aggregate | Menu edits don't contend with restaurant open/close; orders reference by id |
| 2026-11-22 | Prices as integer cents, copied into `OrderLine` | No floating-point errors; history unaffected by menu changes |
| 2026-11-22 | Users identified by `issuer#sub` only; no user table | Emails change; roles come from GitLab |
| 2026-11-22 | Cancel allowed only in `PLACED` | Once the restaurant accepted, food is being made |
| 2026-11-22 | Payment, ratings, fees out of scope | Keep the process at "moderate complexity" |
| 2026-11-22 | Not the owner → 404, not 403 | Doesn't reveal that someone else's order or restaurant exists |
| 2026-11-22 | Menu items addressed as `/restaurants/{id}/menu/{itemId}` | URL mirrors the storage prefix; owner check is one restaurant lookup |
| 2026-11-22 | Persistence in S3, one JSON object per aggregate | Course approach (LC3); stateless app, any number of copies share the bucket |
| 2026-11-22 | Empty index-marker objects for each list query | S3 can only list by prefix; avoids scanning all orders |
| 2026-11-22 | Markers added before / removed after the order write | Stale markers are harmless (readers re-check); missing ones would hide orders |
| 2026-11-22 | Conditional writes (`If-Match`) for every order update | Prevents double claims and lost updates without locks or a database |
| 2026-11-22 | One `repositories.type` switch for all repositories | S3 repositories share a bucket and indexes; per-repo switches could mix storage types inconsistently |
| 2026-11-29 | Lifecycle rules as methods on `Order`, plus an `Order.place(...)` factory | Rules live in one place and are testable without Spring; controllers stay thin |
| 2026-11-29 | `claimable()` instead of `isClaimable()` | Jackson treats `is…`/`get…` methods as fields and would send them as JSON |
| 2026-11-29 | `IOrderRepo.update(id, change)` instead of a `version` field | One contract for both stores: in memory `computeIfPresent` makes it atomic, in S3 the ETag + `If-Match` does. Controllers never see the concurrency mechanism, so they don't change in Lab 4 |
| 2026-11-29 | `ConcurrentHashMap` in the in-memory repos | Tomcat serves requests on several threads at once; a plain `HashMap` can break under concurrent writes |
| 2026-11-29 | Ids and `restaurantId` always taken from the URL, never from the request body | A client can't choose ids or move a menu item into another restaurant |
| 2026-11-29 | New menu items start available; the menu (step 6) shows only available items | Marking an item sold out hides it from customers without deleting it |
| 2026-11-29 | Menu endpoints live in `RestaurantController` | The menu belongs to a restaurant (`/restaurants/{id}/menu`); one controller for the restaurant side |
| 2026-11-29 | One `ApiExceptionHandler` (`@RestControllerAdvice`) with `{"error": "..."}` bodies | Same error format everywhere; controllers just throw `NotFoundException` / `ConflictException` |
| 2026-11-29 | Every endpoint that returns a model has a `@JsonView` | A method without one sends all fields, including internal ids like `ownerId` |
| 2026-11-29 | Controller unit tests call the controller directly with in-memory repos, no Spring | Fast and simple; possible because controllers get their repos through the constructor |
| 2026-11-29 | `<java.version>25</java.version>` in `pom.xml` instead of `maven.compiler.source/target` | **Problem hit:** the Spring Boot parent defaults to `maven.compiler.release=17`, which overrides source/target, so the code was silently compiled as Java 17. A test using `Thread.ofVirtual()` (Java 21+) exposed it |
| 2026-11-30 | `GET /orders/mine` instead of `GET /orders?mine=true` | A customer only ever sees their own orders, so a parameter adds nothing; "mine" comes from the login, never from the request |
| 2026-11-30 | Step 10 returns active orders only, no `?status=` filter | The restaurant's work list is exactly PLACED / ACCEPTED / READY_FOR_PICKUP; finished orders don't belong there |
| 2026-11-30 | Ordering from a closed restaurant → 409, unknown/unavailable menu item → 400 | Closed is a valid request at the wrong time (state conflict); a bad item id is a bad request |
| 2026-11-30 | Prices and names in `OrderLine` always copied from the menu, never from the request | A client can't choose its own price; tested in `OrderControllerTest.priceComesFromMenuNotFromClient` |
| 2026-11-30 | Reject body is a small record `RejectRequest(String reason)` | Rejecting needs one field; reusing `Order` as the body would suggest other fields can be sent |
| 2026-11-30 | Claimable list without pickup address (courier calls `GET /restaurants/{id}`) | Simpler for now; costs one extra request per order. Trade-off recorded in §7 |
| 2026-11-30 | Placeholder user `DEV_USER` until Lab 3 | Lets the whole process run and be tested before login exists; one constant to replace (removed in Lab 3) |
| 2026-11-30 | Code repo moved from `students/group-13` to `largescaleit-2026/projects/group-13-cs` | Lab 1 says team projects belong under `projects/`; name avoids a clash with another team's "Group 13" |
| 2026-11-30 | Role groups in a separate top-level GitLab group `food-delivery-g13` | Lab 3 handout; we must be Owners for the role claim, which we can't be inside the course group; keeps identity separate from code and role names short |
| 2026-12-01 | One GitLab Application with redirect `http://localhost:8080/...`, shared by the team | `localhost` is each developer's own machine, so one registration works for everyone; the deployed app will need its own redirect URI |
| 2026-12-01 | Client id and secret only in a gitignored `.env`, loaded with `spring.config.import: optional:file:.env[.properties]`; `.env.example` lists the names | Secrets never in Git (other teams can read our repo); `optional:` lets CI/cloud use real environment variables instead |
| 2026-12-01 | `scope: openid+profile+email` exactly as in Live Coding 2 | Our understanding: written this way Spring doesn't take the standard OIDC route and calls our `userService` hook, which maps groups to roles; GitLab still reads the three scopes. To confirm with the instructor |
| 2026-12-01 | Roles from GitLab's `groups/owner` claim, mapped to `ROLE_<group path>` in `Config.gitlabUserService` | No role table in our app: who has which role is managed where people are managed (GitLab) |
| 2026-12-01 | Own annotations `@Roles.Customer` / `Restaurant` / `Courier` wrapping `@PreAuthorize` | The group path is written once (`Roles.java`); controllers read like the business rule; renaming the group touches one file |
| 2026-12-01 | Two layers: URL rule (login) + method rule (role), plus ownership checks in the controllers | Defense in depth (LC2): a forgotten URL rule is still covered by the method rule; roles alone can't tell *whose* order it is |
| 2026-12-01 | `CurrentUser` interface + `GitLabCurrentUser` component | Controllers don't depend on Spring Security directly; unit tests pass `() -> "user-1"` instead of logging in |
| 2026-12-01 | CSRF protection disabled | Demo shortcut from LC2 so Swagger POSTs work without tokens; with browser session cookies a real system should keep it on. Out of scope per course (no production hardening) |
| 2026-12-01 | Login session kept in the app (Spring's default HTTP session) | Simplest for now; means N app copies need sticky sessions or a shared session store (see §8). To decide when deploying |
| 2026-12-02 | One shared `S3Client` (`S3Config`) and one helper `S3Store` for all S3 repos | LC3 builds a client per repo; one client reuses connections, and the JSON, ETag and marker code is written once |
| 2026-12-02 | `repositories.type` defaults to `s3`; `inmemory` stays available | Lab 4 asks for the persistent repo as primary; in-memory is still handy for a quick local run without a bucket |
| 2026-12-02 | `IRestaurantRepo.getOpen()` added | Filtering `getAll()` in the controller would read every restaurant from S3 and leave the open markers unused |
| 2026-12-02 | Restaurant open/close and menu updates are plain writes, not conditional | Only the owner changes them, so races are very unlikely; the worst case is an open restaurant missing from the list until it is toggled again. Orders, where couriers really race, use `If-Match` |
| 2026-12-02 | `update` retries 5 times on a rejected write, then 409 | One retry already settles a race between couriers (the loser re-reads and sees the claim); the limit stops a hot order from looping forever |
| 2026-12-02 | Readers skip stale markers but never delete them | A marker may belong to a write that is still running; deleting it could hide a new order |
| 2026-12-02 | Jackson 3 mapper in `S3Store` with ISO dates and unknown fields ignored | Spring Boot 4 ships Jackson 3; readable dates in the bucket; JSON written by an older app version still loads |
| 2026-12-02 | Roles need **direct** Owner membership of each role subgroup | **Problem hit:** a teammate who was Owner of `food-delivery-g13` only through inheritance got 403 everywhere. GitLab's `groups/owner` claim lists only groups with direct ownership, so being Owner of the parent group gives no subgroup role. Kept as is: an admin of the parent group should not automatically act as every role. Evidence: `docs/evidence/lab3-403.png` |
| 2026-12-02 | Second redirect URI `http://localhost:8081/login/oauth2/code/gitlab` on the GitLab Application | Needed to log into a second app copy for the two-copies test (GitLab refuses unknown redirect URIs). Editing the URIs keeps the client id and secret. The deployed app will need its own URI |
| 2026-12-02 | S3 tests run against `FakeS3Client`, not a real bucket | Tests stay fast and need no secrets or network, so CI can run them; the fake follows S3's 412 rule. Real S3 behaviour is checked by hand (restart and two-copies tests) |
| 2026-12-02 | Deploy to a VM on FSE CSlab, with a GitLab Runner and Podman on it | The course's Lab 5 setup; a university VM costs nothing and the course shows the steps. Details in §12 |
| 2026-12-02 | No container volume for the app | All state is in S3, so a container can be stopped and replaced at any time ("cattle, not pets", Week 5); losing the VM loses nothing (code in Git, data in S3) |
| 2026-12-03 | Maven wrapper (`mvnw`) pinning Maven 3.10.0 | Laptops, the image build and the CI runner all build with the same Maven; the build images only need Java, not Maven |
| 2026-12-03 | Multi-stage Dockerfile on `eclipse-temurin:25-jdk` → `25-jre` (Ubuntu based), running as a non-root user | Final image holds only the JRE and the jar (no JDK, Maven or source code), which means less to attack. About 410 MB, of which our own classes are 94 kB. Alpine or a `jlink` runtime would be smaller but add risk or complexity; a layered jar (only our 94 kB changes per deploy) is the most useful next step if push or pull time matters |
| 2026-12-03 | Tests skipped inside the image build (`-DskipTests`) | The CI test stage runs them once before the image is built; running them twice slows every pipeline and would need test settings inside the image build |
| 2026-12-03 | GitLab Runner on the VM with the **shell** executor, as its own unprivileged user `gitlab-runner` | Our jobs build and run containers; the docker executor would mean containers inside containers. Jobs run whatever is in the repo, so never as root or as a personal user |
| 2026-12-03 | Image built on the VM and never pushed to a registry | The university GitLab registry is not reachable from the lab network. Fine for one VM; several servers would need a registry |
| 2026-12-03 | Test job runs `./mvnw verify` in a throwaway `eclipse-temurin:25-jdk` container, with `~/.m2` mounted | The VM has no Java and we did not want to install one only for tests; the mounted folder keeps downloaded libraries between pipelines |
| 2026-12-03 | Pipeline order test → build → deploy; deploy only on `main` | A failing test stops the pipeline before an image exists. Branches are checked but cannot replace the running app |
| 2026-12-03 | CI/CD variables masked and protected | Masked: never visible in job logs. Protected: only `main` gets them, so a branch cannot read the GitLab secret or the S3 keys |
| 2026-12-03 | Deploy job ends with `curl --fail http://localhost/` | Printing the logs alone leaves the job green when the app crashed at startup (a pitfall named in Live Coding 4) |
| 2026-12-03 | Port 80 via `/etc/sysctl.d/`, reboot survival via linger + `podman-restart.service` | The lab firewall only opens 22, 80 and 443; settings made only in the running kernel are lost on reboot. Tested with `sudo reboot` |
| 2026-12-03 | VM setup as an idempotent script instead of more cloud-init `runcmd` | The `runcmd` belongs to the lab admins ("do not touch"), and the runner token must not be stored in a file. A script that checks before each step can be rerun safely and was proven on the live VM |

## 12. Deployment (Lab 5)

Built on 2026-12-03, following Live Coding 4. The app runs at http://145.98.112.167/ (reachable from eduroam / UMnet or the CSlab VPN).

```
git push to GitLab
   │
   ▼
GitLab pipeline (.gitlab-ci.yml), run by our own GitLab Runner on the VM (shell executor, user gitlab-runner)
   test: ./mvnw verify in a throwaway JDK container
     → build: podman build → image localhost/food-delivery:latest (stays on the VM)
       → deploy (main only): podman compose down / up -d → curl --fail http://localhost/
                                   │
                                   ▼
             FSE CSlab VM i6375558-food (Debian 13, 2 CPU / 2 GB / 20 GB)
             container "app": port 80 on the VM → 8080 in the container, restart: always
                     │                                  │
                     ▼                                  ▼
             GitLab login (OIDC)                  S3 bucket (all data)
```

- **Why a container inside a VM** (Week 5): the VM isolates us from other students' machines; the container makes the app reproducible and quick to replace. Containers are best for trusted code of one security domain, VMs for strict separation, and the two are normally combined.
- **The runner is the deployment mechanism.** It runs on the target VM itself, so "deploy" means: build the image on this machine and restart the container. In production one would build once on a CI machine, push to a registry and let any number of servers pull. Here the university registry is not reachable from the lab network, so the image never leaves the VM. That is fine for one server, but it does not scale to several.
- **Configuration and secrets**: the image contains no secrets (`.dockerignore` keeps `.env` out). `compose.yml` passes `${GITLAB_CLIENT_ID}`, `${S3_SECRET_KEY}`, ... into the container; the values are GitLab CI/CD variables, masked (hidden in job logs) and protected (only pipelines on the protected `main` receive them). So a pushed feature branch is tested and built but cannot read the secrets or replace the running app.
- **Port 80**: the lab firewall only opens 22, 80 and 443. The container runs rootless (as `gitlab-runner`, not root), and rootless processes may not use ports below 1024, so `net.ipv4.ip_unprivileged_port_start=80` is set in `/etc/sysctl.d/`. A plain `sysctl -w` would be lost on reboot (that happened in the live coding).
- **Login on the VM**: GitLab only redirects to registered addresses, so the application has a third redirect URI, `http://145.98.112.167/login/oauth2/code/gitlab`. A new VM with a new IP needs a new URI. This is a security feature of OIDC, not a bug.
- **Surviving a reboot**: `restart: always` alone is not enough. `loginctl enable-linger gitlab-runner` starts the runner user's services at boot without a login, and `podman-restart.service` (enabled for that user) starts containers that have a restart policy. Tested with `sudo reboot`: the app answered again without a pipeline run.
- **Health check**: the live coding's deploy job only printed the logs, so it stayed green when the app crashed. Ours ends with `curl --fail http://localhost/`, so a dead app turns the pipeline red.
- **Downtime**: `compose down` then `up` means a short interruption (about 20 s) on every deploy. With several copies behind a load balancer one would update them one by one (rolling update).
- **No HTTPS**: login cookie and traffic travel as plain HTTP. In production a reverse proxy with a certificate on 443 would sit in front (and Spring would need `server.forward-headers-strategy`). Left out to keep the demo small, as in the live coding.
- **Limits**: 2 GB RAM is enough for the tests, the image build and the running app one after the other. The pipeline never runs two heavy steps at the same time because there is one runner.
- **Sessions** (§8): with one app copy the default login session is fine. Several copies would need sticky sessions or a shared session store.
- **Infrastructure as code**: `infra/cloudinit.yaml` describes the VM's starting state, `infra/setup-vm.sh` everything installed afterwards. Every step of the script checks first and skips what is already done; a second run on the live VM installed and changed nothing (`docs/evidence/setup-idempotent.png`). So a broken VM can be thrown away and rebuilt ("cattle, not pets"). The one manual part is creating the VM in XOA: the university's API exists but is locked down.
