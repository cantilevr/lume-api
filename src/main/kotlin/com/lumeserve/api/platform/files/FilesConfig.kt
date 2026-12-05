package com.lumeserve.api.platform.files

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.time.Duration

@Configuration
@EnableConfigurationProperties(FilesSettings::class)
class FilesConfig {
    @Bean(destroyMethod = "close")
    fun s3Client(settings: FilesSettings): S3Client =
        S3Client
            .builder()
            .endpointOverride(settings.endpoint)
            .region(R2_REGION)
            .credentialsProvider(credentials(settings))
            .forcePathStyle(true)
            .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
            .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
            .overrideConfiguration { config ->
                config
                    .apiCallAttemptTimeout(ATTEMPT_TIMEOUT)
                    .apiCallTimeout(CALL_TIMEOUT)
                    .retryStrategy { it.maxAttempts(MAX_ATTEMPTS) }
            }.build()

    @Bean(destroyMethod = "close")
    fun s3Presigner(settings: FilesSettings): S3Presigner =
        S3Presigner
            .builder()
            .endpointOverride(settings.endpoint)
            .region(R2_REGION)
            .credentialsProvider(credentials(settings))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build()

    private fun credentials(settings: FilesSettings) =
        StaticCredentialsProvider.create(
            AwsBasicCredentials.create(settings.accessKeyId, settings.secretAccessKey),
        )

    private companion object {
        val R2_REGION: Region = Region.of("auto")
        val ATTEMPT_TIMEOUT: Duration = Duration.ofSeconds(3)
        val CALL_TIMEOUT: Duration = Duration.ofSeconds(8)
        const val MAX_ATTEMPTS = 3
    }
}
