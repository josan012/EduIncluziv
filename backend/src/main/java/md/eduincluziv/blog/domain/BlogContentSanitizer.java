package md.eduincluziv.blog.domain;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

@Component
public final class BlogContentSanitizer {
    private static final int MAX_BODY_LENGTH = 30_000;
    private static final Safelist SAFE_RICH_TEXT = Safelist.basic()
            .removeTags("img")
            .addTags("h2", "h3", "h4", "table", "thead", "tbody", "tr", "th", "td")
            .removeAttributes(":all", "style", "class", "id");

    public String sanitize(String input) {
        if (input == null || input.isBlank() || input.length() > MAX_BODY_LENGTH) {
            throw new IllegalArgumentException("Post content must be non-empty and within the configured limit.");
        }
        return Jsoup.clean(input, SAFE_RICH_TEXT);
    }
}
