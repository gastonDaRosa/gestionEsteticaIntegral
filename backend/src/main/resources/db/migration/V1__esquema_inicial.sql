--
-- PostgreSQL database dump
--


-- Dumped from database version 16.15
-- Dumped by pg_dump version 16.15


--
-- Name: access_identities; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.access_identities (
    created_at timestamp(6) with time zone NOT NULL,
    last_used_at timestamp(6) with time zone,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    provider character varying(20) NOT NULL,
    password_hash character varying(100),
    provider_subject character varying(254) NOT NULL,
    CONSTRAINT access_identities_provider_check CHECK (((provider)::text = ANY ((ARRAY['LOCAL'::character varying, 'GOOGLE'::character varying])::text[])))
);


--
-- Name: account_invitations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.account_invitations (
    email_change boolean NOT NULL,
    enable_on_activation boolean NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    used_at timestamp(6) with time zone,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    email character varying(255),
    token_hash character varying(255) NOT NULL
);


--
-- Name: agenda_configuration; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agenda_configuration (
    id bigint NOT NULL,
    version bigint NOT NULL,
    definition text NOT NULL
);


--
-- Name: attendances; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendances (
    recorded_at timestamp(6) without time zone NOT NULL,
    booking_id uuid NOT NULL,
    id uuid NOT NULL,
    outcome character varying(20) NOT NULL,
    CONSTRAINT attendances_outcome_check CHECK (((outcome)::text = ANY ((ARRAY['ATTENDED'::character varying, 'NO_SHOW'::character varying])::text[])))
);


--
-- Name: audit_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_logs (
    occurred_at timestamp(6) with time zone NOT NULL,
    actor_user_id uuid,
    entity_id uuid NOT NULL,
    id uuid NOT NULL,
    entity character varying(100) NOT NULL,
    new_state text,
    previous_state text
);


--
-- Name: bank_transfer_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bank_transfer_settings (
    currency character varying(20),
    id character varying(20) NOT NULL,
    account_type character varying(80),
    account_number character varying(100),
    bank_name character varying(120),
    account_holder character varying(150),
    instructions character varying(1000)
);


--
-- Name: bookings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bookings (
    agreed_deposit numeric(12,2) NOT NULL,
    agreed_price numeric(12,2) NOT NULL,
    cancelled_at timestamp(6) without time zone,
    ends_at timestamp(6) without time zone NOT NULL,
    held_until timestamp(6) without time zone,
    starts_at timestamp(6) without time zone NOT NULL,
    client_id uuid NOT NULL,
    id uuid NOT NULL,
    professional_service_id uuid NOT NULL,
    request_key uuid,
    transfer_currency character varying(20),
    payment_method character varying(30),
    status character varying(45) NOT NULL,
    transfer_account_type character varying(80),
    transfer_account_number character varying(100),
    transfer_bank_name character varying(120),
    request_signature character varying(128),
    transfer_account_holder character varying(150),
    cancellation_reason character varying(500),
    transfer_instructions character varying(1000),
    CONSTRAINT bookings_payment_method_check CHECK (((payment_method)::text = ANY ((ARRAY['MERCADO_PAGO'::character varying, 'BANK_TRANSFER'::character varying, 'CASH'::character varying])::text[]))),
    CONSTRAINT bookings_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING_PAYMENT'::character varying, 'PENDING_TRANSFER_VALIDATION'::character varying, 'PENDING_CASH_APPROVAL'::character varying, 'CONFIRMED'::character varying, 'EXPIRED'::character varying, 'CANCELLED_BY_CLIENT'::character varying, 'CANCELLED_BY_BUSINESS'::character varying, 'PENDING_ATTENDANCE_CONFIRMATION'::character varying, 'ATTENDED'::character varying, 'NO_SHOW'::character varying])::text[])))
);


--
-- Name: clients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.clients (
    created_at timestamp(6) with time zone NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    registration_source character varying(20) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100),
    CONSTRAINT clients_registration_source_check CHECK (((registration_source)::text = ANY ((ARRAY['WEB'::character varying, 'WHATSAPP'::character varying, 'ADMINISTRATIVE'::character varying])::text[])))
);


