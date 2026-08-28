package com.silva.henrique.core_api.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

/**
 * Fala com a Oracle Object Storage via API compatível com S3 (bucket público — sem URL assinada).
 * Cliente S3 é montado sob demanda, não no boot — assim a aplicação sobe normalmente mesmo antes
 * do bucket/credenciais da OCI existirem (upload de imagem é o único ponto que depende disso).
 */
@Component
public class ObjectStorageClient {

    private final String endpoint;
    private final String region;
    private final String bucket;
    private final String accessKey;
    private final String secretKey;
    private final String publicUrlBase;
    private volatile S3Client s3Client;

    public ObjectStorageClient(@Value("${oci.s3.endpoint}") String endpoint,
                                @Value("${oci.s3.region}") String region,
                                @Value("${oci.s3.bucket}") String bucket,
                                @Value("${oci.s3.access-key}") String accessKey,
                                @Value("${oci.s3.secret-key}") String secretKey,
                                @Value("${oci.s3.public-url-base}") String publicUrlBase) {
        this.endpoint = endpoint;
        this.region = region;
        this.bucket = bucket;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.publicUrlBase = publicUrlBase;
    }

    public String uploadPublic(String key, byte[] content, String contentType) {
        client().putObject(
                PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build(),
                RequestBody.fromBytes(content));
        return publicUrlBase + "/" + key;
    }

    private S3Client client() {
        if (s3Client == null) {
            synchronized (this) {
                if (s3Client == null) {
                    if (endpoint == null || endpoint.isBlank()) {
                        throw new ResponseStatusException(SERVICE_UNAVAILABLE,
                                "Armazenamento de imagens ainda não configurado (OCI_S3_ENDPOINT ausente).");
                    }
                    s3Client = S3Client.builder()
                            .endpointOverride(URI.create(endpoint))
                            .region(Region.of(region))
                            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                            // OCI não suporta aws-chunked/checksum trailer que o SDK manda por padrão desde a 2.30 — vira erro de "auth" confuso
                            .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                            .serviceConfiguration(S3Configuration.builder()
                                    .pathStyleAccessEnabled(true)
                                    .chunkedEncodingEnabled(false)
                                    .build())
                            .build();
                }
            }
        }
        return s3Client;
    }
}
