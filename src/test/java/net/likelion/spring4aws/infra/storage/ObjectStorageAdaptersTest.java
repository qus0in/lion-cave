package net.likelion.spring4aws.infra.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Template;
import java.io.InputStream;
import net.likelion.spring4aws.infra.config.properties.AppStorageProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@Tag("regression")
@DisplayName("ObjectStorage 어댑터 (InMemory / S3+CloudFront) 회귀 테스트")
class ObjectStorageAdaptersTest {

    @Nested
    @DisplayName("InMemoryObjectStorageAdapter")
    class InMemoryStorage {

        private final InMemoryObjectStorageAdapter adapter = new InMemoryObjectStorageAdapter(
                new AppStorageProperties(AppStorageProperties.StorageType.MEMORY, "", "", "/local-storage/")
        );

        @Test
        @DisplayName("메모리 업로드·조회·삭제 및 슬래시 정규화된 URL 생성이 정상 동작한다")
        void uploadsFindsAndDeletesInMemory() {
            byte[] data = new byte[]{1, 2, 3};
            adapter.upload("avatars/1/test.png", data, "image/png");

            assertThat(adapter.find("avatars/1/test.png")).isPresent();
            assertThat(adapter.resolvePublicUrl("avatars/1/test.png")).isEqualTo("/local-storage/avatars/1/test.png");
            assertThat(adapter.resolvePublicUrl(null)).isNull();

            adapter.deleteQuietly("avatars/1/test.png");
            assertThat(adapter.find("avatars/1/test.png")).isEmpty();
        }
    }

    @Nested
    @DisplayName("S3CloudFrontStorageAdapter")
    class S3CloudFrontStorage {

        @Test
        @DisplayName("S3 업로드 시 immutable Cache-Control 메타데이터를 설정하고 CloudFront URL을 조합한다")
        void uploadsWithImmutableCacheControlAndResolvesCloudFrontUrl() {
            S3Template s3Template = mock(S3Template.class);
            AppStorageProperties props = new AppStorageProperties(
                    AppStorageProperties.StorageType.S3,
                    "my-avatar-bucket",
                    "https://cdn.example.com/",
                    "/local-storage"
            );
            S3CloudFrontStorageAdapter adapter = new S3CloudFrontStorageAdapter(s3Template, props);

            adapter.upload("avatars/9/pic.webp", new byte[]{10, 20}, "image/webp");

            ArgumentCaptor<ObjectMetadata> metadataCaptor = ArgumentCaptor.forClass(ObjectMetadata.class);
            verify(s3Template).upload(eq("my-avatar-bucket"), eq("avatars/9/pic.webp"), any(InputStream.class), metadataCaptor.capture());
            assertThat(metadataCaptor.getValue().getContentType()).isEqualTo("image/webp");
            assertThat(metadataCaptor.getValue().getCacheControl()).contains("immutable");
            assertThat(adapter.resolvePublicUrl("avatars/9/pic.webp")).isEqualTo("https://cdn.example.com/avatars/9/pic.webp");
        }

        @Test
        @DisplayName("이전 S3 객체 삭제 실패 시 예외를 삼키고 흐름을 중단하지 않는다")
        void deleteQuietlySwallowsS3Exception() {
            S3Template s3Template = mock(S3Template.class);
            doThrow(new RuntimeException("S3 temporary error"))
                    .when(s3Template).deleteObject("my-avatar-bucket", "avatars/9/old.png");

            S3CloudFrontStorageAdapter adapter = new S3CloudFrontStorageAdapter(
                    s3Template,
                    new AppStorageProperties(AppStorageProperties.StorageType.S3, "my-avatar-bucket", "https://cdn.example.com", "/local-storage")
            );

            assertThatCode(() -> adapter.deleteQuietly("avatars/9/old.png")).doesNotThrowAnyException();
        }
    }
}
