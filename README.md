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
