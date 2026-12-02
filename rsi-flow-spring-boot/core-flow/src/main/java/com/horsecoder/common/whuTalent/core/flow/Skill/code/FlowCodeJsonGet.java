package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONPath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 从 JSON 文本里按 JSONPath 取一个值。
 *
 * @cn.edu.whu/FLOW_JSON_GET
 */
@FlowComponent
public class FlowCodeJsonGet {

    private static final Logger logger = LoggerFactory.getLogger(FlowCodeJsonGet.class);

    @Flow("FLOW_CODE_JSON_GET")
    public void flowCodeRun(String json, String path) {
        logger.info("JSON_GET start path={}, jsonLength={}, jsonHead={}",
                path, json == null ? -1 : json.length(), head(json));
        Object value = null;
        if (json != null && path != null && !path.trim().isEmpty()) {
            try {
                value = JSONPath.eval(json, path.trim());
            } catch (Exception e) {
                logger.warn("JSON_GET failed path={}, jsonHead={}", path, head(json), e);
                throw new IllegalArgumentException("invalid json path: " + path, e);
            }
        }
        String result;
        if (value == null) {
            result = null;
        } else if (value instanceof String) {
            result = (String) value;
        } else {
            result = JSON.toJSONString(value);
        }
        logger.info("JSON_GET path={}, jsonLength={}, jsonHead={}, result={}",
                path, json == null ? -1 : json.length(), head(json), result);
        FlowEngine.instance().register("result", result);
    }

    private static String head(String text) {
        if (text == null) {
            return "null";
        }
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }
}
