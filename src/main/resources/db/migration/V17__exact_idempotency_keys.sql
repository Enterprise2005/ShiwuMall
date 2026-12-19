-- Idempotency keys are opaque tokens; case and accents must not alias another order.
ALTER TABLE commerce_order MODIFY COLUMN idempotency_key VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL;
