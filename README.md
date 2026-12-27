# ClubRank

A tournament, rating and records hub for a gaming club that plays all year.

Sites like brackethq.com run **one bracket for one event** and then forget it. ClubRank is built for a
**club with memory**: every competitive result updates ratings, stats and records, so the club always
knows who is the best at what, who beats whom, and who holds which record.
The club plays **EA FC (FIFA)**, **Counter-Strike 2** and **F1**.

---

## 1. Functionality

| # | Feature | What it does |
|---|---------|--------------|
| 1 | Players and teams | Player profiles (with an optional in-game rating for FIFA and F1). CS2 teams and F1 teams with rosters. |
| 2 | Tournaments | Knockout and round-robin for FIFA and CS2, championship (series of races) for F1. Seeding by club rating, in-game rating or random. |
| 3 | Results | The organizer enters a result, and ratings, standings, stats and records update automatically. Wrong results can be corrected. |
| 4 | Friendlies | Casual matches are saved to history but don't change ratings, stats or records. |
| 5 | Ratings (Elo) | A separate rating per game and mode. Everyone starts at 1000. |
| 6 | Stats and records | Per-game stats and records, for example most kills in a match or the club lap record per track. |
| 7 | Leaderboards | Per game and mode, sorted by rating or by any stat. |

### Games

| | FIFA | CS2 | F1 |
|---|---|---|---|
| Who competes | Players: 1v1, 2v2, 3v3, 4v4 | Teams, 5v5 | Drivers in races with many players |
| Who is rated | Each player, per mode | The team | Each driver |
| Stats | Goals, assists, shots, match rating | Kills, deaths, assists, ADR, HS %, MVPs | Grid, finish, best lap, total time, pit stops, penalties |
| Records | Most goals, biggest win | Most kills, highest ADR | Lap record per track, personal bests |

In FIFA 2v2+, players can sign up as a fixed lineup, or the app builds balanced sides from their ratings.

### Frontend

A simple website in plain HTML, CSS and JavaScript with four pages: **Leaderboards**, **Tournament**
(bracket or table), **Profile** (player or team) and **Organizer** (forms for players, tournaments and results).
There is no login. One organizer runs the club.

---

## 2. Technologies

| Part | Choice |
|------|--------|
| Language | Java 21 |
| Backend | Spring Boot (REST API) |
| Database | PostgreSQL |
| Frontend | HTML, CSS, JavaScript |
| Build and tests | Maven, JUnit 5, Mockito |
| API docs | Swagger UI |
| Deployment | Docker + docker-compose |
| CI | GitHub Actions |

---

## 3. Architecture

Three backend layers, with the frontend as a client on top. Dependencies point one way only:
**frontend → API → logic → data**.

```mermaid
flowchart TD
    U[Frontend / Swagger UI] -->|HTTP JSON| API

    subgraph API[API layer]
        C[Controllers + DTOs]
    end

    subgraph LOGIC[Business logic layer]
        S[Services]
        G[Games: Fifa, Cs2, F1]
        F[Formats: Knockout, RoundRobin, Championship]
        E[Result events + listeners]
    end

    subgraph DATA[Data layer]
        R[Repository interfaces]
        J[PostgreSQL implementations]
    end

    C --> S
    S --> G
    S --> F
    S --> E
    S --> R
    J -. implements .-> R
    J --> DB[(PostgreSQL)]
```

- **Frontend:** shows pages and sends requests. It has no rules.
- **API:** turns requests into service calls. It has no rules and no SQL.
- **Logic:** all the rules (games, formats, ratings, records).
- **Data:** stores and loads data behind interfaces, so the database can be replaced.

### Design patterns

- **Strategy:** each tournament format, seeding method and way of forming sides is its own class behind
  an interface. A new format is one new class.
- **Observer:** when a result is recorded, the rating, tournament and records parts each react on their own,
  so saving a result stays simple.

---

## 4. Diagrams

**Rules: games and strategies**

```mermaid
classDiagram
    direction TB
    class Tournament
    class Game {
        <<interface>>
        modes()
        allowedFormats()
        validate(result)
        recordTypes()
    }
    class TournamentFormat {
        <<interface>>
        createFirstRound(entries)
        nextRound(results)
        standings(results)
    }
    class SeedingStrategy {
        <<interface>>
        seed(entries)
    }
    class SideFormingStrategy {
        <<interface>>
        formSides(players, sideSize)
    }
    Tournament --> Game
    Tournament --> TournamentFormat
    Tournament --> SeedingStrategy
    Tournament --> SideFormingStrategy
    Game <|.. FifaGame
    Game <|.. Cs2Game
    Game <|.. F1Game
    TournamentFormat <|.. KnockoutFormat
    TournamentFormat <|.. RoundRobinFormat
    TournamentFormat <|.. ChampionshipFormat
    SeedingStrategy <|.. ByClubRating
    SeedingStrategy <|.. ByInGameRating
    SeedingStrategy <|.. RandomSeeding
    SideFormingStrategy <|.. FixedLineups
    SideFormingStrategy <|.. BalancedDraw
```

