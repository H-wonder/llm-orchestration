package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.BridgeClient;
import com.horsecoder.common.whuTalent.core.flow.Run.structure.TaskContext;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对文本做 base64 编码（Gmail raw 等场景需要）。
 *
 * @cn.edu.whu/FLOW_BASE64_ENCODE
 */
@FlowComponent
public class FlowCodeBase64Encode {

    @Flow("FLOW_CODE_BASE64_ENCODE")
    public void flowCodeRun(String text) throws Exception {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("text", text == null ? "" : text);

        Object result = new BridgeClient(TaskContext.getBridgeUrl()).call("base64_encode", arguments);
        FlowEngine.instance().register("result", BridgeClient.stringify(result));
    }
}
