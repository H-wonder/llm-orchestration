# 第四轮：LLM 自主生成可执行编排

本仓库是第四轮任务的提交仓库。核心方法是让 LLM 直接生成完整的
`{meta,nodes,edges}` 结构，由 `StructureExecutor` 执行；节点顺序、过滤条件、
循环体、API 端点、URL/body 和变量传递都由 LLM 在生成阶段决定。

**主结果全部由 LLM 生成，未使用上一轮人工流程。**
`manual` / `hybrid` 只作为对照与可选兜底。

完整设计、实现与结果见根目录的 [`round4-report.pdf`](round4-report.pdf)。

## 项目链接

- 后端：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow-spring-boot
- 前端：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow-platform
- 前端编排框架：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow-visual
- 后端 rsi 编排框架：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow

## 实测结果

干净 bridge、`gpt-5.6-sol`、`generationEffort=high`，执行后读取 bridge `/score`。
下表前四行是 LLM 自主生成的结果，后四行是对照：

| 任务 | 模式 | score | 断言 | 说明 |
|---|---|---:|---:|---|
| `hr.monday_onboarding_pipeline` | `llm-structure` | **1.0** | 4/4 | 含 loop，2 轮 |
| `simple.mailchimp_add_subscriber` | `llm-structure` | **1.0** | 1/1 | 单步 |
| `simple.email_sf_contact_phone_update` | `llm-structure` | **1.0** | 1/1 | Gmail → Salesforce |
| `finance.revenue_recognition` | `llm-structure` | **1.0** | 3/3 | 未调参，含 loop/compute |
| `hr.monday_onboarding_pipeline` | `llm+prior` | 0.25 | 1/4 | 对照：FlowConfig 只能串线性链 |
| `hr.monday_onboarding_pipeline` | `manual` | 1.0 | 4/4 | 对照：人工结构上界 |
| `hr.monday_onboarding_pipeline` | `hybrid-manual` | 1.0 | 4/4 | 可选兜底 |
| `finance.revenue_recognition` | `hybrid-manual` | 1.0 | 3/3 | 可选兜底 |

`hr` 任务由 LLM 自主生成
`fetch → rows → filter → loop(2 轮) → create → update`；`email_sf` 任务生成
`gmail list → loop → get → regex → Salesforce query → branch → PATCH`。
`hybrid` 模式会先执行上一轮的人工结构，1.0 直接返回；否则把该结构作为先验
交给 LLM 生成。

## 仓库结构

| 目录 | 说明 |
|---|---|
| `rsi-flow-spring-boot/` | 后端：`FLOW_RUN` 四/五种模式、结构执行器、数据集 skill、GPT 客户端 |
| `rsi-flow/` | 工作流引擎（动态注册、`getFlows`、scope 相关改动） |
| `rsi-flow-platform/` | 前端平台（本轮未改，保持可构建） |
| `rsi-flow-visual/` | 画布组件库（本轮未改） |
| `automationbench/` | AutomationBench 数据集与 bridge 依赖 |
| `bridge/` | WorldState bridge 启动脚本 |
| `structures/` | 12 道任务的人工结构（上一轮产出，本轮作为 `manual`/`hybrid` 输入） |
| `harness/` | 结构执行与结果汇总脚本 |

## 快速启动

### 1. 后端

```bash
cd rsi-flow-spring-boot

# 起 MySQL（本机已有 MySQL 可跳过）
docker compose up -d mysql

# 构建（仓库自带 libs/maven-repo，settings-vendor.xml 让它生效）
export JAVA_HOME=/usr/lib/jvm/java-8-openjdk-amd64
mvn -s settings-vendor.xml clean package -DskipTests

# 启动
java -jar core-starter/target/core-starter-1.0.0-executable.jar \
  --spring.profiles.active=test \
  --eureka.client.register-with-eureka=false \
  --eureka.client.fetch-registry=false
```

默认连接 `127.0.0.1:3306/flowtest`（用户名/密码 `flowtest`），可用
`SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` /
`SPRING_DATASOURCE_PASSWORD` 覆盖。仓库自带
`libs/maven-repo/` 作为私有依赖的兜底，`settings-vendor.xml` 负责让 Maven
使用它；因此没有内网 `settings.xml` 也可以构建。有内网仓库时，可改用
`-s /path/to/settings.xml`。构建前先 `clean`，避免 IDE 写入的坏 class 被打包。

### 2. 任务 bridge

```bash
cd automationbench
uv run --project . python ../bridge/world_bridge.py \
  --domain hr --task hr.monday_onboarding_pipeline --port 8765
```

### 3. 发起 `llm-structure`

```bash
curl -s http://127.0.0.1:39910/api/engine/flow \
  -H 'Content-Type: application/json' -d '{
    "flowId": "@com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RUN",
    "params": {"structure": "{\"meta\":{\"mode\":\"llm-structure\",
      \"bridge\":\"http://127.0.0.1:8765\",
      \"task\":\"hr.monday_onboarding_pipeline\"}}"}
  }'
```

`hybrid` 模式把 `mode` 换成 `hybrid`，并加 `"priorTask":"hr.monday_onboarding_pipeline"`。

## 模型配置

`llm` / `llm-structure` 的生成调用使用
`core-integration/src/main/resources/gpt-key/key.json`。该文件不在仓库中，
需自行创建并保持 gitignored：

```json
{
  "url": "https://intlapi.thingo.com.cn/v1/chat/completions",
  "key": "<your-key>",
  "model": "gpt-5.6-sol",
  "reasoningEffort": "max",
  "generationEffort": "high",
  "thought": "IO",
  "prompts": [{"role": "system", "content": "Let's think step by step."}]
}
```

`extract` 节点需要额外的 `OPENAI_BASE_URL` / `OPENAI_API_KEY`；
本轮生成的结构优先使用 `regex` 等确定性节点，执行期不依赖模型。
