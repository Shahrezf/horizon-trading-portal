-- V12: the guided tour on first sign-in (G10, NFR-07, TC030)
--
-- tour_seen_at is set when the user finishes or skips the tour, so it is not shown again on
-- any device. Null means the tour has not been seen. Restarting it from Settings does not
-- clear it.

ALTER TABLE users ADD COLUMN tour_seen_at TIMESTAMPTZ;
