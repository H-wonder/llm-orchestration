package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.BridgeClient;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.TaskContext;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 在 AutomationBench 的 API schema 库里检索端点。
 *
 * @cn.edu.whu/FLOW_API_SEARCH
 */
@FlowComponent
public class FlowCodeApiSearch {

    @Flow("FLOW_CODE_API_SEARCH")
    public void flowCodeRun(String query, String topK) throws Exception {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("query", query == null ? "" : query);
        if (topK != null && !topK.trim().isEmpty()) {
            arguments.put("top_k", Integer.parseInt(topK.trim()));
        }

        Object result = new BridgeClient(TaskContext.getBridgeUrl()).call("api_search", arguments);
        FlowEngine.instance().register("result", BridgeClient.stringify(result));
    }
}
