CREATE TABLE booking (
    booking_code         VARCHAR(8)     PRIMARY KEY,
    flight_id            UUID           NOT NULL,
    seat_number          VARCHAR(4)     NOT NULL,
    status               VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    total_amount         DECIMAL(10, 2) NOT NULL,
    currency             CHAR(3)        NOT NULL,
    passenger_first_name VARCHAR(255)   NOT NULL,
    passenger_last_name  VARCHAR(255)   NOT NULL,
    passenger_email      VARCHAR(255)   NOT NULL,
    passenger_phone      VARCHAR(50),
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT now()
);
