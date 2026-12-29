/*
 * Copyright (c) 2021 vikadata, https://vika.cn <support@vikadata.com>
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package cn.vika.client.api;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import cn.vika.client.api.http.ApiCredential;
import cn.vika.client.api.model.CreateRecordRequest;
import cn.vika.client.api.model.RecordMap;
import cn.vika.client.api.model.UpdateRecord;
import cn.vika.client.api.model.UpdateRecordRequest;
import cn.vika.core.utils.JacksonConverter;
import com.fasterxml.jackson.databind.JsonNode;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecordHttpTest {
    private final MockWebServer server = new MockWebServer();
    private VikaApiClient client;

    @BeforeEach
    void start() throws IOException {
        server.start();
        client = new VikaApiClient("http://localhost:" + server.getPort(), new ApiCredential("test"));
    }

    @AfterEach
    void stop() throws IOException {
        server.shutdown();
    }

    private MockResponse records() {
        return new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"code\":200,\"data\":{\"total\":1,\"pageNum\":1,\"pageSize\":10,"
                        + "\"records\":[{\"recordId\":\"rec1\",\"fields\":{\"title\":\"hello\"}}]}}");
    }

    @Test
    void defaultCallTimeoutAllowsDelayedResponse() throws InterruptedException {
        server.enqueue(records().setHeadersDelay(250, TimeUnit.MILLISECONDS));
        assertThat(client.getRecordApi().getRecords("dst1").all().get(0).getFields())
                .containsEntry("title", "hello");
        assertThat(take("GET").getPath()).contains("pageNum=1");
    }

    @Test
    void acceptsCallTimeoutInMilliseconds() {
        server.enqueue(records());
        assertThat(client.withCallTimeout(500).getRecordApi().getRecords("dst1").all()).hasSize(1);
    }

    @Test
    void createsAndUpdatesRecordsOverHttp() throws Exception {
        server.enqueue(records());
        server.enqueue(records());
        RecordMap input = new RecordMap().withFields(Collections.singletonMap("title", "new"));
        CreateRecordRequest create = new CreateRecordRequest().withRecords(Collections.singletonList(input));
        String id = client.getRecordApi().addRecords("dst1", create).get(0).getRecordId();
        assertThat(id).isEqualTo("rec1");
        assertThat(body("POST").at("/fields/title").asText()).isEqualTo("new");

        UpdateRecord change = new UpdateRecord().withRecordId(id).withField("title", "hello");
        UpdateRecordRequest update = new UpdateRecordRequest().withRecords(Collections.singletonList(change));
        assertThat(client.getRecordApi().updateRecords("dst1", update).get(0).getFields())
                .containsEntry("title", "hello");
        JsonNode patch = body("PATCH");
        assertThat(patch.path("recordId").asText()).isEqualTo(id);
        assertThat(patch.at("/fields/title").asText()).isEqualTo("hello");
    }

    private RecordedRequest take(String method) throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        return request;
    }

    private JsonNode body(String method) throws Exception {
        return JacksonConverter.unmarshal(take(method).getBody().readByteArray()).at("/records/0");
    }
}
