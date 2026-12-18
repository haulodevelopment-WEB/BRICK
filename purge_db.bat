@echo off
title Brick -- Database Purge Utility >nul 2>&1
cd /d "%~dp0"
cls

echo =======================================================================
echo                         BRICK (Version 1.0)
echo              Database Purge and Truncation Utility                   
echo =======================================================================
echo.

REM ---------------------------------------------------------------------------
REM 1. Configuration and Credential Resolution (Defaults from application.yaml)
REM ---------------------------------------------------------------------------
if not defined DB_HOST (
    set "DB_HOST=localhost"
)
if not defined DB_PORT (
    set "DB_PORT=5432"
)
if not defined DB_NAME (
    set "DB_NAME=brick"
)
if not defined DB_USERNAME (
    set "DB_USERNAME=postgres"
)
if not defined DB_PASSWORD (
    set "DB_PASSWORD=crazy@8"
)

set "PGPASSWORD=%DB_PASSWORD%"

REM Check flags: non-interactive force flag & optional include-users flag
set "FORCE_MODE=0"
set "PURGE_USERS=0"

for %%A in ("%~1" "%~2") do (
    if /i "%%~A"=="--force" set "FORCE_MODE=1"
    if /i "%%~A"=="-f" set "FORCE_MODE=1"
    if /i "%%~A"=="/force" set "FORCE_MODE=1"
    if /i "%%~A"=="/f" set "FORCE_MODE=1"
    if /i "%%~A"=="--all" set "PURGE_USERS=1"
    if /i "%%~A"=="--include-users" set "PURGE_USERS=1"
    if /i "%%~A"=="/all" set "PURGE_USERS=1"
)

REM ---------------------------------------------------------------------------
REM 2. Locate psql.exe Binary
REM ---------------------------------------------------------------------------
set "PSQL_CMD="

REM Check PATH first
where psql >nul 2>&1
if %ERRORLEVEL% EQU 0 (
    set "PSQL_CMD=psql"
    goto :PSQL_FOUND
)

REM Check standard PostgreSQL installation directories
if exist "C:\Program Files\PostgreSQL\19\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files\PostgreSQL\19\bin\psql.exe"
    goto :PSQL_FOUND
)
if exist "C:\Program Files\PostgreSQL\17\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files\PostgreSQL\17\bin\psql.exe"
    goto :PSQL_FOUND
)
if exist "C:\Program Files\PostgreSQL\16\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files\PostgreSQL\16\bin\psql.exe"
    goto :PSQL_FOUND
)
if exist "C:\Program Files\PostgreSQL\15\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files\PostgreSQL\15\bin\psql.exe"
    goto :PSQL_FOUND
)
if exist "C:\Program Files\PostgreSQL\14\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files\PostgreSQL\14\bin\psql.exe"
    goto :PSQL_FOUND
)
if exist "C:\Program Files (x86)\PostgreSQL\17\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files (x86)\PostgreSQL\17\bin\psql.exe"
    goto :PSQL_FOUND
)
if exist "C:\Program Files (x86)\PostgreSQL\16\bin\psql.exe" (
    set "PSQL_CMD=C:\Program Files (x86)\PostgreSQL\16\bin\psql.exe"
    goto :PSQL_FOUND
)

:PSQL_FOUND
if not defined PSQL_CMD (
    echo [ERROR] PostgreSQL client psql.exe could not be found.
    echo Please ensure PostgreSQL is installed or add psql.exe to your PATH.
    echo.
    goto :END
)

echo [OK] PostgreSQL client located: "%PSQL_CMD%"
echo [OK] Target Database: %DB_NAME% on %DB_HOST%:%DB_PORT% (User: %DB_USERNAME%)
echo.

REM ---------------------------------------------------------------------------
REM 3. Connectivity Verification
REM ---------------------------------------------------------------------------
echo [1/3] Verifying database connectivity...
"%PSQL_CMD%" -h %DB_HOST% -p %DB_PORT% -U %DB_USERNAME% -d %DB_NAME% -c "SELECT 1;" >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Could not connect to database '%DB_NAME%' on %DB_HOST%:%DB_PORT%.
    echo Please make sure the PostgreSQL service is active and credentials are valid.
    echo.
    goto :END
)
echo [OK] Database connection established.
echo.

REM ---------------------------------------------------------------------------
REM 4. User Confirmation Safety Gate
REM ---------------------------------------------------------------------------
if "%FORCE_MODE%"=="1" (
    echo [INFO] Force flag detected. Proceeding without interactive prompt...
    echo.
    goto :PROCEED_PURGE
)

