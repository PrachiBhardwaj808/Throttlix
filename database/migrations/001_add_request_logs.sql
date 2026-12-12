-- ============================================================================
-- Migration 001: Add persistent request_logs table for Throttlix Gateway
-- ============================================================================

USE throttlix;

CREATE TABLE IF NOT EXISTS request_logs (
    log_id        BIGINT NOT NULL AUTO_INCREMENT,
    request_id    VARCHAR(64) NULL DEFAULT NULL,
    client_id     BIGINT NULL DEFAULT NULL,
    api_key_id    BIGINT NULL DEFAULT NULL,
    endpoint      VARCHAR(255) NOT NULL,
    http_method   VARCHAR(10) NOT NULL,
    status_code   INT NOT NULL,
    algorithm     VARCHAR(30) NULL DEFAULT NULL,
    allowed       BOOLEAN NOT NULL,
    latency_ms    INT NOT NULL,
    requested_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (log_id),
    CONSTRAINT fk_request_logs_client FOREIGN KEY (client_id)
        REFERENCES clients (client_id) ON DELETE SET NULL,
    CONSTRAINT fk_request_logs_api_key FOREIGN KEY (api_key_id)
        REFERENCES api_keys (api_key_id) ON DELETE SET NULL,
    INDEX idx_request_logs_client_time (client_id, requested_at DESC),
    INDEX idx_request_logs_analytics (requested_at DESC, allowed),
    INDEX idx_request_logs_status (status_code, requested_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
