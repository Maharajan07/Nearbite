-- Phase 3: Human-readable short order numbers (e.g. NB-1001)

CREATE SEQUENCE IF NOT EXISTS order_number_seq START WITH 1001 INCREMENT BY 1;
