ALTER TABLE vidasalud_appointments ADD COLUMN IF NOT EXISTS patient_sub VARCHAR(200);
CREATE INDEX IF NOT EXISTS vidasalud_appointments_patient_sub_idx ON vidasalud_appointments (patient_sub);

ALTER TABLE vidasalud_notifications ADD COLUMN IF NOT EXISTS patient_sub VARCHAR(200);
CREATE INDEX IF NOT EXISTS vidasalud_notifications_patient_sub_idx ON vidasalud_notifications (patient_sub);

CREATE TABLE IF NOT EXISTS vidasalud_dlq_events (
    id           VARCHAR(100) PRIMARY KEY,
    queue_name   VARCHAR(150) NOT NULL,
    dlq_name     VARCHAR(150) NOT NULL,
    routing_key  VARCHAR(150),
    event_id     VARCHAR(120),
    payload      TEXT,
    reason       TEXT NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS vidasalud_dlq_events_created_at_idx ON vidasalud_dlq_events (created_at DESC);

CREATE TABLE IF NOT EXISTS vidasalud_audit_logs (
    id           VARCHAR(100) PRIMARY KEY,
    event_time   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    username     VARCHAR(200) NOT NULL,
    action       VARCHAR(255) NOT NULL,
    resource     VARCHAR(150) NOT NULL,
    status       VARCHAR(40) NOT NULL,
    ip_address   VARCHAR(80),
    trace_id     VARCHAR(80),
    details      TEXT
);

CREATE INDEX IF NOT EXISTS vidasalud_audit_logs_time_idx ON vidasalud_audit_logs (event_time DESC);

CREATE TABLE IF NOT EXISTS vidasalud_specialties (
    id                      VARCHAR(40) PRIMARY KEY,
    name                    VARCHAR(120) NOT NULL UNIQUE,
    description             TEXT NOT NULL,
    available_doctors_count INT NOT NULL DEFAULT 1,
    consultation_fee        NUMERIC(12, 2) NOT NULL DEFAULT 25000,
    active                  BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO vidasalud_specialties (id, name, description, available_doctors_count, consultation_fee, active) VALUES
    ('SPEC-01', 'Medicina General', 'Atención primaria integral para adultos y jóvenes.', 14, 25000, true),
    ('SPEC-02', 'Pediatría', 'Cuidado especializado para recién nacidos, niños y adolescentes.', 8, 32000, true),
    ('SPEC-03', 'Cardiología', 'Diagnóstico y tratamiento de patologías del sistema cardiovascular.', 5, 45000, true),
    ('SPEC-04', 'Dermatología', 'Tratamiento clínico y quirúrgico de enfermedades de la piel.', 6, 40000, true),
    ('SPEC-05', 'Traumatología', 'Diagnóstico y rehabilitación de lesiones del sistema musculoesquelético.', 4, 42000, true),
    ('SPEC-06', 'Ginecología', 'Salud integral de la mujer y control preventivo.', 7, 38000, true),
    ('SPEC-07', 'Neurología', 'Evaluación y manejo de trastornos del sistema nervioso.', 3, 48000, true),
    ('SPEC-08', 'Oftalmología', 'Diagnóstico y cuidado integral de la salud visual.', 5, 36000, true),
    ('SPEC-09', 'Psiquiatría', 'Atención especializada en salud mental y bienestar emocional.', 4, 46000, true),
    ('SPEC-10', 'Kinesiología', 'Rehabilitación física funcional y terapia respiratoria.', 6, 28000, true)
ON CONFLICT (id) DO NOTHING;
