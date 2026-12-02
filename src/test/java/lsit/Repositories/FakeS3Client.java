package lsit.Repositories;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

// a tiny s3 that keeps objects in a map, so the s3 repositories can be tested without a real bucket
// it only does what S3Store uses: get, put with if match and if none match, list, delete and head bucket
// every write gets a new etag, and a conditional put that does not hold fails with 412 like real s3
public class FakeS3Client implements S3Client {

    private record StoredObject(byte[] bytes, String etag) {}

    // sorted by key, like the listing of real s3
    private final TreeMap<String, StoredObject> objects = new TreeMap<>();

    @Override
    public synchronized <T> T getObject(GetObjectRequest request, ResponseTransformer<GetObjectResponse, T> transformer) {
        StoredObject o = objects.get(request.key());
        if (o == null) {
            throw NoSuchKeyException.builder().statusCode(404).message("no such key").build();
        }
        GetObjectResponse response = GetObjectResponse.builder().eTag(o.etag()).build();
        try {
            return transformer.transform(response, AbortableInputStream.create(new ByteArrayInputStream(o.bytes())));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // synchronized, so checking the condition and writing happen as one step, just like on real s3
    @Override
    public synchronized PutObjectResponse putObject(PutObjectRequest request, RequestBody body) {
        StoredObject current = objects.get(request.key());
        if ("*".equals(request.ifNoneMatch()) && current != null) {
            throw preconditionFailed();
        }
        if (request.ifMatch() != null && (current == null || !request.ifMatch().equals(current.etag()))) {
            throw preconditionFailed();
        }
        String etag = "\"" + UUID.randomUUID() + "\"";
        objects.put(request.key(), new StoredObject(readAll(body), etag));
        return PutObjectResponse.builder().eTag(etag).build();
    }

    @Override
    public synchronized ListObjectsV2Response listObjectsV2(ListObjectsV2Request request) {
        List<S3Object> contents = objects.keySet().stream()
                .filter(key -> key.startsWith(request.prefix()))
                .map(key -> S3Object.builder().key(key).build())
                .toList();
        return ListObjectsV2Response.builder().contents(contents).isTruncated(false).build();
    }

    @Override
    public synchronized DeleteObjectResponse deleteObject(DeleteObjectRequest request) {
        objects.remove(request.key());
        return DeleteObjectResponse.builder().build();
    }

    @Override
    public HeadBucketResponse headBucket(HeadBucketRequest request) {
        return HeadBucketResponse.builder().build();
    }

    // all keys, so a test can look at the markers
    synchronized List<String> keys() {
        return List.copyOf(objects.keySet());
    }

    @Override
    public String serviceName() {
        return "s3";
    }

    @Override
    public void close() {
    }

    private static S3Exception preconditionFailed() {
        return (S3Exception) S3Exception.builder().statusCode(412).message("precondition failed").build();
    }

    private static byte[] readAll(RequestBody body) {
        try (InputStream in = body.contentStreamProvider().newStream()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
