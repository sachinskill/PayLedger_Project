ALTER TABLE transactions ADD COLUMN failure_reason VARCHAR(255);
ALTER TABLE idempotency_keys ADD COLUMN request_hash VARCHAR(255);
