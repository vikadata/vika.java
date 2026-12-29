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

package cn.vika.client.api.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import cn.vika.client.api.http.AbstractApi;
import cn.vika.core.http.DefaultHttpClient;
import cn.vika.core.http.GenericTypeReference;
import cn.vika.core.http.HttpHeader;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PagerTest {
    private final List<Map<String, ?>> requests = new ArrayList<>();
    private int total = 2;
    private final DefaultHttpClient client = new DefaultHttpClient() {
        @Override
        @SuppressWarnings("unchecked")
        public <T> T get(String url, HttpHeader header, GenericTypeReference<T> type, Map<String, ?> params) {
            requests.add(params);
            PagerInfo<String> data = new PagerInfo<>();
            data.setTotal(total);
            data.setPageSize(1);
            if (total > 0) {
                data.setRecords(Collections.singletonList("item" + params.get("pageNum")));
            }
            return (T) HttpResult.<PagerInfo<String>>builder().withData(data).build();
        }
    };
    private final AbstractApi api = new AbstractApi(null) {
        @Override
        public DefaultHttpClient getDefaultHttpClient() {
            return client;
        }
    };

    @Test
    void missingPageStartsAtOneAndPreservesFilters() {
        ApiQueryParam query = new ApiQueryParam().withView("viw1");
        Pager<String> pager = new Pager<>(api, "/records", query, String.class);
        assertThat(pager.all()).containsExactly("item1", "item2");
        assertThat(requests).hasSize(2);
        assertThat(requests.get(1)).containsOnlyKeys("pageNum", "viewId");
        assertThat(requests.get(1).get("viewId")).isEqualTo("viw1");
        assertThat(query).doesNotContainKey("pageNum");
    }

    @Test
    void invalidPageNumbersAreReplacedRatherThanAppended() {
        for (int page : new int[] {0, -1}) {
            ApiQueryParam query = new ApiQueryParam(page, 1);
            assertThat(new Pager<>(api, "/records", query, String.class).all())
                    .containsExactly("item1", "item2");
            assertThat(query.toMap().get("pageNum")).isEqualTo(String.valueOf(page));
        }
    }

    @Test
    void allRestartsAtOneEvenAfterLoadingAnotherPage() {
        Pager<String> pager = new Pager<>(api, "/records", new ApiQueryParam(2, 1), String.class);
        assertThat(requests.get(0).get("pageNum")).isEqualTo("2");
        assertThat(pager.all()).containsExactly("item1", "item2");
        assertThat(pager.all()).containsExactly("item1", "item2");
    }

    @Test
    void streamRestartsAfterPageNavigationWithoutDuplicatingPageParameters() {
        Pager<String> pager = new Pager<>(api, "/records", 1, String.class);
        assertThat(pager.page(2)).containsExactly("item2");
        assertThat(pager.stream()).containsExactly("item1", "item2");
        for (Map<String, ?> params : requests) {
            assertThat(params).containsOnlyKeys("pageNum", "pageSize");
        }
    }

    @Test
    void nullRecordsAreEmptyForBothConstructors() {
        total = 0;
        assertThat(new Pager<>(api, "/records", 1, String.class).all()).isEmpty();
        assertThat(new Pager<>(api, "/records", new ApiQueryParam(), String.class).all()).isEmpty();
    }
}
