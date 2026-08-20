package com.fitness.notification.internal.template;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Substitution, and the escaping that has to come with it.
 *
 * <p>{@code {{name}}} interpolates a value; {@code {{{name}}}} interpolates it without escaping and
 * exists for one thing only — assembling a digest out of parts this class has already rendered.
 *
 * <p><strong>Everything interpolated into the HTML body is escaped.</strong> A display name, a
 * message excerpt and a block reason are all written by people, and one of those people is writing
 * for somebody else to read. The plain-text body cannot be marked up, but control characters are
 * still stripped from it: a carriage return in a subject line is header injection.
 */
@Component
public class TemplateRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\{?([a-zA-Z0-9_]+)}?}}");
    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");

    public RenderedMessage render(NotificationTemplate template, Map<String, String> values) {
        return new RenderedMessage(
                singleLine(substitute(template.subject(), values, false)),
                substitute(template.text(), values, false),
                substitute(template.html(), values, true));
    }

    /** The placeholder names a piece of template text asks for, whichever brace form it used. */
    public static java.util.Set<String> placeholdersIn(String template) {
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(template);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    public static String escapeHtml(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(character);
            }
        }
        return escaped.toString();
    }

    private static String substitute(String template, Map<String, String> values, boolean html) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder(template.length());
        while (matcher.find()) {
            boolean raw = matcher.group().startsWith("{{{");
            String value = clean(values.getOrDefault(matcher.group(1), ""));
            String replacement = html && !raw ? escapeHtml(value) : value;
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String clean(String value) {
        return CONTROL_CHARACTERS.matcher(value).replaceAll("");
    }

    private static String singleLine(String value) {
        return value.replace('\n', ' ').replace('\t', ' ').strip();
    }
}
