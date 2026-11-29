-- onliner.by article URLs found in the Internet Archive (Wayback Machine CDX index), filled by
-- com.hutsko.tools.articles.WaybackCollector. No requests go to onliner.by itself.
-- Comparing them with the sitemap-based `articles` table reveals articles that were removed from the site.
create table if not exists wayback_articles (
    url                  text primary key,               -- normalised like articles.url
    section              text        not null,
    slug                 text        not null,
    published_date       date        not null,           -- from the URL

    ok_captures          integer     not null default 0, -- captures with HTTP 200
    first_ok_capture     timestamptz,
    last_ok_capture      timestamptz,
    last_capture         timestamptz,                    -- latest capture of any status
    last_capture_status  integer,                        -- e.g. 404 / 301 seen by the archive later

    -- metadata parsed from the archived page (first HTTP 200 capture); filled only for deleted candidates
    post_id              bigint,
    title                text,
    published_at         timestamptz,
    authors              text[],
    categories           text[],
    tags                 text[],
    word_count           integer,
    views                integer,                        -- views at capture time
    snapshot_status      text        not null default 'pending', -- pending | ok | error
    snapshot_attempts    integer     not null default 0,
    snapshot_error       text,
    snapshot_fetched_at  timestamptz,

    discovered_at        timestamptz not null default now()
);

create index if not exists wayback_articles_published_date_idx on wayback_articles (published_date);
create index if not exists wayback_articles_section_idx on wayback_articles (section, published_date);

-- One row per scanned (section, month) CDX query, so the collector can resume.
create table if not exists wayback_scans (
    section     text        not null,
    month       date        not null,                    -- first day of the month
    captures    integer     not null,
    urls        integer     not null,
    scanned_at  timestamptz not null default now(),
    primary key (section, month)
);

-- First month from which a section's sitemap is complete. tech and auto sitemaps are capped at 50k URLs,
-- so their older months hold only a handful of entries; Wayback URLs from those months are missing from
-- the sitemap because of the cap, not because they were deleted. A month counts as sparse when it has
-- fewer than 30% of the section's median monthly articles; coverage starts after the last sparse month.
create or replace view sitemap_coverage as
with monthly as (
    select section, date_trunc('month', published_date)::date as month, count(*) as n
    from articles
    where published_date < date_trunc('month', current_date)
    group by 1, 2
), median as (
    select section, percentile_cont(0.5) within group (order by n) as m from monthly group by 1
), sparse as (
    select mo.section, max(mo.month) as last_sparse
    from monthly mo join median md on md.section = mo.section
    where mo.n < 0.3 * md.m
    group by 1
)
select mo.section,
       coalesce((s.last_sparse + interval '1 month')::date, min(mo.month)) as covered_from
from monthly mo left join sparse s on s.section = mo.section
group by mo.section, s.last_sparse;

-- Articles the Internet Archive saw alive (HTTP 200) that are absent from the current sitemap,
-- within the period the sitemap fully covers.
create or replace view deleted_articles as
select w.*
from wayback_articles w
join sitemap_coverage c on c.section = w.section
where w.ok_captures > 0
  and w.published_date >= c.covered_from
  and not exists (select 1 from articles a where a.url = w.url);
