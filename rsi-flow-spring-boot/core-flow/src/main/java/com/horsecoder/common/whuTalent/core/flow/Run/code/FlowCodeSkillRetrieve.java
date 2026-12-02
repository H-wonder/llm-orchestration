package com.horsecoder.common.whuTalent.core.flow.Run.code;

import cc.eamon.open.flow.config.flow.FlowConfig;
import cc.eamon.open.flow.config.flow.node.FlowParamConfig;
import cc.eamon.open.flow.config.flow.node.FlowResultConfig;
import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@FlowComponent
public class FlowCodeSkillRetrieve {

    @Flow("FLOW_CODE_RETRIEVE")
    public void flowCodeRetrieve(
            String structure
    ) {
        // 初始化流程出参
        List<String> skills = new ArrayList<>();

        // 查询目前FlowEngine里有哪些流程
        Map<String, FlowConfig> flowConfigs = FlowEngine.instance().getFlows();

        for (FlowConfig value : flowConfigs.values()) {
            // 排除掉一些Flow
            if (value.getId().equals("@com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RUN")) continue;
            if (value.getId().equals("@com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RETRIEVE")) continue;
            if (value.getId().equals("@cn.edu.whu.ymxiong/FLOW_EXAMPLE_API_TASK")) continue;

            StringBuilder flowItem = new StringBuilder();
            flowItem.append(value.getId()).append(" 说明：").append(value.getDescription()).append(" ");
            flowItem.append("入参").append(value.getParams().size()).append("个：");
            for (FlowParamConfig param : value.getParams()) {
                flowItem.append(param.getName()).append(":").append(param.getType());
                if (Boolean.FALSE.equals(param.getNotnull())) {
                    flowItem.append("(可选)");
                }
                flowItem.append(" ");
            }
            flowItem.append("出参").append(value.getResults().size()).append("个：");
            for (FlowResultConfig param : value.getResults()) {
                flowItem.append(param.getName()).append(":").append(param.getType()).append(" ");
            }
//            flowItem.append("\n");
            skills.add(flowItem.toString());
        }

        // 结束流程
        FlowEngine.instance().register("skills", skills);

    }

}
