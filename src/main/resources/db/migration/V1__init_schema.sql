-- ============================================================================
-- BRICK Complete Database Schema (Consolidated Pure DDL)
-- Contains table structures, constraints, foreign keys, and indexes only.
-- No dummy or seed data.
-- ============================================================================
--
-- PostgreSQL database dump
--


-- Dumped from database version 19.0
-- Dumped by pg_dump version 19.0


--
-- Name: public; Type: SCHEMA; Schema: -; Owner: -
--

-- *not* creating schema, since initdb creates it


--
-- Name: SCHEMA public; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON SCHEMA public IS '';


--
-- Name: pgcrypto; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA public;


--
-- Name: EXTENSION pgcrypto; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION pgcrypto IS 'cryptographic functions';




--
-- Name: access_levels; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.access_levels (
    id uuid NOT NULL,
    code character varying(16) NOT NULL,
    name character varying(120) NOT NULL,
    description text,
    hierarchy_order integer NOT NULL,
    default_membership_role character varying(30) NOT NULL,
    scope_type character varying(30) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: activity_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.activity_events (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    actor_id uuid,
    event_type character varying(50) NOT NULL,
    entity_type character varying(50) NOT NULL,
    entity_id uuid,
    title character varying(255) NOT NULL,
    description character varying(500),
    event_timestamp timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    project_id uuid,
    action_text character varying(100),
    target_title character varying(255),
    sub_meta character varying(255),
    info_text character varying(500),
    quote_preview text,
    badge_type character varying(50),
    dot_color character varying(30),
    category_key character varying(50),
    icon_type character varying(50),
    icon_bg_class character varying(50),
    action_label character varying(100),
    action_type character varying(50),
    action_target_id character varying(100),
    is_important boolean DEFAULT false NOT NULL,
    is_mention boolean DEFAULT false NOT NULL,
    status_from character varying(50),
    status_to character varying(50),
    category character varying(40),
    target_code character varying(80),
    old_value text,
    new_value text,
    visibility_scope character varying(40) DEFAULT 'PROJECT'::character varying NOT NULL,
    metadata_json text
);


--
-- Name: attendance_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance_records (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    attendance_date date NOT NULL,
    status character varying(30) DEFAULT 'PRESENT'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: audit_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_logs (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    actor_user_id uuid,
    actor_email character varying(255),
    actor_role character varying(50),
    action character varying(100) NOT NULL,
    entity_type character varying(60) NOT NULL,
    entity_id uuid,
    before_json text,
    after_json text,
    reason character varying(500),
    ip_address character varying(64),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_commitments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_commitments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    day_text character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    subtitle character varying(255),
    theme character varying(30) DEFAULT 'lime'::character varying NOT NULL,
    icon character varying(30) DEFAULT 'flag'::character varying NOT NULL,
    target_event_id uuid,
    commitment_date date NOT NULL,
    display_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: calendar_event_sync; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_event_sync (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    integration_id uuid NOT NULL,
    brick_entity_type character varying(40) NOT NULL,
    brick_entity_id uuid NOT NULL,
    external_calendar_id character varying(255) NOT NULL,
    external_event_id character varying(255) NOT NULL,
    sync_direction character varying(30) DEFAULT 'PUSH'::character varying NOT NULL,
    last_synced_at timestamp with time zone,
    last_modified_source character varying(20) DEFAULT 'BRICK'::character varying NOT NULL,
    sync_status character varying(20) DEFAULT 'SYNCED'::character varying NOT NULL,
    etag character varying(255),
    payload_hash character varying(128),
    last_error character varying(500),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_events (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid,
    title character varying(255) NOT NULL,
    description text,
    event_date date NOT NULL,
    start_time character varying(10) NOT NULL,
    end_time character varying(10) NOT NULL,
    start_minutes integer NOT NULL,
    end_minutes integer NOT NULL,
    day_of_week integer DEFAULT 0 NOT NULL,
    project character varying(100),
    subtitle character varying(100),
    category character varying(50) DEFAULT 'meeting'::character varying NOT NULL,
    color_theme character varying(30) DEFAULT 'lavender'::character varying NOT NULL,
    calendar_source character varying(30) DEFAULT 'brick'::character varying NOT NULL,
    icon character varying(30) DEFAULT 'calendar'::character varying,
    location character varying(255),
    attendees text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP,
    agenda_text text,
    notes_text text,
    notes_timestamp character varying(50),
    decision_title character varying(255),
    decision_status character varying(255),
    followups_json text,
    attendees_json text,
    organizer_name character varying(100),
    organizer_role character varying(100),
    meeting_url character varying(255),
    rsvp_status character varying(50) DEFAULT 'Accepted'::character varying,
    external_provider character varying(30),
    external_calendar_id character varying(255),
    external_event_id character varying(255),
    external_etag character varying(255),
    is_external_event boolean DEFAULT false NOT NULL,
    is_all_day boolean DEFAULT false NOT NULL,
    source_entity_type character varying(40),
    source_entity_id uuid,
    meeting_id uuid
);


--
-- Name: calendar_integrations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_integrations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    provider character varying(30) DEFAULT 'GOOGLE'::character varying NOT NULL,
    provider_account_id character varying(255),
    account_email character varying(255),
    access_token_encrypted text,
    refresh_token_encrypted text,
    token_expires_at timestamp with time zone,
    oauth_scope text,
    connection_status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    connected_at timestamp with time zone,
    disconnected_at timestamp with time zone,
    last_synced_at timestamp with time zone,
    last_error character varying(500),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_needs_scheduling; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_needs_scheduling (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    description text,
    project character varying(100),
    action_label character varying(100) DEFAULT 'Find a time'::character varying,
    is_resolved boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: calendar_oauth_states; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_oauth_states (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    provider character varying(30) DEFAULT 'GOOGLE'::character varying NOT NULL,
    state_token character varying(128) NOT NULL,
    code_verifier character varying(255) NOT NULL,
    redirect_after_connect character varying(255),
    requested_read boolean DEFAULT true NOT NULL,
    requested_write boolean DEFAULT true NOT NULL,
    requested_delete boolean DEFAULT false NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    redirect_uri_used character varying(500)
);


--
-- Name: calendar_provider_configs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_provider_configs (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    provider character varying(30) DEFAULT 'GOOGLE'::character varying NOT NULL,
    client_id character varying(255) NOT NULL,
    client_secret_encrypted text NOT NULL,
    redirect_uri character varying(500),
    configured_by_user_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_sources; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_sources (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    code character varying(50) NOT NULL,
    name character varying(100) NOT NULL,
    account_email character varying(255),
    color_dot character varying(30) DEFAULT 'lime'::character varying NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    is_default boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: calendar_sync_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_sync_logs (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    integration_id uuid NOT NULL,
    operation character varying(50) NOT NULL,
    brick_entity_type character varying(40),
    brick_entity_id uuid,
    external_event_id character varying(255),
    status character varying(20) NOT NULL,
    error_message character varying(500),
    attempt_count integer DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_sync_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_sync_settings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    integration_id uuid NOT NULL,
    sync_projects boolean DEFAULT true NOT NULL,
    sync_tasks boolean DEFAULT true NOT NULL,
    sync_milestones boolean DEFAULT true NOT NULL,
    sync_meetings boolean DEFAULT true NOT NULL,
    sync_personal_events boolean DEFAULT false NOT NULL,
    sync_leave boolean DEFAULT false NOT NULL,
    sync_team_events boolean DEFAULT true NOT NULL,
    sync_direction character varying(30) DEFAULT 'PUSH'::character varying NOT NULL,
    sync_deletions boolean DEFAULT false NOT NULL,
    minimal_descriptions boolean DEFAULT true NOT NULL,
    auto_sync_enabled boolean DEFAULT true NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_sync_state; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_sync_state (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    integration_id uuid NOT NULL,
    external_calendar_id character varying(255) NOT NULL,
    sync_token text,
    channel_id character varying(128),
    channel_resource_id character varying(255),
    channel_token character varying(128),
    channel_expires_at timestamp with time zone,
    last_incremental_sync_at timestamp with time zone,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: calendar_team_availability; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_team_availability (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid,
    member_initials character varying(10) NOT NULL,
    member_name character varying(100) NOT NULL,
    member_role character varying(100),
    avatar_theme character varying(30) DEFAULT 'avatar-pk'::character varying NOT NULL,
    availability_status character varying(50) DEFAULT 'Available'::character varying,
    display_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: custom_operational_tiers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.custom_operational_tiers (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(500) NOT NULL,
    reference_level character varying(10) NOT NULL,
    hierarchy_position character varying(120) NOT NULL,
    created_by_user_id uuid,
    updated_by_user_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT custom_operational_tiers_reference_level_check CHECK (((reference_level)::text = ANY ((ARRAY['L1'::character varying, 'L2'::character varying, 'L3'::character varying, 'L4'::character varying, 'L5'::character varying])::text[])))
);


--
-- Name: daily_update_attachments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_attachments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    daily_update_id uuid NOT NULL,
    file_name character varying(255) NOT NULL,
    file_url text NOT NULL,
    content_type character varying(120),
    file_size_bytes bigint DEFAULT 0 NOT NULL,
    uploaded_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_blockers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_blockers (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid,
    daily_update_id uuid NOT NULL,
    reporter_id uuid NOT NULL,
    related_task_id uuid,
    title character varying(255) NOT NULL,
    description text NOT NULL,
    category character varying(50) NOT NULL,
    severity character varying(30) DEFAULT 'MEDIUM'::character varying NOT NULL,
    status character varying(30) DEFAULT 'REPORTED'::character varying NOT NULL,
    assistance_needed text,
    assistance_from_user_id uuid,
    assistance_from_team_id uuid,
    expected_resolution_date date,
    attachment_url text,
    attachment_name character varying(255),
    escalated boolean DEFAULT false NOT NULL,
    escalated_at timestamp with time zone,
    escalated_by_id uuid,
    resolution_notes text,
    resolved_at timestamp with time zone,
    closed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_comments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_comments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    daily_update_id uuid NOT NULL,
    author_id uuid NOT NULL,
    comment_type character varying(30) DEFAULT 'COMMENT'::character varying NOT NULL,
    body text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_policies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_policies (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid,
    reporting_frequency character varying(30) DEFAULT 'DAILY'::character varying NOT NULL,
    working_days character varying(60) DEFAULT 'MON,TUE,WED,THU,FRI'::character varying NOT NULL,
    submission_deadline_time character varying(10) DEFAULT '17:30'::character varying NOT NULL,
    reminder_time character varying(10) DEFAULT '16:30'::character varying NOT NULL,
    late_threshold_time character varying(10) DEFAULT '17:31'::character varying NOT NULL,
    escalation_time character varying(10) DEFAULT '10:00'::character varying NOT NULL,
    allow_edit_after_submit boolean DEFAULT true NOT NULL,
    require_approval boolean DEFAULT false NOT NULL,
    require_tomorrow_plan boolean DEFAULT false NOT NULL,
    require_completed_or_progress boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_reminders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_reminders (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid,
    user_id uuid NOT NULL,
    reminder_date date NOT NULL,
    reminder_type character varying(40) NOT NULL,
    delivered_at timestamp with time zone,
    dismissed_at timestamp with time zone,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_reviews; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_reviews (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    daily_update_id uuid NOT NULL,
    reviewer_id uuid NOT NULL,
    action character varying(40) NOT NULL,
    comment text,
    version_number integer DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_tasks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_tasks (
    id uuid NOT NULL,
    daily_update_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid,
    task_id uuid NOT NULL,
    task_code character varying(50),
    task_title character varying(255) NOT NULL,
    task_status_snapshot character varying(40),
    relation_type character varying(30) DEFAULT 'COMPLETED'::character varying NOT NULL,
    mark_completed_requested boolean DEFAULT false NOT NULL,
    notes text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_update_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_update_versions (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    daily_update_id uuid NOT NULL,
    version_number integer NOT NULL,
    status_at_version character varying(30) NOT NULL,
    is_late boolean DEFAULT false NOT NULL,
    snapshot_json text NOT NULL,
    created_by_id uuid NOT NULL,
    change_summary character varying(255),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: daily_updates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.daily_updates (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    update_date date NOT NULL,
    work_completed text,
    work_planned text,
    blockers text,
    status character varying(30) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    mood_tag character varying(30) DEFAULT 'ON_TRACK'::character varying,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    reference_image_url text,
    reference_image_name character varying(255),
    project_id uuid,
    completed_summary text,
    other_work_completed text,
    progress_summary text,
    tomorrow_plan text,
    additional_notes text,
    working_hours_label character varying(100),
    total_work_minutes integer DEFAULT 0 NOT NULL,
    has_blockers boolean DEFAULT false NOT NULL,
    is_late boolean DEFAULT false NOT NULL,
    autosave_enabled boolean DEFAULT true NOT NULL,
    submitted_at timestamp with time zone,
    resubmitted_at timestamp with time zone,
    acknowledged_at timestamp with time zone,
    reviewed_at timestamp with time zone,
    reviewer_id uuid,
    revision_number integer DEFAULT 1 NOT NULL
);


--
-- Name: deadline_reminders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.deadline_reminders (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    entity_type character varying(30) NOT NULL,
    entity_id uuid NOT NULL,
    recipient_user_id uuid NOT NULL,
    reminder_type character varying(30) NOT NULL,
    due_date_snapshot date NOT NULL,
    rescheduled_from_date date,
    scheduled_at timestamp with time zone NOT NULL,
    sent_at timestamp with time zone,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: department_activity; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.department_activity (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    department_id uuid NOT NULL,
    actor_user_id uuid,
    actor_name character varying(150) NOT NULL,
    action_type character varying(80) NOT NULL,
    summary character varying(500) NOT NULL,
    metadata_json text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: department_head_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.department_head_assignments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    department_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    role_type character varying(50) NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    assigned_by_id uuid,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    ended_at timestamp with time zone,
    ended_by_id uuid,
    change_reason character varying(500),
    CONSTRAINT chk_dept_head_role_type CHECK (((role_type)::text = ANY ((ARRAY['DEPARTMENT_HEAD'::character varying, 'ASSISTANT_HEAD'::character varying])::text[])))
);


--
-- Name: department_members; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.department_members (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    department_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    department_role character varying(100) DEFAULT 'Member'::character varying NOT NULL,
    responsibility character varying(255),
    membership_status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    is_primary boolean DEFAULT true NOT NULL,
    joined_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    left_at timestamp with time zone,
    added_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_dept_member_status CHECK (((membership_status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'REMOVED'::character varying])::text[])))
);


--
-- Name: departments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.departments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    subtitle character varying(255),
    department_head_id uuid,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    department_code character varying(50) NOT NULL,
    description text,
    category character varying(50),
    icon character varying(80),
    cover_image_url text,
    parent_department_id uuid,
    head_employee_id uuid,
    assistant_department_head_id uuid,
    reporting_manager_id uuid,
    visibility character varying(50) DEFAULT 'ORGANIZATION_WIDE'::character varying NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    allow_team_creation boolean DEFAULT true NOT NULL,
    created_by_id uuid,
    archived_at timestamp with time zone,
    archived_by_id uuid,
    CONSTRAINT chk_departments_no_self_parent CHECK (((parent_department_id IS NULL) OR (parent_department_id <> id))),
    CONSTRAINT chk_departments_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ARCHIVED'::character varying, 'INACTIVE'::character varying])::text[]))),
    CONSTRAINT chk_departments_visibility CHECK (((visibility)::text = ANY ((ARRAY['ORGANIZATION_WIDE'::character varying, 'RESTRICTED'::character varying])::text[])))
);


--
-- Name: email_verifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.email_verifications (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    email character varying(255) NOT NULL,
    verification_code character varying(50) NOT NULL,
    is_verified boolean DEFAULT false NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    verified_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: employee_collaborations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_collaborations (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    partner_name character varying(150) NOT NULL,
    partner_initials character varying(10) NOT NULL,
    project_title character varying(255) NOT NULL,
    status_label character varying(150) NOT NULL,
    card_theme character varying(50) DEFAULT 'peach'::character varying NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: employee_invitation_deliveries; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_invitation_deliveries (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    invitation_id uuid NOT NULL,
    recipient_email character varying(255) NOT NULL,
    delivery_status character varying(20) NOT NULL,
    provider_ref character varying(120),
    error_message character varying(500),
    attempted_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT employee_invitation_deliveries_delivery_status_check CHECK (((delivery_status)::text = ANY ((ARRAY['QUEUED'::character varying, 'SENT'::character varying, 'DELIVERED'::character varying, 'BOUNCED'::character varying, 'FAILED'::character varying])::text[])))
);


--
-- Name: employee_invitation_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_invitation_events (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    invitation_id uuid NOT NULL,
    actor_user_id uuid,
    event_type character varying(40) NOT NULL,
    summary character varying(500) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: employee_privacy_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_privacy_settings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    phone_visibility character varying(30) DEFAULT 'MANAGEMENT'::character varying NOT NULL,
    bio_visibility character varying(30) DEFAULT 'ORGANIZATION'::character varying NOT NULL,
    email_visibility character varying(30) DEFAULT 'ORGANIZATION'::character varying NOT NULL,
    date_of_birth_visibility character varying(30) DEFAULT 'PRIVATE'::character varying NOT NULL,
    address_visibility character varying(30) DEFAULT 'PRIVATE'::character varying NOT NULL,
    emergency_contact_visibility character varying(30) DEFAULT 'HR_ONLY'::character varying NOT NULL,
    performance_visibility character varying(30) DEFAULT 'MANAGEMENT'::character varying NOT NULL,
    documents_visibility character varying(30) DEFAULT 'EXPLICIT'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_privacy_address CHECK (((address_visibility)::text = ANY ((ARRAY['PRIVATE'::character varying, 'HR_ONLY'::character varying])::text[]))),
    CONSTRAINT chk_privacy_bio CHECK (((bio_visibility)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'TEAM'::character varying, 'MANAGEMENT'::character varying, 'HR_ONLY'::character varying, 'PRIVATE'::character varying])::text[]))),
    CONSTRAINT chk_privacy_dob CHECK (((date_of_birth_visibility)::text = ANY ((ARRAY['PRIVATE'::character varying, 'HR_ONLY'::character varying])::text[]))),
    CONSTRAINT chk_privacy_docs CHECK (((documents_visibility)::text = ANY ((ARRAY['EXPLICIT'::character varying, 'HR_ONLY'::character varying, 'PRIVATE'::character varying])::text[]))),
    CONSTRAINT chk_privacy_email CHECK (((email_visibility)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'TEAM'::character varying, 'MANAGEMENT'::character varying, 'HR_ONLY'::character varying, 'PRIVATE'::character varying])::text[]))),
    CONSTRAINT chk_privacy_emergency CHECK (((emergency_contact_visibility)::text = ANY ((ARRAY['PRIVATE'::character varying, 'HR_ONLY'::character varying])::text[]))),
    CONSTRAINT chk_privacy_perf CHECK (((performance_visibility)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'TEAM'::character varying, 'MANAGEMENT'::character varying, 'HR_ONLY'::character varying, 'PRIVATE'::character varying])::text[]))),
    CONSTRAINT chk_privacy_phone CHECK (((phone_visibility)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'TEAM'::character varying, 'MANAGEMENT'::character varying, 'HR_ONLY'::character varying, 'PRIVATE'::character varying])::text[])))
);


--
-- Name: employee_responsibilities; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_responsibilities (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    is_primary boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: employee_shared_documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_shared_documents (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    document_title character varying(255) NOT NULL,
    maintained_by_label character varying(255) NOT NULL,
    document_url character varying(255) DEFAULT '/pages/workspace/workspace.html'::character varying NOT NULL,
    card_theme character varying(50) DEFAULT 'green'::character varying NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    visibility_scope character varying(30) DEFAULT 'EXPLICIT'::character varying NOT NULL,
    confidential boolean DEFAULT false NOT NULL
);


--
-- Name: employee_transfers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_transfers (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    from_department_id uuid,
    to_department_id uuid NOT NULL,
    effective_date date NOT NULL,
    reason character varying(120) NOT NULL,
    additional_notes text,
    previous_job_title character varying(150),
    new_job_title character varying(150),
    department_role character varying(100) DEFAULT 'Member'::character varying NOT NULL,
    team_action character varying(50) DEFAULT 'REMOVE_OLD_TEAMS'::character varying NOT NULL,
    affected_teams_json text,
    affected_projects_json text,
    approved_by_id uuid,
    transferred_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: employees; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employees (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid,
    employee_id_number character varying(50),
    full_name character varying(150) NOT NULL,
    initials character varying(10) NOT NULL,
    email character varying(255) NOT NULL,
    phone character varying(50),
    job_title character varying(150) NOT NULL,
    department_id uuid,
    department_name character varying(150) DEFAULT 'Unassigned'::character varying NOT NULL,
    company_name character varying(150) DEFAULT 'Acme Co.'::character varying NOT NULL,
    short_bio text,
    detailed_bio text,
    card_theme character varying(50) DEFAULT 'lavender'::character varying NOT NULL,
    role_title character varying(100) DEFAULT 'Employee'::character varying NOT NULL,
    employment_type character varying(50) DEFAULT 'Full-time'::character varying NOT NULL,
    work_location character varying(100) DEFAULT 'London / Remote'::character varying NOT NULL,
    joining_date date,
    reporting_manager_id uuid,
    reporting_manager_name character varying(150),
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    first_name character varying(100),
    last_name character varying(100),
    avatar_url text,
    CONSTRAINT chk_employees_status CHECK (((status)::text = ANY ((ARRAY['INVITED'::character varying, 'PENDING_VERIFICATION'::character varying, 'ACTIVE'::character varying, 'SUSPENDED'::character varying, 'DEACTIVATED'::character varying])::text[])))
);


--
-- Name: external_calendars; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.external_calendars (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    integration_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    external_calendar_id character varying(255) NOT NULL,
    calendar_name character varying(255) NOT NULL,
    calendar_timezone character varying(100) DEFAULT 'UTC'::character varying,
    color_hex character varying(30) DEFAULT '#3B82F6'::character varying,
    is_primary boolean DEFAULT false NOT NULL,
    is_selected boolean DEFAULT false NOT NULL,
    is_publish_target boolean DEFAULT false NOT NULL,
    sync_enabled boolean DEFAULT true NOT NULL,
    is_visible boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: inbox_action_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inbox_action_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    inbox_action_id uuid NOT NULL,
    actor_user_id uuid,
    action_name character varying(50) NOT NULL,
    previous_status character varying(30),
    new_status character varying(30) NOT NULL,
    comment text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: inbox_actions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inbox_actions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    inbox_item_id uuid,
    action_type character varying(50) DEFAULT 'REVIEW'::character varying NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    title character varying(255) NOT NULL,
    description text,
    assigned_to_user_id uuid NOT NULL,
    requested_by_user_id uuid,
    related_entity_type character varying(50),
    related_entity_id uuid,
    due_at timestamp with time zone,
    completed_at timestamp with time zone,
    completed_by_user_id uuid,
    decision_comment text,
    deleted_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: inbox_follows; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inbox_follows (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    entity_type character varying(50) NOT NULL,
    entity_id uuid NOT NULL,
    entity_title character varying(255),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: inbox_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inbox_items (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid,
    section character varying(50) NOT NULL,
    category character varying(50) NOT NULL,
    filter_type character varying(50) DEFAULT 'ALL'::character varying NOT NULL,
    item_type character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    subtitle character varying(255),
    quote text,
    description text,
    project_title character varying(255),
    project_id uuid,
    requester_name character varying(100),
    requester_initials character varying(10),
    supporting_doc_title character varying(255),
    supporting_doc_id uuid,
    due_date_str character varying(50),
    action_label character varying(100),
    action_url character varying(255),
    is_read boolean DEFAULT false NOT NULL,
    is_archived boolean DEFAULT false NOT NULL,
    is_snoozed boolean DEFAULT false NOT NULL,
    is_muted boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    event_id uuid,
    notification_type character varying(64) DEFAULT 'UPDATE'::character varying NOT NULL,
    structured_category character varying(32) DEFAULT 'SYSTEM'::character varying NOT NULL,
    inbox_section character varying(32) DEFAULT 'UPDATES'::character varying NOT NULL,
    actor_user_id uuid,
    entity_type character varying(50),
    entity_id uuid,
    thread_id uuid,
    inbox_action_id uuid,
    priority character varying(20) DEFAULT 'NORMAL'::character varying NOT NULL,
    read_at timestamp with time zone,
    archived_at timestamp with time zone,
    snoozed_until timestamp with time zone
);


--
-- Name: inbox_mutes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inbox_mutes (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    thread_id uuid NOT NULL,
    thread_title character varying(255),
    entity_type character varying(50),
    entity_id uuid,
    muted_until timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: inbox_preferences; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inbox_preferences (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    notify_mentions boolean DEFAULT true NOT NULL,
    notify_assignments boolean DEFAULT true NOT NULL,
    notify_decisions boolean DEFAULT true NOT NULL,
    notify_approvals boolean DEFAULT true NOT NULL,
    muted_threads text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    notify_tasks boolean DEFAULT true NOT NULL,
    notify_projects boolean DEFAULT true NOT NULL,
    notify_comments boolean DEFAULT true NOT NULL,
    notify_teams boolean DEFAULT true NOT NULL,
    notify_departments boolean DEFAULT true NOT NULL,
    notify_employees boolean DEFAULT true NOT NULL,
    notify_documents boolean DEFAULT true NOT NULL,
    notify_system boolean DEFAULT true NOT NULL,
    in_app_enabled boolean DEFAULT true NOT NULL,
    email_enabled boolean DEFAULT false NOT NULL,
    push_enabled boolean DEFAULT false NOT NULL,
    digest_frequency character varying(30) DEFAULT 'IMMEDIATE'::character varying NOT NULL,
    dnd_enabled boolean DEFAULT false NOT NULL,
    dnd_start character varying(10) DEFAULT '22:00'::character varying NOT NULL,
    dnd_end character varying(10) DEFAULT '08:00'::character varying NOT NULL,
    working_hours_only boolean DEFAULT false NOT NULL,
    working_hours_start character varying(10) DEFAULT '09:00'::character varying NOT NULL,
    working_hours_end character varying(10) DEFAULT '18:00'::character varying NOT NULL,
    timezone character varying(64) DEFAULT 'UTC'::character varying NOT NULL,
    sound_enabled boolean DEFAULT true NOT NULL,
    notify_deadlines boolean DEFAULT true NOT NULL,
    notify_milestones boolean DEFAULT true NOT NULL,
    notify_calendar boolean DEFAULT true NOT NULL,
    notify_owner_deadlines boolean DEFAULT true NOT NULL,
    notify_lead_deadlines boolean DEFAULT true NOT NULL
);


--
-- Name: invitations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invitations (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    email character varying(255) NOT NULL,
    first_name character varying(100),
    last_name character varying(100),
    job_title character varying(150),
    employment_type character varying(50) DEFAULT 'Full-time'::character varying NOT NULL,
    department_id uuid,
    team_id uuid,
    org_role character varying(30) DEFAULT 'MEMBER'::character varying NOT NULL,
    invitation_message text,
    token character varying(128),
    status character varying(30) DEFAULT 'INVITED'::character varying NOT NULL,
    invited_by_id uuid,
    accepted_user_id uuid,
    expires_at timestamp with time zone,
    accepted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    reporting_manager_id uuid,
    role_id uuid,
    scope_type character varying(30) DEFAULT 'PERSONAL'::character varying NOT NULL,
    joining_date date,
    sent_at timestamp with time zone,
    last_resent_at timestamp with time zone,
    revoked_at timestamp with time zone,
    revoked_by_id uuid,
    revoke_reason character varying(500),
    declined_at timestamp with time zone,
    delivery_status character varying(20) DEFAULT 'QUEUED'::character varying NOT NULL,
    delivery_error character varying(500),
    CONSTRAINT chk_invitation_org_role CHECK (((org_role)::text = ANY ((ARRAY['OWNER'::character varying, 'ADMIN'::character varying, 'MANAGER'::character varying, 'MEMBER'::character varying])::text[]))),
    CONSTRAINT chk_invitation_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'INVITED'::character varying, 'PENDING_VERIFICATION'::character varying, 'ACCEPTED'::character varying, 'EXPIRED'::character varying, 'CANCELLED'::character varying, 'REVOKED'::character varying, 'DECLINED'::character varying])::text[]))),
    CONSTRAINT invitations_delivery_status_check CHECK (((delivery_status)::text = ANY ((ARRAY['QUEUED'::character varying, 'SENT'::character varying, 'DELIVERED'::character varying, 'BOUNCED'::character varying, 'FAILED'::character varying])::text[])))
);


--
-- Name: legal_acceptances; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.legal_acceptances (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    terms_accepted boolean DEFAULT true NOT NULL,
    privacy_accepted boolean DEFAULT true NOT NULL,
    authorized_to_register boolean DEFAULT true NOT NULL,
    terms_version character varying(50) DEFAULT 'v1.0'::character varying NOT NULL,
    privacy_version character varying(50) DEFAULT 'v1.0'::character varying NOT NULL,
    accepted_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: manager_scope_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.manager_scope_assignments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    employee_id uuid,
    scope_type character varying(30) NOT NULL,
    department_id uuid,
    team_id uuid,
    project_id uuid,
    can_manage_work boolean DEFAULT true NOT NULL,
    can_approve_requests boolean DEFAULT false NOT NULL,
    can_view_attendance boolean DEFAULT false NOT NULL,
    active boolean DEFAULT true NOT NULL,
    assigned_by_id uuid,
    revoked_by_id uuid,
    effective_from timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    revoked_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_mgr_scope_target CHECK (((((scope_type)::text = 'ORGANIZATION'::text) AND (department_id IS NULL) AND (team_id IS NULL) AND (project_id IS NULL)) OR (((scope_type)::text = 'DEPARTMENT'::text) AND (department_id IS NOT NULL) AND (team_id IS NULL) AND (project_id IS NULL)) OR (((scope_type)::text = 'TEAM'::text) AND (team_id IS NOT NULL) AND (department_id IS NULL) AND (project_id IS NULL)) OR (((scope_type)::text = 'PROJECT'::text) AND (project_id IS NOT NULL) AND (department_id IS NULL) AND (team_id IS NULL)))),
    CONSTRAINT manager_scope_assignments_scope_type_check CHECK (((scope_type)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'DEPARTMENT'::character varying, 'TEAM'::character varying, 'PROJECT'::character varying])::text[])))
);


--
-- Name: meeting_activity; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_activity (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    actor_user_id uuid,
    activity_type character varying(60) NOT NULL,
    description text NOT NULL,
    metadata_json text DEFAULT '{}'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: meeting_agenda_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_agenda_items (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    description text,
    sort_order integer DEFAULT 0 NOT NULL,
    completed boolean DEFAULT false NOT NULL,
    decision_text text,
    linked_task_id uuid,
    owner_user_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: meeting_attachments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_attachments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    uploaded_by_user_id uuid NOT NULL,
    comment_id uuid,
    visibility character varying(20) DEFAULT 'PUBLIC'::character varying NOT NULL,
    original_file_name character varying(255) NOT NULL,
    stored_path text NOT NULL,
    content_type character varying(150) NOT NULL,
    file_size bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_matt_visibility CHECK (((visibility)::text = ANY ((ARRAY['PUBLIC'::character varying, 'PRIVATE'::character varying])::text[])))
);


--
-- Name: meeting_comment_recipients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_comment_recipients (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    comment_id uuid NOT NULL,
    recipient_user_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: meeting_comments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_comments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    author_user_id uuid NOT NULL,
    parent_comment_id uuid,
    comment_type character varying(20) NOT NULL,
    content text NOT NULL,
    mentions_json text DEFAULT '[]'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    edited_at timestamp with time zone,
    deleted_at timestamp with time zone,
    CONSTRAINT chk_mc_type CHECK (((comment_type)::text = ANY ((ARRAY['PUBLIC'::character varying, 'PRIVATE'::character varying])::text[])))
);


--
-- Name: meeting_invitation_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_invitation_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    participant_id uuid,
    target_user_id uuid,
    actor_user_id uuid NOT NULL,
    previous_status character varying(40),
    new_status character varying(40) NOT NULL,
    reason text,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: meeting_mentions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_mentions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    mentioned_user_id uuid NOT NULL,
    mentioned_by_user_id uuid NOT NULL,
    source_type character varying(40) NOT NULL,
    source_record_id uuid,
    display_name character varying(150),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_mm_source CHECK (((source_type)::text = ANY ((ARRAY['DESCRIPTION'::character varying, 'AGENDA'::character varying, 'COMMENT'::character varying])::text[])))
);


--
-- Name: meeting_participants; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_participants (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    user_id uuid NOT NULL,
    participant_role character varying(30) DEFAULT 'REQUIRED'::character varying NOT NULL,
    response_status character varying(40) DEFAULT 'PENDING'::character varying NOT NULL,
    response_message text,
    invited_by_user_id uuid,
    invited_at timestamp with time zone DEFAULT now() NOT NULL,
    responded_at timestamp with time zone,
    removed_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT chk_mp_role CHECK (((participant_role)::text = ANY ((ARRAY['ORGANIZER'::character varying, 'REQUIRED'::character varying, 'OPTIONAL'::character varying])::text[]))),
    CONSTRAINT chk_mp_status CHECK (((response_status)::text = ANY ((ARRAY['PENDING'::character varying, 'ACCEPTED'::character varying, 'REJECTED'::character varying, 'TENTATIVE'::character varying, 'RESCHEDULE_REQUESTED'::character varying, 'CANCELLED'::character varying, 'REMOVED'::character varying])::text[])))
);


--
-- Name: meeting_reminders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_reminders (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    user_id uuid NOT NULL,
    remind_at timestamp with time zone NOT NULL,
    sent_at timestamp with time zone,
    status character varying(30) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_mrem_status CHECK (((status)::text = ANY ((ARRAY['SCHEDULED'::character varying, 'SENT'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: meeting_reschedule_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meeting_reschedule_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    meeting_id uuid NOT NULL,
    participant_id uuid,
    requested_by_user_id uuid NOT NULL,
    proposed_date date NOT NULL,
    proposed_start_time character varying(16) NOT NULL,
    proposed_end_time character varying(16) NOT NULL,
    proposed_start_at timestamp with time zone NOT NULL,
    proposed_end_at timestamp with time zone NOT NULL,
    proposed_timezone character varying(100) NOT NULL,
    reason text NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    reviewed_by_user_id uuid,
    reviewed_at timestamp with time zone,
    review_note text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_mrr_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'DECLINED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT chk_mrr_time_order CHECK ((proposed_end_at > proposed_start_at))
);


--
-- Name: meetings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meetings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    calendar_event_id uuid,
    title character varying(255) NOT NULL,
    description text,
    description_mentions_json text DEFAULT '[]'::text NOT NULL,
    agenda_summary text,
    agenda_mentions_json text DEFAULT '[]'::text NOT NULL,
    meeting_type character varying(60) DEFAULT 'TEAM_SYNC'::character varying NOT NULL,
    organizer_user_id uuid NOT NULL,
    start_at timestamp with time zone NOT NULL,
    end_at timestamp with time zone NOT NULL,
    meeting_date date NOT NULL,
    start_time character varying(16) NOT NULL,
    end_time character varying(16) NOT NULL,
    timezone character varying(100) DEFAULT 'Asia/Kolkata'::character varying NOT NULL,
    location character varying(500),
    meeting_url character varying(500),
    status character varying(40) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    related_entity_type character varying(50),
    related_entity_id uuid,
    related_entity_title character varying(255),
    require_attendee_response boolean DEFAULT true NOT NULL,
    allow_public_comments boolean DEFAULT true NOT NULL,
    allow_private_comments boolean DEFAULT true NOT NULL,
    reminder_minutes integer DEFAULT 15 NOT NULL,
    is_personal boolean DEFAULT false NOT NULL,
    decision_summary text,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    cancelled_at timestamp with time zone,
    CONSTRAINT chk_meetings_reminder_nonneg CHECK ((reminder_minutes >= 0)),
    CONSTRAINT chk_meetings_status CHECK (((status)::text = ANY ((ARRAY['SCHEDULED'::character varying, 'CANCELLED'::character varying, 'COMPLETED'::character varying])::text[]))),
    CONSTRAINT chk_meetings_time_order CHECK ((end_at > start_at))
);


--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notifications (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    recipient_id uuid,
    section character varying(50) NOT NULL,
    category character varying(50) NOT NULL,
    filter_type character varying(50) DEFAULT 'ALL'::character varying NOT NULL,
    item_type character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    subtitle character varying(255),
    quote text,
    description text,
    project_title character varying(255),
    project_id uuid,
    requester_name character varying(100),
    requester_initials character varying(10),
    supporting_doc_title character varying(255),
    supporting_doc_id uuid,
    due_date_str character varying(50),
    action_label character varying(100),
    action_url character varying(255),
    is_read boolean DEFAULT false NOT NULL,
    is_archived boolean DEFAULT false NOT NULL,
    is_snoozed boolean DEFAULT false NOT NULL,
    is_muted boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);


--
-- Name: org_role_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.org_role_permissions (
    id uuid NOT NULL,
    role_id uuid NOT NULL,
    permission_code character varying(80) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: org_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.org_roles (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    code character varying(80) NOT NULL,
    name character varying(120) NOT NULL,
    description text NOT NULL,
    role_type character varying(20) DEFAULT 'CUSTOM'::character varying NOT NULL,
    access_level integer,
    access_scope character varying(30) DEFAULT 'PERSONAL'::character varying NOT NULL,
    is_protected boolean DEFAULT false NOT NULL,
    color_hex character varying(20) DEFAULT '#DDF247'::character varying,
    icon_name character varying(40) DEFAULT 'shield'::character varying,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_by_user_id uuid,
    updated_by_user_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    archived_at timestamp with time zone,
    operational_tier_type character varying(20) DEFAULT 'PREDEFINED'::character varying NOT NULL,
    custom_tier_id uuid,
    custom_tier_name character varying(100),
    custom_tier_description character varying(500),
    reference_level character varying(10),
    hierarchy_position character varying(120),
    CONSTRAINT org_roles_access_level_check CHECK (((access_level >= 1) AND (access_level <= 5))),
    CONSTRAINT org_roles_access_scope_check CHECK (((access_scope)::text = ANY ((ARRAY['PERSONAL'::character varying, 'ASSIGNED_TEAM'::character varying, 'DEPARTMENT'::character varying, 'ASSIGNED_PROJECTS'::character varying, 'ORGANIZATION'::character varying])::text[]))),
    CONSTRAINT org_roles_operational_tier_type_check CHECK (((operational_tier_type)::text = ANY ((ARRAY['PREDEFINED'::character varying, 'CUSTOM'::character varying])::text[]))),
    CONSTRAINT org_roles_reference_level_check CHECK (((reference_level IS NULL) OR ((reference_level)::text = ANY ((ARRAY['L1'::character varying, 'L2'::character varying, 'L3'::character varying, 'L4'::character varying, 'L5'::character varying])::text[])))),
    CONSTRAINT org_roles_role_type_check CHECK (((role_type)::text = ANY ((ARRAY['SYSTEM'::character varying, 'CUSTOM'::character varying])::text[]))),
    CONSTRAINT org_roles_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ARCHIVED'::character varying])::text[])))
);


--
-- Name: organization_addresses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.organization_addresses (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    country character varying(100) NOT NULL,
    registered_address character varying(255) NOT NULL,
    address_line2 character varying(255),
    city character varying(100) NOT NULL,
    state character varying(100),
    postal_code character varying(30),
    business_reg_number character varying(100),
    tax_id character varying(100),
    billing_same_as_registered boolean DEFAULT true NOT NULL,
    billing_address character varying(255),
    billing_address_line2 character varying(255),
    billing_city character varying(100),
    billing_state character varying(100),
    billing_postal_code character varying(30),
    billing_country character varying(100),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: organization_memberships; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.organization_memberships (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role character varying(30) NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: organizations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.organizations (
    id uuid NOT NULL,
    name character varying(150) NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    legal_name character varying(200),
    company_type character varying(100),
    industry character varying(100),
    industry_other character varying(150),
    company_size character varying(50),
    website_url character varying(255),
    year_established integer,
    logo_url text
);


--
-- Name: permission_definitions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.permission_definitions (
    id uuid NOT NULL,
    code character varying(80) NOT NULL,
    module_name character varying(60) NOT NULL,
    name character varying(120) NOT NULL,
    description text NOT NULL,
    risk_level character varying(20) DEFAULT 'LOW'::character varying NOT NULL,
    depends_on_code character varying(80),
    is_system_permission boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    CONSTRAINT permission_definitions_risk_level_check CHECK (((risk_level)::text = ANY ((ARRAY['LOW'::character varying, 'MEDIUM'::character varying, 'HIGH'::character varying, 'CRITICAL'::character varying])::text[])))
);


--
-- Name: personal_conversation_members; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_conversation_members (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    conversation_id uuid NOT NULL,
    user_id uuid NOT NULL,
    last_read_at timestamp with time zone,
    archived_at timestamp with time zone,
    deleted_at timestamp with time zone,
    muted_until timestamp with time zone,
    is_muted boolean DEFAULT false NOT NULL,
    unread_marked boolean DEFAULT false NOT NULL,
    joined_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: personal_conversations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_conversations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    created_by_user_id uuid NOT NULL,
    subject character varying(255) NOT NULL,
    conversation_type character varying(30) DEFAULT 'DIRECT'::character varying NOT NULL,
    related_entity_type character varying(50),
    related_entity_id uuid,
    related_entity_title character varying(255),
    last_message_preview text,
    last_sender_user_id uuid,
    last_activity_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: personal_message_attachments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_message_attachments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    conversation_id uuid NOT NULL,
    message_id uuid NOT NULL,
    uploaded_by_user_id uuid NOT NULL,
    file_name character varying(255) NOT NULL,
    content_type character varying(150) NOT NULL,
    file_size bigint NOT NULL,
    storage_path character varying(500) NOT NULL,
    download_url character varying(500) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: personal_message_request_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_message_request_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    request_id uuid NOT NULL,
    actor_user_id uuid,
    previous_status character varying(30),
    new_status character varying(30) NOT NULL,
    comment text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: personal_message_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_message_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    conversation_id uuid NOT NULL,
    message_id uuid NOT NULL,
    inbox_action_id uuid,
    assigned_to_user_id uuid NOT NULL,
    requested_by_user_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    description text,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    priority character varying(20) DEFAULT 'NORMAL'::character varying NOT NULL,
    due_at timestamp with time zone,
    completed_at timestamp with time zone,
    completed_by_user_id uuid,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: personal_messages; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_messages (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    conversation_id uuid NOT NULL,
    sender_user_id uuid NOT NULL,
    subject character varying(255) NOT NULL,
    message_body text NOT NULL,
    message_type character varying(30) DEFAULT 'MESSAGE'::character varying NOT NULL,
    related_entity_type character varying(50),
    related_entity_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    edited_at timestamp with time zone
);


--
-- Name: platform_support_grants; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.platform_support_grants (
    id uuid NOT NULL,
    platform_user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    granted_by_user_id uuid NOT NULL,
    reason text NOT NULL,
    active boolean DEFAULT true NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone,
    revoked_by_user_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: profile_share_cards; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.profile_share_cards (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    card_image_storage_key character varying(300) NOT NULL,
    card_pdf_storage_key character varying(300) NOT NULL,
    selected_fields text NOT NULL,
    design_template character varying(40) DEFAULT 'BRICK_LIME'::character varying NOT NULL,
    profile_snapshot text NOT NULL,
    qr_target_url character varying(500),
    generated_at timestamp with time zone DEFAULT now() NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT profile_share_cards_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'DELETED'::character varying])::text[])))
);


--
-- Name: profile_share_documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.profile_share_documents (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    document_type character varying(40) DEFAULT 'DETAILED_PROFILE_PDF'::character varying NOT NULL,
    document_title character varying(180) NOT NULL,
    theme character varying(40) DEFAULT 'EXECUTIVE_LIGHT'::character varying NOT NULL,
    page_format character varying(20) DEFAULT 'A4'::character varying NOT NULL,
    file_storage_key character varying(300) NOT NULL,
    file_size_bytes bigint DEFAULT 0 NOT NULL,
    selected_fields text NOT NULL,
    profile_snapshot text NOT NULL,
    generated_at timestamp with time zone DEFAULT now() NOT NULL,
    generated_by uuid,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT profile_share_documents_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'DELETED'::character varying])::text[])))
);


