package com.example.ecom.core.api.auth;

import com.example.ecom.core.data.TokenStore;
import com.example.ecom.core.data.User;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AuthInterceptorTest {

    /** Kho token trong bộ nhớ thay cho SharedPreferences. */
    static final class MemoryTokens implements TokenStore {
        volatile String access = "old-access", refresh = "old-refresh";
        public String getAccessToken() { return access; }
        public String getRefreshToken() { return refresh; }
        public User getUser() { return new User(); }
        public void save(String a, String r, User u) { access = a; refresh = r; }
        public void clear() { access = null; refresh = null; }
    }

    private static final String REFRESHED =
            "{\"success\":true,\"data\":{\"accessToken\":\"new-access\",\"refreshToken\":\"new-refresh\"}}";

    private final MemoryTokens tokens = new MemoryTokens();
    private final AtomicInteger expired = new AtomicInteger();

    private OkHttpClient client(MockWebServer server) {
        AuthService refreshService = new Retrofit.Builder().baseUrl(server.url("/api/"))
                .addConverterFactory(GsonConverterFactory.create()).build().create(AuthService.class);
        TokenRefresher refresher = new TokenRefresher(tokens, refreshService, expired::incrementAndGet);
        return new OkHttpClient.Builder().addInterceptor(new AuthInterceptor(tokens, refresher)).build();
    }

    private static Response get(OkHttpClient client, MockWebServer server, String path) throws Exception {
        return client.newCall(new Request.Builder().url(server.url(path)).build()).execute();
    }

    /** API trả 401 cho token cũ, 200 cho token mới; /auth/refresh cấp token mới. */
    private static Dispatcher expiringServer(AtomicInteger refreshCalls) {
        return new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                if (request.getPath().endsWith("/auth/refresh")) {
                    refreshCalls.incrementAndGet();
                    return new MockResponse().setBody(REFRESHED);
                }
                if ("Bearer new-access".equals(request.getHeader("Authorization")))
                    return new MockResponse().setBody("{\"success\":true,\"data\":\"ok\"}");
                return new MockResponse().setResponseCode(401).setBody("{\"success\":false,\"message\":\"Access token đã hết hạn\"}");
            }
        };
    }

    @Test public void expiredTokenIsRefreshedAndRequestRetried() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            AtomicInteger refreshCalls = new AtomicInteger();
            server.setDispatcher(expiringServer(refreshCalls));
            server.start();
            try (Response response = get(client(server), server, "/api/orders")) {
                assertEquals(200, response.code());
            }
            assertEquals(1, refreshCalls.get());
            assertEquals("new-access", tokens.access);
            assertEquals("new-refresh", tokens.refresh);
            assertEquals(0, expired.get());

            server.takeRequest(); // lần gọi đầu bị 401
            String refreshBody = server.takeRequest().getBody().readUtf8();
            assertTrue(refreshBody.contains("\"accessToken\":\"old-access\""));
            assertTrue(refreshBody.contains("\"refreshToken\":\"old-refresh\""));
            assertEquals("Bearer new-access", server.takeRequest().getHeader("Authorization"));
        }
    }

    @Test public void concurrent401sRefreshOnlyOnce() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            AtomicInteger refreshCalls = new AtomicInteger();
            server.setDispatcher(expiringServer(refreshCalls));
            server.start();
            OkHttpClient client = client(server);
            ExecutorService pool = Executors.newFixedThreadPool(8);
            try {
                CountDownLatch gate = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (int i = 0; i < 8; i++) results.add(pool.submit(() -> {
                    gate.await();
                    try (Response r = get(client, server, "/api/cart")) { return r.code(); }
                }));
                gate.countDown();
                for (Future<Integer> f : results) assertEquals(200, (int) f.get(10, TimeUnit.SECONDS));
            } finally {
                pool.shutdownNow();
            }
            assertEquals(1, refreshCalls.get());
        }
    }

    @Test public void forbiddenKeepsSessionAndDoesNotRefresh() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(403).setBody("{\"success\":false,\"message\":\"Forbidden\"}"));
            server.start();
            try (Response response = get(client(server), server, "/api/admin/orders")) {
                assertEquals(403, response.code());
            }
            assertEquals(1, server.getRequestCount());
            assertEquals("old-access", tokens.access);
            assertEquals(0, expired.get());
        }
    }

    @Test public void failedRefreshEndsSessionOnce() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.setDispatcher(new Dispatcher() {
                @Override public MockResponse dispatch(RecordedRequest request) {
                    if (request.getPath().endsWith("/auth/refresh"))
                        return new MockResponse().setResponseCode(401).setBody("{\"success\":false,\"message\":\"Refresh token hết hạn\"}");
                    return new MockResponse().setResponseCode(401).setBody("{\"success\":false}");
                }
            });
            server.start();
            OkHttpClient client = client(server);
            try (Response r = get(client, server, "/api/orders")) { assertEquals(401, r.code()); }
            try (Response r = get(client, server, "/api/cart")) { assertEquals(401, r.code()); }
            assertNull(tokens.access);
            assertNull(tokens.refresh);
            assertEquals(1, expired.get());
        }
    }

    @Test public void publicLogin401DoesNotRefresh() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"success\":false,\"message\":\"Sai mật khẩu\"}"));
            server.start();
            try (Response r = get(client(server), server, "/api/auth/login")) { assertEquals(401, r.code()); }
            assertEquals(1, server.getRequestCount());
            assertNull(server.takeRequest().getHeader("Authorization"));
            assertEquals("old-access", tokens.access);
        }
    }

    @Test public void multipartKeepsBoundaryAcceptAndBearer() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "image/png").setBody("png-fixture"));
            server.start();
            MultipartBody body = new MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("person", "person.jpg",
                            RequestBody.create(MediaType.parse("image/jpeg"), new byte[]{1, 2, 3})).build();
            Request request = new Request.Builder().url(server.url("/api/try-on"))
                    .header("Accept", "image/png, application/json").post(body).build();
            try (Response response = client(server).newCall(request).execute()) {
                assertEquals("png-fixture", response.body().string());
            }
            RecordedRequest sent = server.takeRequest();
            assertEquals("Bearer old-access", sent.getHeader("Authorization"));
            assertEquals("image/png, application/json", sent.getHeader("Accept"));
            assertTrue(sent.getHeader("Content-Type").startsWith("multipart/form-data; boundary="));
        }
    }

    @Test public void jsonRequestsDefaultToJsonAccept() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody("{}"));
            server.start();
            try (Response ignored = get(client(server), server, "/api/products")) {
                assertEquals("application/json", server.takeRequest().getHeader("Accept"));
            }
        }
    }
}
