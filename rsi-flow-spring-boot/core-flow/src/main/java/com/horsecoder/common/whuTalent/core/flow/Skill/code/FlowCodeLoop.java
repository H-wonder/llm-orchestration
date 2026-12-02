package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.config.constants.FlowConstants;
import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.context.initializer.InitializerEnums;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.core.stereotype.execute.holder.FlowHolder;
import cc.eamon.open.flow.spring.FlowComponent;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.FlowLiterals;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 循环执行一段 FlowConfig body。
 *
 * 入参：
 * - items：JSON 数组字符串；
 * - body：一段完整的 FlowConfig JSON 字符串；
 * - itemName：每个 item 注册到默认 scope 的变量名（默认 item）。
 *
 * body 里第一个没有 defaultValue 的参数名会额外收到 item 的 JSON；
 * 这样 body 的第一节点（例如 FLOW_JSON_GET 的 json）可以直接消费每个 item。
 *
 * @cn.edu.whu/FLOW_LOOP
 */
@FlowComponent
public class FlowCodeLoop {

    private static final Logger logger = LoggerFactory.getLogger(FlowCodeLoop.class);

    @Flow("FLOW_CODE_LOOP")
    public void flowCodeRun(String items, String body, String itemName) throws Exception {
        JSONArray array = JSON.parseArray(items == null || items.trim().isEmpty() ? "[]" : items);
        JSONObject bodyFlow = JSONObject.parseObject(body);
        if (bodyFlow == null) {
            throw new IllegalArgumentException("FLOW_LOOP body is not a JSON object");
        }

        String baseId = bodyFlow.getString("id");
        if (baseId == null || baseId.trim().isEmpty()) {
            baseId = "__loop_body";
        }
        String bodyId = baseId + "__loop_" + System.nanoTime();
        bodyFlow.put("id", bodyId);
        List<String[]> literals = new ArrayList<>();
        String preparedBody = FlowLiterals.prepare(bodyFlow.toJSONString(), literals);
        FlowEngine.instance().addFlow(preparedBody);
        for (String[] literal : literals) {
            FlowEngine.instance().register(literal[0], literal[1], literal[2]);
        }
        FlowHolder holder = InitializerEnums.getFlowHolder(bodyId);
        if (holder == null) {
            throw new IllegalStateException("FLOW_LOOP body not registered: " + bodyId);
        }

        String varName = itemName == null || itemName.trim().isEmpty() ? "item" : itemName.trim();
        String inputName = firstDataflowParamName(bodyFlow);
        logger.info("FLOW_LOOP items={}, bodyId={}, inputName={}, varName={}, literals={}",
                array.size(), bodyId, inputName, varName, literals.size());

        JSONArray results = new JSONArray();
        for (int i = 0; i < array.size(); i++) {
            Object item = array.get(i);
            String itemJson = JSON.toJSONString(item);
            FlowEngine.instance().register(FlowConstants.SCOPE_DEFAULT, inputName, itemJson);
            FlowEngine.instance().register(FlowConstants.SCOPE_DEFAULT, varName, itemJson);
            FlowEngine.instance().register(FlowConstants.SCOPE_DEFAULT, varName + "_index", i);
            // body 的节点参数 scope 是 bodyId，需要同步覆盖，否则第二次迭代会读到上一次的 item。
            FlowEngine.instance().register(bodyId, inputName, itemJson);
            FlowEngine.instance().register(bodyId, varName, itemJson);
            FlowEngine.instance().register(bodyId, varName + "_index", i);
            holder.execute();
            Object itemResult = FlowEngine.instance().retrieve(bodyId, "result");
            results.add(itemResult);
        }

        FlowEngine.instance().register(FlowConstants.SCOPE_DEFAULT, "result", results.toJSONString());
        logger.info("FLOW_LOOP done, results={}", results.size());
    }

    private static String firstDataflowParamName(JSONObject bodyFlow) {
        JSONArray nodes = bodyFlow.getJSONArray("nodes");
        if (nodes != null) {
            for (int i = 0; i < nodes.size(); i++) {
                JSONObject node = nodes.getJSONObject(i);
                JSONArray params = node.getJSONArray("params");
                if (params == null) {
                    continue;
                }
                for (int j = 0; j < params.size(); j++) {
                    JSONObject param = params.getJSONObject(j);
                    if (param.get("defaultValue") == null) {
                        String name = param.getString("name");
                        if (name != null && !name.trim().isEmpty()) {
                            return name;
                        }
                    }
                }
            }
        }
        return "item";
    }
}
