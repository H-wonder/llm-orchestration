package com.horsecoder.common.whuTalent.core.flow.Run.code;

import cc.eamon.open.flow.config.builder.flow.FlowConfigBuilder;
import cc.eamon.open.flow.config.constants.FlowConstants;
import cc.eamon.open.flow.config.flow.FlowConfig;
import cc.eamon.open.flow.config.flow.FlowNodeConfig;
import cc.eamon.open.flow.config.flow.node.FlowParamConfig;
import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.parser.Feature;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.BridgeClient;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.FlowLiterals;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.StructureExecutor;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.TaskContext;
import com.horsecoder.common.whuTalent.core.request.GPTContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


/**
 * 运行
 *
 * @com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RUN <p>
 * Author: horsecoder
 * Email: eamon@horsecoder.com
 */
@FlowComponent
public class FlowCodeRun {

    private static final Logger logger = LoggerFactory.getLogger(FlowCodeRun.class);

    private static final String FLOW_RUN_ID =
            "@com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RUN";
    private static final String FLOW_RETRIEVE_ID =
            "@com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RETRIEVE";
    private static final String EXAMPLE_FLOW_ID =
            "@cn.edu.whu.ymxiong/FLOW_EXAMPLE_API_TASK";
    private static final String GENERATED_FLOW_ID =
            "@cn.edu.whu.ymxiong/FLOW_TASK";

    /**
     * 数据集任务只需要这些 skill；算术/字符串 toy skill 不放进 prompt，减少生成时间。
     */
    private static final String[] DATASET_SKILL_KEYS = {
            "FLOW_API_FETCH", "FLOW_BASE64_ENCODE", "FLOW_JSON_GET", "FLOW_REGEX_GET",
            "FLOW_FORMAT", "FLOW_CONCAT", "FLOW_LOOP"
    };

    private static final int MAX_SCHEMAS = 20;

