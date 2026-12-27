CREATE TABLE IF NOT EXISTS players (
    id           uuid PRIMARY KEY,                -- the permanent Minecraft account ID
    name         text NOT NULL,
    name_lower   text UNIQUE,                     -- null once another account took over this name
    sun_id       text NOT NULL UNIQUE,
    status       text NOT NULL DEFAULT 'online',
    idle_invites boolean NOT NULL DEFAULT true,
    look         text NOT NULL DEFAULT '{}',
    banned_until timestamptz,
    created      timestamptz NOT NULL DEFAULT now(),
    last_seen    timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS sessions (
    hash    bytea PRIMARY KEY,                    -- SHA-256 of the token; the token itself is never stored
    player  uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    expires timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS sessions_player ON sessions (player);
CREATE TABLE IF NOT EXISTS friends (              -- both directions
    a     uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    b     uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    since timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (a, b)
);
CREATE INDEX IF NOT EXISTS friends_b ON friends (b);
CREATE TABLE IF NOT EXISTS requests (
    sender uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    target uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    sent   timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (sender, target)
);
CREATE INDEX IF NOT EXISTS requests_target ON requests (target);
CREATE TABLE IF NOT EXISTS blocks (
    player  uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    blocked uuid NOT NULL REFERENCES players ON DELETE CASCADE,
    PRIMARY KEY (player, blocked)
);
CREATE INDEX IF NOT EXISTS blocks_blocked ON blocks (blocked);
