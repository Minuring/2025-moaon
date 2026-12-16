package moaon.backend.article.draft.client;

import java.net.URL;
import org.jsoup.nodes.Document;

public abstract class ContentFinder {

    public abstract FinderCrawlResult crawl(URL url);

    public abstract boolean canHandle(URL url);

    static String articleTitle(Document page) {
        String openGraphTitle = page.select("meta[property=og:title]").attr("content").replaceAll("\\s+", " ").strip();
        if (openGraphTitle.isEmpty()) {
            return page.title();
        }
        return openGraphTitle;
    }
}
