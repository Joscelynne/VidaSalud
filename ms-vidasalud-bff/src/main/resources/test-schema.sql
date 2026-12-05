CREATE TABLE vidasalud_appointments (
    id VARCHAR(100) PRIMARY KEY,
    patient_name VARCHAR(200) NOT NULL,
    patient_sub VARCHAR(200),
    doctor_name VARCHAR(200) NOT NULL,
    specialty VARCHAR(120) NOT NULL,
    date_time VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    room_number VARCHAR(80),
    notes VARCHAR(4000),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);
INSERT INTO vidasalud_appointments
    (id, patient_name, doctor_name, specialty, date_time, status, room_number, notes)
VALUES
    ('APT-101', 'Carlos Mendoza', 'Dra. María Paz', 'Medicina General', '2026-09-09T17:00:00', 'PENDING', 'Box 204', 'Chequeo preventivo anual'),
    ('APT-102', 'Lorena Silva', 'Dr. Roberto Gómez', 'Cardiología', '2026-09-09T17:30:00', 'CONFIRMED', 'Box 108', 'Electrocardiograma de control'),
    ('APT-103', 'Felipe Araya', 'Dra. Camila Morales', 'Pediatría', '2026-09-10T11:00:00', 'COMPLETED', 'Box 301', 'Control de niño sano');

CREATE TABLE vidasalud_notifications (
    id VARCHAR(100) PRIMARY KEY,
    event_id VARCHAR(100),
    type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(4000) NOT NULL,
    appointment_id VARCHAR(100),
    patient_name VARCHAR(200),
    patient_sub VARCHAR(200),
    status VARCHAR(50),
    is_read BOOLEAN DEFAULT FALSE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

INSERT INTO vidasalud_notifications
    (id, event_id, type, title, message, appointment_id, patient_name, status, is_read)
VALUES
    ('NOTIF-001', 'EVT-001', 'APPOINTMENT_CREATED', 'Nueva Cita Agendada', 'Atención APT-101 agendada para Carlos Mendoza en Medicina General', 'APT-101', 'Carlos Mendoza', 'PENDING', false),
    ('NOTIF-002', 'EVT-002', 'APPOINTMENT_CONFIRMED', 'Cita Confirmada', 'Atención APT-102 confirmada para Lorena Silva en Cardiología', 'APT-102', 'Lorena Silva', 'CONFIRMED', true);

CREATE TABLE vidasalud_dlq_events (
    id VARCHAR(100) PRIMARY KEY,
    queue_name VARCHAR(150) NOT NULL,
    dlq_name VARCHAR(150) NOT NULL,
    routing_key VARCHAR(150),
    event_id VARCHAR(120),
    payload VARCHAR(4000),
    reason VARCHAR(4000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE vidasalud_audit_logs (
    id VARCHAR(100) PRIMARY KEY,
    event_time TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    username VARCHAR(200) NOT NULL,
    action VARCHAR(255) NOT NULL,
    resource VARCHAR(150) NOT NULL,
    status VARCHAR(40) NOT NULL,
    ip_address VARCHAR(80),
    trace_id VARCHAR(80),
    details VARCHAR(4000)
);

CREATE TABLE vidasalud_specialties (
    id VARCHAR(40) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    available_doctors_count INT DEFAULT 1 NOT NULL,
    consultation_fee DOUBLE DEFAULT 25000 NOT NULL,
    active BOOLEAN DEFAULT TRUE NOT NULL
);

INSERT INTO vidasalud_specialties (id, name, description, available_doctors_count, consultation_fee, active) VALUES
    ('SPEC-01', 'Medicina General', 'Atención primaria integral para adultos y jóvenes.', 14, 25000, true),
    ('SPEC-02', 'Pediatría', 'Cuidado especializado para recién nacidos, niños y adolescentes.', 8, 32000, true),
    ('SPEC-03', 'Cardiología', 'Diagnóstico y tratamiento de patologías del sistema cardiovascular.', 5, 45000, true),
    ('SPEC-04', 'Dermatología', 'Tratamiento clínico y quirúrgico de enfermedades de la piel.', 6, 40000, true);
