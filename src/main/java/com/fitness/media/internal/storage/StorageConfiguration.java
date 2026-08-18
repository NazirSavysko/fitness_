package com.fitness.media.internal.storage;

import com.fitness.configuration.properties.StorageProperties;
import java.net.URI;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The store client, built from configuration alone (docs/28 §28.6). Nothing here is specific to a
 * provider: MinIO, SeaweedFS, R2 and S3 differ by endpoint, region and whether they want path-style
 * addressing.
 *
 * <p>Both clients are built from the same properties so the signer that issues a link and the client
 * that later reads the object cannot end up disagreeing about the endpoint — which shows up as
 * signature failures that look like permission problems.
 */
@Configuration(proxyBeanMethods = false)
class StorageConfiguration {

    @Bean
    S3Client s3Client(StorageProperties storage) {
        return S3Client.builder()
                .endpointOverride(URI.create(storage.endpoint()))
                .region(Region.of(storage.region()))
                .credentialsProvider(credentials(storage))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(storage.pathStyle())
                        .build())
                .build();
    }

    @Bean
    S3Presigner s3Presigner(StorageProperties storage) {
        return S3Presigner.builder()
                .endpointOverride(URI.create(storage.endpoint()))
                .region(Region.of(storage.region()))
                .credentialsProvider(credentials(storage))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(storage.pathStyle())
                        .build())
                .build();
    }

    @Bean
    ObjectStore objectStore(S3Client client, S3Presigner presigner, StorageProperties storage) {
        return new S3ObjectStore(client, presigner, storage);
    }

    private static StaticCredentialsProvider credentials(StorageProperties storage) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(storage.accessKey(), storage.secretKey()));
    }
}