**Matches and results**

```mermaid
classDiagram
    direction LR
    class MatchService {
        recordResult(match, result)
        correctResult(match, result)
    }
    class ResultListener {
        <<interface>>
        onResultRecorded(match)
    }
    class Participant {
        <<interface>>
    }
    MatchService --> ResultListener : notifies
    ResultListener <|.. RatingUpdater
    ResultListener <|.. TournamentProgressor
    ResultListener <|.. RecordTracker
    Match "1" --> "*" MatchEntry
    MatchEntry --> Participant
    Participant <|.. Player
    Participant <|.. Team
    Participant <|.. Lineup
    Lineup --> "2..4" Player
```

A participant is a **Player** (FIFA 1v1, F1), a **Team** (CS2) or a **Lineup** (a FIFA 2v2+ side).
Tournaments only work with participants, so the same code runs every game.

---

## 5. Database design (Phase 1)

PostgreSQL, 16 tables. Players, teams and 2v2+ lineups share one supertype, `participant`. Tournaments,
matches and ratings point only to it, as in the Phase 1 class diagram.

### E/R diagrams

**Participants**

```mermaid
erDiagram
    participant ||--o| player : "is a"
    participant ||--o| team : "is a"
    team ||--o{ team_member : has
    player ||--o{ team_member : joins
    participant ||--o{ lineup_player : "lineup of 2-4"
    player ||--o{ lineup_player : "plays in"

    participant {
        bigint id PK
        varchar type
    }
    player {
        bigint id PK, FK
        varchar nickname UK
        int fifa_rating
        int f1_rating
    }
    team {
        bigint id PK, FK
        varchar game
        varchar name
    }
    team_member {
        bigint team_id PK, FK
        bigint player_id PK, FK
        varchar game
    }
    lineup_player {
        bigint lineup_id PK, FK
        bigint player_id PK, FK
    }
```

**Tournaments and matches**

```mermaid
erDiagram
    tournament ||--o{ tournament_entry : has
    participant ||--o{ tournament_entry : enters
    tournament |o--o{ match : contains
    track |o--o{ match : hosts
    match ||--o{ match_entry : "has sides"
    participant ||--o{ match_entry : "plays as"

    tournament {
        bigint id PK
        varchar name
        varchar game
        varchar mode
        varchar format
        varchar seeding
        varchar side_forming
        timestamptz created_at
    }
    tournament_entry {
        bigint tournament_id PK, FK
        bigint participant_id PK, FK
        int seed
    }
    match {
        bigint id PK
        bigint tournament_id FK
        varchar game
        varchar mode
        int round
        int slot
        bigint track_id FK
        timestamptz played_at
    }
    track {
        bigint id PK
        varchar name UK
    }
    match_entry {
        bigint match_id PK, FK
        bigint participant_id PK, FK
        int score
        int penalty_score
    }
```

**Ratings and records**

```mermaid
erDiagram
    match ||--o{ rating_change : causes
    participant ||--o{ rating_change : receives
    match ||--o{ club_record : "set in"
    participant ||--o{ club_record : holds
    track |o--o{ club_record : "lap record"

    rating_change {
        bigint match_id PK, FK
        bigint participant_id PK, FK
        numeric rating_before
        numeric rating_after
    }
    club_record {
        bigint id PK
        varchar game
        varchar mode
        varchar record_type
        bigint track_id FK
        bigint participant_id FK
        bigint match_id FK
        numeric value
    }
```

**Appearances and stats**

```mermaid
erDiagram
    match_entry ||--o{ appearance : fields
    player ||--o{ appearance : makes
    appearance ||--o| fifa_stats : has
    appearance ||--o| cs2_stats : has
    appearance ||--o| f1_stats : has
    team |o--o{ f1_stats : "scores for"

    appearance {
        bigint id PK
        bigint match_id FK
        bigint participant_id FK
        bigint player_id FK
    }
    fifa_stats {
        bigint appearance_id PK, FK
        int goals
        int assists
        int shots
        numeric match_rating
    }
    cs2_stats {
        bigint appearance_id PK, FK
        int kills
        int deaths
        int assists
        numeric adr
        numeric headshot_pct
        int mvps
    }
    f1_stats {
        bigint appearance_id PK, FK
        bigint team_id FK
        int grid_position
        int finish_position
        int total_time_ms
        int best_lap_ms
        int pit_stops
        int penalty_seconds
        boolean dnf
    }
```

### Database schema

