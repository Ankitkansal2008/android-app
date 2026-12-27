-- StudySetu v10 — Supabase Schema & Row Level Security (RLS)
-- Run this script once in Supabase Dashboard -> SQL Editor.
-- Every table uses (user_id, local_id) as its composite primary key so local Room
-- auto-increment IDs stay isolated per user account and sync cleanly with
-- last-write-wins via updated_at (Unix epoch milliseconds) + is_deleted tombstones.

-- 1. subjects
create table if not exists public.subjects (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    name text not null,
    teacher text not null default '',
    credits integer not null default 4,
    target_percentage integer not null default 75,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 2. timetable_entries
create table if not exists public.timetable_entries (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    subject_id bigint not null,
    day_of_week integer not null,
    start_minutes integer not null,
    end_minutes integer not null,
    room text not null default '',
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 3. attendance_records (unique per user + subject + date)
create table if not exists public.attendance_records (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    subject_id bigint not null,
    date_epoch_day bigint not null,
    is_present boolean not null,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

create unique index if not exists idx_attendance_user_subject_date_active
    on public.attendance_records (user_id, subject_id, date_epoch_day)
    where is_deleted = false;

-- 4. exams
create table if not exists public.exams (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    subject_id bigint not null,
    date_epoch_day bigint not null,
    type text not null,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 5. tasks
create table if not exists public.tasks (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    title text not null,
    subject_id bigint,
    due_date_epoch_day bigint not null,
    is_done boolean not null default false,
    created_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 6. gpa_entries (marks / SGPA / CGPA)
create table if not exists public.gpa_entries (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    semester integer not null,
    subject_name text not null,
    credits integer not null,
    grade_point integer not null,
    grade_label text not null,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 7. study_plan_sessions
create table if not exists public.study_plan_sessions (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    date_epoch_day bigint not null,
    subject_name text not null,
    topic text not null,
    minutes integer not null,
    is_done boolean not null default false,
    created_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 8. study_sessions (Pomodoro history)
create table if not exists public.study_sessions (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    subject_id bigint,
    subject_name text not null,
    mode_label text not null,
    duration_minutes integer not null,
    date_epoch_day bigint not null,
    completed_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 9. syllabus_chapters
create table if not exists public.syllabus_chapters (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    subject_id bigint not null,
    title text not null,
    is_done boolean not null default false,
    created_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 10. quizzes
create table if not exists public.quizzes (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    title text not null,
    subject_name text not null,
    chapter_name text not null,
    total_questions integer not null,
    last_score integer,
    created_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 11. quiz_questions
create table if not exists public.quiz_questions (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    quiz_id bigint not null,
    question text not null,
    option_a text not null,
    option_b text not null,
    option_c text not null,
    option_d text not null,
    correct_index integer not null,
    explanation text not null,
    last_selected_index integer,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 12. flashcard_decks
create table if not exists public.flashcard_decks (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    title text not null,
    subject_name text not null,
    source_label text not null,
    created_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 13. flashcards
create table if not exists public.flashcards (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    deck_id bigint not null,
    front text not null,
    back text not null,
    status text not null default 'UNSEEN',
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 14. revision_items
create table if not exists public.revision_items (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    chapter_id bigint not null,
    subject_id bigint not null,
    chapter_title text not null,
    subject_name text not null,
    interval_days integer not null,
    due_date_epoch_day bigint not null,
    is_done boolean not null default false,
    completed_at_millis bigint,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- 15. chat_messages (AI doubt chat history)
create table if not exists public.chat_messages (
    user_id uuid not null references auth.users(id) on delete cascade,
    local_id bigint not null,
    role text not null,
    content text not null,
    subject_tag text not null default '',
    created_at_millis bigint not null default 0,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    is_deleted boolean not null default false,
    primary key (user_id, local_id)
);

-- =============================================================================
-- Row Level Security (RLS): each authenticated user can ONLY access own rows.
-- =============================================================================
do $$
declare
    tbl text;
    tables text[] := array[
        'subjects',
        'timetable_entries',
        'attendance_records',
        'exams',
        'tasks',
        'gpa_entries',
        'study_plan_sessions',
        'study_sessions',
        'syllabus_chapters',
        'quizzes',
        'quiz_questions',
        'flashcard_decks',
        'flashcards',
        'revision_items',
        'chat_messages'
    ];
begin
    foreach tbl in array tables loop
        execute format('alter table public.%I enable row level security;', tbl);
        execute format('alter table public.%I force row level security;', tbl);

        execute format('drop policy if exists %I on public.%I;', tbl || '_select_own', tbl);
        execute format(
            'create policy %I on public.%I for select to authenticated using (auth.uid() = user_id);',
            tbl || '_select_own', tbl
        );

        execute format('drop policy if exists %I on public.%I;', tbl || '_insert_own', tbl);
        execute format(
            'create policy %I on public.%I for insert to authenticated with check (auth.uid() = user_id);',
            tbl || '_insert_own', tbl
        );

        execute format('drop policy if exists %I on public.%I;', tbl || '_update_own', tbl);
        execute format(
            'create policy %I on public.%I for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);',
            tbl || '_update_own', tbl
        );

        execute format('drop policy if exists %I on public.%I;', tbl || '_delete_own', tbl);
        execute format(
            'create policy %I on public.%I for delete to authenticated using (auth.uid() = user_id);',
            tbl || '_delete_own', tbl
        );

        execute format(
            'create index if not exists %I on public.%I (user_id, updated_at);',
            'idx_' || tbl || '_user_updated', tbl
        );
    end loop;
end $$;
