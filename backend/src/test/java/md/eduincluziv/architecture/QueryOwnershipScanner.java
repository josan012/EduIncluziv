package md.eduincluziv.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import jakarta.persistence.Entity;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class QueryOwnershipScanner {
    private static final Pattern QUERY_MARKER = Pattern.compile(
            "@(?:org\\.springframework\\.data\\.jpa\\.repository\\.)?(?:Query|NamedQuery|NamedNativeQuery)\\b"
                    + "|\\b(?:[A-Za-z_$][\\w$]*\\.)?(?:createQuery|createNativeQuery)\\s*\\("
                    + "|\\b(?:jdbcTemplate|namedParameterJdbcTemplate|jdbc)\\."
                    + "(?:query|queryForObject|queryForList|queryForMap|queryForRowSet|update|batchUpdate)\\s*\\(");
    private static final Pattern JAVA_LITERAL = Pattern.compile("(?s)\"\"\"(.*?)\"\"\"|\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern JPQL_ENTITY = Pattern.compile(
            "(?i)\\b(?:from|join|update|delete\\s+from)\\s+(?:[\\w$]+\\.)*([A-Z][A-Za-z0-9_$]*)\\b");
    private static final Pattern SQL_TABLE = Pattern.compile(
            "(?i)\\b(?:from|join|update|into|delete\\s+from)\\s+(?:[a-z_][a-z0-9_$]*\\.)?[\\\"`]?([a-z_][a-z0-9_$]*)[\\\"`]?\\b");
    private static final Pattern METHOD_DECLARATION = Pattern.compile(
            "(?s)(?:(?:public|protected|private|default)\\s+)?(?:(?:static|final|synchronized)\\s+)*"
                    + "(?:<[^;{}]+?>\\s*)?[\\w.$<>?,\\[\\]\\s]+?\\s+([A-Za-z_$][\\w$]*)\\s*\\(");

    private QueryOwnershipScanner() {
    }

    static QueryOwnershipResult scan(Path sourceRoot, JavaClasses classes) throws IOException {
        Map<String, String> entityOwners = entityOwners(classes);
        List<ArchitectureViolation> violations = new ArrayList<>();
        List<String> unsupported = new ArrayList<>();

        if (!Files.isDirectory(sourceRoot)) {
            throw new IOException("Production source directory is unavailable: " + sourceRoot.toAbsolutePath());
        }

        try (Stream<Path> sourceFiles = Files.walk(sourceRoot)) {
            for (Path sourceFile : sourceFiles.filter(path -> path.toString().endsWith(".java")).sorted().toList()) {
                String source = Files.readString(sourceFile, StandardCharsets.UTF_8);
                String packageName = packageName(source);
                String sourceClass = className(sourceFile, packageName);
                String sourceModule = ArchitecturePackages.moduleOf(packageName);
                Matcher markerMatcher = QUERY_MARKER.matcher(source);

                while (markerMatcher.find()) {
                    int markerStart = markerMatcher.start();
                    int openParenthesis = source.indexOf('(', markerMatcher.start());
                    if (openParenthesis < 0) {
                        continue;
                    }
                    int closeParenthesis = findClosingParenthesis(source, openParenthesis);
                    if (closeParenthesis < 0) {
                        unsupported.add(sourceFile + ":" + lineNumber(source, markerStart)
                                + " (unclosed query declaration/call)");
                        continue;
                    }

                    String expression = source.substring(openParenthesis + 1, closeParenthesis);
                    String queryExpression = markerMatcher.group().startsWith("@")
                            ? expression
                            : firstArgument(expression);
                    String queryText = queryText(queryExpression);
                    String method = methodName(source, markerStart, closeParenthesis, markerMatcher.group());
                    String evidence = sourceRoot.relativize(sourceFile).toString().replace('\\', '/')
                            + ":" + lineNumber(source, markerStart) + " " + method;

                    if (queryText.isBlank() || hasDynamicQueryExpression(queryExpression, markerMatcher.group())) {
                        unsupported.add(evidence + " (query text is dynamic or not a static Java string literal)");
                        continue;
                    }

                    boolean nativeQuery = markerMatcher.group().contains("createNativeQuery")
                            || markerMatcher.group().contains("NamedNativeQuery")
                            || markerMatcher.group().contains("jdbcTemplate")
                            || markerMatcher.group().contains("namedParameterJdbcTemplate")
                            || markerMatcher.group().startsWith("jdbc.")
                            || Pattern.compile("(?i)\\bnativeQuery\\s*=\\s*true\\b").matcher(expression).find()
                            ;
                    Map<String, String> references = nativeQuery
                            ? tableReferences(queryText)
                            : entityReferences(queryText, entityOwners);

                    for (Map.Entry<String, String> reference : references.entrySet()) {
                        String target = reference.getKey();
                        String targetModule = reference.getValue();
                        if (sourceModule == null || targetModule == null || sourceModule.equals(targetModule)) {
                            continue;
                        }
                        ArchitectureViolation violation = ArchitectureViolationFactory.query(
                                sourceClass,
                                method,
                                (nativeQuery ? "table:" : "entity:") + target,
                                "Query crosses logical database ownership from " + sourceModule + " to " + targetModule,
                                evidence + " contains a " + (nativeQuery ? "native SQL table" : "JPQL entity")
                                        + " reference to " + target,
                                sourceModule,
                                targetModule);
                        violations.add(violation);
                    }
                }
            }
        }

        return new QueryOwnershipResult(distinct(violations), List.copyOf(unsupported));
    }

    private static Map<String, String> entityOwners(JavaClasses classes) {
        Map<String, String> result = new LinkedHashMap<>();
        for (JavaClass javaClass : classes) {
            if (javaClass.isAnnotatedWith(Entity.class)) {
                String owner = ArchitecturePackages.moduleOf(javaClass);
                if (owner != null) {
                    result.put(javaClass.getSimpleName(), owner);
                    result.put(javaClass.getName(), owner);
                }
            }
        }
        return result;
    }

    private static Map<String, String> entityReferences(String queryText, Map<String, String> entityOwners) {
        Map<String, String> result = new LinkedHashMap<>();
        Matcher matcher = JPQL_ENTITY.matcher(queryText);
        while (matcher.find()) {
            String entityName = matcher.group(1);
            String owner = entityOwners.get(entityName);
            if (owner != null) {
                result.put(entityName, owner);
            }
        }
        return result;
    }

    private static Map<String, String> tableReferences(String queryText) {
        Map<String, String> result = new LinkedHashMap<>();
        Matcher matcher = SQL_TABLE.matcher(queryText);
        while (matcher.find()) {
            String table = matcher.group(1).toLowerCase(java.util.Locale.ROOT);
            String owner = DatabaseOwnershipMatrix.tables().get(table);
            if (owner != null) {
                result.put(table, owner);
            }
        }
        return result;
    }

    private static String packageName(String source) {
        Matcher matcher = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;").matcher(source);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String className(Path sourceFile, String packageName) {
        String simpleName = sourceFile.getFileName().toString().replaceFirst("\\.java$", "");
        return packageName.isBlank() ? simpleName : packageName + "." + simpleName;
    }

    private static int findClosingParenthesis(String source, int openParenthesis) {
        int depth = 0;
        boolean inString = false;
        boolean inCharacter = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        boolean inTextBlock = false;

        for (int index = openParenthesis; index < source.length(); index++) {
            char current = source.charAt(index);
            char next = index + 1 < source.length() ? source.charAt(index + 1) : '\0';
            char afterNext = index + 2 < source.length() ? source.charAt(index + 2) : '\0';

            if (inLineComment) {
                if (current == '\n') inLineComment = false;
                continue;
            }
            if (inBlockComment) {
                if (current == '*' && next == '/') {
                    inBlockComment = false;
                    index++;
                }
                continue;
            }
            if (inTextBlock) {
                if (current == '"' && next == '"' && afterNext == '"') {
                    inTextBlock = false;
                    index += 2;
                }
                continue;
            }
            if (inString) {
                if (current == '\\') {
                    index++;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }
            if (inCharacter) {
                if (current == '\\') {
                    index++;
                } else if (current == '\'') {
                    inCharacter = false;
                }
                continue;
            }
            if (current == '/' && next == '/') {
                inLineComment = true;
                index++;
            } else if (current == '/' && next == '*') {
                inBlockComment = true;
                index++;
            } else if (current == '"' && next == '"' && afterNext == '"') {
                inTextBlock = true;
                index += 2;
            } else if (current == '"') {
                inString = true;
            } else if (current == '\'') {
                inCharacter = true;
            } else if (current == '(') {
                depth++;
            } else if (current == ')' && --depth == 0) {
                return index;
            }
        }
        return -1;
    }

    private static String queryText(String expression) {
        Matcher matcher = JAVA_LITERAL.matcher(expression);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String literal = matcher.group(1) != null ? matcher.group(1) : decodeJavaString(matcher.group(2));
            if (!result.isEmpty()) result.append(' ');
            result.append(literal);
        }
        return result.toString();
    }

    private static String firstArgument(String arguments) {
        int parenthesisDepth = 0;
        int bracketDepth = 0;
        int braceDepth = 0;
        boolean inString = false;
        boolean inCharacter = false;
        boolean inTextBlock = false;
        for (int index = 0; index < arguments.length(); index++) {
            char current = arguments.charAt(index);
            char next = index + 1 < arguments.length() ? arguments.charAt(index + 1) : '\0';
            char afterNext = index + 2 < arguments.length() ? arguments.charAt(index + 2) : '\0';
            if (inTextBlock) {
                if (current == '"' && next == '"' && afterNext == '"') {
                    inTextBlock = false;
                    index += 2;
                }
                continue;
            }
            if (inString) {
                if (current == '\\') index++;
                else if (current == '"') inString = false;
                continue;
            }
            if (inCharacter) {
                if (current == '\\') index++;
                else if (current == '\'') inCharacter = false;
                continue;
            }
            if (current == '"' && next == '"' && afterNext == '"') {
                inTextBlock = true;
                index += 2;
            } else if (current == '"') {
                inString = true;
            } else if (current == '\'') {
                inCharacter = true;
            } else if (current == '(') {
                parenthesisDepth++;
            } else if (current == ')') {
                parenthesisDepth--;
            } else if (current == '[') {
                bracketDepth++;
            } else if (current == ']') {
                bracketDepth--;
            } else if (current == '{') {
                braceDepth++;
            } else if (current == '}') {
                braceDepth--;
            } else if (current == ',' && parenthesisDepth == 0 && bracketDepth == 0 && braceDepth == 0) {
                return arguments.substring(0, index);
            }
        }
        return arguments;
    }

    private static boolean hasDynamicQueryExpression(String expression, String marker) {
        Matcher literals = JAVA_LITERAL.matcher(expression);
        StringBuilder remaining = new StringBuilder();
        int cursor = 0;
        while (literals.find()) {
            remaining.append(expression, cursor, literals.start()).append(' ');
            cursor = literals.end();
        }
        remaining.append(expression.substring(cursor));
        String residue = remaining.toString();
        if (marker.startsWith("@")) {
            residue = residue.replaceAll("(?i)\\b(name|query|value|countQuery|nativeQuery|resultClass|true|false)\\b", " ");
        }
        return Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*").matcher(residue).find();
    }

    private static String decodeJavaString(String literal) {
        return literal.replace("\\\\", "\\")
                .replace("\\\"", "\"")
                .replace("\\n", " ")
                .replace("\\r", " ")
                .replace("\\t", " ");
    }

    private static String methodName(String source, int markerStart, int closeParenthesis, String marker) {
        if (marker.contains("NamedQuery") || marker.contains("NamedNativeQuery")) {
            String annotation = source.substring(markerStart, closeParenthesis + 1);
            Matcher name = Pattern.compile("(?s)\\bname\\s*=\\s*\"([^\"]+)\"").matcher(annotation);
            if (name.find()) return "named:" + name.group(1);
        }
        if (marker.startsWith("@")) {
            int end = Math.min(source.length(), closeParenthesis + 1_200);
            Matcher method = METHOD_DECLARATION.matcher(source.substring(closeParenthesis + 1, end));
            return method.find() ? method.group(1) : "named-query";
        }
        Matcher method = METHOD_DECLARATION.matcher(source.substring(0, markerStart));
        String result = "dynamic-query";
        while (method.find()) result = method.group(1);
        return result;
    }

    private static int lineNumber(String source, int index) {
        return (int) source.substring(0, index).chars().filter(character -> character == '\n').count() + 1;
    }

    private static List<ArchitectureViolation> distinct(List<ArchitectureViolation> violations) {
        Map<String, ArchitectureViolation> byId = new LinkedHashMap<>();
        for (ArchitectureViolation violation : violations) {
            byId.putIfAbsent(violation.id(), violation);
        }
        return List.copyOf(byId.values());
    }

    record QueryOwnershipResult(List<ArchitectureViolation> violations, List<String> unsupportedQueries) {
        QueryOwnershipResult {
            violations = List.copyOf(violations);
            unsupportedQueries = List.copyOf(unsupportedQueries);
        }
    }
}
