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
| Customer | `<group>/customer` | `ROLE_<group>/customer` | Browse, place order, cancel (before acceptance), track own orders |
| Restaurant | `<group>/restaurant` | `ROLE_<group>/restaurant` | Register restaurant, manage menu, open/close, accept/reject, mark ready |
| Courier | `<group>/courier` | `ROLE_<group>/courier` | See claimable orders, claim one, pick up, deliver |

`<group>` is the full path of a GitLab group we create just to hold the three role subgroups (Live Coding 2 pattern). It is separate from the code repository `largescaleit-2026/students/group-13`; fill in the path once the group exists.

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
| 8 | Track own orders | `GET /orders?mine=true`, `GET /orders/{id}` | customer | `customerId` = caller | — |
| 9 | Cancel order | `POST /orders/{id}/cancel` | customer | own order, status PLACED | CANCELLED |
| 10 | See incoming orders | `GET /restaurants/{id}/orders?status=…` | restaurant | owner | — |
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
| Illegal status transition, order already claimed, concurrent change | 409 Conflict |
| Invalid input (missing fields, quantity < 1, price ≤ 0, unknown or unavailable menu item) | 400 Bad Request |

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

For couriers, the claimable list also needs the restaurant's pickup address; it is returned alongside each order from `Restaurant` (name + address only, never `ownerId`).
Internal user ids (`customerId`, `ownerId`, `courierId`) are never exposed: they are only used for ownership checks.

**One endpoint per role.** `@JsonView` is fixed per controller method, so a view cannot vary with the caller's role. That is why every role reads orders through its own endpoint (step 8 customer, step 10 restaurant, step 14 courier). Don't merge them into one shared `GET /orders/{id}` later, or the per-role views stop working.

Views apply to the REST API only. The stored JSON (§9) is written with a plain `ObjectMapper` and keeps every field, including the internal ids.

## 8. Scalability notes (for the report and exam)

- **Stateless controllers**: no session data in the app beyond the login session; any copy can serve any request.
  (Login sessions themselves are app state: with N copies we need sticky sessions or a shared session store. To decide in the deployment phase.)
- **Writes that need synchronisation**: the only contended write is two couriers claiming the same order.
  The repository reads the order with its ETag and writes it back with an S3 conditional write (`If-Match: <etag>`), as described in §9. If someone else changed the order in between, S3 rejects the write and the loser gets 409.
  Every status transition uses the same mechanism, so double clicks and concurrent accept + cancel are safe.
- **Per-object consistency, eventual consistency across objects** (Week 4, ACID vs. BASE): one order is always updated atomically, but an order and its index markers (§9) are separate objects and can briefly disagree. We accept that and design readers to tolerate it.
- **Reads dominate**: browsing restaurants and menus is read-heavy and easy to cache; the store itself replicates objects. Orders are write-heavy but partition naturally by restaurant (`index/restaurant-active/<rid>/`).
- **Snapshotting prices** into `OrderLine` means orders never need to join back to the current menu.

## 9. Persistence: S3 object storage

Following Live Coding 3: each repository interface gets an in-memory and an S3 implementation, selected with `@ConditionalOnProperty`. The S3 repositories share one bucket and write each other's index keys, so they are **coupled**. Following LC3's design note, they read one common switch, `repositories.type: s3 | inmemory` (default `inmemory`), not one switch each. Bucket, credentials and endpoint come from environment variables (`${S3_BUCKET}`, `${S3_ACCESS_KEY}`, `${S3_SECRET_KEY}`, `${S3_ENDPOINT}`) and are never committed.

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
3. **Conditional writes** on every order update: `PutObject` with `ifMatch(etag)` from the preceding `GetObject`. Create uses `ifNoneMatch("*")`. A rejected write (HTTP 412 Precondition Failed or 409) maps to **409 Conflict** for the client.
4. **No swallowed exceptions.** Unlike the LC3 demo, a missing key returns 404 (`NoSuchKey` → not found), every other S3 error is logged, and only "bucket already exists" is ignored at startup.

**To verify early:** conditional writes (`If-Match` / `If-None-Match` on PUT) must work on the S3 service we use (MinIO play, later the course's cloud). The claim step depends on them. If they aren't supported, that becomes a documented limitation in the report.

### Known trade-offs (report material)
- Lists cost 1 + N requests. That's fine for menus and active orders (tens of items) but would not scale to "all orders ever"; we never expose such a list.
- `index/customer-orders/<h>/` grows forever per customer. At scale it would be partitioned by time (Week 4), e.g. `index/customer-orders/<h>/<yyyy-mm>/<oid>`.
- Stale markers cost an extra GET until they are cleaned up. A periodic cleanup job is possible but out of scope.

## 10. Code layout (onion architecture)

```
src/main/java/lsit/
├── Main.java
├── Config.java                      // Security + GitLab group → ROLE_ mapping (Phase 3)
├── Models/                          // core: depends on nothing
│   ├── Order.java, OrderLine.java, OrderStatus.java
│   ├── Restaurant.java, MenuItem.java, Address.java
│   └── Views.java                   // @JsonView marker interfaces: Customer, Restaurant, Courier
├── Repositories/
│   ├── IOrderRepository.java, IRestaurantRepository.java, IMenuItemRepository.java   // core interfaces
│   ├── InMemory*Repository.java     // infrastructure; default (repositories.type missing or inmemory)
│   └── S3*Repository.java           // infrastructure; repositories.type = s3 (§9)
└── Controllers/
    ├── RestaurantController.java    // steps 1–6, 10
    └── OrderController.java         // steps 7–9, 11–17
```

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
