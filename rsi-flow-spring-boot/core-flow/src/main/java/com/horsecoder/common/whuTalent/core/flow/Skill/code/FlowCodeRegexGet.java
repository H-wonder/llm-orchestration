package com.horsecoder.common.whuTalent.core.flow.Skill.code;

import cc.eamon.open.flow.core.FlowEngine;
import cc.eamon.open.flow.core.stereotype.Flow;
import cc.eamon.open.flow.spring.FlowComponent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从纯文本里按 Java 正则取第一处匹配。
 *
 * @cn.edu.whu/FLOW_REGEX_GET
 */
@FlowComponent
public class FlowCodeRegexGet {

    @Flow("FLOW_CODE_REGEX_GET")
    public void flowCodeRun(String text, String pattern, String group) {
        String result = null;
        if (text != null && pattern != null && !pattern.isEmpty()) {
            Matcher matcher = Pattern.compile(pattern).matcher(text);
            if (matcher.find()) {
                int index = 0;
                if (group != null && !group.trim().isEmpty()) {
                    index = Integer.parseInt(group.trim());
                }
                if (index <= matcher.groupCount()) {
                    result = matcher.group(index);
                }
            }
        }
        FlowEngine.instance().register("result", result);
    }
}