--
-- Name: form_answers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_answers (
    recorded_at timestamp(6) with time zone NOT NULL,
    field_id uuid NOT NULL,
    id uuid NOT NULL,
    submission_id uuid NOT NULL,
    value_json jsonb NOT NULL
);


--
-- Name: form_fields; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_fields (
    "position" integer NOT NULL,
    required boolean NOT NULL,
    id uuid NOT NULL,
    section_id uuid NOT NULL,
    type character varying(20) NOT NULL,
    unit character varying(40),
    field_key character varying(80) NOT NULL,
    label character varying(200) NOT NULL,
    options_json jsonb,
    validation_json jsonb,
    CONSTRAINT form_fields_type_check CHECK (((type)::text = ANY ((ARRAY['TEXT'::character varying, 'LONG_TEXT'::character varying, 'BOOLEAN'::character varying, 'NUMBER'::character varying, 'DATE'::character varying, 'SINGLE_SELECT'::character varying, 'MULTI_SELECT'::character varying, 'SCALE'::character varying])::text[])))
);


--
-- Name: form_sections; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_sections (
    "position" integer NOT NULL,
    id uuid NOT NULL,
    version_id uuid NOT NULL,
    scope character varying(20) NOT NULL,
    title character varying(150) NOT NULL,
    CONSTRAINT form_sections_scope_check CHECK (((scope)::text = ANY ((ARRAY['CLIENT'::character varying, 'ATTENDANCE'::character varying])::text[])))
);


--
-- Name: form_submissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_submissions (
    created_at timestamp(6) with time zone NOT NULL,
    submitted_at timestamp(6) with time zone,
    attendance_id uuid,
    client_id uuid NOT NULL,
    completed_by_user_id uuid NOT NULL,
    id uuid NOT NULL,
    version_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    CONSTRAINT form_submissions_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'SUBMITTED'::character varying, 'VOIDED'::character varying])::text[])))
);


--
-- Name: form_templates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_templates (
    active boolean NOT NULL,
    id uuid NOT NULL,
    service_id uuid,
    code character varying(80) NOT NULL,
    name character varying(150) NOT NULL
);


--
-- Name: form_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.form_versions (
    version_number integer NOT NULL,
    published_at timestamp(6) with time zone,
    id uuid NOT NULL,
    template_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    CONSTRAINT form_versions_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'RETIRED'::character varying])::text[])))
);


--
-- Name: frequent_content; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.frequent_content (
    active boolean NOT NULL,
    id uuid NOT NULL,
    service_id uuid,
    topic character varying(150) NOT NULL,
    answer text NOT NULL
);


--
-- Name: late_payment_incidents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.late_payment_incidents (
    created_at timestamp(6) without time zone NOT NULL,
    follow_up_due_at timestamp(6) without time zone NOT NULL,
    resolved_at timestamp(6) without time zone,
    booking_id uuid NOT NULL,
    id uuid NOT NULL,
    payment_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    reason character varying(500) NOT NULL,
    CONSTRAINT late_payment_incidents_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'OVERDUE'::character varying, 'RESOLVED'::character varying])::text[])))
);


--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notifications (
    read boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    booking_id uuid,
    client_id uuid,
    id uuid NOT NULL,
    user_id uuid,
    channel character varying(20) NOT NULL,
    destination_phone character varying(32) NOT NULL,
    event_type character varying(100) NOT NULL,
    CONSTRAINT notifications_check CHECK (((client_id IS NULL) <> (user_id IS NULL)))
);


--
-- Name: payment_proofs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_proofs (
    reviewed_at timestamp(6) without time zone,
    id uuid NOT NULL,
    payment_id uuid NOT NULL,
    review_status character varying(20) NOT NULL,
    file_reference character varying(500) NOT NULL,
    CONSTRAINT payment_proofs_review_status_check CHECK (((review_status)::text = ANY ((ARRAY['PENDING'::character varying, 'ACCEPTED'::character varying, 'REJECTED'::character varying])::text[])))
);


