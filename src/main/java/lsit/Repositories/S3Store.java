package lsit.Repositories;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

// small helper that the three s3 repositories share, so the s3 code is written only once
// it turns objects into json and back, reads and writes keys, lists keys and handles markers
// every key the repositories pass in is relative, this class puts the root prefix in front
@Component
@ConditionalOnProperty(name = "repositories.type", havingValue = "s3")
public class S3Store {

    // a value read from s3 together with its etag
    // the etag changes on every write, so it tells us if someone else changed the object since we read it
    public record Stored<T>(T value, String etag) {}

    private final S3Client s3;
    private final String bucket;
    private final String prefix;

    // stores dates as readable text like 2026-12-02T10:15:30Z instead of a number
    // and ignores unknown fields, so json written by an older version of the app can still be read
    private final JsonMapper json = JsonMapper.builder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public S3Store(S3Client s3, @Value("${s3.bucket}") String bucket, @Value("${s3.prefix}") String prefix) {
        this.s3 = s3;
        this.bucket = bucket;
        this.prefix = prefix;
        createBucketIfMissing();
    }

    // makes the bucket on the first start
    // only a missing bucket is handled here, any other error stops the app so we notice it
    private void createBucketIfMissing() {
        try {
            s3.headBucket(b -> b.bucket(bucket));
        } catch (NoSuchBucketException e) {
            s3.createBucket(b -> b.bucket(bucket));
        }
    }

    // reads the json at key and its etag, returns null if the key does not exist
    public <T> Stored<T> read(String key, Class<T> type) {
        try {
            ResponseBytes<GetObjectResponse> bytes = s3.getObjectAsBytes(b -> b.bucket(bucket).key(prefix + key));
            T value = json.readValue(bytes.asByteArray(), type);
            return new Stored<>(value, bytes.response().eTag());
        } catch (NoSuchKeyException e) {
            return null;
        }
    }

    // same as read but without the etag, for when we only want the value
    public <T> T get(String key, Class<T> type) {
        Stored<T> stored = read(key, type);
        return stored == null ? null : stored.value();
    }

    // writes the value as json, replacing whatever is there
    public void put(String key, Object value) {
        s3.putObject(jsonRequest(key).build(), jsonBody(value));
    }

    // writes the value only if the key does not exist yet (if none match star)
    // returns false if another write created the key first
    public boolean putIfAbsent(String key, Object value) {
        return conditionalPut(jsonRequest(key).ifNoneMatch("*").build(), value);
    }

    // writes the value only if the object still has the etag we read (if match)
    // returns false if someone else changed the object in between, the caller then reads it again
    public boolean putIfMatch(String key, Object value, String etag) {
        return conditionalPut(jsonRequest(key).ifMatch(etag).build(), value);
    }

    // returns the names of the keys directly inside folder, for example the ids in index/claimable/
    public List<String> list(String folder) {
        String full = prefix + folder;
        return s3.listObjectsV2Paginator(b -> b.bucket(bucket).prefix(full))
                .contents().stream()
                .map(o -> o.key().substring(full.length()))
                .filter(name -> !name.isEmpty() && !name.contains("/"))
                .toList();
    }

    // writes an empty object, used as an index marker
    // the key itself is the information, for example index/claimable/<order id>
    public void putMarker(String key) {
        s3.putObject(b -> b.bucket(bucket).key(prefix + key), RequestBody.empty());
    }

    // removes a key, s3 does not complain if it is already gone
    public void delete(String key) {
        s3.deleteObject(b -> b.bucket(bucket).key(prefix + key));
    }

    // turns a user id into a sha 256 hex string that is safe to use in a key
    // the raw id looks like https://gitlab...#123, which has unsafe characters and shows who the user is
    public static String hash(String userId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(userId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // every java version must support sha 256, so this can not happen
            throw new IllegalStateException(e);
        }
    }

    private PutObjectRequest.Builder jsonRequest(String key) {
        return PutObjectRequest.builder().bucket(bucket).key(prefix + key).contentType("application/json");
    }

    private RequestBody jsonBody(Object value) {
        return RequestBody.fromBytes(json.writeValueAsBytes(value));
    }

    // s3 answers 412 precondition failed when the condition did not hold
    // some s3 services answer 409 conflict when two conditional writes race, we treat that the same way
    // every other error is thrown on, so it is never hidden
    private boolean conditionalPut(PutObjectRequest request, Object value) {
        try {
            s3.putObject(request, jsonBody(value));
            return true;
        } catch (S3Exception e) {
            if (e.statusCode() == 412 || e.statusCode() == 409) return false;
            throw e;
        }
    }
}
