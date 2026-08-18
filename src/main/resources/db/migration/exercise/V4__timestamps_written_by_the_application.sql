-- docs/31 decision 58: one source of time.
--
-- The application writes every timestamp from an injected Clock, so a database-side default is
-- never the value that lands -- except when something forgets, and then it silently lands a value
-- from a different clock. `coaching_relation` has check constraints that order created_at against
-- started_at, ended_at and updated_at, and an eight-second skew between the container and the host
-- was enough to make a perfectly ordinary write fail.
--
-- Dropping the default turns "somebody forgot" from a rare, timing-dependent constraint violation
-- into an immediate NOT NULL failure at the point of the mistake.

ALTER TABLE exercise_data.exercise             ALTER COLUMN created_at DROP DEFAULT;
ALTER TABLE exercise_data.exercise             ALTER COLUMN updated_at DROP DEFAULT;
ALTER TABLE exercise_data.exercise_favorite    ALTER COLUMN created_at DROP DEFAULT;
ALTER TABLE exercise_data.exercise_submission  ALTER COLUMN created_at DROP DEFAULT;
ALTER TABLE exercise_data.exercise_submission  ALTER COLUMN updated_at DROP DEFAULT;
ALTER TABLE exercise_data.exercise_translation ALTER COLUMN updated_at DROP DEFAULT;
