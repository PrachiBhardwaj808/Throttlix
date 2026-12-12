-- ============================================================================
-- Throttlix Demo Seed Data (Idempotent)
-- Populates demo clients, hashed demo API keys, and default policies in MySQL.
-- Demo raw keys (for testing only):
--   thx-test-key-1 -> client-analytics (Token Bucket: cap=10, refill=5/1000ms)
--   thx-test-key-2 -> client-mobile    (Sliding Window: 5 req / 10s)
-- ============================================================================

USE throttlix;

INSERT INTO clients (name, active)
VALUES ('client-analytics', TRUE), ('client-mobile', TRUE)
ON DUPLICATE KEY UPDATE active = TRUE;

INSERT INTO api_keys (client_id, name, key_hash, active)
SELECT client_id, 'demo-token-bucket-key', SHA2('thx-test-key-1', 256), TRUE
FROM clients WHERE name = 'client-analytics'
ON DUPLICATE KEY UPDATE active = TRUE, revoked_at = NULL;

INSERT INTO api_keys (client_id, name, key_hash, active)
SELECT client_id, 'demo-sliding-window-key', SHA2('thx-test-key-2', 256), TRUE
FROM clients WHERE name = 'client-mobile'
ON DUPLICATE KEY UPDATE active = TRUE, revoked_at = NULL;

INSERT INTO rate_limit_policies (name, algorithm, request_limit, window_seconds, refill_tokens, refill_duration_millis, enabled)
VALUES
    ('pol-analytics', 'TOKEN_BUCKET', 10, 1, 5, 1000, TRUE),
    ('pol-mobile', 'SLIDING_WINDOW', 5, 10, NULL, NULL, TRUE)
ON DUPLICATE KEY UPDATE
    algorithm = VALUES(algorithm),
    request_limit = VALUES(request_limit),
    window_seconds = VALUES(window_seconds),
    refill_tokens = VALUES(refill_tokens),
    refill_duration_millis = VALUES(refill_duration_millis),
    enabled = TRUE;

INSERT INTO client_policies (client_id, policy_id)
SELECT c.client_id, p.policy_id
FROM clients c
JOIN rate_limit_policies p ON p.name = 'pol-analytics'
WHERE c.name = 'client-analytics'
ON DUPLICATE KEY UPDATE policy_id = VALUES(policy_id), assigned_at = CURRENT_TIMESTAMP;

INSERT INTO client_policies (client_id, policy_id)
SELECT c.client_id, p.policy_id
FROM clients c
JOIN rate_limit_policies p ON p.name = 'pol-mobile'
WHERE c.name = 'client-mobile'
ON DUPLICATE KEY UPDATE policy_id = VALUES(policy_id), assigned_at = CURRENT_TIMESTAMP;
