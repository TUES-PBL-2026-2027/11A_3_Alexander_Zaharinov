-- ClubRank schema: the 16 tables from the Phase 1 design.
-- Flyway runs this file once, when the application starts on an empty database.

-- ---------- Participants ----------

-- Supertype of players, teams and lineups. Tournaments, matches and ratings point only here.
CREATE TABLE participant (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type VARCHAR(10) NOT NULL CHECK (type IN ('PLAYER', 'TEAM', 'LINEUP'))
);

CREATE TABLE player (
    id          BIGINT PRIMARY KEY REFERENCES participant (id),
    nickname    VARCHAR(50) NOT NULL UNIQUE,
    fifa_rating INT CHECK (fifa_rating >= 0),
    f1_rating   INT CHECK (f1_rating >= 0)
);

CREATE TABLE team (
    id   BIGINT PRIMARY KEY REFERENCES participant (id),
    game VARCHAR(10) NOT NULL CHECK (game IN ('CS2', 'F1')),
    name VARCHAR(50) NOT NULL,
    UNIQUE (game, name),
    UNIQUE (id, game) -- target of the foreign key in team_member
);

CREATE TABLE team_member (
    team_id   BIGINT      NOT NULL,
    player_id BIGINT      NOT NULL REFERENCES player (id),
    game      VARCHAR(10) NOT NULL,
    PRIMARY KEY (team_id, player_id),
    UNIQUE (player_id, game),                                 -- one team per game for a player
    FOREIGN KEY (team_id, game) REFERENCES team (id, game)    -- game always matches the team's game
);

CREATE TABLE lineup_player (
    lineup_id BIGINT NOT NULL REFERENCES participant (id),
    player_id BIGINT NOT NULL REFERENCES player (id),
    PRIMARY KEY (lineup_id, player_id)
);

-- ---------- Tournaments and matches ----------

CREATE TABLE track (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE tournament (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         VARCHAR(100) NOT NULL,
    game         VARCHAR(10)  NOT NULL,
    mode         VARCHAR(20)  NOT NULL,
    format       VARCHAR(20)  NOT NULL,
    seeding      VARCHAR(20)  NOT NULL,
    side_forming VARCHAR(20), -- only for FIFA 2v2 and bigger
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE TABLE tournament_entry (
    tournament_id  BIGINT NOT NULL REFERENCES tournament (id),
    participant_id BIGINT NOT NULL REFERENCES participant (id),
    seed           INT    NOT NULL CHECK (seed >= 1),
    PRIMARY KEY (tournament_id, participant_id),
    UNIQUE (tournament_id, seed)
);

CREATE TABLE match (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tournament_id BIGINT REFERENCES tournament (id), -- NULL means friendly
    game          VARCHAR(10) NOT NULL,
    mode          VARCHAR(20) NOT NULL,
    round         INT,
    slot          INT,
    track_id      BIGINT REFERENCES track (id),
    played_at     TIMESTAMPTZ,                       -- NULL means not played yet
    UNIQUE (tournament_id, round, slot),
    CHECK (tournament_id IS NULL OR (round IS NOT NULL AND slot IS NOT NULL))
);
CREATE INDEX match_replay_idx ON match (mode, played_at, id);

CREATE TABLE match_entry (
    match_id       BIGINT NOT NULL REFERENCES match (id),
    participant_id BIGINT NOT NULL REFERENCES participant (id),
    score          INT CHECK (score >= 0),
    penalty_score  INT CHECK (penalty_score >= 0),
    PRIMARY KEY (match_id, participant_id)
);
CREATE INDEX match_entry_participant_idx ON match_entry (participant_id);

-- ---------- Appearances and stats ----------

-- Who actually played, so that history stays correct when a roster changes later.
CREATE TABLE appearance (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    match_id       BIGINT NOT NULL,
    participant_id BIGINT NOT NULL,
    player_id      BIGINT NOT NULL REFERENCES player (id),
    FOREIGN KEY (match_id, participant_id) REFERENCES match_entry (match_id, participant_id),
    UNIQUE (match_id, player_id)
);
CREATE INDEX appearance_player_idx ON appearance (player_id);

CREATE TABLE fifa_stats (
    appearance_id BIGINT PRIMARY KEY REFERENCES appearance (id) ON DELETE CASCADE,
    goals         INT NOT NULL CHECK (goals >= 0),
    assists       INT NOT NULL CHECK (assists >= 0),
    shots         INT NOT NULL CHECK (shots >= goals),
    match_rating  NUMERIC(3, 1) CHECK (match_rating BETWEEN 0 AND 10)
);

CREATE TABLE cs2_stats (
    appearance_id BIGINT PRIMARY KEY REFERENCES appearance (id) ON DELETE CASCADE,
    kills         INT           NOT NULL CHECK (kills >= 0),
    deaths        INT           NOT NULL CHECK (deaths >= 0),
    assists       INT           NOT NULL CHECK (assists >= 0),
    adr           NUMERIC(5, 1) NOT NULL CHECK (adr >= 0),
    headshot_pct  NUMERIC(4, 1) NOT NULL CHECK (headshot_pct BETWEEN 0 AND 100),
    mvps          INT           NOT NULL CHECK (mvps >= 0)
);

CREATE TABLE f1_stats (
    appearance_id   BIGINT PRIMARY KEY REFERENCES appearance (id) ON DELETE CASCADE,
    team_id         BIGINT REFERENCES team (id), -- the team the driver scored for in this race
    grid_position   INT     NOT NULL CHECK (grid_position >= 1),
    finish_position INT     NOT NULL CHECK (finish_position >= 1),
    total_time_ms   INT CHECK (total_time_ms > 0),
    best_lap_ms     INT CHECK (best_lap_ms > 0),
    pit_stops       INT     NOT NULL CHECK (pit_stops >= 0),
    penalty_seconds INT     NOT NULL CHECK (penalty_seconds >= 0),
    dnf             BOOLEAN NOT NULL
);

-- ---------- Ratings and records ----------

-- The current rating is rating_after of the latest match in the mode. No rows means 1000.
CREATE TABLE rating_change (
    match_id       BIGINT        NOT NULL REFERENCES match (id),
    participant_id BIGINT        NOT NULL REFERENCES participant (id),
    rating_before  NUMERIC(8, 2) NOT NULL,
    rating_after   NUMERIC(8, 2) NOT NULL,
    PRIMARY KEY (match_id, participant_id)
);
CREATE INDEX rating_change_participant_idx ON rating_change (participant_id);

-- Only the records that stand now. Two players can share a record set in the same match.
CREATE TABLE club_record (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game           VARCHAR(10)    NOT NULL,
    mode           VARCHAR(20)    NOT NULL,
    record_type    VARCHAR(30)    NOT NULL,
    track_id       BIGINT REFERENCES track (id),
    participant_id BIGINT         NOT NULL REFERENCES participant (id),
    match_id       BIGINT         NOT NULL REFERENCES match (id),
    value          NUMERIC(12, 2) NOT NULL,
    UNIQUE NULLS NOT DISTINCT (mode, record_type, track_id, participant_id)
);