--
-- Name: payment_resolutions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_resolutions (
    amount numeric(12,2) NOT NULL,
    resolved_at timestamp(6) without time zone NOT NULL,
    id uuid NOT NULL,
    payment_id uuid NOT NULL,
    responsible_user_id uuid NOT NULL,
    voucher_id uuid,
    type character varying(30) NOT NULL,
    reason character varying(500) NOT NULL,
    CONSTRAINT payment_resolutions_type_check CHECK (((type)::text = ANY ((ARRAY['REFUND'::character varying, 'SAME_SERVICE_CREDIT'::character varying])::text[])))
);


--
-- Name: payments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payments (
    amount numeric(12,2) NOT NULL,
    collected_at timestamp(6) without time zone,
    created_at timestamp(6) without time zone NOT NULL,
    purpose character varying(15) NOT NULL,
    booking_id uuid,
    id uuid NOT NULL,
    purchase_id uuid,
    method character varying(30) NOT NULL,
    status character varying(30) NOT NULL,
    external_reference character varying(150),
    status_reason character varying(500),
    CONSTRAINT payments_check CHECK ((((booking_id IS NULL) AND (purchase_id IS NOT NULL)) OR ((booking_id IS NOT NULL) AND (purchase_id IS NULL)))),
    CONSTRAINT payments_method_check CHECK (((method)::text = ANY ((ARRAY['MERCADO_PAGO'::character varying, 'BANK_TRANSFER'::character varying, 'CASH'::character varying])::text[]))),
    CONSTRAINT payments_purpose_check CHECK (((purpose)::text = ANY ((ARRAY['FULL'::character varying, 'DEPOSIT'::character varying, 'BALANCE'::character varying])::text[]))),
    CONSTRAINT payments_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'PENDING_VALIDATION'::character varying, 'PENDING_COLLECTION'::character varying, 'APPROVED'::character varying, 'APPROVED_BUT_BLOCKED'::character varying, 'REJECTED'::character varying, 'REFUNDED'::character varying, 'COMPENSATED'::character varying])::text[])))
);


--
-- Name: professional_availabilities; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.professional_availabilities (
    effective_from date NOT NULL,
    effective_until date,
    enabled boolean NOT NULL,
    end_time time(0) without time zone NOT NULL,
    start_time time(0) without time zone NOT NULL,
    weekday integer NOT NULL,
    id uuid NOT NULL,
    professional_id uuid NOT NULL,
    CONSTRAINT professional_availabilities_weekday_check CHECK (((weekday <= 7) AND (weekday >= 1)))
);


--
-- Name: professional_blocks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.professional_blocks (
    created_at timestamp(6) with time zone NOT NULL,
    ends_at timestamp(6) without time zone NOT NULL,
    starts_at timestamp(6) without time zone NOT NULL,
    id uuid NOT NULL,
    professional_id uuid NOT NULL,
    reason character varying(500) NOT NULL
);


--
-- Name: professional_services; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.professional_services (
    enabled boolean NOT NULL,
    id uuid NOT NULL,
    professional_id uuid NOT NULL,
    service_id uuid NOT NULL,
    availability_mode character varying(30) NOT NULL,
    CONSTRAINT professional_services_availability_mode_check CHECK (((availability_mode)::text = ANY ((ARRAY['CENTER_HOURS'::character varying, 'GENERAL'::character varying, 'SPECIFIC_WINDOWS'::character varying])::text[])))
);


--
-- Name: professionals; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.professionals (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    name character varying(150) NOT NULL
);


--
-- Name: recurring_service_availabilities; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.recurring_service_availabilities (
    effective_from date NOT NULL,
    effective_until date,
    end_time time(0) without time zone NOT NULL,
    exclusive_for_professional boolean NOT NULL,
    published boolean NOT NULL,
    start_time time(0) without time zone NOT NULL,
    week_of_month integer,
    weekday integer NOT NULL,
    id uuid NOT NULL,
    professional_service_id uuid NOT NULL,
    CONSTRAINT recurring_service_availabilities_week_of_month_check CHECK (((week_of_month >= 1) AND (week_of_month <= 5))),
    CONSTRAINT recurring_service_availabilities_weekday_check CHECK (((weekday <= 7) AND (weekday >= 1)))
);


