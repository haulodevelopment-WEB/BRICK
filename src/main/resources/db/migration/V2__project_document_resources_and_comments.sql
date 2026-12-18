CREATE TABLE IF NOT EXISTS public.project_document_resources (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    document_id uuid NOT NULL,
    resource_type character varying(20) NOT NULL,
    label character varying(160) NOT NULL,
    url character varying(1000) NOT NULL,
    mime_type character varying(100),
    file_size_bytes bigint,
    added_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT project_document_resources_pkey PRIMARY KEY (id),
    CONSTRAINT fk_pdr_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdr_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdr_doc FOREIGN KEY (document_id) REFERENCES public.project_documents(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdr_added_by FOREIGN KEY (added_by_id) REFERENCES public.users(id) ON DELETE SET NULL,
    CONSTRAINT chk_pdr_type CHECK (resource_type IN ('IMAGE', 'URL'))
);

CREATE INDEX IF NOT EXISTS idx_pdr_doc_created ON public.project_document_resources (document_id, created_at);
CREATE INDEX IF NOT EXISTS idx_pdr_project ON public.project_document_resources (project_id);

CREATE TABLE IF NOT EXISTS public.project_document_comments (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    document_id uuid NOT NULL,
    author_id uuid NOT NULL,
    parent_comment_id uuid,
    body text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT project_document_comments_pkey PRIMARY KEY (id),
    CONSTRAINT fk_pdc_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdc_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdc_doc FOREIGN KEY (document_id) REFERENCES public.project_documents(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdc_author FOREIGN KEY (author_id) REFERENCES public.users(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdc_parent FOREIGN KEY (parent_comment_id) REFERENCES public.project_document_comments(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_pdc_doc_created ON public.project_document_comments (document_id, created_at);
CREATE INDEX IF NOT EXISTS idx_pdc_project ON public.project_document_comments (project_id);
