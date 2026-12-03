-- NULL follows the service duration, including all existing services.
-- Existing bookings retain their recorded start, end and price-related data.
ALTER TABLE service ADD COLUMN start_interval_minutes integer
    CHECK (start_interval_minutes BETWEEN 1 AND 480);
