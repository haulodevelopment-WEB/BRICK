@echo off
setlocal
cd /d "%~dp0\.."

if exist ".env.local" (
    for /f "usebackq eol=# tokens=1,* delims==" %%A in (".env.local") do (
        if not "%%A"=="" if not defined %%A set "%%A=%%B"
    )
)

if not defined DB_USERNAME set "DB_USERNAME=postgres"
if not defined DB_HOST set "DB_HOST=localhost"
if not defined DB_PORT set "DB_PORT=5432"
if not defined DB_NAME set "DB_NAME=brick"
if not defined DB_PASSWORD (
    set /p "DB_PASSWORD=Enter PostgreSQL password (DB_PASSWORD): "
)

set "PSQL_EXE=psql"
if exist "C:\Program Files\PostgreSQL\19\bin\psql.exe" set "PSQL_EXE=C:\Program Files\PostgreSQL\19\bin\psql.exe"

set "PGPASSWORD=%DB_PASSWORD%"
"%PSQL_EXE%" -h "%DB_HOST%" -p "%DB_PORT%" -U "%DB_USERNAME%" -d "%DB_NAME%" -v ON_ERROR_STOP=1 -f "%~dp0purge_local_db.sql"
set "EXIT_CODE=%ERRORLEVEL%"
set "PGPASSWORD="

exit /b %EXIT_CODE%