--
-- Name: reminders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reminders (
    read boolean NOT NULL,
    scheduled_at timestamp(6) with time zone NOT NULL,
    client_id uuid NOT NULL,
    id uuid NOT NULL
);


--
-- Name: service_availabilities; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.service_availabilities (
    exclusive_for_professional boolean NOT NULL,
    published boolean NOT NULL,
    ends_at timestamp(6) without time zone NOT NULL,
    starts_at timestamp(6) without time zone NOT NULL,
    id uuid NOT NULL,
    professional_service_id uuid NOT NULL
);


--
-- Name: services; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.services (
    current_deposit numeric(12,2) NOT NULL,
    current_price numeric(12,2) NOT NULL,
    duration_minutes integer NOT NULL,
    waiting_minutes integer DEFAULT 0 NOT NULL,
    id uuid NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    name character varying(150) NOT NULL,
    conditions character varying(4000),
    description character varying(4000),
    CONSTRAINT services_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'INACTIVE'::character varying])::text[])))
);


--
-- Name: user_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_permissions (
    user_id uuid NOT NULL,
    permission character varying(255) NOT NULL,
    CONSTRAINT user_permissions_permission_check CHECK (((permission)::text = ANY ((ARRAY['MANAGE_SERVICES'::character varying, 'MANAGE_AGENDA'::character varying])::text[])))
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    created_at timestamp(6) with time zone NOT NULL,
    last_access_at timestamp(6) with time zone,
    id uuid NOT NULL,
    role character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    phone character varying(32),
    display_name character varying(200),
    email_access character varying(254),
    CONSTRAINT users_role_check CHECK (((role)::text = ANY ((ARRAY['ADMIN'::character varying, 'COLLABORATOR'::character varying, 'CUSTOMER'::character varying])::text[]))),
    CONSTRAINT users_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'BLOCKED'::character varying, 'DISABLED'::character varying])::text[])))
);


--
-- Name: voucher_lines; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.voucher_lines (
    sessions_included integer NOT NULL,
    id uuid NOT NULL,
    service_id uuid NOT NULL,
    voucher_id uuid NOT NULL
);


--
-- Name: voucher_movements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.voucher_movements (
    quantity integer NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    booking_id uuid,
    id uuid NOT NULL,
    voucher_line_id uuid NOT NULL,
    type character varying(30) NOT NULL,
    CONSTRAINT voucher_movements_type_check CHECK (((type)::text = ANY ((ARRAY['ISSUE'::character varying, 'RESERVE'::character varying, 'USE'::character varying, 'RELEASE'::character varying, 'ADJUST_INCREASE'::character varying, 'ADJUST_DECREASE'::character varying])::text[])))
);


--
-- Name: voucher_purchases; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.voucher_purchases (
    agreed_price numeric(12,2) NOT NULL,
    purchased_at timestamp(6) without time zone NOT NULL,
    buyer_id uuid NOT NULL,
    id uuid NOT NULL,
    voucher_type_id uuid NOT NULL,
    destination character varying(20) NOT NULL,
    status character varying(30) NOT NULL,
    CONSTRAINT voucher_purchases_destination_check CHECK (((destination)::text = ANY ((ARRAY['PERSONAL'::character varying, 'GIFT'::character varying])::text[]))),
    CONSTRAINT voucher_purchases_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING_PAYMENT'::character varying, 'PENDING_VALIDATION'::character varying, 'PAID'::character varying, 'ISSUED'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: voucher_type_services; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.voucher_type_services (
    sessions_included integer NOT NULL,
    service_id uuid NOT NULL,
    voucher_type_id uuid NOT NULL
);


--
-- Name: voucher_types; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.voucher_types (
    price numeric(12,2) NOT NULL,
    validity_months integer NOT NULL,
    id uuid NOT NULL,
    name character varying(150) NOT NULL
);


--
-- Name: vouchers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vouchers (
    expires_on date NOT NULL,
    issued_at timestamp(6) without time zone NOT NULL,
    holder_id uuid NOT NULL,
    id uuid NOT NULL,
    purchase_id uuid,
    voucher_type_id uuid NOT NULL,
    origin character varying(30) NOT NULL,
    CONSTRAINT vouchers_origin_check CHECK (((origin)::text = ANY ((ARRAY['WEB_PURCHASE'::character varying, 'ADMINISTRATIVE'::character varying, 'COMPENSATION'::character varying])::text[])))
);


