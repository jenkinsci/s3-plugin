package hudson.plugins.s3.callable;

import hudson.FilePath;
import hudson.plugins.s3.Destination;
import hudson.plugins.s3.Uploads;
import hudson.util.Secret;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.transfer.s3.S3TransferManager;
import software.amazon.awssdk.transfer.s3.model.Upload;
import software.amazon.awssdk.transfer.s3.model.UploadRequest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3BaseUploadCallableTest {

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "de-DE", "fr-FR", "ja-JP"})
    void expiresMetadataIsSentAsHeaderInEveryLocale(String languageTag, @TempDir Path workspace) throws Exception {
        final FilePath file = new FilePath(Files.writeString(workspace.resolve("test.txt"), "Hello World").toFile());
        final S3UploadCallable callable = new S3UploadCallable(
                "access-key", Secret.fromString("secret-key"), false, new Destination("bucket", "test.txt"),
                Map.of("Expires", "Wed, 21 Oct 2026 07:28:00 GMT"), null, "us-east-1", false, null, true);

        final Uploads.Metadata metadata;
        final Locale defaultLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag(languageTag));
            metadata = callable.buildMetadata(file);
        } finally {
            Locale.setDefault(defaultLocale);
        }

        final PutObjectRequest request = upload(file, metadata);
        assertEquals(Instant.parse("2026-10-21T07:28:00Z"), request.expires());
        assertEquals(Map.of(), request.metadata());
    }

    private static PutObjectRequest upload(FilePath file, Uploads.Metadata metadata) throws Exception {
        final Upload upload = mock(Upload.class);
        when(upload.completionFuture()).thenReturn(CompletableFuture.completedFuture(null));
        final S3TransferManager manager = mock(S3TransferManager.class);
        when(manager.upload(any(UploadRequest.class))).thenReturn(upload);

        Uploads.getInstance().startUploading(manager, file, file.read(), "bucket", "test.txt", metadata, null);
        Uploads.getInstance().finishUploading(file, 1);

        final ArgumentCaptor<UploadRequest> request = ArgumentCaptor.forClass(UploadRequest.class);
        verify(manager).upload(request.capture());
        return request.getValue().putObjectRequest();
    }
}