--
-- Name: profile_share_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.profile_share_history (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    share_link_id uuid,
    document_id uuid,
    card_id uuid,
    shared_item_type character varying(40) NOT NULL,
    share_method character varying(40) NOT NULL,
    recipient_summary character varying(300),
    expiry_at timestamp with time zone,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    details text,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: profile_share_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.profile_share_links (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    share_token_hash character varying(128) NOT NULL,
    share_token_preview character varying(24),
    document_id uuid,
    card_id uuid,
    access_type character varying(30) DEFAULT 'ANYONE_WITH_LINK'::character varying NOT NULL,
    expiry_at timestamp with time zone NOT NULL,
    password_hash character varying(255),
    allow_download boolean DEFAULT true NOT NULL,
    profile_mode character varying(20) DEFAULT 'SNAPSHOT'::character varying NOT NULL,
    selected_doc_fields text,
    selected_card_fields text,
    snapshot_json text NOT NULL,
    open_count integer DEFAULT 0 NOT NULL,
    download_count integer DEFAULT 0 NOT NULL,
    first_opened_at timestamp with time zone,
    last_opened_at timestamp with time zone,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    revoked_at timestamp with time zone,
    revoked_by uuid,
    CONSTRAINT profile_share_links_access_type_check CHECK (((access_type)::text = ANY ((ARRAY['ANYONE_WITH_LINK'::character varying, 'SPECIFIC_RECIPIENTS'::character varying])::text[]))),
    CONSTRAINT profile_share_links_profile_mode_check CHECK (((profile_mode)::text = ANY ((ARRAY['SNAPSHOT'::character varying, 'LIVE'::character varying])::text[]))),
    CONSTRAINT profile_share_links_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'REVOKED'::character varying, 'EXPIRED'::character varying])::text[])))
);


