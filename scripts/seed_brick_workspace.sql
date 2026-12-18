-- ============================================================================
-- BRICK Standalone Workspace Seed Script (Full Enterprise Dataset)
-- Scale: 10 Departments | 22 Teams | 50 Employees | 24 Projects | 150 Tasks
--        36 Meetings | 48 Calendar Events | Time Tracking | Inbox | Chat
-- Preserves active Organization ('halulo' or first org) and its existing OWNER.
-- Safe to re-run (deterministic seeded UUIDs; cleans prior @halulo.brick.app &
-- org operational data while preserving Owner user & organization).
-- Default password for seeded employees: Password123!
-- ============================================================================

BEGIN;

DO $$
DECLARE
    v_org_id         UUID;
    v_org_name       TEXT;
    v_owner_user_id  UUID;
    v_owner_emp_id   UUID;
    v_owner_name     TEXT;
    v_owner_email    TEXT;
    v_pw_hash        TEXT := '$2a$12$H8PpdqQ.shFlIXUGbG0/v.cNk3MVlJRvAdxe8HOFeJb9GtJqK/gqG'; -- Password123!

    v_dept_ids       UUID[10];
    v_dept_names     TEXT[] := ARRAY[
        'Engineering', 'Product & Design', 'Cloud & Infrastructure', 'Security & Compliance', 'Data & AI Analytics',
        'Quality Assurance', 'Customer Success', 'Sales & Partnerships', 'People & Operations', 'Finance & Legal'
    ];
    v_dept_codes     TEXT[] := ARRAY[
        'DEPT-ENGG-01', 'DEPT-PROD-01', 'DEPT-CLOD-01', 'DEPT-SECU-01', 'DEPT-DATA-01',
        'DEPT-QALT-01', 'DEPT-CUST-01', 'DEPT-SALE-01', 'DEPT-PEOP-01', 'DEPT-FINL-01'
    ];
    v_dept_cats      TEXT[] := ARRAY['Technical', 'Design', 'Operations', 'Security', 'Technical', 'Quality', 'Customer', 'Growth', 'Operations', 'Finance'];
    v_dept_icons     TEXT[] := ARRAY['code', 'palette', 'cloud', 'shield', 'database', 'check-circle', 'users', 'trending-up', 'heart', 'briefcase'];
    v_dept_vis       TEXT[] := ARRAY['ORGANIZATION_WIDE', 'ORGANIZATION_WIDE', 'ORGANIZATION_WIDE', 'RESTRICTED', 'ORGANIZATION_WIDE', 'ORGANIZATION_WIDE', 'ORGANIZATION_WIDE', 'ORGANIZATION_WIDE', 'ORGANIZATION_WIDE', 'RESTRICTED'];

    v_team_ids       UUID[22];
    v_team_dept_idx  INT[]  := ARRAY[1,1,1, 2,2,2, 3,3, 4,4, 5,5, 6,6, 7,7, 8,8, 9,9, 10,10];
    v_team_names     TEXT[] := ARRAY[
        'Backend Platform', 'Frontend Studio', 'Mobile Core',
        'Design Systems', 'Core Product', 'UX Research Lab',
        'Cloud & SRE', 'Release Infra',
        'AppSec & IAM', 'SOC2 Compliance',
        'Data Pipelines', 'Applied ML',
        'Automation QA', 'Load & Perf QA',
        'Enterprise Onboarding', 'Technical Support',
        'Mid-Market Sales', 'Strategic Alliances',
        'Talent Acquisition', 'Workplace Ops',
        'Corporate Finance', 'Legal & Procurement'
    ];
    v_team_codes     TEXT[] := ARRAY[
        'TEAM-01','TEAM-02','TEAM-03','TEAM-04','TEAM-05','TEAM-06','TEAM-07','TEAM-08',
        'TEAM-09','TEAM-10','TEAM-11','TEAM-12','TEAM-13','TEAM-14','TEAM-15','TEAM-16',
        'TEAM-17','TEAM-18','TEAM-19','TEAM-20','TEAM-21','TEAM-22'
    ];
    v_team_cats      TEXT[] := ARRAY[
        'Development','Frontend','Mobile','Design','Product','Research','Infrastructure','DevOps',
        'Security','Governance','Data','AI','Quality','Performance','Success','Support',
        'Sales','Partnerships','Recruiting','Operations','Finance','Legal'
    ];
    v_team_lead_emp  INT[]  := ARRAY[2,5,7, 10,12,13, 15,18, 20,23, 25,28, 30,32, 34,37, 39,41, 43,45, 47,49];
    v_team_asst_emp  INT[]  := ARRAY[3,6,8, 11,0,14,  16,19, 21,24, 26,29, 31,33, 35,38, 40,42, 44,46, 48,50];

    v_emp_ids        UUID[50];
    v_user_ids       UUID[50];
    v_first_names    TEXT[] := ARRAY[
        'Owner','Aarav','Maya','Lucas','Priya','Ethan','Zara','Noah','Ananya','Liam',
        'Sophia','Rohan','Chloe','Mateo','Nadia','Oliver','Kavya','Elena','Daniel','Meera',
        'Julian','Aria','Vikram','Hannah','Leo','Tessa','Soren','Nora','Arjun','Clara',
        'Marcus','Diya','Nathan','Isla','Kabir','Freya','Owen','Sana','Felix','Rachel',
        'Siddharth','Camille','Victor','Leah','Dev','Grace','Henrik','Tara','Jordan','Samira'
    ];
    v_last_names     TEXT[] := ARRAY[
        'Admin','Mehta','Lin','Vance','Nair','Brooks','Khan','Patel','Rao','OConnor',
        'Chen','Kapoor','Moreau','Silva','Hassan','Grant','Iyer','Rostova','Park','Joshi',
        'Mercer','Bennett','Desai','Keller','Wright','Alvarez','Lindqvist','Hayes','Verma','Dubois',
        'Stone','Sen','Cole','Murray','Sharma','Nielsen','Foster','Malik','Weber','Kim',
        'Banerjee','Laurent','Cross','Gold','Menon','Howard','Solberg','Bhat','Ellis','Khoury'
    ];
    v_emp_dept       INT[]  := ARRAY[
        1, 1,1,1,1,1,1,1, 2,2,2,2,2,2, 3,3,3,3,3, 4,4,4,4,4, 5,5,5,5,5,
        6,6,6,6, 7,7,7,7,7, 8,8,8,8, 9,9,9,9, 10,10,10,10
    ];
    v_emp_team       INT[]  := ARRAY[
        1, 1,1,1,2,2,3,3, 5,4,4,5,6,6, 7,7,7,8,8, 9,9,9,10,10, 11,11,11,12,12,
        13,13,14,14, 15,15,15,16,16, 17,17,18,18, 19,19,20,20, 21,21,22,22
    ];
    v_dept_head_idx  INT[]  := ARRAY[2, 9, 15, 20, 25, 30, 34, 39, 43, 47];
    v_dept_asst_idx  INT[]  := ARRAY[3, 10, 16, 23, 28, 32, 37, 41, 45, 49];

    v_proj_ids       UUID[24];
    v_proj_teams     INT[]  := ARRAY[1,4,3,7,10,11,12,13,15,17,19,21, 2,2,9,8,6,11,16, 18,14,20,22,5];
    v_task_ids       UUID[150];
    v_meet_ids       UUID[36];

    i INT;
    j INT;
    v_email TEXT;
    v_full  TEXT;
    v_init  TEXT;
    v_role  TEXT;
    v_ts_id UUID;
    v_cal_id UUID;
    v_t_status TEXT;
    v_proj_status TEXT;
    v_comp_ts TIMESTAMPTZ;