--
-- Name: access_identities access_identities_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.access_identities
    ADD CONSTRAINT access_identities_pkey PRIMARY KEY (id);


--
-- Name: access_identities access_identities_provider_provider_subject_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.access_identities
    ADD CONSTRAINT access_identities_provider_provider_subject_key UNIQUE (provider, provider_subject);


--
-- Name: account_invitations account_invitations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.account_invitations
    ADD CONSTRAINT account_invitations_pkey PRIMARY KEY (id);


--
-- Name: account_invitations account_invitations_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.account_invitations
    ADD CONSTRAINT account_invitations_token_hash_key UNIQUE (token_hash);


--
-- Name: agenda_configuration agenda_configuration_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agenda_configuration
    ADD CONSTRAINT agenda_configuration_pkey PRIMARY KEY (id);


--
-- Name: attendances attendances_booking_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendances
    ADD CONSTRAINT attendances_booking_id_key UNIQUE (booking_id);


--
-- Name: attendances attendances_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendances
    ADD CONSTRAINT attendances_pkey PRIMARY KEY (id);


--
-- Name: audit_logs audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);


--
-- Name: bank_transfer_settings bank_transfer_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_transfer_settings
    ADD CONSTRAINT bank_transfer_settings_pkey PRIMARY KEY (id);


--
-- Name: bookings bookings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT bookings_pkey PRIMARY KEY (id);


--
-- Name: clients clients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clients
    ADD CONSTRAINT clients_pkey PRIMARY KEY (id);


--
-- Name: clients clients_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clients
    ADD CONSTRAINT clients_user_id_key UNIQUE (user_id);


--
-- Name: form_answers form_answers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_answers
    ADD CONSTRAINT form_answers_pkey PRIMARY KEY (id);


--
-- Name: form_fields form_fields_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_fields
    ADD CONSTRAINT form_fields_pkey PRIMARY KEY (id);


--
-- Name: form_sections form_sections_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_sections
    ADD CONSTRAINT form_sections_pkey PRIMARY KEY (id);


--
-- Name: form_submissions form_submissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_submissions
    ADD CONSTRAINT form_submissions_pkey PRIMARY KEY (id);


--
-- Name: form_templates form_templates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_templates
    ADD CONSTRAINT form_templates_pkey PRIMARY KEY (id);


--
-- Name: form_versions form_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_versions
    ADD CONSTRAINT form_versions_pkey PRIMARY KEY (id);


--
-- Name: frequent_content frequent_content_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.frequent_content
    ADD CONSTRAINT frequent_content_pkey PRIMARY KEY (id);


--
-- Name: late_payment_incidents late_payment_incidents_payment_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_payment_incidents
    ADD CONSTRAINT late_payment_incidents_payment_id_key UNIQUE (payment_id);


--
-- Name: late_payment_incidents late_payment_incidents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_payment_incidents
    ADD CONSTRAINT late_payment_incidents_pkey PRIMARY KEY (id);


--
-- Name: notifications notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);


--
-- Name: payment_proofs payment_proofs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_proofs
    ADD CONSTRAINT payment_proofs_pkey PRIMARY KEY (id);


--
-- Name: payment_resolutions payment_resolutions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_resolutions
    ADD CONSTRAINT payment_resolutions_pkey PRIMARY KEY (id);


--
-- Name: payment_resolutions payment_resolutions_voucher_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_resolutions
    ADD CONSTRAINT payment_resolutions_voucher_id_key UNIQUE (voucher_id);


--
-- Name: payments payments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT payments_pkey PRIMARY KEY (id);


--
-- Name: professional_availabilities professional_availabilities_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_availabilities
    ADD CONSTRAINT professional_availabilities_pkey PRIMARY KEY (id);


--
-- Name: professional_blocks professional_blocks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_blocks
    ADD CONSTRAINT professional_blocks_pkey PRIMARY KEY (id);


--
-- Name: professional_services professional_services_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_services
    ADD CONSTRAINT professional_services_pkey PRIMARY KEY (id);


