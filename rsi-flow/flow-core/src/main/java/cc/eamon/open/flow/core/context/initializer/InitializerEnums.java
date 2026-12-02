package cc.eamon.open.flow.core.context.initializer;

import cc.eamon.open.flow.config.flow.FlowConfig;
import cc.eamon.open.flow.config.flow.FlowNodeConfig;
import cc.eamon.open.flow.core.stereotype.definition.FlowCode;
import cc.eamon.open.flow.core.stereotype.execute.holder.FlowHolder;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Author: eamon
 * Email: eamon@eamon.cc
 * Time: 2022-07-04 16:17:50
 */
public enum InitializerEnums {

    DEFAULT("DEFAULT", new DefaultInitializer()),

    MANUAL("MANUAL", new ManualInitializer())
    ;

    private String id;

    private Initializer initializer;

    InitializerEnums(String id, Initializer initializer) {
        this.id = id;
        this.initializer = initializer;
    }


    public String getId() {
        return id;
    }

    public Initializer getInitializer() {
        return initializer;
    }

    public static void init() throws Exception {
        for (InitializerEnums value : values()) {
            value.getInitializer().init();
        }
    }

    public static FlowHolder getFlowHolder(String flowId) {
        for (InitializerEnums value : values()) {
            FlowHolder holder = value.getInitializer().getFlowHolder(flowId);
            if (holder != null) return holder;
        }
        return null;
    }

    public static FlowCode getFlowCode(String flowCodeId){
        for (InitializerEnums value : values()) {
            FlowCode code = value.getInitializer().getFlowCode(flowCodeId);
            if (code != null) return code;
        }
        return null;
//        return InitializerEnums.DEFAULT.getInitializer().getFlowCodes().get(this.flowNodeConfig.getReference());
    }


    public static Map<String, FlowConfig> getFlows() {
        Map<String, FlowConfig> configs = new LinkedHashMap<>();
        for (InitializerEnums value : values()) {
            Map<String, FlowConfig> codes = value.getInitializer().getFlows();
            configs.putAll(codes);
        }
        return configs;
    }

    public static FlowConfig getFlowConfigsByFlowNodeConfig(FlowNodeConfig flowNodeConfig) {
        for (InitializerEnums value : values()) {
            FlowConfig code = value.getInitializer().getFlowConfigsByFlowNodeConfig(flowNodeConfig);
            if (code != null) return code;
        }
        return null;
    }

}
