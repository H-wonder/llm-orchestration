package com.horsecoder.common.whuTalent.core.flow.Run.structure;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.List;

/**
 * FlowConfig 预处理：
 * 1. 把节点参数里的字面量移到节点独有 scope，避免同名参数（method/body 等）互相覆盖；
 * 2. 按 nodes 数组顺序重建单链路由。
 *
 * literals 里收集 [scope, name, value]，调用方在 addFlow 之后、执行之前注册。
 */
public final class FlowLiterals {

    private FlowLiterals() {
    }

    public static String prepare(String flowJson, List<String[]> literals) {
        JSONObject flow = JSONObject.parseObject(flowJson);
        if (flow == null) {
            return flowJson;
        }
        JSONArray nodes = flow.getJSONArray("nodes");
        if (nodes == null) {
            return flowJson;
        }
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            String nodeId = node.getString("id");
            JSONArray params = node.getJSONArray("params");
            if (params == null) {
                continue;
            }
            for (int j = 0; j < params.size(); j++) {
                JSONObject param = params.getJSONObject(j);
                Object defaultValue = param.get("defaultValue");
                if (defaultValue == null) {
                    continue;
                }
                String name = param.getString("name");
                String scope = "__lit_" + nodeId + "_" + name;
                param.put("scope", scope);
                literals.add(new String[]{scope, name, String.valueOf(defaultValue)});
            }
        }

        JSONArray normalizedRoutes = new JSONArray();
        if (nodes.size() > 0) {
            normalizedRoutes.add(route("start", nodes.getJSONObject(0).getString("id")));
            for (int i = 0; i < nodes.size() - 1; i++) {
                normalizedRoutes.add(route(
                        nodes.getJSONObject(i).getString("id"),
                        nodes.getJSONObject(i + 1).getString("id")));
            }
            normalizedRoutes.add(route(nodes.getJSONObject(nodes.size() - 1).getString("id"), "end"));
        }
        flow.put("routes", normalizedRoutes);
        return flow.toJSONString();
    }

    private static JSONObject route(String source, String target) {
        JSONObject route = new JSONObject(true);
        route.put("source", source);
        route.put("target", target);
        route.put("condition", "true");
        return route;
    }
}
