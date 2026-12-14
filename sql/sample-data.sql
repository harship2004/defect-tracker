-- Optional demo data. Run after the application has started once (so the tables exist):
--   mysql -u dt_app -p defect_tracker < sql/sample-data.sql
-- Windows PowerShell:
--   Get-Content sql\sample-data.sql | mysql -u dt_app -p defect_tracker
-- Safe to run more than once: rows that already exist are skipped.

INSERT IGNORE INTO projects (name, description)
VALUES ('Online Banking Portal', 'Customer-facing web banking application');

INSERT INTO defects (project_id, title, description, severity, priority, status, assignee, reported_by, created_at, resolved_at)
SELECT p.id, 'Login fails after password reset', 'Users get "invalid token" after resetting password.',
       'CRITICAL', 'HIGH', 'IN_PROGRESS', 'Asha', 'QA Team', NOW() - INTERVAL 12 DAY, NULL
FROM projects p WHERE p.name = 'Online Banking Portal'
  AND NOT EXISTS (SELECT 1 FROM defects d WHERE d.project_id = p.id AND d.title = 'Login fails after password reset');

INSERT INTO defects (project_id, title, description, severity, priority, status, assignee, reported_by, created_at, resolved_at)
SELECT p.id, 'Statement PDF has wrong currency symbol', 'Shows $ for INR accounts.',
       'MEDIUM', 'MEDIUM', 'RESOLVED', 'Ravi', 'Support', NOW() - INTERVAL 20 DAY, NOW() - INTERVAL 15 DAY
FROM projects p WHERE p.name = 'Online Banking Portal'
  AND NOT EXISTS (SELECT 1 FROM defects d WHERE d.project_id = p.id AND d.title = 'Statement PDF has wrong currency symbol');

INSERT INTO defects (project_id, title, description, severity, priority, status, assignee, reported_by, created_at, resolved_at)
SELECT p.id, 'Typo on the transfer confirmation page', NULL,
       'LOW', 'LOW', 'CLOSED', NULL, 'Sania', NOW() - INTERVAL 40 DAY, NOW() - INTERVAL 35 DAY
FROM projects p WHERE p.name = 'Online Banking Portal'
  AND NOT EXISTS (SELECT 1 FROM defects d WHERE d.project_id = p.id AND d.title = 'Typo on the transfer confirmation page');

INSERT INTO defects (project_id, title, description, severity, priority, status, assignee, reported_by, created_at, resolved_at)
SELECT p.id, 'Session does not expire after logout', 'Back button restores the previous session.',
       'HIGH', 'HIGH', 'REOPENED', 'Asha', 'Security Review', NOW() - INTERVAL 3 DAY, NULL
FROM projects p WHERE p.name = 'Online Banking Portal'
  AND NOT EXISTS (SELECT 1 FROM defects d WHERE d.project_id = p.id AND d.title = 'Session does not expire after logout');

INSERT INTO defects (project_id, title, description, severity, priority, status, assignee, reported_by, created_at, resolved_at)
SELECT p.id, 'Slow loading of account summary', 'Takes more than 8 seconds with 500+ transactions.',
       'MEDIUM', 'LOW', 'OPEN', NULL, 'Varsha', NOW() - INTERVAL 1 DAY, NULL
FROM projects p WHERE p.name = 'Online Banking Portal'
  AND NOT EXISTS (SELECT 1 FROM defects d WHERE d.project_id = p.id AND d.title = 'Slow loading of account summary');
