INSERT INTO member (id, full_name, date_of_birth) VALUES
    ('M1001', 'Ravi Kumar', '1985-04-12'),
    ('M1002', 'Sita Devi',  '1990-09-30');

INSERT INTO policy (policy_number, member_id, plan_name, start_date, end_date, status) VALUES
    ('POL-5001', 'M1001', 'Gold PPO',    '2026-01-01', '2026-12-31', 'ACTIVE'),
    ('POL-5002', 'M1002', 'Silver HMO',  '2025-01-01', '2025-12-31', 'EXPIRED');

INSERT INTO cpt_code (code, description, standard_amount) VALUES
    ('73562', 'X-ray knee, 3 views',              120.00),
    ('73721', 'MRI knee without contrast',        1100.00),
    ('99213', 'Office visit, established, low',     90.00),
    ('99214', 'Office visit, established, moderate',140.00),
    ('99215', 'Office visit, established, high',   200.00),
    ('27447', 'Total knee replacement',          18000.00),
    ('80053', 'Comprehensive metabolic panel',      35.00);

INSERT INTO icd10_code (code, description) VALUES
    ('M25.561', 'Pain in right knee'),
    ('M17.11',  'Unilateral primary osteoarthritis, right knee'),
    ('J06.9',   'Acute upper respiratory infection, unspecified'),
    ('E11.9',   'Type 2 diabetes mellitus without complications');

-- POL-5001: knee MRI needs prior authorization, knee replacement is excluded
INSERT INTO policy_coverage (policy_number, cpt_code, covered, prior_auth_required) VALUES
    ('POL-5001', '73562', TRUE,  FALSE),
    ('POL-5001', '73721', TRUE,  TRUE),
    ('POL-5001', '99213', TRUE,  FALSE),
    ('POL-5001', '99214', TRUE,  FALSE),
    ('POL-5001', '99215', TRUE,  FALSE),
    ('POL-5001', '80053', TRUE,  FALSE),
    ('POL-5001', '27447', FALSE, FALSE);

INSERT INTO provider (id, name, specialty) VALUES
    ('PRV-200', 'City Orthopedic Clinic', 'Orthopedics'),
    ('PRV-300', 'QuickCare Imaging',      'Radiology');

-- PRV-300 has a high denial rate and high average bills (fraud agent signal)
INSERT INTO provider_history (provider_id, total_claims, denied_claims, avg_billed_amount) VALUES
    ('PRV-200', 120,  6, 110.00),
    ('PRV-300',  80, 40, 450.00);

-- A past approved claim, used for duplicate-billing checks
INSERT INTO claim (id, member_id, policy_number, provider_id, service_date, status, total_billed, submitted_at) VALUES
    (1001, 'M1001', 'POL-5001', 'PRV-200', '2026-11-05', 'APPROVED', 120.00, '2026-11-06 10:00:00+00');
INSERT INTO claim_diagnosis (claim_id, icd10_code) VALUES (1001, 'M25.561');
INSERT INTO claim_line (claim_id, cpt_code, units, billed_amount) VALUES (1001, '73562', 1, 120.00);
INSERT INTO claim_decision (claim_id, decision, risk_score, summary, decided_by, decided_at) VALUES
    (1001, 'APPROVE', 5, 'Seed claim: clean and covered.', 'SEED', '2026-11-06 10:05:00+00');

-- Generated ids for new claims start above the seed range
ALTER TABLE claim          ALTER COLUMN id RESTART WITH 2000;
ALTER TABLE claim_line     ALTER COLUMN id RESTART WITH 2000;
ALTER TABLE claim_decision ALTER COLUMN id RESTART WITH 2000;
