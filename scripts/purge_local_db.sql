DO $$
DECLARE
    tbl_list text;
BEGIN
    SELECT string_agg(format('%I.%I', table_schema, table_name), ', ')
    INTO tbl_list
    FROM information_schema.tables
    WHERE table_schema = 'public'
      AND table_type = 'BASE TABLE'
      AND table_name <> 'flyway_schema_history';

    IF tbl_list IS NOT NULL THEN
        EXECUTE 'TRUNCATE TABLE ' || tbl_list || ' RESTART IDENTITY CASCADE';
    END IF;
END $$;

ANALYZE;

SELECT
    (SELECT count(*) FROM information_schema.tables
     WHERE table_schema = 'public' AND table_type = 'BASE TABLE') AS public_tables,
    (SELECT count(*) FROM flyway_schema_history) AS flyway_rows,
    (SELECT count(*) FROM pg_stat_user_tables
     WHERE schemaname = 'public'
       AND relname <> 'flyway_schema_history'
       AND n_live_tup > 0) AS non_empty_tables;
