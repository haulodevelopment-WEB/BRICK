-- Allow creating teams without an initial Team Lead; lead and members can be assigned after creation.
ALTER TABLE public.teams
    ALTER COLUMN team_lead_id DROP NOT NULL;
