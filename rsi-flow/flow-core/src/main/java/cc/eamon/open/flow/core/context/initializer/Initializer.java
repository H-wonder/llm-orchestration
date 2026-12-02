package cc.eamon.open.flow.core.context.initializer;

import cc.eamon.open.flow.config.flow.FlowConfig;
import cc.eamon.open.flow.config.flow.FlowNodeConfig;
import cc.eamon.open.flow.core.context.pipeline.BasePipeline;
import cc.eamon.open.flow.core.stereotype.definition.FlowCode;
import cc.eamon.open.flow.core.stereotype.execute.holder.FlowHolder;

import java.util.Map;

public interface Initializer {

    void init() throws Exception;

    FlowHolder getFlowHolder(String flowId);

    Map<String, FlowCode> getFlowCodes();

    Map<String, FlowConfig> getFlows();

    FlowConfig getFlowConfigsByFlowNodeConfig(FlowNodeConfig config);

    void recordFlowNodeConfigToFlowConfig(Map<FlowNodeConfig, FlowConfig> flowNodeConfigFlowConfigMap);

    FlowCode getFlowCode(String flowCodeId);

    void addPipeline(BasePipeline... basePipeline);

    void addFlowConfig(String flowJsonObject);

}
