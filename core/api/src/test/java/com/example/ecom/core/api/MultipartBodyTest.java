package com.example.ecom.core.api;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class MultipartBodyTest {
    @Test public void productUploadSendsJsonDataAndBinaryImageParts() throws Exception {
        byte[] image = new byte[] {0, 1, (byte) 255, 13, 10};
        MultipartBody body = MultipartBody.withJsonData("{\"name\":\"Áo thun\",\"quantity\":5}",
                Collections.singletonList(new FilePart("image", "product.png", "image/png", image)));
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        body.writeTo(stream);
        String wire = new String(stream.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(body.contentType().startsWith("multipart/form-data; boundary="));
        assertTrue(wire.contains("name=\"data\"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{\"name\":\"Áo thun\""));
        assertTrue(wire.contains("name=\"image\"; filename=\"product.png\"\r\nContent-Type: image/png\r\n\r\n"));
        byte[] payload = stream.toByteArray();
        int offset = wire.substring(0, wire.indexOf("Content-Type: image/png\r\n\r\n") + 27)
                .getBytes(StandardCharsets.UTF_8).length;
        assertArrayEquals(image, java.util.Arrays.copyOfRange(payload, offset, offset + image.length));
        assertTrue(wire.endsWith("--\r\n"));
    }
}