echo -----------------------------------------------------------------------
if "%PURGE_USERS%"=="1" (
    echo  WARNING: You are about to PURGE ALL DATA [INCLUDING USERS] from:
    echo  Database: %DB_NAME%
    echo.
    echo  * ALL application tables, projects, tasks, AND user accounts
    echo    will be completely erased.
    echo  * Migration history will be preserved.
) else (
    echo  WARNING: You are about to PURGE WORK DATA from:
    echo  Database: %DB_NAME%
    echo.
    echo  * All projects, tasks, calendar events, documents, and activities
    echo    will be completely erased and reset.
    echo  * User login data [users, passwords, organizations, memberships]
    echo    will be safely PRESERVED.
    echo  * Table structures and Flyway migration history will be preserved.
)
echo -----------------------------------------------------------------------
echo.
set "CONFIRM="
set /p "CONFIRM=Type Y to confirm and purge data (or press Enter to cancel): "
set "CLEAN_CONFIRM=%CONFIRM: =%"
if defined CLEAN_CONFIRM (
    set "FIRST_CHAR=%CLEAN_CONFIRM:~0,1%"
) else (
    set "FIRST_CHAR="
)
if /i not "%FIRST_CHAR%"=="Y" (
    echo.
    echo [ABORTED] Database purge cancelled by user. No data was modified.
    echo.
    goto :END
)
echo.

:PROCEED_PURGE

REM ---------------------------------------------------------------------------
REM 5. Execute Truncation
REM ---------------------------------------------------------------------------
if "%PURGE_USERS%"=="1" (
    echo [2/3] Purging all application data [including user accounts]...
    "%PSQL_CMD%" -h %DB_HOST% -p %DB_PORT% -U %DB_USERNAME% -d %DB_NAME% -c "TRUNCATE TABLE legal_acceptances, email_verifications, user_profiles, organization_addresses, inbox_items, inbox_preferences, user_pinned_projects, workspace_role_permissions, workspace_security_policies, workspace_integrations, workspace_settings, employee_shared_documents, employee_collaborations, employee_responsibilities, workspace_roles, employees, departments, notifications, daily_updates, task_linked_documents, project_document_collaborators, project_documents, project_decisions, project_specifications, project_members, task_subtasks, activity_events, tasks, project_milestones, attendance_records, calendar_commitments, calendar_needs_scheduling, calendar_sources, calendar_team_availability, calendar_events, projects, organization_memberships, users, organizations RESTART IDENTITY CASCADE;"
) else (
    echo [2/3] Purging work data [preserving user accounts and login credentials]...
    "%PSQL_CMD%" -h %DB_HOST% -p %DB_PORT% -U %DB_USERNAME% -d %DB_NAME% -c "TRUNCATE TABLE inbox_items, inbox_preferences, user_pinned_projects, workspace_role_permissions, workspace_security_policies, workspace_integrations, workspace_settings, employee_shared_documents, employee_collaborations, employee_responsibilities, workspace_roles, employees, departments, notifications, daily_updates, task_linked_documents, project_document_collaborators, project_documents, project_decisions, project_specifications, project_members, task_subtasks, activity_events, tasks, project_milestones, attendance_records, calendar_commitments, calendar_needs_scheduling, calendar_sources, calendar_team_availability, calendar_events, projects RESTART IDENTITY CASCADE;"
)
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] An error occurred while executing table truncation.
    echo.
    goto :END
)
echo [OK] Truncation completed successfully.
echo.

REM ---------------------------------------------------------------------------
REM 6. Post-Purge Verification (Check remaining rows in all tables)
REM ---------------------------------------------------------------------------
echo [3/3] Verifying remaining table rows...
echo.

"%PSQL_CMD%" -h %DB_HOST% -p %DB_PORT% -U %DB_USERNAME% -d %DB_NAME% -c "SELECT 'activity_events' AS table_name, count(*) AS row_count FROM activity_events UNION ALL SELECT 'attendance_records', count(*) FROM attendance_records UNION ALL SELECT 'calendar_commitments', count(*) FROM calendar_commitments UNION ALL SELECT 'calendar_events', count(*) FROM calendar_events UNION ALL SELECT 'calendar_needs_scheduling', count(*) FROM calendar_needs_scheduling UNION ALL SELECT 'calendar_sources', count(*) FROM calendar_sources UNION ALL SELECT 'calendar_team_availability', count(*) FROM calendar_team_availability UNION ALL SELECT 'projects', count(*) FROM projects UNION ALL SELECT 'tasks', count(*) FROM tasks UNION ALL SELECT 'users (PRESERVED LOGIN)', count(*) FROM users UNION ALL SELECT 'organizations (PRESERVED)', count(*) FROM organizations UNION ALL SELECT 'organization_memberships (PRESERVED)', count(*) FROM organization_memberships UNION ALL SELECT 'flyway_schema_history (PRESERVED)', count(*) FROM flyway_schema_history;"

echo.
echo =======================================================================
if "%PURGE_USERS%"=="1" (
    echo [SUCCESS] Database purge completed successfully.
    echo All application tables are now empty [0 rows].
) else (
    echo [SUCCESS] Database work data purge completed successfully.
    echo All work tables [projects, tasks, activities, calendar] are now empty.
    echo User login data [users, passwords, organizations] remains PRESERVED.
    echo Existing user accounts can log in immediately without re-registration.
)
echo Table structures, constraints, and Flyway migration history remain intact.
echo =======================================================================
echo.

:END
if "%FORCE_MODE%"=="0" (
    pause
)
