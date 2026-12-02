package lsit;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.test.context.bean.override.convention.TestBean;

import lsit.Repositories.FakeS3Client;
import lsit.Repositories.IMenuItemRepo;
import lsit.Repositories.IOrderRepo;
import lsit.Repositories.IRestaurantRepo;
import lsit.Repositories.InMemoryMenuItemRepo;
import lsit.Repositories.InMemoryOrderRepo;
import lsit.Repositories.InMemoryRestaurantRepo;
import lsit.Repositories.S3MenuItemRepo;
import lsit.Repositories.S3OrderRepo;
import lsit.Repositories.S3RestaurantRepo;
import software.amazon.awssdk.services.s3.S3Client;

// starts the whole app once per storage type and checks that every repository interface
// gets exactly the implementation that repositories.type asks for
// this catches wiring mistakes, like two repositories for one interface or none at all
class MainTest {

    // a fake gitlab login, so the test needs neither the real gitlab secret nor the network
    // because we give spring this registration, it does not ask gitlab for its settings at startup
    @TestConfiguration
    static class FakeGitLabLogin {
        @Bean
        ClientRegistrationRepository clientRegistrationRepository() {
            return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId("gitlab")
                    .clientId("test-client")
                    .clientSecret("test-secret")
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                    .authorizationUri("https://gitlab.test/oauth/authorize")
                    .tokenUri("https://gitlab.test/oauth/token")
                    .userInfoUri("https://gitlab.test/oauth/userinfo")
                    .userNameAttributeName("sub")
                    .build());
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "GITLAB_CLIENT_ID=test-client", "GITLAB_CLIENT_SECRET=test-secret",
            "repositories.type=inmemory"})
    @Import(FakeGitLabLogin.class)
    class InMemoryStorage {

        @Autowired IRestaurantRepo restaurants;
        @Autowired IMenuItemRepo menu;
        @Autowired IOrderRepo orders;

        @Test
        void usesTheInMemoryRepositories() {
            assertInstanceOf(InMemoryRestaurantRepo.class, restaurants);
            assertInstanceOf(InMemoryMenuItemRepo.class, menu);
            assertInstanceOf(InMemoryOrderRepo.class, orders);
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "GITLAB_CLIENT_ID=test-client", "GITLAB_CLIENT_SECRET=test-secret",
            "repositories.type=s3",
            "s3.endpoint=http://localhost:9000", "s3.access-key=test", "s3.secret-key=test",
            "s3.bucket=test-bucket", "s3.prefix=food/"})
    @Import(FakeGitLabLogin.class)
    class S3Storage {

        // replaces the real s3 client from S3Config with the fake one, so no bucket is needed
        @TestBean
        S3Client s3Client;

        static S3Client s3Client() {
            return new FakeS3Client();
        }

        @Autowired IRestaurantRepo restaurants;
        @Autowired IMenuItemRepo menu;
        @Autowired IOrderRepo orders;

        @Test
        void usesTheS3Repositories() {
            assertInstanceOf(S3RestaurantRepo.class, restaurants);
            assertInstanceOf(S3MenuItemRepo.class, menu);
            assertInstanceOf(S3OrderRepo.class, orders);
        }
    }
}
