package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;
import com.alibaba.fastjson.JSON;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.BridgeClient;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.TaskContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 调用 AutomationBench 的 REST 风格 API。
 *
 * @cn.edu.whu/FLOW_API_FETCH
 */
@FlowComponent
public class FlowCodeApiFetch {

    private static final Logger logger = LoggerFactory.getLogger(FlowCodeApiFetch.class);

    @Flow("FLOW_CODE_API_FETCH")
    public void flowCodeRun(String method, String url, String params, String body) throws Exception {
        logger.info("API_FETCH method={}, url={}, params={}, body={}", method, url, params, body);
        if (url == null || url.trim().isEmpty()) {
            throw new IllegalArgumentException("api_fetch url is empty");
        }

        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("method", method == null || method.trim().isEmpty() ? "GET" : method.trim());
        arguments.put("url", url.trim());
        Object parsedParams = parseJsonOrNull(params);
        if (parsedParams != null) {
            arguments.put("params", parsedParams);
        }
        Object parsedBody = parseJsonOrNull(body);
        if (parsedBody != null) {
            arguments.put("body", parsedBody);
        }

        Object result = new BridgeClient(TaskContext.getBridgeUrl()).call("api_fetch", arguments);
        String text = BridgeClient.stringify(result);
        logger.info("API_FETCH resultLength={}, head={}",
                text == null ? -1 : text.length(),
                text == null ? "null" : (text.length() > 300 ? text.substring(0, 300) + "..." : text));
        FlowEngine.instance().register("result", text);
    }

    private static Object parseJsonOrNull(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return JSON.parse(text);
        } catch (Exception e) {
            return text;
        }
    }
}
