package com.horsecoder.common.whuTalent.core.request;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import okhttp3.*;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class GPTRequestUtil implements RequestUtil {

    private static String url = "https://api.openai.com/v1/models";

    private static String model = "gpt-4o";

    private static String reasoningEffort = null;

    private static String generationEffort = null;

    private static String key = "";

    private static String userAgent = "";

    private static JSONArray prompts = null;

    public static void init(JSONObject object) {
        url = object.getString("url") == null ? "https://api.openai.com/v1/models" : object.getString("url");
        model = object.getString("model") == null ? "gpt-4o" : object.getString("model");
        reasoningEffort = object.getString("reasoningEffort");
        generationEffort = object.getString("generationEffort");
        key = object.getString("key") == null ? "" : object.getString("key");
        userAgent = object.getString("userAgent") == null ? "" : object.getString("userAgent");
        prompts = object.getJSONArray("prompts") == null ? null : object.getJSONArray("prompts");
    }

    public static final OkHttpClient HTTP_CLIENT =
            new OkHttpClient().newBuilder().readTimeout(600, TimeUnit.SECONDS).build();

    @Override
    public String run(String question) throws Exception {
        GPTContext.init();

        Map<String, Object> map = new HashMap<>();

        List<Map<String, String>> messages = new ArrayList<>();
        if (prompts != null) {
            for (int i = 0; i < prompts.size(); i++) {
                Map<String, String> promptMap = new HashMap<>();
                promptMap.put("role", prompts.getJSONObject(i).getString("role"));
                promptMap.put("content", prompts.getJSONObject(i).getString("content"));
                messages.add(promptMap);
            }
        }

        Map<String, String> contentMap = new HashMap<>();
        contentMap.put("role", "user");
        contentMap.put("content", question);
        messages.add(contentMap);


        map.put("model", model);
        map.put("messages", messages);
        map.put("stream", true);
        String effort = generationEffort != null && !generationEffort.isEmpty()
                ? generationEffort : reasoningEffort;
        if (effort != null && !effort.isEmpty()) {
            map.put("reasoning_effort", effort);
        }
//        map.put("enable_thinking", false);


        MediaType mediaType = MediaType.parse("application/json");
        RequestBody body = RequestBody.create(mediaType, JSONObject.toJSONString(map));
        Request request = new Request.Builder()
                .url(url)
                .method("POST", body)
                .addHeader("Accept", "application/json")
                .addHeader("Authorization", "Bearer " + key)
                .addHeader("User-Agent", userAgent)
                .addHeader("Content-Type", "application/json")
                .build();

        Response response = HTTP_CLIENT.newCall(request).execute();
        if (!response.isSuccessful()) {
            String responseContent;
            try {
                responseContent = response.body() == null ? "" : response.body().string();
            } finally {
                response.close();
            }
            throw new IllegalStateException("GPT HTTP " + response.code() + ": " + head(responseContent));
        }

        StringBuilder content = new StringBuilder();
        StringBuilder raw = new StringBuilder();
        try {
            if (response.body() == null) {
                throw new IllegalStateException("GPT response body is null");
            }
            try (BufferedReader reader = new BufferedReader(response.body().charStream())) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith(":")) {
                        continue;
                    }
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if ("[DONE]".equals(data)) {
                        break;
                    }
                    if (raw.length() < 2000) {
                        raw.append(data).append("\n");
                    }
                    try {
                        JSONObject chunk = JSONObject.parseObject(data);
                        JSONArray choices = chunk == null ? null : chunk.getJSONArray("choices");
                        if (choices == null || choices.isEmpty()) {
                            continue;
                        }
                        JSONObject choice = choices.getJSONObject(0);
                        JSONObject delta = choice.getJSONObject("delta");
                        if (delta != null && delta.get("content") != null) {
                            content.append(delta.get("content"));
                            continue;
                        }
                        JSONObject message = choice.getJSONObject("message");
                        if (message != null && message.get("content") != null) {
                            content.append(message.get("content"));
                        }
                    } catch (Exception parseError) {
                        // ignore malformed SSE chunk
                    }
                }
            }
        } finally {
            response.close();
        }
        if (content.length() == 0) {
            throw new IllegalStateException("GPT stream returned no content: " + head(raw.toString()));
        }
        return fileProc(content.toString());
    }

    private static String head(String text) {
        if (text == null) {
            return "null";
        }
        return text.length() > 500 ? text.substring(0, 500) + "..." : text;
    }

    private static String fileProc(String content) {
        String target1 = "```jsonl";
        String target2 = "```";
        String target3 = "```json";
        if (content.startsWith(target1)) {
            content = content.substring(target1.length());
        }
        if (content.startsWith(target3)) {
            content = content.substring(target3.length());
        }
        if (content.endsWith(target2)) {
            content = content.substring(0, content.length() - target2.length());
        }
        int endIndex = content.indexOf("```");
        if (endIndex > 0)
            content = content.substring(0, endIndex);
        // 模型有时会在 JSON 前后加解释文字，截取第一个 { 到最后一个 }。
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start >= 0 && end > start) {
            content = content.substring(start, end + 1);
        }
        return content;
    }

}
