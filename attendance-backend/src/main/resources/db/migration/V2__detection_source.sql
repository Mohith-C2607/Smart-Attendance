-- LIVE detections come from continuous camera scanning and are replaced by every new live scan,
-- so the review list never fills with duplicates. PHOTO detections (single capture or upload) are kept.
ALTER TABLE session_detections ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'PHOTO';
ALTER TABLE session_detections ADD CONSTRAINT ck_detection_source CHECK (source IN ('PHOTO', 'LIVE'));