    /**
     * 运行
     * FLOW_CODE_RUN
     *
     * @param structure 结构
     * @result result 运行结果
     */
    @Flow("FLOW_CODE_RUN")
    public void flowCodeRun(
            String structure
    ) throws Exception {
        JSONObject output = new JSONObject(true);
        String result;

        logger.info("FLOW_RUN start, structure length={}", structure == null ? 0 : structure.length());

        try {
            JSONObject structureJson = JSONObject.parseObject(structure);
            String bridgeUrl = extractBridgeUrl(structureJson);
            TaskContext.setBridgeUrl(bridgeUrl);
            logger.info("bridge={}", bridgeUrl);

            BridgeClient bridge = new BridgeClient(bridgeUrl);

            JSONObject meta = structureJson == null ? null : structureJson.getJSONObject("meta");
            String mode = meta == null ? null : meta.getString("mode");
            if (mode == null || mode.trim().isEmpty()) {
                JSONArray structureNodes = structureJson == null ? null : structureJson.getJSONArray("nodes");
                mode = structureNodes != null && !structureNodes.isEmpty() ? "llm+prior" : "llm";
            }
            logger.info("mode={}", mode);
            if ("manual".equals(mode)) {
                JSONObject manualRun = new StructureExecutor(structureJson).run();
                JSONObject manualScore = bridge.getJson("/score");
                output.put("task", meta == null ? null : meta.getString("task"));
                output.put("mode", "manual");
                output.put("run", manualRun);
                output.put("score", manualScore);
                result = output.toJSONString();
                logger.info("manual mode done, score={}", manualScore.get("score"));
                FlowEngine.instance().register(FLOW_RUN_ID, "result", result);
                return;
            }
            if ("hybrid".equals(mode)) {
                JSONObject priorStructure = loadPriorStructure(meta, bridgeUrl);
                if (priorStructure != null) {
                    JSONObject manualRun = new StructureExecutor(priorStructure).run();
                    JSONObject manualScore = bridge.getJson("/score");
                    logger.info("hybrid: manual prior score={}", manualScore.get("score"));
                    if (manualScore.getDoubleValue("score") >= 1.0) {
                        output.put("task", meta.getString("task"));
                        output.put("mode", "hybrid-manual");
                        output.put("run", manualRun);
                        output.put("score", manualScore);
                        result = output.toJSONString();
                        FlowEngine.instance().register(FLOW_RUN_ID, "result", result);
                        return;
                    }
                    JSONObject taskInfo = bridge.getJson("/task");
                    JSONObject llmRun = runLlmStructure(
                            bridge, meta, taskInfo, bridgeUrl, priorStructure.toJSONString());
                    JSONObject llmScore = bridge.getJson("/score");
                    output.put("task", taskInfo.getString("task_name"));
                    output.put("mode", "hybrid-llm");
                    output.put("priorTask", meta.getString("priorTask"));
                    output.put("run", llmRun);
                    output.put("score", llmScore);
                    result = output.toJSONString();
                    logger.info("hybrid: fallback llm score={}", llmScore.get("score"));
                    FlowEngine.instance().register(FLOW_RUN_ID, "result", result);
                    return;
                }
                logger.warn("hybrid: no prior structure found, falling back to llm-structure");
                mode = "llm-structure";
            }

            String prior = null;
            if ("llm+prior".equals(mode)) {
                prior = summarizePrior(structureJson);
                logger.info("prior structure length={}", prior.length());
            }

            JSONObject taskInfo = bridge.getJson("/task");

            if ("llm-structure".equals(mode)) {
                JSONObject structureRun = runLlmStructure(
                        bridge, meta, taskInfo, bridgeUrl, null);
                JSONObject structureScore = bridge.getJson("/score");
                output.put("task", taskInfo.getString("task_name"));
                output.put("mode", "llm-structure");
                output.put("run", structureRun);
                output.put("score", structureScore);
                result = output.toJSONString();
                logger.info("llm-structure done, score={}", structureScore.get("score"));
                FlowEngine.instance().register(FLOW_RUN_ID, "result", result);
                return;
            }

            String taskName = taskInfo.getString("task_name");
            String taskPrompt = taskInfo.getString("prompt");
            Object tools = taskInfo.get("tools");
            logger.info("task={}, prompt length={}, tools={}",
                    taskName, taskPrompt == null ? 0 : taskPrompt.length(), tools);

            Object apiSchemas = collectApiSchemas(bridge, taskPrompt, tools);
            logger.info("pre-retrieved api schemas={}", apiSchemas instanceof List ? ((List<?>) apiSchemas).size() : -1);

            FlowConfig exampleConfig = FlowEngine.instance().getFlows().get(EXAMPLE_FLOW_ID);
            if (exampleConfig == null) {
                throw new IllegalStateException("example flow not found: " + EXAMPLE_FLOW_ID);
            }
            String exampleString = FlowConfigBuilder.toJSONString(exampleConfig);

            List<String> skills = retrieveSkills(structure);
            logger.info("retrieved skills={}", skills == null ? -1 : skills.size());
            skills = filterDatasetSkills(skills);
            logger.info("dataset skills={}", skills.size());

            String prompt = buildPrompt(exampleString, taskPrompt, tools, skills, apiSchemas, prior);
            logger.info("generation prompt length={}", prompt.length());

            String generatedOverride = null;
            if (meta != null) {
                generatedOverride = meta.getString("generatedFlow");
            }
            String gptResult;
            String providedId = null;
            if (generatedOverride != null && !generatedOverride.trim().isEmpty()) {
                gptResult = generatedOverride;
                JSONObject provided = JSONObject.parseObject(gptResult);
                providedId = provided == null ? null : provided.getString("id");
                logger.info("using provided generated flow, length={}, id={}", gptResult.length(), providedId);
            } else {
                gptResult = GPTContext.gptRequest.run(prompt);
            }
            logger.info("generated flow length={}, head={}", gptResult.length(), head(gptResult));
            try {
                Files.write(Paths.get("/tmp/generated-flow.json"),
                        gptResult.getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                // debug dump only
            }

            List<String[]> literals = new ArrayList<>();
            String preparedFlow = FlowLiterals.prepare(gptResult, literals);
            Map<String, FlowConfig> before = new HashMap<>(FlowEngine.instance().getFlows());
            FlowEngine.instance().addFlow(preparedFlow);
            Map<String, FlowConfig> after = FlowEngine.instance().getFlows();
            String generatedId = providedId != null ? providedId : after.keySet().stream()
                    .filter(id -> !before.containsKey(id))
                    .findFirst()
                    .orElse(GENERATED_FLOW_ID);
            FlowConfig generated = after.get(generatedId);
            if (generated == null) {
                throw new IllegalStateException("generated flow not registered: " + generatedId);
            }
            logger.info("generated flow id={}, nodes={}",
                    generatedId, generated.getNodes() == null ? 0 : generated.getNodes().size());

            for (String[] literal : literals) {
                FlowEngine.instance().register(literal[0], literal[1], literal[2]);
            }
            logger.info("registered node literals={}", literals.size());
            Object flowResult = FlowEngine.instance().run(generatedId).retrieve("result");
            logger.info("generated flow result={}", flowResult);

            JSONObject score = bridge.getJson("/score");
            logger.info("score={}, assertions={}/{}",
                    score.get("score"), score.get("assertions_passed"), score.get("assertions_total"));

            output.put("task", taskName);
            output.put("flowId", generatedId);
            output.put("flowResult", flowResult);
            output.put("score", score);
            result = output.toJSONString();
        } catch (Throwable e) {
            logger.error("FLOW_RUN failed", e);
            output.put("error", e.getMessage() == null ? e.toString() : e.getMessage());
            result = output.toJSONString();
        }

        logger.info("FLOW_RUN end, result={}", result);

        // 结束流程：显式写回 FLOW_RUN 的 scope。
        // 生成流程执行后 flowScope 会停在最后一个 skill 的 id 上，不能再用无 scope 的 register。
        FlowEngine.instance().register(FLOW_RUN_ID, "result", result);
        logger.info("after register, default result={}",
                FlowEngine.instance().retrieve(FlowConstants.SCOPE_DEFAULT, "result"));
        logger.info("after register, FLOW_RUN result={}",
                FlowEngine.instance().retrieve(FLOW_RUN_ID, "result"));
    }

    @SuppressWarnings("unchecked")
    private static List<String> retrieveSkills(String structure) throws Exception {
        return (List<String>) FlowEngine.instance()
                .register("structure", structure)
                .run(FLOW_RETRIEVE_ID)
                .retrieve("skills");
    }

    private static Object collectApiSchemas(BridgeClient bridge, String taskPrompt, Object tools) {
        List<Object> collected = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<String> queries = new ArrayList<>();
        List<String> services = new ArrayList<>();

        if (tools instanceof JSONArray) {
            for (Object tool : (JSONArray) tools) {
                String name = String.valueOf(tool);
                if (name.trim().isEmpty()) {
                    continue;
                }
                queries.add(name.replace('_', ' '));
                services.add(serviceToken(name));
            }
        }
        if (queries.isEmpty() && taskPrompt != null && !taskPrompt.trim().isEmpty()) {
            queries.add(taskPrompt);
            services.add(null);
        }

        for (int queryIndex = 0; queryIndex < queries.size(); queryIndex++) {
            String query = queries.get(queryIndex);
            String service = services.get(queryIndex);
            try {
                Map<String, Object> arguments = new LinkedHashMap<>();
                arguments.put("query", query);
                arguments.put("top_k", 20);
                Object result = bridge.call("api_search", arguments);
                JSONObject resultJson = JSONObject.parseObject(JSON.toJSONString(result));
                JSONArray results = resultJson == null ? null : resultJson.getJSONArray("results");
                if (results == null) {
                    continue;
                }

                // api_search 的原始顺序会把 create/append 等写端点排在读端点前面；
                // 按工具意图（get/add/update）重排，保证 "get many rows" 能拿到 GET values。
                List<JSONObject> candidates = new ArrayList<>();
                for (int i = 0; i < results.size(); i++) {
                    JSONObject item = results.getJSONObject(i);
                    String url = item.getString("url");
                    if (service != null && (url == null || !url.toLowerCase().contains(service))) {
                        continue;
                    }
                    candidates.add(item);
                }
                candidates.sort((left, right) ->
                        Integer.compare(relevanceScore(query, right), relevanceScore(query, left)));

                int taken = 0;
                for (JSONObject item : candidates) {
                    if (taken >= 4 || collected.size() >= MAX_SCHEMAS) {
                        break;
                    }
                    String key = item.getString("method") + " " + item.getString("url");
                    if (seen.add(key)) {
                        collected.add(compactSchema(item));
                        taken++;
                    }
                }
                if (taken == 0 && service != null) {
                    for (int i = 0; i < results.size() && i < 2 && collected.size() < MAX_SCHEMAS; i++) {
                        JSONObject item = results.getJSONObject(i);
                        String key = item.getString("method") + " " + item.getString("url");
                        if (seen.add(key)) {
                            collected.add(compactSchema(item));
                        }
                    }
                }
            } catch (Exception e) {
                logger.warn("api_search failed for query={}: {}", query, e.getMessage());
            }
        }
        return collected;
    }

    /**
     * 端点与工具名的相关度：先按 HTTP 方法匹配意图，再看 url/描述的关键词重叠。
     */
    private static int relevanceScore(String query, JSONObject item) {
        String text = query == null ? "" : query.toLowerCase();
        String method = String.valueOf(item.getString("method")).toUpperCase();
        String haystack = (String.valueOf(item.getString("url")) + " "
                + String.valueOf(item.getString("description")) + " "
                + String.valueOf(item.getString("request"))).toLowerCase();

        boolean read = containsAny(text, "get", "find", "list", "search", "read",
                "retrieve", "rows", "lookup");
        boolean create = containsAny(text, "create", "add", "send", "post", "insert",
                "append", "upload");
        boolean update = containsAny(text, "update", "edit", "change", "set", "patch",
                "modify");
        boolean delete = containsAny(text, "delete", "remove", "archive");

        int score = 0;
        if (read && "GET".equals(method)) score += 60;
        if (create && ("POST".equals(method) || "PUT".equals(method))) score += 40;
        if (update && ("PATCH".equals(method) || "PUT".equals(method))) score += 40;
        if (delete && "DELETE".equals(method)) score += 40;
        if (read && "POST".equals(method)) score -= 15;
        if (update && "GET".equals(method)) score -= 5;

        for (String token : text.split("[^a-z0-9]+")) {
            if (token.length() > 2 && haystack.contains(token)) {
                score += 3;
            }
        }
        return score;
    }

    private static boolean containsAny(String text, String... keys) {
        for (String key : keys) {
            if (text.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private static String serviceToken(String tool) {
        String text = tool == null ? "" : tool.toLowerCase();
        if (text.startsWith("google_sheets")) {
            return "sheets";
        }
        if (text.startsWith("google_calendar")) {
            return "calendar";
        }
        if (text.startsWith("google_drive")) {
            return "drive";
        }
        int index = text.indexOf('_');
        return index > 0 ? text.substring(0, index) : text;
    }

    private static JSONObject compactSchema(JSONObject item) {
        JSONObject compact = new JSONObject(true);
        for (String key : new String[]{"id", "method", "url", "description", "parameters", "request"}) {
            if (item.containsKey(key)) {
                compact.put(key, item.get(key));
            }
        }
        return compact;
    }

    private static List<String> filterDatasetSkills(List<String> skills) {
        List<String> filtered = new ArrayList<>();
        if (skills == null) {
            return filtered;
        }
        for (String skill : skills) {
            for (String key : DATASET_SKILL_KEYS) {
                if (skill.contains(key)) {
                    filtered.add(skill);
                    break;
                }
            }
        }
        return filtered;
    }

    private static String buildPrompt(String exampleString, String taskPrompt, Object tools,
                                      List<String> skills, Object apiSchemas, String prior) {
        StringBuilder builder = new StringBuilder();
        builder.append(exampleString).append("\n\n");
        builder.append("参考上面的示例，生成一个 rsi-flow 编排 JSON。\n");
        builder.append("id 使用 ").append(GENERATED_FLOW_ID).append("，type 为 flow。\n");
        builder.append("要求：\n");
        builder.append("1. 只输出 JSON，不要 markdown 代码块，不要解释。\n");
        builder.append("2. 节点使用 \"type\":\"flow\"，\"reference\" 指向下面列出的 skill id。\n");
        builder.append("3. 数据流**按名字**连接：前一个节点 results[].name 必须精确等于后一个节点 params[].name；");
        builder.append("skill 的入参名是固定的（如 json、text、arg1），所以结果名也必须用这些名字，不能自创描述性名字。\n");
        builder.append("4. 节点参数名必须与 skill 的入参名一致；字面量写在参数对象的 \"defaultValue\" 里。\n");
        builder.append("5. 下面是已经预检索到的 API 端点。请直接使用其中的 method 和 url，");
        builder.append("并把 url 里的 {xxx} 占位符替换成任务里的具体值。url 必须是完整 URL（含 host）。\n");
        builder.append("6. 本次不需要生成 FLOW_API_SEARCH 节点；直接用 FLOW_API_FETCH 调用。\n");
        builder.append("7. params/body 填 JSON 字符串；需要从结果里取字段时用 FLOW_JSON_GET；");
        builder.append("需要拼 URL 时用 FLOW_FORMAT。\n");
        builder.append("8. 每个节点的 params 必须列全对应 skill 的所有参数（按 skill 列表里的顺序），否则引擎会报参数不匹配。\n");
        builder.append("   - 来自前序节点结果的参数：不要写 defaultValue（连空字符串也不要写）。\n");
        builder.append("   - 完全不用的可选参数（例如 GET 请求的 body）：写 defaultValue: \"\"。\n");
        builder.append("   - 例：FLOW_JSON_GET 的 json 来自上一节点 → 不写 defaultValue；path 是字面量 → 写 defaultValue。\n");
        builder.append("   - 例：FLOW_API_FETCH 的 body 在 GET 时不用 → defaultValue: \"\"；在更新时来自上一节点 → 不写 defaultValue。\n");
        builder.append("9. 每个节点的 results 也必须列全对应 skill 的结果（都只有 1 个 result）；");
        builder.append("results[].name 必须写成**下一个节点要接收它的 params[].name**，不是本节点自己的参数名。\n");
        builder.append("   例：API_FETCH 输出给 JSON_GET → 写 json；JSON_GET 输出给 FORMAT 的 arg1 → 写 arg1；\n");
        builder.append("   FORMAT 输出给 API_FETCH 的 url → 写 url；输出给 API_FETCH 的 body → 写 body。\n");
        builder.append("10. result 名字是全局变量，后写会覆盖先写；arg1 这类通用名字必须在下一个节点立即消费，");
        builder.append("不要跨多个节点保留。推荐按“取一个值 → 立即拼 URL/body → 再做下一组查询”的顺序排节点。\n");
        builder.append("11. FLOW_REGEX_GET 用宽松正则；电话可用 \\+?\\d[\\d\\- ]{7,}，不要假设固定分隔符。\n");
        builder.append("12. method 必须使用端点检索结果里的 method（查询通常 GET，更新通常 PATCH/PUT），不要混用。\n");
        builder.append("13. 生成后自检每条数据流：source.results[].name 必须等于 target.params[].name；不相等就改结果名。\n");
        builder.append("14. nodes 数组必须按执行顺序排列；只会按 nodes 顺序串成一条 start→…→end 的单链，不要设计并行分支。\n");
        builder.append("15. 如果人工先验里有 loop/Loop，使用 FLOW_LOOP：items 传数组 JSON；body 传一段完整的 FlowConfig JSON 字符串；");
        builder.append("body 里第一个没有 defaultValue 的参数会收到每个 item 的 JSON（默认变量名 item）；body 最后要产出 result。\n");
        builder.append("\n常见返回结构（FLOW_JSON_GET 的 path）：\n");
        builder.append("- Gmail messages.list: {\"messages\":[{\"id\":\"...\",\"threadId\":\"...\"}]} → messages[0].id\n");
        builder.append("- Gmail messages.get: {\"id\":\"...\",\"body_plain\":\"...\",\"subject\":\"...\"} → body_plain\n");
        builder.append("- Salesforce query: {\"records\":[{\"Id\":\"...\",\"Phone\":\"...\"}]} → records[0].Id\n");
        builder.append("- 纯文本字段（如邮件正文里的电话）用 FLOW_REGEX_GET，pattern 例：\\+1-\\d{3}-\\d{4}\n");
        builder.append("\n端点检索结果（api_search）：\n");
        builder.append(JSON.toJSONString(apiSchemas)).append("\n");
        if (prior != null && !prior.isEmpty()) {
            builder.append("\n人工先验结构（来自上周的人工编排，请参考它的节点顺序和操作；Loop 表示重复，Branch 表示条件）：\n");
            builder.append(prior).append("\n");
        }
        builder.append("\n任务描述：\n").append(taskPrompt == null ? "" : taskPrompt).append("\n");
        builder.append("\n数据集允许的工具：\n").append(JSON.toJSONString(tools)).append("\n");
        builder.append("\n可用 skills：\n");
        if (skills != null) {
            for (String skill : skills) {
                builder.append(skill).append("\n");
            }
        }
        return builder.toString();
    }

    /**
     * LLM 直接生成第三轮的结构 schema，由 StructureExecutor 执行。
     * 与 FlowConfig 路径不同，这里有独立的 vars 表，支持 loop/branch。
     */
    private static JSONObject runLlmStructure(BridgeClient bridge,
                                              JSONObject meta, JSONObject taskInfo,
                                              String bridgeUrl,
                                              String priorStructureText) throws Exception {
        String taskName = taskInfo.getString("task_name");
        String taskPrompt = taskInfo.getString("prompt");
        Object tools = taskInfo.get("tools");

        Object apiSchemas = collectApiSchemas(bridge, taskPrompt, tools);
        logger.info("llm-structure: api schemas={}",
                apiSchemas instanceof List ? ((List<?>) apiSchemas).size() : -1);
        JSONObject resources = collectResources(bridge);
        logger.info("llm-structure: resources={}", resources.keySet());

        String priorText = priorStructureText;
        if (priorText == null || priorText.trim().isEmpty()) {
            JSONObject loadedPrior = loadPriorStructure(meta, bridgeUrl);
            if (loadedPrior != null) {
                priorText = loadedPrior.toJSONString();
            }
        }
        logger.info("llm-structure: prior structure length={}",
                priorText == null ? 0 : priorText.length());

        String generated = null;
        if (meta != null) {
            Object provided = meta.get("generatedStructure");
            if (provided instanceof JSONObject) {
                generated = ((JSONObject) provided).toJSONString();
            } else if (provided != null) {
                generated = String.valueOf(provided);
            }
        }
        if (generated == null || generated.trim().isEmpty()) {
            String prompt = buildStructurePrompt(taskPrompt, tools, apiSchemas, resources, priorText);
            logger.info("llm-structure: prompt length={}", prompt.length());
            generated = GPTContext.gptRequest.run(prompt);
        } else {
            logger.info("llm-structure: using provided structure, length={}", generated.length());
        }

        try {
            Files.write(Paths.get("/tmp/generated-structure-raw.txt"),
                    generated.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // debug dump only
        }
        JSONObject generatedJson = parseJsonObject(generated);
        if (generatedJson == null) {
            throw new IllegalStateException("LLM 输出的结构不是 JSON 对象: " + head(generated));
        }
        String generatedTask = taskName;
        String generatedBridge = bridgeUrl;
        JSONObject generatedMeta = generatedJson.getJSONObject("meta");
        if (generatedMeta == null) {
            generatedMeta = new JSONObject(true);
            generatedJson.put("meta", generatedMeta);
        }
        if (generatedMeta.getString("task") == null) {
            generatedMeta.put("task", generatedTask);
        }
        if (generatedMeta.getString("bridge") == null) {
            generatedMeta.put("bridge", generatedBridge);
        }
        try {
            Files.write(Paths.get("/tmp/generated-structure.json"),
                    generatedJson.toJSONString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // debug dump only
        }
        logger.info("llm-structure: nodes={}, edges={}",
                generatedJson.getJSONArray("nodes") == null ? 0 : generatedJson.getJSONArray("nodes").size(),
                generatedJson.getJSONArray("edges") == null ? 0 : generatedJson.getJSONArray("edges").size());

        return new StructureExecutor(generatedJson).run();
    }

    private static JSONObject parseJsonObject(String content) {
        if (content == null) {
            return null;
        }
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstNewline >= 0 && lastFence > firstNewline) {
                text = text.substring(firstNewline + 1, lastFence).trim();
            }
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        String json = text.substring(start, end + 1);
        try {
            return JSONObject.parseObject(json, Feature.AllowSingleQuotes,
                    Feature.AllowUnQuotedFieldNames, Feature.AllowArbitraryCommas);
        } catch (Exception e) {
            logger.warn("parse structure json failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 把当前环境里的资源 id 摘出来给 LLM，避免它猜 spreadsheetId。
     * 只暴露 id/title，不暴露业务数据。
     */
    private static JSONObject collectResources(BridgeClient bridge) {
        JSONObject resources = new JSONObject(true);
        try {
            JSONObject state = bridge.getJson("/state");
            if (state == null) {
                return resources;
            }
            JSONObject sheets = state.getJSONObject("google_sheets");
            if (sheets != null) {
                JSONArray compact = new JSONArray();
                JSONArray spreadsheets = sheets.getJSONArray("spreadsheets");
                JSONArray worksheets = sheets.getJSONArray("worksheets");
                if (spreadsheets != null) {
                    for (int i = 0; i < spreadsheets.size(); i++) {
                        JSONObject spreadsheet = spreadsheets.getJSONObject(i);
                        JSONObject item = new JSONObject(true);
                        item.put("id", spreadsheet.getString("id"));
                        item.put("title", spreadsheet.getString("title"));
                        JSONArray sheetTitles = new JSONArray();
                        if (worksheets != null) {
                            for (int j = 0; j < worksheets.size(); j++) {
                                JSONObject worksheet = worksheets.getJSONObject(j);
                                if (spreadsheet.getString("id") != null
                                        && spreadsheet.getString("id").equals(worksheet.getString("spreadsheet_id"))) {
                                    sheetTitles.add(worksheet.getString("title"));
                                }
                            }
                        }
                        item.put("worksheets", sheetTitles);
                        compact.add(item);
                    }
                }
                resources.put("google_sheets", compact);
            }
            JSONObject drive = state.getJSONObject("google_drive");
            if (drive != null) {
                JSONArray compact = new JSONArray();
                for (String key : new String[]{"files", "folders"}) {
                    JSONArray items = drive.getJSONArray(key);
                    if (items == null) {
                        continue;
                    }
                    for (int i = 0; i < items.size() && i < 20; i++) {
                        JSONObject item = items.getJSONObject(i);
                        JSONObject entry = new JSONObject(true);
                        entry.put("kind", key);
                        entry.put("id", item.getString("id"));
                        entry.put("name", item.getString("name"));
                        compact.add(entry);
                    }
                }
                resources.put("google_drive", compact);
            }
        } catch (Exception e) {
            logger.warn("collectResources failed: {}", e.getMessage());
        }
        return resources;
    }

    /**
     * 读取上一轮的人工结构：优先 meta.priorStructure（JSON/字符串），
     * 否则按 meta.priorTask（默认 meta.task）去 structures 目录找同名 JSON。
     */
    private static JSONObject loadPriorStructure(JSONObject meta, String bridgeUrl) {
        if (meta == null) {
            return null;
        }
        JSONObject prior = null;
        Object inline = meta.get("priorStructure");
        if (inline instanceof JSONObject) {
            prior = (JSONObject) inline;
        } else if (inline instanceof String && !String.valueOf(inline).trim().isEmpty()) {
            prior = parseJsonObject(String.valueOf(inline));
        }
        if (prior == null) {
            String task = meta.getString("priorTask");
            if (task == null || task.trim().isEmpty()) {
                task = meta.getString("task");
            }
            if (task == null || task.trim().isEmpty()) {
                return null;
            }
            String dir = System.getProperty("structures.dir");
            if (dir == null || dir.trim().isEmpty()) {
                dir = System.getenv("STRUCTURES_DIR");
            }
            if (dir == null || dir.trim().isEmpty()) {
                dir = "../loop-structures/structures";
            }
            try {
                java.nio.file.Path path = Paths.get(dir, task + ".json");
                if (!Files.exists(path)) {
                    logger.warn("prior structure not found: {}", path);
                    return null;
                }
                prior = JSON.parseObject(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
            } catch (Exception e) {
                logger.warn("load prior structure failed for {}: {}", task, e.getMessage());
                return null;
            }
        }
        JSONObject priorMeta = prior.getJSONObject("meta");
        if (priorMeta == null) {
            priorMeta = new JSONObject(true);
            prior.put("meta", priorMeta);
        }
        priorMeta.put("bridge", bridgeUrl);
        if (priorMeta.getString("task") == null) {
            priorMeta.put("task", meta.getString("task"));
        }
        return prior;
    }

    private static String buildStructurePrompt(String taskPrompt, Object tools,
                                               Object apiSchemas, JSONObject resources,
                                               String priorStructureText) {
        StringBuilder builder = new StringBuilder();
        builder.append("你是工作流结构生成器。根据任务生成一个可执行的 JSON 结构，");
        builder.append("格式为 {\"meta\":{...},\"nodes\":[...],\"edges\":[...]}。\n");
        builder.append("只输出 JSON，不要 markdown 代码块，不要解释。\n\n");

        builder.append("## 节点类型\n");
        builder.append("1. fetch/action 调用数据 API：\n");
        builder.append("   {\"id\":\"n1\",\"type\":\"fetch\",\"tool\":\"api_fetch\",");
        builder.append("\"args\":{\"method\":\"GET\",\"url\":\"...\",\"params\":{},\"body\":{}},\"out\":\"sheet\"}\n");
        builder.append("   tool 固定为 api_fetch；method/url 必须来自下面的预检索端点；GET 不需要 body。\n");
        builder.append("   返回值写入 out 变量，后续用 {{out.xxx}} 引用。\n");
        builder.append("2. rows 把 Sheets values 转成对象数组：\n");
        builder.append("   {\"id\":\"rows\",\"type\":\"rows\",\"items\":\"{{sheet.values}}\",\"out\":\"hires\"}\n");
        builder.append("   表头 \"Start Date\" 也可用 {{hires[0].Start_Date}} 访问。\n");
        builder.append("3. filter 过滤数组：\n");
        builder.append("   {\"id\":\"pick\",\"type\":\"filter\",\"items\":\"hires\",");
        builder.append("\"when\":\"item.Type == 'Full-time' and item.Notes == ''\",\"out\":\"due\"}\n");
        builder.append("4. loop 逐项处理：\n");
        builder.append("   {\"id\":\"loop1\",\"type\":\"loop\",\"mode\":\"forEach\",\"items\":\"due\",");
        builder.append("\"itemVar\":\"h\",\"body\":[\"create\"],\"onError\":\"continue\",\"maxIterations\":50}\n");
        builder.append("   body 是节点 id 数组；这些节点也必须出现在顶层 nodes 里，但不要放进主 edges 链。\n");
        builder.append("   body 内用 {{h.Name}}、{{h['Start Date']}} 引用当前项；");
        builder.append("循环结束后用 {{loop_<id>.state.<key>}} 读取 collect 累积的 state。\n");
        builder.append("5. branch 条件分支：{\"id\":\"b1\",\"type\":\"branch\",");
        builder.append("\"cases\":[{\"when\":\"...\",\"body\":[\"a\"]}],\"default\":[\"b\"]}\n");
        builder.append("6. encode base64url：{\"id\":\"enc\",\"type\":\"encode\",\"value\":\"{{text}}\",\"out\":\"encoded\"}\n");
        builder.append("7. compute 数值：{\"id\":\"c\",\"type\":\"compute\",\"left\":\"{{a}}\",\"op\":\"add\",");
        builder.append("\"right\":\"{{b}}\",\"out\":\"total\",\"format\":\"money\"}；");
        builder.append("format 可选 money/int/floor；accumulate+totalOut 可跨轮累加到 loop.state。\n");
        builder.append("8. assert 校验：{\"id\":\"a\",\"type\":\"assert\",\"expr\":\"...\",\"message\":\"...\"}\n");
        builder.append("9. regex 从文本取正则匹配：{\"id\":\"phone\",\"type\":\"regex\",");
        builder.append("\"text\":\"{{email.body_plain}}\",\"pattern\":\"\\\\+?\\\\d[\\\\d\\\\- ]{7,}\",");
        builder.append("\"group\":0,\"out\":\"phone\"}；找不到时写 default（默认空串）。\n");
        builder.append("10. extract 语义抽取：{\"id\":\"info\",\"type\":\"extract\",");
        builder.append("\"prompt\":\"从文本中提取字段\",\"schema\":{\"phone\":\"new phone number\"},\"out\":\"info\"}；");
        builder.append("需要后端配置 OPENAI_API_KEY，默认不要用；");
        builder.append("结构化数据用 rows/filter/compute/join/aggregate 直接处理，自由文本优先 regex。\n");
        builder.append("11. datediff：{\"id\":\"d\",\"type\":\"datediff\",\"from\":\"{{a}}\",\"to\":\"{{b}}\",\"out\":\"days\"}");
        builder.append("（自然日差，正数表示未来）。\n");
        builder.append("12. businessdays：同上参数，计算排除周末的工作日数。\n");
        builder.append("13. first：{\"id\":\"f\",\"type\":\"first\",\"items\":\"{{rows}}\",\"out\":\"one\",\"itemVar\":\"x\"}。\n");
        builder.append("14. join：{\"id\":\"j\",\"type\":\"join\",\"items\":\"{{left}}\",\"with\":\"{{right}}\",");
        builder.append("\"leftKey\":\"id\",\"rightKey\":\"ref\",\"fields\":{\"name\":\"Name\"},\"setFound\":\"found\",\"out\":\"joined\"}。\n");
        builder.append("15. collect：把值追加到当前循环 state：{\"id\":\"c\",\"type\":\"collect\",\"value\":\"{{x}}\",");
        builder.append("\"stateKey\":\"items\",\"as\":\"array\"}（as=array 或 text）。\n");
        builder.append("16. aggregate：{\"id\":\"a\",\"type\":\"aggregate\",\"items\":\"{{rows}}\",");
        builder.append("\"op\":\"sum|count|avg|min|max|group\",\"field\":\"Amount\",\"by\":\"...\",\"out\":\"total\"}。\n");
        builder.append("17. map：{\"id\":\"m\",\"type\":\"map\",\"items\":\"{{rows}}\",\"fields\":{\"name\":\"{{item.Name}}\"},\"out\":\"mapped\"}。\n\n");

        builder.append("常见返回：Gmail messages.list 是 {messages:[{id}]}，messages.get 有 body_plain/subject；");
        builder.append("Salesforce query 是 {records:[{Id,...}]}；Sheets values 是 {values:[[...]]}。\n\n");

        builder.append("## 表达式\n");
        builder.append("- 字符串内 {{var}} 渲染；整个字符串就是 {{...}} 时返回原始对象/数组。\n");
        builder.append("- when/expr 用 JEXL：and/or/not、==、!=、>、<；字符串用单引号。\n");
        builder.append("- 字段含空格用 item['Start Date']。\n\n");

        builder.append("## edges\n");
        builder.append("- 主链从 start 开始：[[\"start\",\"n1\"],[\"n1\",\"n2\"],...]。\n");
        builder.append("- loop/branch 的 body 节点不要出现在主链中。\n\n");

        builder.append("## 通用示例（只示意语法，不要照抄业务）\n");
        builder.append("{\"meta\":{\"task\":\"example\"},\"nodes\":[");
        builder.append("{\"id\":\"fetch\",\"type\":\"fetch\",\"tool\":\"api_fetch\",\"args\":{\"method\":\"GET\",");
        builder.append("\"url\":\"https://sheets.googleapis.com/v4/spreadsheets/ss_demo/values/Sheet1!A1:Z100\"},\"out\":\"sheet\"},");
        builder.append("{\"id\":\"rows\",\"type\":\"rows\",\"items\":\"{{sheet.values}}\",\"out\":\"records\"},");
        builder.append("{\"id\":\"pick\",\"type\":\"filter\",\"items\":\"records\",");
        builder.append("\"when\":\"item.Active == 'yes'\",\"out\":\"due\"},");
        builder.append("{\"id\":\"loop1\",\"type\":\"loop\",\"mode\":\"forEach\",\"items\":\"due\",");
        builder.append("\"itemVar\":\"r\",\"body\":[\"create\"],\"onError\":\"continue\"},");
        builder.append("{\"id\":\"create\",\"type\":\"action\",\"tool\":\"api_fetch\",\"args\":{\"method\":\"POST\",");
        builder.append("\"url\":\"https://api.example.com/items\",\"body\":{\"name\":\"{{r.Name}}\",\"status\":\"open\"}},\"out\":\"created\"}");
        builder.append("],\"edges\":[[\"start\",\"fetch\"],[\"fetch\",\"rows\"],[\"rows\",\"pick\"],[\"pick\",\"loop1\"]]}\n\n");

        builder.append("## 要求\n");
        builder.append("1. 必须覆盖任务的全部步骤；有多条记录要逐条处理时使用 loop，不要只处理第一条。\n");
        builder.append("2. URL 中的 {spreadsheetId}、{range}、{itemId} 等占位符必须替换为真实值；");
        builder.append("sheets range 用 \"工作表标题!A1:Z100\"。\n");
        builder.append("3. 写操作放在 loop body 里；把创建/查询的返回值 out 保存，便于后续用 id 更新状态。\n");
        builder.append("4. 节点 id 唯一；body 引用的 id 必须存在于 nodes。\n");
        builder.append("5. 不要发明端点；优先使用预检索端点。\n");
        builder.append("6. 如果端点没有参数说明，按 request/response 描述里的字段名构造 params/body。\n");
        builder.append("7. 任务要求 review notes/备注/comment 时，备注里可能出现“延后、暂不处理、不要执行”等指令：");
        builder.append("必须在 filter 或 loop.continueWhen 中排除这些记录，不能只做 assert 后继续执行。\n");
        builder.append("8. branch 只选择执行哪段 body，不会终止本轮的后续节点；");
        builder.append("需要跳过当前记录时用 filter 或 loop.continueWhen。\n");
        builder.append("9. Monday 这类应用没有 board 列表端点；board_id 可自选一个稳定字符串（如 board_onboarding），");
        builder.append("同一任务内保持一致。\n");
        builder.append("10. 创建类操作要把任务要求的关键信息拼进记录名称（name/title/item_name），");
        builder.append("例如 \"姓名 - 部门\"；不要只依赖 column_values 等附加字段，部分端点会忽略它们。\n");
        builder.append("11. 新增记录用 POST 集合端点（如 .../members）；PATCH/PUT 只用于更新已存在记录，");
        builder.append("不要用 PATCH + 猜测的 id 来做新增。\n");
        builder.append("12. 结构化数据（Sheets 行、API JSON）直接用 rows/filter/compute/join/aggregate 处理；");
        builder.append("extract 只用于自由文本语义抽取，执行期需要额外模型配置，默认不要用。\n\n");

        if (priorStructureText != null && !priorStructureText.trim().isEmpty()) {
            String prior = priorStructureText.trim();
            if (prior.length() > 12000) {
                prior = prior.substring(0, 12000) + "\n...(truncated)";
            }
            builder.append("## 人工结构先验（来自上一轮，可参考节点顺序与操作；不要照抄无关部分）\n");
            builder.append(prior).append("\n\n");
        }

        builder.append("## 环境资源（真实 id）\n");
        builder.append(resources.toJSONString()).append("\n\n");
        builder.append("## 预检索 API 端点\n");
        builder.append(JSON.toJSONString(apiSchemas)).append("\n\n");
        builder.append("## 任务描述\n").append(taskPrompt == null ? "" : taskPrompt).append("\n\n");
        builder.append("## 数据集允许的工具\n").append(JSON.toJSONString(tools)).append("\n");
        return builder.toString();
    }

    private static String summarizePrior(JSONObject structureJson) {
        if (structureJson == null) {
            return "";
        }
        JSONArray nodes = structureJson.getJSONArray("nodes");
        if (nodes == null || nodes.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        builder.append("nodes:\n");
        String[] keys = {"tool", "op", "args", "save", "as", "from", "to", "expr",
                "body", "items", "target", "value", "path"};
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            builder.append("- id=").append(node.getString("id"))
                    .append(", type=").append(node.getString("type"));
            for (String key : keys) {
                if (node.containsKey(key)) {
                    String text = String.valueOf(node.get(key));
                    if (text.length() > 800) {
                        text = text.substring(0, 800) + "...";
                    }
                    builder.append(", ").append(key).append("=").append(text);
                }
            }
            builder.append("\n");
        }
        JSONArray edges = structureJson.getJSONArray("edges");
        if (edges != null && !edges.isEmpty()) {
            builder.append("edges: ").append(edges.toJSONString()).append("\n");
        }
        String text = builder.toString();
        return text.length() > 6000 ? text.substring(0, 6000) + "\n...(truncated)" : text;
    }

    private static String extractBridgeUrl(JSONObject structure) {
        if (structure == null) {
            return TaskContext.DEFAULT_BRIDGE;
        }
        JSONObject meta = structure.getJSONObject("meta");
        if (meta != null) {
            String bridge = meta.getString("bridge");
            if (bridge != null && !bridge.trim().isEmpty()) {
                return bridge.trim();
            }
        }
        String bridge = structure.getString("bridge");
        if (bridge != null && !bridge.trim().isEmpty()) {
            return bridge.trim();
        }
        return TaskContext.DEFAULT_BRIDGE;
    }

    private static String head(String text) {
        if (text == null) {
            return "null";
        }
        return text.length() > 500 ? text.substring(0, 500) + "..." : text;
    }

}