| Table | Columns | Keys and constraints |
|-------|---------|----------------------|
| `participant` | id, type | PK id. Type is PLAYER, TEAM or LINEUP. |
| `player` | id, nickname, fifa_rating, f1_rating | PK id → participant. Nickname is unique. |
| `team` | id, game, name | PK id → participant. Name is unique per game. |
| `team_member` | team_id, player_id, game | PK (team_id, player_id). One team per game for a player. |
| `lineup_player` | lineup_id, player_id | PK (lineup_id, player_id). FK → participant, player. |
| `track` | id, name | PK id. Name is unique. |
| `tournament` | id, name, game, mode, format, seeding, side_forming, created_at | PK id. |
| `tournament_entry` | tournament_id, participant_id, seed | PK (tournament_id, participant_id). Seed is unique in a tournament. |
| `match` | id, tournament_id, game, mode, round, slot, track_id, played_at | PK id. FK → tournament, track. No tournament means friendly. |
| `match_entry` | match_id, participant_id, score, penalty_score | PK (match_id, participant_id). |
| `appearance` | id, match_id, participant_id, player_id | PK id. FK → match_entry, player. A player appears once per match. |
| `fifa_stats` | appearance_id, goals, assists, shots, match_rating | PK appearance_id → appearance. |
| `cs2_stats` | appearance_id, kills, deaths, assists, adr, headshot_pct, mvps | PK appearance_id → appearance. |
| `f1_stats` | appearance_id, team_id, grid_position, finish_position, total_time_ms, best_lap_ms, pit_stops, penalty_seconds, dnf | PK appearance_id → appearance. team_id → team. |
| `rating_change` | match_id, participant_id, rating_before, rating_after | PK (match_id, participant_id). |
| `club_record` | id, game, mode, record_type, track_id, participant_id, match_id, value | PK id. FK → track, participant, match. |

A participant's current rating is `rating_after` from their latest match in that game and mode.
With no matches it is **1000**.

---

## 6. Database and business logic (this phase)

This phase has the PostgreSQL database and all the rules for FIFA, CS2 and F1. There is no REST API and no
website yet: everything is done through the services.

### Running it

You need Java 21 and Docker Desktop, with Docker running. Maven does not have to be installed, because the
project brings its own (`./mvnw`, or `mvnw.cmd` on Windows).

| What | Command |
|------|---------|
| Start the database | `docker compose up -d` |
| Start the application | `./mvnw spring-boot:run` |
| Run the tests | `./mvnw test` |

The application creates the tables on an empty database and then stops by itself, because there is no web
server yet. The database uses port 5432, so no other PostgreSQL may be using it. The tests start their own
temporary database and do not touch this one.

### Packages

Everything is under `com.clubrank`. The logic uses the `data` interfaces and never `data.postgres`.

| Package | Contents |
|---------|----------|
| `model` | Records and enums without Spring: `Player`, `Team`, `Match`... |
| `data` | Repository interfaces |
| `data.postgres` | Their PostgreSQL versions. The only place with SQL |
| `logic` | `RuleBook`, which finds the right game and strategy |
| `logic.game` | `FifaGame`, `Cs2Game`, `F1Game` |
| `logic.format` | `KnockoutFormat`, `RoundRobinFormat`, `ChampionshipFormat` |
| `logic.seeding`, `logic.sides` | Seeding and side-forming strategies |
| `logic.rating`, `logic.records`, `logic.stats` | Elo, records, leaderboards and profiles |
| `logic.events` | The listeners: `RatingUpdater`, `RecordTracker`, `TournamentProgressor` |
| `logic.service` | The services for players, teams, tracks, tournaments and matches |
| `logic.errors` | `InvalidInputException`, `NotFoundException`, `ConflictException` |

### Decisions the design left open

| Question | Choice |
|----------|--------|
| Elo K factor | 32 |
| K in an F1 race | 32 / (drivers - 1) per duel, so a race moves a rating about as much as one match |
| A FIFA knockout won on penalties | Counts as a full win for Elo, streaks and head-to-head |
| CS2 round-robin points | 3 for a win, like FIFA |
| Equal round-robin points | Goal/round difference, then goals/rounds scored, then a shared rank |
| Equal F1 points | More wins, then more 2nd places, and so on |
| F1 driver who did not finish | Placed after all finishers, no position points, still counted in the Elo duels |
| F1 fastest lap point | Always given. With equal laps, to the driver who finished higher |
| Equalling a record | The first holder keeps it. Players who reach it in the same match share it |
| K/D with 0 deaths | Counts as 1 death |
| Positions gained by a driver who did not finish | Counts as 0 and cannot set a record |
| A race in which every driver retires | Has no winner, so profiles show it as a draw |
| In-game seeding of a FIFA lineup | Average of the known ratings. A side without any goes last |
| Statistics of a team profile | Those of all its players added together |
| Friendlies | A race needs a track, FIFA and CS2 have none. A 2v2+ side is made from the players listed |
