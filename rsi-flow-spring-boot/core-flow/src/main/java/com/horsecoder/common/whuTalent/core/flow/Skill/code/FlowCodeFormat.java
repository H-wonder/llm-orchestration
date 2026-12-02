package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;

/**
 * 用 {0}/{1}/{2} 占位符拼字符串，常用于拼 URL。
 *
 * @cn.edu.whu/FLOW_FORMAT
 */
@FlowComponent
public class FlowCodeFormat {

    @Flow("FLOW_CODE_FORMAT")
    public void flowCodeRun(String template, String arg1, String arg2, String arg3) {
        String result = template == null ? "" : template;
        result = result.replace("{0}", arg1 == null ? "" : arg1);
        result = result.replace("{1}", arg2 == null ? "" : arg2);
        result = result.replace("{2}", arg3 == null ? "" : arg3);
        FlowEngine.instance().register("result", result);
    }
}
