-- onliner.by news articles. Rows are discovered from section sitemaps (fetch_status = 'pending')
-- and then enriched from each article page by com.hutsko.tools.articles.ArticlesCrawler.
create table if not exists articles (
    url              text primary key,
    section          text        not null,           -- people | tech | auto | realt | money
    slug             text        not null,
    published_date   date        not null,           -- from the URL
    sitemap_lastmod  timestamptz,

    post_id          bigint,                         -- onliner internal id (comments API key)
    title            text,
    published_at     timestamptz,                    -- exact publication time from page metadata
    authors          text[],
    categories       text[],
    tags             text[],
    article_type     text,                           -- e.g. news, article
    word_count       integer,
    views            integer,                        -- snapshot at fetched_at
    image_url        text,
    is_special       boolean,                        -- special project / longread
    page_meta        jsonb,                          -- raw page metadata for fields not mapped above

    fetch_status     text        not null default 'pending', -- pending | ok | not_found | error
    http_status      integer,
    fetch_error      text,
    fetch_attempts   integer     not null default 0,
    discovered_at    timestamptz not null default now(),
    fetched_at       timestamptz
);

create index if not exists articles_published_date_idx on articles (published_date);
create index if not exists articles_fetch_status_idx on articles (fetch_status);
create index if not exists articles_post_id_idx on articles (post_id);

-- User reactions and share clicks from the ShareThis widget on the article page
-- (https://count-server.sharethis.com/v2.0/get_counts?url=<article url>).
-- Columns are added idempotently so existing tables are upgraded in place.
alter table articles add column if not exists reactions_total      integer;  -- all reactions
alter table articles add column if not exists reaction_like        integer;  -- slight_smile
alter table articles add column if not exists reaction_love        integer;  -- heart_eyes
alter table articles add column if not exists reaction_lol         integer;  -- laughing
alter table articles add column if not exists reaction_wow         integer;  -- astonished
alter table articles add column if not exists reaction_sad         integer;  -- sob
alter table articles add column if not exists reaction_angry       integer;  -- rage (not shown on onliner, kept for completeness)
alter table articles add column if not exists share_clicks_total   integer;  -- share button clicks, all networks
alter table articles add column if not exists share_clicks         jsonb;    -- per network, e.g. {"vkontakte": 10}
alter table articles add column if not exists sharethis_raw        jsonb;    -- full ShareThis response
alter table articles add column if not exists reactions_fetched_at timestamptz;
alter table articles add column if not exists reactions_attempts   integer not null default 0;
alter table articles add column if not exists reactions_error      text;

create index if not exists articles_reactions_pending_idx on articles (reactions_fetched_at) where reactions_fetched_at is null;
