-- V68__create_room_rental_payment.sql
-- One row per money movement on a room rental: rental fee payments, security deposit received,
-- and security deposit refunds. Replaces the flat deposit/final payment columns on room_rental.
-- The security deposit is separate from (not part of) the rental fee and is refundable.
-- room_rental.deposit_amount now means only "deposit required"; total_fee only "fee charged".

CREATE TABLE room_rental_payment (
    id              CHAR(36)       PRIMARY KEY DEFAULT (UUID()),
    room_rental_id  CHAR(36)       NOT NULL,
    payment_type    VARCHAR(30)    NOT NULL
                    CHECK (payment_type IN ('fee', 'deposit', 'deposit_refund')),
    amount          DECIMAL(10,2)  NOT NULL CHECK (amount > 0),
    paid_date       DATE           NOT NULL,
    payment_method  VARCHAR(30)    CHECK (payment_method IN ('cash', 'check', 'zelle', 'card', 'other')),
    notes           VARCHAR(500),
    created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    -- RESTRICT (not CASCADE): a rental with recorded payments must have them handled before it can be deleted.
    CONSTRAINT fk_room_rental_payment_rental FOREIGN KEY (room_rental_id) REFERENCES room_rental (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_room_rental_payment_rental ON room_rental_payment (room_rental_id);

-- Carry over deposits that were recorded with the old "Record Deposit" action.
INSERT INTO room_rental_payment (id, room_rental_id, payment_type, amount, paid_date, payment_method, notes)
SELECT UUID(), id, 'deposit', deposit_amount, deposit_paid_date, deposit_payment_method, 'Migrated from previous payment fields'
FROM room_rental
WHERE deposit_paid_date IS NOT NULL AND deposit_amount > 0;

-- Carry over the running total recorded with the old "Record Balance" action as one fee payment.
INSERT INTO room_rental_payment (id, room_rental_id, payment_type, amount, paid_date, payment_method, notes)
SELECT UUID(), id, 'fee', final_amount_paid, COALESCE(final_payment_date, DATE(updated_at)), final_payment_method,
       'Migrated from previous payment fields'
FROM room_rental
WHERE final_amount_paid > 0;

ALTER TABLE room_rental
    DROP COLUMN deposit_paid_date,
    DROP COLUMN deposit_payment_method,
    DROP COLUMN final_amount_paid,
    DROP COLUMN final_payment_date,
    DROP COLUMN final_payment_method;
