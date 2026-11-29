package com.hutsko.tools;

import com.hutsko.db.PostgresConnector;
import com.hutsko.tools.articles.PageFetcher;
import com.hutsko.tools.articles.WaybackCollector;
import com.hutsko.tools.articles.WaybackRepository;

import java.util.Arrays;

/**
 * CLI for finding deleted onliner.by articles via the Internet Archive (no requests to onliner.by).
 * <pre>
 * mvn -DskipTests -pl tools exec:java -Dexec.mainClass=com.hutsko.tools.WaybackDeletedCli \
 *     -Dexec.args="--from 2019 --to 2022"
 *
 * Options:
 *   --from YEAR          first year to scan (default: start of the section's complete sitemap)
 *   --to YEAR            last year to scan (default: last month)
 *   --sections a,b,c     sections (default people,tech,auto,realt,money)
 *   --pause-ms N         pause between archive.org requests (default 4000)
 *   --limit N            parse at most N archived pages (trial runs)
 *   --scan-only          only list archived URLs (CDX), skip archived page parsing
 *   --snapshots-only     only parse archived pages of deleted candidates
 *   --rescan             re-query months that were already scanned
 * </pre>
 * Results: table {@code wayback_articles}, views {@code deleted_articles} and {@code sitemap_coverage}.
 */
public class WaybackDeletedCli {
    public static void main(String[] args) {
        WaybackCollector.Options options = parse(args);
        WaybackCollector collector = new WaybackCollector(options, new WaybackRepository(new PostgresConnector()), new PageFetcher());
        Thread worker = Thread.currentThread();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            collector.requestStop();
            worker.interrupt();
        }));
        collector.run();
    }

    static WaybackCollector.Options parse(String[] args) {
        WaybackCollector.Options o = new WaybackCollector.Options();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--from":
                    o.fromYear = Integer.parseInt(value(args, ++i, arg));
                    break;
                case "--to":
                    o.toYear = Integer.parseInt(value(args, ++i, arg));
                    break;
                case "--sections":
                    o.sections = Arrays.asList(value(args, ++i, arg).split(","));
                    break;
                case "--pause-ms":
                    o.pauseMillis = Long.parseLong(value(args, ++i, arg));
                    break;
                case "--limit":
                    o.limit = Integer.parseInt(value(args, ++i, arg));
                    break;
                case "--scan-only":
                    o.snapshots = false;
                    break;
                case "--snapshots-only":
                    o.scan = false;
                    break;
                case "--rescan":
                    o.rescan = true;
                    break;
                default:
                    throw new IllegalArgumentException("Unknown option: " + arg);
            }
        }
        if (o.fromYear != null && o.toYear != null && o.fromYear > o.toYear) {
            throw new IllegalArgumentException("--from must not be after --to");
        }
        return o;
    }

    private static String value(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args[index];
    }
}
