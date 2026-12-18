CREATE TABLE IF NOT EXISTS public.project_document_history (
    id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    document_id uuid NOT NULL,
    editor_id uuid NOT NULL,
    action character varying(30) NOT NULL,
    changed_fields character varying(255) NOT NULL,
    previous_title character varying(255),
    new_title character varying(255),
    previous_category character varying(50),
    new_category character varying(50),
    previous_content text,
    new_content text,
    edited_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT project_document_history_pkey PRIMARY KEY (id),
    CONSTRAINT fk_pdh_org FOREIGN KEY (organization_id) REFERENCES public.organizations(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdh_project FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdh_doc FOREIGN KEY (document_id) REFERENCES public.project_documents(id) ON DELETE CASCADE,
    CONSTRAINT fk_pdh_editor FOREIGN KEY (editor_id) REFERENCES public.users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_pdh_doc_edited ON public.project_document_history (document_id, edited_at DESC);
CREATE INDEX IF NOT EXISTS idx_pdh_project ON public.project_document_history (project_id);
