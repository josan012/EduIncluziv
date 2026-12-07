package md.eduincluziv.blog.domain;
import static org.junit.jupiter.api.Assertions.*;import org.junit.jupiter.api.Test;
class BlogContentSanitizerTest{
 private final BlogContentSanitizer sanitizer=new BlogContentSanitizer();
 @Test void stripsScriptsEventHandlersAndUnsafeSchemes(){String safe=sanitizer.sanitize("<p onclick='alert(1)'>Hello</p><script>alert(1)</script><a href='javascript:alert(2)'>link</a>");assertFalse(safe.contains("script"));assertFalse(safe.contains("onclick"));assertFalse(safe.contains("javascript:"));assertTrue(safe.contains("Hello"));}
 @Test void rejectsBlankAndOversizedContent(){assertThrows(IllegalArgumentException.class,()->sanitizer.sanitize("  "));assertThrows(IllegalArgumentException.class,()->sanitizer.sanitize("x".repeat(30001)));}
}
