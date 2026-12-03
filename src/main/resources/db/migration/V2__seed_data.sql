-- Demo seed data. All demo users share the password `Password123!`.
-- The BCrypt hash below was generated with Spring Security BCryptPasswordEncoder (cost 10).

INSERT INTO users (id, name, date_of_birth, password_hash) VALUES
    (1, 'Alice Ivanova',  DATE '1990-05-01', '$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu'),
    (2, 'Bob Petrov',     DATE '1985-11-12', '$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu'),
    (3, 'Carol Smirnova', DATE '1995-02-20', '$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu'),
    (4, 'Dave Kuznetsov', DATE '2000-07-07', '$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu');

INSERT INTO accounts (id, user_id, balance, initial_deposit) VALUES
    (1, 1, 1000.00, 1000.00),
    (2, 2,  500.00,  500.00),
    (3, 3,  100.00,  100.00),
    (4, 4,    0.00,    0.00);

INSERT INTO email_data (id, user_id, email) VALUES
    (1, 1, 'alice@example.com'),
    (2, 1, 'alice.work@example.com'),
    (3, 2, 'bob@example.com'),
    (4, 3, 'carol@example.com'),
    (5, 4, 'dave@example.com');

INSERT INTO phone_data (id, user_id, phone) VALUES
    (1, 1, '79001112233'),
    (2, 1, '79001112244'),
    (3, 2, '79002223344'),
    (4, 3, '79003334455'),
    (5, 4, '79004445566');

SELECT setval(pg_get_serial_sequence('users', 'id'), (SELECT MAX(id) FROM users));
SELECT setval(pg_get_serial_sequence('accounts', 'id'), (SELECT MAX(id) FROM accounts));
SELECT setval(pg_get_serial_sequence('email_data', 'id'), (SELECT MAX(id) FROM email_data));
SELECT setval(pg_get_serial_sequence('phone_data', 'id'), (SELECT MAX(id) FROM phone_data));
SELECT setval(pg_get_serial_sequence('transfers', 'id'), 1, false);