--
-- Name: professionals professionals_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professionals
    ADD CONSTRAINT professionals_pkey PRIMARY KEY (id);


--
-- Name: professionals professionals_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professionals
    ADD CONSTRAINT professionals_user_id_key UNIQUE (user_id);


--
-- Name: recurring_service_availabilities recurring_service_availabilities_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recurring_service_availabilities
    ADD CONSTRAINT recurring_service_availabilities_pkey PRIMARY KEY (id);


--
-- Name: reminders reminders_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reminders
    ADD CONSTRAINT reminders_pkey PRIMARY KEY (id);


--
-- Name: service_availabilities service_availabilities_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.service_availabilities
    ADD CONSTRAINT service_availabilities_pkey PRIMARY KEY (id);


--
-- Name: services services_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.services
    ADD CONSTRAINT services_pkey PRIMARY KEY (id);


--
-- Name: bookings uk_bookings_client_request_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT uk_bookings_client_request_key UNIQUE (client_id, request_key);


--
-- Name: form_answers uk_form_answers_submission_field; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_answers
    ADD CONSTRAINT uk_form_answers_submission_field UNIQUE (submission_id, field_id);


--
-- Name: form_fields uk_form_fields_section_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_fields
    ADD CONSTRAINT uk_form_fields_section_key UNIQUE (section_id, field_key);


--
-- Name: form_fields uk_form_fields_section_position; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_fields
    ADD CONSTRAINT uk_form_fields_section_position UNIQUE (section_id, "position");


--
-- Name: form_sections uk_form_sections_version_position; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_sections
    ADD CONSTRAINT uk_form_sections_version_position UNIQUE (version_id, "position");


--
-- Name: form_templates uk_form_templates_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_templates
    ADD CONSTRAINT uk_form_templates_code UNIQUE (code);


--
-- Name: form_versions uk_form_versions_template_number; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_versions
    ADD CONSTRAINT uk_form_versions_template_number UNIQUE (template_id, version_number);


--
-- Name: professional_services uk_professional_services_professional_service; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_services
    ADD CONSTRAINT uk_professional_services_professional_service UNIQUE (professional_id, service_id);


--
-- Name: voucher_lines uk_voucher_lines_voucher_service; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_lines
    ADD CONSTRAINT uk_voucher_lines_voucher_service UNIQUE (voucher_id, service_id);


--
-- Name: user_permissions user_permissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permissions
    ADD CONSTRAINT user_permissions_pkey PRIMARY KEY (user_id, permission);


--
-- Name: users users_email_access_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_email_access_key UNIQUE (email_access);


--
-- Name: users users_phone_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_phone_key UNIQUE (phone);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: voucher_lines voucher_lines_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_lines
    ADD CONSTRAINT voucher_lines_pkey PRIMARY KEY (id);


--
-- Name: voucher_movements voucher_movements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_movements
    ADD CONSTRAINT voucher_movements_pkey PRIMARY KEY (id);


--
-- Name: voucher_purchases voucher_purchases_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_purchases
    ADD CONSTRAINT voucher_purchases_pkey PRIMARY KEY (id);


--
-- Name: voucher_type_services voucher_type_services_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_type_services
    ADD CONSTRAINT voucher_type_services_pkey PRIMARY KEY (service_id, voucher_type_id);


--
-- Name: voucher_types voucher_types_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_types
    ADD CONSTRAINT voucher_types_pkey PRIMARY KEY (id);


--
-- Name: vouchers vouchers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vouchers
    ADD CONSTRAINT vouchers_pkey PRIMARY KEY (id);


--
-- Name: vouchers vouchers_purchase_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vouchers
    ADD CONSTRAINT vouchers_purchase_id_key UNIQUE (purchase_id);


--
-- Name: access_identities fk833hwemhff1os4702hnthy01b; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.access_identities
    ADD CONSTRAINT fk833hwemhff1os4702hnthy01b FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: attendances fk_attendances_booking; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendances
    ADD CONSTRAINT fk_attendances_booking FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: audit_logs fk_audit_logs_actor; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_user_id) REFERENCES public.users(id);


--
-- Name: bookings fk_bookings_client; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT fk_bookings_client FOREIGN KEY (client_id) REFERENCES public.clients(id);


