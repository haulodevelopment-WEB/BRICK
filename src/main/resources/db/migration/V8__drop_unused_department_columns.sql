ALTER TABLE departments
    DROP COLUMN IF EXISTS parent_department_id,
    DROP COLUMN IF EXISTS icon,
    DROP COLUMN IF EXISTS cover_image_url,
    DROP COLUMN IF EXISTS category,
    DROP COLUMN IF EXISTS reporting_manager_id;