BEGIN
    SELECT id, name INTO v_org_id, v_org_name FROM organizations WHERE LOWER(name) = 'halulo' LIMIT 1;
    IF v_org_id IS NULL THEN
        SELECT id, name INTO v_org_id, v_org_name FROM organizations ORDER BY created_at ASC LIMIT 1;
    END IF;
    SELECT om.user_id, u.full_name, u.email
      INTO v_owner_user_id, v_owner_name, v_owner_email
      FROM organization_memberships om
      JOIN users u ON u.id = om.user_id
     WHERE om.organization_id = v_org_id AND om.status = 'ACTIVE'
     ORDER BY CASE WHEN om.role = 'OWNER' THEN 0 ELSE 1 END, om.created_at ASC
     LIMIT 1;

    IF v_org_id IS NULL OR v_owner_user_id IS NULL THEN
        RAISE EXCEPTION 'Required organization or Owner account was not found.';
    END IF;

    SELECT id INTO v_owner_emp_id FROM employees WHERE organization_id = v_org_id AND user_id = v_owner_user_id LIMIT 1;
    IF v_owner_emp_id IS NULL THEN
        v_owner_emp_id := md5('halulo-seed:emp:owner')::uuid;
        INSERT INTO employees (id, organization_id, user_id, employee_id_number, full_name, initials, email, job_title, company_name, role_title, status, sort_order)
        VALUES (v_owner_emp_id, v_org_id, v_owner_user_id, 'EMP-001', v_owner_name, UPPER(LEFT(v_owner_name, 2)), v_owner_email, 'Organization Owner', v_org_name, 'Owner', 'ACTIVE', 1);
    END IF;

    -- Topological cleanup preserving organization & Owner user/employee
    UPDATE inbox_actions SET inbox_item_id = NULL WHERE organization_id = v_org_id;
    UPDATE inbox_items SET inbox_action_id = NULL WHERE organization_id = v_org_id;
    UPDATE meetings SET calendar_event_id = NULL WHERE organization_id = v_org_id;
    UPDATE calendar_events SET meeting_id = NULL WHERE organization_id = v_org_id;
    UPDATE calendar_commitments SET target_event_id = NULL WHERE organization_id = v_org_id;
    UPDATE departments SET parent_department_id = NULL, head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, department_head_id = NULL WHERE organization_id = v_org_id;
    UPDATE employees SET department_id = NULL, reporting_manager_id = NULL WHERE organization_id = v_org_id;

    DELETE FROM personal_messages WHERE organization_id = v_org_id;
    DELETE FROM personal_conversation_members WHERE organization_id = v_org_id;
    DELETE FROM personal_conversations WHERE organization_id = v_org_id;
    DELETE FROM deadline_reminders WHERE organization_id = v_org_id;
    DELETE FROM inbox_items WHERE organization_id = v_org_id;
    DELETE FROM inbox_actions WHERE organization_id = v_org_id;
    DELETE FROM notifications WHERE organization_id = v_org_id;
    DELETE FROM meeting_comments WHERE organization_id = v_org_id;
    DELETE FROM meeting_agenda_items WHERE organization_id = v_org_id;
    DELETE FROM meeting_activity WHERE organization_id = v_org_id;
    DELETE FROM meeting_participants WHERE organization_id = v_org_id;
    DELETE FROM time_entries WHERE organization_id = v_org_id;
    DELETE FROM timesheets WHERE organization_id = v_org_id;
    DELETE FROM task_status_history WHERE organization_id = v_org_id;
    DELETE FROM task_assignments WHERE organization_id = v_org_id;
    DELETE FROM task_subtasks WHERE organization_id = v_org_id;
    DELETE FROM calendar_commitments WHERE organization_id = v_org_id;
    DELETE FROM calendar_needs_scheduling WHERE organization_id = v_org_id;
    DELETE FROM calendar_events WHERE organization_id = v_org_id;
    DELETE FROM meetings WHERE organization_id = v_org_id;
    DELETE FROM activity_events WHERE organization_id = v_org_id;
    DELETE FROM audit_logs WHERE organization_id = v_org_id;
    DELETE FROM daily_updates WHERE organization_id = v_org_id;
    DELETE FROM attendance_records WHERE organization_id = v_org_id;
    DELETE FROM tasks WHERE organization_id = v_org_id;
    DELETE FROM project_milestones WHERE organization_id = v_org_id;
    DELETE FROM project_specifications WHERE organization_id = v_org_id;
    DELETE FROM project_decisions WHERE organization_id = v_org_id;
    DELETE FROM project_documents WHERE organization_id = v_org_id;
    DELETE FROM project_members WHERE organization_id = v_org_id;
    DELETE FROM project_team_assignments WHERE organization_id = v_org_id;
    DELETE FROM user_pinned_projects WHERE organization_id = v_org_id;
    DELETE FROM projects WHERE organization_id = v_org_id;
    DELETE FROM employee_collaborations WHERE organization_id = v_org_id;
    DELETE FROM employee_responsibilities WHERE organization_id = v_org_id;
    DELETE FROM invitations WHERE organization_id = v_org_id;
    DELETE FROM team_activity WHERE organization_id = v_org_id;
    DELETE FROM team_permissions WHERE organization_id = v_org_id;
    DELETE FROM team_lead_assignments WHERE organization_id = v_org_id;
    DELETE FROM team_members WHERE organization_id = v_org_id;
    DELETE FROM department_activity WHERE organization_id = v_org_id;
    DELETE FROM department_head_assignments WHERE organization_id = v_org_id;
    DELETE FROM department_members WHERE organization_id = v_org_id;
    DELETE FROM teams WHERE organization_id = v_org_id;
    DELETE FROM employees WHERE organization_id = v_org_id AND id <> v_owner_emp_id;
    DELETE FROM departments WHERE organization_id = v_org_id;
    DELETE FROM organization_memberships WHERE organization_id = v_org_id AND user_id <> v_owner_user_id;
    DELETE FROM users WHERE id <> v_owner_user_id AND email LIKE '%@halulo.brick.app';

    -- Deterministic UUID arrays
    FOR i IN 1..10 LOOP v_dept_ids[i] := md5('halulo-seed:dept:' || i)::uuid; END LOOP;
    FOR i IN 1..22 LOOP v_team_ids[i] := md5('halulo-seed:team:' || i)::uuid; END LOOP;
    FOR i IN 1..24 LOOP v_proj_ids[i] := md5('halulo-seed:proj:' || i)::uuid; END LOOP;
    FOR i IN 1..150 LOOP v_task_ids[i] := md5('halulo-seed:task:' || i)::uuid; END LOOP;
    FOR i IN 1..36 LOOP v_meet_ids[i] := md5('halulo-seed:meet:' || i)::uuid; END LOOP;
    v_emp_ids[1]  := v_owner_emp_id;
    v_user_ids[1] := v_owner_user_id;
    FOR i IN 2..50 LOOP
        v_emp_ids[i]  := md5('halulo-seed:emp:' || i)::uuid;
        v_user_ids[i] := md5('halulo-seed:usr:' || i)::uuid;
    END LOOP;

    -- 1. 10 Departments
    FOR i IN 1..10 LOOP
        INSERT INTO departments (id, organization_id, department_code, name, subtitle, category, icon, visibility, status, allow_team_creation, created_by_id, sort_order)
        VALUES (v_dept_ids[i], v_org_id, v_dept_codes[i], v_dept_names[i], v_dept_cats[i] || ' Division', v_dept_cats[i], v_dept_icons[i], v_dept_vis[i], 'ACTIVE', TRUE, v_owner_user_id, i);
    END LOOP;

    -- 2. Owner link + 49 Employees (Total = 50)
    UPDATE employees SET department_id = v_dept_ids[1], department_name = v_dept_names[1] WHERE id = v_owner_emp_id;
    INSERT INTO department_members (id, organization_id, department_id, employee_id, department_role, responsibility, membership_status, is_primary, added_by_id)
    VALUES (md5('halulo-seed:dm:1')::uuid, v_org_id, v_dept_ids[1], v_owner_emp_id, 'Executive Sponsor', 'Workspace Strategy & Architecture', 'ACTIVE', TRUE, v_owner_user_id);

    FOR i IN 2..50 LOOP
        v_full  := v_first_names[i] || ' ' || v_last_names[i];
        v_init  := UPPER(LEFT(v_first_names[i], 1) || LEFT(v_last_names[i], 1));
        v_email := LOWER(v_first_names[i] || '.' || v_last_names[i] || '@halulo.brick.app');
        v_role  := CASE WHEN i IN (2,9,15) THEN 'ADMIN' WHEN i % 4 = 1 THEN 'MANAGER' ELSE 'MEMBER' END;

        INSERT INTO users (id, full_name, email, password_hash, status)
        VALUES (v_user_ids[i], v_full, v_email, v_pw_hash, 'ACTIVE')
        ON CONFLICT (email) DO UPDATE SET full_name = EXCLUDED.full_name RETURNING id INTO v_user_ids[i];

        INSERT INTO organization_memberships (id, organization_id, user_id, role, status)
        VALUES (md5('halulo-seed:om:' || i)::uuid, v_org_id, v_user_ids[i], v_role, 'ACTIVE') ON CONFLICT DO NOTHING;

        INSERT INTO user_profiles (id, user_id, first_name, last_name, display_name, job_title)
        VALUES (md5('halulo-seed:up:' || i)::uuid, v_user_ids[i], v_first_names[i], v_last_names[i], v_full, v_team_names[v_emp_team[i]] || ' Specialist')
        ON CONFLICT (user_id) DO NOTHING;

        INSERT INTO user_preferences (id, user_id, timezone, language, theme)
        VALUES (md5('halulo-seed:pref:' || i)::uuid, v_user_ids[i], 'Asia/Kolkata', 'English', 'light') ON CONFLICT (user_id) DO NOTHING;

        INSERT INTO employees (
            id, organization_id, user_id, employee_id_number, first_name, last_name, full_name, initials, email,
            job_title, department_id, department_name, company_name, role_title, employment_type, joining_date, status, sort_order
        ) VALUES (
            v_emp_ids[i], v_org_id, v_user_ids[i], 'EMP-' || LPAD(i::text, 3, '0'),
            v_first_names[i], v_last_names[i], v_full, v_init, v_email,
            v_team_names[v_emp_team[i]] || ' Specialist', v_dept_ids[v_emp_dept[i]], v_dept_names[v_emp_dept[i]],
            v_org_name, INITCAP(LOWER(v_role)), 'Full-time', CURRENT_DATE - (240 - i * 3),
            CASE WHEN i = 49 THEN 'SUSPENDED' WHEN i = 50 THEN 'PENDING_VERIFICATION' ELSE 'ACTIVE' END, i
        );

        INSERT INTO department_members (id, organization_id, department_id, employee_id, department_role, membership_status, is_primary, added_by_id)
        VALUES (md5('halulo-seed:dm:' || i)::uuid, v_org_id, v_dept_ids[v_emp_dept[i]], v_emp_ids[i],
                CASE WHEN i = ANY(v_dept_head_idx) THEN 'Department Head' ELSE 'Member' END, 'ACTIVE', TRUE, v_owner_user_id);
    END LOOP;

    FOR i IN 1..10 LOOP
        UPDATE departments SET head_employee_id = v_emp_ids[v_dept_head_idx[i]], department_head_id = v_user_ids[v_dept_head_idx[i]],
               assistant_department_head_id = v_emp_ids[v_dept_asst_idx[i]], reporting_manager_id = v_owner_emp_id
         WHERE id = v_dept_ids[i];
        INSERT INTO department_head_assignments (id, organization_id, department_id, employee_id, role_type, is_active, assigned_by_id)
        VALUES
            (md5('halulo-seed:dha:h:' || i)::uuid, v_org_id, v_dept_ids[i], v_emp_ids[v_dept_head_idx[i]], 'DEPARTMENT_HEAD', TRUE, v_owner_user_id),
            (md5('halulo-seed:dha:a:' || i)::uuid, v_org_id, v_dept_ids[i], v_emp_ids[v_dept_asst_idx[i]], 'ASSISTANT_HEAD', TRUE, v_owner_user_id);
    END LOOP;

    -- 3. 22 Teams & Team Memberships
    FOR i IN 1..22 LOOP
        INSERT INTO teams (id, organization_id, department_id, name, code, description, category, status, team_lead_id, assistant_team_lead_id, created_by_id)
        VALUES (
            v_team_ids[i], v_org_id, v_dept_ids[v_team_dept_idx[i]], v_team_names[i], v_team_codes[i],
            v_team_names[i] || ' team inside ' || v_dept_names[v_team_dept_idx[i]], v_team_cats[i], 'ACTIVE',
            v_emp_ids[v_team_lead_emp[i]], CASE WHEN v_team_asst_emp[i] > 0 THEN v_emp_ids[v_team_asst_emp[i]] ELSE NULL END, v_owner_user_id
        );
        INSERT INTO team_lead_assignments (id, organization_id, team_id, lead_employee_id, role_type, is_active, assigned_by_id)
        VALUES (md5('halulo-seed:tla:' || i)::uuid, v_org_id, v_team_ids[i], v_emp_ids[v_team_lead_emp[i]], 'TEAM_LEAD', TRUE, v_owner_user_id);
        INSERT INTO team_permissions (id, organization_id, team_id, permission_key, permission_value)
        VALUES (md5('halulo-seed:tp:' || i)::uuid, v_org_id, v_team_ids[i], 'VIEW_PROJECTS', 'ENABLED');
    END LOOP;
    INSERT INTO team_members (id, organization_id, team_id, employee_id, member_role, status, added_by_id)
    VALUES (md5('halulo-seed:tm:owner')::uuid, v_org_id, v_team_ids[1], v_owner_emp_id, 'Sponsor', 'ACTIVE', v_owner_user_id);
    FOR i IN 2..50 LOOP
        INSERT INTO team_members (id, organization_id, team_id, employee_id, member_role, status, added_by_id)
        VALUES (md5('halulo-seed:tm:' || i)::uuid, v_org_id, v_team_ids[v_emp_team[i]], v_emp_ids[i],
                CASE WHEN i = v_team_lead_emp[v_emp_team[i]] THEN 'Team Lead' ELSE 'Member' END, 'ACTIVE', v_owner_user_id);
    END LOOP;

    -- 4. 24 Projects & Milestones
    FOR i IN 1..24 LOOP
        v_proj_status := CASE WHEN i <= 13 THEN 'ACTIVE' WHEN i <= 19 THEN 'COMPLETED' WHEN i <= 21 THEN 'PLANNING' WHEN i <= 23 THEN 'ON_HOLD' ELSE 'CANCELLED' END;
        v_comp_ts := CASE WHEN v_proj_status = 'COMPLETED' THEN CURRENT_TIMESTAMP - (((i - 13) * 18) || ' days')::interval ELSE NULL END;
        INSERT INTO projects (
            id, organization_id, project_code, name, description, status, health, priority, project_type,
            department_id, team_id, team_name, team_lead_id, owner_id, created_by_id, progress, start_date, due_date, completed_at
        ) VALUES (
            v_proj_ids[i], v_org_id, 'PRJ-' || (100 + i), v_team_names[v_proj_teams[i]] || ' Program #' || i,
            'Cross-functional initiative executed by ' || v_team_names[v_proj_teams[i]], v_proj_status,
            CASE WHEN i % 5 = 0 THEN 'AT_RISK' ELSE 'ON_TRACK' END,
            CASE WHEN i % 3 = 0 THEN 'HIGH' ELSE 'MEDIUM' END,
            v_team_cats[v_proj_teams[i]],
            v_dept_ids[v_team_dept_idx[v_proj_teams[i]]], v_team_ids[v_proj_teams[i]], v_team_names[v_proj_teams[i]],
            v_user_ids[v_team_lead_emp[v_proj_teams[i]]],
            CASE WHEN i <= 8 THEN v_owner_user_id ELSE v_user_ids[v_team_lead_emp[v_proj_teams[i]]] END,
            v_owner_user_id,
            CASE WHEN v_proj_status = 'COMPLETED' THEN 100 WHEN v_proj_status = 'ACTIVE' THEN 55 ELSE 20 END,
            CURRENT_DATE - 35, CURRENT_DATE + (20 - i), v_comp_ts
        );
        INSERT INTO project_team_assignments (id, organization_id, project_id, team_id, is_primary, assigned_by_id)
        VALUES (md5('halulo-seed:pta:' || i)::uuid, v_org_id, v_proj_ids[i], v_team_ids[v_proj_teams[i]], TRUE, v_owner_user_id);
        INSERT INTO project_members (id, organization_id, project_id, user_id, role)
        VALUES (md5('halulo-seed:pm:lead:' || i)::uuid, v_org_id, v_proj_ids[i],
                CASE WHEN i <= 8 THEN v_owner_user_id ELSE v_user_ids[v_team_lead_emp[v_proj_teams[i]]] END, 'OWNER')
        ON CONFLICT DO NOTHING;
        FOR j IN 1..3 LOOP
            INSERT INTO project_milestones (id, organization_id, project_id, seq_num, code, name, status, due_date, completed_at)
            VALUES (
                md5('halulo-seed:ms:' || i || ':' || j)::uuid, v_org_id, v_proj_ids[i], j, 'M' || j,
                CASE j WHEN 1 THEN 'Architecture Spec' WHEN 2 THEN 'Implementation' ELSE 'Rollout' END,
                CASE WHEN v_proj_status = 'COMPLETED' OR j = 1 THEN 'COMPLETED' WHEN j = 2 AND v_proj_status = 'ACTIVE' THEN 'CURRENT' ELSE 'UPCOMING' END,
                CURRENT_DATE + ((j - 1) * 7), CASE WHEN v_proj_status = 'COMPLETED' OR j = 1 THEN CURRENT_TIMESTAMP - interval '5 days' ELSE NULL END
            );
        END LOOP;
    END LOOP;

    -- 5. 150 Tasks & Time Entries
    FOR i IN 1..150 LOOP
        j := ((i - 1) % 24) + 1;
        v_t_status := CASE WHEN j BETWEEN 14 AND 19 THEN 'COMPLETED' WHEN j = 24 THEN 'CANCELLED'
            ELSE CASE i % 6 WHEN 0 THEN 'COMPLETED' WHEN 1 THEN 'IN_PROGRESS' WHEN 2 THEN 'IN_REVIEW' WHEN 3 THEN 'TODO' WHEN 4 THEN 'BLOCKED' ELSE 'COMPLETED' END END;
        v_comp_ts := CASE WHEN v_t_status = 'COMPLETED' THEN CURRENT_TIMESTAMP - (((i * 3) % 120 + 1) || ' days')::interval ELSE NULL END;

        INSERT INTO tasks (
            id, organization_id, project_id, milestone_id, task_code, title, assignee_id, creator_id,
            priority, status, kanban_column, column_order, is_blocked, start_date, started_at, due_date, completed_at
        ) VALUES (
            v_task_ids[i], v_org_id, v_proj_ids[j], md5('halulo-seed:ms:' || j || ':2')::uuid,
            'TSK-' || LPAD(i::text, 3, '0'), 'Deliver item #' || i || ' for PRJ-' || (100 + j),
            CASE WHEN i <= 24 THEN v_owner_user_id ELSE v_user_ids[2 + ((i - 1) % 49)] END, v_owner_user_id,
            CASE i % 4 WHEN 0 THEN 'URGENT' WHEN 1 THEN 'HIGH' WHEN 2 THEN 'MEDIUM' ELSE 'LOW' END,
            v_t_status, CASE WHEN v_t_status IN ('IN_PROGRESS','IN_REVIEW','BLOCKED') THEN 'NOW' WHEN v_t_status = 'TODO' THEN 'NEXT' ELSE 'LATER' END,
            i, (v_t_status = 'BLOCKED'), CURRENT_DATE - (10 + (i % 30)),
            CASE WHEN v_t_status <> 'TODO' THEN CURRENT_TIMESTAMP - interval '8 days' ELSE NULL END,
            CURRENT_DATE + ((i % 20) - 4), v_comp_ts
        );
        INSERT INTO task_assignments (id, organization_id, task_id, user_id, assigned_by_id, is_active)
        VALUES (md5('halulo-seed:ta:' || i)::uuid, v_org_id, v_task_ids[i],
                CASE WHEN i <= 24 THEN v_owner_user_id ELSE v_user_ids[2 + ((i - 1) % 49)] END, v_owner_user_id, TRUE);
    END LOOP;

    -- 6. 36 Meetings + Calendar Events
    FOR i IN 1..36 LOOP
        v_cal_id := md5('halulo-seed:ce:' || i)::uuid;
        INSERT INTO calendar_events (
            id, organization_id, user_id, title, event_date, start_time, end_time, start_minutes, end_minutes, day_of_week, project, category
        ) VALUES (
            v_cal_id, v_org_id, v_owner_user_id, 'Sync Session #' || i,
            CASE WHEN i <= 18 THEN CURRENT_DATE - (i * 2) ELSE CURRENT_DATE + (i - 18) END,
            '10:00', '11:00', 600, 660, 1, 'PRJ-' || (100 + ((i - 1) % 24) + 1), 'meeting'
        );
        INSERT INTO meetings (
            id, organization_id, calendar_event_id, title, organizer_user_id, start_at, end_at, meeting_date, start_time, end_time, status
        ) VALUES (
            v_meet_ids[i], v_org_id, v_cal_id, 'Sync Session #' || i, v_owner_user_id,
            (CASE WHEN i <= 18 THEN CURRENT_DATE - (i * 2) ELSE CURRENT_DATE + (i - 18) END)::timestamptz + interval '10 hours',
            (CASE WHEN i <= 18 THEN CURRENT_DATE - (i * 2) ELSE CURRENT_DATE + (i - 18) END)::timestamptz + interval '11 hours',
            CASE WHEN i <= 18 THEN CURRENT_DATE - (i * 2) ELSE CURRENT_DATE + (i - 18) END,
            '10:00', '11:00', CASE WHEN i <= 18 THEN 'COMPLETED' WHEN i <= 34 THEN 'SCHEDULED' ELSE 'CANCELLED' END
        );
    END LOOP;

    -- 7. Sample Timesheet & Approved Time Entries for Owner
    v_ts_id := md5('halulo-seed:ts:owner:prev')::uuid;
    INSERT INTO timesheets (id, organization_id, user_id, period_start, period_end, status, total_minutes, billable_minutes)
    VALUES (v_ts_id, v_org_id, v_owner_user_id, CURRENT_DATE - 14, CURRENT_DATE - 8, 'APPROVED', 480, 420);
    FOR i IN 1..6 LOOP
        INSERT INTO time_entries (id, organization_id, user_id, timesheet_id, project_id, task_id, activity_category, entry_date, duration_minutes, billable, approval_status, description)
        VALUES (md5('halulo-seed:te:o:' || i)::uuid, v_org_id, v_owner_user_id, v_ts_id, v_proj_ids[i], v_task_ids[i], 'TASK', CURRENT_DATE - (i * 3), 120, (i < 6), 'APPROVED', 'Seeded tracked work item');
    END LOOP;

    INSERT INTO audit_logs (id, organization_id, actor_user_id, actor_email, actor_role, action, entity_type, entity_id, reason)
    VALUES (md5('halulo-seed:audit:main')::uuid, v_org_id, v_owner_user_id, v_owner_email, 'OWNER', 'WORKSPACE_SEEDED', 'ORGANIZATION', v_org_id,
            'SQL seed populated 10 departments, 22 teams, 50 employees, 24 projects, 150 tasks, and 36 meetings.');
END $$;

COMMIT;
