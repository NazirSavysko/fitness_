package com.fitness.configuration.properties;

import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The S3-compatible object store, from docs/28 §28.6. Moving storage is these values alone.
 *
 * <p>Neither key carries a default: a storage credential that falls back to something would let the
 * application start writing somebody's videos into the wrong bucket without a word.
 */
@Validated
@ConfigurationProperties("app.storage")
public record StorageProperties(
        @NotBlank String endpoint,
        @DefaultValue("us-east-1") String region,
        @NotBlank String bucket,
        @NotBlank String accessKey,
        @NotBlank String secretKey,
        /** MinIO and SeaweedFS need path-style addressing; AWS S3 does not. */
        @DefaultValue("true") boolean pathStyle
) {

    public StorageProperties {
        try {
            URI parsed = URI.create(endpoint);
            if (parsed.getScheme() == null || parsed.getHost() == null) {
                throw new IllegalArgumentException("no scheme or host");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "S3_ENDPOINT must be an absolute URL such as https://s3.example.com, but was '"
                            + endpoint + "'. See .env.example.");
        }
    }
}
