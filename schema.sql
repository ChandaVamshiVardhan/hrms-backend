-- HRMS Backend - Database Schema (PostgreSQL)
-- This schema is automatically created by Hibernate on first run
-- Manual schema creation is optional for reference

CREATE TABLE IF NOT EXISTS workers (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    phone VARCHAR(20) NOT NULL UNIQUE,
    designation VARCHAR(50) NOT NULL,
    daily_wage_rate NUMERIC(10, 2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_worker_phone ON workers(phone);
CREATE INDEX idx_worker_active ON workers(active);

CREATE TABLE IF NOT EXISTS sites (
    id BIGSERIAL PRIMARY KEY,
    site_name VARCHAR(255) NOT NULL,
    location VARCHAR(255) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_site_active ON sites(active);

CREATE TABLE IF NOT EXISTS attendance_logs (
    id BIGSERIAL PRIMARY KEY,
    worker_id BIGINT NOT NULL REFERENCES workers(id),
    site_id BIGINT NOT NULL REFERENCES sites(id),
    clock_in_time TIMESTAMP NOT NULL,
    clock_out_time TIMESTAMP,
    total_hours_worked NUMERIC(5, 2),
    overtime_hours NUMERIC(5, 2),
    flagged BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_attendance_worker ON attendance_logs(worker_id);
CREATE INDEX idx_attendance_site ON attendance_logs(site_id);
CREATE INDEX idx_attendance_date ON attendance_logs(clock_in_time);
CREATE INDEX idx_attendance_worker_site_date ON attendance_logs(worker_id, site_id, clock_in_time);

CREATE TABLE IF NOT EXISTS overtime_entries (
    id BIGSERIAL PRIMARY KEY,
    worker_id BIGINT NOT NULL REFERENCES workers(id),
    attendance_id BIGINT NOT NULL REFERENCES attendance_logs(id),
    overtime_date DATE NOT NULL,
    overtime_hours NUMERIC(5, 2) NOT NULL,
    overtime_rate NUMERIC(3, 1) NOT NULL,
    amount NUMERIC(10, 2) NOT NULL,
    settlement_status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_overtime_worker ON overtime_entries(worker_id);
CREATE INDEX idx_overtime_date ON overtime_entries(overtime_date);
CREATE INDEX idx_overtime_status ON overtime_entries(settlement_status);
CREATE INDEX idx_overtime_worker_date ON overtime_entries(worker_id, overtime_date);

-- Sample data for testing
INSERT INTO workers (name, phone, designation, daily_wage_rate) VALUES
    ('Rajesh Kumar', '9876543210', 'MASON', '500.00'),
    ('Priya Singh', '9876543211', 'ELECTRICIAN', '600.00'),
    ('Amit Patel', '9876543212', 'PLUMBER', '550.00'),
    ('Sita Sharma', '9876543213', 'SUPERVISOR', '750.00'),
    ('Dev Kumar', '9876543214', 'HELPER', '400.00')
ON CONFLICT (phone) DO NOTHING;

INSERT INTO sites (site_name, location) VALUES
    ('Greenfield Phase 2', 'Mumbai'),
    ('Downtown Complex', 'Bangalore'),
    ('Tech Hub', 'Pune'),
    ('Metro Station Extension', 'Delhi')
ON CONFLICT DO NOTHING;