--
-- Name: bookings fk_bookings_professional_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT fk_bookings_professional_service FOREIGN KEY (professional_service_id) REFERENCES public.professional_services(id);


--
-- Name: clients fk_clients_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clients
    ADD CONSTRAINT fk_clients_user FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: form_answers fk_form_answers_field; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_answers
    ADD CONSTRAINT fk_form_answers_field FOREIGN KEY (field_id) REFERENCES public.form_fields(id);


--
-- Name: form_answers fk_form_answers_submission; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_answers
    ADD CONSTRAINT fk_form_answers_submission FOREIGN KEY (submission_id) REFERENCES public.form_submissions(id);


--
-- Name: form_fields fk_form_fields_section; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_fields
    ADD CONSTRAINT fk_form_fields_section FOREIGN KEY (section_id) REFERENCES public.form_sections(id);


--
-- Name: form_sections fk_form_sections_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_sections
    ADD CONSTRAINT fk_form_sections_version FOREIGN KEY (version_id) REFERENCES public.form_versions(id);


--
-- Name: form_submissions fk_form_submissions_attendance; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_submissions
    ADD CONSTRAINT fk_form_submissions_attendance FOREIGN KEY (attendance_id) REFERENCES public.attendances(id);


--
-- Name: form_submissions fk_form_submissions_author; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_submissions
    ADD CONSTRAINT fk_form_submissions_author FOREIGN KEY (completed_by_user_id) REFERENCES public.users(id);


--
-- Name: form_submissions fk_form_submissions_client; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_submissions
    ADD CONSTRAINT fk_form_submissions_client FOREIGN KEY (client_id) REFERENCES public.clients(id);


--
-- Name: form_submissions fk_form_submissions_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_submissions
    ADD CONSTRAINT fk_form_submissions_version FOREIGN KEY (version_id) REFERENCES public.form_versions(id);


--
-- Name: form_templates fk_form_templates_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_templates
    ADD CONSTRAINT fk_form_templates_service FOREIGN KEY (service_id) REFERENCES public.services(id);


--
-- Name: form_versions fk_form_versions_template; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.form_versions
    ADD CONSTRAINT fk_form_versions_template FOREIGN KEY (template_id) REFERENCES public.form_templates(id);


--
-- Name: frequent_content fk_frequent_content_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.frequent_content
    ADD CONSTRAINT fk_frequent_content_service FOREIGN KEY (service_id) REFERENCES public.services(id);


--
-- Name: late_payment_incidents fk_late_payment_incidents_booking; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_payment_incidents
    ADD CONSTRAINT fk_late_payment_incidents_booking FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: late_payment_incidents fk_late_payment_incidents_payment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_payment_incidents
    ADD CONSTRAINT fk_late_payment_incidents_payment FOREIGN KEY (payment_id) REFERENCES public.payments(id);


--
-- Name: notifications fk_notifications_booking; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notifications_booking FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: notifications fk_notifications_client; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notifications_client FOREIGN KEY (client_id) REFERENCES public.clients(id);


--
-- Name: notifications fk_notifications_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: payment_proofs fk_payment_proofs_payment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_proofs
    ADD CONSTRAINT fk_payment_proofs_payment FOREIGN KEY (payment_id) REFERENCES public.payments(id);


--
-- Name: payment_resolutions fk_payment_resolutions_payment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_resolutions
    ADD CONSTRAINT fk_payment_resolutions_payment FOREIGN KEY (payment_id) REFERENCES public.payments(id);


--
-- Name: payment_resolutions fk_payment_resolutions_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_resolutions
    ADD CONSTRAINT fk_payment_resolutions_user FOREIGN KEY (responsible_user_id) REFERENCES public.users(id);


--
-- Name: payment_resolutions fk_payment_resolutions_voucher; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_resolutions
    ADD CONSTRAINT fk_payment_resolutions_voucher FOREIGN KEY (voucher_id) REFERENCES public.vouchers(id);


--
-- Name: payments fk_payments_booking; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: payments fk_payments_purchase; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_purchase FOREIGN KEY (purchase_id) REFERENCES public.voucher_purchases(id);


