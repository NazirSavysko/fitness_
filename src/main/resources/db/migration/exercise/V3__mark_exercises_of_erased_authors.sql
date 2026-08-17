-- docs/21 §21.1: when an account is erased, its personal exercises are deleted if nothing uses
-- them, and kept with an "author deleted" mark if they ended up in somebody else's programme or
-- training history. Deleting them there would make another person's records unreadable, which
-- docs/04 §4.7 forbids outright.
--
-- The mark is what lets the card say the exercise has no author any more instead of pointing at an
-- account that no longer exists.

ALTER TABLE exercise_data.exercise
    ADD COLUMN author_deleted BOOLEAN NOT NULL DEFAULT FALSE;
