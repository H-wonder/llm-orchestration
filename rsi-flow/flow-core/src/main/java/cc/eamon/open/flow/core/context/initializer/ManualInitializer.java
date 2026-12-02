package cc.eamon.open.flow.core.context.initializer;

import cc.eamon.open.flow.config.flow.FlowConfig;
import cc.eamon.open.flow.config.flow.FlowNodeConfig;
import cc.eamon.open.flow.core.context.pipeline.BasePipeline;
import cc.eamon.open.flow.core.error.FlowCodeNotFoundException;
import cc.eamon.open.flow.core.error.FlowNodeRuntimeException;
import cc.eamon.open.flow.core.error.FlowTypeNotSupportException;
import cc.eamon.open.flow.core.stereotype.definition.FlowCode;
import cc.eamon.open.flow.core.stereotype.execute.holder.FlowHolder;
import com.alibaba.fastjson.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ManualInitializer implements Initializer {

    private static Logger logger = LoggerFactory.getLogger(ManualInitializer.class);


    /**
     * 流程Map
     * 键为流程id
     * 值为该流程的Holder,其中包含了流程的配置信息以及流程所需要的流程代码配置
     */
    private Map<String, FlowHolder> flowHolders = new ConcurrentHashMap<>();

    /**
     * 流程配置键值
     */
    private Map<String, FlowConfig> flowConfigs = new ConcurrentHashMap<>();

    /**
     * 流程Node配置对应流程配置映射
     */
    private Map<FlowNodeConfig, FlowConfig> flowNodeConfigFlowConfigs = new ConcurrentHashMap<>();

    /**
     * 流程代码键值Map
     * 键为流程代码的名称
     * 值为对应的流程代码
     */
    private Map<String, FlowCode> flowCodes = new ConcurrentHashMap<>();


    @Override
    public void init() throws Exception {

    }

    @Override
    public FlowHolder getFlowHolder(String flowHolderId) {
        return flowHolders.get(flowHolderId);
    }

    @Override
    public FlowCode getFlowCode(String flowCodeId) {
        return flowCodes.get(flowCodeId);
    }

    @Override
    public Map<String, FlowCode> getFlowCodes() {
        return null;
    }

    @Override
    public Map<String, FlowConfig> getFlows() {
        return flowConfigs;
    }

    @Override
    public FlowConfig getFlowConfigsByFlowNodeConfig(FlowNodeConfig config) {
        return flowNodeConfigFlowConfigs.get(config);
    }

    @Override
    public void recordFlowNodeConfigToFlowConfig(Map<FlowNodeConfig, FlowConfig> flowNodeConfigFlowConfigMap) {
        flowNodeConfigFlowConfigs.putAll(flowNodeConfigFlowConfigMap);
    }

    @Override
    public void addPipeline(BasePipeline... basePipeline) {
    }


    @Override
    public void addFlowConfig(String flowJsonObject) {
        FlowConfig flowConfig = JSONObject.parseObject(flowJsonObject, FlowConfig.class);
        flowConfigs.put(flowConfig.getId(), flowConfig);
        for (FlowNodeConfig flowNodeConfig : flowConfig.getNodes()) {
            flowNodeConfigFlowConfigs.put(flowNodeConfig, flowConfig);
        }

        try {
            flowHolders.put(flowConfig.getId(), new FlowHolder(flowConfig));
        } catch (FlowCodeNotFoundException | FlowTypeNotSupportException | FlowNodeRuntimeException e) {
            logger.info(e.getMessage());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        recordFlowNodeConfigToFlowConfig(flowNodeConfigFlowConfigs);
    }
}