--
-- Name: professional_availabilities fk_professional_availabilities_professional; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_availabilities
    ADD CONSTRAINT fk_professional_availabilities_professional FOREIGN KEY (professional_id) REFERENCES public.professionals(id);


--
-- Name: professional_blocks fk_professional_blocks_professional; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_blocks
    ADD CONSTRAINT fk_professional_blocks_professional FOREIGN KEY (professional_id) REFERENCES public.professionals(id);


--
-- Name: professional_services fk_professional_services_professional; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_services
    ADD CONSTRAINT fk_professional_services_professional FOREIGN KEY (professional_id) REFERENCES public.professionals(id);


--
-- Name: professional_services fk_professional_services_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_services
    ADD CONSTRAINT fk_professional_services_service FOREIGN KEY (service_id) REFERENCES public.services(id);


--
-- Name: professionals fk_professionals_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professionals
    ADD CONSTRAINT fk_professionals_user FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: recurring_service_availabilities fk_recurring_service_availabilities_offering; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recurring_service_availabilities
    ADD CONSTRAINT fk_recurring_service_availabilities_offering FOREIGN KEY (professional_service_id) REFERENCES public.professional_services(id);


--
-- Name: reminders fk_reminders_client; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reminders
    ADD CONSTRAINT fk_reminders_client FOREIGN KEY (client_id) REFERENCES public.clients(id);


--
-- Name: service_availabilities fk_service_availabilities_professional_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.service_availabilities
    ADD CONSTRAINT fk_service_availabilities_professional_service FOREIGN KEY (professional_service_id) REFERENCES public.professional_services(id);


--
-- Name: voucher_lines fk_voucher_lines_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_lines
    ADD CONSTRAINT fk_voucher_lines_service FOREIGN KEY (service_id) REFERENCES public.services(id);


--
-- Name: voucher_lines fk_voucher_lines_voucher; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_lines
    ADD CONSTRAINT fk_voucher_lines_voucher FOREIGN KEY (voucher_id) REFERENCES public.vouchers(id);


--
-- Name: voucher_movements fk_voucher_movements_booking; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_movements
    ADD CONSTRAINT fk_voucher_movements_booking FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: voucher_movements fk_voucher_movements_line; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_movements
    ADD CONSTRAINT fk_voucher_movements_line FOREIGN KEY (voucher_line_id) REFERENCES public.voucher_lines(id);


--
-- Name: voucher_purchases fk_voucher_purchases_buyer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_purchases
    ADD CONSTRAINT fk_voucher_purchases_buyer FOREIGN KEY (buyer_id) REFERENCES public.clients(id);


--
-- Name: voucher_purchases fk_voucher_purchases_type; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_purchases
    ADD CONSTRAINT fk_voucher_purchases_type FOREIGN KEY (voucher_type_id) REFERENCES public.voucher_types(id);


--
-- Name: voucher_type_services fk_voucher_type_services_service; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_type_services
    ADD CONSTRAINT fk_voucher_type_services_service FOREIGN KEY (service_id) REFERENCES public.services(id);


--
-- Name: voucher_type_services fk_voucher_type_services_type; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.voucher_type_services
    ADD CONSTRAINT fk_voucher_type_services_type FOREIGN KEY (voucher_type_id) REFERENCES public.voucher_types(id);


--
-- Name: vouchers fk_vouchers_holder; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vouchers
    ADD CONSTRAINT fk_vouchers_holder FOREIGN KEY (holder_id) REFERENCES public.clients(id);


--
-- Name: vouchers fk_vouchers_purchase; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vouchers
    ADD CONSTRAINT fk_vouchers_purchase FOREIGN KEY (purchase_id) REFERENCES public.voucher_purchases(id);


--
-- Name: vouchers fk_vouchers_type; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vouchers
    ADD CONSTRAINT fk_vouchers_type FOREIGN KEY (voucher_type_id) REFERENCES public.voucher_types(id);


--
-- Name: user_permissions fkkowxl8b2bngrxd1gafh13005u; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_permissions
    ADD CONSTRAINT fkkowxl8b2bngrxd1gafh13005u FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- PostgreSQL database dump complete
--

