package com.fitness.exercise.internal.seed;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
final class SeedSourceReader {

    private static final String CLASSPATH_PREFIX = "classpath:";
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);

    private final ResourceLoader resources = new DefaultResourceLoader();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(HTTP_TIMEOUT)
            .build();

    /**
     * {@code classpath:} is understood so that the starter catalogue can ship inside the
     * application itself (docs/30 §30.4 step 2). A seed that only reads from the filesystem or the
     * network is a seed a fresh clone cannot run, which is the defect the starter set exists to fix.
     */
    SeedPayload read(String location, long byteLimit) {
        if (isClasspath(location)) {
            return readClasspath(location.trim(), byteLimit);
        }
        URI uri = toUri(location);
        return switch (uri.getScheme().toLowerCase(Locale.ROOT)) {
            case "file" -> readFile(Path.of(uri), byteLimit);
            case "http", "https" -> readHttp(uri, byteLimit);
            default -> throw new IllegalArgumentException("Unsupported seed source scheme: " + uri.getScheme());
        };
    }

    private SeedPayload readClasspath(String location, long byteLimit) {
        Resource resource = resources.getResource(location);
        if (!resource.exists()) {
            throw new IllegalStateException("Cannot read seed resource " + location);
        }
        try (InputStream stream = resource.getInputStream()) {
            byte[] content = stream.readNBytes(Math.toIntExact(byteLimit + 1));
            if (content.length > byteLimit) {
                throw new IllegalArgumentException("Seed resource exceeds byte limit: " + location);
            }
            return new SeedPayload(content, contentType(location));
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read seed resource " + location, exception);
        }
    }

    String inferImageBase(String source) {
        if (isClasspath(source)) {
            // The starter catalogue carries no images, so this base is never read from. It still has
            // to be derivable: the loader asks for it before it knows whether any row wants an image.
            String path = source.trim().substring(CLASSPATH_PREFIX.length());
            int lastSlash = path.lastIndexOf('/');
            return CLASSPATH_PREFIX + (lastSlash < 0 ? "" : path.substring(0, lastSlash + 1));
        }
        URI sourceUri = toUri(source);
        if ("file".equalsIgnoreCase(sourceUri.getScheme())) {
            Path parent = Path.of(sourceUri).toAbsolutePath().normalize().getParent();
            if (parent == null) {
                throw new IllegalArgumentException("Seed source must have a parent directory");
            }
            if (parent.getFileName() != null && "dist".equalsIgnoreCase(parent.getFileName().toString())) {
                Path repository = parent.getParent();
                if (repository != null) {
                    return repository.resolve("exercises").toUri().toString();
                }
            }
            return parent.toUri().toString();
        }
        return sourceUri.resolve("../exercises/").toString();
    }

    String resolveImage(String imageBase, String relativeReference) {
        URI baseUri = directoryUri(toUri(imageBase));
        URI reference = URI.create(relativeReference.replace('\\', '/'));
        if (reference.isAbsolute() || relativeReference.startsWith("/") || relativeReference.startsWith("\\")) {
            throw new IllegalArgumentException("Image reference must be relative: " + relativeReference);
        }
        URI resolved = baseUri.resolve(reference).normalize();
        if (!sameOrigin(baseUri, resolved)) {
            throw new IllegalArgumentException("Image reference escapes its configured base: " + relativeReference);
        }
        if ("file".equalsIgnoreCase(baseUri.getScheme())) {
            Path base = Path.of(baseUri).toAbsolutePath().normalize();
            Path target = Path.of(resolved).toAbsolutePath().normalize();
            if (!target.startsWith(base)) {
                throw new IllegalArgumentException("Image reference escapes its configured base: " + relativeReference);
            }
        } else if (!resolved.getPath().startsWith(baseUri.getPath())) {
            throw new IllegalArgumentException("Image reference escapes its configured base: " + relativeReference);
        }
        return resolved.toString();
    }

    private SeedPayload readFile(Path path, long byteLimit) {
        Path resolved = path.toAbsolutePath().normalize();
        try {
            long size = Files.size(resolved);
            if (size > byteLimit) {
                throw new IllegalArgumentException("Seed resource exceeds byte limit: " + resolved);
            }
            return new SeedPayload(Files.readAllBytes(resolved), contentType(resolved.toString()));
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read seed resource " + resolved, exception);
        }
    }

    private SeedPayload readHttp(URI uri, long byteLimit) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(HTTP_TIMEOUT)
                .header("Accept", "application/json,image/*,*/*;q=0.5")
                .build();
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Seed resource returned HTTP " + response.statusCode() + ": " + uri);
            }
            try (InputStream body = response.body()) {
                byte[] content = body.readNBytes(Math.toIntExact(byteLimit + 1));
                if (content.length > byteLimit) {
                    throw new IllegalArgumentException("Seed resource exceeds byte limit: " + uri);
                }
                String contentType = response.headers().firstValue("Content-Type")
                        .map(value -> value.split(";", 2)[0].trim())
                        .orElseGet(() -> contentType(uri.getPath()));
                return new SeedPayload(content, contentType);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading seed resource " + uri, exception);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read seed resource " + uri, exception);
        }
    }

    private static boolean isClasspath(String location) {
        return location != null
                && location.trim().regionMatches(true, 0, CLASSPATH_PREFIX, 0, CLASSPATH_PREFIX.length());
    }

    private static URI toUri(String location) {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("Seed resource location must not be blank");
        }
        String candidate = location.trim();
        if (!candidate.regionMatches(true, 0, "file:", 0, 5)
                && !candidate.regionMatches(true, 0, "http:", 0, 5)
                && !candidate.regionMatches(true, 0, "https:", 0, 6)) {
            return Path.of(candidate).toAbsolutePath().normalize().toUri();
        }
        return URI.create(candidate);
    }

    private static URI directoryUri(URI uri) {
        String text = uri.toString();
        return text.endsWith("/") ? uri : URI.create(text + "/");
    }

    private static boolean sameOrigin(URI base, URI target) {
        if (!base.getScheme().equalsIgnoreCase(target.getScheme())) {
            return false;
        }
        if ("file".equalsIgnoreCase(base.getScheme())) {
            return true;
        }
        return java.util.Objects.equals(base.getHost(), target.getHost()) && effectivePort(base) == effectivePort(target);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static String contentType(String name) {
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.endsWith(".png")) {
            return "image/png";
        }
        if (normalized.endsWith(".gif")) {
            return "image/gif";
        }
        if (normalized.endsWith(".webp")) {
            return "image/webp";
        }
        if (normalized.endsWith(".jpg") || normalized.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (normalized.endsWith(".json")) {
            return "application/json";
        }
        return "application/octet-stream";
    }
}
