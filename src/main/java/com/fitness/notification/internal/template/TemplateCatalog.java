package com.fitness.notification.internal.template;

import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

/**
 * Every message text the application can send, read from resources once at startup.
 *
 * <p>Files live at {@code notification/templates/{language}/{TYPE}.tmpl} and are divided into three
 * sections by marker lines:
 *
 * <pre>
 * == subject ==
 * == text ==
 * == html ==
 * </pre>
 *
 * <p>Three checks happen while this is built, and each of them fails startup rather than an email:
 * every type has a text in the default language; every section is present; and every placeholder a
 * template reaches for is one the type actually supplies
 * ({@link NotificationPayload#keysOf(NotificationType)}).
 *
 * <p>Language selection is exact tag, then the language without its region, then the default
 * (docs/12 §12.4, docs/52 §8) — so a Brazilian reader gets Portuguese if there is any, and English
 * rather than nothing if there is none.
 */
@Slf4j
@Component
public class TemplateCatalog {

    /** The language every type must be written in. Everything else is a translation of it. */
    public static final String DEFAULT_LANGUAGE = "en";

    /** The wrapper a digest is assembled into; not a {@link NotificationType}. */
    static final String DIGEST_TEMPLATE = "_digest";

    private static final String LOCATION = "classpath*:notification/templates/*/*.tmpl";
    private static final String SUBJECT_MARKER = "== subject ==";
    private static final String TEXT_MARKER = "== text ==";
    private static final String HTML_MARKER = "== html ==";

    /** name -> language -> template. */
    private final Map<String, Map<String, NotificationTemplate>> templates;

    public TemplateCatalog() {
        this.templates = load();
        verify();
        log.info("Loaded notification templates for {} name(s) in language(s) {}",
                templates.size(), languages());
    }

    public NotificationTemplate find(NotificationType type, String language) {
        return find(type.name(), language);
    }

    /** The wrapper that holds several rendered messages in one email (docs/12 §12.2). */
    public NotificationTemplate digest(String language) {
        return find(DIGEST_TEMPLATE, language);
    }

    public Set<String> languages() {
        return new TreeSet<>(templates.getOrDefault(DIGEST_TEMPLATE, Map.of()).keySet());
    }

    private NotificationTemplate find(String name, String language) {
        Map<String, NotificationTemplate> byLanguage = templates.get(name);
        if (byLanguage == null) {
            throw new TemplateFormatException("No template is registered for " + name);
        }
        NotificationTemplate exact = byLanguage.get(normalize(language));
        if (exact != null) {
            return exact;
        }
        NotificationTemplate withoutRegion = byLanguage.get(baseLanguage(language));
        if (withoutRegion != null) {
            return withoutRegion;
        }
        return byLanguage.get(DEFAULT_LANGUAGE);
    }

    private static Map<String, Map<String, NotificationTemplate>> load() {
        Map<String, Map<String, NotificationTemplate>> loaded = new LinkedHashMap<>();
        for (Resource resource : resources()) {
            String fileName = requireName(resource.getFilename(), resource);
            String name = fileName.substring(0, fileName.length() - ".tmpl".length());
            String language = normalize(languageFolderOf(resource));
            NotificationTemplate template = parse(read(resource), language, resource.getDescription());
            loaded.computeIfAbsent(name, key -> new HashMap<>()).put(language, template);
        }
        return loaded;
    }

    private static Resource[] resources() {
        try {
            return new PathMatchingResourcePatternResolver().getResources(LOCATION);
        } catch (IOException exception) {
            throw new UncheckedIOException("Notification templates could not be read", exception);
        }
    }

    private static String read(Resource resource) {
        try (var stream = resource.getInputStream()) {
            return StreamUtils.copyToString(stream, StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Notification template " + resource.getDescription() + " could not be read",
                    exception);
        }
    }

    private static NotificationTemplate parse(String content, String language, String description) {
        int subject = content.indexOf(SUBJECT_MARKER);
        int text = content.indexOf(TEXT_MARKER);
        int html = content.indexOf(HTML_MARKER);
        if (subject < 0 || text < subject || html < text) {
            throw new TemplateFormatException(description
                    + " must contain '== subject ==', then '== text ==', then '== html =='");
        }
        return new NotificationTemplate(
                language,
                content.substring(subject + SUBJECT_MARKER.length(), text).strip(),
                content.substring(text + TEXT_MARKER.length(), html).strip(),
                content.substring(html + HTML_MARKER.length()).strip());
    }

    private void verify() {
        List<String> problems = new ArrayList<>();
        for (NotificationType type : NotificationType.values()) {
            verifyOne(type.name(), NotificationPayload.keysOf(type), problems);
        }
        verifyOne(DIGEST_TEMPLATE, Set.of("recipientName", "appUrl", "items"), problems);
        if (!problems.isEmpty()) {
            throw new TemplateFormatException(String.join("; ", problems));
        }
    }

    private void verifyOne(String name, Set<String> allowedKeys, List<String> problems) {
        Map<String, NotificationTemplate> byLanguage = templates.get(name);
        if (byLanguage == null || !byLanguage.containsKey(DEFAULT_LANGUAGE)) {
            problems.add("no '" + DEFAULT_LANGUAGE + "' template for " + name);
            return;
        }
        byLanguage.forEach((language, template) -> {
            Set<String> used = new TreeSet<>();
            used.addAll(TemplateRenderer.placeholdersIn(template.subject()));
            used.addAll(TemplateRenderer.placeholdersIn(template.text()));
            used.addAll(TemplateRenderer.placeholdersIn(template.html()));
            used.removeAll(allowedKeys);
            if (!used.isEmpty()) {
                problems.add(name + "/" + language + " interpolates " + used
                        + ", which nothing supplies for it");
            }
        });
    }

    private static String languageFolderOf(Resource resource) {
        String path = resource.getDescription().replace('\\', '/');
        int fileSeparator = path.lastIndexOf('/');
        int folderSeparator = path.lastIndexOf('/', fileSeparator - 1);
        return path.substring(folderSeparator + 1, fileSeparator);
    }

    private static String requireName(String fileName, Resource resource) {
        if (fileName == null || !fileName.endsWith(".tmpl")) {
            throw new TemplateFormatException(
                    "Notification template " + resource.getDescription() + " has no usable name");
        }
        return fileName;
    }

    private static String normalize(String language) {
        return language.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String baseLanguage(String language) {
        String normalized = normalize(language);
        int separator = normalized.indexOf('-');
        return separator < 0 ? normalized : normalized.substring(0, separator);
    }
}