--
-- Name: profile_share_preferences; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.profile_share_preferences (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    default_doc_fields text NOT NULL,
    default_card_fields text NOT NULL,
    default_doc_theme character varying(40) DEFAULT 'EXECUTIVE_LIGHT'::character varying NOT NULL,
    default_card_theme character varying(40) DEFAULT 'BRICK_LIME'::character varying NOT NULL,
    default_page_format character varying(20) DEFAULT 'A4'::character varying NOT NULL,
    default_allow_download boolean DEFAULT true NOT NULL,
    default_profile_mode character varying(20) DEFAULT 'SNAPSHOT'::character varying NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: profile_share_recipients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.profile_share_recipients (
    id uuid NOT NULL,
    share_link_id uuid NOT NULL,
    recipient_email character varying(255) NOT NULL,
    recipient_name character varying(150),
    invite_message text,
    delivered_via character varying(30) DEFAULT 'LINK'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: project_access_grants; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_access_grants (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    grantee_type character varying(20) NOT NULL,
    grantee_id uuid NOT NULL,
    access_scope character varying(30) DEFAULT 'LIMITED_COLLABORATION'::character varying NOT NULL,
    permission_level character varying(30) DEFAULT 'CONTRIBUTOR'::character varying NOT NULL,
    permission_set_id uuid,
    granted_by_id uuid,
    reason text,
    valid_from timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    valid_until timestamp with time zone,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    revoked_at timestamp with time zone,
    revoked_by_id uuid
);


--
-- Name: project_activity_comments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_activity_comments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    activity_event_id uuid NOT NULL,
    author_user_id uuid NOT NULL,
    body text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_activity_mentions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_activity_mentions (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    activity_event_id uuid NOT NULL,
    mentioned_user_id uuid NOT NULL,
    is_read boolean DEFAULT false NOT NULL,
    read_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_activity_reads; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_activity_reads (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    activity_event_id uuid NOT NULL,
    user_id uuid NOT NULL,
    read_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_decisions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_decisions (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    decision_code character varying(50),
    title character varying(255) NOT NULL,
    sub_title character varying(255),
    description text,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    due_date date,
    decider_id uuid,
    action_url character varying(255),
    action_label character varying(100),
    indicator_color character varying(30) DEFAULT 'amber'::character varying,
    decided_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_document_access; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_document_access (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    document_id uuid NOT NULL,
    grant_id uuid,
    grantee_type character varying(20) NOT NULL,
    grantee_id uuid NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    granted_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    revoked_at timestamp with time zone
);


--
-- Name: project_document_collaborators; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_document_collaborators (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    document_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role character varying(30) DEFAULT 'COLLABORATOR'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_documents (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid,
    doc_number character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    category character varying(50) DEFAULT 'Meeting Notes'::character varying NOT NULL,
    category_key character varying(30) DEFAULT 'Notes'::character varying NOT NULL,
    file_type character varying(30) DEFAULT 'DOC'::character varying NOT NULL,
    file_size character varying(50),
    file_url character varying(500),
    content text,
    author_id uuid,
    is_pinned boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_health_configs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_health_configs (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    task_weight integer DEFAULT 25 NOT NULL,
    schedule_weight integer DEFAULT 25 NOT NULL,
    overdue_weight integer DEFAULT 20 NOT NULL,
    blocker_weight integer DEFAULT 15 NOT NULL,
    milestone_weight integer DEFAULT 10 NOT NULL,
    activity_weight integer DEFAULT 5 NOT NULL,
    inactivity_warning_days integer DEFAULT 3 NOT NULL,
    inactivity_risk_days integer DEFAULT 7 NOT NULL,
    inactivity_critical_days integer DEFAULT 14 NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_phc_weights_sum CHECK (((((((task_weight + schedule_weight) + overdue_weight) + blocker_weight) + milestone_weight) + activity_weight) = 100))
);


--
-- Name: project_health_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_health_history (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    previous_score integer,
    new_score integer NOT NULL,
    previous_status character varying(30),
    new_status character varying(30) NOT NULL,
    reason text,
    calculated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: project_health_risks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_health_risks (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    risk_type character varying(60) NOT NULL,
    severity character varying(20) NOT NULL,
    source_entity_type character varying(40) NOT NULL,
    source_entity_id uuid,
    title character varying(200) NOT NULL,
    description text NOT NULL,
    recommendation text,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    detected_at timestamp with time zone DEFAULT now() NOT NULL,
    resolved_at timestamp with time zone
);


--
-- Name: project_health_snapshots; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_health_snapshots (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    health_score integer NOT NULL,
    health_status character varying(30) NOT NULL,
    task_score double precision DEFAULT 0 NOT NULL,
    schedule_score double precision DEFAULT 0 NOT NULL,
    overdue_score double precision DEFAULT 0 NOT NULL,
    blocker_score double precision DEFAULT 0 NOT NULL,
    milestone_score double precision DEFAULT 0 NOT NULL,
    activity_score double precision DEFAULT 0 NOT NULL,
    task_completion_pct double precision DEFAULT 0 NOT NULL,
    schedule_performance_pct double precision DEFAULT 0 NOT NULL,
    open_blockers_count integer DEFAULT 0 NOT NULL,
    overdue_tasks_count integer DEFAULT 0 NOT NULL,
    calculation_version character varying(30) DEFAULT '1.0'::character varying NOT NULL,
    calculated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: project_members; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_members (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role character varying(50) DEFAULT 'CONTRIBUTOR'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    source_type character varying(30) DEFAULT 'EXPLICIT'::character varying NOT NULL,
    granted_by_id uuid,
    revoked_at timestamp with time zone
);


--
-- Name: project_milestones; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_milestones (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    seq_num integer NOT NULL,
    code character varying(20) NOT NULL,
    name character varying(150) NOT NULL,
    description text,
    status character varying(30) DEFAULT 'UPCOMING'::character varying NOT NULL,
    status_label character varying(50),
    due_date date,
    completed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    planned_start_date date,
    priority character varying(20) DEFAULT 'MEDIUM'::character varying NOT NULL,
    weight double precision DEFAULT 1.0 NOT NULL
);


--
-- Name: project_specifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_specifications (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    objectives text,
    deliverables text,
    success_criteria text,
    client_name character varying(150),
    focus_area character varying(255),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_status_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_status_history (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    old_status character varying(30),
    new_status character varying(30) NOT NULL,
    changed_by_user_id uuid,
    change_reason text,
    changed_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: project_task_access; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_task_access (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    task_id uuid NOT NULL,
    grant_id uuid,
    grantee_type character varying(20) NOT NULL,
    grantee_id uuid NOT NULL,
    can_edit boolean DEFAULT true NOT NULL,
    can_comment boolean DEFAULT true NOT NULL,
    can_view_attachments boolean DEFAULT true NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    granted_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    revoked_at timestamp with time zone
);


--
-- Name: project_team_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_team_assignments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    team_id uuid NOT NULL,
    is_primary boolean DEFAULT false NOT NULL,
    assigned_by_id uuid,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: projects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.projects (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    description text,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    owner_id uuid,
    start_date date,
    due_date date,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    health character varying(30) DEFAULT 'ON_TRACK'::character varying NOT NULL,
    priority character varying(30) DEFAULT 'MEDIUM'::character varying NOT NULL,
    project_type character varying(100) DEFAULT 'General'::character varying,
    project_code character varying(50),
    team_id uuid,
    team_name character varying(150),
    team_lead_id uuid,
    cover_image_url character varying(500),
    client_name character varying(200),
    goals text,
    deliverables text,
    progress integer DEFAULT 0,
    created_by_id uuid,
    department_id uuid,
    completed_at timestamp with time zone,
    visibility_scope character varying(40) DEFAULT 'TEAM_RESTRICTED'::character varying NOT NULL,
    access_policy character varying(60) DEFAULT 'ASSIGNED_TEAM_AND_MANAGEMENT'::character varying NOT NULL
);


--
-- Name: reporting_relationships; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reporting_relationships (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    employee_user_id uuid NOT NULL,
    manager_user_id uuid NOT NULL,
    relationship_type character varying(30) DEFAULT 'DIRECT_MANAGER'::character varying NOT NULL,
    effective_from timestamp with time zone DEFAULT now() NOT NULL,
    effective_until timestamp with time zone,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT reporting_relationships_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ENDED'::character varying])::text[])))
);


--
-- Name: role_change_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role_change_history (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    role_id uuid NOT NULL,
    actor_user_id uuid,
    action_type character varying(30) NOT NULL,
    previous_summary text,
    new_summary text,
    permissions_added text,
    permissions_removed text,
    affected_user_count integer DEFAULT 0 NOT NULL,
    reason character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: role_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role_permissions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    role_category character varying(30) NOT NULL,
    role_code character varying(60) NOT NULL,
    role_name character varying(120) NOT NULL,
    role_description text,
    module_name character varying(60) NOT NULL,
    can_view boolean DEFAULT false NOT NULL,
    can_create boolean DEFAULT false NOT NULL,
    can_edit boolean DEFAULT false NOT NULL,
    can_delete boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT role_permissions_role_category_check CHECK (((role_category)::text = ANY ((ARRAY['ORGANIZATION'::character varying, 'DEPARTMENT'::character varying, 'TEAM'::character varying, 'PROJECT'::character varying])::text[])))
);


--
-- Name: role_scope_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role_scope_assignments (
    id uuid NOT NULL,
    role_id uuid NOT NULL,
    scope_type character varying(30) NOT NULL,
    scope_resource_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT role_scope_assignments_scope_type_check CHECK (((scope_type)::text = ANY ((ARRAY['PERSONAL'::character varying, 'ASSIGNED_TEAM'::character varying, 'DEPARTMENT'::character varying, 'ASSIGNED_PROJECTS'::character varying, 'ORGANIZATION'::character varying])::text[])))
);


--
-- Name: saved_searches; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.saved_searches (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    query character varying(500) NOT NULL,
    category character varying(60) DEFAULT 'ALL'::character varying NOT NULL,
    hit_count bigint DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: task_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.task_assignments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    task_id uuid NOT NULL,
    user_id uuid NOT NULL,
    assigned_by_id uuid,
    assigned_at timestamp with time zone DEFAULT now() NOT NULL,
    unassigned_at timestamp with time zone,
    is_active boolean DEFAULT true NOT NULL
);


--
-- Name: task_linked_documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.task_linked_documents (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    task_id uuid NOT NULL,
    document_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: task_status_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.task_status_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    task_id uuid NOT NULL,
    changed_by_user_id uuid,
    from_status character varying(30),
    to_status character varying(30) NOT NULL,
    is_reopen boolean DEFAULT false NOT NULL,
    note character varying(500),
    changed_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: task_subtasks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.task_subtasks (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    task_id uuid NOT NULL,
    title character varying(255) NOT NULL,
    is_completed boolean DEFAULT false NOT NULL,
    seq_num integer DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: tasks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tasks (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid,
    title character varying(255) NOT NULL,
    description text,
    assignee_id uuid,
    creator_id uuid NOT NULL,
    priority character varying(30) DEFAULT 'MEDIUM'::character varying NOT NULL,
    status character varying(30) DEFAULT 'TODO'::character varying NOT NULL,
    due_date date,
    completed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    milestone_id uuid,
    is_blocked boolean DEFAULT false NOT NULL,
    blocker_reason character varying(255),
    task_code character varying(50),
    subtasks_count integer DEFAULT 0 NOT NULL,
    kanban_column character varying(30) DEFAULT 'NOW'::character varying NOT NULL,
    column_order integer DEFAULT 0 NOT NULL,
    start_date date,
    started_at timestamp with time zone,
    estimated_hours double precision,
    progress_percent integer,
    approved_due_date_extension boolean DEFAULT false NOT NULL
);


--
-- Name: team_activity; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.team_activity (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    team_id uuid NOT NULL,
    actor_user_id uuid,
    actor_name character varying(150) NOT NULL,
    action_type character varying(80) NOT NULL,
    summary character varying(500) NOT NULL,
    metadata_json text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: team_lead_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.team_lead_assignments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    team_id uuid NOT NULL,
    lead_employee_id uuid NOT NULL,
    role_type character varying(50) NOT NULL,
    assigned_by_id uuid,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    ended_at timestamp with time zone,
    ended_by_id uuid,
    change_reason character varying(500)
);


--
-- Name: team_members; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.team_members (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    team_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    member_role character varying(100) DEFAULT 'Member'::character varying NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    joined_date date DEFAULT CURRENT_DATE NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    added_by_id uuid,
    left_at timestamp with time zone,
    removed_by_id uuid,
    CONSTRAINT chk_team_members_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'REMOVED'::character varying])::text[])))
);


--
-- Name: team_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.team_permissions (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    team_id uuid NOT NULL,
    permission_key character varying(100) NOT NULL,
    permission_value character varying(100) DEFAULT 'ENABLED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: team_transfers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.team_transfers (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    team_id uuid NOT NULL,
    from_department_id uuid,
    to_department_id uuid NOT NULL,
    previous_lead_id uuid,
    new_lead_id uuid,
    cross_dept_lead_approved boolean DEFAULT false NOT NULL,
    consequences_json text,
    reason character varying(500),
    transferred_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: teams; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.teams (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    department_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    code character varying(50) NOT NULL,
    description text NOT NULL,
    category character varying(50),
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    logo_url text,
    team_lead_id uuid NOT NULL,
    assistant_team_lead_id uuid,
    reporting_manager_id uuid,
    visibility character varying(50) DEFAULT 'ORGANIZATION_WIDE'::character varying NOT NULL,
    created_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    icon character varying(80),
    archived_at timestamp with time zone,
    archived_by_id uuid,
    CONSTRAINT chk_teams_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ARCHIVED'::character varying, 'INACTIVE'::character varying])::text[]))),
    CONSTRAINT chk_teams_visibility CHECK (((visibility)::text = ANY ((ARRAY['ORGANIZATION_WIDE'::character varying, 'RESTRICTED'::character varying])::text[])))
);


--
-- Name: time_entries; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.time_entries (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    timesheet_id uuid,
    project_id uuid,
    task_id uuid,
    meeting_id uuid,
    activity_category character varying(30) DEFAULT 'TASK'::character varying NOT NULL,
    entry_date date NOT NULL,
    duration_minutes integer NOT NULL,
    billable boolean DEFAULT true NOT NULL,
    approval_status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    description character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_time_entries_approval CHECK (((approval_status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[]))),
    CONSTRAINT chk_time_entries_cat CHECK (((activity_category)::text = ANY ((ARRAY['PROJECT'::character varying, 'TASK'::character varying, 'MEETING'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_time_entries_duration CHECK (((duration_minutes > 0) AND (duration_minutes <= 1440)))
);


--
-- Name: timesheets; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.timesheets (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    period_start date NOT NULL,
    period_end date NOT NULL,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    total_minutes integer DEFAULT 0 NOT NULL,
    billable_minutes integer DEFAULT 0 NOT NULL,
    submitted_at timestamp with time zone,
    reviewed_at timestamp with time zone,
    reviewed_by_user_id uuid,
    notes character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_timesheets_period CHECK ((period_end >= period_start)),
    CONSTRAINT chk_timesheets_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[])))
);


--
-- Name: user_addresses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_addresses (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    street_address character varying(255),
    city character varying(100),
    state character varying(100),
    country character varying(100),
    postal_code character varying(30),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_certifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_certifications (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    name character varying(180) NOT NULL,
    issuing_organization character varying(180),
    credential_id character varying(120),
    credential_url character varying(500),
    issued_date date,
    expiry_date date,
    verification_status character varying(40) DEFAULT 'SELF_REPORTED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_education; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_education (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    institution character varying(180) NOT NULL,
    degree character varying(150),
    field_of_study character varying(150),
    start_year integer,
    end_year integer,
    description text,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_emergency_contacts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_emergency_contacts (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    contact_name character varying(150) NOT NULL,
    relationship character varying(80),
    phone_number character varying(50) NOT NULL,
    alternate_phone character varying(50),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_languages; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_languages (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    language_name character varying(80) NOT NULL,
    proficiency character varying(50) DEFAULT 'Conversational'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_login_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_login_events (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    session_id uuid,
    auth_event_key character varying(128) NOT NULL,
    event_type character varying(30) DEFAULT 'LOGIN_SUCCESS'::character varying NOT NULL,
    login_at timestamp with time zone NOT NULL,
    timezone_at_login character varying(80) NOT NULL,
    authentication_method character varying(30) DEFAULT 'PASSWORD'::character varying NOT NULL,
    device_type character varying(40),
    browser character varying(100),
    operating_system character varying(100),
    ip_address character varying(64),
    location_estimate character varying(150),
    user_agent character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_login_failures; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_login_failures (
    id uuid NOT NULL,
    organization_id uuid,
    user_id uuid,
    attempted_identifier_hash character varying(128) NOT NULL,
    attempted_at timestamp with time zone DEFAULT now() NOT NULL,
    failure_reason_code character varying(60) NOT NULL,
    authentication_method character varying(30) DEFAULT 'PASSWORD'::character varying NOT NULL,
    ip_address character varying(64),
    user_agent character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_permission_overrides; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_permission_overrides (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    module_name character varying(60) NOT NULL,
    effect character varying(20) DEFAULT 'GRANT'::character varying NOT NULL,
    can_view boolean,
    can_create boolean,
    can_edit boolean,
    can_delete boolean,
    reason text,
    granted_by_id uuid,
    revoked_by_id uuid,
    active boolean DEFAULT true NOT NULL,
    expires_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    scope_type character varying(30) DEFAULT 'BUSINESS_UNIT'::character varying NOT NULL,
    scope_id uuid,
    action_code character varying(40),
    CONSTRAINT user_permission_overrides_effect_check CHECK (((effect)::text = ANY ((ARRAY['GRANT'::character varying, 'REVOKE'::character varying])::text[])))
);


--
-- Name: user_pinned_projects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_pinned_projects (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    project_id uuid NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: user_preferences; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_preferences (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    theme character varying(20) DEFAULT 'system'::character varying NOT NULL,
    language character varying(40) DEFAULT 'English'::character varying NOT NULL,
    timezone character varying(80) DEFAULT 'Asia/Kolkata'::character varying NOT NULL,
    date_format character varying(30) DEFAULT 'DD/MM/YYYY'::character varying NOT NULL,
    time_format character varying(20) DEFAULT '12h'::character varying NOT NULL,
    first_day_of_week character varying(20) DEFAULT 'Monday'::character varying NOT NULL,
    calendar_view character varying(20) DEFAULT 'week'::character varying NOT NULL,
    default_calendar character varying(40) DEFAULT 'brick'::character varying NOT NULL,
    desktop_notifications boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_profiles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    job_title character varying(150),
    phone_number character varying(50),
    avatar_url text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    first_name character varying(100),
    middle_name character varying(100),
    last_name character varying(100),
    display_name character varying(150),
    date_of_birth date,
    gender character varying(50),
    personal_email character varying(255),
    alternate_phone character varying(50),
    bio text,
    recovery_email character varying(255),
    recovery_phone character varying(50),
    two_factor_enabled boolean DEFAULT false NOT NULL,
    last_password_changed_at timestamp with time zone,
    last_login_at timestamp with time zone,
    last_login_method character varying(30),
    login_tracking_started_at timestamp with time zone
);


--
-- Name: user_project_activity_cursors; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_project_activity_cursors (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    user_id uuid NOT NULL,
    last_viewed_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    last_viewed_activity_id uuid,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: user_role_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_role_assignments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    assigned_by_user_id uuid,
    assigned_at timestamp with time zone DEFAULT now() NOT NULL,
    effective_from timestamp with time zone DEFAULT now() NOT NULL,
    effective_until timestamp with time zone,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT user_role_assignments_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ENDED'::character varying])::text[])))
);


--
-- Name: user_security_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_security_events (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid,
    organization_id uuid,
    email character varying(255),
    event_type character varying(50) NOT NULL,
    device_name character varying(120),
    browser character varying(100),
    os_name character varying(100),
    ip_address character varying(64),
    location_estimate character varying(150),
    details character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_sessions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_sessions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    organization_id uuid,
    session_token_hash character varying(128) NOT NULL,
    device_name character varying(120),
    browser character varying(100),
    os_name character varying(100),
    ip_address character varying(64),
    location_estimate character varying(150),
    user_agent character varying(500),
    is_revoked boolean DEFAULT false NOT NULL,
    revoked_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    last_active_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone
);


--
-- Name: user_skills; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_skills (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    skill_name character varying(120) NOT NULL,
    proficiency_level character varying(40) DEFAULT 'INTERMEDIATE'::character varying NOT NULL,
    years_of_experience integer,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: user_work_experiences; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_work_experiences (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    company_name character varying(180) NOT NULL,
    job_title character varying(150) NOT NULL,
    location character varying(120),
    start_date date,
    end_date date,
    is_current boolean DEFAULT false NOT NULL,
    summary text,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    id uuid NOT NULL,
    full_name character varying(150) NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(255) NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    last_login_at timestamp with time zone,
    platform_admin boolean DEFAULT false NOT NULL
);


--
-- Name: workspace_integrations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workspace_integrations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    code character varying(50) NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(255),
    icon_letter character varying(10),
    is_connected boolean DEFAULT false NOT NULL,
    connection_details text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: workspace_role_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workspace_role_permissions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    role_code character varying(50) NOT NULL,
    role_name character varying(100) NOT NULL,
    role_description text,
    role_icon character varying(50) DEFAULT 'shield'::character varying NOT NULL,
    module_name character varying(50) NOT NULL,
    can_view boolean DEFAULT true NOT NULL,
    can_create boolean DEFAULT false NOT NULL,
    can_edit boolean DEFAULT false NOT NULL,
    can_delete boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: workspace_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workspace_roles (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description text,
    permissions_summary character varying(255),
    employee_count integer DEFAULT 0 NOT NULL,
    is_system boolean DEFAULT true NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: workspace_security_policies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workspace_security_policies (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    policy_key character varying(100) NOT NULL,
    title character varying(150) NOT NULL,
    description character varying(255),
    is_enabled boolean DEFAULT true NOT NULL,
    config_json text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: workspace_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workspace_settings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    organization_id uuid NOT NULL,
    workspace_name character varying(150) DEFAULT 'Acme Co.'::character varying NOT NULL,
    workspace_type character varying(100) DEFAULT 'Organisation workspace'::character varying NOT NULL,
    workspace_url character varying(255) DEFAULT 'acme.brick.app'::character varying NOT NULL,
    logo_initials character varying(10) DEFAULT 'AC'::character varying NOT NULL,
    timezone character varying(100) DEFAULT 'Asia/Kolkata (GMT+5:30)'::character varying NOT NULL,
    language character varying(50) DEFAULT 'English'::character varying NOT NULL,
    week_starts_on character varying(50) DEFAULT 'Monday'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    project_reminder_days character varying(64) DEFAULT '14,7,3,1,0'::character varying NOT NULL,
    task_reminder_days character varying(64) DEFAULT '3,1,0'::character varying NOT NULL,
    overdue_reminders_enabled boolean DEFAULT true NOT NULL,
    deadline_recipient_policy character varying(40) DEFAULT 'ASSIGNED_ONLY'::character varying NOT NULL,
    login_retention_days integer DEFAULT 365 NOT NULL
);


--
-- Name: access_levels access_levels_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.access_levels
    ADD CONSTRAINT access_levels_code_key UNIQUE (code);


--
-- Name: access_levels access_levels_hierarchy_order_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.access_levels
    ADD CONSTRAINT access_levels_hierarchy_order_key UNIQUE (hierarchy_order);


--
-- Name: access_levels access_levels_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.access_levels
    ADD CONSTRAINT access_levels_pkey PRIMARY KEY (id);


--
-- Name: activity_events activity_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_events
    ADD CONSTRAINT activity_events_pkey PRIMARY KEY (id);


--
-- Name: attendance_records attendance_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT attendance_records_pkey PRIMARY KEY (id);


--
-- Name: audit_logs audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);


--
-- Name: calendar_commitments calendar_commitments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_commitments
    ADD CONSTRAINT calendar_commitments_pkey PRIMARY KEY (id);


--
-- Name: calendar_event_sync calendar_event_sync_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event_sync
    ADD CONSTRAINT calendar_event_sync_pkey PRIMARY KEY (id);


--
-- Name: calendar_events calendar_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT calendar_events_pkey PRIMARY KEY (id);


--
-- Name: calendar_integrations calendar_integrations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_integrations
    ADD CONSTRAINT calendar_integrations_pkey PRIMARY KEY (id);


--
-- Name: calendar_needs_scheduling calendar_needs_scheduling_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_needs_scheduling
    ADD CONSTRAINT calendar_needs_scheduling_pkey PRIMARY KEY (id);


--
-- Name: calendar_oauth_states calendar_oauth_states_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_oauth_states
    ADD CONSTRAINT calendar_oauth_states_pkey PRIMARY KEY (id);


--
-- Name: calendar_oauth_states calendar_oauth_states_state_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_oauth_states
    ADD CONSTRAINT calendar_oauth_states_state_token_key UNIQUE (state_token);


--
-- Name: calendar_provider_configs calendar_provider_configs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_provider_configs
    ADD CONSTRAINT calendar_provider_configs_pkey PRIMARY KEY (id);


--
-- Name: calendar_sources calendar_sources_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sources
    ADD CONSTRAINT calendar_sources_pkey PRIMARY KEY (id);


--
-- Name: calendar_sync_logs calendar_sync_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_logs
    ADD CONSTRAINT calendar_sync_logs_pkey PRIMARY KEY (id);


--
-- Name: calendar_sync_settings calendar_sync_settings_integration_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_settings
    ADD CONSTRAINT calendar_sync_settings_integration_id_key UNIQUE (integration_id);


--
-- Name: calendar_sync_settings calendar_sync_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_settings
    ADD CONSTRAINT calendar_sync_settings_pkey PRIMARY KEY (id);


--
-- Name: calendar_sync_state calendar_sync_state_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_state
    ADD CONSTRAINT calendar_sync_state_pkey PRIMARY KEY (id);


--
-- Name: calendar_team_availability calendar_team_availability_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_team_availability
    ADD CONSTRAINT calendar_team_availability_pkey PRIMARY KEY (id);


--
-- Name: custom_operational_tiers custom_operational_tiers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_operational_tiers
    ADD CONSTRAINT custom_operational_tiers_pkey PRIMARY KEY (id);


--
-- Name: daily_update_attachments daily_update_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_attachments
    ADD CONSTRAINT daily_update_attachments_pkey PRIMARY KEY (id);


--
-- Name: daily_update_blockers daily_update_blockers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_pkey PRIMARY KEY (id);


--
-- Name: daily_update_comments daily_update_comments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_comments
    ADD CONSTRAINT daily_update_comments_pkey PRIMARY KEY (id);


--
-- Name: daily_update_policies daily_update_policies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_policies
    ADD CONSTRAINT daily_update_policies_pkey PRIMARY KEY (id);


--
-- Name: daily_update_reminders daily_update_reminders_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reminders
    ADD CONSTRAINT daily_update_reminders_pkey PRIMARY KEY (id);


--
-- Name: daily_update_reviews daily_update_reviews_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reviews
    ADD CONSTRAINT daily_update_reviews_pkey PRIMARY KEY (id);


--
-- Name: daily_update_tasks daily_update_tasks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_tasks
    ADD CONSTRAINT daily_update_tasks_pkey PRIMARY KEY (id);


--
-- Name: daily_update_versions daily_update_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_versions
    ADD CONSTRAINT daily_update_versions_pkey PRIMARY KEY (id);


--
-- Name: daily_updates daily_updates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_updates
    ADD CONSTRAINT daily_updates_pkey PRIMARY KEY (id);


--
-- Name: deadline_reminders deadline_reminders_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deadline_reminders
    ADD CONSTRAINT deadline_reminders_pkey PRIMARY KEY (id);


--
-- Name: department_activity department_activity_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_activity
    ADD CONSTRAINT department_activity_pkey PRIMARY KEY (id);


--
-- Name: department_head_assignments department_head_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_head_assignments
    ADD CONSTRAINT department_head_assignments_pkey PRIMARY KEY (id);


--
-- Name: department_members department_members_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_members
    ADD CONSTRAINT department_members_pkey PRIMARY KEY (id);


--
-- Name: departments departments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_pkey PRIMARY KEY (id);


--
-- Name: email_verifications email_verifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.email_verifications
    ADD CONSTRAINT email_verifications_pkey PRIMARY KEY (id);


--
-- Name: employee_collaborations employee_collaborations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_collaborations
    ADD CONSTRAINT employee_collaborations_pkey PRIMARY KEY (id);


--
-- Name: employee_invitation_deliveries employee_invitation_deliveries_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_deliveries
    ADD CONSTRAINT employee_invitation_deliveries_pkey PRIMARY KEY (id);


--
-- Name: employee_invitation_events employee_invitation_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_events
    ADD CONSTRAINT employee_invitation_events_pkey PRIMARY KEY (id);


--
-- Name: employee_privacy_settings employee_privacy_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_privacy_settings
    ADD CONSTRAINT employee_privacy_settings_pkey PRIMARY KEY (id);


--
-- Name: employee_responsibilities employee_responsibilities_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_responsibilities
    ADD CONSTRAINT employee_responsibilities_pkey PRIMARY KEY (id);


--
-- Name: employee_shared_documents employee_shared_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shared_documents
    ADD CONSTRAINT employee_shared_documents_pkey PRIMARY KEY (id);


--
-- Name: employee_transfers employee_transfers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_pkey PRIMARY KEY (id);


--
-- Name: employees employees_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT employees_pkey PRIMARY KEY (id);


--
-- Name: external_calendars external_calendars_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_calendars
    ADD CONSTRAINT external_calendars_pkey PRIMARY KEY (id);


--
-- Name: inbox_action_history inbox_action_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_action_history
    ADD CONSTRAINT inbox_action_history_pkey PRIMARY KEY (id);


--
-- Name: inbox_actions inbox_actions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_actions
    ADD CONSTRAINT inbox_actions_pkey PRIMARY KEY (id);


--
-- Name: inbox_follows inbox_follows_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_follows
    ADD CONSTRAINT inbox_follows_pkey PRIMARY KEY (id);


--
-- Name: inbox_items inbox_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_items
    ADD CONSTRAINT inbox_items_pkey PRIMARY KEY (id);


--
-- Name: inbox_mutes inbox_mutes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_mutes
    ADD CONSTRAINT inbox_mutes_pkey PRIMARY KEY (id);


--
-- Name: inbox_preferences inbox_preferences_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_preferences
    ADD CONSTRAINT inbox_preferences_pkey PRIMARY KEY (id);


--
-- Name: invitations invitations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_pkey PRIMARY KEY (id);


--
-- Name: invitations invitations_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_token_key UNIQUE (token);


--
-- Name: legal_acceptances legal_acceptances_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT legal_acceptances_pkey PRIMARY KEY (id);


--
-- Name: manager_scope_assignments manager_scope_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_pkey PRIMARY KEY (id);


--
-- Name: meeting_activity meeting_activity_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_activity
    ADD CONSTRAINT meeting_activity_pkey PRIMARY KEY (id);


--
-- Name: meeting_agenda_items meeting_agenda_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_agenda_items
    ADD CONSTRAINT meeting_agenda_items_pkey PRIMARY KEY (id);


--
-- Name: meeting_attachments meeting_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_attachments
    ADD CONSTRAINT meeting_attachments_pkey PRIMARY KEY (id);


--
-- Name: meeting_comment_recipients meeting_comment_recipients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comment_recipients
    ADD CONSTRAINT meeting_comment_recipients_pkey PRIMARY KEY (id);


--
-- Name: meeting_comments meeting_comments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comments
    ADD CONSTRAINT meeting_comments_pkey PRIMARY KEY (id);


--
-- Name: meeting_invitation_history meeting_invitation_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_invitation_history
    ADD CONSTRAINT meeting_invitation_history_pkey PRIMARY KEY (id);


--
-- Name: meeting_mentions meeting_mentions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_mentions
    ADD CONSTRAINT meeting_mentions_pkey PRIMARY KEY (id);


--
-- Name: meeting_participants meeting_participants_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_participants
    ADD CONSTRAINT meeting_participants_pkey PRIMARY KEY (id);


--
-- Name: meeting_reminders meeting_reminders_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reminders
    ADD CONSTRAINT meeting_reminders_pkey PRIMARY KEY (id);


--
-- Name: meeting_reschedule_requests meeting_reschedule_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reschedule_requests
    ADD CONSTRAINT meeting_reschedule_requests_pkey PRIMARY KEY (id);


--
-- Name: meetings meetings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meetings
    ADD CONSTRAINT meetings_pkey PRIMARY KEY (id);


--
-- Name: notifications notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);


--
-- Name: org_role_permissions org_role_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_role_permissions
    ADD CONSTRAINT org_role_permissions_pkey PRIMARY KEY (id);


--
-- Name: org_roles org_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT org_roles_pkey PRIMARY KEY (id);


--
-- Name: organization_addresses organization_addresses_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_addresses
    ADD CONSTRAINT organization_addresses_pkey PRIMARY KEY (id);


--
-- Name: organization_memberships organization_memberships_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_memberships
    ADD CONSTRAINT organization_memberships_pkey PRIMARY KEY (id);


--
-- Name: organizations organizations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organizations
    ADD CONSTRAINT organizations_pkey PRIMARY KEY (id);


--
-- Name: permission_definitions permission_definitions_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_definitions
    ADD CONSTRAINT permission_definitions_code_key UNIQUE (code);


--
-- Name: permission_definitions permission_definitions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_definitions
    ADD CONSTRAINT permission_definitions_pkey PRIMARY KEY (id);


--
-- Name: personal_conversation_members personal_conversation_members_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversation_members
    ADD CONSTRAINT personal_conversation_members_pkey PRIMARY KEY (id);


--
-- Name: personal_conversations personal_conversations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversations
    ADD CONSTRAINT personal_conversations_pkey PRIMARY KEY (id);


--
-- Name: personal_message_attachments personal_message_attachments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_attachments
    ADD CONSTRAINT personal_message_attachments_pkey PRIMARY KEY (id);


--
-- Name: personal_message_request_history personal_message_request_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_request_history
    ADD CONSTRAINT personal_message_request_history_pkey PRIMARY KEY (id);


--
-- Name: personal_message_requests personal_message_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_pkey PRIMARY KEY (id);


--
-- Name: personal_messages personal_messages_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_messages
    ADD CONSTRAINT personal_messages_pkey PRIMARY KEY (id);


--
-- Name: platform_support_grants platform_support_grants_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_support_grants
    ADD CONSTRAINT platform_support_grants_pkey PRIMARY KEY (id);


--
-- Name: profile_share_cards profile_share_cards_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_cards
    ADD CONSTRAINT profile_share_cards_pkey PRIMARY KEY (id);


--
-- Name: profile_share_documents profile_share_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_documents
    ADD CONSTRAINT profile_share_documents_pkey PRIMARY KEY (id);


--
-- Name: profile_share_history profile_share_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_history
    ADD CONSTRAINT profile_share_history_pkey PRIMARY KEY (id);


--
-- Name: profile_share_links profile_share_links_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_pkey PRIMARY KEY (id);


--
-- Name: profile_share_links profile_share_links_share_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_share_token_hash_key UNIQUE (share_token_hash);


--
-- Name: profile_share_preferences profile_share_preferences_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_preferences
    ADD CONSTRAINT profile_share_preferences_pkey PRIMARY KEY (id);


--
-- Name: profile_share_recipients profile_share_recipients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_recipients
    ADD CONSTRAINT profile_share_recipients_pkey PRIMARY KEY (id);


--
-- Name: project_access_grants project_access_grants_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_access_grants
    ADD CONSTRAINT project_access_grants_pkey PRIMARY KEY (id);


--
-- Name: project_activity_comments project_activity_comments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_comments
    ADD CONSTRAINT project_activity_comments_pkey PRIMARY KEY (id);


--
-- Name: project_activity_mentions project_activity_mentions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_mentions
    ADD CONSTRAINT project_activity_mentions_pkey PRIMARY KEY (id);


--
-- Name: project_activity_reads project_activity_reads_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_reads
    ADD CONSTRAINT project_activity_reads_pkey PRIMARY KEY (id);


--
-- Name: project_decisions project_decisions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_decisions
    ADD CONSTRAINT project_decisions_pkey PRIMARY KEY (id);


--
-- Name: project_document_access project_document_access_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_access
    ADD CONSTRAINT project_document_access_pkey PRIMARY KEY (id);


--
-- Name: project_document_collaborators project_document_collaborators_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_collaborators
    ADD CONSTRAINT project_document_collaborators_pkey PRIMARY KEY (id);


--
-- Name: project_documents project_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_documents
    ADD CONSTRAINT project_documents_pkey PRIMARY KEY (id);


--
-- Name: project_health_configs project_health_configs_organization_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_configs
    ADD CONSTRAINT project_health_configs_organization_id_key UNIQUE (organization_id);


--
-- Name: project_health_configs project_health_configs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_configs
    ADD CONSTRAINT project_health_configs_pkey PRIMARY KEY (id);


--
-- Name: project_health_history project_health_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_history
    ADD CONSTRAINT project_health_history_pkey PRIMARY KEY (id);


--
-- Name: project_health_risks project_health_risks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_risks
    ADD CONSTRAINT project_health_risks_pkey PRIMARY KEY (id);


--
-- Name: project_health_snapshots project_health_snapshots_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_snapshots
    ADD CONSTRAINT project_health_snapshots_pkey PRIMARY KEY (id);


--
-- Name: project_members project_members_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_members
    ADD CONSTRAINT project_members_pkey PRIMARY KEY (id);


--
-- Name: project_milestones project_milestones_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_milestones
    ADD CONSTRAINT project_milestones_pkey PRIMARY KEY (id);


--
-- Name: project_specifications project_specifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_specifications
    ADD CONSTRAINT project_specifications_pkey PRIMARY KEY (id);


--
-- Name: project_status_history project_status_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_status_history
    ADD CONSTRAINT project_status_history_pkey PRIMARY KEY (id);


--
-- Name: project_task_access project_task_access_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_task_access
    ADD CONSTRAINT project_task_access_pkey PRIMARY KEY (id);


--
-- Name: project_team_assignments project_team_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_team_assignments
    ADD CONSTRAINT project_team_assignments_pkey PRIMARY KEY (id);


--
-- Name: projects projects_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT projects_pkey PRIMARY KEY (id);


--
-- Name: reporting_relationships reporting_relationships_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reporting_relationships
    ADD CONSTRAINT reporting_relationships_pkey PRIMARY KEY (id);


--
-- Name: role_change_history role_change_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_change_history
    ADD CONSTRAINT role_change_history_pkey PRIMARY KEY (id);


--
-- Name: role_permissions role_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT role_permissions_pkey PRIMARY KEY (id);


--
-- Name: role_scope_assignments role_scope_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_scope_assignments
    ADD CONSTRAINT role_scope_assignments_pkey PRIMARY KEY (id);


--
-- Name: saved_searches saved_searches_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.saved_searches
    ADD CONSTRAINT saved_searches_pkey PRIMARY KEY (id);


--
-- Name: task_assignments task_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_assignments
    ADD CONSTRAINT task_assignments_pkey PRIMARY KEY (id);


--
-- Name: task_linked_documents task_linked_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_linked_documents
    ADD CONSTRAINT task_linked_documents_pkey PRIMARY KEY (id);


--
-- Name: task_status_history task_status_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_status_history
    ADD CONSTRAINT task_status_history_pkey PRIMARY KEY (id);


--
-- Name: task_subtasks task_subtasks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_subtasks
    ADD CONSTRAINT task_subtasks_pkey PRIMARY KEY (id);


--
-- Name: tasks tasks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tasks
    ADD CONSTRAINT tasks_pkey PRIMARY KEY (id);


--
-- Name: team_activity team_activity_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_activity
    ADD CONSTRAINT team_activity_pkey PRIMARY KEY (id);


--
-- Name: team_lead_assignments team_lead_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_lead_assignments
    ADD CONSTRAINT team_lead_assignments_pkey PRIMARY KEY (id);


--
-- Name: team_members team_members_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_members
    ADD CONSTRAINT team_members_pkey PRIMARY KEY (id);


--
-- Name: team_permissions team_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_permissions
    ADD CONSTRAINT team_permissions_pkey PRIMARY KEY (id);


--
-- Name: team_transfers team_transfers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_pkey PRIMARY KEY (id);


--
-- Name: teams teams_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT teams_pkey PRIMARY KEY (id);


--
-- Name: time_entries time_entries_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_pkey PRIMARY KEY (id);


--
-- Name: timesheets timesheets_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timesheets
    ADD CONSTRAINT timesheets_pkey PRIMARY KEY (id);


--
-- Name: attendance_records uk_attendance_org_emp_date; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT uk_attendance_org_emp_date UNIQUE (organization_id, employee_id, attendance_date);


--
-- Name: calendar_event_sync uk_cal_event_sync_entity_cal; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event_sync
    ADD CONSTRAINT uk_cal_event_sync_entity_cal UNIQUE (integration_id, brick_entity_type, brick_entity_id, external_calendar_id);


--
-- Name: calendar_provider_configs uk_cal_provider_configs_org_provider; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_provider_configs
    ADD CONSTRAINT uk_cal_provider_configs_org_provider UNIQUE (organization_id, provider);


--
-- Name: calendar_sync_state uk_cal_sync_state_int_cal; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_state
    ADD CONSTRAINT uk_cal_sync_state_int_cal UNIQUE (integration_id, external_calendar_id);


--
-- Name: calendar_integrations uk_calendar_integrations_org_user_provider; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_integrations
    ADD CONSTRAINT uk_calendar_integrations_org_user_provider UNIQUE (organization_id, user_id, provider);


--
-- Name: custom_operational_tiers uk_custom_op_tiers_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_operational_tiers
    ADD CONSTRAINT uk_custom_op_tiers_org_name UNIQUE (organization_id, name);


--
-- Name: departments uk_departments_org_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT uk_departments_org_code UNIQUE (organization_id, department_code);


--
-- Name: departments uk_departments_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT uk_departments_org_name UNIQUE (organization_id, name);


--
-- Name: project_document_collaborators uk_doc_collab; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_collaborators
    ADD CONSTRAINT uk_doc_collab UNIQUE (document_id, user_id, role);


--
-- Name: employee_privacy_settings uk_emp_privacy_org_user; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_privacy_settings
    ADD CONSTRAINT uk_emp_privacy_org_user UNIQUE (organization_id, user_id);


--
-- Name: employees uk_employees_org_email; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT uk_employees_org_email UNIQUE (organization_id, email);


--
-- Name: external_calendars uk_external_calendars_int_ext_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_calendars
    ADD CONSTRAINT uk_external_calendars_int_ext_id UNIQUE (integration_id, external_calendar_id);


--
-- Name: organization_memberships uk_memberships_org_user; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_memberships
    ADD CONSTRAINT uk_memberships_org_user UNIQUE (organization_id, user_id);


--
-- Name: project_milestones uk_milestones_proj_seq; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_milestones
    ADD CONSTRAINT uk_milestones_proj_seq UNIQUE (project_id, seq_num);


--
-- Name: organization_addresses uk_org_addresses_org; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_addresses
    ADD CONSTRAINT uk_org_addresses_org UNIQUE (organization_id);


--
-- Name: workspace_role_permissions uk_org_role_module; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_role_permissions
    ADD CONSTRAINT uk_org_role_module UNIQUE (organization_id, role_code, module_name);


--
-- Name: org_role_permissions uk_org_role_perm_pair; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_role_permissions
    ADD CONSTRAINT uk_org_role_perm_pair UNIQUE (role_id, permission_code);


--
-- Name: org_roles uk_org_roles_org_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT uk_org_roles_org_code UNIQUE (organization_id, code);


--
-- Name: org_roles uk_org_roles_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT uk_org_roles_org_name UNIQUE (organization_id, name);


--
-- Name: profile_share_preferences uk_profile_share_pref_org_user; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_preferences
    ADD CONSTRAINT uk_profile_share_pref_org_user UNIQUE (organization_id, user_id);


--
-- Name: project_members uk_proj_members; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_members
    ADD CONSTRAINT uk_proj_members UNIQUE (project_id, user_id);


--
-- Name: project_specifications uk_proj_spec_project; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_specifications
    ADD CONSTRAINT uk_proj_spec_project UNIQUE (project_id);


--
-- Name: project_team_assignments uk_proj_team_assignment; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_team_assignments
    ADD CONSTRAINT uk_proj_team_assignment UNIQUE (project_id, team_id);


--
-- Name: role_permissions uk_role_perms_org_code_mod; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT uk_role_perms_org_code_mod UNIQUE (organization_id, role_code, module_name);


--
-- Name: task_linked_documents uk_task_linked_doc; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_linked_documents
    ADD CONSTRAINT uk_task_linked_doc UNIQUE (task_id, document_id);


--
-- Name: team_permissions uk_team_perms_team_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_permissions
    ADD CONSTRAINT uk_team_perms_team_key UNIQUE (team_id, permission_key);


--
-- Name: teams uk_teams_org_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT uk_teams_org_code UNIQUE (organization_id, code);


--
-- Name: teams uk_teams_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT uk_teams_org_name UNIQUE (organization_id, name);


--
-- Name: users uk_users_email; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT uk_users_email UNIQUE (email);


--
-- Name: workspace_integrations uk_workspace_integrations_org_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_integrations
    ADD CONSTRAINT uk_workspace_integrations_org_code UNIQUE (organization_id, code);


--
-- Name: workspace_roles uk_workspace_roles_org_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_roles
    ADD CONSTRAINT uk_workspace_roles_org_name UNIQUE (organization_id, name);


--
-- Name: workspace_security_policies uk_workspace_security_org_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_security_policies
    ADD CONSTRAINT uk_workspace_security_org_key UNIQUE (organization_id, policy_key);


--
-- Name: workspace_settings uk_workspace_settings_org; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_settings
    ADD CONSTRAINT uk_workspace_settings_org UNIQUE (organization_id);


--
-- Name: daily_update_versions uq_daily_update_version; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_versions
    ADD CONSTRAINT uq_daily_update_version UNIQUE (daily_update_id, version_number);


--
-- Name: deadline_reminders uq_deadline_reminders_active; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deadline_reminders
    ADD CONSTRAINT uq_deadline_reminders_active UNIQUE (organization_id, entity_type, entity_id, recipient_user_id, reminder_type, due_date_snapshot);


--
-- Name: inbox_follows uq_inbox_follows_org_user_entity; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_follows
    ADD CONSTRAINT uq_inbox_follows_org_user_entity UNIQUE (organization_id, user_id, entity_type, entity_id);


--
-- Name: inbox_mutes uq_inbox_mutes_org_user_thread; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_mutes
    ADD CONSTRAINT uq_inbox_mutes_org_user_thread UNIQUE (organization_id, user_id, thread_id);


--
-- Name: inbox_preferences uq_inbox_pref_user_org; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_preferences
    ADD CONSTRAINT uq_inbox_pref_user_org UNIQUE (user_id, organization_id);


--
-- Name: meeting_comment_recipients uq_meeting_comment_recipient; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comment_recipients
    ADD CONSTRAINT uq_meeting_comment_recipient UNIQUE (comment_id, recipient_user_id);


--
-- Name: meeting_reminders uq_meeting_reminder_user; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reminders
    ADD CONSTRAINT uq_meeting_reminder_user UNIQUE (meeting_id, user_id);


--
-- Name: personal_conversation_members uq_personal_conv_members_conv_user; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversation_members
    ADD CONSTRAINT uq_personal_conv_members_conv_user UNIQUE (conversation_id, user_id);


--
-- Name: project_activity_mentions uq_project_activity_mention; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_mentions
    ADD CONSTRAINT uq_project_activity_mention UNIQUE (activity_event_id, mentioned_user_id);


--
-- Name: project_activity_reads uq_project_activity_read; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_reads
    ADD CONSTRAINT uq_project_activity_read UNIQUE (activity_event_id, user_id);


--
-- Name: user_pinned_projects uq_user_pinned_project; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_pinned_projects
    ADD CONSTRAINT uq_user_pinned_project UNIQUE (user_id, project_id);


--
-- Name: user_project_activity_cursors uq_user_project_activity_cursor; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_project_activity_cursors
    ADD CONSTRAINT uq_user_project_activity_cursor UNIQUE (organization_id, project_id, user_id);


--
-- Name: user_addresses user_addresses_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_addresses
    ADD CONSTRAINT user_addresses_pkey PRIMARY KEY (id);


--
-- Name: user_addresses user_addresses_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_addresses
    ADD CONSTRAINT user_addresses_user_id_key UNIQUE (user_id);


--
-- Name: user_certifications user_certifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_certifications
    ADD CONSTRAINT user_certifications_pkey PRIMARY KEY (id);


--
-- Name: user_education user_education_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_education
    ADD CONSTRAINT user_education_pkey PRIMARY KEY (id);


--
-- Name: user_emergency_contacts user_emergency_contacts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_emergency_contacts
    ADD CONSTRAINT user_emergency_contacts_pkey PRIMARY KEY (id);


--
-- Name: user_emergency_contacts user_emergency_contacts_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_emergency_contacts
    ADD CONSTRAINT user_emergency_contacts_user_id_key UNIQUE (user_id);


--
-- Name: user_languages user_languages_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_languages
    ADD CONSTRAINT user_languages_pkey PRIMARY KEY (id);


--
-- Name: user_login_events user_login_events_auth_event_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_events
    ADD CONSTRAINT user_login_events_auth_event_key_key UNIQUE (auth_event_key);


--
-- Name: user_login_events user_login_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_events
    ADD CONSTRAINT user_login_events_pkey PRIMARY KEY (id);


--
-- Name: user_login_failures user_login_failures_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_failures
    ADD CONSTRAINT user_login_failures_pkey PRIMARY KEY (id);


--
-- Name: user_permission_overrides user_permission_overrides_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permission_overrides
    ADD CONSTRAINT user_permission_overrides_pkey PRIMARY KEY (id);


--
-- Name: user_pinned_projects user_pinned_projects_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_pinned_projects
    ADD CONSTRAINT user_pinned_projects_pkey PRIMARY KEY (id);


--
-- Name: user_preferences user_preferences_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_preferences
    ADD CONSTRAINT user_preferences_pkey PRIMARY KEY (id);


--
-- Name: user_preferences user_preferences_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_preferences
    ADD CONSTRAINT user_preferences_user_id_key UNIQUE (user_id);


--
-- Name: user_profiles user_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_profiles
    ADD CONSTRAINT user_profiles_pkey PRIMARY KEY (id);


--
-- Name: user_profiles user_profiles_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_profiles
    ADD CONSTRAINT user_profiles_user_id_key UNIQUE (user_id);


--
-- Name: user_project_activity_cursors user_project_activity_cursors_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_project_activity_cursors
    ADD CONSTRAINT user_project_activity_cursors_pkey PRIMARY KEY (id);


--
-- Name: user_role_assignments user_role_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_pkey PRIMARY KEY (id);


--
-- Name: user_security_events user_security_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_security_events
    ADD CONSTRAINT user_security_events_pkey PRIMARY KEY (id);


--
-- Name: user_sessions user_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_sessions
    ADD CONSTRAINT user_sessions_pkey PRIMARY KEY (id);


--
-- Name: user_sessions user_sessions_session_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_sessions
    ADD CONSTRAINT user_sessions_session_token_hash_key UNIQUE (session_token_hash);


--
-- Name: user_skills user_skills_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_skills
    ADD CONSTRAINT user_skills_pkey PRIMARY KEY (id);


--
-- Name: user_work_experiences user_work_experiences_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_work_experiences
    ADD CONSTRAINT user_work_experiences_pkey PRIMARY KEY (id);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: workspace_integrations workspace_integrations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_integrations
    ADD CONSTRAINT workspace_integrations_pkey PRIMARY KEY (id);


--
-- Name: workspace_role_permissions workspace_role_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_role_permissions
    ADD CONSTRAINT workspace_role_permissions_pkey PRIMARY KEY (id);


--
-- Name: workspace_roles workspace_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_roles
    ADD CONSTRAINT workspace_roles_pkey PRIMARY KEY (id);


--
-- Name: workspace_security_policies workspace_security_policies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_security_policies
    ADD CONSTRAINT workspace_security_policies_pkey PRIMARY KEY (id);


--
-- Name: workspace_settings workspace_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_settings
    ADD CONSTRAINT workspace_settings_pkey PRIMARY KEY (id);


--
-- Name: idx_activity_badge_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_activity_badge_time ON public.activity_events USING btree (organization_id, badge_type, event_timestamp DESC);


--
-- Name: idx_activity_events_org_proj_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_activity_events_org_proj_cat ON public.activity_events USING btree (organization_id, project_id, category);


--
-- Name: idx_activity_org_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_activity_org_cat ON public.activity_events USING btree (organization_id, category_key);


--
-- Name: idx_activity_org_proj_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_activity_org_proj_time ON public.activity_events USING btree (organization_id, project_id, event_timestamp DESC);


--
-- Name: idx_activity_org_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_activity_org_time ON public.activity_events USING btree (organization_id, event_timestamp DESC);


--
-- Name: idx_activity_proj_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_activity_proj_time ON public.activity_events USING btree (project_id, event_timestamp DESC);


--
-- Name: idx_attendance_org_date_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_attendance_org_date_status ON public.attendance_records USING btree (organization_id, attendance_date, status);


--
-- Name: idx_audit_logs_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_entity ON public.audit_logs USING btree (organization_id, entity_type, entity_id);


--
-- Name: idx_audit_logs_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_org ON public.audit_logs USING btree (organization_id, created_at DESC);


--
-- Name: idx_cal_event_sync_ext; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_event_sync_ext ON public.calendar_event_sync USING btree (integration_id, external_calendar_id, external_event_id);


--
-- Name: idx_cal_event_sync_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_event_sync_lookup ON public.calendar_event_sync USING btree (organization_id, brick_entity_type, brick_entity_id);


--
-- Name: idx_cal_integrations_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_integrations_org_user ON public.calendar_integrations USING btree (organization_id, user_id);


--
-- Name: idx_cal_integrations_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_integrations_status ON public.calendar_integrations USING btree (connection_status);


--
-- Name: idx_cal_oauth_states_token; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_oauth_states_token ON public.calendar_oauth_states USING btree (state_token);


--
-- Name: idx_cal_provider_configs_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_provider_configs_org ON public.calendar_provider_configs USING btree (organization_id);


--
-- Name: idx_cal_sync_logs_int; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_sync_logs_int ON public.calendar_sync_logs USING btree (integration_id, created_at DESC);


--
-- Name: idx_cal_sync_state_channel; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_sync_state_channel ON public.calendar_sync_state USING btree (channel_id);


--
-- Name: idx_calendar_commitments_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_commitments_org ON public.calendar_commitments USING btree (organization_id, display_order);


--
-- Name: idx_calendar_events_ext; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_events_ext ON public.calendar_events USING btree (organization_id, external_provider, external_event_id);


--
-- Name: idx_calendar_events_meeting; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_events_meeting ON public.calendar_events USING btree (meeting_id);


--
-- Name: idx_calendar_events_org_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_events_org_date ON public.calendar_events USING btree (organization_id, event_date);


--
-- Name: idx_calendar_events_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_events_user ON public.calendar_events USING btree (user_id);


--
-- Name: idx_calendar_needs_sched_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_needs_sched_org ON public.calendar_needs_scheduling USING btree (organization_id);


--
-- Name: idx_calendar_sources_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_sources_org ON public.calendar_sources USING btree (organization_id);


--
-- Name: idx_calendar_team_avail_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_calendar_team_avail_org ON public.calendar_team_availability USING btree (organization_id, display_order);


--
-- Name: idx_custom_op_tiers_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_custom_op_tiers_org ON public.custom_operational_tiers USING btree (organization_id, name);


--
-- Name: idx_daily_update_org_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_daily_update_org_date ON public.daily_updates USING btree (organization_id, update_date DESC);


--
-- Name: idx_daily_update_org_proj_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_daily_update_org_proj_date ON public.daily_updates USING btree (organization_id, project_id, update_date DESC);


--
-- Name: idx_daily_update_org_status_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_daily_update_org_status_date ON public.daily_updates USING btree (organization_id, status, update_date DESC);


--
-- Name: idx_daily_update_user_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_daily_update_user_date ON public.daily_updates USING btree (user_id, update_date DESC);


--
-- Name: idx_deadline_rem_due_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_deadline_rem_due_pending ON public.deadline_reminders USING btree (status, scheduled_at);


--
-- Name: idx_deadline_rem_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_deadline_rem_entity ON public.deadline_reminders USING btree (organization_id, entity_type, entity_id, status);


--
-- Name: idx_decisions_org_decider; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_decisions_org_decider ON public.project_decisions USING btree (organization_id, decider_id);


--
-- Name: idx_decisions_proj_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_decisions_proj_status ON public.project_decisions USING btree (project_id, status);


--
-- Name: idx_departments_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_departments_org ON public.departments USING btree (organization_id, sort_order);


--
-- Name: idx_departments_org_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_departments_org_category ON public.departments USING btree (organization_id, category);


--
-- Name: idx_departments_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_departments_org_status ON public.departments USING btree (organization_id, status);


--
-- Name: idx_departments_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_departments_parent ON public.departments USING btree (parent_department_id);


--
-- Name: idx_dept_activity_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_activity_dept ON public.department_activity USING btree (department_id, created_at DESC);


--
-- Name: idx_dept_activity_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_activity_org ON public.department_activity USING btree (organization_id, created_at DESC);


--
-- Name: idx_dept_head_assign_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_head_assign_dept ON public.department_head_assignments USING btree (department_id, assigned_at DESC);


--
-- Name: idx_dept_head_assign_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_head_assign_emp ON public.department_head_assignments USING btree (employee_id, is_active);


--
-- Name: idx_dept_members_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_members_dept ON public.department_members USING btree (department_id, membership_status);


--
-- Name: idx_dept_members_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_members_emp ON public.department_members USING btree (employee_id, membership_status);


--
-- Name: idx_dept_members_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_members_org ON public.department_members USING btree (organization_id);


--
-- Name: idx_doc_collab_doc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_collab_doc ON public.project_document_collaborators USING btree (document_id);


--
-- Name: idx_docs_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_docs_org ON public.project_documents USING btree (organization_id);


--
-- Name: idx_docs_org_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_docs_org_created ON public.project_documents USING btree (organization_id, created_at DESC);


--
-- Name: idx_docs_proj_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_docs_proj_cat ON public.project_documents USING btree (project_id, category_key);


--
-- Name: idx_du_attachments_update; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_attachments_update ON public.daily_update_attachments USING btree (daily_update_id);


--
-- Name: idx_du_blockers_org_proj_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_blockers_org_proj_status ON public.daily_update_blockers USING btree (organization_id, project_id, status);


--
-- Name: idx_du_blockers_update; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_blockers_update ON public.daily_update_blockers USING btree (daily_update_id);


--
-- Name: idx_du_comments_update; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_comments_update ON public.daily_update_comments USING btree (daily_update_id, created_at);


--
-- Name: idx_du_reviews_update; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_reviews_update ON public.daily_update_reviews USING btree (daily_update_id, created_at DESC);


--
-- Name: idx_du_tasks_task; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_tasks_task ON public.daily_update_tasks USING btree (task_id);


--
-- Name: idx_du_tasks_update; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_tasks_update ON public.daily_update_tasks USING btree (daily_update_id);


--
-- Name: idx_du_versions_update; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_du_versions_update ON public.daily_update_versions USING btree (daily_update_id, version_number DESC);


--
-- Name: idx_email_verif_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_email_verif_lookup ON public.email_verifications USING btree (email, verification_code);


--
-- Name: idx_emp_collab_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_collab_emp ON public.employee_collaborations USING btree (employee_id, sort_order);


--
-- Name: idx_emp_docs_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_docs_emp ON public.employee_shared_documents USING btree (employee_id, sort_order);


--
-- Name: idx_emp_inv_deliveries_inv; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_inv_deliveries_inv ON public.employee_invitation_deliveries USING btree (invitation_id, attempted_at DESC);


--
-- Name: idx_emp_inv_events_inv; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_inv_events_inv ON public.employee_invitation_events USING btree (invitation_id, created_at);


--
-- Name: idx_emp_privacy_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_privacy_org_user ON public.employee_privacy_settings USING btree (organization_id, user_id);


--
-- Name: idx_emp_resp_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_resp_emp ON public.employee_responsibilities USING btree (employee_id, sort_order);


--
-- Name: idx_emp_transfers_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_transfers_emp ON public.employee_transfers USING btree (employee_id, created_at DESC);


--
-- Name: idx_emp_transfers_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_emp_transfers_org ON public.employee_transfers USING btree (organization_id, created_at DESC);


--
-- Name: idx_employees_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_employees_dept ON public.employees USING btree (department_id);


--
-- Name: idx_employees_org_sort; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_employees_org_sort ON public.employees USING btree (organization_id, sort_order, created_at DESC);


--
-- Name: idx_external_calendars_int; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_external_calendars_int ON public.external_calendars USING btree (integration_id);


--
-- Name: idx_inbox_action_history_action; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_action_history_action ON public.inbox_action_history USING btree (inbox_action_id, created_at);


--
-- Name: idx_inbox_actions_assignee_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_actions_assignee_status ON public.inbox_actions USING btree (organization_id, assigned_to_user_id, status, deleted_at, due_at);


--
-- Name: idx_inbox_actions_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_actions_entity ON public.inbox_actions USING btree (organization_id, related_entity_type, related_entity_id, status);


--
-- Name: idx_inbox_follows_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_follows_entity ON public.inbox_follows USING btree (organization_id, entity_type, entity_id);


--
-- Name: idx_inbox_items_action; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_action ON public.inbox_items USING btree (inbox_action_id);


--
-- Name: idx_inbox_items_active_unread; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_active_unread ON public.inbox_items USING btree (organization_id, user_id, is_archived, is_snoozed, is_read, snoozed_until);


--
-- Name: idx_inbox_items_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_project ON public.inbox_items USING btree (project_id);


--
-- Name: idx_inbox_items_section_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_section_cat ON public.inbox_items USING btree (organization_id, user_id, inbox_section, structured_category, created_at DESC);


--
-- Name: idx_inbox_items_thread; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_thread ON public.inbox_items USING btree (organization_id, user_id, thread_id);


--
-- Name: idx_inbox_items_user_org_sec; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_user_org_sec ON public.inbox_items USING btree (organization_id, user_id, section, sort_order);


--
-- Name: idx_inbox_items_user_read; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inbox_items_user_read ON public.inbox_items USING btree (organization_id, user_id, is_read, is_archived);


--
-- Name: idx_invitations_expires_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_invitations_expires_pending ON public.invitations USING btree (expires_at) WHERE ((status)::text = ANY ((ARRAY['INVITED'::character varying, 'PENDING_VERIFICATION'::character varying])::text[]));


--
-- Name: idx_invitations_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_invitations_org ON public.invitations USING btree (organization_id, created_at DESC);


--
-- Name: idx_invitations_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_invitations_org_status ON public.invitations USING btree (organization_id, status, created_at DESC);


--
-- Name: idx_invitations_reporting_manager; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_invitations_reporting_manager ON public.invitations USING btree (reporting_manager_id);


--
-- Name: idx_invitations_token; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_invitations_token ON public.invitations USING btree (token);


--
-- Name: idx_legal_acceptances_user_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_legal_acceptances_user_org ON public.legal_acceptances USING btree (user_id, organization_id);


--
-- Name: idx_ma_meeting_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ma_meeting_created ON public.meeting_activity USING btree (meeting_id, created_at DESC);


--
-- Name: idx_magenda_meeting; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_magenda_meeting ON public.meeting_agenda_items USING btree (meeting_id, sort_order);


--
-- Name: idx_matt_comment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_matt_comment ON public.meeting_attachments USING btree (comment_id);


--
-- Name: idx_matt_meeting; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_matt_meeting ON public.meeting_attachments USING btree (meeting_id, created_at DESC);


--
-- Name: idx_mc_meeting_type_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mc_meeting_type_created ON public.meeting_comments USING btree (meeting_id, comment_type, created_at);


--
-- Name: idx_mc_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mc_parent ON public.meeting_comments USING btree (parent_comment_id);


--
-- Name: idx_mcr_recipient; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mcr_recipient ON public.meeting_comment_recipients USING btree (recipient_user_id, comment_id);


--
-- Name: idx_meetings_calendar_event; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_meetings_calendar_event ON public.meetings USING btree (calendar_event_id);


--
-- Name: idx_meetings_org_organizer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_meetings_org_organizer ON public.meetings USING btree (organization_id, organizer_user_id);


--
-- Name: idx_meetings_org_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_meetings_org_start ON public.meetings USING btree (organization_id, start_at);


--
-- Name: idx_memberships_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_memberships_org ON public.organization_memberships USING btree (organization_id);


--
-- Name: idx_memberships_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_memberships_user ON public.organization_memberships USING btree (user_id);


--
-- Name: idx_mgr_scopes_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mgr_scopes_dept ON public.manager_scope_assignments USING btree (department_id, active);


--
-- Name: idx_mgr_scopes_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mgr_scopes_org_user ON public.manager_scope_assignments USING btree (organization_id, user_id, active);


--
-- Name: idx_mgr_scopes_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mgr_scopes_proj ON public.manager_scope_assignments USING btree (project_id, active);


--
-- Name: idx_mgr_scopes_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mgr_scopes_team ON public.manager_scope_assignments USING btree (team_id, active);


--
-- Name: idx_mih_meeting_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mih_meeting_created ON public.meeting_invitation_history USING btree (meeting_id, created_at DESC);


--
-- Name: idx_milestones_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_milestones_org_status ON public.project_milestones USING btree (organization_id, status);


--
-- Name: idx_milestones_proj_seq; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_milestones_proj_seq ON public.project_milestones USING btree (project_id, seq_num);


--
-- Name: idx_mm_meeting_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mm_meeting_user ON public.meeting_mentions USING btree (meeting_id, mentioned_user_id);


--
-- Name: idx_mm_org_mentioned; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mm_org_mentioned ON public.meeting_mentions USING btree (organization_id, mentioned_user_id);


--
-- Name: idx_mp_meeting; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mp_meeting ON public.meeting_participants USING btree (meeting_id, participant_role);


--
-- Name: idx_mp_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mp_org_user ON public.meeting_participants USING btree (organization_id, user_id, response_status);


--
-- Name: idx_mrem_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mrem_due ON public.meeting_reminders USING btree (status, remind_at);


--
-- Name: idx_mrr_meeting_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mrr_meeting_status ON public.meeting_reschedule_requests USING btree (meeting_id, status);


--
-- Name: idx_notifications_org_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_org_cat ON public.notifications USING btree (organization_id, category);


--
-- Name: idx_notifications_org_read; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_org_read ON public.notifications USING btree (organization_id, is_read, is_archived);


--
-- Name: idx_notifications_org_sec; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_org_sec ON public.notifications USING btree (organization_id, section, sort_order);


--
-- Name: idx_org_addresses_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_org_addresses_org ON public.organization_addresses USING btree (organization_id);


--
-- Name: idx_org_role_perm_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_org_role_perm_role ON public.org_role_permissions USING btree (role_id);


--
-- Name: idx_org_roles_custom_tier; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_org_roles_custom_tier ON public.org_roles USING btree (custom_tier_id);


--
-- Name: idx_org_roles_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_org_roles_org_status ON public.org_roles USING btree (organization_id, status, sort_order);


--
-- Name: idx_pac_org_proj_evt; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pac_org_proj_evt ON public.project_activity_comments USING btree (organization_id, project_id, activity_event_id, created_at);


--
-- Name: idx_pag_org_grantee; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pag_org_grantee ON public.project_access_grants USING btree (organization_id, grantee_type, grantee_id, status);


--
-- Name: idx_pag_org_proj_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pag_org_proj_status ON public.project_access_grants USING btree (organization_id, project_id, status);


--
-- Name: idx_pam_org_proj_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pam_org_proj_user ON public.project_activity_mentions USING btree (organization_id, project_id, mentioned_user_id, is_read);


--
-- Name: idx_par_org_proj_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_par_org_proj_user ON public.project_activity_reads USING btree (organization_id, project_id, user_id);


--
-- Name: idx_pda_org_doc_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pda_org_doc_status ON public.project_document_access USING btree (organization_id, document_id, status);


--
-- Name: idx_permission_defs_module; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_permission_defs_module ON public.permission_definitions USING btree (module_name, sort_order);


--
-- Name: idx_personal_attach_msg; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_attach_msg ON public.personal_message_attachments USING btree (message_id);


--
-- Name: idx_personal_conv_members_user_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_conv_members_user_active ON public.personal_conversation_members USING btree (organization_id, user_id, archived_at, deleted_at);


--
-- Name: idx_personal_conv_org_activity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_conv_org_activity ON public.personal_conversations USING btree (organization_id, last_activity_at DESC);


--
-- Name: idx_personal_msg_conv_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_msg_conv_created ON public.personal_messages USING btree (conversation_id, created_at);


--
-- Name: idx_personal_req_assignee_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_req_assignee_status ON public.personal_message_requests USING btree (organization_id, assigned_to_user_id, status, due_at);


--
-- Name: idx_personal_req_conv; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_req_conv ON public.personal_message_requests USING btree (conversation_id, created_at DESC);


--
-- Name: idx_personal_req_hist_req; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_req_hist_req ON public.personal_message_request_history USING btree (request_id, created_at);


--
-- Name: idx_personal_req_inbox_action; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_personal_req_inbox_action ON public.personal_message_requests USING btree (inbox_action_id);


--
-- Name: idx_phh_project_calc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_phh_project_calc ON public.project_health_history USING btree (project_id, calculated_at DESC);


--
-- Name: idx_phr_project_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_phr_project_status ON public.project_health_risks USING btree (project_id, status, detected_at DESC);


--
-- Name: idx_phs_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_phs_org ON public.project_health_snapshots USING btree (organization_id, calculated_at DESC);


--
-- Name: idx_phs_project_calc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_phs_project_calc ON public.project_health_snapshots USING btree (project_id, calculated_at DESC);


--
-- Name: idx_platform_support_grants_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_platform_support_grants_lookup ON public.platform_support_grants USING btree (platform_user_id, organization_id, active);


--
-- Name: idx_profile_share_cards_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_profile_share_cards_user ON public.profile_share_cards USING btree (organization_id, user_id, generated_at DESC);


--
-- Name: idx_profile_share_docs_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_profile_share_docs_user ON public.profile_share_documents USING btree (organization_id, user_id, generated_at DESC);


--
-- Name: idx_profile_share_history_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_profile_share_history_user ON public.profile_share_history USING btree (organization_id, user_id, created_at DESC);


--
-- Name: idx_profile_share_links_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_profile_share_links_user ON public.profile_share_links USING btree (organization_id, user_id, created_at DESC);


--
-- Name: idx_profile_share_recipients_link; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_profile_share_recipients_link ON public.profile_share_recipients USING btree (share_link_id);


--
-- Name: idx_proj_members_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_proj_members_proj ON public.project_members USING btree (project_id);


--
-- Name: idx_proj_members_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_proj_members_user ON public.project_members USING btree (user_id);


--
-- Name: idx_proj_spec_org_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_proj_spec_org_project ON public.project_specifications USING btree (organization_id, project_id);


--
-- Name: idx_proj_team_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_proj_team_proj ON public.project_team_assignments USING btree (project_id);


--
-- Name: idx_proj_team_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_proj_team_team ON public.project_team_assignments USING btree (team_id);


--
-- Name: idx_project_status_history_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_project_status_history_org ON public.project_status_history USING btree (organization_id, changed_at DESC);


--
-- Name: idx_project_status_history_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_project_status_history_project ON public.project_status_history USING btree (project_id, changed_at DESC);


--
-- Name: idx_projects_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_code ON public.projects USING btree (organization_id, project_code);


--
-- Name: idx_projects_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_dept ON public.projects USING btree (organization_id, department_id);


--
-- Name: idx_projects_org_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_org_dept ON public.projects USING btree (organization_id, department_id);


--
-- Name: idx_projects_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_org_status ON public.projects USING btree (organization_id, status);


--
-- Name: idx_projects_org_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_org_team ON public.projects USING btree (organization_id, team_id);


--
-- Name: idx_projects_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_team ON public.projects USING btree (organization_id, team_id);


--
-- Name: idx_projects_visibility; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_projects_visibility ON public.projects USING btree (organization_id, visibility_scope);


--
-- Name: idx_pta_grantee; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pta_grantee ON public.project_task_access USING btree (organization_id, grantee_type, grantee_id, status);


--
-- Name: idx_pta_org_proj_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pta_org_proj_status ON public.project_task_access USING btree (organization_id, project_id, status);


--
-- Name: idx_pta_org_task_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pta_org_task_status ON public.project_task_access USING btree (organization_id, task_id, status);


--
-- Name: idx_reporting_rel_org_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reporting_rel_org_emp ON public.reporting_relationships USING btree (organization_id, employee_user_id, status);


--
-- Name: idx_reporting_rel_org_mgr; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reporting_rel_org_mgr ON public.reporting_relationships USING btree (organization_id, manager_user_id, status);


--
-- Name: idx_role_change_history_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_role_change_history_role ON public.role_change_history USING btree (role_id, created_at DESC);


--
-- Name: idx_role_perms_org_cat; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_role_perms_org_cat ON public.role_permissions USING btree (organization_id, role_category, role_code);


--
-- Name: idx_role_scope_assignments_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_role_scope_assignments_role ON public.role_scope_assignments USING btree (role_id);


--
-- Name: idx_saved_searches_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_saved_searches_org_user ON public.saved_searches USING btree (organization_id, user_id);


--
-- Name: idx_subtasks_task; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_subtasks_task ON public.task_subtasks USING btree (task_id, seq_num);


--
-- Name: idx_task_assignments_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_task_assignments_org_user ON public.task_assignments USING btree (organization_id, user_id);


--
-- Name: idx_task_assignments_task; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_task_assignments_task ON public.task_assignments USING btree (task_id, is_active);


--
-- Name: idx_task_docs_task; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_task_docs_task ON public.task_linked_documents USING btree (task_id);


--
-- Name: idx_task_status_history_org_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_task_status_history_org_time ON public.task_status_history USING btree (organization_id, changed_at DESC);


--
-- Name: idx_task_status_history_task; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_task_status_history_task ON public.task_status_history USING btree (task_id, changed_at DESC);


--
-- Name: idx_tasks_org_assignee; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tasks_org_assignee ON public.tasks USING btree (organization_id, assignee_id, status);


--
-- Name: idx_tasks_org_completed; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tasks_org_completed ON public.tasks USING btree (organization_id, completed_at);


--
-- Name: idx_tasks_org_kanban_col; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tasks_org_kanban_col ON public.tasks USING btree (organization_id, kanban_column, column_order);


--
-- Name: idx_tasks_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tasks_org_status ON public.tasks USING btree (organization_id, status);


--
-- Name: idx_tasks_project_blocked; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tasks_project_blocked ON public.tasks USING btree (project_id, is_blocked);


--
-- Name: idx_tasks_project_milestone; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tasks_project_milestone ON public.tasks USING btree (project_id, milestone_id);


--
-- Name: idx_team_activity_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_activity_org ON public.team_activity USING btree (organization_id, created_at DESC);


--
-- Name: idx_team_activity_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_activity_team ON public.team_activity USING btree (team_id, created_at DESC);


--
-- Name: idx_team_leads_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_leads_team ON public.team_lead_assignments USING btree (team_id);


--
-- Name: idx_team_members_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_members_emp ON public.team_members USING btree (employee_id);


--
-- Name: idx_team_members_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_members_org ON public.team_members USING btree (organization_id);


--
-- Name: idx_team_members_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_members_team ON public.team_members USING btree (team_id);


--
-- Name: idx_team_perms_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_perms_team ON public.team_permissions USING btree (team_id);


--
-- Name: idx_team_transfers_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_transfers_org ON public.team_transfers USING btree (organization_id, created_at DESC);


--
-- Name: idx_team_transfers_team; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_team_transfers_team ON public.team_transfers USING btree (team_id, created_at DESC);


--
-- Name: idx_teams_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_teams_dept ON public.teams USING btree (department_id);


--
-- Name: idx_teams_lead; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_teams_lead ON public.teams USING btree (team_lead_id);


--
-- Name: idx_teams_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_teams_org ON public.teams USING btree (organization_id, created_at DESC);


--
-- Name: idx_teams_org_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_teams_org_status ON public.teams USING btree (organization_id, status);


--
-- Name: idx_time_entries_org_user_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_time_entries_org_user_date ON public.time_entries USING btree (organization_id, user_id, entry_date DESC);


--
-- Name: idx_time_entries_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_time_entries_project ON public.time_entries USING btree (project_id, approval_status);


--
-- Name: idx_time_entries_task; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_time_entries_task ON public.time_entries USING btree (task_id, approval_status);


--
-- Name: idx_time_entries_timesheet; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_time_entries_timesheet ON public.time_entries USING btree (timesheet_id);


--
-- Name: idx_timesheets_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_timesheets_org_user ON public.timesheets USING btree (organization_id, user_id, period_start DESC);


--
-- Name: idx_upac_org_proj_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_upac_org_proj_user ON public.user_project_activity_cursors USING btree (organization_id, project_id, user_id);


--
-- Name: idx_user_certifications_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_certifications_user ON public.user_certifications USING btree (user_id);


--
-- Name: idx_user_education_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_education_user ON public.user_education USING btree (user_id);


--
-- Name: idx_user_languages_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_languages_user ON public.user_languages USING btree (user_id);


--
-- Name: idx_user_login_events_org_user_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_login_events_org_user_at ON public.user_login_events USING btree (organization_id, user_id, login_at);


--
-- Name: idx_user_login_events_user_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_login_events_user_at ON public.user_login_events USING btree (user_id, login_at);


--
-- Name: idx_user_login_failures_org_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_login_failures_org_at ON public.user_login_failures USING btree (organization_id, attempted_at);


--
-- Name: idx_user_login_failures_user_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_login_failures_user_at ON public.user_login_failures USING btree (user_id, attempted_at);


--
-- Name: idx_user_perm_overrides_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_perm_overrides_lookup ON public.user_permission_overrides USING btree (organization_id, user_id, module_name, active);


--
-- Name: idx_user_permission_overrides_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_permission_overrides_scope ON public.user_permission_overrides USING btree (organization_id, user_id, scope_type, scope_id);


--
-- Name: idx_user_pinned_projects_user_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_pinned_projects_user_org ON public.user_pinned_projects USING btree (user_id, organization_id, sort_order);


--
-- Name: idx_user_profiles_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_profiles_user ON public.user_profiles USING btree (user_id);


--
-- Name: idx_user_role_assign_org_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_role_assign_org_user ON public.user_role_assignments USING btree (organization_id, user_id, status);


--
-- Name: idx_user_role_assign_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_role_assign_role ON public.user_role_assignments USING btree (role_id, status);


--
-- Name: idx_user_sec_events_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_sec_events_user ON public.user_security_events USING btree (user_id, created_at DESC);


--
-- Name: idx_user_sessions_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_sessions_hash ON public.user_sessions USING btree (session_token_hash);


--
-- Name: idx_user_sessions_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_sessions_user ON public.user_sessions USING btree (user_id, is_revoked);


--
-- Name: idx_user_skills_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_skills_user ON public.user_skills USING btree (user_id);


--
-- Name: idx_user_work_exp_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_work_exp_user ON public.user_work_experiences USING btree (user_id);


--
-- Name: idx_workspace_integrations_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_workspace_integrations_org ON public.workspace_integrations USING btree (organization_id);


--
-- Name: idx_workspace_role_perms_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_workspace_role_perms_org ON public.workspace_role_permissions USING btree (organization_id, role_code);


--
-- Name: idx_workspace_roles_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_workspace_roles_org ON public.workspace_roles USING btree (organization_id, sort_order);


--
-- Name: idx_workspace_security_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_workspace_security_org ON public.workspace_security_policies USING btree (organization_id);


--
-- Name: idx_workspace_settings_org; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_workspace_settings_org ON public.workspace_settings USING btree (organization_id);


--
-- Name: uq_daily_update_org_user_date_noproj; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_daily_update_org_user_date_noproj ON public.daily_updates USING btree (organization_id, user_id, update_date) WHERE (project_id IS NULL);


--
-- Name: uq_daily_update_org_user_proj_date; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_daily_update_org_user_proj_date ON public.daily_updates USING btree (organization_id, user_id, project_id, update_date) WHERE (project_id IS NOT NULL);


--
-- Name: uq_dept_active_head; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dept_active_head ON public.department_head_assignments USING btree (department_id, role_type) WHERE (is_active = true);


--
-- Name: uq_dept_members_active_dept_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dept_members_active_dept_emp ON public.department_members USING btree (department_id, employee_id) WHERE ((membership_status)::text = 'ACTIVE'::text);


--
-- Name: uq_dept_members_active_primary; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dept_members_active_primary ON public.department_members USING btree (organization_id, employee_id) WHERE (((membership_status)::text = 'ACTIVE'::text) AND (is_primary = true));


--
-- Name: uq_du_policy_org_default; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_du_policy_org_default ON public.daily_update_policies USING btree (organization_id) WHERE (project_id IS NULL);


--
-- Name: uq_du_policy_org_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_du_policy_org_proj ON public.daily_update_policies USING btree (organization_id, project_id) WHERE (project_id IS NOT NULL);


--
-- Name: uq_du_reminder_dedup_noproj; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_du_reminder_dedup_noproj ON public.daily_update_reminders USING btree (organization_id, user_id, reminder_date, reminder_type) WHERE (project_id IS NULL);


--
-- Name: uq_du_reminder_dedup_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_du_reminder_dedup_proj ON public.daily_update_reminders USING btree (organization_id, user_id, project_id, reminder_date, reminder_type) WHERE (project_id IS NOT NULL);


--
-- Name: uq_inbox_items_dedup; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_inbox_items_dedup ON public.inbox_items USING btree (organization_id, user_id, event_id, notification_type) WHERE ((event_id IS NOT NULL) AND (user_id IS NOT NULL));


--
-- Name: uq_invitations_org_active_email; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_invitations_org_active_email ON public.invitations USING btree (organization_id, lower((email)::text)) WHERE ((status)::text = ANY ((ARRAY['INVITED'::character varying, 'PENDING_VERIFICATION'::character varying])::text[]));


--
-- Name: uq_meeting_participants_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_meeting_participants_active ON public.meeting_participants USING btree (meeting_id, user_id) WHERE ((removed_at IS NULL) AND ((response_status)::text <> 'REMOVED'::text));


--
-- Name: uq_team_active_lead; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_team_active_lead ON public.team_lead_assignments USING btree (team_id, role_type) WHERE (is_active = true);


--
-- Name: uq_team_members_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_team_members_active ON public.team_members USING btree (team_id, employee_id) WHERE ((status)::text = 'ACTIVE'::text);


--
-- Name: audit_logs audit_logs_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: audit_logs audit_logs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_commitments calendar_commitments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_commitments
    ADD CONSTRAINT calendar_commitments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_commitments calendar_commitments_target_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_commitments
    ADD CONSTRAINT calendar_commitments_target_event_id_fkey FOREIGN KEY (target_event_id) REFERENCES public.calendar_events(id) ON DELETE SET NULL;


--
-- Name: calendar_event_sync calendar_event_sync_integration_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event_sync
    ADD CONSTRAINT calendar_event_sync_integration_id_fkey FOREIGN KEY (integration_id) REFERENCES public.calendar_integrations(id) ON DELETE CASCADE;


--
-- Name: calendar_event_sync calendar_event_sync_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event_sync
    ADD CONSTRAINT calendar_event_sync_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_event_sync calendar_event_sync_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event_sync
    ADD CONSTRAINT calendar_event_sync_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: calendar_events calendar_events_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT calendar_events_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE SET NULL;


--
-- Name: calendar_events calendar_events_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT calendar_events_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_events calendar_events_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_events
    ADD CONSTRAINT calendar_events_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: calendar_integrations calendar_integrations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_integrations
    ADD CONSTRAINT calendar_integrations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_integrations calendar_integrations_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_integrations
    ADD CONSTRAINT calendar_integrations_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: calendar_needs_scheduling calendar_needs_scheduling_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_needs_scheduling
    ADD CONSTRAINT calendar_needs_scheduling_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_oauth_states calendar_oauth_states_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_oauth_states
    ADD CONSTRAINT calendar_oauth_states_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_oauth_states calendar_oauth_states_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_oauth_states
    ADD CONSTRAINT calendar_oauth_states_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: calendar_provider_configs calendar_provider_configs_configured_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_provider_configs
    ADD CONSTRAINT calendar_provider_configs_configured_by_user_id_fkey FOREIGN KEY (configured_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: calendar_provider_configs calendar_provider_configs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_provider_configs
    ADD CONSTRAINT calendar_provider_configs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_sources calendar_sources_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sources
    ADD CONSTRAINT calendar_sources_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_sync_logs calendar_sync_logs_integration_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_logs
    ADD CONSTRAINT calendar_sync_logs_integration_id_fkey FOREIGN KEY (integration_id) REFERENCES public.calendar_integrations(id) ON DELETE CASCADE;


--
-- Name: calendar_sync_logs calendar_sync_logs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_logs
    ADD CONSTRAINT calendar_sync_logs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_sync_settings calendar_sync_settings_integration_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_settings
    ADD CONSTRAINT calendar_sync_settings_integration_id_fkey FOREIGN KEY (integration_id) REFERENCES public.calendar_integrations(id) ON DELETE CASCADE;


--
-- Name: calendar_sync_state calendar_sync_state_integration_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_sync_state
    ADD CONSTRAINT calendar_sync_state_integration_id_fkey FOREIGN KEY (integration_id) REFERENCES public.calendar_integrations(id) ON DELETE CASCADE;


--
-- Name: calendar_team_availability calendar_team_availability_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_team_availability
    ADD CONSTRAINT calendar_team_availability_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: calendar_team_availability calendar_team_availability_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_team_availability
    ADD CONSTRAINT calendar_team_availability_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: custom_operational_tiers custom_operational_tiers_created_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_operational_tiers
    ADD CONSTRAINT custom_operational_tiers_created_by_user_id_fkey FOREIGN KEY (created_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: custom_operational_tiers custom_operational_tiers_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_operational_tiers
    ADD CONSTRAINT custom_operational_tiers_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: custom_operational_tiers custom_operational_tiers_updated_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_operational_tiers
    ADD CONSTRAINT custom_operational_tiers_updated_by_user_id_fkey FOREIGN KEY (updated_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: daily_update_attachments daily_update_attachments_daily_update_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_attachments
    ADD CONSTRAINT daily_update_attachments_daily_update_id_fkey FOREIGN KEY (daily_update_id) REFERENCES public.daily_updates(id) ON DELETE CASCADE;


--
-- Name: daily_update_attachments daily_update_attachments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_attachments
    ADD CONSTRAINT daily_update_attachments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_attachments daily_update_attachments_uploaded_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_attachments
    ADD CONSTRAINT daily_update_attachments_uploaded_by_id_fkey FOREIGN KEY (uploaded_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: daily_update_blockers daily_update_blockers_assistance_from_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_assistance_from_team_id_fkey FOREIGN KEY (assistance_from_team_id) REFERENCES public.teams(id) ON DELETE SET NULL;


--
-- Name: daily_update_blockers daily_update_blockers_assistance_from_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_assistance_from_user_id_fkey FOREIGN KEY (assistance_from_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: daily_update_blockers daily_update_blockers_daily_update_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_daily_update_id_fkey FOREIGN KEY (daily_update_id) REFERENCES public.daily_updates(id) ON DELETE CASCADE;


--
-- Name: daily_update_blockers daily_update_blockers_escalated_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_escalated_by_id_fkey FOREIGN KEY (escalated_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: daily_update_blockers daily_update_blockers_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_blockers daily_update_blockers_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: daily_update_blockers daily_update_blockers_related_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_related_task_id_fkey FOREIGN KEY (related_task_id) REFERENCES public.tasks(id) ON DELETE SET NULL;


--
-- Name: daily_update_blockers daily_update_blockers_reporter_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_blockers
    ADD CONSTRAINT daily_update_blockers_reporter_id_fkey FOREIGN KEY (reporter_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: daily_update_comments daily_update_comments_author_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_comments
    ADD CONSTRAINT daily_update_comments_author_id_fkey FOREIGN KEY (author_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: daily_update_comments daily_update_comments_daily_update_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_comments
    ADD CONSTRAINT daily_update_comments_daily_update_id_fkey FOREIGN KEY (daily_update_id) REFERENCES public.daily_updates(id) ON DELETE CASCADE;


--
-- Name: daily_update_comments daily_update_comments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_comments
    ADD CONSTRAINT daily_update_comments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_policies daily_update_policies_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_policies
    ADD CONSTRAINT daily_update_policies_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_policies daily_update_policies_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_policies
    ADD CONSTRAINT daily_update_policies_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: daily_update_reminders daily_update_reminders_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reminders
    ADD CONSTRAINT daily_update_reminders_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_reminders daily_update_reminders_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reminders
    ADD CONSTRAINT daily_update_reminders_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: daily_update_reminders daily_update_reminders_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reminders
    ADD CONSTRAINT daily_update_reminders_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: daily_update_reviews daily_update_reviews_daily_update_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reviews
    ADD CONSTRAINT daily_update_reviews_daily_update_id_fkey FOREIGN KEY (daily_update_id) REFERENCES public.daily_updates(id) ON DELETE CASCADE;


--
-- Name: daily_update_reviews daily_update_reviews_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reviews
    ADD CONSTRAINT daily_update_reviews_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_reviews daily_update_reviews_reviewer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_reviews
    ADD CONSTRAINT daily_update_reviews_reviewer_id_fkey FOREIGN KEY (reviewer_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: daily_update_tasks daily_update_tasks_daily_update_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_tasks
    ADD CONSTRAINT daily_update_tasks_daily_update_id_fkey FOREIGN KEY (daily_update_id) REFERENCES public.daily_updates(id) ON DELETE CASCADE;


--
-- Name: daily_update_tasks daily_update_tasks_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_tasks
    ADD CONSTRAINT daily_update_tasks_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_update_tasks daily_update_tasks_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_tasks
    ADD CONSTRAINT daily_update_tasks_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: daily_update_tasks daily_update_tasks_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_tasks
    ADD CONSTRAINT daily_update_tasks_task_id_fkey FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE CASCADE;


--
-- Name: daily_update_versions daily_update_versions_created_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_versions
    ADD CONSTRAINT daily_update_versions_created_by_id_fkey FOREIGN KEY (created_by_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: daily_update_versions daily_update_versions_daily_update_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_versions
    ADD CONSTRAINT daily_update_versions_daily_update_id_fkey FOREIGN KEY (daily_update_id) REFERENCES public.daily_updates(id) ON DELETE CASCADE;


--
-- Name: daily_update_versions daily_update_versions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_update_versions
    ADD CONSTRAINT daily_update_versions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_updates daily_updates_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_updates
    ADD CONSTRAINT daily_updates_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: daily_updates daily_updates_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_updates
    ADD CONSTRAINT daily_updates_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: daily_updates daily_updates_reviewer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_updates
    ADD CONSTRAINT daily_updates_reviewer_id_fkey FOREIGN KEY (reviewer_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: daily_updates daily_updates_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.daily_updates
    ADD CONSTRAINT daily_updates_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: deadline_reminders deadline_reminders_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deadline_reminders
    ADD CONSTRAINT deadline_reminders_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: deadline_reminders deadline_reminders_recipient_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deadline_reminders
    ADD CONSTRAINT deadline_reminders_recipient_user_id_fkey FOREIGN KEY (recipient_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: department_activity department_activity_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_activity
    ADD CONSTRAINT department_activity_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: department_activity department_activity_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_activity
    ADD CONSTRAINT department_activity_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE CASCADE;


--
-- Name: department_activity department_activity_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_activity
    ADD CONSTRAINT department_activity_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: department_head_assignments department_head_assignments_assigned_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_head_assignments
    ADD CONSTRAINT department_head_assignments_assigned_by_id_fkey FOREIGN KEY (assigned_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: department_head_assignments department_head_assignments_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_head_assignments
    ADD CONSTRAINT department_head_assignments_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE RESTRICT;


--
-- Name: department_head_assignments department_head_assignments_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_head_assignments
    ADD CONSTRAINT department_head_assignments_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: department_head_assignments department_head_assignments_ended_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_head_assignments
    ADD CONSTRAINT department_head_assignments_ended_by_id_fkey FOREIGN KEY (ended_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: department_head_assignments department_head_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_head_assignments
    ADD CONSTRAINT department_head_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: department_members department_members_added_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_members
    ADD CONSTRAINT department_members_added_by_id_fkey FOREIGN KEY (added_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: department_members department_members_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_members
    ADD CONSTRAINT department_members_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE RESTRICT;


--
-- Name: department_members department_members_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_members
    ADD CONSTRAINT department_members_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: department_members department_members_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department_members
    ADD CONSTRAINT department_members_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: departments departments_archived_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_archived_by_id_fkey FOREIGN KEY (archived_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: departments departments_assistant_department_head_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_assistant_department_head_id_fkey FOREIGN KEY (assistant_department_head_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: departments departments_created_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_created_by_id_fkey FOREIGN KEY (created_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: departments departments_department_head_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_department_head_id_fkey FOREIGN KEY (department_head_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: departments departments_head_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_head_employee_id_fkey FOREIGN KEY (head_employee_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: departments departments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: departments departments_parent_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_parent_department_id_fkey FOREIGN KEY (parent_department_id) REFERENCES public.departments(id) ON DELETE SET NULL;


--
-- Name: departments departments_reporting_manager_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_reporting_manager_id_fkey FOREIGN KEY (reporting_manager_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: employee_collaborations employee_collaborations_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_collaborations
    ADD CONSTRAINT employee_collaborations_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: employee_collaborations employee_collaborations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_collaborations
    ADD CONSTRAINT employee_collaborations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_invitation_deliveries employee_invitation_deliveries_invitation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_deliveries
    ADD CONSTRAINT employee_invitation_deliveries_invitation_id_fkey FOREIGN KEY (invitation_id) REFERENCES public.invitations(id) ON DELETE CASCADE;


--
-- Name: employee_invitation_deliveries employee_invitation_deliveries_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_deliveries
    ADD CONSTRAINT employee_invitation_deliveries_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_invitation_events employee_invitation_events_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_events
    ADD CONSTRAINT employee_invitation_events_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: employee_invitation_events employee_invitation_events_invitation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_events
    ADD CONSTRAINT employee_invitation_events_invitation_id_fkey FOREIGN KEY (invitation_id) REFERENCES public.invitations(id) ON DELETE CASCADE;


--
-- Name: employee_invitation_events employee_invitation_events_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_invitation_events
    ADD CONSTRAINT employee_invitation_events_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_privacy_settings employee_privacy_settings_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_privacy_settings
    ADD CONSTRAINT employee_privacy_settings_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_privacy_settings employee_privacy_settings_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_privacy_settings
    ADD CONSTRAINT employee_privacy_settings_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: employee_responsibilities employee_responsibilities_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_responsibilities
    ADD CONSTRAINT employee_responsibilities_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: employee_responsibilities employee_responsibilities_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_responsibilities
    ADD CONSTRAINT employee_responsibilities_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_shared_documents employee_shared_documents_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shared_documents
    ADD CONSTRAINT employee_shared_documents_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: employee_shared_documents employee_shared_documents_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shared_documents
    ADD CONSTRAINT employee_shared_documents_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_transfers employee_transfers_approved_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_approved_by_id_fkey FOREIGN KEY (approved_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: employee_transfers employee_transfers_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: employee_transfers employee_transfers_from_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_from_department_id_fkey FOREIGN KEY (from_department_id) REFERENCES public.departments(id) ON DELETE SET NULL;


--
-- Name: employee_transfers employee_transfers_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employee_transfers employee_transfers_to_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_to_department_id_fkey FOREIGN KEY (to_department_id) REFERENCES public.departments(id) ON DELETE RESTRICT;


--
-- Name: employee_transfers employee_transfers_transferred_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_transfers
    ADD CONSTRAINT employee_transfers_transferred_by_id_fkey FOREIGN KEY (transferred_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: employees employees_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT employees_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE SET NULL;


--
-- Name: employees employees_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT employees_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: employees employees_reporting_manager_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT employees_reporting_manager_id_fkey FOREIGN KEY (reporting_manager_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: employees employees_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT employees_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: external_calendars external_calendars_integration_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_calendars
    ADD CONSTRAINT external_calendars_integration_id_fkey FOREIGN KEY (integration_id) REFERENCES public.calendar_integrations(id) ON DELETE CASCADE;


--
-- Name: external_calendars external_calendars_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_calendars
    ADD CONSTRAINT external_calendars_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: activity_events fk_activity_actor; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_events
    ADD CONSTRAINT fk_activity_actor FOREIGN KEY (actor_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: activity_events fk_activity_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_events
    ADD CONSTRAINT fk_activity_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: activity_events fk_activity_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_events
    ADD CONSTRAINT fk_activity_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: attendance_records fk_attendance_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT fk_attendance_employee FOREIGN KEY (employee_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: attendance_records fk_attendance_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_records
    ADD CONSTRAINT fk_attendance_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_decisions fk_decisions_decider; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_decisions
    ADD CONSTRAINT fk_decisions_decider FOREIGN KEY (decider_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_decisions fk_decisions_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_decisions
    ADD CONSTRAINT fk_decisions_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_decisions fk_decisions_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_decisions
    ADD CONSTRAINT fk_decisions_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_document_collaborators fk_doc_collab_doc; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_collaborators
    ADD CONSTRAINT fk_doc_collab_doc FOREIGN KEY (document_id) REFERENCES public.project_documents(id) ON DELETE CASCADE;


--
-- Name: project_document_collaborators fk_doc_collab_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_collaborators
    ADD CONSTRAINT fk_doc_collab_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_document_collaborators fk_doc_collab_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_collaborators
    ADD CONSTRAINT fk_doc_collab_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: project_documents fk_docs_author; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_documents
    ADD CONSTRAINT fk_docs_author FOREIGN KEY (author_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_documents fk_docs_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_documents
    ADD CONSTRAINT fk_docs_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_documents fk_docs_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_documents
    ADD CONSTRAINT fk_docs_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: inbox_action_history fk_inbox_action_history_action; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_action_history
    ADD CONSTRAINT fk_inbox_action_history_action FOREIGN KEY (inbox_action_id) REFERENCES public.inbox_actions(id) ON DELETE CASCADE;


--
-- Name: organization_memberships fk_memberships_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_memberships
    ADD CONSTRAINT fk_memberships_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: organization_memberships fk_memberships_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_memberships
    ADD CONSTRAINT fk_memberships_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: project_milestones fk_milestones_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_milestones
    ADD CONSTRAINT fk_milestones_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_milestones fk_milestones_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_milestones
    ADD CONSTRAINT fk_milestones_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_members fk_proj_members_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_members
    ADD CONSTRAINT fk_proj_members_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_members fk_proj_members_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_members
    ADD CONSTRAINT fk_proj_members_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_members fk_proj_members_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_members
    ADD CONSTRAINT fk_proj_members_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: project_specifications fk_proj_spec_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_specifications
    ADD CONSTRAINT fk_proj_spec_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: project_specifications fk_proj_spec_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_specifications
    ADD CONSTRAINT fk_proj_spec_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: projects fk_projects_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT fk_projects_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: projects fk_projects_owner; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT fk_projects_owner FOREIGN KEY (owner_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: projects fk_projects_team; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT fk_projects_team FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE SET NULL;


--
-- Name: task_subtasks fk_subtasks_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_subtasks
    ADD CONSTRAINT fk_subtasks_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: task_subtasks fk_subtasks_task; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_subtasks
    ADD CONSTRAINT fk_subtasks_task FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE CASCADE;


--
-- Name: task_linked_documents fk_task_docs_doc; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_linked_documents
    ADD CONSTRAINT fk_task_docs_doc FOREIGN KEY (document_id) REFERENCES public.project_documents(id) ON DELETE CASCADE;


--
-- Name: task_linked_documents fk_task_docs_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_linked_documents
    ADD CONSTRAINT fk_task_docs_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: task_linked_documents fk_task_docs_task; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_linked_documents
    ADD CONSTRAINT fk_task_docs_task FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE CASCADE;


--
-- Name: tasks fk_tasks_assignee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tasks
    ADD CONSTRAINT fk_tasks_assignee FOREIGN KEY (assignee_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: tasks fk_tasks_creator; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tasks
    ADD CONSTRAINT fk_tasks_creator FOREIGN KEY (creator_id) REFERENCES public.users(id) ON DELETE RESTRICT;


--
-- Name: tasks fk_tasks_milestone; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tasks
    ADD CONSTRAINT fk_tasks_milestone FOREIGN KEY (milestone_id) REFERENCES public.project_milestones(id) ON DELETE SET NULL;


--
-- Name: tasks fk_tasks_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tasks
    ADD CONSTRAINT fk_tasks_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE RESTRICT;


--
-- Name: tasks fk_tasks_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tasks
    ADD CONSTRAINT fk_tasks_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE SET NULL;


--
-- Name: teams fk_teams_department; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT fk_teams_department FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE RESTRICT;


--
-- Name: teams fk_teams_lead; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT fk_teams_lead FOREIGN KEY (team_lead_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: user_pinned_projects fk_user_pinned_projects_org; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_pinned_projects
    ADD CONSTRAINT fk_user_pinned_projects_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_pinned_projects fk_user_pinned_projects_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_pinned_projects
    ADD CONSTRAINT fk_user_pinned_projects_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: user_pinned_projects fk_user_pinned_projects_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_pinned_projects
    ADD CONSTRAINT fk_user_pinned_projects_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: inbox_action_history inbox_action_history_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_action_history
    ADD CONSTRAINT inbox_action_history_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: inbox_action_history inbox_action_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_action_history
    ADD CONSTRAINT inbox_action_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: inbox_actions inbox_actions_assigned_to_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_actions
    ADD CONSTRAINT inbox_actions_assigned_to_user_id_fkey FOREIGN KEY (assigned_to_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: inbox_actions inbox_actions_completed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_actions
    ADD CONSTRAINT inbox_actions_completed_by_user_id_fkey FOREIGN KEY (completed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: inbox_actions inbox_actions_inbox_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_actions
    ADD CONSTRAINT inbox_actions_inbox_item_id_fkey FOREIGN KEY (inbox_item_id) REFERENCES public.inbox_items(id) ON DELETE SET NULL;


--
-- Name: inbox_actions inbox_actions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_actions
    ADD CONSTRAINT inbox_actions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: inbox_actions inbox_actions_requested_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_actions
    ADD CONSTRAINT inbox_actions_requested_by_user_id_fkey FOREIGN KEY (requested_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: inbox_follows inbox_follows_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_follows
    ADD CONSTRAINT inbox_follows_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: inbox_follows inbox_follows_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_follows
    ADD CONSTRAINT inbox_follows_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: inbox_items inbox_items_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_items
    ADD CONSTRAINT inbox_items_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: inbox_items inbox_items_inbox_action_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_items
    ADD CONSTRAINT inbox_items_inbox_action_id_fkey FOREIGN KEY (inbox_action_id) REFERENCES public.inbox_actions(id) ON DELETE SET NULL;


--
-- Name: inbox_items inbox_items_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_items
    ADD CONSTRAINT inbox_items_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: inbox_items inbox_items_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_items
    ADD CONSTRAINT inbox_items_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE SET NULL;


--
-- Name: inbox_items inbox_items_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_items
    ADD CONSTRAINT inbox_items_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: inbox_mutes inbox_mutes_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_mutes
    ADD CONSTRAINT inbox_mutes_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: inbox_mutes inbox_mutes_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_mutes
    ADD CONSTRAINT inbox_mutes_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: inbox_preferences inbox_preferences_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_preferences
    ADD CONSTRAINT inbox_preferences_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: inbox_preferences inbox_preferences_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inbox_preferences
    ADD CONSTRAINT inbox_preferences_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: invitations invitations_accepted_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_accepted_user_id_fkey FOREIGN KEY (accepted_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: invitations invitations_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE SET NULL;


--
-- Name: invitations invitations_invited_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_invited_by_id_fkey FOREIGN KEY (invited_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: invitations invitations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: invitations invitations_reporting_manager_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_reporting_manager_id_fkey FOREIGN KEY (reporting_manager_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: invitations invitations_revoked_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_revoked_by_id_fkey FOREIGN KEY (revoked_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: invitations invitations_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.org_roles(id) ON DELETE SET NULL;


--
-- Name: invitations invitations_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invitations
    ADD CONSTRAINT invitations_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE SET NULL;


--
-- Name: legal_acceptances legal_acceptances_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT legal_acceptances_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: legal_acceptances legal_acceptances_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legal_acceptances
    ADD CONSTRAINT legal_acceptances_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: manager_scope_assignments manager_scope_assignments_assigned_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_assigned_by_id_fkey FOREIGN KEY (assigned_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: manager_scope_assignments manager_scope_assignments_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE CASCADE;


--
-- Name: manager_scope_assignments manager_scope_assignments_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: manager_scope_assignments manager_scope_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: manager_scope_assignments manager_scope_assignments_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: manager_scope_assignments manager_scope_assignments_revoked_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_revoked_by_id_fkey FOREIGN KEY (revoked_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: manager_scope_assignments manager_scope_assignments_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE;


--
-- Name: manager_scope_assignments manager_scope_assignments_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.manager_scope_assignments
    ADD CONSTRAINT manager_scope_assignments_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_activity meeting_activity_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_activity
    ADD CONSTRAINT meeting_activity_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: meeting_activity meeting_activity_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_activity
    ADD CONSTRAINT meeting_activity_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_activity meeting_activity_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_activity
    ADD CONSTRAINT meeting_activity_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_agenda_items meeting_agenda_items_linked_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_agenda_items
    ADD CONSTRAINT meeting_agenda_items_linked_task_id_fkey FOREIGN KEY (linked_task_id) REFERENCES public.tasks(id) ON DELETE SET NULL;


--
-- Name: meeting_agenda_items meeting_agenda_items_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_agenda_items
    ADD CONSTRAINT meeting_agenda_items_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_agenda_items meeting_agenda_items_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_agenda_items
    ADD CONSTRAINT meeting_agenda_items_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_agenda_items meeting_agenda_items_owner_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_agenda_items
    ADD CONSTRAINT meeting_agenda_items_owner_user_id_fkey FOREIGN KEY (owner_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: meeting_attachments meeting_attachments_comment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_attachments
    ADD CONSTRAINT meeting_attachments_comment_id_fkey FOREIGN KEY (comment_id) REFERENCES public.meeting_comments(id) ON DELETE CASCADE;


--
-- Name: meeting_attachments meeting_attachments_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_attachments
    ADD CONSTRAINT meeting_attachments_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_attachments meeting_attachments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_attachments
    ADD CONSTRAINT meeting_attachments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_attachments meeting_attachments_uploaded_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_attachments
    ADD CONSTRAINT meeting_attachments_uploaded_by_user_id_fkey FOREIGN KEY (uploaded_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_comment_recipients meeting_comment_recipients_comment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comment_recipients
    ADD CONSTRAINT meeting_comment_recipients_comment_id_fkey FOREIGN KEY (comment_id) REFERENCES public.meeting_comments(id) ON DELETE CASCADE;


--
-- Name: meeting_comment_recipients meeting_comment_recipients_recipient_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comment_recipients
    ADD CONSTRAINT meeting_comment_recipients_recipient_user_id_fkey FOREIGN KEY (recipient_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_comments meeting_comments_author_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comments
    ADD CONSTRAINT meeting_comments_author_user_id_fkey FOREIGN KEY (author_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_comments meeting_comments_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comments
    ADD CONSTRAINT meeting_comments_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_comments meeting_comments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comments
    ADD CONSTRAINT meeting_comments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_comments meeting_comments_parent_comment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_comments
    ADD CONSTRAINT meeting_comments_parent_comment_id_fkey FOREIGN KEY (parent_comment_id) REFERENCES public.meeting_comments(id) ON DELETE CASCADE;


--
-- Name: meeting_invitation_history meeting_invitation_history_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_invitation_history
    ADD CONSTRAINT meeting_invitation_history_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_invitation_history meeting_invitation_history_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_invitation_history
    ADD CONSTRAINT meeting_invitation_history_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_invitation_history meeting_invitation_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_invitation_history
    ADD CONSTRAINT meeting_invitation_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_invitation_history meeting_invitation_history_participant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_invitation_history
    ADD CONSTRAINT meeting_invitation_history_participant_id_fkey FOREIGN KEY (participant_id) REFERENCES public.meeting_participants(id) ON DELETE SET NULL;


--
-- Name: meeting_invitation_history meeting_invitation_history_target_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_invitation_history
    ADD CONSTRAINT meeting_invitation_history_target_user_id_fkey FOREIGN KEY (target_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: meeting_mentions meeting_mentions_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_mentions
    ADD CONSTRAINT meeting_mentions_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_mentions meeting_mentions_mentioned_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_mentions
    ADD CONSTRAINT meeting_mentions_mentioned_by_user_id_fkey FOREIGN KEY (mentioned_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_mentions meeting_mentions_mentioned_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_mentions
    ADD CONSTRAINT meeting_mentions_mentioned_user_id_fkey FOREIGN KEY (mentioned_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_mentions meeting_mentions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_mentions
    ADD CONSTRAINT meeting_mentions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_participants meeting_participants_invited_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_participants
    ADD CONSTRAINT meeting_participants_invited_by_user_id_fkey FOREIGN KEY (invited_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: meeting_participants meeting_participants_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_participants
    ADD CONSTRAINT meeting_participants_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_participants meeting_participants_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_participants
    ADD CONSTRAINT meeting_participants_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_participants meeting_participants_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_participants
    ADD CONSTRAINT meeting_participants_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_reminders meeting_reminders_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reminders
    ADD CONSTRAINT meeting_reminders_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_reminders meeting_reminders_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reminders
    ADD CONSTRAINT meeting_reminders_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_reminders meeting_reminders_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reminders
    ADD CONSTRAINT meeting_reminders_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_reschedule_requests meeting_reschedule_requests_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reschedule_requests
    ADD CONSTRAINT meeting_reschedule_requests_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE CASCADE;


--
-- Name: meeting_reschedule_requests meeting_reschedule_requests_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reschedule_requests
    ADD CONSTRAINT meeting_reschedule_requests_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meeting_reschedule_requests meeting_reschedule_requests_participant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reschedule_requests
    ADD CONSTRAINT meeting_reschedule_requests_participant_id_fkey FOREIGN KEY (participant_id) REFERENCES public.meeting_participants(id) ON DELETE SET NULL;


--
-- Name: meeting_reschedule_requests meeting_reschedule_requests_requested_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reschedule_requests
    ADD CONSTRAINT meeting_reschedule_requests_requested_by_user_id_fkey FOREIGN KEY (requested_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: meeting_reschedule_requests meeting_reschedule_requests_reviewed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meeting_reschedule_requests
    ADD CONSTRAINT meeting_reschedule_requests_reviewed_by_user_id_fkey FOREIGN KEY (reviewed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: meetings meetings_calendar_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meetings
    ADD CONSTRAINT meetings_calendar_event_id_fkey FOREIGN KEY (calendar_event_id) REFERENCES public.calendar_events(id) ON DELETE SET NULL;


--
-- Name: meetings meetings_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meetings
    ADD CONSTRAINT meetings_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: meetings meetings_organizer_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meetings
    ADD CONSTRAINT meetings_organizer_user_id_fkey FOREIGN KEY (organizer_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: notifications notifications_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: notifications notifications_recipient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: org_role_permissions org_role_permissions_permission_code_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_role_permissions
    ADD CONSTRAINT org_role_permissions_permission_code_fkey FOREIGN KEY (permission_code) REFERENCES public.permission_definitions(code) ON DELETE CASCADE;


--
-- Name: org_role_permissions org_role_permissions_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_role_permissions
    ADD CONSTRAINT org_role_permissions_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.org_roles(id) ON DELETE CASCADE;


--
-- Name: org_roles org_roles_created_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT org_roles_created_by_user_id_fkey FOREIGN KEY (created_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: org_roles org_roles_custom_tier_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT org_roles_custom_tier_id_fkey FOREIGN KEY (custom_tier_id) REFERENCES public.custom_operational_tiers(id) ON DELETE SET NULL;


--
-- Name: org_roles org_roles_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT org_roles_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: org_roles org_roles_updated_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.org_roles
    ADD CONSTRAINT org_roles_updated_by_user_id_fkey FOREIGN KEY (updated_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: organization_addresses organization_addresses_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.organization_addresses
    ADD CONSTRAINT organization_addresses_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_conversation_members personal_conversation_members_conversation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversation_members
    ADD CONSTRAINT personal_conversation_members_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES public.personal_conversations(id) ON DELETE CASCADE;


--
-- Name: personal_conversation_members personal_conversation_members_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversation_members
    ADD CONSTRAINT personal_conversation_members_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_conversation_members personal_conversation_members_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversation_members
    ADD CONSTRAINT personal_conversation_members_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: personal_conversations personal_conversations_created_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversations
    ADD CONSTRAINT personal_conversations_created_by_user_id_fkey FOREIGN KEY (created_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: personal_conversations personal_conversations_last_sender_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversations
    ADD CONSTRAINT personal_conversations_last_sender_user_id_fkey FOREIGN KEY (last_sender_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: personal_conversations personal_conversations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_conversations
    ADD CONSTRAINT personal_conversations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_message_attachments personal_message_attachments_conversation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_attachments
    ADD CONSTRAINT personal_message_attachments_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES public.personal_conversations(id) ON DELETE CASCADE;


--
-- Name: personal_message_attachments personal_message_attachments_message_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_attachments
    ADD CONSTRAINT personal_message_attachments_message_id_fkey FOREIGN KEY (message_id) REFERENCES public.personal_messages(id) ON DELETE CASCADE;


--
-- Name: personal_message_attachments personal_message_attachments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_attachments
    ADD CONSTRAINT personal_message_attachments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_message_attachments personal_message_attachments_uploaded_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_attachments
    ADD CONSTRAINT personal_message_attachments_uploaded_by_user_id_fkey FOREIGN KEY (uploaded_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: personal_message_request_history personal_message_request_history_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_request_history
    ADD CONSTRAINT personal_message_request_history_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: personal_message_request_history personal_message_request_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_request_history
    ADD CONSTRAINT personal_message_request_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_message_request_history personal_message_request_history_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_request_history
    ADD CONSTRAINT personal_message_request_history_request_id_fkey FOREIGN KEY (request_id) REFERENCES public.personal_message_requests(id) ON DELETE CASCADE;


--
-- Name: personal_message_requests personal_message_requests_assigned_to_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_assigned_to_user_id_fkey FOREIGN KEY (assigned_to_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: personal_message_requests personal_message_requests_completed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_completed_by_user_id_fkey FOREIGN KEY (completed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: personal_message_requests personal_message_requests_conversation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES public.personal_conversations(id) ON DELETE CASCADE;


--
-- Name: personal_message_requests personal_message_requests_inbox_action_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_inbox_action_id_fkey FOREIGN KEY (inbox_action_id) REFERENCES public.inbox_actions(id) ON DELETE SET NULL;


--
-- Name: personal_message_requests personal_message_requests_message_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_message_id_fkey FOREIGN KEY (message_id) REFERENCES public.personal_messages(id) ON DELETE CASCADE;


--
-- Name: personal_message_requests personal_message_requests_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_message_requests personal_message_requests_requested_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_message_requests
    ADD CONSTRAINT personal_message_requests_requested_by_user_id_fkey FOREIGN KEY (requested_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: personal_messages personal_messages_conversation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_messages
    ADD CONSTRAINT personal_messages_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES public.personal_conversations(id) ON DELETE CASCADE;


--
-- Name: personal_messages personal_messages_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_messages
    ADD CONSTRAINT personal_messages_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: personal_messages personal_messages_sender_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_messages
    ADD CONSTRAINT personal_messages_sender_user_id_fkey FOREIGN KEY (sender_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: platform_support_grants platform_support_grants_granted_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_support_grants
    ADD CONSTRAINT platform_support_grants_granted_by_user_id_fkey FOREIGN KEY (granted_by_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: platform_support_grants platform_support_grants_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_support_grants
    ADD CONSTRAINT platform_support_grants_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: platform_support_grants platform_support_grants_platform_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_support_grants
    ADD CONSTRAINT platform_support_grants_platform_user_id_fkey FOREIGN KEY (platform_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: platform_support_grants platform_support_grants_revoked_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_support_grants
    ADD CONSTRAINT platform_support_grants_revoked_by_user_id_fkey FOREIGN KEY (revoked_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: profile_share_cards profile_share_cards_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_cards
    ADD CONSTRAINT profile_share_cards_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: profile_share_cards profile_share_cards_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_cards
    ADD CONSTRAINT profile_share_cards_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: profile_share_documents profile_share_documents_generated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_documents
    ADD CONSTRAINT profile_share_documents_generated_by_fkey FOREIGN KEY (generated_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: profile_share_documents profile_share_documents_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_documents
    ADD CONSTRAINT profile_share_documents_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: profile_share_documents profile_share_documents_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_documents
    ADD CONSTRAINT profile_share_documents_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: profile_share_history profile_share_history_card_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_history
    ADD CONSTRAINT profile_share_history_card_id_fkey FOREIGN KEY (card_id) REFERENCES public.profile_share_cards(id) ON DELETE SET NULL;


--
-- Name: profile_share_history profile_share_history_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_history
    ADD CONSTRAINT profile_share_history_document_id_fkey FOREIGN KEY (document_id) REFERENCES public.profile_share_documents(id) ON DELETE SET NULL;


--
-- Name: profile_share_history profile_share_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_history
    ADD CONSTRAINT profile_share_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: profile_share_history profile_share_history_share_link_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_history
    ADD CONSTRAINT profile_share_history_share_link_id_fkey FOREIGN KEY (share_link_id) REFERENCES public.profile_share_links(id) ON DELETE SET NULL;


--
-- Name: profile_share_history profile_share_history_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_history
    ADD CONSTRAINT profile_share_history_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: profile_share_links profile_share_links_card_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_card_id_fkey FOREIGN KEY (card_id) REFERENCES public.profile_share_cards(id) ON DELETE SET NULL;


--
-- Name: profile_share_links profile_share_links_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_document_id_fkey FOREIGN KEY (document_id) REFERENCES public.profile_share_documents(id) ON DELETE SET NULL;


--
-- Name: profile_share_links profile_share_links_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: profile_share_links profile_share_links_revoked_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_revoked_by_fkey FOREIGN KEY (revoked_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: profile_share_links profile_share_links_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_links
    ADD CONSTRAINT profile_share_links_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: profile_share_preferences profile_share_preferences_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_preferences
    ADD CONSTRAINT profile_share_preferences_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: profile_share_preferences profile_share_preferences_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_preferences
    ADD CONSTRAINT profile_share_preferences_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: profile_share_recipients profile_share_recipients_share_link_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.profile_share_recipients
    ADD CONSTRAINT profile_share_recipients_share_link_id_fkey FOREIGN KEY (share_link_id) REFERENCES public.profile_share_links(id) ON DELETE CASCADE;


--
-- Name: project_access_grants project_access_grants_granted_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_access_grants
    ADD CONSTRAINT project_access_grants_granted_by_id_fkey FOREIGN KEY (granted_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_access_grants project_access_grants_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_access_grants
    ADD CONSTRAINT project_access_grants_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_access_grants project_access_grants_permission_set_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_access_grants
    ADD CONSTRAINT project_access_grants_permission_set_id_fkey FOREIGN KEY (permission_set_id) REFERENCES public.org_roles(id) ON DELETE SET NULL;


--
-- Name: project_access_grants project_access_grants_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_access_grants
    ADD CONSTRAINT project_access_grants_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_access_grants project_access_grants_revoked_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_access_grants
    ADD CONSTRAINT project_access_grants_revoked_by_id_fkey FOREIGN KEY (revoked_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_activity_comments project_activity_comments_activity_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_comments
    ADD CONSTRAINT project_activity_comments_activity_event_id_fkey FOREIGN KEY (activity_event_id) REFERENCES public.activity_events(id) ON DELETE CASCADE;


--
-- Name: project_activity_comments project_activity_comments_author_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_comments
    ADD CONSTRAINT project_activity_comments_author_user_id_fkey FOREIGN KEY (author_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: project_activity_comments project_activity_comments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_comments
    ADD CONSTRAINT project_activity_comments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_activity_comments project_activity_comments_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_comments
    ADD CONSTRAINT project_activity_comments_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_activity_mentions project_activity_mentions_activity_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_mentions
    ADD CONSTRAINT project_activity_mentions_activity_event_id_fkey FOREIGN KEY (activity_event_id) REFERENCES public.activity_events(id) ON DELETE CASCADE;


--
-- Name: project_activity_mentions project_activity_mentions_mentioned_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_mentions
    ADD CONSTRAINT project_activity_mentions_mentioned_user_id_fkey FOREIGN KEY (mentioned_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: project_activity_mentions project_activity_mentions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_mentions
    ADD CONSTRAINT project_activity_mentions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_activity_mentions project_activity_mentions_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_mentions
    ADD CONSTRAINT project_activity_mentions_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_activity_reads project_activity_reads_activity_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_reads
    ADD CONSTRAINT project_activity_reads_activity_event_id_fkey FOREIGN KEY (activity_event_id) REFERENCES public.activity_events(id) ON DELETE CASCADE;


--
-- Name: project_activity_reads project_activity_reads_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_reads
    ADD CONSTRAINT project_activity_reads_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_activity_reads project_activity_reads_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_reads
    ADD CONSTRAINT project_activity_reads_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_activity_reads project_activity_reads_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_activity_reads
    ADD CONSTRAINT project_activity_reads_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: project_document_access project_document_access_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_access
    ADD CONSTRAINT project_document_access_document_id_fkey FOREIGN KEY (document_id) REFERENCES public.project_documents(id) ON DELETE CASCADE;


--
-- Name: project_document_access project_document_access_grant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_access
    ADD CONSTRAINT project_document_access_grant_id_fkey FOREIGN KEY (grant_id) REFERENCES public.project_access_grants(id) ON DELETE CASCADE;


--
-- Name: project_document_access project_document_access_granted_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_access
    ADD CONSTRAINT project_document_access_granted_by_id_fkey FOREIGN KEY (granted_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_document_access project_document_access_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_access
    ADD CONSTRAINT project_document_access_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_document_access project_document_access_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_document_access
    ADD CONSTRAINT project_document_access_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_health_configs project_health_configs_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_configs
    ADD CONSTRAINT project_health_configs_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_health_history project_health_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_history
    ADD CONSTRAINT project_health_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_health_history project_health_history_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_history
    ADD CONSTRAINT project_health_history_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_health_risks project_health_risks_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_risks
    ADD CONSTRAINT project_health_risks_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_health_risks project_health_risks_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_risks
    ADD CONSTRAINT project_health_risks_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_health_snapshots project_health_snapshots_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_snapshots
    ADD CONSTRAINT project_health_snapshots_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_health_snapshots project_health_snapshots_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_health_snapshots
    ADD CONSTRAINT project_health_snapshots_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_members project_members_granted_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_members
    ADD CONSTRAINT project_members_granted_by_id_fkey FOREIGN KEY (granted_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_status_history project_status_history_changed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_status_history
    ADD CONSTRAINT project_status_history_changed_by_user_id_fkey FOREIGN KEY (changed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_status_history project_status_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_status_history
    ADD CONSTRAINT project_status_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_status_history project_status_history_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_status_history
    ADD CONSTRAINT project_status_history_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_task_access project_task_access_grant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_task_access
    ADD CONSTRAINT project_task_access_grant_id_fkey FOREIGN KEY (grant_id) REFERENCES public.project_access_grants(id) ON DELETE CASCADE;


--
-- Name: project_task_access project_task_access_granted_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_task_access
    ADD CONSTRAINT project_task_access_granted_by_id_fkey FOREIGN KEY (granted_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_task_access project_task_access_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_task_access
    ADD CONSTRAINT project_task_access_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_task_access project_task_access_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_task_access
    ADD CONSTRAINT project_task_access_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_task_access project_task_access_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_task_access
    ADD CONSTRAINT project_task_access_task_id_fkey FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE CASCADE;


--
-- Name: project_team_assignments project_team_assignments_assigned_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_team_assignments
    ADD CONSTRAINT project_team_assignments_assigned_by_id_fkey FOREIGN KEY (assigned_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: project_team_assignments project_team_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_team_assignments
    ADD CONSTRAINT project_team_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: project_team_assignments project_team_assignments_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_team_assignments
    ADD CONSTRAINT project_team_assignments_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: project_team_assignments project_team_assignments_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_team_assignments
    ADD CONSTRAINT project_team_assignments_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE RESTRICT;


--
-- Name: projects projects_created_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT projects_created_by_id_fkey FOREIGN KEY (created_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: projects projects_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT projects_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id) ON DELETE SET NULL;


--
-- Name: projects projects_team_lead_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.projects
    ADD CONSTRAINT projects_team_lead_id_fkey FOREIGN KEY (team_lead_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: reporting_relationships reporting_relationships_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reporting_relationships
    ADD CONSTRAINT reporting_relationships_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: reporting_relationships reporting_relationships_employee_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reporting_relationships
    ADD CONSTRAINT reporting_relationships_employee_user_id_fkey FOREIGN KEY (employee_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: reporting_relationships reporting_relationships_manager_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reporting_relationships
    ADD CONSTRAINT reporting_relationships_manager_user_id_fkey FOREIGN KEY (manager_user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: reporting_relationships reporting_relationships_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reporting_relationships
    ADD CONSTRAINT reporting_relationships_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: role_change_history role_change_history_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_change_history
    ADD CONSTRAINT role_change_history_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: role_change_history role_change_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_change_history
    ADD CONSTRAINT role_change_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: role_change_history role_change_history_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_change_history
    ADD CONSTRAINT role_change_history_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.org_roles(id) ON DELETE CASCADE;


--
-- Name: role_permissions role_permissions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT role_permissions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: role_scope_assignments role_scope_assignments_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_scope_assignments
    ADD CONSTRAINT role_scope_assignments_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.org_roles(id) ON DELETE CASCADE;


--
-- Name: saved_searches saved_searches_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.saved_searches
    ADD CONSTRAINT saved_searches_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: saved_searches saved_searches_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.saved_searches
    ADD CONSTRAINT saved_searches_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: task_assignments task_assignments_assigned_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_assignments
    ADD CONSTRAINT task_assignments_assigned_by_id_fkey FOREIGN KEY (assigned_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: task_assignments task_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_assignments
    ADD CONSTRAINT task_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: task_assignments task_assignments_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_assignments
    ADD CONSTRAINT task_assignments_task_id_fkey FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE CASCADE;


--
-- Name: task_assignments task_assignments_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_assignments
    ADD CONSTRAINT task_assignments_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: task_status_history task_status_history_changed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_status_history
    ADD CONSTRAINT task_status_history_changed_by_user_id_fkey FOREIGN KEY (changed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: task_status_history task_status_history_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_status_history
    ADD CONSTRAINT task_status_history_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: task_status_history task_status_history_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.task_status_history
    ADD CONSTRAINT task_status_history_task_id_fkey FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE CASCADE;


--
-- Name: team_activity team_activity_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_activity
    ADD CONSTRAINT team_activity_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: team_activity team_activity_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_activity
    ADD CONSTRAINT team_activity_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: team_activity team_activity_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_activity
    ADD CONSTRAINT team_activity_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE;


--
-- Name: team_lead_assignments team_lead_assignments_assigned_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_lead_assignments
    ADD CONSTRAINT team_lead_assignments_assigned_by_id_fkey FOREIGN KEY (assigned_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: team_lead_assignments team_lead_assignments_ended_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_lead_assignments
    ADD CONSTRAINT team_lead_assignments_ended_by_id_fkey FOREIGN KEY (ended_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: team_lead_assignments team_lead_assignments_lead_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_lead_assignments
    ADD CONSTRAINT team_lead_assignments_lead_employee_id_fkey FOREIGN KEY (lead_employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: team_lead_assignments team_lead_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_lead_assignments
    ADD CONSTRAINT team_lead_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: team_lead_assignments team_lead_assignments_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_lead_assignments
    ADD CONSTRAINT team_lead_assignments_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE;


--
-- Name: team_members team_members_added_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_members
    ADD CONSTRAINT team_members_added_by_id_fkey FOREIGN KEY (added_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: team_members team_members_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_members
    ADD CONSTRAINT team_members_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: team_members team_members_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_members
    ADD CONSTRAINT team_members_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: team_members team_members_removed_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_members
    ADD CONSTRAINT team_members_removed_by_id_fkey FOREIGN KEY (removed_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: team_members team_members_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_members
    ADD CONSTRAINT team_members_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE;


--
-- Name: team_permissions team_permissions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_permissions
    ADD CONSTRAINT team_permissions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: team_permissions team_permissions_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_permissions
    ADD CONSTRAINT team_permissions_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE;


--
-- Name: team_transfers team_transfers_from_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_from_department_id_fkey FOREIGN KEY (from_department_id) REFERENCES public.departments(id) ON DELETE SET NULL;


--
-- Name: team_transfers team_transfers_new_lead_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_new_lead_id_fkey FOREIGN KEY (new_lead_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: team_transfers team_transfers_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: team_transfers team_transfers_previous_lead_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_previous_lead_id_fkey FOREIGN KEY (previous_lead_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: team_transfers team_transfers_team_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_team_id_fkey FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE;


--
-- Name: team_transfers team_transfers_to_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_to_department_id_fkey FOREIGN KEY (to_department_id) REFERENCES public.departments(id) ON DELETE RESTRICT;


--
-- Name: team_transfers team_transfers_transferred_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.team_transfers
    ADD CONSTRAINT team_transfers_transferred_by_id_fkey FOREIGN KEY (transferred_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: teams teams_archived_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT teams_archived_by_id_fkey FOREIGN KEY (archived_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: teams teams_assistant_team_lead_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT teams_assistant_team_lead_id_fkey FOREIGN KEY (assistant_team_lead_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: teams teams_created_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT teams_created_by_id_fkey FOREIGN KEY (created_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: teams teams_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT teams_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: teams teams_reporting_manager_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teams
    ADD CONSTRAINT teams_reporting_manager_id_fkey FOREIGN KEY (reporting_manager_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: time_entries time_entries_meeting_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_meeting_id_fkey FOREIGN KEY (meeting_id) REFERENCES public.meetings(id) ON DELETE SET NULL;


--
-- Name: time_entries time_entries_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: time_entries time_entries_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE SET NULL;


--
-- Name: time_entries time_entries_task_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_task_id_fkey FOREIGN KEY (task_id) REFERENCES public.tasks(id) ON DELETE SET NULL;


--
-- Name: time_entries time_entries_timesheet_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_timesheet_id_fkey FOREIGN KEY (timesheet_id) REFERENCES public.timesheets(id) ON DELETE SET NULL;


--
-- Name: time_entries time_entries_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT time_entries_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: timesheets timesheets_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timesheets
    ADD CONSTRAINT timesheets_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: timesheets timesheets_reviewed_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timesheets
    ADD CONSTRAINT timesheets_reviewed_by_user_id_fkey FOREIGN KEY (reviewed_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: timesheets timesheets_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timesheets
    ADD CONSTRAINT timesheets_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_addresses user_addresses_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_addresses
    ADD CONSTRAINT user_addresses_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_certifications user_certifications_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_certifications
    ADD CONSTRAINT user_certifications_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_education user_education_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_education
    ADD CONSTRAINT user_education_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_emergency_contacts user_emergency_contacts_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_emergency_contacts
    ADD CONSTRAINT user_emergency_contacts_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_languages user_languages_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_languages
    ADD CONSTRAINT user_languages_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_login_events user_login_events_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_events
    ADD CONSTRAINT user_login_events_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_login_events user_login_events_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_events
    ADD CONSTRAINT user_login_events_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.user_sessions(id) ON DELETE SET NULL;


--
-- Name: user_login_events user_login_events_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_events
    ADD CONSTRAINT user_login_events_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_login_failures user_login_failures_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_failures
    ADD CONSTRAINT user_login_failures_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_login_failures user_login_failures_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_login_failures
    ADD CONSTRAINT user_login_failures_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_permission_overrides user_permission_overrides_granted_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permission_overrides
    ADD CONSTRAINT user_permission_overrides_granted_by_id_fkey FOREIGN KEY (granted_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: user_permission_overrides user_permission_overrides_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permission_overrides
    ADD CONSTRAINT user_permission_overrides_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_permission_overrides user_permission_overrides_revoked_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permission_overrides
    ADD CONSTRAINT user_permission_overrides_revoked_by_id_fkey FOREIGN KEY (revoked_by_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: user_permission_overrides user_permission_overrides_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permission_overrides
    ADD CONSTRAINT user_permission_overrides_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_preferences user_preferences_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_preferences
    ADD CONSTRAINT user_preferences_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_profiles user_profiles_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_profiles
    ADD CONSTRAINT user_profiles_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_project_activity_cursors user_project_activity_cursors_last_viewed_activity_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_project_activity_cursors
    ADD CONSTRAINT user_project_activity_cursors_last_viewed_activity_id_fkey FOREIGN KEY (last_viewed_activity_id) REFERENCES public.activity_events(id) ON DELETE SET NULL;


--
-- Name: user_project_activity_cursors user_project_activity_cursors_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_project_activity_cursors
    ADD CONSTRAINT user_project_activity_cursors_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_project_activity_cursors user_project_activity_cursors_project_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_project_activity_cursors
    ADD CONSTRAINT user_project_activity_cursors_project_id_fkey FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;


--
-- Name: user_project_activity_cursors user_project_activity_cursors_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_project_activity_cursors
    ADD CONSTRAINT user_project_activity_cursors_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments user_role_assignments_assigned_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_assigned_by_user_id_fkey FOREIGN KEY (assigned_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;


--
-- Name: user_role_assignments user_role_assignments_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments user_role_assignments_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.org_roles(id) ON DELETE CASCADE;


--
-- Name: user_role_assignments user_role_assignments_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_assignments
    ADD CONSTRAINT user_role_assignments_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_security_events user_security_events_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_security_events
    ADD CONSTRAINT user_security_events_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_security_events user_security_events_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_security_events
    ADD CONSTRAINT user_security_events_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_sessions user_sessions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_sessions
    ADD CONSTRAINT user_sessions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: user_sessions user_sessions_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_sessions
    ADD CONSTRAINT user_sessions_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_skills user_skills_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_skills
    ADD CONSTRAINT user_skills_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_work_experiences user_work_experiences_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_work_experiences
    ADD CONSTRAINT user_work_experiences_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: workspace_integrations workspace_integrations_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_integrations
    ADD CONSTRAINT workspace_integrations_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: workspace_role_permissions workspace_role_permissions_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_role_permissions
    ADD CONSTRAINT workspace_role_permissions_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: workspace_roles workspace_roles_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_roles
    ADD CONSTRAINT workspace_roles_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: workspace_security_policies workspace_security_policies_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_security_policies
    ADD CONSTRAINT workspace_security_policies_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- Name: workspace_settings workspace_settings_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workspace_settings
    ADD CONSTRAINT workspace_settings_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--


