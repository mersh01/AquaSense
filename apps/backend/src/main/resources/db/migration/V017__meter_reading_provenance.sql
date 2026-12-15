-- FR-IOT-003: ingestion channel and optional raw payload provenance

ALTER TABLE meter_readings
    ADD COLUMN ingestion_channel VARCHAR(30) NOT NULL DEFAULT 'HTTP_API',
    ADD COLUMN raw_payload JSONB,
    ADD COLUMN payload_sha256 VARCHAR(64);

ALTER TABLE meter_readings
    ADD CONSTRAINT chk_meter_readings_ingestion_channel CHECK (
        ingestion_channel IN ('HTTP_API', 'SIMULATOR', 'MQTT')
    );