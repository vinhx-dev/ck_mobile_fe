package com.example.ecom.core.api;

import java.io.IOException;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

public class HttpTransportTest {
    private static MockResponse brokenChunks() {
        return new MockResponse().setBody("invalid chunk framing")
                .removeHeader("Content-Length").setHeader("Transfer-Encoding", "chunked");
    }
    private static HttpTransport transport(MockWebServer server) {
        return new HttpTransport(new OkHttpClient.Builder().retryOnConnectionFailure(false).build(),
                server.url("/api/").toString());
    }
    @Test public void imageResponseRetriesOnceOnFreshConnectionAfterBrokenChunks() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            String expected="{\"success\":true,\"data\":[{\"id\":66,\"image\":\"saved-image\"}]}";
            server.enqueue(brokenChunks());
            server.enqueue(new MockResponse().setBody(expected));
            server.start();
            RawResponse response=transport(server).execute("GET","/products/search",null,null);
            assertEquals(200,response.statusCode);
            assertEquals(expected,response.body);
            assertEquals(2,server.getRequestCount());
            assertEquals("/api/products/search",server.takeRequest().getPath());
            var retry=server.takeRequest();
            assertEquals("GET",retry.getMethod());
            assertEquals("close",retry.getHeader("Connection"));
            assertEquals(0,retry.getSequenceNumber());
        }
    }
    @Test public void orderSubmissionIsNeverReplayedAfterBrokenResponse() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(brokenChunks()); server.start();
            try {
                transport(server).execute("POST","/orders",null,null);
                fail("Broken response should propagate without submitting the order again");
            } catch (IOException expected) { assertEquals(1,server.getRequestCount()); }
        }
    }
    @Test public void failedReadStopsAfterTwoRetries() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(brokenChunks()); server.enqueue(brokenChunks()); server.enqueue(brokenChunks()); server.start();
            try {
                transport(server).execute("GET","/products/details/66",null,null);
                fail("Repeated broken responses should propagate an error");
            } catch (IOException expected) { assertEquals(3,server.getRequestCount()); }
        }
    }
    @Test public void secondBrokenReadRecoversWithOneLastFreshConnection() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(brokenChunks()); server.enqueue(brokenChunks());
            server.enqueue(new MockResponse().setBody("complete response")); server.start();
            RawResponse response=transport(server).execute("GET","/products/details/37",null,null);
            assertEquals("complete response",response.body);
            assertEquals(3,server.getRequestCount());
            server.takeRequest();
            assertEquals(0,server.takeRequest().getSequenceNumber());
            assertEquals(0,server.takeRequest().getSequenceNumber());
        }
    }
    @Test public void timedOutReadIsNotRetried() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody("delayed response").setBodyDelay(1,java.util.concurrent.TimeUnit.SECONDS));
            server.start();
            HttpTransport slow=new HttpTransport(new OkHttpClient.Builder().retryOnConnectionFailure(false)
                    .readTimeout(100,java.util.concurrent.TimeUnit.MILLISECONDS).build(),server.url("/api/").toString());
            try {
                slow.execute("GET","/products/search",null,null);
                fail("Timeout must propagate");
            } catch(java.io.InterruptedIOException expected) { assertEquals(1,server.getRequestCount()); }
        }
    }
    @Test public void serverErrorIsReturnedWithoutRetry() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(503).setBody("server error")); server.start();
            RawResponse response=transport(server).execute("GET","/products/search",null,null);
            assertEquals(503,response.statusCode);
            assertEquals(1,server.getRequestCount());
        }
    }
}
