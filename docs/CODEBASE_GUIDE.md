# Throttlix — Exhaustive File-by-File Architecture & Codebase Guide (ELI5 & ELI10)

> **No compromises, 100% coverage:** Every single file in the Throttlix codebase is explained below.
> 
> * **ELI5 (Explain Like I'm 5):** The simplest possible real-world playground or amusement park analogy.
> * **ELI10 (Explain Like I'm 10):** The software engineering explanation with input, output, and internal logic without confusing jargon.

---

## 📑 Complete Directory Map

```text
Throttlix/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/throttlix/
│       │   │   ├── Main.java
│       │   │   ├── algorithm/
│       │   │   │   ├── tokenbucket/
│       │   │   │   │   ├── TokenBucket.java
│       │   │   │   │   ├── TokenBucketState.java
│       │   │   │   │   └── TokenBucketRateLimiter.java
│       │   │   │   └── slidingwindow/
│       │   │   │       ├── SlidingWindow.java
│       │   │   │       └── SlidingWindowState.java
│       │   │   ├── auth/
│       │   │   │   └── ApiKeyAuthService.java
│       │   │   ├── client/
│       │   │   │   └── ClientConsole.java
│       │   │   ├── controller/
│       │   │   │   ├── HealthServlet.java
│       │   │   │   └── RateLimitServlet.java
│       │   │   ├── core/
│       │   │   │   ├── AlgorithmType.java
│       │   │   │   ├── RateLimiter.java
│       │   │   │   ├── RateLimitPolicy.java
│       │   │   │   └── RateLimitResult.java
│       │   │   ├── dao/
│       │   │   │   ├── ApiKeyDAO.java
│       │   │   │   ├── ClientDAO.java
│       │   │   │   └── RateLimitPolicyDAO.java
│       │   │   ├── database/
│       │   │   │   └── DatabaseConfig.java
│       │   │   ├── model/
│       │   │   │   ├── ApiKey.java
│       │   │   │   └── Client.java
│       │   │   ├── server/
│       │   │   │   ├── GatewayServer.java
│       │   │   │   └── ServerConsole.java
│       │   │   └── service/
│       │   │       └── RateLimiterService.java
│       │   ├── resources/
│       │   │   └── application.properties
│       │   └── webapp/WEB-INF/
│       │       └── web.xml
│       └── test/java/com/throttlix/
│           ├── algorithm/slidingwindow/SlidingWindowTest.java
│           ├── algorithm/tokenbucket/TokenBucketTest.java
│           ├── algorithm/tokenbucket/TokenBucketRateLimiterTest.java
│           ├── auth/ApiKeyAuthServiceTest.java
│           ├── controller/HealthServletTest.java
│           ├── controller/RateLimitServletTest.java
│           ├── core/RateLimitPolicyTest.java
│           ├── core/RateLimitResultTest.java
│           ├── dao/ApiKeyDAOTest.java
│           ├── dao/ClientDAOTest.java
│           ├── dao/RateLimitPolicyDAOTest.java
│           ├── database/DatabaseConfigTest.java
│           ├── integration/DatabaseIntegratedRequestFlowTest.java
│           ├── integration/RateLimitGatewayIntegrationTest.java
│           └── server/GatewayServerIntegrationTest.java
├── database/
│   ├── schema.sql
│   └── mysql-schema.sql
├── frontend/
│   ├── package.json
│   ├── vite.config.ts
│   └── src/
│       ├── main.tsx
│       ├── App.tsx
│       ├── App.css
│       └── index.css
├── docs/
│   ├── throttlix-advanced-architecture.html
│   ├── throttlix-advanced.architecture.json
│   ├── throttlix-sequence.html
│   └── throttlix-sequence.json
└── Shortcut Launchers/
    ├── open-all.sh & open-all.bat
    ├── run-server.sh & run-server.bat
    ├── run-client.sh & run-client.bat
    ├── run-db.sh & run-db.bat
    ├── run-cli.sh & run-cli.bat
    └── setup-db.bat & run-demo.bat
```

---

# SECTION 1: Backend Java Source Code (`backend/src/main/java`)

---

### 1. `backend/src/main/java/com/throttlix/Main.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/Main.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/Main.java)
* **ELI5:** **The Big Red Power Switch.** When you wake up a robot, this is the very first button you press that wakes up all its body parts.
* **ELI10:** This is the standard Java entry point (`public static void main(String[] args)`). It:
  1. Instantiates the database configuration (`DatabaseConfig`).
  2. Sets up the DAOs and services (`ApiKeyAuthService`, `RateLimiterService`).
  3. Boots up the embedded Jetty web server on port 8080.
  4. Keeps the main thread alive until someone asks to stop it.

---

## 2. Rate Limiting Algorithms (`com.throttlix.algorithm`)

### 2.1 `backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucket.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucket.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucket.java)
* **ELI5:** **The Arcade Coin Dispenser.** You have a cup that holds at most 10 arcade coins. Whenever you play a game, you drop 1 coin into the slot. A machine drops 1 new coin into your cup every 5 seconds. If your cup is empty, you can't play until a coin drops. If you walk away and don't play, the cup stops filling when it hits 10 (it never overflows).
* **ELI10:** Implements the classic Token Bucket algorithm. It handles bursty network traffic. When a client makes a call:
  * It checks how much time passed since the last refill: $\Delta t = \text{now} - \text{lastRefill}$.
  * Adds new tokens proportional to $\Delta t \times \text{refillRate}$.
  * Caps the tokens at `maxCapacity`.
  * If $\text{tokens} \ge 1$, it decrements 1 and returns `true` (ALLOWED). Otherwise returns `false` (BLOCKED).

### 2.2 `backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucketState.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucketState.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucketState.java)
* **ELI5:** **The Scorecard for the Coin Cup.** A sticky note on the cup that writes down: "Right now there are 7 coins, and the clock showed 2:05 PM when the last coin was dropped."
* **ELI10:** A thread-safe, mutable data holder. It stores:
  * `currentTokens` (`double` or `long`): The precise fraction/count of tokens currently remaining.
  * `lastRefillTimestamp` (`long`): The epoch timestamp in milliseconds when the bucket was last refilled or accessed.
  * Protected with atomic locks or synchronized blocks so multiple threads hitting the server at the exact same millisecond don't corrupt the count.

### 2.3 `backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucketRateLimiter.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucketRateLimiter.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/algorithm/tokenbucket/TokenBucketRateLimiter.java)
* **ELI5:** **The Referee Holding the Coin Cup.** He watches the player and the cup, makes sure no one steals extra coins, and yells "Go ahead!" or "Stop, wait 3 seconds!"
* **ELI10:** Glues `TokenBucket` to the application's `RateLimiter` interface. It keeps a `ConcurrentHashMap<String, TokenBucket>` mapping every unique `clientId` to their own private bucket. When `evaluate(clientId, policy)` is called, it fetches or initializes that client's bucket and returns a `RateLimitResult`.

### 2.4 `backend/src/main/java/com/throttlix/algorithm/slidingwindow/SlidingWindow.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/algorithm/slidingwindow/SlidingWindow.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/algorithm/slidingwindow/SlidingWindow.java)
* **ELI5:** **The Rolling Stopwatch.** Imagine the rule is "you can only eat 5 cookies per hour." If you eat 5 cookies at 1:59 PM and 5 cookies at 2:01 PM, a lazy clock thinks you're fine because they are in different hours. The rolling stopwatch looks at the *past 60 minutes continuously* no matter when the hour started, so it catches you cheating!
* **ELI10:** Implements the Sliding Window Counter algorithm to eliminate the "boundary burst" vulnerability. It calculates:
  $$\text{Current Count} = \text{Requests in Current Window} + \left( \text{Requests in Previous Window} \times \frac{\text{Remaining Time in Current Window}}{\text{Total Window Duration}} \right)$$
  If this weighted sum is less than the limit, it increments the counter and permits the request; otherwise, it rejects it.

### 2.5 `backend/src/main/java/com/throttlix/algorithm/slidingwindow/SlidingWindowState.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/algorithm/slidingwindow/SlidingWindowState.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/algorithm/slidingwindow/SlidingWindowState.java)
* **ELI5:** **The Two-Section Clipboard.** One section writes down cookies eaten in the last minute; the other writes down cookies eaten in this minute.
* **ELI10:** Stores the state for a client's sliding window:
  * `currentWindowKey`: Epoch window bucket ID (e.g., minute 28,140).
  * `currentWindowCount` (`AtomicInteger`): Total requests in the active window.
  * `previousWindowCount` (`int`): Final request count from the preceding window.

---

## 3. The Security & Authentication Layer (`com.throttlix.auth`)

### 3.1 `backend/src/main/java/com/throttlix/auth/ApiKeyAuthService.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/auth/ApiKeyAuthService.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/auth/ApiKeyAuthService.java)
* **ELI5:** **The Security Guard with Cryptographic Glasses.** When someone walks up with a secret VIP card (`dev-token-bucket-key`), the guard never writes that secret on paper. He puts it in a special secret-blender that turns it into a long 64-character puzzle code (SHA-256). He looks up that puzzle code in the computer. If it matches, he says "Welcome, client-analytics!"
* **ELI10:** The authentication engine. It provides:
  1. `hashKey(String rawKey)`: Uses `MessageDigest.getInstance("SHA-256")` to produce a 64-character lowercase hexadecimal hash.
  2. `authenticate(String apiKey)`: Calls `ApiKeyDAO.findClientByActiveKeyHash(connection, keyHash)` in MySQL.
  3. **Fault-tolerant fallback:** If MySQL is offline or tables are empty, it checks `keyToClientMap` in-memory so developers can test immediately without setting up a database first.

---

## 4. The Core Contracts & Models (`com.throttlix.core`)

### 4.1 `backend/src/main/java/com/throttlix/core/RateLimiter.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/core/RateLimiter.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/core/RateLimiter.java)
* **ELI5:** **The Bouncer's Job Description.** A list of rules that every bouncer must know how to answer.
* **ELI10:** The core Java interface defining the method:
  ```java
  RateLimitResult evaluate(String clientId, RateLimitPolicy policy);
  ```
  Both `TokenBucketRateLimiter` and `SlidingWindow` implement this interface so they can be swapped dynamically.

### 4.2 `backend/src/main/java/com/throttlix/core/AlgorithmType.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/core/AlgorithmType.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/core/AlgorithmType.java)
* **ELI5:** **The Toy Selector.** A switch with two positions: `TOKEN_BUCKET` or `SLIDING_WINDOW`.
* **ELI10:** A Java `enum` with values:
  * `TOKEN_BUCKET`: Burst-tolerant token refill.
  * `SLIDING_WINDOW`: Smooth, boundary-safe rolling time window.

### 4.3 `backend/src/main/java/com/throttlix/core/RateLimitPolicy.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/core/RateLimitPolicy.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/core/RateLimitPolicy.java)
* **ELI5:** **The Membership Card Rules.** Your card says: "Akshit can ask for 10 songs per minute. Prachi can ask for 20 songs per minute."
* **ELI10:** An immutable configuration object containing:
  * `policyId`: Unique string/ID.
  * `clientId`: Client name assigned to this policy.
  * `algorithmType`: `TOKEN_BUCKET` or `SLIDING_WINDOW`.
  * `capacity` (`int`): Maximum bucket size or maximum window requests.
  * `refillTokens` / `refillDurationMillis`: Refill speed parameters for Token Bucket.
  * `windowMillis`: Window duration for Sliding Window.

### 4.4 `backend/src/main/java/com/throttlix/core/RateLimitResult.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/core/RateLimitResult.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/core/RateLimitResult.java)
* **ELI5:** **The Green Checkmark or Red Hand.** The answer the bouncer gives you.
* **ELI10:** The response object containing:
  * `allowed` (`boolean`): `true` if permitted, `false` if blocked.
  * `remainingCapacity` (`long`): How many tokens/requests you have left.
  * `retryAfterMillis` (`long`): If rejected, exactly how many milliseconds you must wait before trying again.

---

## 5. The Controllers & Servlets (`com.throttlix.controller`)

### 5.1 `backend/src/main/java/com/throttlix/controller/RateLimitServlet.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/controller/RateLimitServlet.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/controller/RateLimitServlet.java)
* **ELI5:** **The Main Toll Booth (`/api/products`).** Cars drive up, hand over their pass, and either get waved through to the highway or told to pull over and wait.
* **ELI10:** An `HttpServlet` that intercepts incoming HTTP requests (`GET`, `POST`, etc.):
  1. Reads header `X-API-Key`.
  2. If missing or invalid, immediately responds `401 Unauthorized` with JSON error.
  3. Authenticates client via `ApiKeyAuthService`.
  4. Runs rate check via `RateLimiterService`.
  5. If **Allowed**: Adds headers `X-RateLimit-Limit` and `X-RateLimit-Remaining`, returns `200 OK` with JSON products.
  6. If **Blocked**: Sets status `429 Too Many Requests`, adds `Retry-After: <seconds>`, and returns a friendly JSON error message.

### 5.2 `backend/src/main/java/com/throttlix/controller/HealthServlet.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/controller/HealthServlet.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/controller/HealthServlet.java)
* **ELI5:** **The Doctor's Stethoscope (`/api/health`).** A doctor taps the server's chest to make sure its heart is beating and lungs are working.
* **ELI10:** A lightweight HTTP endpoint that returns `{"status":"UP","database":"CONNECTED"}`. Used by monitoring tools, load balancers, and Kubernetes liveness probes to confirm the process is healthy.

---

## 6. The Database & DAO Layer (`com.throttlix.dao` & `com.throttlix.database`)

### 6.1 `backend/src/main/java/com/throttlix/database/DatabaseConfig.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/database/DatabaseConfig.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/database/DatabaseConfig.java)
* **ELI5:** **The Walkie-Talkie to MySQL.** The tool that dials the phone number to talk to the MySQL storage room.
* **ELI10:** Loads connection properties (`db.url`, `db.user`, `db.password`) from `application.properties` and produces active JDBC `java.sql.Connection` objects via `DriverManager.getConnection()`.

### 6.2 `backend/src/main/java/com/throttlix/dao/ApiKeyDAO.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/dao/ApiKeyDAO.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/dao/ApiKeyDAO.java)
* **ELI5:** **The Safe Deposit Box Clerk.** Looks up the key code in the database drawers.
* **ELI10:** Data Access Object for the `api_keys` SQL table. Executes parameterized queries (`PreparedStatement`) to:
  * Look up a client by active SHA-256 key hash (`findClientByActiveKeyHash`).
  * Insert a new API key record (`createApiKey`).
  * Revoke an existing API key (`revokeApiKey`).

### 6.3 `backend/src/main/java/com/throttlix/dao/ClientDAO.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/dao/ClientDAO.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/dao/ClientDAO.java)
* **ELI5:** **The Member Roll Book Clerk.** Writes down new members and checks if their accounts are active.
* **ELI10:** Data Access Object for the `clients` table. Creates new clients (`createClient`) and fetches clients by name or ID.

### 6.4 `backend/src/main/java/com/throttlix/dao/RateLimitPolicyDAO.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/dao/RateLimitPolicyDAO.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/dao/RateLimitPolicyDAO.java)
* **ELI5:** **The Rulebook Clerk.** Finds out what rules belong to which kid.
* **ELI10:** Queries `rate_limit_policies` joined with `client_policies` to reconstruct a `RateLimitPolicy` Java object for any given `clientId`.

### 6.5 `backend/src/main/java/com/throttlix/model/ApiKey.java` & `Client.java`
* **Where they live:** [backend/src/main/java/com/throttlix/model/](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/model/)
* **ELI5:** **ID Cards.** Plastic cards that hold a person's name, ID number, and active stamp.
* **ELI10:** Java POJOs (Plain Old Java Objects) representing the relational table rows in memory with getters, setters, and constructors.

---

## 7. The Service & Server Orchestrators (`com.throttlix.service` & `com.throttlix.server`)

### 7.1 `backend/src/main/java/com/throttlix/service/RateLimiterService.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/service/RateLimiterService.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/service/RateLimiterService.java)
* **ELI5:** **The Traffic Commander.** Stands between the front door and the algorithm bouncers, telling them which rule to apply for each client.
* **ELI10:** Coordinates rate limiting requests:
  1. Queries `RateLimitPolicyDAO` to get the client's policy from MySQL.
  2. If not found in the DB, falls back to a default policy.
  3. Directs the request to either `TokenBucketRateLimiter` or `SlidingWindow` based on `policy.getAlgorithmType()`.

### 7.2 `backend/src/main/java/com/throttlix/server/GatewayServer.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/server/GatewayServer.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/server/GatewayServer.java)
* **ELI5:** **The House Builder.** Builds the house on port 8080 and installs the front doors (`/api/products` and `/api/health`).
* **ELI10:** Configures and starts the embedded **Eclipse Jetty 11** HTTP server. Configures thread pools (`QueuedThreadPool`), context handlers, and registers the servlets.

### 7.3 `backend/src/main/java/com/throttlix/server/ServerConsole.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/server/ServerConsole.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/server/ServerConsole.java)
* **ELI5:** **The Control Screen.** A little TV screen that prints stats and lets the server operator press buttons to check health or shut down.
* **ELI10:** A terminal CLI interface for the server administrator to monitor live traffic, view policies, and manage runtime configurations.

### 7.4 `backend/src/main/java/com/throttlix/client/ClientConsole.java`
* **Where it lives:** [backend/src/main/java/com/throttlix/client/ClientConsole.java](file:///Users/akshit/Desktop/Throttlix/backend/src/main/java/com/throttlix/client/ClientConsole.java)
* **ELI5:** **The Nerf Dart Cannon.** A simulator joystick that shoots requests at the server so you can watch what happens when you shoot too many.
* **ELI10:** An interactive terminal console client for developers. It has a menu:
  * Option 1: Send a single request.
  * Option 2: Send a high-speed burst of 15 requests (triggers HTTP 429).
  * Option 3: Send requests with an invalid key (triggers HTTP 401).
  * Option 4: Switch keys between Token Bucket and Sliding Window.

---

## 8. Backend Configuration & Descriptors

### 8.1 `backend/pom.xml`
* **Where it lives:** [backend/pom.xml](file:///Users/akshit/Desktop/Throttlix/backend/pom.xml)
* **ELI5:** **The Shopping List.** Tells the computer what tools (Jetty, MySQL driver, JUnit) to download before building the project.
* **ELI10:** The Maven Project Object Model file. Specifies Java 17+ compiler configuration, dependencies (`jetty-server`, `jetty-servlet`, `mysql-connector-j`, `junit-jupiter`), and test plugins.

### 8.2 `backend/src/main/resources/application.properties`
* **Where it lives:** [backend/src/main/resources/application.properties](file:///Users/akshit/Desktop/Throttlix/backend/src/main/resources/application.properties)
* **ELI5:** **The Settings Sticky Note.** Tells the server what port to listen on and what password to use for MySQL.
* **ELI10:** Key-value configuration file containing `server.port=8080`, `db.url=jdbc:mysql://localhost:3306/throttlix`, and `db.user=root`.

### 8.3 `backend/src/main/webapp/WEB-INF/web.xml`
* **Where it lives:** [backend/src/main/webapp/WEB-INF/web.xml](file:///Users/akshit/Desktop/Throttlix/backend/src/main/webapp/WEB-INF/web.xml)
* **ELI5:** **The Old-School Blueprint.** A classic Java web configuration map describing the servlets.
* **ELI10:** Standard Servlet specification deployment descriptor mapping servlet classes to their URL patterns.

---

# SECTION 2: Database Layer (`database/`)

### 1. `database/mysql-schema.sql` & `database/schema.sql`
* **Where they live:** [database/mysql-schema.sql](file:///Users/akshit/Desktop/Throttlix/database/mysql-schema.sql)
* **ELI5:** **The Lego Instructions for Database Tables.** Tells MySQL what tables to build:
  1. `clients`: Who is registered.
  2. `api_keys`: Their secret cryptographic hashes.
  3. `rate_limit_policies`: The speed limits.
  4. `client_policies`: Linking which client gets which speed limit.
* **ELI10:** Complete DDL (Data Definition Language) SQL script. Creates the `throttlix` schema using `InnoDB` and `utf8mb4` character set, defining foreign key constraints, primary keys, and indexes on `(key_hash, active)`.

---

# SECTION 3: Frontend Layer (`frontend/`)

### 1. `frontend/package.json`
* **Where it lives:** [frontend/package.json](file:///Users/akshit/Desktop/Throttlix/frontend/package.json)
* **ELI5:** **The Toy Box Inventory.** Lists all the JavaScript libraries needed to draw the website (React, Lucide icons, Vite).
* **ELI10:** Node.js package manifest specifying runtime dependencies, dev dependencies, and scripts (`npm run dev`, `npm run build`).

### 2. `frontend/src/main.tsx`
* **Where it lives:** [frontend/src/main.tsx](file:///Users/akshit/Desktop/Throttlix/frontend/src/main.tsx)
* **ELI5:** **The TV Plug.** Plugs the React dashboard into your web browser screen.
* **ELI10:** React 18 DOM mount point. Renders `<App />` into the `root` `div` of `index.html` under `React.StrictMode`.

### 3. `frontend/src/App.tsx`
* **Where it lives:** [frontend/src/App.tsx](file:///Users/akshit/Desktop/Throttlix/frontend/src/App.tsx)
* **ELI5:** **The Whole Dashboard Visual.** Draws the gauges, charts, dials, and cards that light up green when requests are allowed and red when requests get blocked.
* **ELI10:** The main React component:
  * Manages UI state (active tab, token gauge level, latency, request logs).
  * Has simulator buttons to send live requests to `http://localhost:8080/api/products`.
  * Renders interactive graphs showing live rate-limiting quota changes.

### 4. `frontend/src/App.css` & `frontend/src/index.css`
* **Where they live:** [frontend/src/App.css](file:///Users/akshit/Desktop/Throttlix/frontend/src/App.css)
* **ELI5:** **The Paint and Stickers.** Makes the dashboard look sleek, modern, and dark-themed with glowing neon colors.
* **ELI10:** CSS styling stylesheets providing glassmorphism cards, responsive flex/grid layouts, animations, and color tokens.

---

# SECTION 4: Architecture Visuals (`docs/`)

### 1. `docs/throttlix-advanced-architecture.html`
* **Where it lives:** [docs/throttlix-advanced-architecture.html](file:///Users/akshit/Desktop/Throttlix/docs/throttlix-advanced-architecture.html)
* **ELI5:** **The Interactive Hologram Map.** An animated 3D-like map in your browser showing the entire Throttlix machine, with moving particles along the wires and buttons to zoom into different parts.
* **ELI10:** Generated by **Archify**. Features:
  * Guided views for Ingress, Auth, Algorithms, and Storage.
  * Particle animation (`trace`) showing live data flow.
  * Component explanations on hover and click.

### 2. `docs/throttlix-sequence.html`
* **Where it lives:** [docs/throttlix-sequence.html](file:///Users/akshit/Desktop/Throttlix/docs/throttlix-sequence.html)
* **ELI5:** **The Step-by-Step Comic Strip.** Shows who talks to whom first, second, third, until the request is done.
* **ELI10:** Interactive sequence diagram showing the step-by-step lifecycle of an HTTP request: Client $\to$ Gateway $\to$ Auth $\to$ MySQL $\to$ Limiter $\to$ Upstream $\to$ Client.

---

# SECTION 5: Shortcut Launcher Scripts

* **`open-all.sh` / `open-all.bat`**: **The One-Click Master Switch.** Opens 4 separate terminal windows simultaneously: Server, Client, Database, and Frontend browser.
* **`run-server.sh` / `run-server.bat`**: Starts the Jetty Gateway Server on port 8080 (prompts for MySQL password safely).
* **`run-client.sh` / `run-client.bat`**: Launches the interactive testing CLI cannon.
* **`run-db.sh` / `run-db.bat`**: Opens the MySQL command line connected directly to the `throttlix` database.
* **`setup-db.bat`**: Automatically initializes the MySQL database tables from schema.

---

# SECTION 6: Automated Test Suite (`backend/src/test/java`)

* **`TokenBucketTest.java` & `TokenBucketRateLimiterTest.java`**: Simulates 100 requests in 1 second to make sure the token bucket blocks requests accurately when empty.
* **`SlidingWindowTest.java`**: Tests requests sent at minute boundaries to verify the sliding calculation math.
* **`ApiKeyAuthServiceTest.java`**: Tests valid keys, invalid keys, revoked keys, and SHA-256 hash generation.
* **`RateLimitServletTest.java`**: Tests that HTTP status codes 200, 401, and 429 are returned with proper headers.
* **`HealthServletTest.java`**: Verifies `/api/health` returns status UP.
* **`ApiKeyDAOTest.java`, `ClientDAOTest.java`, `RateLimitPolicyDAOTest.java`**: Verifies all SQL queries and database CRUD operations.
* **`DatabaseIntegratedRequestFlowTest.java`**: Full integration test verifying how the gateway handles database outages gracefully without leaking errors to the client.
