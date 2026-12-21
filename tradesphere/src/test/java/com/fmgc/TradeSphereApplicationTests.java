package com.fmgc;

import com.bnagritech.tradesphere.TradeSphereApplication;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Starts the whole application. This is an integration test: the startup hooks read and write MongoDB, so it
 * needs a MongoDB running on localhost. It uses its own database and dummy values for the settings the app reads
 * from the environment, so it never touches the real database or real secrets. Without a local MongoDB it is skipped.
 */
@SpringBootTest(classes = TradeSphereApplication.class)
@TestPropertySource(properties = {
        "MONGO_URI=mongodb://localhost:27017/tradesphere_test",
        "JWT_SECRET=context-test-only-jwt-secret-0123456789",
        "MAIL_TENANT_ID=test",
        "MAIL_CLIENT_ID=test",
        "MAIL_CLIENT_SECRET=test",
        "MAIL_FROM=test@example.com",
        "MAIL_USERNAME=test",
        "MAIL_PASSWORD=test",
        "PUBLIC_KEY=test-public-key",
        "PRIVATE_KEY=test-private-key",
        "IMAGEKIT_URL_ENDPOINT=https://ik.example.invalid"
})
class TradeSphereApplicationTests {

    @BeforeAll
    static void requireLocalMongoDb() {
        assumeTrue(isListening("localhost", 27017), "No MongoDB on localhost:27017; start one to run this test");
    }

    @Test
    void contextLoads() {
    }

    private static boolean isListening(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
